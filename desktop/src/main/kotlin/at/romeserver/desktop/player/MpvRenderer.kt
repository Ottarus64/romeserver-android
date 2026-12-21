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
import org.lwjgl.system.MemoryUtil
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
        // ---- EGL ohne Fenster: Mesa „surfaceless“, sonst die Standardanzeige (NVIDIA) ----
        Configuration.OPENGL_CONTEXT_API.set("EGL")
        val dpy = display()
        check(dpy != 0L) { "Keine EGL-Anzeige" }
        MemoryStack.stackPush().use { st ->
            val major = st.mallocInt(1); val minor = st.mallocInt(1)
            check(EGL14.eglInitialize(dpy, major, minor)) { "eglInitialize fehlgeschlagen" }
            Timber.i("EGL %d.%d · %s", major[0], minor[0], EGL14.eglQueryString(dpy, EGL14.EGL_VENDOR))
        }
        check(EGL14.eglBindAPI(EGL14.EGL_OPENGL_API)) { "OpenGL über EGL nicht verfügbar" }
        val cfg = MemoryStack.stackPush().use { st ->
            val attrs = st.ints(
                // ohne Fenster: Puffer-Konfiguration (Standard wäre „Fenster“ – die gibt es ohne Anzeige nicht)
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL_NONE,
            )
            val out = st.mallocPointer(1); val n = st.mallocInt(1)
            check(EGL14.eglChooseConfig(dpy, attrs, out, n) && n[0] > 0) { "Keine passende EGL-Konfiguration" }
            out[0]
        }
        val glCtx = MemoryStack.stackPush().use { st -> EGL14.eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, st.ints(EGL_NONE)) }
        check(glCtx != 0L) { "EGL-Kontext fehlgeschlagen" }
        check(EGL14.eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, glCtx)) { "EGL-Kontext nicht aktivierbar (surfaceless)" }
        GL.createCapabilities()
        Timber.i("OpenGL: %s · %s", GL30.glGetString(GL30.GL_RENDERER), GL30.glGetString(GL30.GL_VERSION))

        // ---- mpv-Zeichenkontext ----
        val init = Memory(16).apply { setPointer(0, com.sun.jna.CallbackReference.getFunctionPointer(procs)); setPointer(8, null) }
        val api = Memory(16).apply { setString(0, "opengl") }
        val params = renderParams(listOf(LibMpv.R_API_TYPE to api, LibMpv.R_GL_INIT to init))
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
        val block = Memory(4).apply { setInt(0, 1) }
        val renderParams = renderParams(listOf(LibMpv.R_GL_FBO to fboParam, LibMpv.R_FLIP_Y to flip, LibMpv.R_BLOCK_FOR_TARGET to block))
        var buf: ByteBuffer? = null
        var arr = ByteArray(0)

        while (running) {
            if (!dirty.getAndSet(false)) { LockSupport.parkNanos(50_000_000L); continue }
            val tw = targetW; val th = targetH
            if (tw <= 0 || th <= 0) continue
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
                buf?.let { MemoryUtil.memFree(it) }
                buf = MemoryUtil.memAlloc(w * h * 4)
                arr = ByteArray(w * h * 4)
                fboParam.setInt(0, fbo); fboParam.setInt(4, w); fboParam.setInt(8, h); fboParam.setInt(12, GL30.GL_RGBA8)
            }
            val flags = m.mpv_render_context_update(ctx!!)
            if (flags and LibMpv.UPDATE_FRAME == 0L) continue
            m.mpv_render_context_render(ctx!!, renderParams)
            val b = buf!!
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo)
            GL30.glPixelStorei(GL30.GL_PACK_ALIGNMENT, 1)
            b.clear()
            GL30.glReadPixels(0, 0, w, h, GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, b)
            m.mpv_render_context_report_swap(ctx!!)
            b.get(arr)
            val img = org.jetbrains.skia.Image.makeRaster(
                org.jetbrains.skia.ImageInfo(w, h, org.jetbrains.skia.ColorType.RGBA_8888, org.jetbrains.skia.ColorAlphaType.OPAQUE), arr, w * 4,
            )
            pending.getAndSet(img)?.close()
            frames.trySend(Unit)
        }

        // aufräumen: erst mpv vom Kontext lösen, dann OpenGL freigeben
        m.mpv_render_context_set_update_callback(ctx!!, null, null)
        m.mpv_render_context_free(ctx!!)
        ctx = null
        if (fbo != 0) { GL30.glDeleteFramebuffers(fbo); GL30.glDeleteTextures(tex) }
        buf?.let(MemoryUtil::memFree)
        pending.getAndSet(null)?.close()
        GL.setCapabilities(null)
        EGL14.eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
        EGL14.eglDestroyContext(dpy, glCtx)
        EGL14.eglTerminate(dpy)
    }

    /** EGL-Anzeige ohne Fenster: zuerst Mesas „surfaceless“, dann die Standardanzeige */
    private fun display(): Long {
        val client = runCatching { EGL14.eglQueryString(EGL14.EGL_NO_DISPLAY, EGL14.EGL_EXTENSIONS) }.getOrNull().orEmpty()
        if ("EGL_MESA_platform_surfaceless" in client) {
            // über JNA: LWJGL lädt die Funktion nicht immer mit (Client-Erweiterung)
            val d = runCatching {
                val egl = com.sun.jna.NativeLibrary.getInstance("EGL")
                val addr = egl.getFunction("eglGetProcAddress").invokePointer(arrayOf("eglGetPlatformDisplayEXT"))
                com.sun.jna.Function.getFunction(addr).invokeLong(arrayOf(0x31DD, Pointer.NULL, Pointer.NULL))
            }
                .onFailure { Timber.w(it, "EGL surfaceless") }.getOrDefault(0L)
            Timber.i("EGL surfaceless: %s", d)
            if (d != 0L) return d
        } else Timber.i("EGL-Erweiterungen: %s", client)
        return EGL14.eglGetDisplay(0L)
    }

    /** mpv_render_param[] mit Abschluss (type 0) */
    private fun renderParams(list: List<Pair<Int, Pointer?>>): Memory {
        val mem = Memory(16L * (list.size + 1))
        list.forEachIndexed { i, (t, p) -> mem.setInt(16L * i, t); mem.setPointer(16L * i + 8, p) }
        mem.setInt(16L * list.size, 0); mem.setPointer(16L * list.size + 8, null)
        return mem
    }

    @Suppress("unused") private val keep = EGL::class
}
