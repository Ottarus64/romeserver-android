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

    /** imageUrl: Poster der Karte (für das Poster), backdrop: Hintergrund (nie das Poster aufgeblasen) */
    data class Detail(val id: String, val title: String = "", val imageUrl: String? = null, val backdrop: String? = null, val logo: String? = null) : Route {
        override val key = "d:$id"
    }

    /** shuffle: 0 aus, 1 Zufall aus allen Folgen, 2 nur aus ungesehenen (dann ist auch „Nächste Folge“ zufällig) */
    data class Player(val id: String, val fromStart: Boolean = false, val audio: Int? = null, val sub: Int? = null, val shuffle: Int = 0) : Route {
        override val key = "p:$id"
    }

    /**
     * Eigene Folgenseite (wie bisher). dir: 0 = kommt als Blatt von unten (aus Serie/Start), ±1 = seitlich von der
     * Nachbarfolge (nächste von rechts, vorige von links) – dann ersetzt sie die bisherige Folge im Verlauf.
     */
    data class Episode(val id: String, val title: String = "", val imageUrl: String? = null, val dir: Int = 0, val seriesHint: String? = null) : Route {
        override val key = "e:$id"
    }

    data class Library(val id: String, val title: String) : Route {
        override val key = "l:$id"
    }

    data object Settings : Route { override val key = "settings" }
    /** Einstellungen gleich auf einer Seite (z. B. „Startseite anpassen“ → Aussehen, offline → Verbindung) */
    data class SettingsAt(val page: String) : Route { override val key = "settings:$page" }

    /** Seerr-Liste („Alle“, Genre gf-28, Studio st-2, Sender nw-213 …) */
    data class SeerrList(val list: String, val title: String, val logo: String? = null) : Route { override val key = "sl:$list" }

    /** Anfragen und Downloads zusammen: was unterwegs ist */
    data object Underway : Route { override val key = "unterwegs" }
    /** „Was gefällt dir?“ – Lieblingstitel aus der Bibliothek für die Empfehlungen */
    data object Taste : Route { override val key = "taste" }

    /** Stöbern: Bestbewertet, Genres, Studios und Sender – jede eine eigene Seite mit eigenem Schlüssel (sonst teilen sie sich, was gemerkt ist) */
    data object Best : Route { override val key = "best" }
    data object Genres : Route { override val key = "genres" }
    data object Studios : Route { override val key = "studios" }
    data object Senders : Route { override val key = "sender" }

    /** wer was darf (nur Admin) */
    data object Rights : Route { override val key = "rights" }
    /** auf das Gerät Geladenes (offline abspielbar) */
    data object OnDevice : Route { override val key = "geraet" }
    /** Download-Einstellungen (Stufen, Codecs, Datenraten; Admin für alle) */
    data object OfflineSettings : Route { override val key = "geraet-einst" }

    /** Kalender: neue Folgen der eigenen Serien und Angefragtes, das bald erscheint */
    data object Calendar : Route { override val key = "calendar" }

    /**
     * Seerr-Titel als eigene Seite (wie die Detailseite der Bibliothek, statt „Abspielen“ steht „Anfragen“).
     * request: gleich das Anfrage-Blatt öffnen (+ in der Suche).
     */
    data class Seerr(val art: String, val tmdb: Int, val titel: String = "", val poster: String? = null, val hinter: String? = null, val status: String = "", val request: Boolean = false, val logo: String? = null) : Route {
        override val key = "sq:$art:$tmdb"
    }

    /** Person, die nur Seerr kennt (TMDB-Nummer): Bild, Angaben, Filme und Serien – was es schon gibt, zuerst */
    data class SeerrPerson(val id: Int, val name: String = "", val imageUrl: String? = null) : Route { override val key = "sp:$id" }

    /** Sammlung bei Seerr (alle Teile, auf einmal anfragen) */
    data class SeerrCollection(val id: Int, val name: String = "", val poster: String? = null, val hinter: String? = null) : Route { override val key = "sc:$id" }

    // ---- Server verwalten (nur Admins) ----
    /** Angaben und Bilder eines Titels bearbeiten */
    data class EditMeta(val id: String, val title: String = "") : Route { override val key = "meta:$id" }
    /** Überblick: wer schaut, Zahlen, Speicher, Zuletzt; von hier zu den Bereichen */
    data object Admin : Route { override val key = "admin" }
    data object AdminUsers : Route { override val key = "admin-users" }
    data class AdminUser(val id: String, val name: String = "", val imageUrl: String? = null) : Route { override val key = "admin-user:$id" }
    data object AdminLibraries : Route { override val key = "admin-libs" }
    data object AdminTasks : Route { override val key = "admin-tasks" }
    /** Aktivität und Server-Protokolle (page: "aktivitaet" | "dateien") */
    data class AdminLogs(val page: String = "aktivitaet") : Route { override val key = "admin-logs" }
    data class AdminLogFile(val name: String) : Route { override val key = "admin-log:$name" }
    data object AdminPlugins : Route { override val key = "admin-plugins" }
    data object AdminIntros : Route { override val key = "admin-intros" }
    data object AdminServer : Route { override val key = "admin-server" }
    data object AdminBackups : Route { override val key = "admin-backups" }
    data object AdminDevices : Route { override val key = "admin-devices" }

    /** Person: Bild, Angaben und was es von ihr in der Bibliothek gibt */
    data class Person(val id: String, val name: String = "", val imageUrl: String? = null) : Route { override val key = "pe:$id" }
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

    /** oberste Seite austauschen (Wischen zur Nachbarfolge: Zurück führt dann zur Serie, nicht durch alle Folgen) */
    fun replace(r: Route) {
        val s = stacks.getValue(tab)
        if (s.size > 1) s[s.lastIndex] = r else s.add(r)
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
