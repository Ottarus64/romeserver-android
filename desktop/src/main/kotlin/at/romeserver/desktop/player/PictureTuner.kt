package at.romeserver.desktop.player

import at.romeserver.nativ.platform.Prefs
import at.romeserver.nativ.platform.Timber
import java.util.concurrent.Executors

/**
 * Passt den Rechenaufwand fürs Bild an den Rechner an ([PictureLevel]) und merkt sich die Stufe je Filmart (HDR, 4K), damit der
 * nächste Film gleich ruhig anläuft. [mode] wie in PlaySettings.picture: 0 automatisch, 1 schön, 2 sparsam.
 */
class PictureTuner(private val mpv: Mpv, private val renderer: MpvRenderer, private val prefs: Prefs?, private val mode: () -> Int) {
    // eigener Faden: vom Zeichenfaden aus darf man mpv nicht ansprechen
    private val work = Executors.newSingleThreadExecutor { r -> Thread(r, "mpv-stufe").apply { isDaemon = true } }
    private var kind: String? = null
    private var applied = -1
    @Volatile private var speed = 1.0

    init { renderer.onLevel = { l -> later { Timber.i("Bild zu langsam (%s): Stufe %d", kind, l); apply(l); if (mode() == 0) kind?.let { prefs?.edit()?.putString("bild-$it", "$l|${System.currentTimeMillis()}")?.apply() } } } }

    private fun later(f: () -> Unit) { runCatching { work.execute { runCatching(f).onFailure { Timber.w(it, "Bildstufe") } } } }

    /** Datei geladen oder Bild geändert */
    fun onVideo() = later {
        val g = mpv.getString("video-params/gamma") ?: return@later
        budget()
        val k = (if (g == "pq" || g == "hlg") "hdr" else "sdr") + if ((mpv.getString("video-params/w")?.toIntOrNull() ?: 0) > 2000) "4k" else ""
        if (k == kind) return@later
        kind = k
        val m = mode()
        val start = when {
            m == 1 -> 0
            m == 2 -> 1
            else -> maxOf(saved(k), if (renderer.software) 1 else 0)
        }
        renderer.level = if (m == 1) null else PictureLevel(start)
        apply(start)
    }

    fun speed(v: Float) { speed = v.toDouble(); later { budget() } }

    private fun budget() {
        val fps = mpv.getString("container-fps")?.toDoubleOrNull()?.takeIf { it in 10.0..240.0 } ?: 24.0
        renderer.budgetMs = 1000.0 / (fps * speed.coerceAtLeast(0.25))
    }

    /** nach einer Woche noch einmal schön versuchen – vielleicht lief nur nebenher etwas Schweres */
    private fun saved(k: String): Int = prefs?.getString("bild-$k", null)?.split('|')?.takeIf { it.size == 2 && System.currentTimeMillis() - (it[1].toLongOrNull() ?: 0) < 7 * 86_400_000L }?.get(0)?.toIntOrNull() ?: 0

    private fun apply(l: Int) {
        // ab Stufe 1 gelten dieselben Einstellungen, danach schrumpft nur die Größe
        val simple = if (l > 0) 1 else 0
        if (simple == applied) return
        // der Ausgangszustand von mpv ist schon der schöne – nur beim Zurückschalten neu setzen
        if (applied >= 0 || simple == 1) PictureLevel.options(simple).forEach { (n, v) -> mpv.set(n, v) }
        applied = simple
    }

    fun stop() { renderer.onLevel = null; work.shutdown(); runCatching { work.awaitTermination(1, java.util.concurrent.TimeUnit.SECONDS) } }
}
