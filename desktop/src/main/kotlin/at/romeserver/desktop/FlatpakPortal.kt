package at.romeserver.desktop

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.PointerByReference
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Update über das Flatpak-Portal, auf EINER D-Bus-Verbindung. Das ist der springende Punkt: Der Überwacher gehört der
 * Verbindung, die ihn anlegt, und verschwindet mit ihr; auch der Fortschritt geht nur an sie. Einzelne Aufrufe mit
 * „gdbus call“ können deshalb nie funktionieren. Angesprochen wird GIO aus der Flatpak-Laufzeit über JNA.
 */
internal object FlatpakPortal {
    /** [kind]: Name des D-Bus-Fehlers (die Meldung selbst ist übersetzt und taugt nicht zum Vergleichen) */
    class Progress(val status: Int, val percent: Int, val error: String?, val kind: String? = null)

    @Suppress("FunctionName")
    private interface Gio : Library {
        fun g_bus_get_sync(type: Int, cancel: Pointer?, err: PointerByReference): Pointer?
        fun g_dbus_connection_set_exit_on_close(c: Pointer, on: Int)
        fun g_dbus_connection_call_sync(
            c: Pointer, dest: String, path: String, iface: String, method: String, params: Pointer?, reply: Pointer?,
            flags: Int, timeoutMs: Int, cancel: Pointer?, err: PointerByReference,
        ): Pointer?
        fun g_dbus_connection_signal_subscribe(
            c: Pointer, sender: String, iface: String, member: String, path: String, arg0: String?, flags: Int,
            cb: Signal, data: Pointer?, free: Pointer?,
        ): Int
        fun g_dbus_connection_signal_unsubscribe(c: Pointer, id: Int)
        fun g_object_unref(o: Pointer)
    }

    @Suppress("FunctionName")
    private interface GLib : Library {
        fun g_variant_parse(type: Pointer?, text: String, limit: Pointer?, end: Pointer?, err: PointerByReference): Pointer?
        fun g_variant_print(v: Pointer, types: Int): Pointer
        fun g_variant_unref(v: Pointer)
        fun g_error_free(e: Pointer)
        fun g_free(p: Pointer)
        fun g_main_context_new(): Pointer
        fun g_main_context_push_thread_default(c: Pointer)
        fun g_main_context_pop_thread_default(c: Pointer)
        fun g_main_context_iteration(c: Pointer, block: Int): Int
        fun g_main_context_unref(c: Pointer)
    }

    private fun interface Signal : Callback {
        fun invoke(c: Pointer?, sender: Pointer?, path: Pointer?, iface: Pointer?, name: Pointer?, params: Pointer?, data: Pointer?)
    }

    @Structure.FieldOrder("domain", "code", "message")
    class GError(p: Pointer) : Structure(p) {
        @JvmField var domain = 0
        @JvmField var code = 0
        @JvmField var message: Pointer? = null
        init { read() }
    }

    private val utf8 = mapOf(Library.OPTION_STRING_ENCODING to "UTF-8")
    private val gio by lazy { Native.load("libgio-2.0.so.0", Gio::class.java, utf8) }
    private val glib by lazy { Native.load("libglib-2.0.so.0", GLib::class.java, utf8) }

    private const val DEST = "org.freedesktop.portal.Flatpak"
    private const val PATH = "/org/freedesktop/portal/Flatpak"
    private const val MONITOR = "$DEST.UpdateMonitor"

    private fun check(err: PointerByReference) {
        val p = err.value ?: return
        val msg = GError(p).message?.getString(0, "UTF-8") ?: "D-Bus-Fehler"
        glib.g_error_free(p)
        error(msg)
    }

    private fun text(v: Pointer): String {
        val p = glib.g_variant_print(v, 1)
        return p.getString(0, "UTF-8").also { glib.g_free(p) }
    }

    private fun call(c: Pointer, path: String, iface: String, method: String, params: String, timeoutMs: Int = 20_000): String {
        val err = PointerByReference()
        val arg = glib.g_variant_parse(null, params, null, null, err).also { check(err) }
        val r = gio.g_dbus_connection_call_sync(c, DEST, path, iface, method, arg, null, 0, timeoutMs, null, err)
        check(err)
        return r!!.let { v -> text(v).also { glib.g_variant_unref(v) } }
    }

    /** Lädt das Update und meldet den Fortschritt, bis er fertig ist (Status 0 läuft, 1 nichts zu tun, 2 fertig, 3 Fehler). */
    fun update(stop: () -> Boolean = { false }, onProgress: (Progress) -> Unit) {
        val err = PointerByReference()
        // eigener Kontext: GIO stellt die Signale nur dem Kontext zu, der beim Abonnieren gilt
        val ctx = glib.g_main_context_new()
        glib.g_main_context_push_thread_default(ctx)
        var con: Pointer? = null
        var sub = 0
        var path: String? = null
        try {
            val c = gio.g_bus_get_sync(2, null, err).also { check(err) } ?: error("Kein Sitzungsbus")
            con = c
            // GIO würde sonst die ganze App beenden, wenn der Bus einmal wegfällt
            gio.g_dbus_connection_set_exit_on_close(c, 0)
            val mon = Regex("'(/[^']+)'").find(call(c, PATH, DEST, "CreateUpdateMonitor", "(@a{sv} {},)"))?.groupValues?.get(1)
                ?: error("Kein Überwacher")
            path = mon
            val lines = ConcurrentLinkedQueue<String>()
            val cb = Signal { _, _, _, _, _, params, _ -> if (params != null) lines.add(text(params)) }
            sub = gio.g_dbus_connection_signal_subscribe(c, DEST, MONITOR, "Progress", mon, null, 0, cb, null, null)
            call(c, mon, MONITOR, "Update", "('', @a{sv} {})", 5 * 60_000)
            val deadline = System.nanoTime() + 30L * 60 * 1_000_000_000
            while (System.nanoTime() < deadline && !stop()) {
                while (glib.g_main_context_iteration(ctx, 0) != 0) { /* alles Anstehende zustellen */ }
                while (true) {
                    val p = parse(lines.poll() ?: break)
                    onProgress(p)
                    if (p.status != 0) return
                }
                Thread.sleep(60)
            }
            if (!stop()) error("Zeitüberschreitung")
        } finally {
            con?.let { c ->
                if (sub != 0) gio.g_dbus_connection_signal_unsubscribe(c, sub)
                path?.let { runCatching { call(c, it, MONITOR, "Close", "()") } }
                gio.g_object_unref(c)
            }
            while (glib.g_main_context_iteration(ctx, 0) != 0) { /* Abmeldung zu Ende führen */ }
            glib.g_main_context_pop_thread_default(ctx)
            glib.g_main_context_unref(ctx)
        }
    }

    /** `({'n_ops': <uint32 1>, 'progress': <uint32 40>, 'status': <uint32 0>},)`; fehlende Angaben zählen als „läuft“ */
    fun parse(s: String): Progress {
        fun num(k: String) = Regex("'$k': <(?:uint32 )?(\\d+)>").find(s)?.groupValues?.get(1)?.toIntOrNull()
        val msg = Regex("'error_message': <(?:'((?:[^'\\\\]|\\\\.)*)'|\"((?:[^\"\\\\]|\\\\.)*)\")>").find(s)
        return Progress(num("status") ?: 0, num("progress") ?: 0, msg?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }?.ifBlank { null },
            Regex("'error': <'([^']+)'>").find(s)?.groupValues?.get(1))
    }
}
