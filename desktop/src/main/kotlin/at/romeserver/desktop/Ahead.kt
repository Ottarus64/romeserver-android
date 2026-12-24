package at.romeserver.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.LocalPlatformPrefetchScheduler
import androidx.compose.ui.platform.PlatformPrefetchRequest
import androidx.compose.ui.platform.PlatformPrefetchRequestScope
import androidx.compose.ui.platform.PlatformPrefetchScheduler
import androidx.compose.ui.unit.dp
import at.romeserver.nativ.design.LocalPageList
import at.romeserver.nativ.design.LocalRowList
import at.romeserver.nativ.design.LocalWheel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.yield

/**
 * Listen bauen über den Rand hinaus vor: Besetzung, Reihen und Poster sind beim Scrollen schon da. Das Fenster ist so groß,
 * dass die Startseite ganz steht, bevor jemand scrollt – während der Bewegung ist dann nichts mehr zu bauen.
 */
@OptIn(ExperimentalFoundationApi::class)
object Ahead {
    private val pageWindow = LazyLayoutCacheWindow(ahead = 2600.dp, behind = 2600.dp)
    private val rowWindow = LazyLayoutCacheWindow(ahead = 500.dp, behind = 400.dp)
    /** nur zum Messen (--debug): die zuletzt geöffnete Seite und wie lange je Bild vorausgebaut wurde */
    var lastPage: LazyListState? = null
        private set
    val work = ArrayList<Long>()
    val page: @Composable () -> LazyListState = { rememberLazyListState(pageWindow).also { lastPage = it } }
    val row: @Composable () -> LazyListState = { rememberLazyListState(rowWindow) }

    @OptIn(InternalComposeUiApi::class)
    @Composable
    fun Host(content: @Composable () -> Unit) {
        val idle = remember { IdleBuilder() }
        LaunchedEffect(idle) { idle.run() }
        CompositionLocalProvider(LocalPlatformPrefetchScheduler provides idle, LocalPageList provides page, LocalRowList provides row, LocalWheel provides Wheel.modifier, content = content)
    }
}

/**
 * Compose hat am Rechner keinen Vorausbauer (die Aufträge der Listen verfallen dort). Dieser hier arbeitet sie zwischen den
 * Bildern ab, je Bild nur ein kleines Stück: bei 180 Bildern je Sekunde bleiben sonst nur 5,5 ms für alles.
 */
@OptIn(InternalComposeUiApi::class)
internal class IdleBuilder(private val budget: Long = 2_500_000L) : PlatformPrefetchScheduler {
    private val high = ArrayDeque<PlatformPrefetchRequest>()
    private val low = ArrayDeque<PlatformPrefetchRequest>()
    private val wake = Channel<Unit>(Channel.CONFLATED)

    override fun scheduleHighPriorityPrefetch(request: PlatformPrefetchRequest) { high += request; wake.trySend(Unit) }
    override fun scheduleLowPriorityPrefetch(request: PlatformPrefetchRequest) { low += request; wake.trySend(Unit) }

    suspend fun run() {
        // Compose fängt ein Stück nur an, wenn die gemeldete Zeit für seine Schätzung reicht. Schwere Reihen kämen mit dem festen
        // Maß nie dran – wer nicht fertig wird, bekommt deshalb von Bild zu Bild mehr (höchstens das 16-fache).
        var stuck = 0
        while (true) {
            if (high.isEmpty() && low.isEmpty()) wake.receive()
            withFrameNanos { }
            // erst das Bild selbst, dann das Vorausbauen
            yield()
            // … und solange sich die Seite bewegt, höchstens das Doppelte: 40 ms am Stück sah man als Ruck
            val end = System.nanoTime() + (budget shl (stuck / 2).coerceAtMost(if (Wheel.moving) 1 else 4))
            val start = System.nanoTime()
            val scope = object : PlatformPrefetchRequestScope { override fun availableTimeNanos() = (end - System.nanoTime()).coerceAtLeast(0L) }
            while (System.nanoTime() < end) {
                val from = if (high.isNotEmpty()) high else low
                val r = from.removeFirstOrNull() ?: break
                // noch nicht fertig: gleich im nächsten Bild weiter
                if (with(r) { scope.execute() }) { from.addFirst(r); stuck++; break }
                stuck = 0
                if (System.nanoTime() - start > budget) break
            }
            if (DesktopLog.echo) Ahead.work += System.nanoTime() - start
        }
    }
}
