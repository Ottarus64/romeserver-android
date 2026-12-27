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

    // Fernes und Anime nur, wenn es sehr viele kennen
    @Test fun animeOut() {
        val a = SeerrItem(tmdb = 2, titel = "Frieren", jahr = "2023", poster = "p", bewertung = 8.9, stimmen = 900, genres = listOf(16, 10765), sprache = "ja")
        assertTrue(ForYou.isAnime(a))
        assertFalse(ForYou.fine(a, emptySet(), 2026))
    }
    @Test fun scriptDetectsFar() {
        val k = SeerrItem(tmdb = 3, titel = "너의 그라운드", poster = "p")
        assertTrue(ForYou.farAway(k))
        assertFalse(ForYou.farAway(SeerrItem(tmdb = 4, titel = "Dexter", poster = "p", sprache = "en")))
    }
    @Test fun calendarKeepsRelevant() {
        val l = listOf(
            SeerrItem(art = "film", tmdb = 10, titel = "Avengers", poster = "p", hinter = "h", beliebt = 300.0, genres = listOf(28), sprache = "en"),
            SeerrItem(art = "serie", tmdb = 11, titel = "スピリットサークル", poster = "p", hinter = "h", beliebt = 40.0, genres = listOf(16), sprache = "ja"),
            SeerrItem(art = "serie", tmdb = 12, titel = "Love Island", poster = "p", hinter = "h", beliebt = 50.0, genres = listOf(10764), sprache = "en"),
            SeerrItem(art = "film", tmdb = 13, titel = "Kaum beachtet", poster = "p", hinter = "h", beliebt = 1.2, genres = listOf(18), sprache = "en"),
            SeerrItem(art = "film", tmdb = 14, titel = "Ohne Poster", hinter = "h", beliebt = 90.0, genres = listOf(18), sprache = "en"),
        )
        assertEquals(listOf(10), at.romeserver.nativ.feature.requests.relevantReleases(l, emptyList()).map { it.tmdb })
    }

    // neue Titel mit wenigen Stimmen: die Bewertung zählt erst, wenn genug abgestimmt haben
    @Test fun newFewVotesOut() {
        assertFalse(ForYou.fine(x("2026", 7.4, 350), emptySet(), 2026))
        assertTrue(ForYou.fine(x("2026", 7.9, 900), emptySet(), 2026))
    }
    @Test fun realityOut() = assertFalse(ForYou.fine(SeerrItem(tmdb = 9, titel = "Love Island", jahr = "2024", poster = "p", bewertung = 7.5, stimmen = 3000, genres = listOf(10764)), emptySet(), 2026))
}
