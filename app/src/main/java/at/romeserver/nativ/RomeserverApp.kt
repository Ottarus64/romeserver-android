package at.romeserver.nativ

import kotlinx.coroutines.launch

import android.app.Application
import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.SessionStore
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade

/** Einfacher App-Graph ohne DI-Rahmenwerk – wenige, langlebige Bausteine */
class AppGraph(val app: Application) {
    val sessions = SessionStore(app)
    /** Heimnetz/Tailscale: welcher Weg zum Server gerade gilt */
    val conn = at.romeserver.nativ.data.Connection(app).also { it.select(sessions.session.value?.server) }
    val repo = JellyfinRepo(app, conn)
    val lang = at.romeserver.nativ.player.LangMemory(app)
    val look = at.romeserver.nativ.data.Look(app)
    /** Startseite (oder ihr Offline-Bild) steht – erst dann geht das Startbild weg */
    val homeReady = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** der Server hat zuletzt nicht geantwortet (Startseite) – für den Hinweis „Du bist offline“ */
    val serverDown = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Wiedergabe hat begonnen/geendet (Zeitpunkt): die Startseite holt „Weiter ansehen“/„Als Nächstes“ schon im Hintergrund */
    val playChanged = kotlinx.coroutines.flow.MutableStateFlow(0L)
    /** „Was gefällt dir?“ gespeichert und „Für dich“ neu gerechnet (Zeitpunkt) */
    val tasteChanged = kotlinx.coroutines.flow.MutableStateFlow(0L)
    /** Leitung unterwegs (Qualität „Automatisch“) – nach scope/conn/sessions anlegen */
    val bandwidth by lazy { at.romeserver.nativ.player.Bandwidth(this) }
    val prefs: android.content.SharedPreferences = app.getSharedPreferences("rs-app", android.content.Context.MODE_PRIVATE)
    /** für Arbeit, die eine Seite überdauern muss (z. B. dem Server „Wiedergabe beendet“ melden, nachdem der Player zu ist) */
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    /** Einstellungen fürs Abspielen */
    val play = at.romeserver.nativ.data.PlayPrefs(prefs)
    /** Updates aus der App */
    val updater = at.romeserver.nativ.update.Updater(app)
    /** Detailseiten vorbereiten, bevor sie erscheinen */
    val preload = at.romeserver.nativ.data.Preload(this)
    /** Abspielen vorbereiten (Geräteprofil, Abspiel-Infos) */
    val playWarm = at.romeserver.nativ.player.PlayWarm(this)
    /** Romeserver-Vermittler: Anfragen (Seerr) und Downloads (SABnzbd, Sonarr, Radarr) */
    val rs = at.romeserver.nativ.data.RsApi(this)
    /** aus „Weiter ansehen“/„Als Nächstes“ ausgeblendet (im Konto gemerkt) */
    val hide = at.romeserver.nativ.data.HideStore(this)
    val seerrWarm = at.romeserver.nativ.data.SeerrWarm(this)

    /** Downloads aufs Gerät (auch umgewandelt, kleiner) – offline abspielbar */
    val offline by lazy { at.romeserver.nativ.data.OfflineStore(app, this) }

    /** Reihen der Startseite (Auswahl und Reihenfolge) – die Startseite ordnet sich bei Änderung still um */
    val homeRows = kotlinx.coroutines.flow.MutableStateFlow(
        prefs.getString("rs-home-rows", null)?.split(',')?.filter { it.isNotBlank() } ?: JellyfinRepo.DEFAULT,
    )
    fun setHomeRows(r: List<String>) {
        homeRows.value = r
        prefs.edit().putString("rs-home-rows", r.joinToString(",")).apply()
    }

    init {
        // wieder Netz (z. B. zurück im WLAN): wartende Downloads weiter
        scope.launch { conn.net.collect { if (it) runCatching { offline.watch() } } }
    }

    /** zählt Wiederverbindungen (offline → erreichbar): Seiten mit Fehler und gescheiterte Bilder laden dann von selbst nach */
    val netEpoch = kotlinx.coroutines.flow.MutableStateFlow(0)
    init {
        scope.launch {
            var off = false
            kotlinx.coroutines.flow.combine(conn.state, conn.net, serverDown) { s, n, d ->
                !n || s is at.romeserver.nativ.data.Connection.State.Offline || (s is at.romeserver.nativ.data.Connection.State.Off && d)
            }.collect { nowOff ->
                if (off && !nowOff && conn.state.value !is at.romeserver.nativ.data.Connection.State.Probing) { netEpoch.value++; offline.sync() }
                if (nowOff || conn.state.value !is at.romeserver.nativ.data.Connection.State.Probing) off = nowOff
            }
        }
    }

    /**
     * Benutzer wechseln (oder abmelden): alles, was zum bisherigen Konto gehört, vergessen – Vermittler-Angaben, vorbereitete
     * Seiten, Ausgeblendetes. Die Seiten selbst (ViewModels) hängen am Konto und fangen in Root von vorn an.
     */
    fun userChanged() {
        // anderer Server → dessen Wege (Heimnetz/Tailscale)
        conn.select(sessions.session.value?.server)
        rs.reset()
        preload.clear()
        hide.reset()
        serverDown.value = false
        homeReady.value = true
        scope.launch { rs.refreshMe() }
        hide.pull()
    }

    /** Profilwechsel läuft (Vorhang in Root): Ziel-Konto; danach landet man wieder in den Einstellungen */
    val switchTo = kotlinx.coroutines.flow.MutableStateFlow<at.romeserver.nativ.data.Session?>(null)
    /** Seite, auf der die App nach einem Profilwechsel steht (einmal abgeholt) */
    var landing: at.romeserver.nativ.ui.Route? = null

    fun requestSwitch(s: at.romeserver.nativ.data.Session) {
        if (sessions.same(s, sessions.session.value) || switchTo.value != null) return
        switchTo.value = s
    }

    fun switchUser(s: at.romeserver.nativ.data.Session) {
        if (sessions.same(s, sessions.session.value)) return
        conn.select(s.server)
        sessions.switch(s)
        userChanged()
    }

    fun logout() {
        sessions.clear()
        userChanged()
    }
}

class RomeserverApp : Application(), SingletonImageLoader.Factory {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) timber.log.Timber.plant(timber.log.Timber.DebugTree())
        // Protokoll für Fehlerberichte (Einstellungen → App & Updates)
        at.romeserver.nativ.diag.Diag.init(this)
        // Update aus der bisherigen Romeserver-App: Anmeldung übernehmen, Reste wegräumen (einmalig, vor dem Graphen)
        val fromOld = at.romeserver.nativ.data.Legacy.run(this)
        graph = AppGraph(this)
        if (fromOld) graph.scope.launch {
            graph.sessions.accounts.value.filter { it.userName.isBlank() }.forEach { s ->
                graph.repo.userName(s)?.let { graph.sessions.rename(s, it) }
            }
        }
        // Leitungsmessung unterwegs sofort beobachten (Wechsel auf Tailscale → im Hintergrund messen)
        graph.bandwidth
    }

    // Bilder: großer Speicher-Puffer, damit Reihen beim Zurückscrollen sofort stehen
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.3).build() }
            // Bilder aus Reihen, die noch über den anderen Weg (Heimnetz/Tailscale) geladen wurden, kommen trotzdem an
            .components { add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { graph.conn.http().build() })) }
            .crossfade(180)
            .build()
}
