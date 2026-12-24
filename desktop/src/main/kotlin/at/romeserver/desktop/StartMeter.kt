package at.romeserver.desktop

import androidx.compose.runtime.withFrameNanos
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.platform.Timber
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** nur mit --debug: wann das erste Bild und die Startseite stehen und wie flüssig die ersten Sekunden laufen */
object StartMeter {
    private fun age() = System.currentTimeMillis() - ProcessHandle.current().info().startInstant().get().toEpochMilli()

    /** [tour]: danach von selbst Anfragen und Zufall öffnen (nur zum Messen) */
    suspend fun run(graph: AppGraph, tour: Boolean = false) = coroutineScope {
        launch { graph.homeReady.first { it }; Timber.i("Start: Startseite bereit nach %d ms", age()) }
        launch {
            var on = false; var n = 0; var worst = 0L; var sum = 0L
            at.romeserver.nativ.feature.home.SpotStage.meter = { b -> if (b) { n = 0; worst = 0; sum = 0 } else if (n > 0) Timber.i("Start: Bildwechsel mit %d Bildern/s, längstes Bild %.1f ms", n * 1_000_000_000L / sum.coerceAtLeast(1), worst / 1e6); on = b }
            var last = System.nanoTime()
            while (true) { withFrameNanos { }; val now = System.nanoTime(); if (on) { n++; sum += now - last; worst = maxOf(worst, now - last) }; last = now }
        }
        withFrameNanos { }
        Timber.i("Start: erstes Bild nach %d ms", age())
        repeat(if (tour) 14 else 12) { part ->
            if (tour) when (part) { 5 -> "zufall"; 7 -> "anfragen"; else -> null }?.let { Timber.i("Start: jetzt %s", it); graph.shortcuts.tryEmit(it) }
            val t0 = System.nanoTime(); var last = t0; var n = 0; var slow = 0; var worst = 0L
            while (System.nanoTime() - t0 < 2_500_000_000L) {
                withFrameNanos { }
                val now = System.nanoTime(); val gap = (now - last) / 1_000_000; last = now
                n++; if (gap > 34) slow++; if (gap > worst) worst = gap
            }
            Timber.i("Start: Abschnitt %d – %d Bilder/s, %d Hänger über 34 ms, längster %d ms", part + 1, (n / 2.5).toInt(), slow, worst)
        }
    }
}
