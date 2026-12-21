package at.romeserver.nativ.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** Bildschirmgröße in dp. Gleichnamig auch im Desktop-Modul – so sieht der gemeinsame Kern nur diese eine Funktion. */
@Composable
fun screenDp(): DpSize = LocalConfiguration.current.let { DpSize(it.screenWidthDp.dp, it.screenHeightDp.dp) }
