package at.romeserver.nativ

import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.SessionStore
import kotlinx.coroutines.launch

/** Einfacher App-Graph ohne DI-Rahmenwerk – wenige, langlebige Bausteine */
class AppGraph(
    val platform: at.romeserver.nativ.platform.Platform,
    netWatch: at.romeserver.nativ.platform.NetWatch,
    makeUpdater: (AppGraph) -> at.romeserver.nativ.update.Updater,
    makeWarm: (AppGraph) -> at.romeserver.nativ.platform.Warmer,
) {
    val sessions = SessionStore(platform)
    /** Heimnetz/Tailscale: welcher Weg zum Server gerade gilt */
    val conn = at.romeserver.nativ.data.Connection(platform, netWatch).also { it.select(sessions.session.value?.server) }
    val repo = JellyfinRepo(platform, conn)
    val lang = at.romeserver.nativ.player.LangMemory(platform)
    val look = at.romeserver.nativ.data.Look(platform)
    /** Startseite (oder ihr Offline-Bild) steht – erst dann geht das Startbild weg */
    val homeReady = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** der Server hat zuletzt nicht geantwortet (Startseite) – für den Hinweis „Du bist offline“ */
    val serverDown = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Wiedergabe hat begonnen/geendet (Zeitpunkt): die Startseite holt „Weiter ansehen“/„Als Nächstes“ schon im Hintergrund */
    val playChanged = kotlinx.coroutines.flow.MutableStateFlow(0L)
    /** Metadaten oder ein Bild geändert: offene Listen zeigen es sofort (statt erst nach dem nächsten Start) */
    val metaChanged = kotlinx.coroutines.flow.MutableSharedFlow<at.romeserver.nativ.data.MetaChange>(extraBufferCapacity = 8)
    /** Tastenkürzel vom Fenster (Linux: Strg+F → Suche); Android schickt nichts */
    val shortcuts = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** „Was gefällt dir?“ gespeichert und „Für dich“ neu gerechnet (Zeitpunkt) */
    val tasteChanged = kotlinx.coroutines.flow.MutableStateFlow(0L)
    /** Bereich „Anfragen“ verlassen (Zähler): dort oben darf jetzt neu ausgewählt werden */
    val requestsLeft = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** Übersicht „Was ist neu“ offen (von selbst nach dem Update oder aus den Einstellungen) */
    val whatsNew = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Leitung unterwegs (Qualität „Automatisch“) – nach scope/conn/sessions anlegen */
    val bandwidth by lazy { at.romeserver.nativ.player.Bandwidth(this) }
    val prefs: at.romeserver.nativ.platform.Prefs = platform.prefs("rs-app")
    /** für Arbeit, die eine Seite überdauern muss (z. B. dem Server „Wiedergabe beendet“ melden, nachdem der Player zu ist) */
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    /** Einstellungen fürs Abspielen */
    val play = at.romeserver.nativ.data.PlayPrefs(prefs)
    /** Updates aus der App */
    val updater: at.romeserver.nativ.update.Updater = makeUpdater(this)
    /** Detailseiten vorbereiten, bevor sie erscheinen */
    val preload = at.romeserver.nativ.data.Preload(this)
    /** Abspielen vorbereiten (Geräteprofil, Abspiel-Infos) */
    val playWarm: at.romeserver.nativ.platform.Warmer = makeWarm(this)
    /** Romeserver-Vermittler: Anfragen (Seerr) und Downloads (SABnzbd, Sonarr, Radarr) */
    val rs = at.romeserver.nativ.data.RsApi(this)
    /** Server verwalten (nur Admins; direkt bei Jellyfin) */
    val admin = at.romeserver.nativ.data.AdminRepo(this)
    /** Plugins, Intro-Videos, Server-Einstellungen, Sicherungen */
    val server = at.romeserver.nativ.data.ServerRepo(this)
    val meta = at.romeserver.nativ.data.MetaRepo(this)
    /** aus „Weiter ansehen“/„Als Nächstes“ ausgeblendet (im Konto gemerkt) */
    val hide = at.romeserver.nativ.data.HideStore(this)
    /** „Nicht interessiert“ (im Konto gemerkt) */
    val nope by lazy { at.romeserver.nativ.data.NopeStore(this) }
    /** „Was gefällt dir?“ (mit dem Konto abgeglichen) */
    val taste by lazy { at.romeserver.nativ.data.TasteStore(this) }
    /** kleiner Speicher im Jellyfin-Konto und die Einstellungen, die darüber auf allen Geräten gleich sind */
    val accountStore = at.romeserver.nativ.data.AccountStore(this)
    val settingsSync by lazy { at.romeserver.nativ.data.SettingsSync(this) }
    /** was eine Benachrichtigung wert ist */
    val news = at.romeserver.nativ.data.NewsRepo(this)
    /** Seite, die von außen geöffnet werden soll (Benachrichtigung, Widget); Root holt sie ab */
    val wanted = kotlinx.coroutines.flow.MutableStateFlow<at.romeserver.nativ.ui.Route?>(null)
    /** nach der ersten Anfrage: jetzt ergibt die Frage nach Benachrichtigungen Sinn */
    val askNotes = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val seerrWarm = at.romeserver.nativ.data.SeerrWarm(this)
    /** IMDb-Wertungen für alles aus Seerr */
    val scores by lazy { at.romeserver.nativ.data.Scores(this) }

    /** Downloads aufs Gerät (auch umgewandelt, kleiner) – offline abspielbar */
    val offline by lazy { at.romeserver.nativ.data.OfflineStore(platform, this) }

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
        settingsSync.start()
        scope.launch {
            var off = false
            kotlinx.coroutines.flow.combine(conn.state, conn.net, serverDown) { s, n, d ->
                !n || s is at.romeserver.nativ.data.Connection.State.Offline || (s is at.romeserver.nativ.data.Connection.State.Off && d)
            }.collect { nowOff ->
                if (off && !nowOff && conn.state.value !is at.romeserver.nativ.data.Connection.State.Probing) { netEpoch.value++; offline.sync(); settingsSync.pull() }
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
        nope.reset()
        taste.reset()
        serverDown.value = false
        homeReady.value = true
        scope.launch { rs.refreshMe() }
        hide.pull()
        nope.pull()
        scope.launch { taste.pull() }
        settingsSync.pull()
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

