package at.romeserver.nativ.diag

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import timber.log.Timber
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Protokoll für Fehlerberichte: Die App läuft auf Geräten, die beim Bauen niemand sieht – ein Fehler wie
 * „ERROR_CODE_DECODER_INIT_FAILED“ ist mit den Zeilen davor (Decoder, Formate, Verbindung) schnell erklärt, ohne sie nur
 * zu raten. Mitgeschrieben werden App (Timber), Media3 (Decoder, Formate, Fehler) und Abstürze – in eine Datei, die beim
 * Start die vorige ablöst (so bleibt auch der Absturz von gestern drin). Anmeldedaten werden unkenntlich gemacht.
 */
object Diag {
    private const val MAX = 1_500_000L
    private lateinit var dir: File
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "protokoll").apply { isDaemon = true } }
    @Volatile private var out: FileWriter? = null
    private val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.GERMAN)
    private val secret = Regex("""(api_key=|ApiKey=|Token=\\?"|X-Emby-Token: |access_token":")[^&"\s\\]+""", RegexOption.IGNORE_CASE)

    fun init(app: Context) {
        dir = File(app.filesDir, "protokoll").apply { mkdirs() }
        val cur = File(dir, "jetzt.txt")
        // vorige Sitzung aufheben (enthält einen Absturz, falls es einen gab)
        if (cur.exists()) cur.renameTo(File(dir, "vorher.txt"))
        out = runCatching { FileWriter(cur, true) }.getOrNull()
        Timber.plant(Tree())
        // Media3 (Decoder, Formate, Fehler) ins selbe Protokoll – und weiter wie gewohnt nach Logcat
        androidx.media3.common.util.Log.setLogger(object : androidx.media3.common.util.Log.Logger {
            override fun d(tag: String, message: String, throwable: Throwable?) { add('D', tag, message, throwable); androidx.media3.common.util.Log.Logger.DEFAULT.d(tag, message, throwable) }
            override fun i(tag: String, message: String, throwable: Throwable?) { add('I', tag, message, throwable); androidx.media3.common.util.Log.Logger.DEFAULT.i(tag, message, throwable) }
            override fun w(tag: String, message: String, throwable: Throwable?) { add('W', tag, message, throwable); androidx.media3.common.util.Log.Logger.DEFAULT.w(tag, message, throwable) }
            override fun e(tag: String, message: String, throwable: Throwable?) { add('E', tag, message, throwable); androidx.media3.common.util.Log.Logger.DEFAULT.e(tag, message, throwable) }
        })
        // Absturz: noch schnell festhalten, dann wie sonst
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { out?.apply { write(line('E', "ABSTURZ", "in ${t.name}", e)); flush() } }
            prev?.uncaughtException(t, e)
        }
        add('I', "App", "Start ${android.os.Process.myPid()}", null)
    }

    private fun line(level: Char, tag: String, msg: String, t: Throwable?): String {
        val s = StringBuilder().append(time.format(Date())).append(' ').append(level).append('/').append(tag).append(": ").append(msg)
        if (t != null) s.append('\n').append(android.util.Log.getStackTraceString(t).lineSequence().take(40).joinToString("\n"))
        return secret.replace(s.append('\n').toString()) { it.groupValues[1] + "•••" }
    }

    fun add(level: Char, tag: String?, msg: String, t: Throwable?) {
        val w = out ?: return
        val l = line(level, tag ?: "-", msg, t)
        io.execute {
            runCatching {
                w.write(l)
                if (level == 'E' || level == 'W') w.flush()
                if (File(dir, "jetzt.txt").length() > MAX) { w.flush(); trim() }
            }
        }
    }

    /** zu groß: nur die zweite Hälfte behalten */
    private fun trim() {
        val f = File(dir, "jetzt.txt")
        val keep = f.readText().let { it.substring(it.length / 2) }
        out?.close()
        f.writeText("… (gekürzt)\n$keep")
        out = FileWriter(f, true)
    }

    private class Tree : Timber.Tree() {
        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
            if (priority < android.util.Log.DEBUG) return
            add("VDIWEA".getOrElse(priority - 2) { 'I' }, tag ?: "App", message, t)
        }
    }

    /**
     * Bericht als Datei: oben das Wichtigste über Gerät und App (für die Antwort ohne Rückfragen), darunter die vorige und
     * die jetzige Sitzung. Teilen über das Android-Menü (Mail, Messenger, Drive …).
     */
    fun share(ctx: Context, head: List<Pair<String, String>>) {
        io.submit { runCatching { out?.flush() } }.get()
        val f = File(dir, "Romeserver-Fehlerbericht.txt")
        f.bufferedWriter().use { w ->
            w.write("Romeserver – Fehlerbericht ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.GERMAN).format(Date())}\n\n")
            (listOf(
                "Gerät" to "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
                "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            ) + head).forEach { (k, v) -> w.write("$k: $v\n") }
            listOf("vorher.txt" to "Vorige Sitzung", "jetzt.txt" to "Diese Sitzung").forEach { (n, t) ->
                val p = File(dir, n)
                if (p.exists()) { w.write("\n===== $t =====\n"); w.write(secret.replace(p.readText()) { it.groupValues[1] + "•••" }) }
            }
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".dateien", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Romeserver – Fehlerbericht").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Fehlerbericht senden").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
