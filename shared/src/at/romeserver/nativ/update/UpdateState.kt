package at.romeserver.nativ.update

import kotlinx.coroutines.flow.StateFlow

/** eine Version auf GitHub (Android: APK, Linux: Flatpak) */
data class Release(val version: String, val url: String, val size: Long, val date: String, val notes: List<String>)

/** Zustand des Updaters – die Einstellungen zeigen ihn an */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    /** nach „Nach Updates suchen“: neueste Version läuft schon */
    data object UpToDate : UpdateState
    data class Available(val rel: Release) : UpdateState
    data class Downloading(val rel: Release, val progress: Float) : UpdateState
    /** heruntergeladen, wartet auf Erlaubnis „Unbekannte Apps installieren“ oder ein erneutes Antippen */
    data class Ready(val rel: Release, val needsPermission: Boolean = false) : UpdateState
    data class Installing(val rel: Release) : UpdateState
    /** [action]: Beschriftung des Knopfs, wenn etwas anderes hilft als „Erneut“ (Linux: Softwareverwaltung) */
    data class Failed(val msg: String, val rel: Release? = null, val action: String? = null) : UpdateState
    /** gerade aktualisiert (einmal nach dem Neustart) */
    data class Updated(val version: String) : UpdateState
}

/** Updates aus der App – Android lädt und installiert die APK, Linux das Flatpak */
interface Updater {
    val state: StateFlow<UpdateState>
    val notify: StateFlow<Boolean>
    val current: String
    fun setNotify(on: Boolean)
    fun check(force: Boolean = false)
    fun start()
    fun cancel()
    fun onResume() {}
    fun dismissUpdated()
}
