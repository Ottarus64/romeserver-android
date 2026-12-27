package at.romeserver.desktop.player

/**
 * Wie aufwendig das Videobild gerechnet wird. Schafft die Grafik ein Bild nicht in der Zeit, die ihm zusteht, ruckelt es –
 * dann lieber eine Stufe einfacher. Reine Rechnung ohne mpv, damit sie sich prüfen lässt.
 *
 * 0 = schönstes Bild · 1 = einfache Skalierung und HDR-Umrechnung · 2 und 3 = zusätzlich kleiner gerechnet
 */
class PictureLevel(start: Int, private val max: Int = MAX) {
    var level = start.coerceIn(0, max)
        private set
    private var n = 0
    private var sum = 0.0
    private var skip = WARM

    /** Rechenzeit eines Bildes und die Zeit, die es haben darf (beides ms); true = Stufe wurde gerade erhöht */
    fun frame(ms: Double, budget: Double): Boolean {
        // nach Start und Wechsel baut mpv seine Programme neu – das sagt nichts über die Dauer
        if (skip > 0) { skip--; return false }
        sum += ms
        n++
        // hoffnungslos zu langsam: nicht erst eine Sekunde Ruckeln abwarten
        if (n < WINDOW && !(n >= 6 && sum / n > budget * 1.5)) return false
        val busy = sum / n > budget * LIMIT
        n = 0; sum = 0.0
        if (!busy || level >= max) return false
        level++; skip = WARM
        return true
    }

    companion object {
        const val MAX = 3
        private const val WINDOW = 24
        private const val WARM = 6
        /** Luft für die Oberfläche und Schwankungen: mehr als 65 % der Bildzeit ist zu viel */
        private const val LIMIT = 0.65

        /** Einstellungen für mpv: einfach (ab Stufe 1) oder schön */
        fun options(level: Int): Map<String, String> = if (level > 0) mapOf(
            "scale" to "bilinear", "cscale" to "bilinear", "dscale" to "bilinear", "dither" to "no", "correct-downscaling" to "no",
            "linear-downscaling" to "no", "sigmoid-upscaling" to "no", "hdr-compute-peak" to "no",
        ) else mapOf(
            "scale" to "lanczos", "cscale" to "", "dscale" to "hermite", "dither" to "fruit", "correct-downscaling" to "yes",
            "linear-downscaling" to "yes", "sigmoid-upscaling" to "yes", "hdr-compute-peak" to "yes",
        )

        /** in welcher Größe gerechnet wird; den Rest vergrößert die Oberfläche */
        fun size(w: Int, h: Int, level: Int): Pair<Int, Int> {
            val high = when (level) { 2 -> minOf(1080, h * 3 / 4); 3 -> minOf(720, h / 2); else -> h }.coerceAtLeast(minOf(h, 360))
            return if (high >= h) w to h else (w.toLong() * high / h).toInt().coerceAtLeast(2) to high
        }
    }
}
