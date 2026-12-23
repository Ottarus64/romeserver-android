package at.romeserver.nativ

import at.romeserver.nativ.data.*
import org.junit.Assert.*
import org.junit.Test

/** Was gemeldet wird – und vor allem, was nicht */
class NewsTest {
    private fun r(id: Int, st: String, art: String = "film") = RsRequest(id = id, art = art, titel = "T$id", status = st, eigen = true, staffeln = if (art == "serie") listOf(2) else null)
    private val now = 1_000_000_000_000L
    private fun ep(s: String, added: Long) = NextEpisode("e$s", s, "Serie $s", 2, 4, "Woe's Hollow", added, null, null)

    @Test fun erstesMalStill() {
        assertTrue(NewsRules.arrived(NewsState(), listOf(r(1, "verfuegbar"))).isEmpty())
        // Folgen schon gelesen, Anfragen noch nie: trotzdem still
        assertTrue(NewsRules.arrived(NewsState(t = now, serien = emptySet()), listOf(r(1, "verfuegbar"))).isEmpty())
        assertTrue(NewsRules.fresh(NewsState(), listOf(ep("a", now))).isEmpty())
    }

    @Test fun angekommen() {
        val old = NewsState(eigen = mapOf(5 to "laedt", 6 to "verfuegbar", 7 to "da"), t = now)
        val l = listOf(r(5, "verfuegbar"), r(6, "verfuegbar"), r(7, "verfuegbar"), r(8, "verfuegbar"), r(3, "verfuegbar"))
        assertEquals(listOf(5, 8), NewsRules.arrived(old, l).map { it.id })
        val n = NewsRules.remember(old, l, NewsRules.arrived(old, l))
        assertTrue(NewsRules.arrived(old.copy(eigen = n), l).isEmpty())
    }

    @Test fun teilweiseNurWennVorherNichtsDaWar() {
        val old = NewsState(eigen = mapOf(5 to "wartet"), t = now)
        // 9: neue Staffel einer Serie, die es schon gibt – Seerr sagt sofort „teilweise“
        val l = listOf(r(5, "teilweise", "serie"), r(9, "teilweise", "serie"))
        assertEquals(listOf(5), NewsRules.arrived(old, l).map { it.id })
        val st = old.copy(eigen = NewsRules.remember(old, l, NewsRules.arrived(old, l)))
        // später vollständig: 5 wurde schon gemeldet, 9 jetzt zum ersten Mal
        assertEquals(listOf(9), NewsRules.arrived(st, listOf(r(5, "verfuegbar", "serie"), r(9, "verfuegbar", "serie"))).map { it.id })
    }

    @Test fun neueFolgeNurFuerFertigGeschautes() {
        val old = NewsState(serien = setOf("offen"), t = now)
        assertEquals(listOf("neu"), NewsRules.fresh(old, listOf(ep("offen", now + 5), ep("neu", now + 5), ep("alt", now - 9 * 86_400_000L))).map { it.seriesId })
        // eben selbst weitergeschaut → keine Meldung; Folge kam erst nach dem Schauen dazu → doch
        assertTrue(NewsRules.watchedInto(ep("a", now - 500), now + 100, now))
        assertFalse(NewsRules.watchedInto(ep("a", now + 200), now + 100, now))
        assertFalse(NewsRules.watchedInto(ep("a", now + 200), null, now))
    }

    @Test fun texte() {
        assertEquals("S2:E4 · Woe's Hollow", NewsRepo.episode(ep("a", now)).text)
        assertEquals("S2:E4", NewsRepo.episode(ep("a", now).copy(title = "Folge 4")).text)
        assertEquals("Anna möchte Dune", NewsRepo.wish(RsRequest(titel = "Dune", von = RsVon("Anna"), jahr = "2026")).title)
        assertEquals("Film · 2026", NewsRepo.wish(RsRequest(titel = "Dune", von = RsVon("Anna"), jahr = "2026")).text)
        assertTrue(NewsRules.quiet(23) && NewsRules.quiet(3) && !NewsRules.quiet(8))
    }

    @Test fun ziele() {
        assertTrue(Links.route("play/ab12") is at.romeserver.nativ.ui.Route.Player)
        assertEquals(at.romeserver.nativ.ui.Route.Seerr("serie", 12), Links.route("/seerr/serie/12"))
        assertNull(Links.route("film/../x")); assertNull(Links.route("egal"))
    }

    @Test fun schreibweise() {
        assertEquals(listOf("49 min", "2 h", "2 h 17 min"), listOf(49, 120, 137).map(::dauer))
        assertEquals("S2:E3 · Der lange Weg", folgenCode("S02E03 · Der lange Weg"))
        assertEquals("S10:E12", folgenCode("S10E12"))
    }


    @Test fun introWovor() {
        assertEquals(listOf(true, false, true, false), IntroFor.entries.map { it.allows(episode = true) })
        assertEquals(listOf(true, true, false, false), IntroFor.entries.map { it.allows(episode = false) })
    }

    /** Jellyfin führt ein Gerät je Benutzer einzeln, mit derselben Nummer – doppelt in der Liste stürzte die Seite ab */
    @Test fun geraetNurEinmal() {
        fun d(id: String, user: String?, last: Long, app: String = "Romeserver 2.0") = DeviceUi(id, "Handy", app, user, last, false)
        val l = mergeDevices(listOf(d("a", "Romeo", 5), d("b", "Max", 9), d("a", "Anna", 7, "Romeserver 2.1"), d("a", "Romeo", 1), d("", null, 0), d("", null, 0)))
        assertEquals(listOf("b", "a", ""), l.map { it.id })
        assertEquals("Anna, Romeo", l[1].user); assertEquals("Romeserver 2.1", l[1].app)
    }
}
