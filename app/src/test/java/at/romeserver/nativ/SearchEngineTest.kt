package at.romeserver.nativ

import at.romeserver.nativ.data.IxRow
import at.romeserver.nativ.data.SearchEngine
import at.romeserver.nativ.data.SearchText
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Eigene Suche: Tippfehler, Originaltitel, Umlaute, römische Zahlen, Jahr, Reihenfolge der Abschnitte, Seerr mit + */
class SearchEngineTest {
    private val idx = SearchEngine.Prepared(listOf(
        IxRow("1", "m", "Interstellar", y = 2014, cr = 8.7),
        IxRow("2", "m", "Der Pate", orig = "The Godfather", y = 1972, cr = 9.2),
        IxRow("3", "m", "Dune", y = 2021, cr = 8.0),
        IxRow("4", "m", "Dune", y = 1984, cr = 6.3),
        IxRow("5", "m", "Rocky II", y = 1979),
        IxRow("6", "s", "Schöne neue Welt", y = 2020),
        IxRow("7", "m", "Der Herr der Ringe: Die Gefährten", y = 2001),
        IxRow("8", "m", "Der Herr der Ringe: Die Rückkehr des Königs", y = 2003),
        IxRow("9", "c", "Dune – Sammlung"),
        IxRow("10", "m", "Spider-Man", y = 2002),
        IxRow("11", "s", "Severance", y = 2022),
    ))

    private fun first(q: String, f: String = "all") =
        SearchEngine.run(q, idx, null, false, true, null, false, seerrOn = false, seerrDone = true, filter = f).sections.firstOrNull()?.hits?.firstOrNull()?.lib?.id

    @Test fun norm() {
        assertEquals("schone neue welt", SearchText.norm("Schöne  neue Welt!"))
        assertEquals("strasse", SearchText.norm("Straße"))
        assertEquals("rocky 2", SearchText.roman("rocky ii"))
    }

    @Test fun tippfehler() = assertEquals("1", first("intersteller"))

    @Test fun originaltitel() = assertEquals("2", first("godfather"))

    @Test fun umlautGetippt() = assertEquals("6", first("schoene"))

    @Test fun roemischeZahl() = assertEquals("5", first("rocky 2"))

    @Test fun jahrImBegriff() {
        assertEquals("4", first("dune 1984"))
        assertEquals("3", first("dune 2021"))
    }

    @Test fun zusammenhaengend() = assertEquals("8", first("rückkehr des königs"))

    @Test fun ohneBindestrich() = assertEquals("10", first("spiderman"))

    @Test fun sammlungNieVorSerien() {
        val r = SearchEngine.run("dune", idx, null, false, true, null, false, seerrOn = false, seerrDone = true, filter = "all")
        assertEquals("m", r.sections.first().k)
        assertTrue(r.sections.any { it.k == "c" })
    }

    @Test fun nichtsGefunden() {
        val r = SearchEngine.run("xqzv", idx, null, false, true, null, false, seerrOn = false, seerrDone = true, filter = "all")
        assertTrue(r.none)
    }

    @Test fun seerrMitPlus() {
        val sr = SeerrList(listOf(
            SeerrItem("film", 1, "Dune: Part Three", "2026", poster = "p", stimmen = 400, beliebt = 80.0),
            SeerrItem("film", 2, "Dune", "2021", poster = "p", stimmen = 9000, beliebt = 50.0, jf = "x"),      // schon da: fällt weg
            SeerrItem("film", 3, "Dune", "2021", poster = "p", stimmen = 9000, beliebt = 50.0),                // gleicher Titel + Jahr: derselbe
        ))
        val r = SearchEngine.run("dune", idx, null, false, true, sr, false, seerrOn = true, seerrDone = true, filter = "m")
        val m = r.sections.first { it.k == "m" }
        // Bibliothek zuerst (genau der Titel), die Anfrage danach – und nur einmal
        assertEquals("3", m.hits.first().lib?.id)
        assertEquals(1, m.hits.count { it.seerr != null })
        assertEquals(1, m.hits.first { it.seerr != null }.seerr?.tmdb)
    }

    private fun top(q: String) = SearchEngine.run(q, idx, null, false, true, null, false, seerrOn = false, seerrDone = true, filter = "all").topKey

    // Top-Treffer nur, wenn eindeutig: genauer Titel, nur einer so genau
    @Test fun topEindeutig() = assertEquals("l:1", top("interstellar"))
    @Test fun topNichtBeiZweiGleichen() = assertEquals(null, top("dune"))
    @Test fun topNichtBeiUngefaehr() = assertEquals(null, top("inters"))
    @Test fun topMitJahrEindeutig() = assertEquals("l:4", top("dune 1984"))
}
