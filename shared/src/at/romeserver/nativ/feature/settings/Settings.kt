package at.romeserver.nativ.feature.settings

import at.romeserver.nativ.design.wheel
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import at.romeserver.nativ.design.Status
import at.romeserver.nativ.design.RsFont
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.Immutable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.platform.AppInfo
import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.avatarUrl
import at.romeserver.nativ.data.LookPrefs
import at.romeserver.nativ.data.MoodMode
import at.romeserver.nativ.data.ReqSpot
import at.romeserver.nativ.data.PlaySettings
import at.romeserver.nativ.data.SkipMode
import at.romeserver.nativ.update.UpdateState
import at.romeserver.nativ.design.HeaderCircle
import at.romeserver.nativ.design.Palette
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.Opt
import at.romeserver.nativ.design.ValueRow
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsText
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import at.romeserver.nativ.design.rsPressable

/** Verbindung (Heimnetz/Tailscale) für die Anzeige – zustandslos, damit sie ohne Server fotografiert werden kann */
data class ConnUi(
    /** „Im Heimnetz · 12 ms“ */
    val status: String = "Nur die Anmelde-Adresse",
    /** 0 = aus/prüft, 1 = Heimnetz, 2 = Tailscale, 3 = offline */
    val kind: Int = 0,
    val local: String = "",
    val tailscale: String = "",
    /** Ergebnis der letzten Prüfung je Feld: (ok, Text) */
    val testLocal: Pair<Boolean, String>? = null,
    val testTailscale: Pair<Boolean, String>? = null,
    val testing: Boolean = false,
    val dirty: Boolean = false,
    /** Romeserver-Vermittler (Anfragen, Downloads): eingetragen oder leer = automatisch (auto zeigt, welche Adresse dann gilt) */
    val api: String = "",
    val apiAuto: String = "",
    val testApi: Pair<Boolean, String>? = null,
)

private fun shortAddr(a: String?) = a?.removePrefix("http://").orEmpty()

/** Fenster am Rechner: wie die App aufgeht und ob Filme gleich im Vollbild starten */
data class WindowUi(val start: String = "zuletzt", val filmFull: Boolean = false)

/** ein gemerktes Konto für die Anzeige */
data class AccountUi(val name: String, val server: String, val current: Boolean, val key: String, val image: String? = null)

/** Seiten der Einstellungen (null = Übersicht) */
object SettingsPage {
    const val PLAY = "wiedergabe"
    const val LANG = "sprache"
    const val LOOK = "aussehen"
    const val CONN = "verbindung"
    const val APP = "app"
    const val USERS = "konto"
    const val QUICK = "quick"
    /** Downloads auf dem Gerät – nur am Rechner ein Bereich, am Handy eine eigene Seite */
    const val DEVICE = "downloads"
    fun title(p: String) = when (p) { PLAY -> "Wiedergabe"; LANG -> "Sprache & Untertitel"; LOOK -> "Aussehen"; CONN -> "Verbindung"; USERS -> "Konto & Benutzer"; QUICK -> "Quick Connect"; DEVICE -> "Downloads"; else -> "App & Updates" }
}

@Composable
fun SettingsRoute(graph: AppGraph, back: () -> Unit, start: String? = null, onRights: () -> Unit = {}, onDevice: () -> Unit = {}, onAdmin: () -> Unit = {}, open: (at.romeserver.nativ.ui.Route) -> Unit = {}, home: Int = 0) {
    val offAll by graph.offline.all.collectAsStateWithLifecycle()
    val offMine = remember(offAll) { graph.offline.mine(offAll) }
    val platform = at.romeserver.nativ.platform.LocalPlatform.current
    // „Wer darf was“ nur für Admins (Vermittler sagt, wer man ist)
    val admin = graph.rs.me.collectAsStateWithLifecycle().value?.admin == true
    val look by graph.look.look.collectAsStateWithLifecycle()
    val cs by graph.conn.state.collectAsStateWithLifecycle()
    var local by remember { mutableStateOf(shortAddr(graph.conn.local)) }
    var ts by remember { mutableStateOf(shortAddr(graph.conn.tailscale)) }
    var test by remember { mutableStateOf<Pair<Pair<Boolean, String>?, Pair<Boolean, String>?>>(null to null) }
    var testing by remember { mutableStateOf(false) }
    var api by remember { mutableStateOf(graph.rs.override) }
    var testApi by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(start) }
    // direkt auf einer Seite geöffnet: Zurück führt dorthin zurück, woher man kam
    at.romeserver.nativ.platform.BackHandler(enabled = page != null && start == null) { page = null }
    // „Einstellungen“ in der Leiste noch einmal gedrückt ([home] zählt hoch): zur Übersicht
    val homeWas = remember { home }
    androidx.compose.runtime.LaunchedEffect(home) { if (home != homeWas && start == null) page = null }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun res(p: at.romeserver.nativ.data.Connection.Probe?): Pair<Boolean, String>? = p?.let {
        if (it.ok) true to "erreichbar · ${it.ms} ms" + (it.name.takeIf { n -> n.isNotBlank() }?.let { n -> " · $n" } ?: "") else false to (it.why ?: "nicht erreichbar")
    }
    val conn = ConnUi(
        status = when (val s = cs) {
            is at.romeserver.nativ.data.Connection.State.Online -> (if (s.kind == at.romeserver.nativ.data.Connection.Kind.LOCAL) "Im Heimnetz" else "Über Tailscale") + " · ${s.ms} ms"
            at.romeserver.nativ.data.Connection.State.Offline -> "Server gerade nicht erreichbar"
            at.romeserver.nativ.data.Connection.State.Probing -> "Wird geprüft …"
            at.romeserver.nativ.data.Connection.State.Off -> "Nur die Anmelde-Adresse"
        },
        kind = when (val s = cs) {
            is at.romeserver.nativ.data.Connection.State.Online -> if (s.kind == at.romeserver.nativ.data.Connection.Kind.LOCAL) 1 else 2
            at.romeserver.nativ.data.Connection.State.Offline -> 3
            else -> 0
        },
        local = local, tailscale = ts, testLocal = test.first, testTailscale = test.second, testing = testing,
        dirty = at.romeserver.nativ.data.Connection.normalize(local) != graph.conn.local || at.romeserver.nativ.data.Connection.normalize(ts) != graph.conn.tailscale ||
            api.trim() != graph.rs.override,
        api = api, apiAuto = graph.rs.base()?.takeIf { graph.rs.override.isBlank() }.orEmpty(), testApi = testApi,
    )
    val session by graph.sessions.session.collectAsStateWithLifecycle()
    val all by graph.sessions.accounts.collectAsStateWithLifecycle()
    val avatar by produceState<String?>(null, session) { value = session?.let { runCatching { graph.repo.userImage(it) }.getOrNull() } }
    // Server verwalten: fragt Jellyfin selbst (geht auch ohne rs-api)
    // Das letzte Wissen gilt sofort (die Zeile ploppt nicht erst nach) und auch, wenn der Server gerade nicht antwortet.
    val adminKey = "server-admin-${session?.server}|${session?.userId}"
    val epoch by graph.netEpoch.collectAsStateWithLifecycle()
    val serverAdmin by produceState(graph.prefs.getBoolean(adminKey, false), session, epoch) {
        value = graph.prefs.getBoolean(adminKey, false)
        val s = session ?: return@produceState
        repeat(3) { i ->
            graph.repo.adminOrNull(s)?.let { a -> value = a; graph.prefs.edit().putBoolean(adminKey, a).apply(); return@produceState }
            kotlinx.coroutines.delay(1_500L * (i + 1))
        }
    }
    val play by graph.play.state.collectAsStateWithLifecycle()
    val update by graph.updater.state.collectAsStateWithLifecycle()
    val lang by graph.lang.state.collectAsStateWithLifecycle()
    val rows by graph.homeRows.collectAsStateWithLifecycle()
    val accounts = all.map { a ->
        val cur = graph.sessions.same(a, session)
        AccountUi(a.userName, shortAddr(a.server.removePrefix("https://")), cur, a.server + "|" + a.userId, if (cur) avatar ?: a.avatarUrl() else a.avatarUrl())
    }
    var quickBusy by remember { mutableStateOf<String?>(null) }
    // Admins: Benutzer des Servers für „Als Benutzer anmelden“
    var quickUsers by remember { mutableStateOf<List<Triple<String, String, String?>>?>(null) }
    androidx.compose.runtime.LaunchedEffect(admin) {
        val me = graph.sessions.session.value
        quickUsers = if (admin && me != null) runCatching { graph.repo.users(me) }.getOrNull() else null
    }
    var quickMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var asFailed by remember { mutableStateOf<String?>(null) }
    val news by graph.news.on.collectAsStateWithLifecycle()
    val askNotes = at.romeserver.nativ.platform.LocalPlatformUi.current.rememberNotificationAsk()
    // zurück aus den System-Einstellungen: gleich der neue Stand
    val notesOk by produceState(platform.notesAllowed(), page) { while (page == SettingsPage.APP) { value = platform.notesAllowed(); kotlinx.coroutines.delay(700) } }
    val winPrefs = remember { platform.prefs("rs-window") }
    var win by remember { mutableStateOf(if (platform.isDesktop) WindowUi(winPrefs.getString("start", null) ?: "zuletzt", graph.prefs.getBoolean("rs-player-full", false)) else null) }
    // Rechner: Downloads samt ihren Einstellungen rechts neben der Liste, die Bereiche bleiben dabei stehen
    val devicePane: @Composable () -> Unit = {
        var setup by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        at.romeserver.nativ.platform.BackHandler(enabled = setup) { setup = false }
        androidx.compose.animation.AnimatedContent(setup, label = "downloads", transitionSpec = { androidx.compose.animation.fadeIn(tween(180)) togetherWith androidx.compose.animation.fadeOut(tween(90)) }) { s ->
            if (s) at.romeserver.nativ.feature.offline.DownloadSettingsRoute(graph, back = { setup = false })
            else at.romeserver.nativ.feature.offline.DownloadsRoute(graph, { r -> if (r == at.romeserver.nativ.ui.Route.OfflineSettings) setup = true else open(r) }, back = null)
        }
    }
    SettingsContent(
        window = win,
        devicePane = devicePane,
        onWhatsNew = { graph.whatsNew.value = true },
        onWindow = { w -> win = w; winPrefs.edit().putString("start", w.start).apply(); graph.prefs.edit().putBoolean("rs-player-full", w.filmFull).apply() },
        page = page,
        onPage = { if (it == null && start != null) back() else page = it },
        look = look,
        accounts = accounts,
        avatarUrl = avatar,
        rows = rows,
        onLook = graph.look::set,
        onRows = graph::setHomeRows,
        // Wechsel mit Vorhang (Root); danach steht man in den Einstellungen des neuen Profils
        onSwitch = { k -> all.firstOrNull { it.server + "|" + it.userId == k }?.let { graph.requestSwitch(it) } },
        onAddUser = graph.sessions::startAdding,
        onLogout = { graph.logout() },
        quickMsg = quickMsg,
        asFailed = asFailed,
        onRights = if (admin) onRights else null,
        quickUsers = quickUsers?.map { (id, name, img) -> QuickUser(id, name, img, all.any { it.userId == id && it.server == graph.sessions.session.value?.server }) },
        quickBusy = quickBusy,
        onDeviceSub = if (offMine.isEmpty()) null else "${offMine.size} auf dem ${at.romeserver.nativ.platform.AppInfo.device} · ${at.romeserver.nativ.feature.offline.bytesDe(graph.offline.usedBytes(offMine))}",
        onDevice = onDevice,
        onAdmin = if (serverAdmin || admin) onAdmin else null,
        onReport = {
            val s = graph.sessions.session.value
            // App-Version und Gerät ergänzt die Plattform
            platform.report(listOf(
                "Bildschirm-HDR" to platform.displayHdr,
                "Server" to (s?.server?.let { runCatching { java.net.URI(it).host }.getOrNull() } ?: "–"),
                "Verbindung" to graph.conn.state.value.toString(),
                "Netz am Gerät" to graph.conn.net.value.toString(),
                "Qualität" to "zu Hause ${graph.play.value.qHome} · unterwegs ${graph.play.value.qAway}",
                "HDR→SDR im Decoder" to if (graph.prefs.getBoolean("p-hdr-sdr-geht-nicht", false)) "geht auf diesem Gerät nicht" else "an",
            ))
        },
        onLoginAs = { id ->
            val me = graph.sessions.session.value
            val known = all.firstOrNull { it.userId == id && it.server == me?.server }
            when {
                me == null || quickBusy != null -> Unit
                known != null -> graph.requestSwitch(known)
                else -> scope.launch {
                    quickBusy = id; asFailed = null
                    runCatching { graph.repo.loginAs(me, id) }
                        .onSuccess { s -> graph.sessions.add(s); graph.requestSwitch(s) }
                        .onFailure { e -> asFailed = e.message ?: "Hat nicht geklappt" }
                    quickBusy = null
                }
            }
        },
        onQuick = { code ->
            val s = graph.sessions.session.value
            if (s != null && code.isNotBlank()) scope.launch {
                quickMsg = null
                quickMsg = runCatching { graph.repo.quickAuthorize(s, code) }.fold(
                    { ok -> if (ok) true to "Gerät angemeldet" else false to "Code unbekannt oder abgelaufen" },
                    { e -> false to (e.message ?: "Hat nicht geklappt") },
                )
            }
        },
        back = back,
        conn = conn,
        onLocal = { local = it; test = null to test.second },
        onTailscale = { ts = it; test = test.first to null },
        onApi = { api = it; testApi = null },
        // erst prüfen, dann speichern – so sieht man sofort, ob ein Weg stimmt; gespeichert wird auch, wenn einer gerade nicht
        // erreichbar ist (z. B. Tailscale-Adresse zu Hause eingetragen)
        onCheck = {
            if (!testing) scope.launch {
                testing = true
                val (a, b) = graph.conn.test(local, ts)
                test = res(a) to res(b)
                graph.conn.save(local, ts)
                graph.rs.override = api.trim().let { v -> if (v.isEmpty() || v.startsWith("http")) v else "http://$v" }
                api = graph.rs.override
                val t0 = at.romeserver.nativ.platform.Clock.elapsed()
                testApi = runCatching { graph.rs.raw("GET", "/ping") }.fold(
                    { true to "erreichbar · ${at.romeserver.nativ.platform.Clock.elapsed() - t0} ms" },
                    { e -> false to (e.message ?: "nicht erreichbar") },
                )
                graph.rs.refreshMe()
                testing = false
            }
        },
        play = play,
        onPlay = graph.play::set,
        lang = lang,
        onRules = graph.lang::setRules,
        onLearn = graph.lang::setLearn,
        onForget = graph.lang::forget,
        update = update,
        onUpdateCheck = { graph.updater.check(force = true) },
        updateNotify = graph.updater.notify.collectAsStateWithLifecycle().value,
        onUpdateNotify = graph.updater::setNotify,
        onUpdateStart = graph.updater::start,
        onUpdateCancel = graph.updater::cancel,
        notes = if (platform.hasNotes) NotesUi(news, notesOk, admin) else null,
        onNotes = graph.news::set,
        onNotesAllow = {
            // einmal fragt Android selbst; danach geht es nur noch über die Einstellungen des Systems
            if (graph.prefs.getBoolean("notes-gefragt", false)) platform.openNotesSettings()
            else { graph.prefs.edit().putBoolean("notes-gefragt", true).apply(); askNotes() }
        },
        onWidget = platform.pinWidget,
    )
}

