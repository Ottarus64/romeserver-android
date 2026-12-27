package at.romeserver.nativ

import at.romeserver.nativ.data.CalEntry
import at.romeserver.nativ.data.DlEntry
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.RsDownloads
import at.romeserver.nativ.data.RsRequest
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.feature.requests.WayPart
import at.romeserver.nativ.feature.requests.calView
import at.romeserver.nativ.feature.requests.relevantReleases
import at.romeserver.nativ.feature.requests.way
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** „Meine Anfragen“: Anfragen und Downloads zusammen, jeder Titel nur einmal; Kalender: was hineingehört */
class WayTest {
    private fun rq(id: Int, st: String, tmdb: Int = id, art: String = "film", s: List<Int>? = null) = RsRequest(id, art, "T$tmdb", status = st, tmdb = tmdb, staffeln = s, wann = 1000L * id)
    private fun dl(id: String, z: String, tmdb: Int? = null, art: String = "film", size: Long = 100, rest: Long = 50) = DlEntry(id, "sab", "T$tmdb", art = art, tmdb = tmdb, zustand = z, groesse = size, rest = rest)

    @Test fun anfrageUndDownloadSindEineZeile() {
        val l = way(listOf(rq(1, "laedt")), emptyList(), RsDownloads(eintraege = listOf(dl("a", "laedt", 1))), true, true)
        assertEquals(1, l.size); assertEquals(WayPart.LOAD, l[0].part); assertEquals("50 %", l[0].text); assertEquals(1, l[0].req?.id)
    }

    @Test fun folgenEinerSerieZusammen() {
        val l = way(emptyList(), emptyList(), RsDownloads(eintraege = listOf(dl("a", "laedt", 7, "serie", 100, 0), dl("b", "wartet", 7, "serie", 300, 300))), false, false)
        assertEquals(1, l.size); assertEquals("2 Folgen", l[0].sub); assertEquals(0.25f, l[0].progress!!, 0.001f)
    }

    /** Film 5 und Serie 5 sind bei TMDB zwei verschiedene Titel */
    @Test fun filmUndSerieGleicherNummerBleibenGetrennt() =
        assertEquals(2, way(listOf(rq(1, "genehmigt", 5)), emptyList(), RsDownloads(eintraege = listOf(dl("a", "laedt", 5, "serie"))), true, true).size)

    @Test fun ohneNummerJederFuerSich() = assertEquals(2, way(emptyList(), emptyList(), RsDownloads(eintraege = listOf(dl("a", "laedt"), dl("b", "laedt"))), true, true).size)

    /** neue Staffel wartet auf Genehmigung, während eine andere lädt: beides ist zu sehen */
    @Test fun wartendesGehtNichtUnter() {
        val l = way(listOf(rq(1, "laedt", 9, "serie", listOf(1)), rq(2, "wartet", 9, "serie", listOf(2))), emptyList(), RsDownloads(eintraege = listOf(dl("a", "laedt", 9, "serie"))), true, true)
        assertEquals(listOf(WayPart.NEED, WayPart.LOAD), l.map { it.part }); assertTrue(l[0].decide)
    }

    @Test fun problemeNurFuerDenDerEtwasTunKann() {
        val open = listOf(rq(1, "wartet"), rq(2, "fehler")); val d = RsDownloads(eintraege = listOf(dl("a", "haengt", 3)))
        assertEquals(3, way(open, emptyList(), d, true, true).count { it.part == WayPart.NEED })
        val plain = way(open, emptyList(), d, false, false)
        assertTrue(plain.none { it.part == WayPart.NEED || it.decide || it.retry }); assertEquals(3, plain.size)
    }

    @Test fun fertigesNurEinmalUndNeuestesZuerst() {
        val now = System.currentTimeMillis()
        val l = way(emptyList(), listOf(rq(1, "verfuegbar"), rq(2, "verfuegbar")), RsDownloads(verlauf = listOf(dl("h", "fertig", 1).copy(wann = now), dl("i", "fertig", 8).copy(wann = now - 1000))), true, true)
        assertEquals(listOf(1, 8, 2), l.map { it.tmdb }); assertTrue(l.all { it.part == WayPart.DONE && it.progress == null })
    }

    @Test fun wartendesOhneLeerenBalken() = assertNull(way(emptyList(), emptyList(), RsDownloads(eintraege = listOf(dl("a", "wartet", 1, rest = 100))), true, true)[0].progress)

    private fun neu(i: Int, t: String, lang: String? = "en", pop: Double = 50.0, art: String = "film", g: List<Int> = listOf(28)) = SeerrItem(art, i, t, poster = "p", hinter = "h", beliebt = pop, genres = g, sprache = lang)

    @Test fun kalenderOhneFremdeSchriftUndAnime() {
        val l = listOf(neu(1, "Shrek 5"), neu(2, "哪吒之魔童闹海", "en"), neu(3, "Ne Zha", "zh"), neu(4, "Dämonenjäger", "ja", g = listOf(16)), neu(5, "Игра", null), neu(6, "Unbekanntes", pop = 0.5), neu(7, "Tour-Film", g = listOf(10402)))
        assertEquals(listOf(1), relevantReleases(l, emptyList()).map { it.tmdb })
    }

    @Test fun kinoZeigtVielAllesNurDasGroesste() {
        val films = (1..60).map { CalEntry("n$it", Kind.OTHER, "F$it", "Kinostart", null, java.time.LocalDate.now(), tmdb = it, art = "film", item = neu(it, "F$it"), top = it <= 10) }
        val mine = CalEntry("e", Kind.EPISODE, "Serie", "S1:E1", null, java.time.LocalDate.now())
        val all = films + mine
        assertEquals(60, calView(all, "kino").size); assertEquals(11, calView(all, "").size); assertEquals(listOf(mine), calView(all, "meine")); assertFalse(calView(all, "neu").isNotEmpty())
    }
}
