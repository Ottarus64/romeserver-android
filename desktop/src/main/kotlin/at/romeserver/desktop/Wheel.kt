package at.romeserver.desktop

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Mausrad: Compose schiebt die Seite je Raste in 25 ms gleichmäßig weiter und lässt sie bis zur nächsten stehen – bei 180
 * Bildern je Sekunde ein deutliches Stottern. Hier gleitet sie dem Ziel nach und läuft weich aus; der Weg je Raste ist derselbe.
 */
internal class Wheel(private val state: ScrollableState) {
    private var rest = 0f
    private val wake = Channel<Unit>(Channel.CONFLATED)

    fun add(px: Float) {
        // Richtungswechsel gilt sofort, der alte Rest verfällt
        if (rest * px < 0f) rest = 0f
        rest += px
        wake.trySend(Unit)
    }

    suspend fun run() {
        while (true) {
            if (abs(rest) < 0.5f) wake.receive()
            try {
                state.scroll {
                    count++
                    try {
                        var last = withFrameNanos { it }
                        while (abs(rest) >= 0.5f) {
                            val now = withFrameNanos { it }
                            val dt = ((now - last) / 1e6f).coerceIn(0f, 34f); last = now
                            // je Bild ein fester Anteil des Rests, unabhängig von der Bildrate; das letzte Stück in einem
                            val d = if (abs(rest) < 1f) rest else rest * (1f - exp(-dt / GLIDE_MS))
                            rest -= d
                            // am Anfang oder Ende der Seite: nichts mehr nachschieben
                            if (d != 0f && abs(scrollBy(d)) < abs(d) * 0.5f) rest = 0f
                        }
                    } finally { count-- }
                }
            } catch (e: CancellationException) {
                // eine andere Bewegung hat übernommen (z. B. an den Anfang springen) – oder die Seite ist weg
                currentCoroutineContext().ensureActive()
                rest = 0f
            }
        }
    }

    companion object {
        private const val GLIDE_MS = 75f
        private var count = 0
        val moving get() = count > 0
        /** nur zum Messen (--debug): das Rad der zuletzt geöffneten Seite */
        var last: Wheel? = null
            private set

        @OptIn(ExperimentalComposeUiApi::class)
        val modifier: @Composable (ScrollableState) -> Modifier = { state ->
            val w = remember(state) { Wheel(state) }
            LaunchedEffect(w) { last = w; w.run() }
            Modifier.pointerInput(w) {
                awaitPointerEventScope {
                    while (true) {
                        // vor den Listen darin; waagrecht (Umschalt, seitliches Rad) bleibt bei den Reihen
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.type != PointerEventType.Scroll || e.keyboardModifiers.isCtrlPressed || e.keyboardModifiers.isShiftPressed) continue
                        val c = e.changes.firstOrNull() ?: continue
                        val by = c.scrollDelta
                        if (by.y == 0f || abs(by.x) > abs(by.y)) continue
                        val lines = (e.nativeEvent as? java.awt.event.MouseWheelEvent)?.scrollAmount ?: 1
                        w.add(by.y * lines * sqrt(size.height.toFloat()))
                        e.changes.forEach { it.consume() }
                    }
                }
            }
        }
    }
}