/**
 * Einstellungen: oben das Konto (mehrere Benutzer, wechseln, hinzufügen), darunter fünf Bereiche – jeder mit einer Zeile,
 * die sagt, was gerade gilt. Ein Bereich öffnet seine eigene Seite; so bleibt die Übersicht kurz und alles ist auffindbar.
 */
@Composable
fun SettingsContent(
    look: LookPrefs,
    accounts: List<AccountUi>,
    avatarUrl: String?,
    rows: List<String>,
    onLook: (LookPrefs) -> Unit,
    onRows: (List<String>) -> Unit,
    onLogout: () -> Unit,
    back: () -> Unit,
    page: String? = null,
    onPage: (String?) -> Unit = {},
    onSwitch: (String) -> Unit = {},
    onAddUser: () -> Unit = {},
    conn: ConnUi = ConnUi(),
    onLocal: (String) -> Unit = {},
    onTailscale: (String) -> Unit = {},
    onApi: (String) -> Unit = {},
    onCheck: () -> Unit = {},
    play: PlaySettings = PlaySettings(),
    onPlay: (PlaySettings) -> Unit = {},
    lang: at.romeserver.nativ.player.LangMemory.Prefs = at.romeserver.nativ.player.LangMemory.Prefs(),
    onRules: (List<at.romeserver.nativ.player.LangMemory.Rule>) -> Unit = {},
    onLearn: (Boolean) -> Unit = {},
    onForget: () -> Unit = {},
    update: UpdateState = UpdateState.Idle,
    onUpdateCheck: () -> Unit = {},
    updateNotify: Boolean = true,
    onUpdateNotify: (Boolean) -> Unit = {},
    onUpdateStart: () -> Unit = {},
    onUpdateCancel: () -> Unit = {},
    /** Quick Connect: Code eines anderen Geräts bestätigen; Ergebnis (geklappt?, Text) */
    onQuick: (String) -> Unit = {},
    quickMsg: Pair<Boolean, String>? = null,
    /** „Als Benutzer anmelden“ ging nicht: warum */
    asFailed: String? = null,
    /** Admin: Rechte je Person (Downloads, Anfragen) */
    onRights: (() -> Unit)? = null,
    /** Admin: Benutzer des Servers (Id, Name, Bild, schon gemerkt?) – null = kein Admin */
    quickUsers: List<QuickUser>? = null,
    quickBusy: String? = null,
    onLoginAs: (String) -> Unit = {},
    /** Fehlerbericht (Protokoll) teilen */
    onReport: () -> Unit = {},
    /** Downloads auf dem Gerät: Kurzfassung und Seite öffnen */
    onDeviceSub: String? = null,
    onDevice: () -> Unit = {},
    /** nur für Admins: Server verwalten */
    onAdmin: (() -> Unit)? = null,
    /** Benachrichtigungen (nur Android; null = gibt es hier nicht) */
    notes: NotesUi? = null,
    onNotes: (at.romeserver.nativ.data.NewsPrefs) -> Unit = {},
    onNotesAllow: () -> Unit = {},
    /** Widget auf den Startbildschirm legen */
    onWidget: (() -> Unit)? = null,
    /** Fenster (nur Rechner; null = gibt es hier nicht) */
    window: WindowUi? = null,
    onWindow: (WindowUi) -> Unit = {},
    onWhatsNew: () -> Unit = {},
    /** Rechner: Downloads als Bereich rechts (sonst öffnet [onDevice] die eigene Seite) */
    devicePane: (@Composable () -> Unit)? = null,
    startFind: String = "",
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Inhalt eines Bereichs – Handy: eigene Seite, breit: rechts neben der Übersicht
    val area: @Composable (String) -> Unit = { p ->
        when (p) {
            SettingsPage.USERS -> UsersPage(accounts, avatarUrl, onSwitch, onAddUser, onLogout, onQuick, quickMsg, onRights)
            SettingsPage.QUICK -> QuickPage(onQuick, quickMsg, quickUsers, quickBusy, onLoginAs, asFailed)
            SettingsPage.PLAY -> PlayPage(play, onPlay)
            SettingsPage.LANG -> LangPage(lang, play, onPlay, onRules, onLearn, onForget)
            SettingsPage.LOOK -> LookPage(look, onLook, rows, onRows, onWidget, window, onWindow)
            SettingsPage.CONN -> ConnPage(conn, onLocal, onTailscale, onApi, onCheck)
            else -> {
                Spacer(Modifier.height(22.dp))
                UpdateCard(update, onUpdateCheck, onUpdateStart, onUpdateCancel)
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.padding(horizontal = 14.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).clickable(onClick = onWhatsNew).padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        RsText("Was ist neu", Rs.type.body.copy(fontSize = 17.sp, lineHeight = 23.sp), c.text)
                        RsText("Alle Neuerungen in ${at.romeserver.nativ.update.WhatsNew.ID} auf einen Blick", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textDim, modifier = Modifier.size(22.dp))
                }
                if (notes == null) Spacer(Modifier.height(12.dp))
                if (notes != null) NotesPart(notes, onNotes, onNotesAllow, updateNotify, onUpdateNotify)
                else Card(tight = true) { ToggleRow("Hinweis bei neuer Version", null, updateNotify) { onUpdateNotify(!updateNotify) } }
                Section("Hilfe")
                Card {
                    RsText("Fehlerbericht senden", Rs.type.body.copy(fontSize = 17.sp, lineHeight = 23.sp), c.text)
                    RsText(
                        "Enthält die letzten Schritte der App, ohne Passwörter und Anmeldedaten.",
                        Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.5.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 4,
                    )
                    RsButton("Bericht teilen", Modifier.cardButton().padding(top = 14.dp), primary = false, onClick = onReport)
                }
                RsText("Romeserver ${AppInfo.version} · Build ${AppInfo.code}", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, Modifier.padding(start = 20.dp, top = 16.dp))
            }
        }
    }
    // Suche über alle Einstellungen: bleibt stehen, wenn man von einem Treffer zurückkommt
    var find by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(startFind) }
    val overview: @Composable () -> Unit = {
        FindField(find, { find = it }, Modifier.padding(start = 14.dp, end = 14.dp, top = 20.dp))
        if (find.isNotBlank()) Found(find, { onPage(it) }, onDevice) else Overview(look, accounts, avatarUrl, conn, play, lang, update, onPage, onDeviceSub, onDevice, onAdmin) }
    if (Rs.layout.wide) {
        // Rechner: die Hauptleiste bleibt, wie sie ist; statt einer zweiten Leiste führen Kacheln in die Bereiche. Deren
        // Inhalt ist eine Stufe kleiner als die übrige App: hier wird gelesen und geklickt, nicht aus der Ferne geschaut
        val d = androidx.compose.ui.platform.LocalDensity.current
        val toDevice = if (devicePane != null) ({ onPage(SettingsPage.DEVICE) }) else onDevice
        Column(Modifier.fillMaxSize().background(c.bg)) {
            val pad = Rs.layout.pad
            androidx.compose.animation.AnimatedContent(
                page, Modifier.fillMaxWidth().weight(1f), label = "bereich",
                transitionSpec = { androidx.compose.animation.fadeIn(tween(180)) togetherWith androidx.compose.animation.fadeOut(tween(90)) },
            ) { p ->
              // Kopf wechselt mit: sonst stünde kurz der neue Titel über dem alten Inhalt
              Column(Modifier.fillMaxSize()) {
                if (p == null) Row(Modifier.fillMaxWidth().padding(start = pad, end = pad, top = 22.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    RsText("Einstellungen", Rs.type.pageTitle, c.text, Modifier.weight(1f))
                    FindField(find, { find = it }, Modifier.width(320.dp))
                }
                else Row(Modifier.padding(start = pad, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    at.romeserver.nativ.design.HeaderCircle({ onPage(null) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
                    RsText(SettingsPage.title(p), Rs.type.pageTitle, c.text, Modifier.padding(start = 14.dp))
                }
                if (p == null) TileMenu(look, accounts, avatarUrl, conn, play, lang, update, onPage, toDevice, onAdmin, find)
                else androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * 0.86f, d.fontScale)) {
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        // bündig mit der Überschrift: die Karten bringen selbst 14 dp mit
                        val side = pad / 0.86f - 14.dp
                        val room = maxWidth - side * 2
                        if (p == SettingsPage.DEVICE && devicePane != null) {
                            Box(Modifier.padding(horizontal = side)) { androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalPane provides room, content = devicePane) }
                            return@BoxWithConstraints
                        }
                        val right = rememberScrollState()
                        val cols = colsFor(room)
                        Column(Modifier.fillMaxSize().wheel(right).verticalScroll(right).padding(start = side, end = side, top = 10.dp, bottom = 40.dp)) {
                            androidx.compose.runtime.CompositionLocalProvider(LocalTight provides (cols > 1 && room / cols < 700.dp)) { Columns(cols) { area(p) } }
                        }
                    }
                }
              }
            }
        }
        return
    }
    androidx.compose.animation.AnimatedContent(
        page, label = "seite",
        transitionSpec = {
            val fwd = targetState != null
            (androidx.compose.animation.slideInHorizontally(tween(280, easing = at.romeserver.nativ.design.RsMotion.standard)) { w -> if (fwd) w / 5 else -w / 5 } +
                androidx.compose.animation.fadeIn(tween(220))) togetherWith
                (androidx.compose.animation.slideOutHorizontally(tween(240, easing = at.romeserver.nativ.design.RsMotion.standard)) { w -> if (fwd) -w / 6 else w / 6 } +
                    androidx.compose.animation.fadeOut(tween(160)))
        },
    ) { p ->
        Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(top = top + 16.dp, bottom = bottom + 32.dp)) {
            Head(if (p == null) "Einstellungen" else SettingsPage.title(p), if (p == null) back else ({ onPage(null) }))
            if (p == null) overview() else area(p)
        }
    }
}

