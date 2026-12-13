package at.romeserver.nativ.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList

/** Wohin es geht. Die Detailseite bekommt einen „Vorgeschmack“ mit (Titel, Bild), damit sie sofort etwas zeigt. */
@Immutable
sealed interface Route {
    val key: String

    data object Root : Route { override val key = "root" }

    data class Detail(val id: String, val title: String = "", val imageUrl: String? = null) : Route {
        override val key = "d:$id"
    }

    data class Player(val id: String, val fromStart: Boolean = false) : Route {
        override val key = "p:$id"
    }

    data class Library(val id: String, val title: String) : Route {
        override val key = "l:$id"
    }

    data object Settings : Route { override val key = "settings" }
}

/** Ein eigener Verlauf je Bereich (wie in gewohnten Apps): Wechsel zwischen Start und Merkliste behält, wo man war */
class Navigator {
    var tab by mutableStateOf(Tab.START)
        private set
    private val stacks: Map<Tab, SnapshotStateList<Route>> = Tab.entries.associateWith { mutableStateListOf<Route>(Route.Root) }

    fun stack(t: Tab = tab): List<Route> = stacks.getValue(t)
    val top: Route get() = stacks.getValue(tab).last()
    val depth: Int get() = stacks.getValue(tab).size

    fun select(t: Tab) {
        // nochmal auf den aktiven Bereich: zurück zu seiner Hauptseite
        if (t == tab) { val s = stacks.getValue(t); while (s.size > 1) s.removeAt(s.lastIndex) }
        tab = t
    }

    /** zur Startseite (Romeserver-Zeichen auf Detailseiten) */
    fun home() {
        val s = stacks.getValue(tab); while (s.size > 1) s.removeAt(s.lastIndex)
        tab = Tab.START
    }

    fun push(r: Route) {
        val s = stacks.getValue(tab)
        if (s.last() != r) s.add(r)
    }

    /** true = etwas geschlossen; false = schon ganz oben auf Start (dann darf das System die App schließen) */
    fun back(): Boolean {
        val s = stacks.getValue(tab)
        if (s.size > 1) { s.removeAt(s.lastIndex); return true }
        if (tab != Tab.START) { tab = Tab.START; return true }
        return false
    }
}
