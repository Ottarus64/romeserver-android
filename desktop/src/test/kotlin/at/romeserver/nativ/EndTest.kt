package at.romeserver.nativ

import androidx.compose.ui.geometry.Offset
import at.romeserver.nativ.player.EndGate
import at.romeserver.nativ.player.EndSpot
import at.romeserver.nativ.player.shownVideo
import at.romeserver.nativ.ui.BarScroll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ende einer Folge: wann das Bild klein wird und wohin; dazu die Regel der Leiste */
class EndTest {
    @Test fun folge() {
        val g = EndGate()
        assertFalse(g.open("a", inCredits = false, ended = false, hasNext = true, hasIdeas = false))
        g.credits("a")
        assertTrue(g.open("a", true, false, true, false))
        // Abspann vorbei, Folge läuft noch ein paar Sekunden: bleibt stehen
        assertTrue(g.open("a", false, false, true, false))
        // Abspann ansehen: groß, und erst ganz am Ende wieder die Übersicht
        g.watchCredits("a")
        assertFalse(g.open("a", true, false, true, false)); assertTrue(g.open("a", false, true, true, false))
        // die nächste Folge beginnt von vorne
        assertFalse(g.open("b", false, false, true, false))
    }

    @Test fun film() {
        val g = EndGate(); g.credits("f")
        assertTrue(g.open("f", true, false, false, true))
        // Szene nach dem Abspann: das Bild geht wieder auf
        assertFalse(g.open("f", false, false, false, true)); assertTrue(g.open("f", false, true, false, true))
        // weder Folge noch Vorschläge (offline): nichts verdecken
        assertFalse(g.open("f", true, true, false, false))
    }

    @Test fun platz() {
        for ((w, h) in listOf(915f to 412f, 640f to 360f, 1280f to 720f, 1920f to 1080f, 3440f to 1440f, 600f to 960f, 412f to 915f)) for (a in listOf(4f / 3, 16f / 9, 2.39f)) {
            val s = EndSpot.of(w, h, a, 24f)
            assertEquals("$w x $h, $a", a, s.video.width / s.video.height, 0.01f)
            assertTrue("$w x $h, $a: $s", s.video.left >= 0 && s.video.top >= 0 && s.video.right <= w && s.video.bottom + 44 <= h)
            assertTrue("Inhalt $w x $h, $a: $s", s.content.width >= 250 && s.content.right <= w && s.content.bottom <= h && (s.content.left >= s.video.right || s.content.top >= s.video.bottom))
        }
        val v = shownVideo(915f, 412f, 16f / 9f, false)
        assertEquals(412f, v.height, 0.1f); assertEquals(16f / 9f, v.width / v.height, 0.01f); assertEquals(915f, shownVideo(915f, 412f, 1f, true).width, 0f)
    }

    @Test fun leiste() {
        fun BarScroll.zieh(dy: Float) = onPostScroll(Offset(0f, dy), Offset.Zero, androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput)
        val b = BarScroll(2f)
        b.zieh(-5000f); assertTrue("Hauptseite: bleibt", b.visible)
        b.fixed = false
        b.zieh(-150f); assertTrue("kleiner Wischer", b.visible)
        b.zieh(-60f); assertFalse(b.visible)
        b.zieh(40f); assertTrue(b.visible)
    }
}