@Composable
private fun Head(title: String, onBack: () -> Unit) {
    Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        HeaderCircle(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.width(14.dp))
        RsText(title, Rs.type.pageTitle, Rs.colors.text, maxLines = 1)
    }
}

/** eine Einstellung für die Suche: Name, Bereich und Wörter, unter denen man sie auch suchen würde */
internal class Find(val title: String, val page: String, val words: String = "")

internal val FINDS = listOf(
    Find("Akzentfarbe", SettingsPage.LOOK, "farben aussehen rot blau"), Find("Farbstimmung", SettingsPage.LOOK, "farben adaptiv"), Find("Hintergrund", SettingsPage.LOOK, "schwarz grau dunkel oled"),
    Find("Reihen der Startseite", SettingsPage.LOOK, "ordnen sortieren reihenfolge ausblenden home"), Find("Spotlight der Startseite", SettingsPage.LOOK, "großes bild banner wechseln merkliste"),
    Find("Spotlight bei Anfragen", SettingsPage.LOOK, "großes bild banner empfehlungen beliebt seerr"), Find("Zwischen Geräten abgleichen", SettingsPage.LOOK, "sync synchronisieren weiter ansehen handy pc"),
    Find("Romeserver-Intro", SettingsPage.PLAY, "vorfilm kino"), Find("Nächste Folge automatisch", SettingsPage.PLAY, "autoplay weiter"), Find("Zufällig nur Ungesehenes", SettingsPage.PLAY, "shuffle würfel zufall"),
    Find("Vorspann überspringen", SettingsPage.PLAY, "intro skip"), Find("Abspann", SettingsPage.PLAY, "outro ende credits übersicht skip"), Find("Vor- und Zurückspringen", SettingsPage.PLAY, "doppeltippen spulen sekunden pfeiltasten"),
    Find("Qualität", SettingsPage.PLAY, "datenrate mbit original unterwegs zu hause mobil bitrate"), Find("Player in der Farbe des Titels", SettingsPage.PLAY, "farbe"),
    Find("Sprache und Untertitel wählen", SettingsPage.LANG, "ton audio deutsch englisch regel"), Find("Wahl je Serie merken", SettingsPage.LANG, "ton untertitel vergessen"),
    Find("Aussehen der Untertitel", SettingsPage.LANG, "größe schrift hintergrund helligkeit"),
    Find("Downloads", SettingsPage.DEVICE, "offline speicher laden wlan codec stufen"), Find("Verbindung", SettingsPage.CONN, "server adresse heimnetz tailscale vermittler rs-api ip"),
    Find("Quick Connect", SettingsPage.QUICK, "code fernseher tv gerät anmelden"), Find("Benutzer wechseln", SettingsPage.USERS, "konto profil hinzufügen anmelden"), Find("Abmelden", SettingsPage.USERS, "konto logout"),
    Find("Nach Updates suchen", SettingsPage.APP, "version aktualisieren neu"), Find("Was ist neu", SettingsPage.APP, "neuerungen version"), Find("Benachrichtigungen", SettingsPage.APP, "hinweis mitteilung neue folgen anfragen"),
    Find("Fehlerbericht senden", SettingsPage.APP, "hilfe protokoll absturz problem"),
) + if (at.romeserver.nativ.platform.AppInfo.desktop) listOf(
    Find("Größe der Oberfläche", SettingsPage.LOOK, "zoom kleiner größer prozent"), Find("Fenster und Vollbild", SettingsPage.LOOK, "maximiert f11"), Find("Bildberechnung", SettingsPage.PLAY, "ruckelt grafik"),
) else listOf(Find("Wischgesten im Player", SettingsPage.PLAY, "helligkeit lautstärke halten tempo schneller"), Find("Widget", SettingsPage.LOOK, "startbildschirm weiter ansehen"), Find("Folgen als Liste", SettingsPage.LOOK, "serien staffel ansicht reihe wischen bisher alt"))

/** Treffer: jedes Wort muss vorkommen; steht es im Namen, zuerst */
internal fun findSettings(q: String): List<Find> {
    val w = q.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    return FINDS.filter { f -> w.all { it in (f.title + " " + f.words + " " + SettingsPage.title(f.page)).lowercase() } }.sortedByDescending { f -> w.count { it in f.title.lowercase() } }
}

