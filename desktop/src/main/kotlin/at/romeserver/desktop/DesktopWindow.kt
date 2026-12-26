package at.romeserver.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import at.romeserver.nativ.platform.Timber
import kotlinx.coroutines.delay

/** Zugriff auf das Fenster (Vollbild) für den Player – Main setzt den Zustand beim Start */
object DesktopWindow {
    @Volatile var state: WindowState? = null
    /** Text in die Zwischenablage (Main hängt die des Fensters ein) */
    @Volatile var copy: (String) -> Unit = {}
    /**
     * Vollbild direkt am Fenster schalten (Main hängt es ein). Nicht über [WindowState.placement]: dabei nimmt Nucleus erst
     * „maximiert“ weg und setzt es beim Verlassen neu – das Fenster schrumpfte kurz auf die kleine Größe, rechts fehlte ein
     * Stück. So bleibt es unter dem Vollbild maximiert und steht danach sofort richtig da.
     */
    @Volatile var native: ((Boolean) -> Unit)? = null
    private var full by mutableStateOf(false)

    /** liest den Fensterzustand (in Compose gelesen: zeichnet bei Änderung neu) */
    val isFullscreen: Boolean get() = full

    fun fullscreen(on: Boolean) {
        val n = native ?: return
        if (on == full) return
        full = on
        n(on)
    }

    /**
     * Gemerkte Fenstergröße nur nehmen, wenn sie noch wie ein Fenster aussieht: fast so groß wie der Bildschirm geriet beim
     * Verkleinern ein Fenster, das weder maximiert noch handlich war – dann die normale Größe.
     */
    fun sane(saved: DpSize, normal: DpSize, screen: DpSize?): DpSize = when {
        saved.width < 600.dp || saved.height < 400.dp -> normal
        screen != null && (saved.width > screen.width * 0.94f || saved.height > screen.height * 0.92f) -> normal
        else -> saved
    }

    /** der Desktop hat selbst umgeschaltet (Fenstermenü, Kürzel) */
    fun placed(p: WindowPlacement) { full = p == WindowPlacement.Fullscreen }

    /** Prüfen (--debug --vollbild): maximiert → Vollbild → zurück, jede Fenstergröße mit Zeit ins Protokoll */
    suspend fun probe(size: () -> Any) {
        val t0 = System.nanoTime(); var last: Any? = null
        suspend fun watch(what: String, ms: Long) {
            Timber.i("Fenster %d ms: → %s", (System.nanoTime() - t0) / 1_000_000, what)
            val end = System.nanoTime() + ms * 1_000_000
            while (System.nanoTime() < end) {
                val n = size() to state?.placement
                if (n != last) { last = n; Timber.i("Fenster %d ms: %s", (System.nanoTime() - t0) / 1_000_000, n) }
                delay(4)
            }
        }
        watch("Start", 2_000)
        state?.placement = WindowPlacement.Maximized; watch("maximiert", 1_500)
        state?.placement = WindowPlacement.Fullscreen; watch("Vollbild (alter Weg)", 1_500)
        state?.placement = WindowPlacement.Maximized; watch("zurück (alter Weg)", 1_500)
        fullscreen(true); watch("Vollbild (neu)", 1_500)
        fullscreen(false); watch("zurück (neu)", 1_500)
        state?.placement = WindowPlacement.Floating; watch("klein", 1_500)
        fullscreen(true); watch("Vollbild aus klein (neu)", 1_500)
        fullscreen(false); watch("zurück nach klein (neu)", 1_500)
        Timber.i("Fenster fertig")
    }
}
