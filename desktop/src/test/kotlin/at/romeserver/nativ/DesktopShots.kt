package at.romeserver.nativ

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsColors
import at.romeserver.nativ.design.RsTheme
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.test.FakeImageLoaderEngine
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.BeforeClass
import java.io.File

/**
 * Bildschirmfotos der Linux-App ohne Bildschirm: Compose zeichnet direkt in ein Bild (Skia), in 1920×1080 –
 * so sehe ich das 16:9-Layout, bevor es auf den Rechner kommt. Daten wie am Handy (shared/test/Fixtures.kt).
 */
@OptIn(ExperimentalCoilApi::class)
abstract class DesktopShots {
    companion object {
        @JvmStatic @BeforeClass
        fun setup() {
            at.romeserver.nativ.design.RsFont.family = at.romeserver.desktop.Fonts.roboto()
            val engine = FakeImageLoaderEngine.Builder().apply {
                (0 until 40).forEach { i -> intercept("img://$i", fakeImage(palette[i % palette.size], palette[(i + 3) % palette.size]).asImage()) }
                (logos.sender + logos.studios).forEach { intercept(it.logo!!, fakeLogo(it.name).asImage()) }
            }.default(fakeImage(0xFF333333.toInt(), 0xFF222222.toInt()).asImage()).build()
            SingletonImageLoader.setUnsafe(ImageLoader.Builder(PlatformContext.INSTANCE).components { add(engine) }.build())
        }

        /** Schriftzug wie die weißen Logos von Studios und Sendern */
        private fun fakeLogo(text: String): Bitmap {
            val f = org.jetbrains.skia.Font(org.jetbrains.skia.FontMgr.default.matchFamilyStyle(null, org.jetbrains.skia.FontStyle.BOLD), 60f)
            val line = org.jetbrains.skia.TextLine.make(text, f)
            val bmp = Bitmap(); bmp.allocN32Pixels(line.width.toInt() + 8, 76)
            org.jetbrains.skia.Canvas(bmp).drawTextLine(line, 4f, 58f, org.jetbrains.skia.Paint().apply { color = 0xFFE6E6E6.toInt() })
            bmp.setImmutable()
            return bmp
        }

        /** Platzhalter-Bild mit sanftem Verlauf (wie am Handy) */
        private fun fakeImage(a: Int, b: Int): Bitmap {
            val w = 400; val h = 600
            val px = ByteArray(w * h * 4)
            for (y in 0 until h) for (x in 0 until w) {
                // diagonaler Verlauf von a nach b (BGRA)
                val t = ((x.toFloat() / w) + (y.toFloat() / h)) / 2f
                val o = (y * w + x) * 4
                for ((k, sh) in listOf(0, 8, 16).withIndex()) {
                    val ca = (a shr sh) and 255; val cb = (b shr sh) and 255
                    px[o + k] = (ca + (cb - ca) * t).toInt().toByte()
                }
                px[o + 3] = -1
            }
            val bmp = Bitmap()
            bmp.allocPixels(org.jetbrains.skia.ImageInfo(w, h, org.jetbrains.skia.ColorType.BGRA_8888, org.jetbrains.skia.ColorAlphaType.OPAQUE))
            bmp.installPixels(px)
            bmp.setImmutable()
            return bmp
        }
    }

    /** wie in der App: Leiste links, Seite daneben */
    @Composable
    protected fun withRail(tab: at.romeserver.nativ.ui.Tab = at.romeserver.nativ.ui.Tab.START, settings: Boolean = false, page: @Composable () -> Unit) {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
            at.romeserver.nativ.ui.SideRail(tab, {}, {}, {}, {}, settings, null, "Romeo", offline = false, update = false)
            Box(Modifier.weight(1f).fillMaxSize()) { page() }
        }
    }

    /** ein Foto: [w]×[h] Bildpunkte bei [scale] (1.0 = Full-HD-Monitor ohne Skalierung) */
    protected fun shot(name: String, colors: RsColors = stahl, w: Int = 1920, h: Int = 1080, scale: Float = 1f, click: androidx.compose.ui.geometry.Offset? = null, content: @Composable () -> Unit) {
        // Alles auf dem Testfaden: ohne eigenen Verteiler wachten Animationen nach delay() auf einem fremden Faden auf und
        // zeichneten gleichzeitig mit – das riss gelegentlich ein Foto ab
        val queue = java.util.concurrent.ConcurrentLinkedQueue<Runnable>()
        val here = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { queue += block }
        }
        val drain = { while (true) (queue.poll() ?: break).run() }
        val scene = ImageComposeScene(w, h, Density(scale), coroutineContext = here) {
            CompositionLocalProvider(
                at.romeserver.nativ.design.LocalAutoPlay provides false,
            ) {
                val page = @Composable { RsTheme(colors) { Box(Modifier.fillMaxSize().background(Rs.colors.bg)) { content() } } }
                // schmale Fotos sind Handy-Ansichten: dort nichts vergrößern
                if (w / scale >= 900) at.romeserver.nativ.design.WideFrame { page() } else page()
            }
        }
        try {
            // Zeit laufen lassen: Bilder kommen asynchron, Einblendungen brauchen ein paar hundert Millisekunden
            var t = 0L
            // jedes Bild gleich freigeben (liegt im nativen Speicher, nicht im Java-Heap)
            repeat(50) { drain(); scene.render(t).close(); t += 25_000_000L; Thread.sleep(4) }
            // einmal antippen (Menüs) und wieder zur Ruhe kommen lassen
            click?.let { p ->
                scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, p); scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, p)
                repeat(30) { drain(); scene.render(t).close(); t += 25_000_000L; Thread.sleep(2) }
            }
            drain()
            val img = scene.render(t)
            val dir = File(System.getProperty("rs.shots") ?: "build/shots/linux").apply { mkdirs() }
            File(dir, "$name.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            img.close()
        } finally {
            scene.close()
        }
    }
}