@Composable
private fun Found(q: String, onPage: (String) -> Unit, onDevice: () -> Unit) {
    val c = Rs.colors
    val l = remember(q) { findSettings(q) }
    if (l.isEmpty()) { RsText("Dazu gibt es keine Einstellung.", Rs.type.body, c.textDim, Modifier.padding(start = 20.dp, top = 26.dp)); return }
    Card(Modifier.padding(top = 14.dp), tight = true) {
        l.forEachIndexed { i, f ->
            if (i > 0) Divider()
            Row(Modifier.fillMaxWidth().clickable { if (f.page == SettingsPage.DEVICE) onDevice() else onPage(f.page) }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    RsText(f.title, Rs.type.body.copy(fontSize = 17.sp, lineHeight = 23.sp), c.text)
                    if (f.title != SettingsPage.title(f.page)) RsText(SettingsPage.title(f.page), Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textDim, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun FindField(q: String, onQ: (String) -> Unit, modifier: Modifier) {
    val c = Rs.colors
    Row(modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(c.surface).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Search, null, tint = c.textDim, modifier = Modifier.size(21.dp))
        Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) {
            if (q.isEmpty()) RsText("Einstellung suchen", Rs.type.body.copy(fontSize = 16.sp), c.textDim)
            androidx.compose.foundation.text.BasicTextField(
                q, onQ, Modifier.fillMaxWidth(), singleLine = true, textStyle = Rs.type.body.copy(fontSize = 16.sp, color = c.text), cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            )
        }
        if (q.isNotEmpty()) SmallIcon(Icons.Rounded.Close, "Löschen") { onQ("") }
    }
}

/** Rechner: Übersicht aus Kacheln, jede mit dem, was gerade gilt; sie füllen die Höhe, ohne riesig zu werden */
@Composable
private fun TileMenu(
    look: LookPrefs, accounts: List<AccountUi>, avatarUrl: String?, conn: ConnUi, play: PlaySettings, lang: at.romeserver.nativ.player.LangMemory.Prefs, update: UpdateState,
    onPage: (String?) -> Unit, onDevice: () -> Unit, onAdmin: (() -> Unit)?, find: String = "",
) {
    val c = Rs.colors
    val me = accounts.firstOrNull { it.current }
    class T(val title: String, val sub: String, val icon: androidx.compose.ui.graphics.vector.ImageVector?, val hue: Int, val dot: Color? = null, val go: () -> Unit)
    val l = listOfNotNull(
        T(me?.name.orEmpty(), if (accounts.size > 1) "Konto und ${accounts.size - 1} weitere" else "Konto", null, 222) { onPage(SettingsPage.USERS) },
        T("Aussehen", "${look.accent}, Startseite, Spotlight", Icons.Rounded.Palette, 32) { onPage(SettingsPage.LOOK) },
        T("Wiedergabe", if (play.autoNext) "Nächste Folge automatisch" else "Intro, Qualität, Untertitel", Icons.Rounded.PlayCircle, 155) { onPage(SettingsPage.PLAY) },
        T("Sprache & Untertitel", lang.rules.firstOrNull()?.let { at.romeserver.nativ.player.LangMemory.langName(it.audio) } ?: "Wie der Server", Icons.Rounded.Translate, 235) { onPage(SettingsPage.LANG) },
        T("Verbindung", conn.status, Icons.Rounded.Wifi, 272, when (conn.kind) { 1 -> Status.good; 2 -> Status.info; 3 -> Status.bad; else -> null }) { onPage(SettingsPage.CONN) },
        T("Downloads", "Filme und Folgen auf diesem Gerät", Icons.Rounded.DownloadForOffline, 135, go = onDevice),
        T("Quick Connect", "Geräte ohne Passwort anmelden", Icons.Rounded.QrCode2, 195) { onPage(SettingsPage.QUICK) },
        T("App & Updates", when (update) { is UpdateState.Available, is UpdateState.Ready -> "Neue Version verfügbar"; is UpdateState.Downloading -> "Update lädt …"; else -> "Version ${AppInfo.version}" },
            Icons.Rounded.SystemUpdate, 320, if (update is UpdateState.Available || update is UpdateState.Ready) c.accentFill else null) { onPage(SettingsPage.APP) },
        onAdmin?.let { T("Server verwalten", "Benutzer, Bibliotheken, Aufgaben", Icons.Rounded.Dns, 222, go = it) },
    )
    val cols = if (Rs.layout.inner > 900.dp) 3 else 2
    val gap = 16.dp
    val w = at.romeserver.nativ.design.colDp(Rs.layout.inner, gap, cols)
    val rows = l.chunked(cols)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = ((maxHeight - 28.dp - gap * (rows.size - 1)) / rows.size).coerceIn(136.dp, 216.dp)
        val sc = rememberScrollState()
        if (find.isNotBlank()) { Column(Modifier.fillMaxSize().verticalScroll(sc).padding(horizontal = Rs.layout.pad - 14.dp).widthIn(max = 900.dp)) { Found(find, { onPage(it) }, onDevice) }; return@BoxWithConstraints }
        Column(Modifier.fillMaxSize().wheel(sc).verticalScroll(sc).padding(start = Rs.layout.pad, end = Rs.layout.pad, bottom = 28.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(gap)) {
            rows.forEach { r -> Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(gap)) { r.forEach { t ->
                val hue = at.romeserver.nativ.design.Palette.tile(t.hue)
                Column(
                    // ein Hauch der eigenen Farbe aus der Ecke, in der das Zeichen sitzt
                    Modifier.width(w).height(h).rsPressable(t.go).clip(RoundedCornerShape(20.dp)).background(c.surface)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(0f to hue.copy(alpha = 0.30f), 0.62f to hue.copy(alpha = 0f))).padding(22.dp),
                ) {
                    if (t.icon == null) Avatar(me?.name.orEmpty(), avatarUrl ?: me?.image, 48.dp)
                    else Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(hue), contentAlignment = Alignment.Center) { Icon(t.icon, null, tint = Color.White, modifier = Modifier.size(27.dp)) }
                    Spacer(Modifier.weight(1f))
                    RsText(t.title, Rs.type.cardTitle.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold), c.text, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        t.dot?.let { Box(Modifier.padding(end = 8.dp).size(8.dp).clip(CircleShape).background(it)) }
                        RsText(t.sub, Rs.type.cardSub.copy(fontSize = 15.sp, lineHeight = 21.sp), c.textDim, maxLines = 1)
                    }
                }
            } } }
        }
    }
}

@Composable
private fun Overview(
    look: LookPrefs, accounts: List<AccountUi>, avatarUrl: String?, conn: ConnUi, play: PlaySettings,
    lang: at.romeserver.nativ.player.LangMemory.Prefs, update: UpdateState, onPage: (String?) -> Unit,
    devices: String? = null, onDevice: () -> Unit = {}, onAdmin: (() -> Unit)? = null,
) {
    val c = Rs.colors
    val me = accounts.firstOrNull { it.current }
    // Konto: nur das aktuelle Profil – weitere Benutzer, Wechseln und Abmelden auf der eigenen Seite
    Card(Modifier.padding(top = 14.dp), pad = 6.dp) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPage(SettingsPage.USERS) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(me?.name.orEmpty(), avatarUrl ?: me?.image, 62.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                RsText(me?.name.orEmpty(), Rs.type.button.copy(fontSize = 19.sp), c.text)
                RsText(if (accounts.size > 1) "Konto & ${accounts.size - 1} weitere Benutzer" else "Konto & Benutzer", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textDim, modifier = Modifier.size(22.dp))
        }
    }

    // Bereiche: je eine Zeile mit dem, was gerade gilt – alles in einem Block, Aussehen zuerst
    Card(Modifier.padding(top = 14.dp), pad = 6.dp) {
        NavRow(Icons.Rounded.Palette, at.romeserver.nativ.design.Palette.tile(32), "Aussehen", "Farben, Startseite, Spotlight") { onPage(SettingsPage.LOOK) }
        NavRow(Icons.Rounded.PlayCircle, at.romeserver.nativ.design.Palette.tile(155), "Wiedergabe",
            "Überspringen, Qualität, Gesten") { onPage(SettingsPage.PLAY) }
        NavRow(Icons.Rounded.Translate, at.romeserver.nativ.design.Palette.tile(235), "Sprache & Untertitel",
            lang.rules.firstOrNull()?.let { r -> at.romeserver.nativ.player.LangMemory.langName(r.audio) + ", " + at.romeserver.nativ.player.LangMemory.subName(r.sub) + if (lang.rules.size > 1) " (+${lang.rules.size - 1})" else "" }
                ?: "Wie der Server · pro Serie merken: " + if (lang.learn) "an" else "aus") { onPage(SettingsPage.LANG) }
        NavRow(Icons.Rounded.DownloadForOffline, at.romeserver.nativ.design.Palette.tile(135), "Downloads", devices ?: "Filme und Folgen fürs Offline-Schauen", onClick = onDevice)
        NavRow(Icons.Rounded.Wifi, at.romeserver.nativ.design.Palette.tile(272), "Verbindung", conn.status, dot = when (conn.kind) { 1 -> Status.good; 2 -> Status.info; 3 -> Status.bad; else -> null }) { onPage(SettingsPage.CONN) }
        NavRow(Icons.Rounded.QrCode2, at.romeserver.nativ.design.Palette.tile(195), "Quick Connect", "Geräte ohne Passwort anmelden") { onPage(SettingsPage.QUICK) }
        NavRow(Icons.Rounded.SystemUpdate, at.romeserver.nativ.design.Palette.tile(320), "App & Updates",
            when (update) { is UpdateState.Available, is UpdateState.Ready -> "Neue Version verfügbar"; is UpdateState.Downloading -> "Update lädt …"; else -> "Version ${AppInfo.version}" },
            dot = if (update is UpdateState.Available || update is UpdateState.Ready) c.accentFill else null, last = true) { onPage(SettingsPage.APP) }
    }

    // Admins: eigener Block, damit das Verwalten nicht zwischen den eigenen Einstellungen untergeht
    if (onAdmin != null) Card(Modifier.padding(top = 14.dp), pad = 6.dp) {
        NavRow(Icons.Rounded.Dns, at.romeserver.nativ.design.Palette.tile(222), "Server verwalten", "Wer schaut, Benutzer, Bibliotheken, Aufgaben", last = true, onClick = onAdmin)
    }
}

@Immutable data class QuickUser(val id: String, val name: String, val image: String?, val known: Boolean)

/**
 * Quick Connect: ein anderes Gerät (Fernseher …) mit dem eigenen Konto anmelden – und für Admins „Als Benutzer anmelden“:
 * antippen, und die App meldet sich ohne Passwort als diese Person an (eigener Code, vom Admin bestätigt), danach Wechsel.
 */
@Composable
private fun QuickPage(onQuick: (String) -> Unit, quickMsg: Pair<Boolean, String>?, users: List<QuickUser>?, busy: String?, onLoginAs: (String) -> Unit, failed: String? = null) {
    val c = Rs.colors
    Section("Gerät anmelden")
    Card { QuickEnter(onQuick, quickMsg) }
    if (users != null) {
        Section("Als Benutzer anmelden")
        Card(pad = 6.dp) {
            if (users.isEmpty()) RsText("Keine weiteren Benutzer", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, Modifier.padding(12.dp))
            users.forEachIndexed { i, u ->
                if (i > 0) Box(Modifier.padding(start = 76.dp).fillMaxWidth().height(1.dp).background(c.border))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = busy == null) { onLoginAs(u.id) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(u.name, u.image, 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        RsText(u.name, Rs.type.body.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), c.text)
                        RsText(if (u.known) "Gespeichert · wechseln" else "Ohne Passwort anmelden", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
                    }
                    if (busy == u.id) androidx.compose.material.CircularProgressIndicator(Modifier.size(20.dp), color = c.accent, strokeWidth = 2.dp)
                    else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textDim, modifier = Modifier.size(22.dp))
                }
            }
        }
        if (failed != null) RsText(failed, Rs.type.cardSub.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), c.danger, Modifier.padding(start = 22.dp, end = 22.dp, top = 10.dp), maxLines = 3)
        RsText(
            "Nur für Admins. Die Person bleibt danach als Profil gemerkt; Quick Connect muss am Server eingeschaltet sein.",
            Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp), maxLines = 3,
        )
    }
}

/**
 * Code eines anderen Geräts bestätigen: geht mit der sechsten Ziffer von selbst los. Hat es geklappt, steht kurz ein Haken da,
 * danach sind die Kästchen wieder leer; ein falscher Code bleibt rot stehen, bis man weitertippt.
 */
