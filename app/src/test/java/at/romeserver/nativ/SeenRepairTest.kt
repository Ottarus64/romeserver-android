package at.romeserver.nativ

import at.romeserver.nativ.data.SeenRepair
import at.romeserver.nativ.data.SeenSnap
import org.junit.Assert.assertEquals
import org.junit.Test

/** Reparatur: auf einmal Markiertes erkennen, echtes Schauen in Ruhe lassen */
class SeenRepairTest {
    private fun ep(i: Int, played: Boolean, last: String?) = SeenSnap("e$i", played, 0, if (played) 1 else 0, last)

    @Test fun findetAufEinmalMarkierte() {
        val eps = listOf(
            ep(1, true, "2026-11-02T20:10:00"), ep(2, true, "2026-11-03T21:00:00"),          // wirklich geschaut
            ep(3, true, "2026-12-17T18:52:01"), ep(4, true, "2026-12-17T18:52:01"), ep(5, true, "2026-12-17T18:52:02"),
            ep(6, true, "2026-12-17T18:52:02"), ep(7, true, "2026-12-17T18:52:03"), ep(8, true, "2026-12-17T18:52:03"),
            ep(9, true, "2026-12-17T21:30:00"),                                                 // danach normal geschaut
        )
        assertEquals(listOf("e3", "e4", "e5", "e6", "e7", "e8"), SeenRepair.burst(eps).map { it.id })
    }

    @Test fun normalesSchauenIstKeinBurst() {
        val eps = (1..10).map { ep(it, true, "2026-12-${10 + it}T20:00:00") }
        assertEquals(0, SeenRepair.burst(eps).size)
    }

    @Test fun nurGeaenderteZuruecksetzen() {
        val before = listOf(ep(1, true, "2026-11-02T20:10:00"), ep(2, false, null), ep(3, false, null))
        val now = listOf(ep(1, true, "2026-11-02T20:10:00"), ep(2, true, "2026-12-17T18:52:01"), ep(3, false, null))
        assertEquals(listOf("e2"), SeenRepair.changed(before, now).map { it.id })
    }
}
