package at.romeserver.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Dateien wählen mit dem Dialog des Systems: über das XDG-Portal (GNOME, KDE, Cinnamon … und im Flatpak der einzige
 * saubere Weg), sonst zenity/kdialog, zuletzt der Java-Dialog. Gibt Name und Inhalt zurück.
 */
object FileChooser {
    suspend fun pick(extensions: List<String>, multiple: Boolean, title: String = "Datei wählen"): List<Pair<String, ByteArray>> =
        withContext(Dispatchers.IO) {
            files(extensions, multiple, title).mapNotNull { f -> runCatching { f.name to f.readBytes() }.getOrNull() }
        }

    /** nur die Dateien selbst (für Großes, das man nicht in den Speicher liest) */
    suspend fun files(extensions: List<String>, multiple: Boolean, title: String): List<File> =
        withContext(Dispatchers.IO) { portal(extensions, multiple, title) ?: tool(extensions, multiple, title) ?: swing(extensions, multiple, title) }

    /** null = Portal nicht da (dann der nächste Weg); leer = abgebrochen */
    private fun portal(ext: List<String>, multiple: Boolean, title: String): List<File>? =
        runCatching { portalOrThrow(ext, multiple, title) }.getOrNull()

    private fun portalOrThrow(ext: List<String>, multiple: Boolean, title: String): List<File>? {
        val token = "rs" + System.nanoTime()
        // erst zuhören, dann fragen – die Antwort kommt als Signal und darf nicht vorbeilaufen
        val mon = ProcessBuilder("gdbus", "monitor", "--session", "--dest", "org.freedesktop.portal.Desktop").redirectErrorStream(true).start()
        try {
            Thread.sleep(120)
            val filter = if (ext.isEmpty()) "" else
                ", 'filters': <[('${ext.joinToString(", ") { it.uppercase() }}', [${ext.joinToString(", ") { "(uint32 0, '*.$it')" }}])]>"
            val call = ProcessBuilder(
                "gdbus", "call", "--session", "--dest", "org.freedesktop.portal.Desktop",
                "--object-path", "/org/freedesktop/portal/desktop", "--method", "org.freedesktop.portal.FileChooser.OpenFile",
                "", title, "{'handle_token': <'$token'>, 'multiple': <$multiple>$filter}",
            ).redirectErrorStream(true).start()
            if (!call.waitFor(5, TimeUnit.SECONDS) || call.exitValue() != 0) return null
            val reader = mon.inputStream.bufferedReader()
            while (true) {
                val line = reader.readLine() ?: return null
                if (!line.contains("/$token:") || !line.contains("Request.Response")) continue
                // (uint32 0, {'uris': <['file:///…']>, …}) – 0 = gewählt, sonst abgebrochen
                if (!line.contains("(uint32 0,")) return emptyList()
                return Regex("'(file://[^']+)'").findAll(line).map { File(URI(it.groupValues[1])) }.toList()
            }
        } finally {
            mon.destroy()
        }
    }

    private fun tool(ext: List<String>, multiple: Boolean, title: String): List<File>? {
        val zenity = buildList {
            add("zenity"); add("--file-selection"); add("--title=$title")
            if (multiple) { add("--multiple"); add("--separator=\n") }
            if (ext.isNotEmpty()) add("--file-filter=" + ext.joinToString(" ") { "*.$it" })
        }
        val kdialog = buildList {
            add("kdialog"); add("--title"); add(title); add("--getopenfilename")
            if (multiple) add("--multiple")
            add(System.getProperty("user.home"))
            if (ext.isNotEmpty()) add(ext.joinToString(" ") { "*.$it" })
            if (multiple) add("--separate-output")
        }
        for (cmd in listOf(zenity, kdialog)) {
            val p = runCatching { ProcessBuilder(cmd).start() }.getOrNull() ?: continue
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor()
            // 1 = abgebrochen (Werkzeug lief) → nichts; andere Fehler → nächstes Werkzeug
            if (p.exitValue() == 1) return emptyList()
            if (p.exitValue() != 0) continue
            return out.lines().filter { it.isNotBlank() }.map { File(it.trim()) }
        }
        return null
    }

    private fun swing(ext: List<String>, multiple: Boolean, title: String): List<File> {
        var res: List<File> = emptyList()
        javax.swing.SwingUtilities.invokeAndWait {
            val fc = javax.swing.JFileChooser().apply {
                dialogTitle = title
                isMultiSelectionEnabled = multiple
                if (ext.isNotEmpty()) fileFilter = javax.swing.filechooser.FileNameExtensionFilter(ext.joinToString(), *ext.toTypedArray())
            }
            if (fc.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                res = if (multiple) fc.selectedFiles.toList() else listOfNotNull(fc.selectedFile)
            }
        }
        return res
    }
}
