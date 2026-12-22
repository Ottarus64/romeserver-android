package at.romeserver.nativ

import android.app.Application
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import at.romeserver.nativ.player.MkvIndex
import at.romeserver.nativ.player.SeekableMkvFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

/** Spulen in Downloads: Die Testdatei kommt wie vom Server aus einem Durchlauf und hat kein Sprungverzeichnis (30 s, alle 2 s ein volles Bild) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SeekableMkvTest {
    private val file = File(javaClass.classLoader!!.getResource("ohne-index.mkv")!!.toURI())

    @Test fun findetAlleEinstiege() {
        val x = MkvIndex.read(file)!!
        assertTrue("nur ${x.timesUs.size}", x.timesUs.size >= 5)
        assertTrue(x.timesUs.toList().zipWithNext().all { (a, b) -> a < b })
        assertTrue(x.timesUs.last() >= 24_000_000)
    }

    /** der echte Leser des Players: nach dem Sprung auf 20 s kommen Bilder ab kurz davor – nicht vom Anfang */
    @Test fun springtWirklich() {
        val e = SeekableMkvFactory().createExtractors(Uri.fromFile(file), emptyMap()).first { it.underlyingImplementation is MatroskaExtractor }
        var map: SeekMap? = null
        val keys = ArrayList<Pair<Long, Boolean>>()
        e.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int) = object : TrackOutput {
                override fun format(format: Format) = Unit
                override fun sampleData(input: DataReader, length: Int, allowEnd: Boolean, part: Int): Int = input.read(ByteArray(length), 0, length)
                override fun sampleData(data: ParsableByteArray, length: Int, part: Int) = data.skipBytes(length)
                override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, crypto: TrackOutput.CryptoData?) {
                    if (type == C.TRACK_TYPE_VIDEO) keys += timeUs to (flags and C.BUFFER_FLAG_KEY_FRAME != 0)
                }
            }
            override fun endTracks() = Unit
            override fun seekMap(seekMap: SeekMap) { map = seekMap }
        })
        run(e, 0) { map != null }
        assertTrue(map!!.isSeekable)
        val p = map!!.getSeekPoints(20_000_000).first
        assertTrue("Einstieg bei ${p.timeUs}", p.timeUs in 12_000_000..20_000_000)
        keys.clear()
        e.seek(p.position, 20_000_000)
        run(e, p.position) { keys.any { it.second } }
        // was vor dem ersten vollen Bild kommt, verwirft der Player
        assertEquals(p.timeUs.toDouble(), keys.first { it.second }.first.toDouble(), 100_000.0)
    }

    private fun run(e: Extractor, from: Long, done: () -> Boolean) = RandomAccessFile(file, "r").use { f ->
        f.seek(from)
        var input = DefaultExtractorInput({ b, o, n -> f.read(b, o, n) }, from, f.length())
        val hold = PositionHolder()
        repeat(100_000) {
            if (done()) return@use
            when (e.read(input, hold)) {
                Extractor.RESULT_SEEK -> { f.seek(hold.position); input = DefaultExtractorInput({ b, o, n -> f.read(b, o, n) }, hold.position, f.length()) }
                Extractor.RESULT_END_OF_INPUT -> return@use
            }
        }
    }
}
