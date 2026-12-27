package at.romeserver.desktop.player

import at.romeserver.nativ.platform.Timber
import com.sun.jna.Memory
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import org.lwjgl.egl.EGL

import org.lwjgl.egl.EGL10.EGL_NONE
import org.lwjgl.egl.EGL10.EGL_NO_CONTEXT
import org.lwjgl.egl.EGL10.EGL_NO_SURFACE
import org.lwjgl.egl.EGL14
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL30
import org.lwjgl.system.Configuration
import org.lwjgl.system.MemoryStack
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.LockSupport

/**
 * Bild von mpv in die Compose-Oberfläche: mpv zeichnet auf einem eigenen Faden in ein OpenGL-Bild (EGL, ohne Fenster),
 * das wird ausgelesen und als fertiges Bild an die Oberfläche gereicht. So liegen Steuerung, Menüs und Karten ganz
 * normal über dem Video (ein eingebettetes natives Fenster ließe sich nicht überdecken).
 *
 * Gezeichnet wird in Fenstergröße (nicht Videogröße) – mpv skaliert hochwertig, und ausgelesen wird nur, was man sieht.
 * Neue Bilder nur, wenn mpv eins meldet (24 fps → 24 Bilder pro Sekunde, nicht 60).
 */
class MpvRenderer(private val mpv: Mpv) {
    /**
     * Briefkasten für das neueste Bild: hier abgelegt, von der Oberfläche abgeholt. Ein Bild, das nie abgeholt wurde
     * (Oberfläche war langsamer), wird hier freigegeben; abgeholte gibt die Oberfläche selbst frei – so wird nie ein
     * Bild freigegeben, das gerade gezeichnet wird.
     */
    private val pending = java.util.concurrent.atomic.AtomicReference<org.jetbrains.skia.Image?>(null)

    /** neuestes Bild abholen (null = nichts Neues) – gehört danach dem Aufrufer */
    fun take(): org.jetbrains.skia.Image? = pending.getAndSet(null)

    /** meldet ein neues Bild (die Oberfläche zeichnet dann – sonst ruht sie, auch bei angehaltenem Video) */
    val frames = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    private val m = LibMpv.lib!!
    @Volatile private var running = true
    private val dirty = AtomicBoolean(false)
    @Volatile private var targetW = 0
    @Volatile private var targetH = 0
    private val thread = Thread(::run, "mpv-bild").apply { isDaemon = true; priority = Thread.MAX_PRIORITY - 1 }
    private var ctx: Pointer? = null
    // JNA-Rückrufe müssen fest gehalten werden, sonst räumt der GC sie weg, während mpv sie noch aufruft
    private val update = object : LibMpv.UpdateCallback { override fun invoke(data: Pointer?) { dirty.set(true); LockSupport.unpark(thread) } }
    private val procs = object : LibMpv.GetProcAddress {
        override fun invoke(ctx: Pointer?, name: String): Pointer? {
            val a = GL.getFunctionProvider()?.getFunctionAddress(name) ?: 0L
            return if (a == 0L) null else Pointer(a)
        }
    }
    /** Stufe der Bildberechnung; null = fest (nichts messen) */
    @Volatile var level: PictureLevel? = null
    /** neue Stufe – kommt vom Zeichenfaden, dort darf man mpv nicht ansprechen (Verklemmung) */
    @Volatile var onLevel: ((Int) -> Unit)? = null
    /** so lange steht ein Bild (ms), bei 24 Bildern pro Sekunde knapp 42 */
    @Volatile var budgetMs = 1000.0 / 24
    /** zeichnet hier nur der Prozessor? (kein Treiber) */
    @Volatile var software = false
        private set
    /** zuletzt gemessene Rechenzeit je Bild (ms), für die Technik-Angaben */
    @Volatile var frameMs = 0.0
        private set
    @Volatile var failed: String? = null
        private set

    private val ready = java.util.concurrent.CountDownLatch(1)

    /** starten und warten, bis mpv zeichnen kann (vorher darf keine Datei geladen werden); false = geht nicht */
    fun start(): Boolean {
        thread.start()
        ready.await(5, java.util.concurrent.TimeUnit.SECONDS)
        return ctx != null && failed == null
    }

    /** Größe der Fläche in Bildpunkten (bei jeder Änderung des Fensters) */
    fun resize(w: Int, h: Int) {
        if (w == targetW && h == targetH) return
        targetW = w; targetH = h
        dirty.set(true); LockSupport.unpark(thread)
    }

