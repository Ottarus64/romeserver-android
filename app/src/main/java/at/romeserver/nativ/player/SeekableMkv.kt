package at.romeserver.nativ.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.SubtitleParser
import timber.log.Timber
import java.io.File

/** Wie die üblichen Leser – nur bekommen MKV-Dateien vom Gerät ohne Sprungverzeichnis eines ([MkvIndex]), damit Spulen geht. */
class SeekableMkvFactory(private val inner: DefaultExtractorsFactory = DefaultExtractorsFactory()) : ExtractorsFactory {
    override fun createExtractors(): Array<Extractor> = inner.createExtractors()

    override fun createExtractors(uri: Uri, headers: Map<String, List<String>>): Array<Extractor> {
        val all = inner.createExtractors(uri, headers)
        val file = uri.takeIf { it.scheme == null || it.scheme == "file" }?.path?.let(::File) ?: return all
        return Array(all.size) { i -> all[i].let { e -> if (e.underlyingImplementation is MatroskaExtractor) SeekableMkv(e, file) else e } }
    }

    override fun setSubtitleParserFactory(f: SubtitleParser.Factory): ExtractorsFactory { inner.setSubtitleParserFactory(f); return this }
    @Deprecated("wie im Original") @Suppress("DEPRECATION")
    override fun experimentalSetTextTrackTranscodingEnabled(on: Boolean): ExtractorsFactory { inner.experimentalSetTextTrackTranscodingEnabled(on); return this }
}

class SeekableMkv(private val inner: Extractor, private val file: File) : Extractor by inner {
    override fun getUnderlyingImplementation(): Extractor = inner.underlyingImplementation

    override fun init(output: ExtractorOutput) = inner.init(object : ExtractorOutput by output {
        override fun seekMap(seekMap: SeekMap) = output.seekMap(if (seekMap.isSeekable) seekMap else indexed(seekMap) ?: seekMap)
    })

    private fun indexed(old: SeekMap): SeekMap? {
        val x = MkvIndex.read(file) ?: return null
        Timber.i("Sprungverzeichnis selbst gebaut: %d Einstiege", x.timesUs.size)
        val duration = old.durationUs.takeIf { it != C.TIME_UNSET } ?: x.durationUs
        return object : SeekMap {
            override fun isSeekable() = true
            override fun getDurationUs() = duration
            override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
                val i = x.floor(timeUs)
                val a = SeekPoint(x.timesUs[i], x.positions[i])
                return if (a.timeUs >= timeUs || i == x.timesUs.lastIndex) SeekMap.SeekPoints(a)
                else SeekMap.SeekPoints(a, SeekPoint(x.timesUs[i + 1], x.positions[i + 1]))
            }
        }
    }
}
