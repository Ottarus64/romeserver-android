package at.romeserver.nativ

import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.feature.requests.ForYou
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Empfehlungen: Obskures und Uraltes ohne viele Stimmen fällt weg, Bekanntes zählt voll */
class ForYouRulesTest {
    private fun x(y: String, r: Double, v: Int, st: String = "") = SeerrItem(tmdb = 1, titel = "x", jahr = y, poster = "p", bewertung = r, stimmen = v, status = st)

    @Test fun obscureOut() = assertFalse(ForYou.fine(x("2020", 7.0, 120), emptySet(), 2026))
    @Test fun oldNeedsFame() {
        assertFalse(ForYou.fine(x("1925", 7.5, 900), emptySet(), 2026))
        assertTrue(ForYou.fine(x("1972", 8.7, 20000), emptySet(), 2026))
    }
    @Test fun knownIn() = assertTrue(ForYou.fine(x("2019", 7.2, 2500), emptySet(), 2026))
    @Test fun requestedOut() = assertFalse(ForYou.fine(x("2019", 7.2, 2500, "wartet"), emptySet(), 2026))
    @Test fun fameScale() {
        assertEquals(0.0, ForYou.fame(150), 0.001)
        assertEquals(1.0, ForYou.fame(100_000), 0.001)
        assertTrue(ForYou.fame(3000) in 0.6..0.85)
    }
}
