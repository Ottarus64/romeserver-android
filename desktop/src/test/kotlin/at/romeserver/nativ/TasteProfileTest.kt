package at.romeserver.nativ

import at.romeserver.nativ.data.NopeStore
import at.romeserver.nativ.data.ReqSpot
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.feature.requests.Chooser
import at.romeserver.nativ.feature.requests.Facts
import at.romeserver.nativ.feature.requests.ForYou
import at.romeserver.nativ.feature.requests.Nope
import at.romeserver.nativ.feature.requests.Pick
import at.romeserver.nativ.feature.requests.RequestsTop
import at.romeserver.nativ.feature.requests.TasteProfile
import at.romeserver.nativ.feature.requests.Themes
import at.romeserver.nativ.feature.requests.Watched
import at.romeserver.nativ.feature.requests.plain
import at.romeserver.nativ.feature.requests.plainGenres
import at.romeserver.nativ.feature.requests.split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** „Für dich“: ein einzelner Film bestimmt nichts, Themen sind gedeckelt, „Nicht interessiert“ wirkt */
class TasteProfileTest {
    private fun x(id: Int, genres: List<Int>, art: String = "film", y: String = "2021", r: Double = 7.8, v: Int = 6000, title: String = "Titel$id") =
        SeerrItem(art = art, tmdb = id, titel = title, jahr = y, poster = "p", hinter = "h", bewertung = r, stimmen = v, genres = genres, text = "Ein Mann und die Suche nach dem, was war.")
    private fun w(id: Int, title: String, genres: List<String>, tags: List<String> = emptyList(), art: String = "film", weight: Double = 1.0, regie: List<String> = emptyList(), reihe: Int? = null) = Watched(art, id, title, genres, tags, regie, weight, reihe)

    private val oppenheimer = w(1, "Oppenheimer", listOf("Drama", "History"), listOf("world war ii", "atomic bomb", "based on novel or book"), regie = listOf("Christopher Nolan"))
    /** gemischter Verlauf: viel Krimi und Science-Fiction, dazu ein einziger Kriegsfilm */
    private val history = listOf(oppenheimer) +
        (10..19).map { w(it, "Krimi$it", listOf("Crime", "Thriller"), listOf("detective", "small town", "corruption")) } +
        (20..29).map { w(it, "SciFi$it", listOf("Science Fiction"), listOf("space", "artificial intelligence", "memory loss"), art = if (it % 2 == 0) "serie" else "film") } +
        (30..34).map { w(it, "Komödie$it", listOf("Comedy"), listOf("friendship")) }

    @Test fun onlyTwoWarFilms() {
        val me = TasteProfile(history)
        // Oppenheimer liefert zwanzig Kriegsfilme, die anderen Titel je eigene Vorschläge
        val war = (100 until 120).map { x(it, listOf(10752, 36, 18), r = 8.3, v = 15000) }
        val crime = (200 until 215).map { x(it, listOf(80, 53)) }
        val sf = (300 until 315).map { x(it, listOf(10765), art = "serie") }
        val fun1 = (400 until 410).map { x(it, listOf(35)) }
        val near = Chooser.near(listOf(oppenheimer to war, history[1] to crime, history[2] to crime.reversed(), history[11] to sf, history[12] to sf.shuffled(Random(1)), history[21] to fun1))
        val picks = (war + crime + sf + fun1).map { i ->
            val g = i.plain()
            val f = Facts(tags = if (i in war) listOf("world war ii") else listOf("friendship"))
            Pick(i, Chooser.score(i, near[i.art + i.tmdb], f, me, 2026), Themes.of(f.tags, g), f, null)
        }
        val out = Chooser.choose(picks)
        assertEquals(20, out.size)
        assertTrue("höchstens zwei Kriegsfilme", out.count { "Krieg" in it.themes } <= 2)
        // und ganz vorn steht, was wirklich oft geschaut wird
        assertTrue(out.take(5).none { "Krieg" in it.themes })
    }

    @Test fun oneSourceStaysUnderHalf() {
        val l = listOf(x(5, listOf(18)))
        assertTrue(Chooser.near(listOf(oppenheimer to l)).values.single().sim <= 0.5)
        val two = Chooser.near(listOf(oppenheimer to l, history[5] to l)).values.single()
        assertTrue(two.sim > 0.6); assertEquals(2, two.from.size)
    }

    @Test fun genreNeedsMoreThanOneTitle() {
        val me = TasteProfile(history)
        assertTrue(me.genreFit(setOf("Historie")) < me.genreFit(setOf("Krimi")) * 0.35)
        // ein Schlagwort aus einem einzigen Titel zählt nicht
        assertNull(me.tag["atomic bomb"])
        assertTrue(me.tagFit(listOf("detective")) > 0.2)
    }

    @Test fun genreCountsAgainstLibrary() {
        // jeder zweite Film der Bibliothek ist Drama: dass viel Drama geschaut wurde, sagt dann wenig
        val seen = (1..10).map { w(it, "D$it", listOf("Drama")) } + (11..20).map { w(it, "K$it", listOf("Crime")) }
        val lib = List(80) { setOf("Drama") } + List(10) { setOf("Krimi") } + List(10) { setOf("Komödie") }
        val me = TasteProfile(seen, lib)
        assertTrue(me.genre.getValue("Krimi") > me.genre.getValue("Drama"))
    }

    @Test fun seedsAreSpread() {
        val s = TasteProfile(history + (50..60).map { w(it, "Potter$it", listOf("Fantasy"), listOf("wizard"), reihe = 7, weight = 1.3) }).seeds(12, Random(3))
        assertTrue("eine Filmreihe füllt nicht alles", s.count { it.reihe == 7 } <= 2)
        assertTrue(s.flatMap { plainGenres(it.genres) }.toSet().size >= 4)
    }

