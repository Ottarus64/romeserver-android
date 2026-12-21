package at.romeserver.desktop

import at.romeserver.nativ.platform.Timber
import at.romeserver.nativ.update.Release
import at.romeserver.nativ.update.UpdateState
import at.romeserver.nativ.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Updates am Linux-Rechner. Welche Version die neueste ist, steht in latest.json neben dem Flatpak-Repo (GitHub Pages).
 * Aktualisiert wird über das Flatpak-Portal (wie „Aktualisieren“ in der Softwareverwaltung, ohne Terminal); danach
 * startet die App in der neuen Version neu. Außerhalb des Flatpaks öffnet „Aktualisieren“ nur die Seite.
 */
class DesktopUpdater(override val current: String, private val platform: DesktopPlatform) : Updater {
    private val prefs = platform.prefs("rs-update")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    override val state: StateFlow<UpdateState> = _state
    private val _notify = MutableStateFlow(prefs.getBoolean("notify", true))
    override val notify: StateFlow<Boolean> = _notify
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
    private val flatpak = System.getenv("FLATPAK_ID") != null
    private var job: Job? = null
    private var latest: Release? = null

    init {
        // gerade aktualisiert? (einmal nach dem Neustart melden)
        val was = prefs.getString("version", null)
        if (was != null && was != current && newer(current, was)) _state.value = UpdateState.Updated(current)
        prefs.edit().putString("version", current).apply()
    }

    override fun setNotify(on: Boolean) { _notify.value = on; prefs.edit().putBoolean("notify", on).apply() }

    override fun check(force: Boolean) {
        val s = _state.value
        if (s is UpdateState.Checking || s is UpdateState.Downloading || s is UpdateState.Installing) return
        if (s is UpdateState.Updated && !force) return
        // höchstens alle 6 h von selbst nachsehen
        val last = prefs.getLong("checked", 0L)
        if (!force && System.currentTimeMillis() - last < 6 * 3600_000L) { latest?.let { if (newer(it.version, current)) _state.value = UpdateState.Available(it) }; return }
        if (force) _state.value = UpdateState.Checking
        job = scope.launch {
            val rel = runCatching { fetch() }.onFailure { Timber.w(it, "Update-Prüfung") }.getOrNull()
            prefs.edit().putLong("checked", System.currentTimeMillis()).apply()
            latest = rel
            _state.value = when {
                rel != null && newer(rel.version, current) -> UpdateState.Available(rel)
                rel == null && force -> UpdateState.Failed("Keine Verbindung zu GitHub")
                force -> UpdateState.UpToDate
                else -> UpdateState.Idle
            }
        }
    }

    private fun fetch(): Release? {
        val req = HttpRequest.newBuilder(URI(LATEST)).timeout(Duration.ofSeconds(15)).header("User-Agent", "Romeserver-Linux/$current").build()
        val r = http.send(req, HttpResponse.BodyHandlers.ofString())
        if (r.statusCode() != 200) return null
        val j = JSONObject(r.body())
        val notes = j.optJSONArray("notes")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        return Release(j.getString("version"), PAGE, j.optLong("size"), j.optString("date"), notes)
    }

    /** „Aktualisieren“: im Flatpak über das Portal laden; ist es fertig, ein zweites Mal = neu starten */
    override fun start() {
        val s = _state.value
        if (s is UpdateState.Ready) { restart(); return }
        val rel = (s as? UpdateState.Available)?.rel ?: (s as? UpdateState.Failed)?.rel ?: latest ?: return check(true)
        if (!flatpak) { platform.openUrl(PAGE); return }
        job?.cancel()
        _state.value = UpdateState.Downloading(rel, 0f)
        job = scope.launch {
            val ok = runCatching { portalUpdate(rel) }.onFailure { Timber.w(it, "Flatpak-Update") }.getOrDefault(false)
            if (!ok && _state.value is UpdateState.Downloading) _state.value = UpdateState.Failed("Aktualisieren ging nicht – bitte in der Softwareverwaltung aktualisieren", rel)
        }
    }

