package at.romeserver.nativ.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import at.romeserver.nativ.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Eine veröffentlichte Version (GitHub-Release) */
@Immutable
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
    data class Failed(val msg: String, val rel: Release? = null) : UpdateState
    /** gerade aktualisiert (einmal nach dem Neustart) */
    data class Updated(val version: String) : UpdateState
}

/**
 * Updates direkt aus der App (wie in der bisherigen App, RsUpdater): fragt die Releases des öffentlichen Repositorys
 * ab (ohne Schlüssel), lädt die APK, prüft, dass sie dieselbe App mit höherer Version und unserer Signatur ist, und gibt
 * sie an Androids Paket-Installer. Ab dem zweiten Update fragt Android meist nicht mehr nach. Geprüft wird beim Start
 * höchstens alle 6 Stunden, auf Wunsch sofort.
 */
class Updater(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("rs-update", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).followRedirects(true).build()

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    @Volatile private var latest: Release? = prefs.getString("last", null)?.let { runCatching { parseCached(JSONObject(it)) }.getOrNull() }
    private var job: Job? = null

    val current: String get() = BuildConfig.VERSION_NAME

    /** beim Öffnen der App melden, wenn es eine neue Version gibt (Einstellungen → App & Updates; Standard: an) */
    private val _notify = MutableStateFlow(prefs.getBoolean("hinweis", true))
    val notify: StateFlow<Boolean> = _notify
    fun setNotify(on: Boolean) { _notify.value = on; prefs.edit { putBoolean("hinweis", on) } }

    init {
        instance = this
        // gerade aktualisiert? (Version, die installiert werden sollte, läuft jetzt)
        prefs.getString("installing", null)?.let { v ->
            prefs.edit { remove("installing") }
            File(app.cacheDir, "update").deleteRecursively()
            if (v == current) _state.value = UpdateState.Updated(v)
        }
    }

    // ---- Versionen vergleichen (0.1.9 < 0.1.10 < 0.2.0) ----
    private fun parts(v: String): List<Int>? {
        val p = v.trim().removePrefix("n-").removePrefix("v").split('.').map { it.toIntOrNull() }
        return if (p.any { it == null }) null else p.filterNotNull()
    }

    private fun newer(a: String, b: String): Boolean {
        val x = parts(a) ?: return false
        val y = parts(b) ?: return false
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return false
    }

    /** Nach Updates sehen: force = sofort (Knopf), sonst höchstens alle 6 h */
    fun check(force: Boolean = false) {
        val s = _state.value
        if (s is UpdateState.Downloading || s is UpdateState.Installing || s is UpdateState.Checking) return
        val age = System.currentTimeMillis() - prefs.getLong("at", 0L)
        if (!force && latest != null && age in 0..6 * 3_600_000L) { show(latest, force = false); return }
        if (force) _state.value = UpdateState.Checking
        scope.launch {
            try {
                val rel = fetch()
                latest = rel
                prefs.edit { putString("last", rel?.let { cache(it).toString() }); putLong("at", System.currentTimeMillis()) }
                show(rel, force)
            } catch (e: IOException) {
                if (force) _state.value = UpdateState.Failed(e.message ?: "Keine Verbindung zu GitHub") else show(latest, false)
            } catch (e: org.json.JSONException) {
                if (force) _state.value = UpdateState.Failed("Antwort von GitHub nicht lesbar")
            }
        }
    }

    private fun show(rel: Release?, force: Boolean) {
        val s = _state.value
        if (s is UpdateState.Updated && !force) return
        _state.value = when {
            rel != null && newer(rel.version, current) -> UpdateState.Available(rel)
            force -> UpdateState.UpToDate
            else -> UpdateState.Idle
        }
    }

    @Throws(IOException::class)
    private fun fetch(): Release? {
        // die Nativ-Versionen sind Vorab-Releases („n-2.0.x“) – darum die Liste statt /latest; Debug-Builds (anderer Schlüssel) zählen nicht
        val req = Request.Builder().url("https://api.github.com/repos/$REPO/releases?per_page=20")
            .header("Accept", "application/vnd.github+json").header("User-Agent", "Romeserver-Nativ/$current").build()
        client.newCall(req).execute().use { r ->
            if (r.code == 404) throw IOException("Updates nicht erreichbar (ist das Repository öffentlich?)")
            if (!r.isSuccessful) throw IOException("GitHub antwortet nicht (${r.code})")
            val arr = JSONArray(r.body?.string().orEmpty())
            return (0 until arr.length()).map { arr.getJSONObject(it) }.mapNotNull { j ->
                val tag = j.optString("tag_name")
                if (!tag.startsWith("n-") || j.optBoolean("draft")) return@mapNotNull null
                val assets = j.optJSONArray("assets") ?: return@mapNotNull null
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name").endsWith(".apk") && !it.optString("name").contains("debug") } ?: return@mapNotNull null
                val notes = j.optString("body").lines().map { it.trim().removePrefix("•").removePrefix("-").removePrefix("*").trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("Co-Authored") && !it.startsWith("Claude-Session") }.take(12)
                Release(tag.removePrefix("n-"), apk.optString("browser_download_url"), apk.optLong("size"), j.optString("published_at"), notes)
            }.maxWithOrNull { a, b -> if (newer(a.version, b.version)) 1 else if (newer(b.version, a.version)) -1 else 0 }
        }
    }

    private fun cache(r: Release) = JSONObject().put("v", r.version).put("u", r.url).put("s", r.size).put("d", r.date).put("n", JSONArray(r.notes))
    private fun parseCached(j: JSONObject) = Release(j.getString("v"), j.getString("u"), j.getLong("s"), j.optString("d"), j.optJSONArray("n")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList())

    // ---- Laden und Installieren ----

    private fun file(v: String) = File(File(app.cacheDir, "update"), "Romeserver-Nativ-$v.apk")

    /** „Aktualisieren“ */
    fun start() {
        val rel = (_state.value as? UpdateState.Available)?.rel ?: (_state.value as? UpdateState.Ready)?.rel
            ?: (_state.value as? UpdateState.Failed)?.rel ?: latest ?: return check(true)
        if (job?.isActive == true) return
        job = scope.launch {
            val f = file(rel.version)
            try {
                if (!(f.exists() && f.length() == rel.size && rel.size > 0)) download(rel, f)
                if (!isActive) return@launch
                verifyAndInstall(f, rel)
            } catch (e: IOException) {
                f.delete()
                _state.value = if (!isActive) UpdateState.Available(rel) else UpdateState.Failed("Download unterbrochen", rel)
            }
        }
    }

    fun cancel() {
        job?.cancel()
        (_state.value as? UpdateState.Downloading)?.let { _state.value = UpdateState.Available(it.rel) }
    }

    @Throws(IOException::class)
    private suspend fun download(rel: Release, target: File) {
        val dir = target.parentFile!!.apply { mkdirs() }
        dir.listFiles()?.forEach { if (it != target) it.delete() }
        val part = File(dir, target.name + ".part")
        _state.value = UpdateState.Downloading(rel, 0f)
        client.newCall(Request.Builder().url(rel.url).header("User-Agent", "Romeserver-Nativ/$current").build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            val body = r.body ?: throw IOException("leer")
            val total = body.contentLength().takeIf { it > 0 } ?: rel.size
            var done = 0L
            var last = 0L
            body.byteStream().use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (job?.isActive == false) throw IOException("abgebrochen")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = SystemClock.elapsedRealtime()
                        if (now - last > 100) { last = now; _state.value = UpdateState.Downloading(rel, if (total > 0) done.toFloat() / total else 0f) }
                    }
                }
            }
            if (total > 0 && done != total) throw IOException("unvollständig")
        }
        if (!part.renameTo(target)) throw IOException("nicht speicherbar")
        _state.value = UpdateState.Downloading(rel, 1f)
    }

    @Suppress("DEPRECATION")
    private fun sigs(info: PackageInfo?): Set<String> {
        info ?: return emptySet()
        val s = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory } else info.signatures
        val md = MessageDigest.getInstance("SHA-256")
        return s.orEmpty().map { md.digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) } }.toSet()
    }

    /** gleiche App, höhere Version, unser Schlüssel – sonst wird nichts installiert */
    private fun problem(f: File): String? {
        val pm = app.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val apk = pm.getPackageArchiveInfo(f.path, flags) ?: return "Datei ist keine gültige App"
        if (apk.packageName != app.packageName) return "Falsche App in der Datei"
        val mine = pm.getPackageInfo(app.packageName, flags)
        if (apk.longVersionCode <= mine.longVersionCode) return "Diese Version ist schon installiert"
        val a = sigs(apk); val m = sigs(mine)
        if (a.isNotEmpty() && m.isNotEmpty() && a.intersect(m).isEmpty()) return "Signatur passt nicht, Update verworfen"
        return null
    }

    private fun canInstall() = app.packageManager.canRequestPackageInstalls()

    private fun verifyAndInstall(f: File, rel: Release) {
        val p = runCatching { problem(f) }.getOrElse { "Datei ließ sich nicht prüfen" }
        if (p != null) { f.delete(); _state.value = UpdateState.Failed(p, rel); return }
        if (!canInstall()) {
            // Android fragt einmal, ob diese App Updates installieren darf – danach geht es von selbst weiter (onResume)
            waiting = true
            _state.value = UpdateState.Ready(rel, needsPermission = true)
            runCatching {
                app.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + app.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return
        }
        install(f, rel)
    }

    @Volatile private var waiting = false

    /** zurück aus der Einstellung „Unbekannte Apps installieren“ */
    fun onResume() {
        if (!waiting) return
        val rel = (_state.value as? UpdateState.Ready)?.rel ?: return
        if (canInstall()) { waiting = false; scope.launch { install(file(rel.version), rel) } }
    }

    private fun install(f: File, rel: Release) {
        _state.value = UpdateState.Installing(rel)
        try {
            val installer = app.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName)
                setSize(f.length())
                // ab Android 12: hat sich die App schon einmal selbst aktualisiert, geht es ohne Rückfrage
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { s ->
                s.openWrite("base.apk", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out) }; s.fsync(out) }
                val i = Intent(app, UpdateReceiver::class.java).setAction(ACTION).setPackage(app.packageName)
                val pi = PendingIntent.getBroadcast(app, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
                prefs.edit { putString("installing", rel.version) }
                s.commit(pi.intentSender)
            }
        } catch (e: Exception) {
            _state.value = UpdateState.Failed("Installation ließ sich nicht starten", rel)
        }
    }

    internal fun onStatus(ctx: Context, intent: Intent) {
        val rel = (_state.value as? UpdateState.Installing)?.rel ?: latest
        when (val st = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                if (confirm != null) runCatching { ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { if (rel != null) _state.value = UpdateState.Ready(rel) }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> { prefs.edit { remove("installing") }; if (rel != null) _state.value = UpdateState.Ready(rel) }
            else -> {
                prefs.edit { remove("installing") }
                _state.value = UpdateState.Failed(
                    when (st) {
                        PackageInstaller.STATUS_FAILURE_STORAGE -> "Zu wenig Speicher frei"
                        PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "Passt nicht zur installierten App"
                        PackageInstaller.STATUS_FAILURE_BLOCKED -> "Vom System blockiert"
                        else -> "Installation gescheitert"
                    },
                    rel,
                )
            }
        }
    }

    /** „Aktualisiert“-Hinweis gesehen */
    fun dismissUpdated() { if (_state.value is UpdateState.Updated) _state.value = UpdateState.Idle }

    companion object {
        const val REPO = "Ottarus64/romeserver-android"
        const val ACTION = "at.romeserver.nativ.UPDATE_STATUS"
        @Volatile internal var instance: Updater? = null
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Updater.ACTION) Updater.instance?.onStatus(context, intent)
    }
}
