package at.romeserver.nativ

import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.data.PersonInfo
import at.romeserver.nativ.data.PersonWork
import at.romeserver.nativ.data.SeerrPersonInfo
import at.romeserver.nativ.data.SeerrRole
import at.romeserver.nativ.feature.person.Job
import at.romeserver.nativ.feature.person.WorkFilter
import at.romeserver.nativ.feature.person.WorkSort
import at.romeserver.nativ.feature.person.Works
import at.romeserver.nativ.ui.Idle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WorksTest {
    private fun r(id: Int, date: String?, vararg jobs: String, rolle: String = "", art: String = "film", genres: List<Int> = emptyList(), jf: String? = null) =
        SeerrRole(art, id, "T$id", date?.take(4), datum = date, jobs = jobs.toList(), rolle = rolle, genres = genres, jf = jf)
    private fun lib(id: String, tmdb: Int?, vararg jobs: String, date: String? = "2000", role: String? = null, series: Boolean = false) =
        PersonWork(MediaCard(id, "Bib $id"), series, tmdb, date, jobs.toList(), role)

    @Test fun zusammenlegen() {
        val all = Works.merge(
            PersonInfo(works = listOf(lib("a", 1, "Director"), lib("b-b", null, "Actor", role = "X"), lib("c", 77, "Director"))),
            SeerrPersonInfo(werke = listOf(r(1, "2010-07-16", "Director", "Actor", rolle = "Mann (voice)"), r(2, "2012-01-01", "Director"), r(3, "2011-01-01", "Actor", rolle = "Y", jf = "bb"), r(1, "2010-01-01", "Actor", art = "serie"))),
        )
        // Film 1 und Serie 1 sind verschiedene Titel, „bb“ wird über die Kennung erkannt, „c“ kennt nur die Bibliothek
        assertEquals(5, all.size)
        val one = all.first { it.card?.id == "a" }
        assertEquals(setOf(Job.REGIE, Job.SCHAUSPIEL), one.jobs); assertEquals("Mann", one.role); assertEquals("Regie · als Mann", one.note); assertEquals("Bib a", one.title)
        assertNotNull(all.first { it.title == "Bib b-b" }.card)
        assertNull(all.first { it.title == "T2" }.card)
        assertEquals(setOf(Job.REGIE), all.first { it.card?.id == "c" }.jobs)
        assertEquals(all.size, all.map { it.key }.toSet().size)
    }

    @Test fun alteRsApi() {
        val all = Works.merge(null, SeerrPersonInfo(rollen = listOf(r(1, "2010-01-01", rolle = "Director"), r(2, "2011-01-01", rolle = "Cobb"), r(3, "2012-01-01", rolle = "Executive Producer"), r(4, "2013-01-01", rolle = "Self"))))
        assertEquals(listOf(setOf(Job.REGIE), setOf(Job.SCHAUSPIEL), setOf(Job.PRODUKTION), setOf(Job.AUFTRITT)), all.map { it.jobs })
    }

    @Test fun filternUndOrdnen() {
        val all = Works.merge(PersonInfo(works = listOf(lib("a", 1))), SeerrPersonInfo(werke = listOf(
            r(1, "2010-07-16", "Director", genres = listOf(18)), r(2, null, "Director"), r(3, "2020-01-01", "Actor", rolle = "Self - Guest", art = "serie"), r(4, "2015-01-01", "Actor", rolle = "Z", art = "serie", genres = listOf(18, 35)),
            r(5, "2016-01-01", "Actor", rolle = "Gast", art = "serie", genres = listOf(10767)),
        )))
        fun ids(f: WorkFilter) = Works.show(all, f).map { it.item?.tmdb ?: 1 }
        // Angekündigtes zuerst; Auftritte als sie selbst nur auf Wunsch
        assertEquals(listOf(2, 4, 1), ids(WorkFilter()))
        assertEquals(listOf(1, 4, 2), ids(WorkFilter(sort = WorkSort.ALT)))
        assertEquals(listOf(3, 5), ids(WorkFilter(job = Job.AUFTRITT)).sorted())
        assertEquals(listOf(4), ids(WorkFilter(series = true)))
        assertEquals(listOf(1), ids(WorkFilter(mine = true)))
        assertEquals(listOf(4, 1), ids(WorkFilter(genre = "Drama")))
        assertEquals(listOf(Job.REGIE, Job.SCHAUSPIEL, Job.AUFTRITT), Works.jobs(all))
        assertEquals("Drama", Works.genres(all).first())
    }

    @Test fun bekanntFuer() {
        fun w(id: Int, votes: Int, vararg jobs: String) = SeerrRole("film", id, "T$id", "2010", poster = "p", jobs = jobs.toList(), stimmen = votes, datum = "2010-01-01")
        val mine = listOf(3, 6).map { PersonWork(MediaCard("b$it", "B$it", imageUrl = "x"), false, it, "2010", listOf("Director")) }
        val all = Works.merge(PersonInfo(works = mine), SeerrPersonInfo(werke = listOf(w(1, 900, "Director"), w(2, 800, "Director"), w(3, 10, "Director"), w(4, 700, "Actor"), w(5, 600, "Director"), w(6, 50, "Director"), w(7, 5, "Director"))))
        assertEquals(Job.REGIE, Works.main(all, "Directing")); assertEquals(Job.REGIE, Works.main(all, null)); assertEquals(Job.SCHAUSPIEL, Works.main(all, "Acting"))
        // Eigenes zuerst (das Bekanntere vorne), dann das Bekannteste, was fehlt; nur die Hauptaufgabe
        assertEquals(listOf(6, 3, 1, 2, 5), Works.known(all, Job.REGIE, 5).map { it.item?.tmdb ?: it.card!!.id.drop(1).toInt() })
        assertEquals(emptyList<Any>(), Works.known(all.take(5), Job.REGIE))
        assertEquals("2010er", Works.decade(all.first())); assertEquals("Angekündigt", Works.decade(all.first { it.card == null }.copy(date = null)))
    }

    @Test fun pause() {
        var t = 1_000L
        val i = Idle(limit = 100) { t }
        i.seen(false); t += 50; i.seen(true); assertEquals(0, i.round)
        i.seen(false); t += 60; i.seen(false); t += 60; i.seen(true); assertEquals(1, i.round)
        t += 500; i.seen(true); assertEquals(1, i.round)
    }
}