    @Test fun weightsLevelled() = assertTrue(TasteProfile.level(history + w(99, "Dauerschleife", listOf("Drama"), weight = 40.0)).maxOf { it.weight } <= 2.5)

    @Test fun reasons() {
        val me = TasteProfile(history + w(2, "Inception", listOf("Science Fiction"), regie = listOf("Christopher Nolan")) + w(3, "Tenet", listOf("Action"), regie = listOf("Christopher Nolan"), weight = 1.6))
        val i = x(700, listOf(878), title = "Interstellar")
        assertEquals("Regie: Christopher Nolan, wie bei „Tenet“", Chooser.why(i, null, Facts(regie = listOf("Christopher Nolan")), me))
        val near = Chooser.near(listOf(history[1] to listOf(i), history[11] to listOf(x(1, listOf(18)), i)))["film700"]
        assertEquals("Passt zu „Krimi10“ und „SciFi20“", Chooser.why(i, near, null, me))
    }

    @Test fun capsPerDirectorAndSeries() {
        val l = (1..6).map { Pick(x(it, listOf(it)), 9.0 - it, emptySet(), Facts(regie = listOf("Immer Dieselbe")), null) } +
            (10..13).map { Pick(x(it, listOf(it)), 2.0, emptySet(), Facts(reihe = 5), null) } + listOf("Dune", "Dune: Part Two").mapIndexed { i, t -> Pick(x(20 + i, listOf(20 + i), title = t), 1.0, emptySet(), null, null) }
        val out = Chooser.choose(l)
        assertEquals(2, out.count { it.facts?.regie?.isNotEmpty() == true })
        assertEquals(1, out.count { it.facts?.reihe == 5 })
        assertEquals(1, out.count { it.x.titel.startsWith("Dune") })
    }

    @Test fun nopeDamps() {
        val n = listOf(Nope("film", 1, "Krieg der Tage", genres = listOf(10752, 18), tags = listOf("world war ii", "soldier")))
        val war = Chooser.damp(x(2, listOf(10752, 18)), listOf("world war ii", "soldier"), n)
        assertTrue(war < 0.6)
        assertEquals("anderes bleibt unberührt", 1.0, Chooser.damp(x(3, listOf(35)), listOf("friendship"), n), 0.0)
    }

    @Test fun nopeMerge() {
        val a = Nope("film", 1, "A", t = 10); val b = Nope("film", 2, "B", t = 20)
        // hier abgewählt (10), auf dem anderen Gerät später zurückgenommen (15)
        val (l, _) = NopeStore.merge(listOf(a), emptyMap(), listOf(b), mapOf("film1" to 15L))
        assertEquals(listOf("film2"), l.map { it.key })
        assertEquals(1, NopeStore.merge(emptyList(), mapOf("film1" to 5L), listOf(a), emptyMap()).first.size)
    }

    private val today = java.time.LocalDate.of(2026, 12, 26)
    @Test fun hotIsStrict() {
        fun h(y: String, r: Double, v: Int, d: String? = null, g: List<Int> = listOf(18), art: String = "film") = ForYou.hot(x(1, g, art, y, r, v).copy(datum = d, sprache = "en"), today)
        assertTrue(h("2026", 7.4, 2000))
        assertFalse("mäßig bewertet", h("2026", 6.3, 5000))
        assertFalse("kaum bewertet", h("2026", 8.5, 40))
        assertTrue("ganz frisch und sehr gut", h("2026", 7.8, 200, "2026-11-20"))
        assertFalse("noch nicht erschienen", h("2027", 8.0, 900, "2027-02-01"))
        assertFalse("nicht neu", h("2019", 8.4, 20000))
        assertTrue("Serien dürfen länger laufen", h("2024", 8.0, 900, art = "serie"))
        assertFalse("Konzert", h("2026", 8.6, 700, g = listOf(10402, 99)))
        assertFalse("Show", h("2026", 7.9, 700, g = listOf(10764), art = "serie"))
    }

    @Test fun spotModes() {
        val mine = (1..6).map { x(it, listOf(18)) }; val hot = (11..16).map { x(it, listOf(28), art = "serie") }
        fun ids(m: ReqSpot) = RequestsTop.arrange(m, mine, hot.reversed(), hot).map { it.tmdb }
        assertTrue(ids(ReqSpot.PERSOENLICH).all { it < 10 })
        assertTrue(ids(ReqSpot.BELIEBT).all { it > 10 })
        assertEquals(listOf(1, 16, 2, 15, 3), ids(ReqSpot.MIX))
        assertEquals("die zwei Meistgefragten in echter Reihenfolge, dann persönlich", listOf(11, 12, 1, 2, 3), ids(ReqSpot.ERST))
        assertEquals(5, RequestsTop.arrange(ReqSpot.MIX, mine, emptyList(), emptyList()).size)
    }

    @Test fun noTitleTwice() {
        val st = reqState.copy(rankFilme = reqState.rankFilme!! + reqState.fy!!.items.first(), fy = reqState.fy!!.let { f -> f.copy(items = f.items + reqState.rankFilme!!.take(3) + f.reihe!!.items.take(2)) })
        val picks = reqState.fy!!.items.take(2)
        val p = split(st, picks)
        val all = (picks + p.films + p.series + p.fy + p.shelf + p.gaps.map { it.item }).map { it.art + it.tmdb }
        assertEquals(all.size, all.toSet().size)
    }
}