@Composable
private fun QuickEnter(onQuick: (String) -> Unit, msg: Pair<Boolean, String>?) {
    val c = Rs.colors
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var code by remember { mutableStateOf("") }
    // was gerade abgeschickt ist (null = nichts): Meldungen von vorhin oder von „Als Benutzer anmelden“ gehören nicht hierher
    var sent by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(msg, sent) {
        if (sent == null || msg?.first != true) return@LaunchedEffect
        focus.clearFocus(); code = ""; done = true
        kotlinx.coroutines.delay(2_600)
        done = false; sent = null
    }
    val wrong = sent != null && msg?.first == false
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        RsText("Code vom anderen Gerät", Rs.type.body.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), c.text)
        RsText(
            "Dort „Quick Connect“ öffnen, Ziffern hier eintippen.",
            Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 4.dp, bottom = 18.dp), maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center,
        )
        androidx.compose.animation.AnimatedContent(
            done, label = "code", contentAlignment = Alignment.Center,
            transitionSpec = { (androidx.compose.animation.fadeIn(tween(220)) + androidx.compose.animation.scaleIn(tween(260), initialScale = 0.9f)) togetherWith androidx.compose.animation.fadeOut(tween(140)) },
        ) { ok ->
            // gleich hoch wie die Kästchen: darunter rückt nichts
            Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) {
                if (ok) Box(Modifier.size(54.dp).clip(CircleShape).background(Status.good.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, tint = Status.good, modifier = Modifier.size(30.dp))
                } else at.romeserver.nativ.design.CodeField(
                    code, wrong = wrong,
                    onChange = change@{ v ->
                        // während geprüft wird, nichts annehmen; sperren ginge nicht, das Feld verlöre die Tastatur
                        if (sent != null && !wrong) return@change
                        sent = null
                        code = v
                        if (v.length == at.romeserver.nativ.design.CODE_LEN) { sent = v; onQuick(v) }
                    },
                )
            }
        }
        // die Zeile ist immer da, damit die Karte nicht wächst und schrumpft
        Box(Modifier.padding(top = 12.dp).height(22.dp), contentAlignment = Alignment.Center) {
            when {
                done -> RsText("Gerät angemeldet", Rs.type.cardSub.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), Status.good)
                wrong -> RsText(msg?.second.orEmpty(), Rs.type.cardSub.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), c.danger)
                sent != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material.CircularProgressIndicator(Modifier.size(14.dp), color = c.accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(9.dp))
                    RsText("Wird geprüft …", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
                }
            }
        }
    }
}

/** Konto & Benutzer: alle gemerkten Profile (antippen wechselt), Benutzer hinzufügen, Abmelden */
@Composable
private fun UsersPage(
    accounts: List<AccountUi>, avatarUrl: String?, onSwitch: (String) -> Unit, onAddUser: () -> Unit, onLogout: () -> Unit,
    onQuick: (String) -> Unit = {}, quickMsg: Pair<Boolean, String>? = null, onRights: (() -> Unit)? = null,
) {
    val c = Rs.colors
    val me = accounts.firstOrNull { it.current }
    Section("Profile")
    Card(pad = 6.dp) {
        accounts.sortedByDescending { it.current }.forEachIndexed { i, a ->
            if (i > 0) Box(Modifier.padding(start = 76.dp).fillMaxWidth().height(1.dp).background(c.border))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !a.current) { onSwitch(a.key) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(a.name, a.image, 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    RsText(a.name, Rs.type.body.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), c.text)
                    RsText(a.server, Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
                }
                if (a.current) Icon(Icons.Rounded.Check, "Aktiv", tint = c.accentText, modifier = Modifier.size(22.dp))
                else RsText("Wechseln", Rs.type.cardSub.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), c.accentText)
            }
        }
        Box(Modifier.padding(start = 76.dp).fillMaxWidth().height(1.dp).background(c.border))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onAddUser).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PersonAdd, null, tint = c.accentText, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            RsText("Benutzer hinzufügen", Rs.type.body.copy(fontSize = 18.sp), c.text, Modifier.weight(1f))
        }
    }
    RsText(
        "Profile bleiben angemeldet, wechseln geht ohne Passwort. Aussehen, Startseite, Sprache, Untertitel und Überspringen gehören zum Profil und sind auf allen deinen Geräten gleich.",
        Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp), maxLines = 5,
    )
    Spacer(Modifier.height(22.dp))
    if (onRights != null) {
        Section("Rechte")
        Card(pad = 6.dp) { NavRow(Icons.Rounded.ManageAccounts, at.romeserver.nativ.design.Palette.tile(295), "Berechtigungen", "Downloads und Anfragen je Person", last = true, onClick = onRights) }
    }
    Spacer(Modifier.height(4.dp))
    Spacer(Modifier.height(18.dp))
    Card { RsButton(if (accounts.size > 1) "${me?.name.orEmpty()} abmelden" else "Abmelden", Modifier.cardButton(), primary = false, onClick = onLogout) }
}

/** Profilbild: Initiale dahinter – hat das Konto kein Bild (404), bleibt sie stehen */
@Composable
fun Avatar(name: String, url: String?, size: androidx.compose.ui.unit.Dp) {
    val c = Rs.colors
    Box(Modifier.size(size).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
        RsText(name.take(1).uppercase(), Rs.type.button.copy(fontSize = (size.value * 0.4f).sp, lineHeight = (size.value * 0.48f).sp), c.accentText)
        if (url != null) RsImage(url, Modifier.fillMaxSize(), ground = false)
    }
}

/** Zeile der Übersicht: farbiges Zeichen, Titel, was gerade gilt, Pfeil */
@Composable
private fun NavRow(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, sub: String, dot: Color? = null, last: Boolean = false, onClick: () -> Unit) {
    val c = Rs.colors
    Column {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(tint), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(23.dp))
            }
            Spacer(Modifier.width(15.dp))
            Column(Modifier.weight(1f)) {
                RsText(title, Rs.type.body.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), c.text)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    dot?.let { Box(Modifier.padding(end = 6.dp).size(7.dp).clip(CircleShape).background(it)) }
                    RsText(sub, Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, maxLines = 1)
                }
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textDim, modifier = Modifier.size(22.dp))
        }
        if (!last) Box(Modifier.padding(start = 65.dp).fillMaxWidth().height(1.dp).background(c.border))
    }
}

@Composable
private fun PlayPage(play: PlaySettings, onPlay: (PlaySettings) -> Unit) {
    val wide = Rs.layout.wide
    Section("Abspielen")
    Card(tight = true) {
        ValueRow("Romeserver-Intro", at.romeserver.nativ.data.IntroFor.entries.map { Opt(it, it.label) }, play.introFor, "Läuft davor, wenn du von Anfang an schaust.") { onPlay(play.copy(introFor = it)) }
        Divider()
        ToggleRow("Nächste Folge automatisch", null, play.autoNext) { onPlay(play.copy(autoNext = !play.autoNext)) }
        Divider()
        ToggleRow("Zufällig nur Ungesehenes", null, play.shuffleUnseen) { onPlay(play.copy(shuffleUnseen = !play.shuffleUnseen)) }
    }
    Section("Überspringen")
    Card(tight = true) {
        ValueRow("Vorspann", listOf(Opt(SkipMode.AUS, "Nie"), Opt(SkipMode.KNOPF, "Mit Knopf"), Opt(SkipMode.AUTO, "Von selbst")), play.skipIntro) { onPlay(play.copy(skipIntro = it)) }
        Divider()
        ValueRow("Abspann", listOf(
            Opt(SkipMode.KNOPF, "Übersicht", "Das Bild wird klein, daneben steht, was kommt"), Opt(SkipMode.AUS, "Ganz ansehen"), Opt(SkipMode.AUTO, "Überspringen", "Gleich weiter zur nächsten Folge"),
        ), play.skipOutro) { onPlay(play.copy(skipOutro = it)) }
        Divider()
        ValueRow(if (wide) "Pfeiltaste links" else "Doppeltippen links", listOf(5_000, 10_000, 15_000, 30_000).map { Opt(it, "${it / 1000} Sekunden") }, play.backMs) { onPlay(play.copy(backMs = it)) }
        Divider()
        ValueRow(if (wide) "Pfeiltaste rechts" else "Doppeltippen rechts", listOf(10_000, 15_000, 30_000, 60_000).map { Opt(it, "${it / 1000} Sekunden") }, play.fwdMs) { onPlay(play.copy(fwdMs = it)) }
    }
    Section("Qualität")
    Card(tight = true) {
        val orig = Opt(-1, "Original", "Die Datei unverändert")
        ValueRow("Zu Hause", listOf(orig, Opt(40_000_000, "40 Mbit/s"), Opt(20_000_000, "20 Mbit/s"), Opt(10_000_000, "10 Mbit/s")), if (play.qHome == 0) -1 else play.qHome, "Höchstens so viel im Heimnetz. Darunter wandelt der Server um.") { onPlay(play.copy(qHome = it)) }
        Divider()
        ValueRow("Unterwegs", listOf(Opt(0, "Automatisch", "Misst die Leitung"), orig, Opt(15_000_000, "15 Mbit/s"), Opt(8_000_000, "8 Mbit/s"), Opt(4_000_000, "4 Mbit/s")), play.qAway, "Höchstens so viel über Tailscale.") { onPlay(play.copy(qAway = it)) }
    }
    Hint("Gilt nur für dieses Gerät.")
    Section("Im Player")
    Card(tight = true) {
        // Wischgesten gibt es nur am Handy
        if (!wide) {
            ToggleRow("Helligkeit und Lautstärke wischen", null, play.swipeLevels) { onPlay(play.copy(swipeLevels = !play.swipeLevels)) }
            Divider()
            ToggleRow("Seitlich wischen zum Spulen", null, play.swipeSeek) { onPlay(play.copy(swipeSeek = !play.swipeSeek)) }
            Divider()
            ToggleRow("Halten für doppeltes Tempo", null, play.holdSpeed) { onPlay(play.copy(holdSpeed = !play.holdSpeed)) }
            Divider()
        }
        ToggleRow("Player in der Farbe des Titels", null, play.playerMood) { onPlay(play.copy(playerMood = !play.playerMood)) }
        if (wide && at.romeserver.nativ.platform.AppInfo.desktop) {
            Divider()
            ValueRow("Bildberechnung", listOf(Opt(0, "Automatisch", "Rechnet einfacher, wenn ein Film sonst ruckelt"), Opt(1, "Schön"), Opt(2, "Sparsam")), play.picture) { onPlay(play.copy(picture = it)) }
        }
    }
}

/**
 * Sprache: Regeln von oben nach unten (die erste, deren Tonsprache der Titel hat, gewinnt), pro Serie merken, Vergessen.
 * Darunter das Aussehen der Untertitel.
 */
