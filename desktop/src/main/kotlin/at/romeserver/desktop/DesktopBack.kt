package at.romeserver.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * „Zurück“ am Desktop (Esc, Alt+←, Zurück-Taste der Maus): wie Androids BackHandler gewinnt der zuletzt
 * hinzugekommene, eingeschaltete Empfänger – also das oberste Menü vor der Seite darunter.
 */
object DesktopBack {
    private class Entry(@Volatile var enabled: Boolean, val run: () -> Unit)
    private val stack = ArrayList<Entry>()

    /** true = jemand hat es übernommen */
    fun dispatch(): Boolean {
        val e = synchronized(stack) { stack.lastOrNull { it.enabled } } ?: return false
        e.run()
        return true
    }

    val handler: @Composable (Boolean, () -> Unit) -> Unit = { enabled, onBack ->
        val cb by rememberUpdatedState(onBack)
        val entry = remember { Entry(enabled) { cb() } }
        SideEffect { entry.enabled = enabled }
        DisposableEffect(entry) {
            synchronized(stack) { stack.add(entry) }
            onDispose { synchronized(stack) { stack.remove(entry) } }
        }
    }
}
