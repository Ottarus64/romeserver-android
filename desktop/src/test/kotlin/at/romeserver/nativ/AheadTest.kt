package at.romeserver.nativ

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import at.romeserver.nativ.feature.home.SpotStage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

/** Rechner: Seiten bauen voraus, das Startbild wechselt erst, wenn das nächste Bild da ist */
class AheadTest {
    private fun run(frames: Int, content: @androidx.compose.runtime.Composable () -> Unit, done: () -> Boolean = { false }, each: (Int) -> Unit = {}) {
        val queue = ConcurrentLinkedQueue<Runnable>()
        val here = object : CoroutineDispatcher() { override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { queue += block } }
        val scene = ImageComposeScene(800, 600, Density(1f), coroutineContext = here, content = content)
        try {
            // der Vorausbauer rechnet in echter Zeit: ein ausgelasteter Rechner braucht mehr Bilder
            for (i in 0 until frames) { if (done()) break; while (true) (queue.poll() ?: break).run(); scene.render(i * 16_000_000L).close(); each(i); Thread.sleep(2) }
        } finally { scene.close() }
    }

    @Test fun listeBautVoraus() {
        val built = HashSet<Int>()
        run(600, {
            at.romeserver.desktop.Ahead.Host {
                LazyColumn(Modifier.fillMaxSize(), state = at.romeserver.nativ.design.pageListState()) {
                    items(40) { i -> built += i; Box(Modifier.fillMaxWidth().height(200.dp)) }
                }
            }
        }, done = { (built.maxOrNull() ?: 0) >= 15 })
        println("vorausgebaut: ${built.max()}")
        assertTrue("nur bis ${built.max()}", built.max() >= 14)
        assertTrue("zu viel: ${built.max()}", built.max() <= 20)
    }

    /** eine Raste: gleitet weich aus, ohne Sprung, der ganze Weg kommt an; am Anfang der Seite bleibt sie stehen */
    @Test fun mausradGleitet() {
        val list = androidx.compose.foundation.lazy.LazyListState()
        val pos = ArrayList<Int>()
        val queue = ConcurrentLinkedQueue<Runnable>()
        val here = object : CoroutineDispatcher() { override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { queue += block } }
        val scene = ImageComposeScene(800, 900, Density(1f), coroutineContext = here) {
            at.romeserver.desktop.Ahead.Host {
                LazyColumn(Modifier.fillMaxSize().then(at.romeserver.nativ.design.LocalWheel.current(list)), state = list) { items(60) { Box(Modifier.fillMaxWidth().height(200.dp)) } }
            }
        }
        fun wheel(y: Float) = scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Scroll, androidx.compose.ui.geometry.Offset(400f, 400f), androidx.compose.ui.geometry.Offset(0f, y))
        try {
            for (i in 0 until 400) {
                if (i == 10) wheel(3f)
                if (i == 200) wheel(-9f)
                while (true) (queue.poll() ?: break).run(); scene.render(i * 5_555_555L).close()
                pos += list.firstVisibleItemIndex * 200 + list.firstVisibleItemScrollOffset
            }
        } finally { scene.close() }
        val steps = pos.zipWithNext { a, b -> b - a }
        assertEquals("ganzer Weg", 90f, pos[199].toFloat(), 1.5f)
        assertTrue("kein Sprung: ${steps.max()}", steps.max() in 3..12)
        assertTrue("läuft aus", steps.subList(10, 199).count { it > 0 } > 25)
        assertEquals("oben ist Schluss", 0, pos.last())
    }

    @Test fun wechselWartetAufDasBild() {
        val st = SpotStage(4, 0)
        run(120, { LaunchedEffect(Unit) { st.run {} } }) { i ->
            if (i == 5) st.step(1)
            if (i in 6..15) assertEquals(0f, st.t, 0f)
            if (i == 15) st.ready[1] = true
        }
        assertEquals(1, st.cur); assertEquals(2, st.next); assertEquals(0f, st.t, 0f)
    }

    @Test fun schnelleKlicksEinWechsel() {
        val st = SpotStage(5, 0)
        val seen = ArrayList<Int>()
        (0 until 5).forEach { st.ready[it] = true }
        run(160, { LaunchedEffect(Unit) { st.run { seen += it } } }) { i -> if (i in 3..20 && i % 8 == 0) st.step(1) }
        assertEquals(2, st.cur); assertTrue("$seen", seen.size <= 2)
        st.step(-3); assertEquals(4, st.want)
    }
}
