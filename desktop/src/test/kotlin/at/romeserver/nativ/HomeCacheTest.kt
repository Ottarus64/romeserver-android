package at.romeserver.nativ

import at.romeserver.nativ.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** die gemerkte Startseite muss genau so wiederkommen, wie sie war */
class HomeCacheTest {
    private val card = MediaCard("1", "Severance", "S2:E2 · „Zitat“", "http://x/1?a=b&c=d", 0.4f, false, Kind.EPISODE, 3, true, "b", "l", 123456789012L, "s1")
    private val data = HomeData(
        listOf(SpotItem("9", "Dune", "b", null, listOf(Meta.Stars(8.2f), Meta.Critics(92), Meta.Text("2024"), Meta.Badge("12")), "Drama", "Text\nmit Umbruch", "resume", "e7", 123456789012L)),
        listOf(HomeSection("resume", "Weiter ansehen", CardStyle.WIDE, listOf(card, MediaCard("2", "Leer")), "cap", "merkliste"), HomeSection("random", "Zufällig", CardStyle.POSTER, listOf(card))),
    )

    @Test fun hinUndZurueck() = assertEquals(data, HomeCache.decode(HomeCache.encode(data)))
    @Test fun andereFassung() = assertNull(HomeCache.decode("""{"v":0,"spot":[],"rows":[]}"""))

    /** beim stillen Erneuern: Zufallsreihen und Spotlight bleiben stehen, „Weiter ansehen“ wird ersetzt, Weggefallenes geht */
    @Test fun nichtsSpringt() {
        val other = listOf(MediaCard("7", "Neu"))
        val fresh = HomeData(listOf(data.spotlight[0].copy(id = "8")), listOf(data.sections[0].copy(cards = other), data.sections[1].copy(cards = other), HomeSection("latm", "Neu", CardStyle.POSTER, other)))
        val m = HomeCache.merge(data, fresh)
        assertEquals("9", m.spotlight[0].id)
        assertEquals(other, m.sections[0].cards)
        assertEquals(data.sections[1], m.sections[1])
        assertEquals("latm", m.sections[2].key)
    }
}
