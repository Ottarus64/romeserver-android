package at.romeserver.desktop.player

import at.romeserver.nativ.platform.Timber
import java.util.concurrent.TimeUnit

/**
 * Bildschirmschoner und Ruhezustand aus, solange ein Video läuft: über das XDG-Portal (GNOME, KDE, Cinnamon, im
 * Flatpak), sonst über org.freedesktop.ScreenSaver. Beides mit gdbus – keine eigene D-Bus-Bibliothek nötig.
 */
object ScreenAwake {
    fun interface Hold { fun release() }

    fun hold(): Hold {
        portal()?.let { path -> return Hold { run("gdbus", "call", "--session", "--dest", "org.freedesktop.portal.Desktop", "--object-path", path, "--method", "org.freedesktop.portal.Request.Close") } }
        screensaver()?.let { cookie -> return Hold { run("gdbus", "call", "--session", "--dest", "org.freedesktop.ScreenSaver", "--object-path", "/org/freedesktop/ScreenSaver", "--method", "org.freedesktop.ScreenSaver.UnInhibit", cookie) } }
        return Hold { }
    }

    private fun portal(): String? = run(
        "gdbus", "call", "--session", "--dest", "org.freedesktop.portal.Desktop", "--object-path", "/org/freedesktop/portal/desktop",
        "--method", "org.freedesktop.portal.Inhibit.Inhibit", "", "8", "{'reason': <'Romeserver: Video läuft'>}",
    )?.let { Regex("objectpath '([^']+)'").find(it)?.groupValues?.get(1) }

    private fun screensaver(): String? = run(
        "gdbus", "call", "--session", "--dest", "org.freedesktop.ScreenSaver", "--object-path", "/org/freedesktop/ScreenSaver",
        "--method", "org.freedesktop.ScreenSaver.Inhibit", "Romeserver", "Video läuft",
    )?.let { Regex("uint32 (\\d+)").find(it)?.groupValues?.get(1) }

    private fun run(vararg cmd: String): String? = runCatching {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        if (!p.waitFor(3, TimeUnit.SECONDS)) { p.destroy(); return null }
        p.inputStream.bufferedReader().readText().takeIf { p.exitValue() == 0 }
    }.onFailure { Timber.d("gdbus: %s", it.message) }.getOrNull()
}
