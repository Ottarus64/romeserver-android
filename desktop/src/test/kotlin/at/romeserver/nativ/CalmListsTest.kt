package at.romeserver.nativ

import at.romeserver.nativ.data.CalEntry
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.OfflineEntry
import at.romeserver.nativ.feature.offline.busyText
import at.romeserver.nativ.feature.offline.downloadInfo
import at.romeserver.nativ.feature.requests.calRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Kalender am Rechner (Tage teilen sich Zeilen) und die kurzen Angaben der Downloads */
class CalmListsTest {
    private val day = LocalDate.of(2026, 12, 14)
    private fun on(vararg n: Int) = n.withIndex().associate { (i, k) -> day.plusDays(i.toLong()) to List(k) { CalEntry("$i-$it", Kind.EPISODE, "T", "", null, day) } }
    private fun sizes(days: Map<LocalDate, List<CalEntry>>, cols: Int) = calRows(days, cols).map { r -> r.map { it.second.size } }

    @Test fun smallDaysShareRow() = assertEquals(listOf(listOf(1, 1, 2), listOf(3, 1)), sizes(on(1, 1, 2, 3, 1), 5))
    @Test fun bigDayWraps() = assertEquals(listOf(listOf(4), listOf(4), listOf(1, 2)), sizes(on(9, 2), 4))
    @Test fun nothingLost() {
        val d = on(2, 7, 1, 5, 3)
        assertEquals(d.values.flatten().map { it.id }, calRows(d, 4).flatten().flatMap { it.second }.map { it.id })
        assertTrue(calRows(d, 4).all { r -> r.sumOf { it.second.size } in 1..4 })
    }

    private val e = OfflineEntry("1", "u", "folge", "Hallo", series = "Severance", season = 2, episode = 1, state = "laedt", quality = "hoch", file = "x", bytes = 380_000_000, total = 1_000_000_000, speed = "12× Echtzeit · noch 4 min · QSV")
    @Test fun rowIsShort() {
        assertEquals("38 % · noch 4 min", busyText(e))
        assertEquals("38 %", busyText(e.copy(speed = null)))
        assertEquals("Startet …", busyText(e.copy(bytes = 0)))
        assertEquals("Wartet auf WLAN", busyText(e.copy(note = "Wartet auf WLAN")))
        assertEquals("Fehlgeschlagen", busyText(e.copy(state = "fehler")))
    }
    @Test fun menuKnowsAll() {
        val i = downloadInfo(e)
        assertTrue(i, i.contains("Severance · S2:E1") && i.contains("QSV") && i.contains(" von "))
        assertFalse(downloadInfo(e.copy(state = "fertig")).contains("Server"))
    }
}
