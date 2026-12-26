package at.romeserver.nativ

import androidx.compose.ui.unit.dp
import at.romeserver.nativ.design.POSTER_W
import at.romeserver.nativ.design.RsLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Maße der Rechner-App: folgen dem Fenster, ohne dass Poster winzig oder riesig werden */
class LayoutTest {
    @Test fun posterBleibenGrossGenug() {
        var w = 960
        while (w <= 3840) {
            val z = RsLayout.zoom(w.dp, 100)
            val l = RsLayout.wide((w / z).dp)
            val p = POSTER_W * l.cards
            assertTrue("$w: Poster $p", p in 140f..260f)
            assertTrue("$w: mindestens drei Poster", l.inner.value >= 3 * p + 2 * RsLayout.GAP.value)
            w += 40
        }
    }

    @Test fun waechstMitDemFenster() {
        assertEquals(1f, RsLayout.zoom(1366.dp, 100), 0f)
        assertTrue(RsLayout.zoom(2048.dp, 100) > RsLayout.zoom(1600.dp, 100))
        assertEquals(1.25f, RsLayout.zoom(1366.dp, 125), 0.001f)
    }

    @Test fun kleinesFensterSchrumpftMit() {
        val klein = RsLayout.zoom(960.dp, 100, 600.dp)
        assertTrue("$klein", klein in 0.75f..0.85f)
        // flach über die ganze Breite: zählt wie schmaler; ein gewöhnliches 16:9-Fenster nicht
        assertTrue(RsLayout.zoom(1920.dp, 100, 500.dp) < 1f)
        assertEquals(RsLayout.zoom(1920.dp, 100), RsLayout.zoom(1920.dp, 100, 1080.dp), 0f)
    }

    @Test fun gemerkteFenstergroesse() {
        val normal = androidx.compose.ui.unit.DpSize(1800.dp, 1012.dp); val schirm = androidx.compose.ui.unit.DpSize(2560.dp, 1440.dp)
        fun s(w: Int, h: Int) = at.romeserver.desktop.DesktopWindow.sane(androidx.compose.ui.unit.DpSize(w.dp, h.dp), normal, schirm)
        assertEquals(normal, s(2263, 1369))
        assertEquals(normal, s(0, 0))
        assertEquals(androidx.compose.ui.unit.DpSize(1280.dp, 1300.dp), s(1280, 1300))
    }
}