@Composable
private fun LangPage(
    lang: at.romeserver.nativ.player.LangMemory.Prefs, play: PlaySettings, onPlay: (PlaySettings) -> Unit,
    onRules: (List<at.romeserver.nativ.player.LangMemory.Rule>) -> Unit, onLearn: (Boolean) -> Unit, onForget: () -> Unit,
) {
    val c = Rs.colors
    val L = at.romeserver.nativ.player.LangMemory
    var adding by remember { mutableStateOf(false) }
    var newAudio by remember { mutableStateOf("deu") }
    var newSub by remember { mutableStateOf(L.SUB_NONE) }
    Section("Ton und Untertitel wählen")
    Card(tight = true) {
        lang.rules.forEachIndexed { i, r ->
            if (i > 0) Divider()
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                    RsText("${i + 1}", Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold), c.accentText)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    RsText(L.langName(r.audio), Rs.type.body.copy(fontSize = 17.sp, lineHeight = 23.sp), c.text)
                    RsText(L.subName(r.sub).replaceFirstChar { it.uppercase() }, Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
                }
                if (i > 0) SmallIcon(Icons.Rounded.KeyboardArrowUp, "Nach oben") { onRules(lang.rules.toMutableList().also { l -> l.add(i - 1, l.removeAt(i)) }) }
                SmallIcon(Icons.Rounded.Close, "Entfernen") { onRules(lang.rules.filterIndexed { j, _ -> j != i }) }
            }
        }
        if (lang.rules.isNotEmpty()) Divider()
        if (!adding) {
            Row(Modifier.fillMaxWidth().clickable(enabled = lang.rules.size < 8) { adding = true }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Add, null, tint = c.accentText, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                RsText(if (lang.rules.isEmpty()) "Erste Regel anlegen" else "Regel hinzufügen", Rs.type.body.copy(fontSize = 17.sp, lineHeight = 23.sp), c.accentText)
            }
        } else {
            ValueRow("Ton", L.LANGS.take(8).map { Opt(it.first, it.second) }, newAudio) { newAudio = it }
            ValueRow("Untertitel", listOf(Opt(L.SUB_NONE, "Aus"), Opt(L.SUB_FORCED, "Nur erzwungene", "Nur wenn jemand eine andere Sprache spricht")) + L.LANGS.take(4).map { Opt(it.first, it.second) }, newSub) { newSub = it }
            Row(Modifier.padding(top = 6.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RsButton("Hinzufügen", Modifier.weight(1f)) {
                    onRules(lang.rules.filterNot { it.audio == newAudio } + at.romeserver.nativ.player.LangMemory.Rule(newAudio, newSub))
                    adding = false
                }
                RsButton("Abbrechen", Modifier.weight(1f), primary = false) { adding = false }
            }
        }
    }
    Hint("Es gilt die erste Regel, deren Sprache der Titel hat, sonst die Vorgabe des Servers.")
    Section("Pro Serie")
    Card(tight = true) {
        ToggleRow("Wahl je Serie merken", "Die nächsten Folgen starten mit demselben Ton und Untertitel", lang.learn) { onLearn(!lang.learn) }
        if (lang.learned > 0) {
            Divider()
            Row(Modifier.fillMaxWidth().clickable(onClick = onForget).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RsText("Gemerktes vergessen", Rs.type.body.copy(fontSize = 17.sp, lineHeight = 23.sp), c.text, Modifier.weight(1f))
                RsText(if (lang.learned == 1) "1 Serie" else "${lang.learned} Serien", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
            }
        }
    }
    Section("Aussehen der Untertitel")
    Card {
        SubPreview(play.subSize, play.subBg, play.subLight)
        Spacer(Modifier.height(4.dp))
        ValueRow("Größe", listOf(Opt(80, "Klein"), Opt(100, "Normal"), Opt(125, "Groß"), Opt(150, "Sehr groß")), play.subSize) { onPlay(play.copy(subSize = it)) }
        Divider()
        ValueRow("Hintergrund", listOf(Opt(0, "Aus"), Opt(35, "Leicht"), Opt(75, "Kräftig")), play.subBg) { onPlay(play.copy(subBg = it)) }
        Divider()
        ValueRow("Helligkeit", listOf(Opt(60, "Gedämpft"), Opt(78, "Weich"), Opt(100, "Weiß")), play.subLight) { onPlay(play.copy(subLight = it)) }
    }
}

@Composable
private fun SmallIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Rs.colors.textDim, modifier = Modifier.size(20.dp))
    }
}

/** Kleiner Ausschnitt der App in den gewählten Farben – ändert sich sofort mit, ohne die Seite zu verlassen */
@Composable
private fun LookPreview() {
    val c = Rs.colors
    Row(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, c.border, RoundedCornerShape(18.dp)).background(c.surface).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(76.dp).height(114.dp).clip(RoundedCornerShape(12.dp))
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(c.accent, c.bg, 0.25f), androidx.compose.ui.graphics.lerp(c.accentFill, c.bg, 0.75f)))),
        ) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.5f))) { Box(Modifier.fillMaxWidth(0.6f).height(4.dp).background(c.accentFill)) }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            RsText("Severance", Rs.type.button.copy(fontSize = 17.sp), c.text)
            RsText("S2:E3 · Who Is Alive?", Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.accentText, Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.height(40.dp).clip(CircleShape).background(c.accentFill).padding(start = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = c.onAccent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(4.dp))
                    RsText("Abspielen", Rs.type.button.copy(fontSize = 15.sp), c.onAccent)
                }
                Spacer(Modifier.weight(1f))
                at.romeserver.nativ.design.RsSwitch(true)
            }
        }
    }
}

private val SPOT_NAMES = listOf(
    Triple("resume", "Weiter ansehen", "Angefangene Filme und Folgen"),
    Triple("fresh", "Kürzlich hinzugefügt", "Neu in der Bibliothek"),
    Triple("liked", "Merkliste", "Was du dir gemerkt hast"),
    Triple("rated", "Gut bewertet", "Noch nicht gesehen, ab 7 von 10"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookPage(look: LookPrefs, onLook: (LookPrefs) -> Unit, rows: List<String>, onRows: (List<String>) -> Unit, onWidget: (() -> Unit)? = null, window: WindowUi? = null, onWindow: (WindowUi) -> Unit = {}) {
    val c = Rs.colors
    Spacer(Modifier.height(if (Rs.layout.wide) 10.dp else 22.dp))
    LookPreview()
    if (Rs.layout.wide) {
        Section("Größe und Fenster")
        Card(tight = true) {
            Step("Größe der Oberfläche", "Auch mit Strg und Plus, Minus oder 0", at.romeserver.nativ.design.RsLayout.ZOOMS, look.zoom) { onLook(look.copy(zoom = it)) }
            if (window != null) {
                Divider()
                ValueRow("Beim Öffnen", listOf(Opt("zuletzt", "Wie zuletzt"), Opt("max", "Maximiert"), Opt("voll", "Vollbild")), window.start, "F11 wechselt jederzeit ins Vollbild und zurück.") { onWindow(window.copy(start = it)) }
                Divider()
                ToggleRow("Filme im Vollbild starten", null, window.filmFull) { onWindow(window.copy(filmFull = !window.filmFull)) }
            }
        }
    }
    Section("Farben")
    Card(pad = 0.dp) {
      Box(Modifier.padding(10.dp)) {
        // drei je Reihe, jede mit Namen – so weiß man vor dem Antippen, was man wählt
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val per = if (Rs.layout.wide && !LocalTight.current) 5 else 3
            Palette.accents.chunked(per).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { a ->
                        val sel = a.name == look.accent
                        val bg by animateColorAsState(if (sel) a.accent.copy(alpha = 0.18f) else Color.Transparent, tween(180), label = "wahl")
                        Row(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(bg)
                                .rsPressable { onLook(look.copy(accent = a.name)) }.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(a.fill), contentAlignment = Alignment.Center) {
                                if (sel) Icon(Icons.Rounded.Check, "Gewählt", tint = a.on, modifier = Modifier.size(17.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            RsText(a.name, Rs.type.cardTitle.copy(fontSize = 14.sp), if (sel) a.text else c.text)
                        }
                    }
                    // letzte Reihe auffüllen, damit alle Felder gleich breit sind
                    if (Rs.layout.wide) repeat(per - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
      }
      Column(Modifier.padding(horizontal = 16.dp)) {
        Divider()
        ValueRow("Farbstimmung", MoodMode.entries.map { Opt(it, it.label, it.hint) }, look.mood) { onLook(look.copy(mood = it)) }
        Divider()
        ValueRow("Hintergrund", Palette.grounds.map { Opt(it.key, it.label) }, look.ground) { onLook(look.copy(ground = it)) }
      }
    }
    Section("Startseite")
    Card(tight = true) {
        Fold("Reihen", "${rows.count { k -> JellyfinRepo.ALL.any { it.first == k } }} von ${JellyfinRepo.ALL.size}") {
            RowOrder(rows, onRows, bare = true)
            DragHint("Am Griff ziehen ändert die Reihenfolge.")
        }
        Divider()
        // mindestens eine Quelle bleibt an – sonst wäre das Spotlight leer
        Fold("Im Spotlight", "${look.spotFrom.size} von ${SPOT_NAMES.size}") {
            RowOrder(look.spotFrom, { onLook(look.copy(spotFrom = it)) }, SPOT_NAMES.map { it.first to it.second }, SPOT_NAMES.associate { it.first to it.third }, least = 1, bare = true)
            DragHint("Was oben steht, kommt zuerst und bekommt mehr Plätze.")
        }
        Divider()
        ToggleRow("Spotlight wechselt von selbst", null, look.spotAuto) { onLook(look.copy(spotAuto = !look.spotAuto)) }
        if (onWidget != null) {
            Divider()
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                RsText("Widget „Weiter ansehen“", Rs.type.body.copy(fontSize = 17.sp, lineHeight = 23.sp), c.text, Modifier.weight(1f).padding(end = 12.dp))
                at.romeserver.nativ.feature.requests.SmallButton("Hinzufügen", onClick = onWidget)
            }
        }
    }
    // am Rechner immer untereinander: dort ist Platz für Bild und Text nebeneinander
    if (!Rs.layout.wide) {
        Section("Serien")
        Card(tight = true) {
            ValueRow("Folgen", listOf(Opt("wischen", "Zum Wischen", "Große Bilder nebeneinander"), Opt("liste", "Als Liste", "Untereinander, mit Beschreibung"), Opt("alt", "Wie bisher", "Mit Staffelposter, wie bis 3.4")), if (look.epOld) "alt" else if (look.epList) "liste" else "wischen") {
                // „Wie bisher“ behält, ob dort Reihe oder Liste gewählt war – umschalten geht dort am Staffelkopf
                onLook(if (it == "alt") look.copy(epOld = true) else look.copy(epOld = false, epList = it == "liste"))
            }
        }
    }
    Section("Anfragen")
    Card(tight = true) { ValueRow("Im Spotlight", ReqSpot.entries.map { Opt(it, if (it == ReqSpot.ERST) "Beliebtes zuerst" else it.label, it.hint) }, look.reqSpot) { onLook(look.copy(reqSpot = it)) } }
    Section("Zwischen deinen Geräten")
    Card(tight = true) {
        ToggleRow("„Weiter ansehen“ abgleichen", null, look.live) { onLook(look.copy(live = !look.live)) }
        Divider()
        ToggleRow("Einstellungen abgleichen", null, look.share) { onLook(look.copy(share = !look.share)) }
    }
    Hint("Beides gilt nur für dieses Gerät. Wo du aufgehört hast, merkt sich der Server immer.")
}

/** Zeile, die sich an Ort und Stelle öffnet – für Listen, die sonst die halbe Seite füllten */
@Composable
private fun Fold(title: String, value: String, content: @Composable () -> Unit) {
    val c = Rs.colors
    val first = LocalFoldsOpen.current
    var open by remember { mutableStateOf(first) }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(220), label = "pfeil")
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 55.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RsText(title, Rs.type.body.copy(fontSize = 17.sp, lineHeight = 26.sp), c.text, Modifier.weight(1f))
            RsText(value, Rs.type.body.copy(fontSize = 16.sp, lineHeight = 22.sp), c.textDim)
            Icon(Icons.Rounded.ExpandMore, null, tint = c.textDim.copy(alpha = 0.7f), modifier = Modifier.padding(start = 3.dp).size(20.dp).graphicsLayer { rotationZ = turn })
        }
        androidx.compose.animation.AnimatedVisibility(open, enter = androidx.compose.animation.expandVertically(tween(240)) + androidx.compose.animation.fadeIn(tween(240)), exit = androidx.compose.animation.shrinkVertically(tween(200)) + androidx.compose.animation.fadeOut(tween(120))) { Column { content() } }
    }
}

/** nur für die Fotos: Listen gleich aufgeklappt zeigen */
val LocalFoldsOpen = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
private fun DragHint(t: String) = RsText(t, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), Rs.colors.textDim, Modifier.padding(top = 4.dp, bottom = 14.dp), maxLines = 2)

