package at.romeserver.nativ

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import at.romeserver.nativ.design.RsTheme
import at.romeserver.nativ.player.SkipButton
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bedienung öffnen, während sich „Intro überspringen“ füllt: der Balken läuft weiter, der Knopf gleitet (Bild für Bild gemessen) */
class SkipButtonTest {
    @Test fun gleitetUndFuelltWeiter() {
        var controls by mutableStateOf(false)
        var seg by mutableStateOf<Pair<Long, String>?>(0L to "Intro überspringen")
        val sc = ImageComposeScene(600, 400) {
            RsTheme { Box(Modifier.fillMaxSize().background(Color.Black)) { SkipButton(seg, controls, 36.dp, 116.dp, Modifier.align(Alignment.BottomEnd)) {} } }
        }
        var t = 0L
        /** Unterkante und Füllung (0..1) in diesem Bild; null = nicht zu sehen */
        fun frame(): Pair<Int, Float>? {
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            val b = Bitmap.makeFromImage(sc.render(t * 1_000_000L)); t += 16
            val sum = { x: Int, y: Int -> b.getColor(x, y).let { (it shr 16 and 255) + (it shr 8 and 255) + (it and 255) } }
            val rows = (0 until 400).filter { y -> sum(500, y) > 30 }
            if (rows.isEmpty()) return null
            val y = rows.first() + 5
            val xs = (0 until 600).filter { sum(it, y) > 30 }
            // Akzent ist bunt, Glas ist grau
            val full = xs.count { x -> b.getColor(x, y).let { c -> val r = c shr 16 and 255; val g = c shr 8 and 255; val bl = c and 255; maxOf(r, g, bl) - minOf(r, g, bl) > 40 } }
            return rows.last() to full.toFloat() / xs.size
        }
        fun run(ms: Int) = List(ms / 16) { frame() }
        run(4_000)
        val before = frame()!!
        assertTrue("Füllung vorher ${before.second}", before.second in 0.2f..0.45f)
        controls = true
        val open = run(600).map { it!! }
        val steps = (listOf(before) + open).zipWithNext { a, b -> a.first - b.first }
        println("hoch: ${open.map { it.first }.distinct()} Füllung ${before.second} -> ${open.last().second}")
        assertTrue("springt: größter Schritt ${steps.max()}", steps.max() <= 14 && steps.min() >= 0)
        assertTrue("80 höher", before.first - open.last().first in 79..81)
        assertTrue("Füllung läuft stetig", (listOf(before) + open).zipWithNext { a, b -> b.second - a.second }.all { it in -0.01f..0.02f })
        controls = false
        val shut = run(600).map { it!! }
        assertTrue("wieder unten", shut.last().first == before.first)
        // Abschnitt vorbei: verschwindet an Ort und Stelle, ohne sich vorher zu leeren
        val f = shut.last(); seg = null
        run(120).filterNotNull().forEach { assertTrue("bleibt stehen $it", it.first in f.first - 1..f.first + 1) }
        run(500); assertTrue(frame() == null)
        // zurückgespult: wieder da, von vorne
        seg = 0L to "Intro überspringen"; run(500); assertTrue(frame()!!.second < 0.15f)
        sc.close()
    }
}
