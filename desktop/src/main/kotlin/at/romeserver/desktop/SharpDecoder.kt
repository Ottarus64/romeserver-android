package at.romeserver.desktop

import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.size.Dimension
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.math.roundToInt

/**
 * Bilder sauber verkleinern. Coil nimmt am Rechner beim Verkleinern einfach den nächsten Bildpunkt – Poster und vor
 * allem Schriftzüge bekommen dadurch Zacken. Hier: in Hälften mit Mittelung, der Rest mit weicher Kurve.
 */
class SharpDecoder(private val source: ImageSource, private val options: Options) : Decoder {
    override suspend fun decode(): DecodeResult {
        val bytes = source.source().use { it.readByteArray() }
        val image = Image.makeFromEncoded(bytes)
        try {
            val w = (options.size.width as? Dimension.Pixels)?.px
            val h = (options.size.height as? Dimension.Pixels)?.px
            // genau verlangt: kleine Originale hier weich vergrößern (höchstens dreifach), sonst gälte das Gemerkte nie als passend
            val most = if (options.precision == coil3.size.Precision.EXACT) 3.0 else 1.0
            val k = if (w == null && h == null) 1.0 else DecodeUtils.computeSizeMultiplier(image.width, image.height, w ?: image.width, h ?: image.height, options.scale).coerceAtMost(most)
            val bmp = shrink(image, (image.width * k).roundToInt().coerceAtLeast(1), (image.height * k).roundToInt().coerceAtLeast(1))
            bmp.setImmutable()
            return DecodeResult(bmp.asImage(), isSampled = k < 1.0)
        } finally {
            image.close()
        }
    }

    class Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder = SharpDecoder(result.source, options)
    }

    companion object {
        fun shrink(image: Image, w: Int, h: Int): Bitmap {
            var src = image
            var own = false
            // je Schritt höchstens auf die Hälfte: jeder Bildpunkt des Originals zählt mit
            while (src.width >= w * 2 && src.height >= h * 2) {
                val half = draw(src, src.width / 2, src.height / 2, FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE))
                half.setImmutable()
                val next = Image.makeFromBitmap(half)
                if (own) src.close()
                src = next; own = true
            }
            val out = draw(src, w, h, if (src.width == w && src.height == h) SamplingMode.DEFAULT else SamplingMode.MITCHELL)
            if (own) src.close()
            return out
        }

        private fun draw(src: Image, w: Int, h: Int, mode: SamplingMode): Bitmap {
            val b = Bitmap().apply { allocN32Pixels(w, h) }
            b.erase(0)
            Canvas(b).use { it.drawImageRect(src, Rect.makeWH(src.width.toFloat(), src.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), mode, null, true) }
            return b
        }
    }
}
