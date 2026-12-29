package at.romeserver.nativ.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableSharedFlow

/*
 * Knopf der Leiste noch einmal antippen: die Hauptseite dieses Bereichs gleitet nach oben. Root meldet den Bereich,
 * jede Hauptseite hört mit ihrer Liste darauf.
 */
val LocalToTop = staticCompositionLocalOf { MutableSharedFlow<Tab>(extraBufferCapacity = 1) }

@Composable
fun ToTop(tab: Tab, list: LazyListState) = ToTop(tab, list) {
    // von weit unten erst ein Stück vorspringen: durch alle Reihen zu fahren dauerte und lüde unterwegs jedes Bild
    if (list.firstVisibleItemIndex > 5) list.scrollToItem(5)
    list.animateScrollToItem(0)
}

@Composable
fun ToTop(tab: Tab, grid: LazyGridState) = ToTop(tab, grid) {
    if (grid.firstVisibleItemIndex > 18) grid.scrollToItem(18)
    grid.animateScrollToItem(0)
}

@Composable
private fun ToTop(tab: Tab, state: Any, up: suspend () -> Unit) {
    val taps = LocalToTop.current
    LaunchedEffect(taps, state) { taps.collect { if (it == tab) up() } }
}
