package at.romeserver.nativ

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import at.romeserver.nativ.design.Palette
import at.romeserver.nativ.design.Status
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wächter: Schrift auf jedem Akzent und auf jedem Hintergrund bleibt gut lesbar (WCAG AA, 4,5 : 1) */
class FarbTest {
    private fun k(a: Color, b: Color): Float { val x = a.luminance(); val y = b.luminance(); return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f) }

    @Test fun akzente() = Palette.accents.forEach { a ->
        println("${a.name}: Knopf ${k(a.on, a.fill)}")
        assertTrue("${a.name}: Schrift auf dem Knopf ${k(a.on, a.fill)}", k(a.on, a.fill) >= 4.5f)
        Palette.grounds.forEach { g -> assertTrue("${a.name} auf ${g.label}: ${k(a.text, g.surface2)}", k(a.text, g.surface2) >= 4.5f) }
    }

    @Test fun bedeutungen() {
        Palette.grounds.forEach { g -> listOf(Status.good, Status.warn, Status.bad, Status.info).forEach { assertTrue("${g.label} $it ${k(it, g.surface)}", k(it, g.surface) >= 4.5f) } }
        assertTrue(k(Color.White, Status.badFill) >= 4.5f)
        (0 until 360 step 15).forEach { assertTrue("Zeichen $it", k(Color.White, Palette.tile(it)) >= 3f) }
    }
}