    /**
     * Flatpak-Portal: Überwachung anlegen, „Update“ aufrufen und den Fortschritt mitlesen (Signal „Progress“:
     * status 0 läuft, 1 nichts zu tun, 2 fertig, 3 Fehler; progress 0–100).
     */
    private fun portalUpdate(rel: Release): Boolean {
        val mon = ProcessBuilder("gdbus", "monitor", "--session", "--dest", "org.freedesktop.portal.Flatpak").redirectErrorStream(true).start()
        try {
            Thread.sleep(150)
            val created = gdbus("--dest", "org.freedesktop.portal.Flatpak", "--object-path", "/org/freedesktop/portal/Flatpak",
                "--method", "org.freedesktop.portal.Flatpak.CreateUpdateMonitor", "{}") ?: return false
            val path = Regex("objectpath '([^']+)'").find(created)?.groupValues?.get(1) ?: return false
            gdbus("--dest", "org.freedesktop.portal.Flatpak", "--object-path", path,
                "--method", "org.freedesktop.portal.Flatpak.UpdateMonitor.Update", "", "{}") ?: return false
            val reader = mon.inputStream.bufferedReader()
            val deadline = System.currentTimeMillis() + 30 * 60_000L
            while (System.currentTimeMillis() < deadline) {
                val line = reader.readLine() ?: return false
                if (!line.contains(path) || !line.contains("Progress")) continue
                val status = Regex("'status': <uint32 (\\d+)>").find(line)?.groupValues?.get(1)?.toIntOrNull()
                val p = Regex("'progress': <uint32 (\\d+)>").find(line)?.groupValues?.get(1)?.toIntOrNull()
                when (status) {
                    0 -> _state.value = UpdateState.Downloading(rel, (p ?: 0) / 100f)
                    1, 2 -> { _state.value = UpdateState.Ready(rel); return true }
                    3 -> {
                        val err = Regex("'error_message': <'([^']*)'>").find(line)?.groupValues?.get(1)
                        _state.value = UpdateState.Failed(err?.ifBlank { null } ?: "Aktualisieren fehlgeschlagen", rel)
                        return true
                    }
                }
            }
            return false
        } finally {
            mon.destroy()
        }
    }

    /** neue Version starten (Portal „Spawn“ mit „neueste Version“) und diese beenden */
    private fun restart() {
        val s = _state.value as? UpdateState.Ready ?: return
        _state.value = UpdateState.Installing(s.rel)
        scope.launch {
            val ok = gdbus(
                "--dest", "org.freedesktop.portal.Flatpak", "--object-path", "/org/freedesktop/portal/Flatpak",
                "--method", "org.freedesktop.portal.Flatpak.Spawn", "b'/'", "[b'romeserver']", "{}", "{}", "uint32 4", "{}",
            ) != null
            if (ok) {
                platform.flushPrefs()
                kotlin.system.exitProcess(0)
            } else _state.value = UpdateState.Failed("Bitte die App neu starten", s.rel)
        }
    }

    private fun gdbus(vararg args: String): String? = runCatching {
        val p = ProcessBuilder(listOf("gdbus", "call", "--session") + args).redirectErrorStream(true).start()
        if (!p.waitFor(20, TimeUnit.SECONDS)) { p.destroy(); return null }
        val out = p.inputStream.bufferedReader().readText()
        if (p.exitValue() != 0) { Timber.w("gdbus: %s", out.take(300)); null } else out
    }.getOrNull()

    override fun cancel() {
        job?.cancel()
        latest?.let { _state.value = UpdateState.Available(it) } ?: run { _state.value = UpdateState.Idle }
    }

    override fun dismissUpdated() { if (_state.value is UpdateState.Updated) _state.value = UpdateState.Idle }

    companion object {
        const val PAGE = "https://ottarus64.github.io/romeserver-android/"
        const val LATEST = PAGE + "latest.json"

        /** „2.1.10“ neuer als „2.1.9“ (Zahl für Zahl) */
        fun newer(a: String, b: String): Boolean {
            val x = a.split('.').map { it.toIntOrNull() ?: 0 }
            val y = b.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(x.size, y.size)) {
                val d = (x.getOrNull(i) ?: 0) - (y.getOrNull(i) ?: 0)
                if (d != 0) return d > 0
            }
            return false
        }
    }
}
