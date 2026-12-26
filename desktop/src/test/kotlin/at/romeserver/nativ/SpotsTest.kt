package at.romeserver.nativ

import at.romeserver.nativ.data.LookPrefs
import at.romeserver.nativ.data.SpotItem
import at.romeserver.nativ.data.Spots
import org.junit.Test
import org.junit.Assert.assertEquals

class SpotsTest {
    private fun x(id: String, from: String, pk: Long? = null) = SpotItem(id, id, "b", "l", emptyList(), null, from = from, pk = pk)
    private fun pool(k: String, n: Int) = k to (1..n).map { x("$k$it", k) }
    private fun ids(l: List<SpotItem>) = l.map { it.id }

    @Test fun reihenfolgeUndAnteile() {
        val p = mapOf(pool("resume", 5), pool("fresh", 5), pool("liked", 5), pool("rated", 5))
        assertEquals(listOf("resume1", "resume2", "fresh1", "fresh2", "liked1", "rated1"), ids(Spots.pick(LookPrefs.SPOT, p) { true }))
        assertEquals(listOf("liked1", "liked2", "liked3", "liked4", "resume1", "resume2"), ids(Spots.pick(listOf("liked", "resume"), p) { true }))
    }

    @Test fun leereQuelleWirdAufgefuellt() =
        assertEquals(listOf("fresh1", "fresh2", "fresh3", "rated1", "rated2", "rated3"), ids(Spots.pick(listOf("fresh", "liked", "rated"), mapOf(pool("fresh", 3), pool("rated", 9))) { true }))

    @Test fun angefangenesNurEinmal() {
        val p = mapOf("fresh" to listOf(x("a", "fresh"), x("b", "fresh")), "resume" to listOf(x("a", "resume")))
        assertEquals(listOf("b" to "fresh", "a" to "resume"), Spots.pick(listOf("fresh", "resume"), p) { true }.map { it.id to it.from })
    }

    @Test fun amAnderenGeraetWeitergeschaut() {
        val alt = listOf(x("f1", "resume", 1), x("n1", "fresh"), x("n2", "fresh"), x("m1", "liked"))
        // neue Stelle und ein neuer Titel, der bisher als „neu“ dastand: der Rest behält seinen Platz
        val neu = Spots.weave(alt, listOf(x("n1", "resume", 5), x("f1", "resume", 9)), LookPrefs.SPOT)
        assertEquals(listOf("n1", "f1", "n2", "m1"), ids(neu)); assertEquals(9L, neu[1].pk)
        // fertig geschaut: verschwindet
        assertEquals(listOf("n1", "n2", "m1"), ids(Spots.weave(alt, emptyList(), LookPrefs.SPOT)))
        // Quelle aus oder Abgleich aus: nichts ändert sich
        assertEquals(alt, Spots.weave(alt, listOf(x("z", "resume")), listOf("fresh", "liked")))
    }

    @Test fun auswahlUndReihenfolge() {
        assertEquals(listOf("rated", "fresh"), LookPrefs.ordered(listOf("fresh", "rated"), listOf("rated", "resume")))
        assertEquals(LookPrefs.SPOT, LookPrefs.ordered(listOf("rated", "liked", "fresh", "resume"), emptyList()))
    }

    @Test fun angefangeneFolgeBekommtBeides() {
        fun namen(played: Boolean, begun: Boolean) = at.romeserver.nativ.design.seenActions(played, begun) {}.map { it.label }
        assertEquals(listOf("Als gesehen markieren", "Als ungesehen markieren"), namen(false, true))
        assertEquals(listOf("Als gesehen markieren"), namen(false, false))
        assertEquals(listOf("Als ungesehen markieren"), namen(true, false))
    }
}
