package at.romeserver.desktop

import at.romeserver.nativ.update.UpdateState
import at.romeserver.nativ.update.Updater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Updates am Linux-Rechner (vorläufig ohne Funktion – kommt mit dem Flatpak) */
class DesktopUpdater(override val current: String, private val platform: DesktopPlatform) : Updater {
    private val prefs = platform.prefs("rs-update")
    override val state: StateFlow<UpdateState> = MutableStateFlow(UpdateState.Idle)
    private val _notify = MutableStateFlow(prefs.getBoolean("notify", true))
    override val notify: StateFlow<Boolean> = _notify
    override fun setNotify(on: Boolean) { _notify.value = on; prefs.edit().putBoolean("notify", on).apply() }
    override fun check(force: Boolean) {}
    override fun start() {}
    override fun cancel() {}
    override fun dismissUpdated() {}
}
