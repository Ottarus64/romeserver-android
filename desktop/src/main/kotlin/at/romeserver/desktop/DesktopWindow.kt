package at.romeserver.desktop

import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState

/** Zugriff auf das Fenster (Vollbild) für den Player – Main setzt den Zustand beim Start */
object DesktopWindow {
    @Volatile var state: WindowState? = null
    /** Text in die Zwischenablage (Main hängt die des Fensters ein) */
    @Volatile var copy: (String) -> Unit = {}
    private var before = WindowPlacement.Floating

    /** liest den Fensterzustand (in Compose gelesen: zeichnet bei Änderung neu) */
    val isFullscreen: Boolean get() = state?.placement == WindowPlacement.Fullscreen

    fun fullscreen(on: Boolean) {
        val s = state ?: return
        if (on && s.placement != WindowPlacement.Fullscreen) { before = s.placement; s.placement = WindowPlacement.Fullscreen }
        else if (!on && s.placement == WindowPlacement.Fullscreen) s.placement = before
    }
}