/** kleine Erklärung unter einer Karte */
@Composable
private fun Hint(t: String) = RsText(t, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), Rs.colors.textDim, Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp), maxLines = 3)

/**
 * Reihen der Startseite: eingeschaltete oben in ihrer Reihenfolge, am Griff verschiebbar (die anderen rücken weich
 * nach), ausgeschaltete darunter. Beim Loslassen rastet die Zeile ein, dann wird gespeichert – ohne Springen.
 */
@Composable
fun HomeRowsEditor(rows: List<String>, onRows: (List<String>) -> Unit) = RowOrder(rows, onRows)

@Composable
private fun RowOrder(
    rows: List<String>, onRows: (List<String>) -> Unit, all: List<Pair<String, String>> = JellyfinRepo.ALL,
    /** kleine Zeile unter dem Namen */
    subs: Map<String, String> = emptyMap(),
    /** so viele bleiben mindestens eingeschaltet */
    least: Int = 0,
    /** steht schon in einer Karte: ohne eigene, die Griffe bündig mit den übrigen Zeilen */
    bare: Boolean = false,
) {
    val c = Rs.colors
    val labels = remember(all) { all.toMap() }
    val on = rows.filter { it in labels }
    val off = all.map { it.first }.filter { it !in on }
    val rowH = 58.dp
    val hPx = with(androidx.compose.ui.platform.LocalDensity.current) { rowH.toPx() }
    var drag by remember { mutableStateOf<String?>(null) }
    val dy = remember { androidx.compose.animation.core.Animatable(0f) }
    val latest by androidx.compose.runtime.rememberUpdatedState(on)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val from = drag?.let { on.indexOf(it) } ?: -1
    val to = if (from < 0) -1 else (from + (dy.value / hPx).roundToInt()).coerceIn(0, on.lastIndex)
    val box: @Composable (@Composable () -> Unit) -> Unit = { x -> if (bare) Column(Modifier.layout { m, cs ->
        // Griff und Schalter haben eigenen Rand – um den ragt die Liste hinaus, damit alles in einer Flucht steht
        val o = 10.dp.roundToPx(); val pl = m.measure(cs.copy(minWidth = 0, maxWidth = cs.maxWidth + 2 * o)); layout(cs.maxWidth, pl.height) { pl.place(-o, 0) }
    }) { x() } else Card(pad = 6.dp) { x() } }
    box {
        on.forEachIndexed { i, k ->
            androidx.compose.runtime.key(k) {
                val lifted = k == drag
                val shift = when {
                    from < 0 || lifted -> 0f
                    from < to && i in (from + 1)..to -> -hPx
                    from > to && i in to until from -> hPx
                    else -> 0f
                }
                // nach dem Einrasten ohne Animation – die Zeilen stehen dann schon richtig
                val moved by animateFloatAsState(shift, if (drag != null) tween(170) else androidx.compose.animation.core.snap(), label = "platz")
                val lift by animateFloatAsState(if (lifted) 1f else 0f, tween(150), label = "heben")
                Row(
                    Modifier.fillMaxWidth().height(rowH).zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (lifted) dy.value else moved
                            scaleX = 1f + 0.02f * lift; scaleY = scaleX
                            shadowElevation = 14.dp.toPx() * lift
                            shape = RoundedCornerShape(12.dp); clip = lift > 0f
                        }
                        .background(c.surface2.copy(alpha = lift))
                        .clickable { if (latest.size > least) onRows(latest.filter { it != k }) }
                        .padding(start = 4.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(44.dp).pointerInput(k) {
                            detectDragGestures(
                                onDragStart = { drag = k; scope.launch { dy.snapTo(0f) } },
                                onDragEnd = {
                                    scope.launch {
                                        val list = latest.toMutableList()
                                        val f = list.indexOf(k)
                                        val t = (f + (dy.value / hPx).roundToInt()).coerceIn(0, list.lastIndex)
                                        dy.animateTo((t - f) * hPx, tween(140))
                                        list.add(t, list.removeAt(f))
                                        onRows(list); drag = null; dy.snapTo(0f)
                                    }
                                },
                                onDragCancel = { scope.launch { dy.animateTo(0f, tween(140)); drag = null } },
                            ) { change, amount ->
                                change.consume()
                                val f = latest.indexOf(k)
                                scope.launch { dy.snapTo((dy.value + amount.y).coerceIn(-f * hPx, (latest.lastIndex - f) * hPx)) }
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.DragHandle, "Verschieben", tint = c.textDim, modifier = Modifier.size(24.dp)) }
                    RowName(labels[k].orEmpty(), subs[k], c.text, Modifier.weight(1f).padding(start = 4.dp))
                    at.romeserver.nativ.design.RsSwitch(true)
                }
            }
        }
        if (off.isNotEmpty()) {
            if (on.isNotEmpty()) Box(Modifier.padding(horizontal = 10.dp, vertical = 4.dp).fillMaxWidth().height(1.dp).background(c.border))
            RsText("AUSGEBLENDET", Rs.type.label.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp), c.textDim, Modifier.padding(start = 14.dp, top = 10.dp, bottom = 2.dp))
            off.forEach { k ->
                Row(
                    Modifier.fillMaxWidth().height(rowH).clip(RoundedCornerShape(12.dp)).clickable { onRows(latest + k) }.padding(start = 14.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RowName(labels[k].orEmpty(), subs[k], c.textDim, Modifier.weight(1f))
                    at.romeserver.nativ.design.RsSwitch(false)
                }
            }
        }
    }
}

@Composable
private fun RowName(name: String, sub: String?, color: Color, modifier: Modifier) = Column(modifier) {
    RsText(name, Rs.type.body.copy(fontSize = 17.sp, lineHeight = 23.sp), color)
    if (sub != null) RsText(sub, Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 17.sp), Rs.colors.textDim)
}

@Composable
private fun ConnPage(conn: ConnUi, onLocal: (String) -> Unit, onTailscale: (String) -> Unit, onApi: (String) -> Unit, onCheck: () -> Unit) {
    val c = Rs.colors
    val fields = @Composable { ConnFields(conn, onLocal, onTailscale, onApi, onCheck) }
    if (Rs.layout.wide) Section("Gerade verbunden") else Spacer(Modifier.height(22.dp))
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val dot by animateColorAsState(
                when (conn.kind) { 1 -> Status.good; 2 -> Status.info; 3 -> Status.bad; else -> c.textDim },
                tween(250), label = "punkt",
            )
            Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(10.dp))
            RsText(conn.status, Rs.type.button.copy(fontSize = 16.sp), c.text)
        }
        RsText(
            "Zu Hause über das Heimnetz, unterwegs über Tailscale. Der Wechsel passiert automatisch.",
            Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 8.dp), maxLines = 4,
        )
        if (!Rs.layout.wide) fields()
    }
    if (Rs.layout.wide) { Section("Adressen"); Card { fields() } }
}

@Composable
private fun ConnFields(conn: ConnUi, onLocal: (String) -> Unit, onTailscale: (String) -> Unit, onApi: (String) -> Unit, onCheck: () -> Unit) {
    Column {
        ConnField("Heimnetz", conn.local, "z. B. 192.168.68.50:8096", conn.testLocal, onLocal)
        ConnField("Tailscale", conn.tailscale, "z. B. 100.101.102.103:8096 oder server.tail1234.ts.net", conn.testTailscale, onTailscale)
        // Vermittler für Anfragen und Downloads: meist automatisch (gleicher Rechner, Port 8099)
        ConnField("Vermittler (Anfragen & Downloads)", conn.api, if (conn.apiAuto.isNotEmpty()) "Automatisch · ${conn.apiAuto}" else "Automatisch · Port 8099", conn.testApi, onApi)
        RsButton(
            if (conn.testing) "Wird geprüft …" else if (conn.dirty) "Prüfen & speichern" else "Erneut prüfen",
            Modifier.cardButton().padding(top = 16.dp), enabled = !conn.testing, primary = conn.dirty, onClick = onCheck,
        )
    }
}

@Composable
private fun ConnField(label: String, value: String, hint: String, result: Pair<Boolean, String>?, onChange: (String) -> Unit) {
    val c = Rs.colors
    RsText(label, Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), c.textDim, Modifier.padding(top = 16.dp, bottom = 6.dp, start = 2.dp))
    at.romeserver.nativ.feature.login.RsField(
        value, onChange, hint, androidx.compose.ui.text.input.KeyboardType.Uri, androidx.compose.ui.text.input.ImeAction.Done, bg = c.surface2,
    )
    // Ergebnis darunter; die Zeile ist immer da (leer), damit nach dem Prüfen nichts springt
    Row(Modifier.padding(top = 6.dp, start = 2.dp).height(18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (result != null) {
            val col = if (result.first) Status.good else Status.bad
            RsText((if (result.first) "✓ " else "✕ ") + result.second, Rs.type.cardSub.copy(fontSize = 13.sp), col)
        }
    }
}

/** Zeile mit Titel, Erklärung und Schalter – die ganze Zeile ist antippbar */
/** Benachrichtigungen für die Anzeige: Auswahl, vom System erlaubt?, Verwalter? */
data class NotesUi(val on: at.romeserver.nativ.data.NewsPrefs, val allowed: Boolean, val admin: Boolean)

