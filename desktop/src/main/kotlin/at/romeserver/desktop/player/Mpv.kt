package at.romeserver.desktop.player

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.StringArray
import com.sun.jna.ptr.PointerByReference
import at.romeserver.nativ.platform.Timber

/**
 * libmpv über JNA – nur die Aufrufe, die der Player braucht. mpv spielt fast jedes Format selbst (HEVC, AV1, DTS,
 * TrueHD, PGS …), deshalb muss der Server am Rechner praktisch nie umwandeln.
 */
@Suppress("FunctionName")
internal interface LibMpv : Library {
    fun mpv_create(): Pointer?
    fun mpv_initialize(ctx: Pointer): Int
    fun mpv_terminate_destroy(ctx: Pointer)
    fun mpv_set_option_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_set_property_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_get_property_string(ctx: Pointer, name: String): Pointer?
    fun mpv_get_property(ctx: Pointer, name: String, format: Int, data: Pointer): Int
    fun mpv_set_property(ctx: Pointer, name: String, format: Int, data: Pointer): Int
    fun mpv_free(p: Pointer)
    fun mpv_command(ctx: Pointer, args: Pointer): Int
    fun mpv_command_async(ctx: Pointer, reply: Long, args: Pointer): Int
    fun mpv_observe_property(ctx: Pointer, reply: Long, name: String, format: Int): Int
    fun mpv_request_log_messages(ctx: Pointer, level: String): Int
    fun mpv_wait_event(ctx: Pointer, timeout: Double): Pointer
    fun mpv_wakeup(ctx: Pointer)
    fun mpv_error_string(err: Int): String

    fun mpv_render_context_create(res: PointerByReference, mpv: Pointer, params: Pointer): Int
    fun mpv_render_context_set_update_callback(ctx: Pointer, cb: UpdateCallback?, data: Pointer?)
    fun mpv_render_context_update(ctx: Pointer): Long
    fun mpv_render_context_render(ctx: Pointer, params: Pointer): Int
    fun mpv_render_context_get_info(ctx: Pointer, param: RenderParam.ByValue): Int
    fun mpv_get_time_us(ctx: Pointer): Long
    fun mpv_render_context_report_swap(ctx: Pointer)
    fun mpv_render_context_free(ctx: Pointer)

    /** ein einzelner mpv_render_param, als Wert übergeben */
    @com.sun.jna.Structure.FieldOrder("type", "data")
    open class RenderParam : com.sun.jna.Structure() {
        @JvmField var type = 0
        @JvmField var data: Pointer? = null
        class ByValue : RenderParam(), com.sun.jna.Structure.ByValue
    }

    interface UpdateCallback : Callback { fun invoke(data: Pointer?) }
    interface GetProcAddress : Callback { fun invoke(ctx: Pointer?, name: String): Pointer? }

    companion object {
        // Ereignisse (client.h)
        const val EV_SHUTDOWN = 1
        const val EV_LOG = 2
        const val EV_START_FILE = 6
        const val EV_END_FILE = 7
        const val EV_FILE_LOADED = 8
        const val EV_VIDEO_RECONFIG = 17
        const val EV_SEEK = 20
        const val EV_PLAYBACK_RESTART = 21
        const val EV_PROPERTY_CHANGE = 22

        const val FMT_NONE = 0
        const val FMT_STRING = 1
        const val FMT_FLAG = 3
        const val FMT_INT64 = 4
        const val FMT_DOUBLE = 5

        // Render-Parameter (render.h / render_gl.h)
        const val R_API_TYPE = 1
        const val R_GL_INIT = 2
        const val R_GL_FBO = 3
        const val R_FLIP_Y = 4
        const val R_WL_DISPLAY = 9
        const val R_NEXT_FRAME_INFO = 11
        const val R_BLOCK_FOR_TARGET = 12
        const val UPDATE_FRAME = 1L

        // Gründe für das Ende einer Datei
        const val END_EOF = 0
        const val END_STOP = 2
        const val END_ERROR = 4

        val lib: LibMpv? by lazy {
            // im Flatpak liegt libmpv unter /app/lib, sonst vom System (Fedora: mpv-libs, Ubuntu: libmpv2)
            listOf("mpv", "libmpv.so.2", "libmpv.so.1").firstNotNullOfOrNull { n ->
                runCatching { Native.load(n, LibMpv::class.java) }.onFailure { Timber.d("libmpv %s: %s", n, it.message) }.getOrNull()
            }
        }
    }
}

/** ein Ereignis von mpv, schon ausgelesen (die Daten gehören mpv und gelten nur bis zum nächsten wait_event) */
sealed interface MpvEvent {
    data class Property(val name: String, val value: Any?) : MpvEvent
    data class EndFile(val reason: Int, val error: Int) : MpvEvent
    data object FileLoaded : MpvEvent
    data object PlaybackRestart : MpvEvent
    data object VideoReconfig : MpvEvent
    data object Seek : MpvEvent
    data class Log(val level: String, val text: String) : MpvEvent
}

/**
 * Ein mpv mit Ereignis-Faden. Eigenschaften werden mit Format beobachtet; alle Ereignisse kommen auf dem Faden „mpv“
 * an [onEvent] (der Empfänger reicht sie selbst an die Oberfläche weiter).
 */
