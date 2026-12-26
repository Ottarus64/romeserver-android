package at.romeserver.nativ

import at.romeserver.nativ.data.HitKind
import at.romeserver.nativ.feature.search.SRow
import at.romeserver.nativ.feature.search.SSection
import at.romeserver.nativ.feature.search.settle
import org.junit.Assert.assertEquals
import org.junit.Test

/** Suche: spätere Antworten zum selben Begriff verschieben nichts, was schon steht */
class SettleTest {
    private fun sec(k: String, vararg keys: String) = SSection(k, k, k, keys.map { SRow(it, HitKind.MOVIE, it, null) }, keys.size)
    private fun show(l: List<SSection>) = l.map { s -> s.k + ":" + s.rows.joinToString("") { it.key } }

    @Test fun neuesHintenAn() =
        assertEquals(listOf("m:abcd"), show(settle(listOf(sec("m", "a", "b")), listOf(sec("m", "a", "c", "b", "d")))))

    @Test fun genauerTitelNachVorn() =
        assertEquals(listOf("m:xab"), show(settle(listOf(sec("m", "a", "b")), listOf(sec("m", "x", "a", "b")))))

    @Test fun reihenBleibenAnIhremPlatz() =
        assertEquals(listOf("m:a", "s:b", "p:z"), show(settle(listOf(sec("m", "a"), sec("s", "b")), listOf(sec("p", "z"), sec("s", "b"), sec("m", "a")))))

    @Test fun verschwundenesGeht() =
        assertEquals(listOf("s:b"), show(settle(listOf(sec("m", "a"), sec("s", "b", "c")), listOf(sec("s", "b")))))
}
