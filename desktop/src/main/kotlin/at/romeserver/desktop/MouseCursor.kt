package at.romeserver.desktop

import at.romeserver.nativ.platform.Timber
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer

/**
 * Mauszeiger im Player ausblenden. Das Fenster gehört GTK (über Nucleus), einen unsichtbaren Zeiger kennt Nucleus aber
 * nicht – deshalb direkt über GDK. Nur vom Oberflächen-Faden aufrufen (GTK verträgt keinen anderen).
 */
object MouseCursor {
    @Suppress("FunctionName")
    private interface Gtk : Library {
        fun gtk_window_list_toplevels(): Pointer?
        fun gtk_widget_get_window(widget: Pointer): Pointer?
    }

    @Suppress("FunctionName")
    private interface Gdk : Library {
        fun gdk_window_get_display(window: Pointer): Pointer?
        fun gdk_cursor_new_for_display(display: Pointer, type: Int): Pointer?
        fun gdk_window_set_cursor(window: Pointer, cursor: Pointer?)
    }

    @Suppress("FunctionName")
    private interface GLib : Library {
        fun g_list_free(list: Pointer?)
        fun g_object_unref(o: Pointer)
    }

    private const val GDK_BLANK_CURSOR = -2
    private val gtk by lazy { Native.load("libgtk-3.so.0", Gtk::class.java) }
    private val gdk by lazy { Native.load("libgdk-3.so.0", Gdk::class.java) }
    private val glib by lazy { Native.load("libgobject-2.0.so.0", GLib::class.java) }

    fun hide(on: Boolean) {
        // ohne Fenster (Bildschirmfotos) gibt es nichts zu verstecken
        if (DesktopWindow.state == null) return
        runCatching {
            val first = gtk.gtk_window_list_toplevels()
            // GList: Daten, nächstes, voriges
            var node = first
            while (node != null) {
                val win = node.getPointer(0)?.let { gtk.gtk_widget_get_window(it) }
                if (win != null) {
                    val cur = if (on) gdk.gdk_window_get_display(win)?.let { gdk.gdk_cursor_new_for_display(it, GDK_BLANK_CURSOR) } else null
                    gdk.gdk_window_set_cursor(win, cur)
                    cur?.let { glib.g_object_unref(it) }
                }
                node = node.getPointer(Native.POINTER_SIZE.toLong())
            }
            glib.g_list_free(first)
        }.onFailure { Timber.w("Mauszeiger: %s", it.message) }
    }
}