class Mpv(options: Map<String, String>, private val onEvent: (MpvEvent) -> Unit) {
    private val m = LibMpv.lib ?: error("libmpv nicht gefunden")
    internal val handle: Pointer = m.mpv_create() ?: error("mpv_create fehlgeschlagen")
    @Volatile private var alive = true
    private val observed = java.util.concurrent.ConcurrentHashMap<Long, Pair<String, Int>>()
    private val thread: Thread
    private var nextId = 1L

    init {
        options.forEach { (k, v) ->
            val r = m.mpv_set_option_string(handle, k, v)
            if (r < 0) Timber.w("mpv-Option %s=%s: %s", k, v, m.mpv_error_string(r))
        }
        check(m.mpv_initialize(handle) >= 0) { "mpv_initialize fehlgeschlagen" }
        m.mpv_request_log_messages(handle, "warn")
        thread = Thread(::loop, "mpv").apply { isDaemon = true; start() }
    }

    private fun loop() {
        while (alive) {
            val ev = m.mpv_wait_event(handle, 1.0)
            val id = ev.getInt(0)
            when (id) {
                0 -> continue
                LibMpv.EV_SHUTDOWN -> { alive = false; return }
                LibMpv.EV_PROPERTY_CHANGE -> {
                    val reply = ev.getLong(8)
                    val p = ev.getPointer(16) ?: continue
                    val name = observed[reply]?.first ?: p.getPointer(0)?.getString(0) ?: continue
                    val fmt = p.getInt(8)
                    val data = p.getPointer(16)
                    val v: Any? = if (data == null) null else when (fmt) {
                        LibMpv.FMT_STRING -> data.getPointer(0)?.getString(0)
                        LibMpv.FMT_FLAG -> data.getInt(0) != 0
                        LibMpv.FMT_INT64 -> data.getLong(0)
                        LibMpv.FMT_DOUBLE -> data.getDouble(0)
                        else -> null
                    }
                    deliver(MpvEvent.Property(name, v))
                }
                LibMpv.EV_END_FILE -> {
                    val d = ev.getPointer(16)
                    deliver(MpvEvent.EndFile(d?.getInt(0) ?: 0, d?.getInt(4) ?: 0))
                }
                LibMpv.EV_FILE_LOADED -> deliver(MpvEvent.FileLoaded)
                LibMpv.EV_PLAYBACK_RESTART -> deliver(MpvEvent.PlaybackRestart)
                LibMpv.EV_VIDEO_RECONFIG -> deliver(MpvEvent.VideoReconfig)
                LibMpv.EV_SEEK -> deliver(MpvEvent.Seek)
                LibMpv.EV_LOG -> {
                    val d = ev.getPointer(16) ?: continue
                    val prefix = d.getPointer(0)?.getString(0).orEmpty()
                    val level = d.getPointer(8)?.getString(0).orEmpty()
                    val text = d.getPointer(16)?.getString(0).orEmpty().trimEnd()
                    Timber.w("mpv[%s] %s: %s", level, prefix, text)
                }
            }
        }
    }

    private fun deliver(e: MpvEvent) = runCatching { onEvent(e) }.onFailure { Timber.w(it, "mpv-Ereignis") }

    fun observe(name: String, format: Int) {
        if (!alive) return
        val id = nextId++
        observed[id] = name to format
        m.mpv_observe_property(handle, id, name, format)
    }

    /** Befehl (z. B. loadfile, seek, sub-add); asynchron, damit die Oberfläche nie wartet */
    fun command(vararg args: String) {
        if (!alive) return
        val r = m.mpv_command_async(handle, 0, StringArray(arrayOf(*args)))
        if (r < 0) Timber.w("mpv-Befehl %s: %s", args.joinToString(" "), m.mpv_error_string(r))
    }

    /** Befehl, der fertig sein muss, bevor es weitergeht (selten – z. B. vor dem Auswählen einer neuen Spur) */
    fun commandSync(vararg args: String): Boolean {
        if (!alive) return false
        return m.mpv_command(handle, StringArray(arrayOf(*args))) >= 0
    }

    fun set(name: String, value: String) {
        if (!alive) return
        val r = m.mpv_set_property_string(handle, name, value)
        if (r < 0) Timber.d("mpv set %s=%s: %s", name, value, m.mpv_error_string(r))
    }

    fun getString(name: String): String? {
        if (!alive) return null
        val p = m.mpv_get_property_string(handle, name) ?: return null
        return try { p.getString(0) } finally { m.mpv_free(p) }
    }

    fun getDouble(name: String): Double? {
        if (!alive) return null
        val mem = Memory(8)
        return if (m.mpv_get_property(handle, name, LibMpv.FMT_DOUBLE, mem) >= 0) mem.getDouble(0) else null
    }

    /** erst den Ereignis-Faden anhalten, dann mpv freigeben (sonst wartete er auf ein schon freigegebenes mpv) */
    fun destroy() {
        if (!alive) return
        alive = false
        m.mpv_wakeup(handle)
        runCatching { thread.join(2_000) }
        m.mpv_terminate_destroy(handle)
    }
}
