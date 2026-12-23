package at.romeserver.nativ

import at.romeserver.nativ.data.AdminRepo
import at.romeserver.nativ.data.IntroRule
import at.romeserver.nativ.data.IntroStore
import at.romeserver.nativ.data.RsIntroFile
import at.romeserver.nativ.data.ServerRepo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Einstellungen von „Local Intros“: gezielt ändern, alles Fremde unberührt lassen */
class ServerRepoTest {
    private val cfg = Json.parseToJsonElement(
        """{"Local":"/intros","Neu":{"X":1},"DetectedLocalVideos":[{"Name":"Mein Intro","ItemId":"556af637-4232-4c19-b6ed-95011817bdb9"},{"Name":"Weihnachten","ItemId":"11111111111111111111111111111111"}],
        "DefaultLocalVideos":["556af63742324c19b6ed95011817bdb9"],"TagIntros":[],"GenreIntros":[{"IntroId":"11111111-1111-1111-1111-111111111111","GenreName":"Horror","Precedence":3,"Prevalence":7}],"StudioIntros":[],
        "CurrentDateIntros":[{"IntroId":"11111111111111111111111111111111","DateStart":"2026-12-01T00:00:00","DateEnd":"2027-01-06T00:00:00.0000000Z","Precedence":2,"Prevalence":1}]}""",
    ) as JsonObject
    private val a = "556af637-4232-4c19-b6ed-95011817bdb9"; private val b = "11111111111111111111111111111111"
    private fun read(o: JsonObject, files: List<RsIntroFile> = emptyList()) = ServerRepo.parseIntros("p", o, files, IntroStore(true))

    @Test fun lesen() {
        val d = read(cfg, listOf(RsIntroFile("Mein-Intro.mp4", 5), RsIntroFile("weihnachten.mkv", 6), RsIntroFile("Weihnachten.mp4", 7)))
        assertEquals("/intros", d.path)
        assertTrue(d.videos[0].standard); assertEquals("Mein-Intro.mp4", d.videos[0].file)
        // zwei Dateien passen: keine zuordnen, statt die falsche zu löschen
        assertNull(d.videos[1].file); assertEquals(false, d.videos[1].standard)
        assertEquals(setOf(IntroRule("genre", "Horror"), IntroRule("zeit", from = LocalDate.of(2026, 12, 1), to = LocalDate.of(2027, 1, 6))), d.videos[1].rules.toSet())
    }

    @Test fun aendern() {
        val m = cfg.toMutableMap()
        ServerRepo.setStandard(m, b, true); ServerRepo.setStandard(m, a, false)
        ServerRepo.addRule(m, a, IntroRule("studio", "A24")); ServerRepo.addRule(m, a, IntroRule("studio", "A24"))
        var d = read(JsonObject(m))
        assertEquals(listOf(false, true), d.videos.map { it.standard }); assertEquals(listOf(IntroRule("studio", "A24")), d.videos[0].rules)
        ServerRepo.removeRule(m, b, IntroRule("zeit", from = LocalDate.of(2026, 12, 1), to = LocalDate.of(2027, 1, 6)))
        d = read(JsonObject(m)); assertEquals(listOf(IntroRule("genre", "Horror")), d.videos[1].rules)
        // eigene Werte im Plugin und unbekannte Felder bleiben
        assertTrue("\"Prevalence\":7" in JsonObject(m).toString()); assertEquals(cfg["Neu"], m["Neu"])
        ServerRepo.forget(m, b); d = read(JsonObject(m))
        assertEquals(1, d.videos.size); assertTrue("111111" !in JsonObject(m).toString())
    }

    @Test fun versionenUndPlaene() {
        assertTrue(ServerRepo.compareVersions("10.11.0", "10.2.9") > 0); assertEquals(0, ServerRepo.compareVersions("4.0", "4.0.0.0"))
        listOf("", "start", "std:12", "tag:3:00", "tag:14:30").forEach { assertEquals(it, AdminRepo.planOf(AdminRepo.triggersOf(it))) }
    }

    @Test fun walzeStartetOhneSprung() {
        val now = listOf("a", "b", "c", "d", "e")
        repeat(50) {
            val (s, hit) = at.romeserver.nativ.feature.random.stripOf(now, listOf("u1", "u2", "u3"), "treffer")
            assertEquals(now, s.take(5)); assertEquals("treffer", s[hit]); assertEquals(s.size - 3, hit)
            s.drop(5).zipWithNext { x, y -> assertTrue(x != y) }
        }
        assertEquals("treffer", at.romeserver.nativ.feature.random.stripOf(emptyList(), emptyList(), "treffer").let { (s, h) -> s[h] })
    }
}
