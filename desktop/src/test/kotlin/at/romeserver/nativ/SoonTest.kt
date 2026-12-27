package at.romeserver.nativ

import at.romeserver.desktop.player.PictureLevel
import at.romeserver.nativ.data.CalEntry
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.RsRequest
import at.romeserver.nativ.data.TasteItem
import at.romeserver.nativ.data.TasteStore
import at.romeserver.nativ.feature.home.comingDay
import at.romeserver.nativ.feature.home.comingOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** „Demnächst“, die Auswahl „Was gefällt dir?“ im Konto und die Bildautomatik am Rechner */
class SoonTest {
    private val today = LocalDate.of(2026, 12, 14)
    private fun ms(d: Long) = today.plusDays(d).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun rq(id: Int, st: String, own: Boolean = true, d: Long? = null, jf: String? = null) = RsRequest(id, "film", "R$id", eigen = own, status = st, tmdb = id, erscheint = d?.let(::ms), jfId = jf)
    private fun ep(s: String, sub: String, d: Long) = CalEntry("$s$sub", Kind.EPISODE, "Serie $s", sub, null, today.plusDays(d), seriesId = s)

    @Test fun nurWasErstErscheint() {
        val l = comingOf(listOf(rq(1, "laedt"), rq(2, "wartet"), rq(3, "genehmigt"), rq(4, "demnaechst", d = 9), rq(5, "demnaechst", own = false, d = 2), rq(6, "demnaechst", d = -3)), all = true, emptyList(), today)
        assertEquals(listOf("R4"), l.map { it.title })
    }

    /** wer nur die eigenen bekommt, hat sie nicht eigens gekennzeichnet */
    @Test fun ohneVerwalterSindAlleEigen() = assertEquals(1, comingOf(listOf(rq(5, "demnaechst", own = false, d = 2)), all = false, emptyList(), today).size)

    @Test fun jeSerieDieNaechsteFolge() {
        val l = comingOf(listOf(rq(4, "demnaechst", d = 3), rq(7, "demnaechst")), true, listOf(ep("a", "S2:E3 · X", 8), ep("a", "S2:E2 · Y", 1), ep("b", "S1:E1 · Z", 5), ep("b", "S1:E2", 5), ep("c", "S1:E1", 90), ep("d", "S1:E1", -1)), today)
        assertEquals(listOf("Serie a", "R4", "Serie b", "R7"), l.map { it.title })
        assertEquals("S2:E2", l[0].sub); assertEquals("S1:E1 und 1 weitere", l[2].sub)
    }

    @Test fun staffelNichtDoppelt() = assertEquals(listOf("Serie a-b"), comingOf(listOf(rq(4, "demnaechst", d = 3, jf = "ab")), true, listOf(ep("a-b", "S2:E1", 3)), today).map { it.title })

    @Test fun tage() {
        val t = today.toEpochDay()
        assertEquals("Heute", comingDay(t, today)); assertEquals("Morgen", comingDay(t + 1, today)); assertEquals("Bald", comingDay(null, today))
        assertTrue(comingDay(t + 4, today).contains("18. Dez"))
    }

    private fun item(i: Int) = TasteItem("film", i, "F$i")

    @Test fun juengereAuswahlGewinnt() {
        val a = TasteStore.Saved("u", listOf(item(1)), 10); val b = TasteStore.Saved("u", listOf(item(2)), 20)
        assertEquals(b, TasteStore.merge(a, b)); assertEquals(b, TasteStore.merge(b, a)); assertEquals(a, TasteStore.merge(a, null))
        // bisher nur am Gerät gespeichert: nichts verlieren
        assertEquals(listOf(2, 1), TasteStore.merge(TasteStore.Saved("u", listOf(item(1), item(2))), b).items.map { it.tmdb })
    }

    @Test fun zuLangsamWirdEinfacher() {
        val l = PictureLevel(0); var ups = 0
        repeat(200) { if (l.frame(110.0, 41.7)) ups++ }
        assertEquals(PictureLevel.MAX, l.level); assertEquals(3, ups)
        val ok = PictureLevel(0); repeat(500) { assertFalse(ok.frame(15.0, 41.7)) }; assertEquals(0, ok.level)
        // einzelne Aussetzer zählen nicht
        val hick = PictureLevel(0); repeat(500) { hick.frame(if (it % 24 == 0) 90.0 else 12.0, 41.7) }; assertEquals(0, hick.level)
    }

    @Test fun kleinerGerechnet() {
        assertEquals(2560 to 1440, PictureLevel.size(2560, 1440, 1)); assertEquals(1920 to 1080, PictureLevel.size(2560, 1440, 2)); assertEquals(1280 to 720, PictureLevel.size(2560, 1440, 3))
        assertEquals(1024 to 576, PictureLevel.size(1024, 576, 0))
        assertEquals(PictureLevel.options(0).keys, PictureLevel.options(1).keys)
    }
}
