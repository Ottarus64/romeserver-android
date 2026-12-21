package at.romeserver.nativ.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Wie breit die App gedacht ist. Handy: schmal (alles wie bisher). Linux: breit (16:9) – Leiste links statt unten,
 * mehr Rand, größere Karten, Lese-Seiten in einer ruhigen Spalte, Blätter als Fenster in der Mitte.
 */
@Immutable
data class RsLayout(
    val wide: Boolean = false,
    /** Seitenrand für Reihen, Überschriften und Raster */
    val pad: Dp = 15.dp,
    /** Faktor für Kartengrößen (Poster, Querkarten) */
    val cards: Float = 1f,
    /** größte Breite von Lese-Seiten (Einstellungen, Listen); auf dem Handy egal */
    val column: Dp = 860.dp,
    /** Breite der Leiste links (nur breit) */
    val rail: Dp = 0.dp,
) {
    companion object {
        val Phone = RsLayout()
        val Wide = RsLayout(wide = true, pad = 44.dp, cards = 1.24f, column = 880.dp, rail = 92.dp)
    }
}

val LocalLayout = staticCompositionLocalOf { RsLayout.Phone }
