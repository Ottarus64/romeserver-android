package at.romeserver.nativ.design

import androidx.compose.ui.text.font.FontFamily

/**
 * Schrift der App. Android: die System-Roboto (Standard); Linux setzt beim Start die mitgelieferte Roboto, damit es
 * auf jedem Linux gleich aussieht und nicht je nach System DejaVu oder Noto erscheint. Muss vor dem ersten Bild stehen.
 */
object RsFont {
    @Volatile var family: FontFamily = FontFamily.Default
}
