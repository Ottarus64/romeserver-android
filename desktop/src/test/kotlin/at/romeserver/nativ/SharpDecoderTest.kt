package at.romeserver.nativ

import at.romeserver.desktop.SharpDecoder
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** feine Muster müssen beim Verkleinern zu Grau werden – mit Coils eigenem Verkleinern blieben sie hart schwarz/weiß (Zacken) */
class SharpDecoderTest {
    private fun checker(n: Int): Image {
        val b = Bitmap().apply { allocN32Pixels(n, n) }
        val px = ByteArray(n * n * 4) { i -> val p = i / 4; if (i % 4 == 3) -1 else if ((p % n + p / n) % 2 == 0) -1 else 0 }
        b.installPixels(px); b.setImmutable()
        return Image.makeFromBitmap(b)
    }

    @Test fun keineZacken() = listOf(100, 64, 75).forEach { t ->
        val b = SharpDecoder.shrink(checker(300), t, t)
        assertEquals(t, b.width)
        for (y in 4 until t - 4) for (x in 4 until t - 4) {
            val g = b.getColor(x, y) and 0xFF
            assertTrue("$t: $x,$y = $g", g in 90..165)
        }
    }
}
