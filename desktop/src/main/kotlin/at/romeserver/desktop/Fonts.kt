package at.romeserver.desktop

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

/**
 * Roboto wie am Handy (dieselbe Android-Fassung, auf die Stärke-Achse reduziert): eine Datei für alle Stärken,
 * so gibt es echtes Halbfett (600) statt des nächstliegenden Fetts.
 */
object Fonts {
    fun roboto(): FontFamily {
        val up = res("/fonts/Roboto-wght.ttf")
        val it = res("/fonts/Roboto-Italic-wght.ttf")
        val fonts = (1..9).flatMap { i ->
            val w = i * 100
            listOf(
                Font("Roboto-$w", up, FontWeight(w), FontStyle.Normal, FontVariation.Settings(FontVariation.weight(w))),
                Font("Roboto-Italic-$w", it, FontWeight(w), FontStyle.Italic, FontVariation.Settings(FontVariation.weight(w))),
            )
        }
        return FontFamily(fonts)
    }

    private fun res(path: String): ByteArray = Fonts::class.java.getResourceAsStream(path)!!.use { it.readBytes() }
}
