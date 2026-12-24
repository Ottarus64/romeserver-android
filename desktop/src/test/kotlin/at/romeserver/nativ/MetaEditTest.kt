package at.romeserver.nativ

import at.romeserver.nativ.data.ImageOffer
import at.romeserver.nativ.data.MetaRepo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Angaben bearbeiten: Jellyfin übernimmt den ganzen Titel – Unberührtes muss genau so zurückgehen, wie es kam */
class MetaEditTest {
    private fun obj(s: String) = Json.parseToJsonElement(s) as JsonObject
    private val film = obj(
        """{"Id":"a","Type":"Movie","Name":"Dune","OriginalTitle":"Dune","SortName":"dune","ProductionYear":2021,"PremiereDate":"2021-09-15T00:00:00.0000000Z","DateCreated":"2024-01-02T03:04:05.1234567Z",
        "Overview":"Sand.","Taglines":["Es beginnt"],"Genres":["Drama"],"Tags":["4k"],"Studios":[{"Name":"Legendary","Id":"s1"}],"OfficialRating":"DE-12","CommunityRating":7.786,"CriticRating":83,
        "ProviderIds":{"Tmdb":"438631","Imdb":"tt1160419","Fremd":"x"},"LockedFields":["Cast"],"LockData":false,"People":[{"Name":"Zendaya","Role":"Chani","Type":"Actor"}],"Neu":{"Unbekannt":[1,2.50]}}""",
    )

    @Test fun lesen() = MetaRepo.read(film).let {
        assertEquals("15.09.2021", it.date); assertEquals("7,8", it.score); assertEquals(listOf("Legendary"), it.studios); assertEquals("438631", it.tmdb); assertEquals("", it.tvdb); assertEquals("", it.sort)
    }

    @Test fun ohneAenderungGleich() { val e = MetaRepo.read(film); assertEquals(film, MetaRepo.apply(film, e, e, true)) }

    @Test fun nurGeaendertes() {
        val e = MetaRepo.read(film)
        val r = MetaRepo.apply(film, e, e.copy(title = "Dune: Teil 1", tvdb = "99", imdb = "", locked = e.locked - "Cast"), true)
        assertEquals(setOf("Name", "ProviderIds", "LockedFields"), r.keys.filter { r[it] != film[it] }.toSet())
        assertEquals("""{"Tmdb":"438631","Fremd":"x","Tvdb":"99"}""", r["ProviderIds"].toString()); assertEquals("""["Name"]""", r["LockedFields"].toString())
        // ungerundet: die angezeigte 7,8 darf die echte Bewertung nicht ersetzen
        assertEquals("7.786", r["CommunityRating"].toString())
    }

    @Test fun ohneSchutzUndLeeren() {
        val e = MetaRepo.read(film)
        val r = MetaRepo.apply(film, e, e.copy(overview = " ", date = "1.2.2022", score = "8,25", tagline = "", lockAll = true), false)
        assertEquals("null", r["Overview"].toString()); assertEquals("\"2022-02-01T00:00:00.0000000Z\"", r["PremiereDate"].toString()); assertEquals("8.25", r["CommunityRating"].toString())
        assertEquals("[]", r["Taglines"].toString()); assertEquals("true", r["LockData"].toString()); assertEquals("""["Cast"]""", r["LockedFields"].toString())
    }

    @Test fun fehlendeListen() { val leer = obj("""{"Name":"x"}"""); val e = MetaRepo.read(leer); val r = MetaRepo.apply(leer, e, e, true); listOf("Genres", "Tags", "ProviderIds", "LockedFields").forEach { assertNotNull(it, r[it]) } }

    @Test fun pruefen() {
        val e = MetaRepo.read(film); assertNull(MetaRepo.problem(e))
        listOf(e.copy(title = " "), e.copy(year = "21"), e.copy(date = "31.02.2024"), e.copy(date = "2024-01-01"), e.copy(score = "11"), e.copy(episode = "x")).forEach { assertNotNull(it.toString(), MetaRepo.problem(it)) }
    }

    @Test fun reihenfolge() {
        fun o(u: String, w: Int, l: String?) = ImageOffer(u, u, w, 1, l, "")
        val l = listOf(o("a", 400, "fr"), o("b", 1920, "en"), o("c", 3840, null), o("d", 1000, "de"))
        assertEquals(listOf("d", "c", "b", "a"), MetaRepo.order(l, false).map { it.url }); assertEquals(listOf("c", "b", "d", "a"), MetaRepo.order(l, true).map { it.url })
        assertTrue(MetaRepo.preview("https://image.tmdb.org/t/p/original/x.jpg", "Primary", true).contains("/w500/"))
    }
}