    fun stop() {
        running = false
        LockSupport.unpark(thread)
        runCatching { thread.join(3_000) }
    }

    private fun run() {
        try {
            loop()
        } catch (t: Throwable) {
            failed = t.message ?: t.javaClass.simpleName
            Timber.e(t, "Bildausgabe von mpv")
        } finally {
            ready.countDown()
        }
    }

    private fun loop() {
        // ---- EGL ohne Fenster: eine echte Grafikkarte suchen (NVIDIA, AMD, Intel), Software nur als letzte Wahl ----
        Configuration.OPENGL_CONTEXT_API.set("EGL")
        val gl = openGl()
        val dpy = gl.dpy
        val glCtx = gl.ctx
        val pbuf = gl.surface
        software = Regex("llvmpipe|softpipe|swrast").containsMatchIn(gl.renderer.lowercase())

        // ---- mpv-Zeichenkontext ----
        val init = Memory(16).apply { setPointer(0, com.sun.jna.CallbackReference.getFunctionPointer(procs)); setPointer(8, null) }
        val api = Memory(16).apply { setString(0, "opengl") }
        // Ohne Wayland-Verbindung findet mpv die Grafikkarte zum Entschlüsseln nicht (VA-API) – dann rechnet still der Prozessor
        val wl = Wayland.connect()
        val params = renderParams(listOfNotNull(LibMpv.R_API_TYPE to api, LibMpv.R_GL_INIT to init, wl?.let { LibMpv.R_WL_DISPLAY to it }))
        val ref = PointerByReference()
        val r = m.mpv_render_context_create(ref, mpv.handle, params)
        check(r >= 0) { "mpv_render_context_create: ${m.mpv_error_string(r)}" }
        ctx = ref.value
        m.mpv_render_context_set_update_callback(ctx!!, update, null)
        ready.countDown()

        var fbo = 0; var tex = 0; var w = 0; var h = 0
        val fboParam = Memory(16)
        // glReadPixels liest von unten nach oben; ohne Umdrehen liegt die oberste Bildzeile so vorn
        val flip = Memory(4).apply { setInt(0, 0) }
        // mpv nicht selbst auf den Zeitpunkt warten lassen: sonst steckt das Warten in der gemessenen Rechenzeit. Gewartet wird unten.
        val block = Memory(4).apply { setInt(0, 0) }
        val info = Memory(16)
        val ask = LibMpv.RenderParam.ByValue().apply { type = LibMpv.R_NEXT_FRAME_INFO; data = info }
        val renderParams = renderParams(listOf(LibMpv.R_GL_FBO to fboParam, LibMpv.R_FLIP_Y to flip, LibMpv.R_BLOCK_FOR_TARGET to block))

        while (running) {
            if (!dirty.getAndSet(false)) { LockSupport.parkNanos(50_000_000L); continue }
            if (targetW <= 0 || targetH <= 0) continue
            val (tw, th) = PictureLevel.size(targetW, targetH, level?.level ?: 0)
            if (tw != w || th != h) {
                if (fbo != 0) { GL30.glDeleteFramebuffers(fbo); GL30.glDeleteTextures(tex) }
                w = tw; h = th
                tex = GL30.glGenTextures()
                GL30.glBindTexture(GL30.GL_TEXTURE_2D, tex)
                GL30.glTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_RGBA8, w, h, 0, GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, null as ByteBuffer?)
                GL30.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_LINEAR)
                fbo = GL30.glGenFramebuffers()
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo)
                GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_TEXTURE_2D, tex, 0)
                fboParam.setInt(0, fbo); fboParam.setInt(4, w); fboParam.setInt(8, h); fboParam.setInt(12, GL30.GL_RGBA8)
            }
            val flags = m.mpv_render_context_update(ctx!!)
            if (flags and LibMpv.UPDATE_FRAME == 0L) continue
            info.clear()
            val target = if (m.mpv_render_context_get_info(ctx!!, ask) >= 0) info.getLong(8) else 0L
            val t = System.nanoTime()
            m.mpv_render_context_render(ctx!!, renderParams)
            // direkt in den Speicher des Skia-Bildes lesen – früher wurde jedes Bild danach noch zweimal kopiert
            val bmp = org.jetbrains.skia.Bitmap()
            bmp.allocPixels(org.jetbrains.skia.ImageInfo(w, h, org.jetbrains.skia.ColorType.RGBA_8888, org.jetbrains.skia.ColorAlphaType.OPAQUE))
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo)
            GL30.glPixelStorei(GL30.GL_PACK_ALIGNMENT, 1)
            GL30.nglReadPixels(0, 0, w, h, GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, bmp.peekPixels()!!.addr)
            bmp.setImmutable()
            val img = org.jetbrains.skia.Image.makeFromBitmap(bmp)
            bmp.close()
            // das Auslesen wartet, bis die Grafik fertig ist – die Uhr misst also den ganzen Weg (mpvs eigene Messung verträgt keine zweite daneben)
            val ms = (System.nanoTime() - t) / 1e6
            frameMs = if (frameMs == 0.0) ms else frameMs * 0.9 + ms * 0.1
            level?.let { l -> if (l.frame(ms, budgetMs)) { frameMs = 0.0; dirty.set(true); onLevel?.invoke(l.level) } }
            // erst zeigen, wenn das Bild dran ist (0 = sofort, etwa beim Neuzeichnen in der Pause)
            if (target > 0) while (running) {
                val left = target - m.mpv_get_time_us(mpv.handle)
                if (left !in 200..250_000) break
                LockSupport.parkNanos(minOf(left, 20_000L) * 1000)
            }
            m.mpv_render_context_report_swap(ctx!!)
            pending.getAndSet(img)?.close()
            frames.trySend(Unit)
        }

        // aufräumen: erst mpv vom Kontext lösen, dann OpenGL freigeben
        m.mpv_render_context_set_update_callback(ctx!!, null, null)
        m.mpv_render_context_free(ctx!!)
        ctx = null
        wl?.let(Wayland::close)
        if (fbo != 0) { GL30.glDeleteFramebuffers(fbo); GL30.glDeleteTextures(tex) }
        pending.getAndSet(null)?.close()
        GL.setCapabilities(null)
        EGL14.eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
        if (pbuf != EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, pbuf)
        EGL14.eglDestroyContext(dpy, glCtx)
        EGL14.eglTerminate(dpy)
    }

    private class GlSetup(val dpy: Long, val ctx: Long, val surface: Long, val renderer: String)

    /**
     * Anzeigen der Reihe nach probieren: zuerst echte Grafikkarten einzeln (EGL_EXT_platform_device – NVIDIA und neuere
     * Mesa), dann die Standardanzeige, zuletzt Mesas „surfaceless“. Die erste, die aufgeht, gilt. Ob ein Gerät nur
     * Software ist, sagt EGL schon vorher – so bleibt nie mehr als eine Anzeige offen (sonst malte mpv nur Schwarz).
     * RS_EGL=standard|surfaceless|gerät0… erzwingt eine bestimmte (Hilfe bei seltsamen Treibern).
     */
    private fun openGl(): GlSetup {
        val client = runCatching { EGL14.eglQueryString(EGL14.EGL_NO_DISPLAY, EGL14.EGL_EXTENSIONS) }.getOrNull().orEmpty()
        val all = buildList<Pair<String, () -> Long>> {
            if ("EGL_EXT_platform_device" in client) devices().forEachIndexed { i, d ->
                val ext = deviceString(d).split(' ').toSet()
                Timber.i("EGL Gerät %d: %s", i, ext.filter { "drm" in it || "software" in it || "cuda" in it }.joinToString(" "))
                if (("EGL_EXT_device_drm" in ext || "EGL_NV_device_cuda" in ext) && "EGL_MESA_device_software" !in ext) add("gerät$i" to { platformDisplay(0x313F, d) })
            }
            add("standard" to { EGL14.eglGetDisplay(0L) })
            if ("EGL_MESA_platform_surfaceless" in client) add("surfaceless" to { platformDisplay(0x31DD, Pointer.NULL) })
        }
        val want = System.getenv("RS_EGL")?.lowercase()?.replace("geraet", "gerät")
        val candidates = all.filter { want == null || it.first == want }.ifEmpty { all }
        for ((name, make) in candidates) {
            val g = runCatching { tryDisplay(make()) }.onFailure { Timber.d("EGL %s: %s", name, it.message) }.getOrNull() ?: continue
            Timber.i("EGL %s: %s", name, g.renderer)
            return g
        }
        error("Keine OpenGL-Anzeige (EGL)")
    }

    private fun tryDisplay(dpy: Long): GlSetup? {
        if (dpy == 0L) return null
        MemoryStack.stackPush().use { st -> if (!EGL14.eglInitialize(dpy, st.mallocInt(1), st.mallocInt(1))) return null }
        if (!EGL14.eglBindAPI(EGL14.EGL_OPENGL_API)) { EGL14.eglTerminate(dpy); return null }
        val cfg = MemoryStack.stackPush().use { st ->
            // ohne Fenster: Puffer-Konfiguration (Standard wäre „Fenster“ – die gibt es ohne Anzeige nicht)
            val attrs = st.ints(
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL_NONE,
            )
            val out = st.mallocPointer(1); val n = st.mallocInt(1)
            if (!EGL14.eglChooseConfig(dpy, attrs, out, n) || n[0] == 0) null else out[0]
        } ?: run { EGL14.eglTerminate(dpy); return null }
        val ctx = MemoryStack.stackPush().use { st -> EGL14.eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, st.ints(EGL_NONE)) }
        if (ctx == 0L) { EGL14.eglTerminate(dpy); return null }
        // kleine Puffer-Fläche statt „ohne Fläche“ – geht auf allen Treibern
        val surf = MemoryStack.stackPush().use { st -> EGL14.eglCreatePbufferSurface(dpy, cfg, st.ints(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL_NONE)) }
        val made = EGL14.eglMakeCurrent(dpy, surf, surf, ctx) || EGL14.eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, ctx)
        if (!made) { if (surf != EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, surf); EGL14.eglDestroyContext(dpy, ctx); EGL14.eglTerminate(dpy); return null }
        GL.createCapabilities()
        val renderer = (GL30.glGetString(GL30.GL_RENDERER) ?: "?") + " · " + (GL30.glGetString(GL30.GL_VERSION) ?: "?")
        return GlSetup(dpy, ctx, surf, renderer)
    }

    private val egl by lazy { com.sun.jna.NativeLibrary.getInstance("EGL") }
    // Client-Erweiterungen über JNA: LWJGL lädt sie nicht immer mit
    private fun proc(name: String): com.sun.jna.Function? =
        egl.getFunction("eglGetProcAddress").invokePointer(arrayOf(name))?.let { com.sun.jna.Function.getFunction(it) }

    private fun platformDisplay(platform: Int, native: Pointer?): Long =
        proc("eglGetPlatformDisplayEXT")?.invokeLong(arrayOf(platform, native, Pointer.NULL)) ?: 0L

    /** Erweiterungen eines Geräts (verrät „nur Software“, ohne es zu öffnen) */
    private fun deviceString(d: Pointer): String = runCatching {
        proc("eglQueryDeviceStringEXT")?.invokePointer(arrayOf(d, EGL14.EGL_EXTENSIONS))?.getString(0).orEmpty()
    }.getOrDefault("")

    /** alle Grafikgeräte (EGL_EXT_device_enumeration) */
    private fun devices(): List<Pointer> = runCatching {
        val q = proc("eglQueryDevicesEXT") ?: return emptyList()
        val n = Memory(4)
        q.invokeInt(arrayOf(0, Pointer.NULL, n))
        val count = n.getInt(0).coerceIn(0, 8)
        if (count == 0) return emptyList()
        val arr = Memory(8L * count)
        q.invokeInt(arrayOf(count, arr, n))
        (0 until n.getInt(0)).map { arr.getPointer(8L * it) }
    }.getOrDefault(emptyList())

    /** mpv_render_param[] mit Abschluss (type 0) */
    private fun renderParams(list: List<Pair<Int, Pointer?>>): Memory {
        val mem = Memory(16L * (list.size + 1))
        list.forEachIndexed { i, (t, p) -> mem.setInt(16L * i, t); mem.setPointer(16L * i + 8, p) }
        mem.setInt(16L * list.size, 0); mem.setPointer(16L * list.size + 8, null)
        return mem
    }

    @Suppress("unused") private val keep = EGL::class
}

/** eigene, stille Verbindung zu Wayland (kein Fenster): nur damit VA-API weiß, welche Grafikkarte gemeint ist */
internal object Wayland {
    private val lib by lazy { listOf("libwayland-client.so.0", "wayland-client").firstNotNullOfOrNull { n -> runCatching { com.sun.jna.NativeLibrary.getInstance(n) }.getOrNull() } }
    fun connect(): Pointer? = runCatching {
        if (System.getenv("WAYLAND_DISPLAY").isNullOrBlank()) null else lib?.getFunction("wl_display_connect")?.invokePointer(arrayOf<Any?>(null))
    }.onFailure { Timber.w("Wayland für VA-API: %s", it.message) }.getOrNull()
    fun close(d: Pointer) { runCatching { lib?.getFunction("wl_display_disconnect")?.invokeVoid(arrayOf(d)) } }
}
