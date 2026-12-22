package at.romeserver.nativ.player

import java.io.File
import java.io.RandomAccessFile

/**
 * Sprungverzeichnis für MKV-Dateien, die keines haben. Downloads wandelt der Server im Durchlauf um und kann das Verzeichnis
 * nicht mehr nach vorn schreiben – ohne es springt der Player bei jedem Spulen an den Anfang. Hier werden nur die Köpfe der
 * Abschnitte (Cluster) gelesen, das geht auch bei großen Dateien schnell. Aufgenommen wird jeder
 * Abschnitt mit einem vollen Bild (was davor liegt, überspringt der Player selbst).
 */
object MkvIndex {
    class Index(val timesUs: LongArray, val positions: LongArray, val durationUs: Long) {
        /** letzter Einstieg vor (oder genau an) [us] */
        fun floor(us: Long): Int { val i = java.util.Arrays.binarySearch(timesUs, us); return (if (i >= 0) i else -i - 2).coerceAtLeast(0) }
    }

    private const val SEGMENT = 0x18538067L
    private const val INFO = 0x1549A966L
    private const val SCALE = 0x2AD7B1L
    private const val TRACKS = 0x1654AE6BL
    private const val ENTRY = 0xAEL
    private const val NUMBER = 0xD7L
    private const val TYPE = 0x83L
    private const val CLUSTER = 0x1F43B675L
    private const val TIME = 0xE7L
    private const val SIMPLE = 0xA3L
    private const val GROUP = 0xA0L
    private const val BLOCK = 0xA1L
    private const val REFERENCE = 0xFBL

    /** gepuffert lesen: die Köpfe liegen dicht beieinander, dazwischen wird gesprungen */
    private class Src(val f: RandomAccessFile) {
        val len = f.length()
        private val buf = ByteArray(4096); private var from = -1L; private var n = 0
        var pos = 0L
        fun byte(): Int {
            if (pos >= len) return -1
            if (from < 0 || pos < from || pos >= from + n) { f.seek(pos); from = pos; n = f.read(buf).coerceAtLeast(0); if (n == 0) return -1 }
            return buf[(pos++ - from).toInt()].toInt() and 0xFF
        }
        /** Zahl mit Längenkennung; [keep] lässt die Kennung stehen (Element-Ids). -1 = Ende/kaputt, -2 = „unbekannt lang“ */
        fun vint(keep: Boolean): Long {
            val b = byte(); if (b <= 0) return -1
            val more = Integer.numberOfLeadingZeros(b) - 24
            var v = (if (keep) b else b and (0xFF shr (more + 1))).toLong()
            var ones = (b and (0xFF shr (more + 1))) == (0xFF shr (more + 1))
            repeat(more) { val x = byte(); if (x < 0) return -1; if (x != 0xFF) ones = false; v = (v shl 8) or x.toLong() }
            return if (!keep && ones) -2 else v
        }
        /** Zeit eines Bildes gegenüber dem Abschnitt (16 Bit mit Vorzeichen) */
        fun rel(): Int = ((byte() shl 8) or byte()).toShort().toInt()
        fun uint(size: Long): Long { var v = 0L; repeat(size.toInt().coerceAtMost(8)) { v = (v shl 8) or byte().coerceAtLeast(0).toLong() }; return v }
    }

    fun read(file: File): Index? = runCatching { RandomAccessFile(file, "r").use { scan(Src(it)) } }.getOrNull()

    private fun scan(s: Src): Index? {
        // EBML-Kopf überspringen, ins Segment hinein
        s.vint(true); s.pos = s.vint(false).let { if (it < 0) return null else s.pos + it }
        if (s.vint(true) != SEGMENT) return null
        s.vint(false)
        var scale = 1_000_000L
        var video = -1L
        val t = ArrayList<Long>(); val p = ArrayList<Long>()
        var last = 0L
        while (s.pos < s.len) {
            val at = s.pos
            val id = s.vint(true); val size = s.vint(false)
            if (id < 0 || size == -1L) break
            val body = s.pos
            when (id) {
                INFO -> children(s, body + size) { i, n -> if (i == SCALE) scale = s.uint(n) }
                TRACKS -> children(s, body + size) { i, n ->
                    if (i == ENTRY) {
                        var no = -1L; var type = -1L
                        children(s, s.pos + n) { k, m -> if (k == NUMBER) no = s.uint(m) else if (k == TYPE) type = s.uint(m) }
                        if (type == 1L && video < 0) video = no
                    }
                }
                CLUSTER -> {
                    val end = if (size == -2L) s.len else body + size
                    var time = -1L; var key = Int.MIN_VALUE
                    while (s.pos < end) {
                        val from = s.pos
                        val i = s.vint(true); val n = s.vint(false)
                        if (i < 0 || n < 0) { s.pos = if (i == CLUSTER) from else s.len; break }
                        // Abschnitt ohne Längenangabe endet, wo der nächste beginnt
                        if (size == -2L && (i == CLUSTER || i > 0xFFFFFFL)) { s.pos = from; break }
                        val next = s.pos + n
                        when (i) {
                            TIME -> time = s.uint(n)
                            SIMPLE -> if (key == Int.MIN_VALUE && s.vint(false) == video) { val at2 = s.rel(); if (s.byte() and 0x80 != 0) key = at2 }
                            GROUP -> if (key == Int.MIN_VALUE) {
                                var mine = Int.MIN_VALUE; var ref = false
                                children(s, next) { k, _ -> if (k == BLOCK) { if (s.vint(false) == video) mine = s.rel() } else if (k == REFERENCE) ref = true }
                                if (!ref) key = mine
                            }
                        }
                        s.pos = next
                        // Rest des Abschnitts ist egal
                        if (key != Int.MIN_VALUE && time >= 0 && size != -2L) break
                    }
                    if (time >= 0) { last = time; if (key != Int.MIN_VALUE) { t += (time + key) * scale / 1000; p += at } }
                    if (size != -2L) s.pos = end
                    continue
                }
            }
            if (size == -2L) break
            s.pos = body + size
        }
        return if (t.isEmpty()) null else Index(t.toLongArray(), p.toLongArray(), last * scale / 1000)
    }

    private inline fun children(s: Src, end: Long, f: (Long, Long) -> Unit) {
        while (s.pos < end) {
            val i = s.vint(true); val n = s.vint(false)
            if (i < 0 || n < 0) break
            val next = s.pos + n
            f(i, n)
            s.pos = next
        }
        s.pos = end
    }
}
