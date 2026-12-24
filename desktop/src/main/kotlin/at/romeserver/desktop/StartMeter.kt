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
    suspend fun run(graph: AppGraph, tour: Boolean = false, scroll: Boolean = false) = coroutineScope {
        if (scroll) { launch { scrolling(graph) }; return@coroutineScope }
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

    /** [scroll]: die Startseite wie mit dem Mausrad hinunter und wieder hinauf (erster Weg: alles neu, dann schon gesehen) */
    private suspend fun scrolling(graph: AppGraph) = coroutineScope {
        graph.homeReady.first { it }
        kotlinx.coroutines.delay(2_500)
        for ((name, dir) in listOf("hinunter, neu" to 1, "hinauf" to -1, "hinunter, bekannt" to 1, "hinauf 2" to -1)) {
            val list = Ahead.lastPage ?: return@coroutineScope
            val gaps = ArrayList<Float>(); Ahead.work.clear(); val where = ArrayList<String>();
            val meter = launch { var last = withFrameNanos { it }; while (true) {
                val now = withFrameNanos { it }; val g = (now - last) / 1e6f; gaps += g; last = now
                if (g > 12) where += "%d+%d: %.0f".format(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, g)
            } }
            // das Mausrad: alle 70 ms eine Raste (gut 110 Bildpunkte)
            repeat(70) { Wheel.last?.add(dir * 114f); kotlinx.coroutines.delay(70) }
            kotlinx.coroutines.delay(500); meter.cancel()
            val sorted = gaps.sorted()
            Timber.i("Scrollen %s: %d Bilder in %d ms, mittel %.1f, 99 %% unter %.1f, längstes %.1f ms; über 12 ms: %d, über 25 ms: %d; Vorausbau längster %.1f ms, über 5 ms: %d; Stelle %d", name, gaps.size, gaps.sum().toInt(), gaps.average(), sorted[(sorted.size * 0.99).toInt()], sorted.last(), gaps.count { it > 12 }, gaps.count { it > 25 }, (Ahead.work.maxOrNull() ?: 0L) / 1e6, Ahead.work.count { it > 5_000_000 }, list.firstVisibleItemIndex)
            if (where.isNotEmpty()) Timber.i("Scrollen lang: %s", where.joinToString(" | "))
            kotlinx.coroutines.delay(700)
        }
        Timber.i("Scrollen fertig")
    }
}
