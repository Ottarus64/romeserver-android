package at.romeserver.nativ.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Wie breit die App gedacht ist. Handy: schmal (alles wie bisher). Linux: breit (16:9) – Leiste links statt unten,
 * mehr Rand, größere Karten, Lese-Seiten in einer ruhigen Spalte, Blätter als Fenster in der Mitte. Am Rechner
 * folgen die Maße dem Fenster ([wide]), damit Poster den Platz füllen, statt in Handygröße nebeneinander zu stehen.
 */
@Immutable
data class RsLayout(
    val wide: Boolean = false,
    /** Seitenrand für Reihen, Überschriften und Raster */
    val pad: Dp = 15.dp,
    /** Faktor für Kartengrößen (Poster, Querkarten) */
    val cards: Float = 1f,
    /** größte Breite von Lese-Seiten (Listen, Verwaltung): wächst mit dem Fenster; auf dem Handy egal */
    val column: Dp = 860.dp,
    /** Breite der Leiste links (nur breit) */
    val rail: Dp = 0.dp,
    /** Leiste mit Beschriftung neben den Zeichen (genug Platz) statt darunter */
    val railWide: Boolean = false,
    /** nutzbare Breite zwischen den Seitenrändern (nur breit) */
    val inner: Dp = 0.dp,
    /** Breite der Querkarten („Weiter ansehen“, Bibliotheken, Anfragen; nur breit) */
    val tile: Dp = 0.dp,
    /** Breite der Bibliotheks-Karten (nur breit): etwas kleiner, eine mehr je Reihe */
    val lib: Dp = 0.dp,
) {
    companion object {
        val Phone = RsLayout()
        /** Abstand der Karten in einer Reihe */
        val GAP = 19.dp

        /** Poster, wie sie am Rechner ungefähr sein sollen – die genaue Breite geht in der Reihe auf */
        private const val POSTER = 165f
        private const val POSTER_SMALL = 152f
        private const val TILE = 305f
        private const val LIB = 246f

        /** Layout für eine Fensterbreite: so viele Poster, dass das letzte angeschnitten ist (zeigt: hier geht es weiter) */
        fun wide(width: Dp): RsLayout {
            val railWide = width >= 1480.dp
            val rail = if (railWide) 212.dp else 92.dp
            val pad = if (width < 1200.dp) 32.dp else 44.dp
            val inner = width - rail - pad * 2
            // so viele ganze Karten, dass die nächste noch ein Stück hereinschaut
            fun fit(want: Float, least: Int): Float {
                val v = (inner.value + GAP.value) / (want + GAP.value)
                val n = v.toInt().coerceAtLeast(least)
                return (inner.value - n * GAP.value) / (n + (v - n).coerceIn(0.3f, 0.85f))
            }
            val poster = fit(if (railWide) POSTER else POSTER_SMALL, 3).coerceIn(140f, 260f)
            return RsLayout(wide = true, pad = pad, cards = poster / POSTER_W, column = (inner.value * 0.84f).coerceIn(1120f, 1480f).dp, rail = rail, railWide = railWide, inner = inner, tile = fit(TILE, 2).coerceIn(240f, 420f).dp, lib = fit(LIB, 3).coerceIn(200f, 340f).dp)
        }

        /**
         * Vergrößerung der ganzen Oberfläche: Am großen Fenster sitzt man nicht näher dran als am Laptop, deshalb
         * wachsen Schrift, Knöpfe und Bilder gemeinsam mit. Im kleinen Fenster (halber Bildschirm, Ecke) schrumpft sie mit,
         * damit weiter gleich viel hineinpasst; ein flaches Fenster zählt wie ein schmaleres. In Stufen, damit nichts zittert.
         */
        fun zoom(width: Dp, percent: Int, height: Dp = Dp.Infinity): Float {
            val w = minOf(width.value, height.value * 2.05f)
            val auto = (if (w < 1366f) 0.35f + 0.65f * w / 1366f else 1f + (w - 1366f) * 0.0003f).coerceIn(0.75f, 1.5f)
            return ((auto * 20f).roundToInt() / 20f) * percent.coerceIn(ZOOMS.first(), ZOOMS.last()) / 100f
        }

        /** Stufen der Einstellung „Größe“ (auch Strg + Plus/Minus) */
        val ZOOMS = listOf(70, 80, 90, 100, 110, 125, 140, 160)
    }
}

val LocalLayout = staticCompositionLocalOf { RsLayout.Phone }
