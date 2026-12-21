package at.romeserver.nativ.data

import android.app.NotificationManager
import android.app.job.JobScheduler
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.content.edit
import timber.log.Timber
import java.io.File

/**
 * Übergang von der bisherigen Romeserver-App: Die neue App kommt dort als Update an (gleicher Paketname, gleicher
 * Schlüssel), Android lässt deren Daten liegen. Beim ersten Start einmalig: Anmeldungen und Heimnetz/Tailscale-Wege
 * übernehmen, damit niemand sich neu anmelden muss – dann die Reste der alten App (WebView, Datenbanken, Offline-Cache,
 * Benachrichtigungskanäle, geplante Aufgaben) wegräumen, damit kein toter Speicher liegen bleibt.
 * Läuft vor dem App-Graphen, weil Konten und Verbindung beim Anlegen gelesen werden.
 */
object Legacy {
    private const val DONE = "legacy-done"
    /** Einstellungsdateien der alten App – die der neuen heißen alle „rs-…“ */
    private val OLD_PREFS = listOf(
        "rs_update", "romeserver_theme", "romeserver_lang", "romeserver_sub", "romeserver_connection", "WebViewChromiumPrefs",
    )
    private val OLD_DBS = listOf("jellyfin", "androidx.work.workdb", "exoplayer_internal.db")

    private class Row(val server: String, val userId: String, val token: String, val login: Long, val used: Long)

    /** true = Konten übernommen; ihre Namen kennt die alte Datenbank nicht, die holt [AppGraph] danach vom Server */
    fun run(ctx: Context): Boolean {
        val app = ctx.getSharedPreferences("rs-app", Context.MODE_PRIVATE)
        if (app.getBoolean(DONE, false)) return false
        val db = ctx.getDatabasePath("jellyfin")
        if (!db.exists()) { app.edit(commit = true) { putBoolean(DONE, true) }; return false }
        val imported = runCatching { importAccounts(ctx, db) }.onFailure { Timber.w(it, "Konten der alten App") }.getOrDefault(false)
        runCatching { importConnection(ctx) }.onFailure { Timber.w(it, "Wege der alten App") }
        runCatching { cleanUp(ctx) }.onFailure { Timber.w(it, "Aufräumen") }
        app.edit(commit = true) { putBoolean(DONE, true) }
        return imported
    }

    private fun importAccounts(ctx: Context, db: File): Boolean {
        val rows = ArrayList<Row>()
        // lesend und schreibend öffnen: Room schreibt mit WAL, nur lesend scheitert das Öffnen dann manchmal
        SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READWRITE).use { d ->
            d.rawQuery(
                "SELECT s.hostname, u.user_id, u.access_token, u.last_login_timestamp, s.last_used_timestamp " +
                    "FROM user u JOIN server s ON s.id = u.server_id WHERE u.access_token IS NOT NULL AND u.access_token != ''",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    val host = c.getString(0)?.trim()?.trimEnd('/').orEmpty()
                    val uid = c.getString(1).orEmpty()
                    if (host.isEmpty() || uid.isEmpty()) continue
                    rows += Row(host, uid, c.getString(2), c.getLong(3), c.getLong(4))
                }
            }
        }
        if (rows.isEmpty()) return false
        // aktuell: zuletzt benutzter Server, dort der zuletzt angemeldete Benutzer
        val cur = rows.maxWith(compareBy<Row>({ it.used }, { it.login }))
        val all = rows.sortedBy { it.login }.map { Session(it.server, it.token, it.userId, "") }
        SessionStore.seed(at.romeserver.nativ.droid.AndroidPrefs(ctx.getSharedPreferences("rs-session", android.content.Context.MODE_PRIVATE)), all, all.first { it.server == cur.server && it.userId == cur.userId })
        Timber.i("%d Konto/Konten aus der alten App übernommen", all.size)
        return true
    }

    /** Heimnetz/Tailscale aus der alten App – nur, wenn die neue noch keine Wege kennt */
    private fun importConnection(ctx: Context) {
        val old = ctx.getSharedPreferences("romeserver_connection", Context.MODE_PRIVATE)
        if (!old.getBoolean("enabled", false)) return
        val l = Connection.normalize(old.getString("local", null))
        val t = Connection.normalize(old.getString("tailscale", null))
        if (l == null && t == null) return
        val p = ctx.getSharedPreferences("rs-conn", Context.MODE_PRIVATE)
        if (p.getString("local", null) != null || p.getString("tailscale", null) != null) return
        p.edit(commit = true) { putString("local", l); putString("tailscale", t) }
    }

    private fun cleanUp(ctx: Context) {
        OLD_DBS.forEach { ctx.deleteDatabase(it) }
        OLD_PREFS.forEach { ctx.deleteSharedPreferences(it) }
        ctx.deleteSharedPreferences(ctx.packageName + "_preferences")
        // Offline-Kopien der alten App (ExoPlayer-Cache) – die neue App kann sie nicht abspielen
        File(ctx.filesDir, "MediaCache").deleteRecursively()
        // WebView der alten App samt Cache
        ctx.dataDir.listFiles()?.filter { it.name.startsWith("app_webview") || it.name.startsWith("app_textures") }?.forEach { it.deleteRecursively() }
        ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        // geplante Aufgaben (WorkManager) und Benachrichtigungskanäle der alten App
        runCatching { ctx.getSystemService(JobScheduler::class.java)?.cancelAll() }
        runCatching {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm?.notificationChannels?.forEach { nm.deleteNotificationChannel(it.id) }
        }
    }
}
