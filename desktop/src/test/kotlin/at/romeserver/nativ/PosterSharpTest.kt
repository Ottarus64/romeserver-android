package at.romeserver.nativ

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import at.romeserver.desktop.SharpDecoder
import at.romeserver.nativ.design.LocalLayout
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsLayout
import at.romeserver.nativ.design.RsTheme
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Karten müssen scharf sein, auch wenn dasselbe Bild schon in anderer Größe im Speicher liegt (Vorladen, Detailseite) */
class PosterSharpTest {
    /** feine Ringe: jede grobe Verkleinerung zeigt sich sofort */
    private fun rings(w: Int, h: Int): Image {
        val b = Bitmap().apply { allocN32Pixels(w, h) }
        b.installPixels(ByteArray(w * h * 4) { i ->
            val p = i / 4; val x = p % w - w / 2.0; val y = p / w - h / 2.0
            if (i % 4 == 3) -1 else (127 + 120 * Math.cos((x * x + y * y) / 420)).toInt().toByte()
        }); b.setImmutable()
        return Image.makeFromBitmap(b)
    }

    private fun error(preload: Int?, w: Int, h: Int, tw: Int, th: Int): Double {
        val src = rings(w, h)
        val f = File.createTempFile("ringe", ".png").apply { deleteOnExit(); writeBytes(src.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        val ctx = PlatformContext.INSTANCE
        val old = SingletonImageLoader.get(ctx)
        val loader = ImageLoader.Builder(ctx).memoryCache { MemoryCache.Builder().maxSizeBytes(64_000_000).build() }.components { add(SharpDecoder.Factory()) }.build()
        SingletonImageLoader.setUnsafe(loader)
        try {
            val url = f.toURI().toString()
            if (preload != null) runBlocking { loader.execute(ImageRequest.Builder(ctx).data(url).apply { if (preload > 0) size(preload, preload * 3 / 2) }.build()) }
            val scene = ImageComposeScene(tw, th, Density(1f)) {
                CompositionLocalProvider(LocalLayout provides RsLayout.wide(1366.dp)) { RsTheme { Box(Modifier.size(tw.dp, th.dp)) { RsImage(url, Modifier.size(tw.dp, th.dp)) } } }
            }
            var img: Image? = null
            repeat(60) { img = scene.render(it * 16_000_000L); Thread.sleep(12) }
            val a = Bitmap.makeFromImage(img!!); val b = SharpDecoder.shrink(src, tw, th)
            var sum = 0.0; var n = 0
            for (y in 4 until th - 4) for (x in 4 until tw - 4) { sum += abs((a.getColor(x, y) and 0xFF) - (b.getColor(x, y) and 0xFF)); n++ }
            scene.close()
            return sum / n
        } finally { SingletonImageLoader.setUnsafe(old) }
    }

    @Test fun immerScharf() {
        val r = listOf(null, 0, 500, 300, 120).associateWith { error(it, 600, 900, 250, 375) }
        r.forEach { (k, v) -> assertTrue("vorher $k: $v", v < 2.0) }
    }
}