/** Abschnitt unter „App & Updates“ (nur Android) */
@Composable
private fun NotesPart(n: NotesUi, onSet: (at.romeserver.nativ.data.NewsPrefs) -> Unit, onAllow: () -> Unit, update: Boolean, onUpdate: (Boolean) -> Unit) {
    val c = Rs.colors
    Section("Benachrichtigungen")
    Card(tight = true) {
        if (!n.allowed) {
            Row(Modifier.padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                RsText("Android zeigt sie noch nicht an", Rs.type.body.copy(fontSize = 15.5.sp, lineHeight = 21.sp), Status.warn, Modifier.weight(1f).padding(end = 12.dp), maxLines = 2)
                at.romeserver.nativ.feature.requests.SmallButton("Erlauben", primary = true, onClick = onAllow)
            }
        }
        Column(Modifier.graphicsLayer { alpha = if (n.allowed) 1f else 0.5f }) {
            ToggleRow("Deine Anfragen", "Sobald sie da sind", n.on.da) { onSet(n.on.copy(da = !n.on.da)) }
            Divider()
            ToggleRow("Neue Folgen", "Nur wenn du alle bisherigen gesehen hast", n.on.folge) { onSet(n.on.copy(folge = !n.on.folge)) }
            if (n.admin) Divider()
            if (n.admin) ToggleRow("Anfragen von anderen", "Mit einem Knopf zum Genehmigen", n.on.antrag) { onSet(n.on.copy(antrag = !n.on.antrag)) }
        }
        Divider()
        ToggleRow("Neue Version", null, update) { onUpdate(!update) }
    }
    RsText("Nachgesehen wird etwa jede halbe Stunde. Zwischen 23 und 8 Uhr bleibt es still.", Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), maxLines = 4)
}

@Composable
private fun ToggleRow(title: String, sub: String?, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 55.dp).padding(vertical = if (sub == null) 6.dp else 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            RsText(title, Rs.type.body.copy(fontSize = 17.sp, lineHeight = if (sub == null) 26.sp else 23.sp), c.text, maxLines = 2)
            sub?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.5.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2) }
        }
        at.romeserver.nativ.design.RsSwitch(on)
    }
}

/** Wert in Stufen am Rechner: − 100 % + (Klick auf die Zahl: zurück auf 100 %) */
@Composable
private fun Step(title: String, sub: String, steps: List<Int>, current: Int, onPick: (Int) -> Unit) {
    val c = Rs.colors
    val i = steps.indexOf(current).let { if (it < 0) steps.indexOf(100) else it }
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 24.dp)) {
            RsText(title, Rs.type.body.copy(fontSize = 17.sp, lineHeight = 23.sp), c.text)
            RsText(sub, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.5.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2)
        }
        Row(Modifier.height(36.dp).clip(RoundedCornerShape(10.dp)).background(c.bg.copy(alpha = 0.55f)).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun key(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, to: Int?) =
                Box(Modifier.fillMaxHeight().width(38.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = to != null) { to?.let(onPick) }, contentAlignment = Alignment.Center) {
                    Icon(icon, label, tint = if (to != null) c.text else c.textDim.copy(alpha = 0.35f), modifier = Modifier.size(18.dp))
                }
            key(Icons.Rounded.Remove, "Kleiner", steps.getOrNull(i - 1))
            Box(Modifier.fillMaxHeight().width(66.dp).clip(RoundedCornerShape(8.dp)).clickable { onPick(100) }, contentAlignment = Alignment.Center) {
                RsText("${steps[i]} %", Rs.type.cardTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), c.accentText)
            }
            key(Icons.Rounded.Add, "Größer", steps.getOrNull(i + 1))
        }
    }
}

/** Knöpfe in Karten: am Handy über die ganze Breite, am Rechner nur so breit wie nötig */
@Composable
private fun Modifier.cardButton(): Modifier = if (Rs.layout.wide) this.widthIn(min = 210.dp) else this.fillMaxWidth()

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(Rs.colors.border))

/** Vorschau der Untertitel auf einem dunklen Bild – so groß wie im Player (Anteil der Bildhöhe) */
@Composable
private fun SubPreview(size: Int, bg: Int, light: Int) {
    Box(
        Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(12.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF3A4A5C), Color(0xFF1C232C), Color(0xFF0E1216)))),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Höhe 120 dp steht für ein Bild von ~200 dp Höhe im Querformat: Schrift wie im Player (5,8 % der Bildhöhe)
        val fs = (200f * 0.058f * size / 100f).sp
        RsText(
            "So sehen Untertitel aus.",
            androidx.compose.ui.text.TextStyle(
                fontFamily = RsFont.family,
                fontSize = fs, fontWeight = FontWeight.Medium,
                shadow = if (bg == 0) androidx.compose.ui.graphics.Shadow(Color.Black, androidx.compose.ui.geometry.Offset(1.5f, 1.5f), 4f) else null,
            ),
            Color(light / 100f, light / 100f, light / 100f),
            Modifier.padding(bottom = 12.dp).clip(RoundedCornerShape(3.dp)).background(Color.Black.copy(alpha = bg / 100f)).padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

/** App-Version und Update: verfügbar (mit Neuerungen) · lädt (Balken) · installiert · aktuell · Fehler */
@Composable
private fun UpdateCard(u: UpdateState, onCheck: () -> Unit, onStart: () -> Unit, onCancel: () -> Unit) {
    val c = Rs.colors
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RsText("Romeserver Nativ ${AppInfo.version}", Rs.type.button.copy(fontSize = 16.sp), c.text)
                val (line, col) = when (u) {
                    UpdateState.Idle -> "Updates kommen von GitHub" to c.textDim
                    UpdateState.Checking -> "Wird gesucht …" to c.textDim
                    UpdateState.UpToDate -> "Du hast die neueste Version" to Status.good
                    is UpdateState.Available -> "Version ${u.rel.version} ist da · ${u.rel.size / 1_048_576} MB" to c.accentText
                    is UpdateState.Downloading -> "Lädt … ${(u.progress * 100).toInt()} %" to c.accentText
                    is UpdateState.Ready -> (if (u.needsPermission) "Bitte „Unbekannte Apps installieren“ erlauben" else if (at.romeserver.nativ.platform.AppInfo.desktop) "Fertig – neu starten, dann ist sie aktiv" else "Bereit zum Installieren") to c.accentText
                    is UpdateState.Installing -> (if (at.romeserver.nativ.platform.AppInfo.desktop) "Startet neu …" else "Wird installiert …") to c.accentText
                    is UpdateState.Failed -> u.msg to Status.bad
                    is UpdateState.Updated -> "Gerade aktualisiert" to Status.good
                }
                RsText(line, Rs.type.cardSub.copy(fontSize = 14.sp), col, Modifier.padding(top = 2.dp), maxLines = 2)
            }
        }
        // Fortschritt: ruhiger Balken in der Akzentfarbe (Platz bleibt reserviert, nichts springt)
        val p = (u as? UpdateState.Downloading)?.progress
        if (p != null) {
            val w by androidx.compose.animation.core.animateFloatAsState(p, tween(120), label = "dl")
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.button)) {
                Box(Modifier.fillMaxWidth(w.coerceIn(0.02f, 1f)).height(4.dp).background(c.accentFill))
            }
        }
        val rel = (u as? UpdateState.Available)?.rel
        if (rel != null && rel.notes.isNotEmpty()) {
            Column(Modifier.padding(top = 10.dp)) {
                rel.notes.take(5).forEach { n -> RsText("• $n", Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 3) }
            }
        }
        when (u) {
            is UpdateState.Available, is UpdateState.Ready -> RsButton(if (u is UpdateState.Ready && at.romeserver.nativ.platform.AppInfo.desktop) "Neu starten" else "Aktualisieren", Modifier.cardButton().padding(top = 14.dp), onClick = onStart)
            is UpdateState.Downloading -> RsButton("Abbrechen", Modifier.cardButton().padding(top = 14.dp), primary = false, onClick = onCancel)
            is UpdateState.Failed -> RsButton(u.action ?: if (u.rel != null) "Erneut versuchen" else "Nach Updates suchen", Modifier.cardButton().padding(top = 14.dp), primary = false, onClick = if (u.rel != null) onStart else onCheck)
            UpdateState.Checking, is UpdateState.Installing -> RsButton("Nach Updates suchen", Modifier.cardButton().padding(top = 14.dp), primary = false, enabled = false, onClick = {})
            else -> RsButton("Nach Updates suchen", Modifier.cardButton().padding(top = 14.dp), primary = false, onClick = onCheck)
        }
    }
}

/** Spalten der Einstellungen am Rechner: zwei, sobald es bequem geht; drei erst auf sehr breiten Bildschirmen (sonst bliebe unten alles leer) */
private fun colsFor(room: androidx.compose.ui.unit.Dp) = when { room < 1130.dp -> 1; room < 2100.dp -> 2; else -> 3 }

/** schmale Spalten: Farbfelder brauchen mehr Platz je Feld */
private val LocalTight = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Kennung, an der [Columns] den Anfang eines Abschnitts erkennt */
private const val SECTION = "abschnitt"

/**
 * Einstellungen am Rechner: die Abschnitte einer Seite auf [cols] Spalten verteilt, der Reihe nach und möglichst gleich
 * hoch. Die Aufteilung bleibt dann stehen – klappt etwas auf, springt kein Abschnitt in die andere Spalte.
 */
@Composable
private fun Columns(cols: Int, content: @Composable () -> Unit) {
    val kept = remember(cols) { arrayOf<IntArray?>(null) }
    androidx.compose.ui.layout.Layout(content, Modifier.fillMaxWidth()) { ms, cs ->
        val groups = ArrayList<MutableList<androidx.compose.ui.layout.Placeable>>()
        val n = cols.coerceAtMost(1 + ms.withIndex().count { (i, m) -> i > 0 && m.layoutId == SECTION })
        // ein einzelner Abschnitt wird nicht breiter, als man bequem liest
        val w = if (n == 1) minOf(cs.maxWidth, 1000.dp.roundToPx()) else cs.maxWidth / n
        ms.forEachIndexed { i, m ->
            if (i == 0 || m.layoutId == SECTION) groups.add(ArrayList())
            groups.last() += m.measure(androidx.compose.ui.unit.Constraints(maxWidth = w))
        }
        val h = groups.map { g -> g.sumOf { it.height } }
        // Anfang jeder Spalte: die Aufteilung, bei der die höchste Spalte am niedrigsten ist
        val starts = kept[0]?.takeIf { it.last() == h.size && it.size == n + 1 } ?: at.romeserver.nativ.design.splitEven(h, n).also { kept[0] = it }
        val height = (0 until n).maxOfOrNull { c -> (starts[c] until starts[c + 1]).sumOf { h[it] } } ?: 0
        layout(cs.maxWidth, height) {
            for (c in 0 until n) {
                var y = 0
                for (g in starts[c] until starts[c + 1]) groups[g].forEach { it.place(c * w, y); y += it.height }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    RsText(title, Rs.type.cardSub.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), Rs.colors.textDim, Modifier.layoutId(SECTION).padding(start = 20.dp, top = 28.dp, bottom = 10.dp))
}

@Composable
private fun Card(modifier: Modifier = Modifier, pad: androidx.compose.ui.unit.Dp = 16.dp, /** nur Zeilen darin: die haben oben und unten selbst Luft */ tight: Boolean = false, content: @Composable () -> Unit) {
    Column(modifier.padding(horizontal = 14.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Rs.colors.surface).padding(horizontal = pad, vertical = if (tight) 2.dp else pad)) { content() }
}

