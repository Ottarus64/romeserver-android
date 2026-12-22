package at.romeserver.nativ

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import at.romeserver.nativ.design.LocalLayout
import at.romeserver.nativ.design.RsLayout
import at.romeserver.nativ.feature.detail.DetailContent
import at.romeserver.nativ.feature.detail.DetailState
import org.junit.Test

/** Detailseiten am Handy (Maße wie ein großes Pixel, 450 × 1002 dp): die Beschreibung schließt unten mit „Mehr anzeigen“ ab */
class FitShots : DesktopShots() {
    private fun phone(name: String, c: @Composable () -> Unit) = shot(name, w = 900, h = 2004, scale = 2f) { CompositionLocalProvider(LocalLayout provides RsLayout.Phone) { c() } }
    private fun d(name: String, d: at.romeserver.nativ.data.Detail) = phone(name) { DetailContent(DetailState(detail = d, season = 0, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {}) }
    private val text = (movie.overview.orEmpty() + " ").repeat(3)

    @Test fun ohne() = d("p01-ohne-alles", movie.copy(tagline = null, overview = text, progress = null))
    @Test fun balken() = d("p02-mit-balken", movie.copy(tagline = null, overview = text))
    @Test fun alles() = d("p03-balken-und-spruch", movie.copy(overview = text))
    @Test fun lang() = d("p04-langer-spruch", movie.copy(tagline = "Die Zeit läuft ab, und niemand weiß, in welche Richtung sie diesmal läuft", overview = text))
    @Test fun kurz() = d("p05-kurzer-text", movie.copy(tagline = null, overview = "Ein kurzer Text."))
    @Test fun serie() = d("p06-serie", series.copy(overview = text))

    @Test fun sammlungKlein() = shot("p07-sammlung", w = 900, h = 3600, scale = 2f) { CompositionLocalProvider(LocalLayout provides RsLayout.Phone) { DetailContent(sammlungState, "", null, {}, {}, {}, {}, {}, {}, {}) } }
    @Test fun sammlungBreit() = shot("p08-sammlung-breit", w = 1920, h = 1500) { DetailContent(sammlungState, "", null, {}, {}, {}, {}, {}, {}, {}) }
    @Test fun bibliothek() = phone("p09-bibliothek") { at.romeserver.nativ.feature.library.LibraryContent("Filme", at.romeserver.nativ.feature.library.LibraryState(items = sammlung.members!!, loading = false), {}, {}, {}) }

    /** alle zwölf Stimmungen: Knopf, Schrift, Nebenknopf */
    @Test fun stimmungen() = shot("p10-stimmungen", w = 900, h = 1500, scale = 2f) {
        val base = at.romeserver.nativ.design.Rs.colors
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier) {
            tones().forEach { m ->
                CompositionLocalProvider(at.romeserver.nativ.design.LocalRsColors provides base.withMood(m)) {
                    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp), modifier = androidx.compose.ui.Modifier.padding(8.dp)) {
                        at.romeserver.nativ.design.PlayButton("Fortsetzen", Icons.Rounded.PlayArrow) {}
                        at.romeserver.nativ.design.CircleButton(Icons.Rounded.Check, "") {}
                        at.romeserver.nativ.design.RsText("Mehr anzeigen", at.romeserver.nativ.design.Rs.type.button, at.romeserver.nativ.design.Rs.colors.accentText)
                    }
                }
            }
        }
    }

    @Test fun stimmungLesbar() = tones().forEach { m ->
        val k = { a: Color, b: Color -> (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f) }
        org.junit.Assert.assertTrue("Knopf ${k(m.on, m.fill)}", k(m.on, m.fill) >= 4.4f)
    }

    /** einfarbige Bilder rund um den Farbkreis durch die echte Erkennung */
    private fun tones() = (0 until 360 step 15).mapNotNull { h ->
        val c = java.awt.Color.getHSBColor(h / 360f, 0.75f, 0.8f)
        at.romeserver.nativ.design.Mood.of(List(64) { at.romeserver.nativ.design.Mood.Px(c.red, c.green, c.blue, 1.0) })
    }.distinctBy { it.fill }
}
