package at.romeserver.nativ.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize

/** Am Desktop zählt die Fenstergröße, nicht der Monitor (Gegenstück zur Android-Fassung im app-Modul) */
@Composable
fun screenDp(): DpSize {
    val px = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { DpSize(px.width.toDp(), px.height.toDp()) }
}
