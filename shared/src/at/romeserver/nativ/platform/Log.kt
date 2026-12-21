package at.romeserver.nativ.platform

/**
 * Protokoll mit denselben Aufrufen wie Timber (Timber.i("…%s", x), Timber.w(e, "…")) – der gemeinsame Code schreibt
 * hierher; jede Plattform hängt ihr Ziel an (Android: Timber + Fehlerbericht, Linux: Datei + Konsole).
 */
object Timber {
    /** Ziel: Stufe (d/i/w/e), fertige Meldung, Fehler */
    @Volatile var sink: (level: Char, msg: String, t: Throwable?) -> Unit = { l, m, t -> System.err.println("$l $m"); t?.printStackTrace() }

    private fun fmt(msg: String?, args: Array<out Any?>): String = msg.orEmpty().let { if (args.isEmpty()) it else runCatching { it.format(*args) }.getOrDefault(it) }

    fun d(msg: String?, vararg args: Any?) = sink('d', fmt(msg, args), null)
    fun d(t: Throwable?, msg: String?, vararg args: Any?) = sink('d', fmt(msg, args), t)
    fun i(msg: String?, vararg args: Any?) = sink('i', fmt(msg, args), null)
    fun i(t: Throwable?, msg: String?, vararg args: Any?) = sink('i', fmt(msg, args), t)
    fun w(msg: String?, vararg args: Any?) = sink('w', fmt(msg, args), null)
    fun w(t: Throwable?, msg: String?, vararg args: Any?) = sink('w', fmt(msg, args), t)
    fun w(t: Throwable?) = sink('w', t?.message.orEmpty(), t)
    fun e(msg: String?, vararg args: Any?) = sink('e', fmt(msg, args), null)
    fun e(t: Throwable?, msg: String?, vararg args: Any?) = sink('e', fmt(msg, args), t)
    fun e(t: Throwable?) = sink('e', t?.message.orEmpty(), t)
}
