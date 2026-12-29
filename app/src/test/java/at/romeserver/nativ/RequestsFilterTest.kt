package at.romeserver.nativ

import at.romeserver.nativ.data.Score
import at.romeserver.nativ.data.SeerrEpisode
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrSeason
import at.romeserver.nativ.data.SeerrSeasonInfo
import at.romeserver.nativ.feature.requests.ForYou
import at.romeserver.nativ.feature.requests.bestOf
import at.romeserver.nativ.feature.requests.firstSeason
import at.romeserver.nativ.feature.requests.near
import at.romeserver.nativ.feature.requests.rankOf
import at.romeserver.nativ.feature.requests.rated
import at.romeserver.nativ.feature.requests.score
import at.romeserver.nativ.feature.settings.SettingsPage
import at.romeserver.nativ.feature.settings.findSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fernes bleibt aus allen Listen, die von selbst entstehen; Bestbewertet folgt IMDb */
class RequestsFilterTest {
    private fun x(id: Int, t: String = "Titel $id", v: Int = 8000, r: Double = 8.0, lang: String? = "en", orig: String? = null, g: List<Int> = listOf(18), art: String = "film") =
        SeerrItem(art = art, tmdb = id, titel = t, jahr = "2020", poster = "p", bewertung = r, stimmen = v, sprache = lang, original = orig, genres = g)

    private val far = listOf(
        x(1, "哪吒之魔童闹海", lang = "zh", v = 900), x(2, "哪吒之魔童闹海", lang = null, v = 90_000), x(3, "鬼滅の刃", lang = "en", v = 90_000),
        x(4, "Der Mondkaiser", lang = "zh", v = 1800), x(5, "Der Mondkaiser", lang = null, orig = "月亮皇帝", v = 1800),
    )

    @Test fun farStaysOut() {
        far.forEach { assertFalse("${it.titel} ${it.sprache}", ForYou.familiar(it)) }
        assertTrue("Parasite kennen alle", ForYou.familiar(x(6, "Parasite", lang = "ko", v = 18_000)))
        assertTrue(ForYou.familiar(x(7, "Das Boot", lang = "de", v = 200)))
        assertEquals(listOf(7), rankOf(far + x(7), emptyList(), "film").map { it.tmdb })
        assertTrue(bestOf(far + (10..30).map { x(it) }).none { it.tmdb < 10 })
    }

    @Test fun similarKeepsHome() {
        assertEquals(listOf(7, 8, 9, 10, 11), near(far + (7..11).map { x(it) }).map { it.tmdb })
        assertEquals("zu einem chinesischen Titel gehört Chinesisches", 6, near(far + x(7)).size)
    }

    @Test fun bestFollowsImdb() {
        val l = (1..12).map { x(it, r = 7.5 + it * 0.05, v = 9000) }
        assertEquals("ohne IMDb gilt TMDB", 12, bestOf(l).first().tmdb)
        val s = l.associate { "film${it.tmdb}" to Score(9.2 - it.tmdb * 0.05, 900_000) } + ("film12" to Score(9.6, 1200))
        val b = bestOf(l, scores = s)
        assertEquals(1, b.first().tmdb)
        assertTrue("wenige Stimmen drängeln sich nicht vor", b.none { it.tmdb == 12 })
    }

    @Test fun sameNumberEverywhere() {
        val f = x(1, r = 7.1)
        assertEquals(8.3, f.score(mapOf("film1" to Score(8.3, 10)))!!, 0.0)
        assertEquals("bei IMDb unbekannt", 7.1, f.score(mapOf("film1" to Score(null)))!!, 0.0)
        assertNull(x(2, v = 3).score(emptyMap()))
    }

    @Test fun episodeMarks() {
        val i = SeerrSeasonInfo(1, folgen = listOf(SeerrEpisode(1, wert = 1.0), SeerrEpisode(2, wert = 7.7), SeerrEpisode(3, wert = 1.0)))
        assertEquals(listOf(8.2, 7.7, null), rated(i, mapOf(1 to 8.2)).folgen.map { it.wert })
    }

    @Test fun seasonToStart() {
        val a = SeerrSeason(1, folgen = 9, st = "verfuegbar"); val b = SeerrSeason(2, folgen = 7); val c = SeerrSeason(3)
        assertEquals("was noch fehlt", 2, firstSeason(listOf(a, b, c)))
        assertEquals(1, firstSeason(listOf(SeerrSeason(0, folgen = 3), a.copy(st = ""), b)))
        assertEquals(1, firstSeason(listOf(a, c)))
    }

    /** eine Woche lang täglich oben: höchstens gut ein Fünftel weniger – ein 8,5er fällt nicht hinter Mittelmaß */
    @Test fun tiredIsGentle() {
        var seen = 0.0; repeat(7) { seen = seen * 0.5 + 1 }
        assertTrue(ForYou.tired(seen) > 0.77)
        assertEquals(1.0, ForYou.tired(0.0), 0.0)
    }

    @Test fun settingsAreFound() {
        assertEquals(SettingsPage.PLAY, findSettings("abspann").first().page)
        assertEquals(SettingsPage.PLAY, findSettings("doppel").first().page)
        assertEquals("Aussehen der Untertitel", findSettings("untertitel größe").single().title)
        assertTrue(findSettings("xyz").isEmpty())
    }
}
