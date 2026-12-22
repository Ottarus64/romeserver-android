package at.romeserver.nativ

import at.romeserver.nativ.player.MkvIndex
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Sprungverzeichnis für Downloads: jeder Einstieg muss wirklich auf einen Abschnitt zeigen */
class MkvIndexTest {
    private fun check(f: File): MkvIndex.Index {
        val t0 = System.nanoTime()
        val x = MkvIndex.read(f)!!
        println("${f.name}: ${x.timesUs.size} Einstiege, bis ${x.timesUs.last() / 1e6} s, ${(System.nanoTime() - t0) / 1e6} ms")
        java.io.RandomAccessFile(f, "r").use { r -> x.positions.forEach { p -> r.seek(p); assertTrue(r.readInt() == 0x1F43B675) } }
        assertTrue(x.timesUs.toList().zipWithNext().all { (a, b) -> a < b })
        return x
    }

    @Test fun ohneIndex() { assertTrue(check(File("../app/src/test/resources/ohne-index.mkv")).timesUs.size >= 5) }
    @Test fun eigene() { System.getenv("RS_MKV")?.split(":")?.forEach { check(File(it)) } }
    @Test fun kaputt() { val f = File.createTempFile("kaputt", ".mkv").apply { writeBytes(ByteArray(5000) { (it * 31).toByte() }) }; assertNull(MkvIndex.read(f)); f.delete() }
}
