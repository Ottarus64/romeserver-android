package at.romeserver.nativ.ui

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import androidx.lifecycle.repeatOnLifecycle
import at.romeserver.nativ.design.Status
import at.romeserver.nativ.platform.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.CubicBezierEasing
import at.romeserver.nativ.feature.episode.EpisodeRoute
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import at.romeserver.nativ.data.avatarUrl
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.foundation.border
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.feature.detail.DetailRoute
import at.romeserver.nativ.feature.home.HomeRoute
import at.romeserver.nativ.feature.login.LoginRoute
import at.romeserver.nativ.feature.merkliste.MerklisteRoute
import at.romeserver.nativ.feature.library.LibraryRoute
import at.romeserver.nativ.feature.settings.SettingsRoute

@Composable
fun RomeserverRoot(graph: AppGraph) {
    val session by graph.sessions.session.collectAsStateWithLifecycle()
    val adding by graph.sessions.adding.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(Rs.colors.bg)) {
        val s = session
        SwitchCurtainHost(graph) {
        when {
            s == null -> LoginRoute(graph)
            adding -> UserScope("add") { LoginRoute(graph, onCancel = graph.sessions::cancelAdding) }
            // je Konto eigene Seiten und Zustände: beim Wechsel fängt alles für den neuen Benutzer von vorn an
            else -> androidx.compose.runtime.key(s.server + "|" + s.userId) { UserScope(s.server + "|" + s.userId) { MainScaffold(graph) } }
        }
        }
    }
}

/**
 * Profilwechsel: das bisherige Profil gleitet nach links weg und wird kleiner, das neue kommt von rechts und federt in die
 * Mitte; ein Ring in der Akzentfarbe läuft einmal um das neue Bild (dahinter wird gewechselt: neue Seiten, neuer
 * Zwischenspeicher). Zum Schluss zoomt das Bild leicht heran und gibt die Einstellungen des neuen Profils frei.
 */
@Composable
private fun SwitchCurtainHost(graph: AppGraph, content: @Composable () -> Unit) {
    val target by graph.switchTo.collectAsStateWithLifecycle()
    val veil = remember { androidx.compose.animation.core.Animatable(0f) }
    val pop = remember { androidx.compose.animation.core.Animatable(0f) }
    val ring = remember { androidx.compose.animation.core.Animatable(0f) }
    val out = remember { androidx.compose.animation.core.Animatable(0f) }
    var to by remember { mutableStateOf<at.romeserver.nativ.data.Session?>(null) }
    var from by remember { mutableStateOf<at.romeserver.nativ.data.Session?>(null) }
    androidx.compose.runtime.LaunchedEffect(target) {
        val t = target ?: return@LaunchedEffect
        from = graph.sessions.session.value
        to = t
        veil.snapTo(0f); pop.snapTo(0f); ring.snapTo(0f); out.snapTo(0f)
        kotlinx.coroutines.coroutineScope {
            // etwas ruhiger als zuerst: man soll sehen, wer kommt
            launch { veil.animateTo(1f, tween(320, easing = RsMotion.enter)) }
            launch { kotlinx.coroutines.delay(130); pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 210f)) }
            launch { kotlinx.coroutines.delay(340); ring.animateTo(1f, tween(1_100, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
            // erst wechseln, wenn der Vorhang deckt
            launch { kotlinx.coroutines.delay(340); graph.landing = Route.Settings; graph.switchUser(t) }
        }
        kotlinx.coroutines.delay(260)
        out.animateTo(1f, tween(480, easing = RsMotion.standard))
        to = null
        graph.switchTo.value = null
    }
    Box(Modifier.fillMaxSize()) {
        content()
        val u = to
        if (u != null) {
            val f = from
            SwitchCurtainFrame(f?.userName, f?.avatarUrl(320), u.userName, u.avatarUrl(320), veil.value, pop.value, ring.value, out.value)
        }
    }
}

/** Bild des Profilwechsels zu einem Zeitpunkt (zustandslos – für die Fotos): veil/pop/ring/out laufen je 0 → 1 */
@Composable
fun SwitchCurtainFrame(fromName: String?, fromUrl: String?, toName: String, toUrl: String?, veil: Float, pop: Float, ring: Float, out: Float) {
    val c = Rs.colors
    val accent = c.accentFill
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val shift = with(dens) { 84.dp.toPx() }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = veil * (1f - out) }.background(c.bg)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        contentAlignment = Alignment.Center,
    ) {
        // leises Leuchten in der Akzentfarbe hinter dem Profil
        Box(
            Modifier.size(320.dp).graphicsLayer { alpha = pop.coerceIn(0f, 1f) * 0.9f }
                .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(accent.copy(alpha = 0.22f), androidx.compose.ui.graphics.Color.Transparent))),
        )
        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                // bisheriges Profil: nach links, kleiner, blasser
                fromName?.let { fn ->
                    Box(Modifier.graphicsLayer {
                        val p = pop.coerceIn(0f, 1f)
                        translationX = -shift * p; alpha = 1f - p; val k = 1f - 0.35f * p; scaleX = k; scaleY = k
                    }) { at.romeserver.nativ.feature.settings.Avatar(fn, fromUrl, 108.dp) }
                }
                // neues Profil: von rechts in die Mitte (federnd), zum Schluss leicht heran
                Box(Modifier.graphicsLayer {
                    val p = pop
                    translationX = shift * (1f - p); alpha = p.coerceIn(0f, 1f)
                    val k = (0.65f + 0.35f * p) * (1f + 0.12f * out); scaleX = k; scaleY = k
                }) { at.romeserver.nativ.feature.settings.Avatar(toName, toUrl, 108.dp) }
                // Ring läuft einmal herum
                androidx.compose.foundation.Canvas(Modifier.size(132.dp).graphicsLayer { alpha = pop.coerceIn(0f, 1f) * (1f - out) }) {
                    val st = 3.dp.toPx()
                    val inset = st / 2
                    val sz = androidx.compose.ui.geometry.Size(size.width - st, size.height - st)
                    drawArc(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f), 0f, 360f, false, androidx.compose.ui.geometry.Offset(inset, inset), sz, style = androidx.compose.ui.graphics.drawscope.Stroke(st))
                    drawArc(accent, -90f, 360f * ring, false, androidx.compose.ui.geometry.Offset(inset, inset), sz,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(st, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
            }
            androidx.compose.foundation.layout.Column(
                Modifier.padding(top = 22.dp).graphicsLayer {
                    val p = pop.coerceIn(0f, 1f)
                    alpha = p; translationY = with(dens) { 14.dp.toPx() } * (1f - p)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                at.romeserver.nativ.design.RsText(toName, Rs.type.pageTitle.copy(fontSize = 30.sp, lineHeight = 36.sp), c.text)
                at.romeserver.nativ.design.RsText(
                    if (ring >= 1f) "Willkommen" else "Profil wird gewechselt …",
                    Rs.type.body, c.textDim, Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** eigener Speicher für die ViewModels eines Kontos – geht der Benutzer, gehen seine Seiten mit */
@Composable
private fun UserScope(key: String, content: @Composable () -> Unit) {
    val owner = remember(key) {
        object : androidx.lifecycle.ViewModelStoreOwner {
            override val viewModelStore = androidx.lifecycle.ViewModelStore()
        }
    }
    androidx.compose.runtime.DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    androidx.compose.runtime.CompositionLocalProvider(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides owner, content = content)
}

/**
 * Leiste unten: auf den vier Hauptseiten bleibt sie immer stehen (dort führt ihr Knopf nach oben). Auf Unterseiten fährt sie erst nach
 * einem deutlichen Stück Hinunterscrollen weg und kommt beim Hinaufscrollen schnell wieder.
 */
class BarScroll(density: Float = 1f) : NestedScrollConnection {
    private val away = 96f * density
    private val back = 16f * density
    var visible by mutableStateOf(true)
    /** Hauptseite: nicht ausblenden */
    var fixed = true
    /** ein Fenster liegt darüber: sein Scrollen geht die Leiste nichts an */
    var held = false
    private var acc = 0f
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val dy = consumed.y
        if (held || fixed || dy == 0f) { if (fixed) acc = 0f; return Offset.Zero }
        acc = if ((acc < 0) == (dy < 0)) acc + dy else dy
        if (acc < -away && visible) visible = false
        if (acc > back && !visible) visible = true
        return Offset.Zero
    }
}

/**
 * Fehlt noch die Auswahl „Was gefällt dir?“? Nur, wenn es Empfehlungen überhaupt gibt (Seerr), das Konto erreichbar ist (vielleicht
 * wurde am anderen Gerät schon gewählt) und die Bibliothek genug Titel hat – sonst käme man aus der Pflicht nicht mehr heraus.
 */
@Composable
private fun rememberTasteDue(graph: AppGraph): Boolean {
    val me by graph.rs.me.collectAsState()
    val list by graph.taste.list.collectAsState()
    val epoch by graph.netEpoch.collectAsState()
    val seerr = me?.dienste?.seerr == true
    val few = list.size < at.romeserver.nativ.data.TasteStore.MIN
    var due by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(seerr, few, epoch) {
        if (!seerr || !few) { due = false; return@LaunchedEffect }
        val s = graph.sessions.session.value ?: return@LaunchedEffect
        if (!graph.taste.pull() || graph.taste.list.value.size >= at.romeserver.nativ.data.TasteStore.MIN) return@LaunchedEffect
        due = runCatching { graph.repo.tasteCandidates(s).size >= at.romeserver.nativ.data.TasteStore.MIN }.getOrDefault(false)
    }
    return due && few
}

/** Was gerade zu sehen ist – Bereich, Seite und Tiefe (für die Richtung des Übergangs) */
/** War man länger nicht in einem Bereich? Danach zählt eine neue Runde, und die Seite beginnt wieder oben */
class Idle(private val limit: Long = 5 * 60_000L, private val now: () -> Long = System::currentTimeMillis) {
    var round by mutableStateOf(0)
        private set
    private var left = 0L
    fun seen(here: Boolean) {
        if (!here) { if (left == 0L) left = now(); return }
        if (left > 0L && now() - left >= limit) round++
        left = 0L
    }
}

private data class Screen(val tab: Tab, val route: Route, val depth: Int)

@Composable
fun MainScaffold(graph: AppGraph) {
    // nach einem Profilwechsel gleich wieder in den Einstellungen stehen (ohne Übergang – der Vorhang deckt den Wechsel)
    val nav = remember { Navigator().also { n -> graph.landing?.let { n.push(it); graph.landing = null } } }
    val dens = androidx.compose.ui.platform.LocalDensity.current.density
    val bar = remember(dens) { BarScroll(dens) }
    val holder = rememberSaveableStateHolder()
    var settingsHome by remember { mutableStateOf(0) }
    BackHandler(enabled = nav.depth > 1 || nav.tab != Tab.START) { nav.back(); bar.visible = true }
    // Anfragen verlassen (nicht nur einen Titel geöffnet): erst nach dem Übergang Bescheid geben, sonst wechselte das große
    // Bild noch beim Hinausgehen; kommt man gleich zurück, bleibt alles, wie es war
    var wasRequests by remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(nav.tab) {
        if (nav.tab == Tab.ANFRAGEN) { wasRequests = true; return@LaunchedEffect }
        if (wasRequests) { kotlinx.coroutines.delay(1_500); wasRequests = false; graph.requestsLeft.value++ }
    }
    // länger nicht in den Anfragen gewesen (anderer Bereich oder App im Hintergrund): sie beginnen wieder oben. Gezählt wird
    // schon beim Zusammensetzen – einen Moment später stünde kurz die alte Stelle da
    val idle = remember { Idle() }
    val requestsRound = remember(nav.tab) { idle.seen(nav.tab == Tab.ANFRAGEN) }.let { idle.round }
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(life) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (nav.tab == Tab.ANFRAGEN && nav.depth == 1) when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> idle.seen(false)
                // oben gehört die Leiste dazu – beim Hinunterscrollen war sie weggefahren
                androidx.lifecycle.Lifecycle.Event.ON_START -> { val n = idle.round; idle.seen(true); if (idle.round != n) bar.visible = true }
                else -> Unit
            }
        }
        life.lifecycle.addObserver(o)
        onDispose { life.lifecycle.removeObserver(o) }
    }
    // Knopf des Bereichs, in dem man schon steht: dessen Seite gleitet nach oben
    val toTop = remember { kotlinx.coroutines.flow.MutableSharedFlow<Tab>(extraBufferCapacity = 1) }
    val pick: (Tab) -> Unit = { t -> if (t == nav.tab && nav.depth == 1) toTop.tryEmit(t); nav.select(t) }
    // Folgen liegen als Blatt über der Seite darunter: die bleibt stehen und sichtbar (kein Wechsel im Hintergrund)
    val stack = nav.stack()
    val sheet = nav.top as? Route.Episode
    val baseIdx = if (sheet != null) stack.indexOfLast { it !is Route.Episode }.coerceAtLeast(0) else stack.lastIndex
    val screen = Screen(nav.tab, stack[baseIdx], baseIdx + 1)
    // Hauptseite oder neue Seite: die Leiste ist da
    androidx.compose.runtime.LaunchedEffect(bar, screen.depth, screen.route.key, screen.tab) { bar.fixed = screen.depth == 1; bar.visible = true }
    // Detail- und Folgenseiten erst zeigen, wenn sie fertig sind (Angaben, Bilder, Farben – höchstens 0,9 s warten);
    // ein zweites Antippen währenddessen wird ignoriert. Der Bereich lebt außerhalb der Seiten (überdauert den Wechsel).
    val rootScope = rememberCoroutineScope()
    var pending by remember { mutableStateOf(false) }
    val desk = Rs.layout.wide
    val openPrepared: (Route) -> Unit = open@{ r ->
        // Rechner: Downloads gibt es nur an einer Stelle – als Bereich in den Einstellungen, die Liste bleibt daneben stehen
        if (desk && r == Route.OnDevice) { nav.push(Route.SettingsAt(at.romeserver.nativ.feature.settings.SettingsPage.DEVICE)); return@open }
        // Seerr: sofort auf. Bild und Titel bringt die Karte mit, das Übrige ist durch das Vorladen (Finger drauf, Maus darüber)
        // meist schon da – sonst blendet es an seinem Platz ein. Warten vor dem Öffnen fühlte sich an, als hätte man danebengetippt
        if (r is Route.Seerr) { graph.seerrWarm.page(r.art, r.tmdb, r.hinter, r.poster); if (!pending) nav.push(r); return@open }
        if (r is Route.SeerrCollection) { graph.seerrWarm.collection(r.id); if (!pending) nav.push(r); return@open }
        val id = when (r) { is Route.Detail -> r.id; is Route.Episode -> r.id; else -> null }
        if (r is Route.Player) graph.preload.forget(r.id)
        if (id == null || graph.preload.ready(id) != null) { nav.push(r); return@open }
        if (pending) return@open
        pending = true
        val hints = when (r) { is Route.Detail -> listOf(r.backdrop, r.logo, r.imageUrl); is Route.Episode -> listOf(r.imageUrl); else -> emptyList() }
        val job = graph.preload.start(id, hints)
        rootScope.launch {
            // nur ganz kurz warten (meist ist die Seite durch das Vorbereiten beim Aufsetzen des Fingers schon fertig);
            // was dann noch fehlt, blendet auf der Seite weich ein – längeres Warten fühlte sich träge an
            kotlinx.coroutines.withTimeoutOrNull(180) { job.await() }
            pending = false
            nav.push(r)
        }
    }
    // Zufall: Blatt von unten über allem (Auswahl bleibt für die ganze Sitzung gemerkt)
    val random = remember { at.romeserver.nativ.feature.random.RandomState(graph) }
    var randomOpen by remember { mutableStateOf(false) }
    // Anfragen-Seite vorbereiten, sobald die Startseite steht und zur Ruhe gekommen ist (samt Startbild)
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(3_000)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { at.romeserver.nativ.feature.requests.RequestsViewModel.prepare(graph) } }
    }
    val openRandom: () -> Unit = remember { { random.opened(); randomOpen = true } }
    // Seerr-Titel (aus Anfragen, Suche, Kalender): eigene Seite wie die Detailseiten
    val openSeerr: (at.romeserver.nativ.feature.requests.SeerrRef) -> Unit = { r -> openPrepared(Route.Seerr(r.art, r.tmdb, r.titel, r.poster, r.hinter, r.status, r.request, r.logo)) }
    BackHandler(enabled = randomOpen) { randomOpen = false }
    // Finger setzt auf einer Karte auf → Detailseite schon vorbereiten (bis zum Loslassen ist oft schon alles da)
    val prefetch: (at.romeserver.nativ.data.MediaCard) -> Unit = remember {
        { c -> if (c.kind != at.romeserver.nativ.data.Kind.EPISODE) graph.preload.start(c.id, listOf(c.backdropUrl, c.logoUrl, c.imageUrl)) else graph.preload.start(c.id) }
    }
    // Karten, die eine Weile im Blick liegen, leise vorbereiten (Folgen: nur das Standbild)
    val warm: (at.romeserver.nativ.data.MediaCard) -> Unit = remember {
        { c -> if (c.kind != at.romeserver.nativ.data.Kind.EPISODE) graph.preload.warm(c.id, listOf(c.backdropUrl, c.logoUrl, c.imageUrl)) else graph.preload.warm(c.id, listOf(c.imageUrl)) }
    }
    // Menü einer Karte (langes Drücken) und kurzer Hinweis mit „Rückgängig“ – über allem
    var cardMenu by remember { mutableStateOf<at.romeserver.nativ.design.CardMenu?>(null) }
    var editHome by remember { mutableStateOf(false) }
    val spotAuto = graph.look.look.collectAsState().value.spotAuto
    // „Herunterladen“: Blatt mit Qualität (Root, damit es über allem liegt); Angebot (Größe, Folgen) wird beim Öffnen geholt
    var dlAsk by remember { mutableStateOf<at.romeserver.nativ.feature.offline.DownloadAsk?>(null) }
    var dlOffer by remember { mutableStateOf<at.romeserver.nativ.data.OfflineOffer?>(null) }
    BackHandler(enabled = dlAsk != null) { dlAsk = null }
    androidx.compose.runtime.LaunchedEffect(dlAsk) {
        val a = dlAsk ?: return@LaunchedEffect
        dlOffer = null
        val s = graph.sessions.session.value ?: return@LaunchedEffect
        dlOffer = graph.offline.offer(s, a.id, a.seasonId)
    }
    val offAll by graph.offline.all.collectAsState()
    val offMine = remember(offAll) { graph.offline.mine(offAll) }
    androidx.compose.runtime.LaunchedEffect(Unit) { graph.offline.migrate(); graph.offline.watch(); graph.offline.sync(); graph.offline.pullServer() }
    // Benachrichtigung für den Download-Fortschritt (Android 13+ fragt einmal)
    val platformUi = at.romeserver.nativ.platform.LocalPlatformUi.current
    val notifAsk = platformUi.rememberNotificationAsk()
    BackHandler(enabled = editHome) { editHome = false }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        graph.askNotes.collect {
            if (!graph.platform.hasNotes || !graph.news.on.value.da || graph.prefs.getBoolean("notes-gefragt", false)) return@collect
            graph.prefs.edit().putBoolean("notes-gefragt", true).apply()
            // erst „Angefragt“ ausklingen lassen, dann fragt Android
            kotlinx.coroutines.delay(1_700)
            notifAsk()
        }
    }
    // Benachrichtigung oder Widget angetippt
    androidx.compose.runtime.LaunchedEffect(Unit) {
        graph.wanted.collect { r ->
            if (r == null) return@collect
            graph.wanted.value = null
            randomOpen = false; editHome = false; dlAsk = null; cardMenu = null
            if (nav.top is Route.Player) nav.back()
            openPrepared(r)
        }
    }
    var toast by remember { mutableStateOf<at.romeserver.nativ.design.Toast?>(null) }
    androidx.compose.runtime.LaunchedEffect(toast) { if (toast != null) { kotlinx.coroutines.delay(5_500); toast = null } }
    // Verbindung: eine einzige Meldung oben (ConnectionNotice), das Zeichen am Profilbild zeigt den Weg
    val connState by graph.conn.state.collectAsState()
    // während des Prüfens den letzten Weg behalten – das Zeichen soll nicht flackern
    var viaTs by remember { mutableStateOf(false) }
    (connState as? at.romeserver.nativ.data.Connection.State.Online)?.let { viaTs = it.kind == at.romeserver.nativ.data.Connection.Kind.TAILSCALE }
    if (connState is at.romeserver.nativ.data.Connection.State.Off) viaTs = false
    val netEpoch by graph.netEpoch.collectAsState()
    BackHandler(enabled = cardMenu != null) { cardMenu = null }
    androidx.compose.runtime.CompositionLocalProvider(
        at.romeserver.nativ.design.LocalPrefetch provides prefetch, at.romeserver.nativ.design.LocalWarm provides warm,
        at.romeserver.nativ.design.LocalPlayWarm provides { id: String -> graph.playWarm.warm(id) },
        at.romeserver.nativ.design.LocalCardMenu provides { m -> cardMenu = m },
        LocalToTop provides toTop,
        at.romeserver.nativ.feature.home.LocalEditHome provides { editHome = true },
        at.romeserver.nativ.feature.home.LocalSpotAuto provides spotAuto,
        at.romeserver.nativ.feature.offline.LocalOffline provides at.romeserver.nativ.feature.offline.OfflineUi(offMine) { dlAsk = it },
        at.romeserver.nativ.design.LocalToast provides { t -> toast = t },
        at.romeserver.nativ.design.LocalViaTailscale provides viaTs,
        at.romeserver.nativ.design.LocalNetEpoch provides netEpoch,
        at.romeserver.nativ.feature.requests.LocalScores provides graph.scores.map.collectAsState().value,
        at.romeserver.nativ.feature.requests.LocalSeerrWarm provides { art: String, tmdb: Int, hinter: String?, poster: String? -> graph.seerrWarm.page(art, tmdb, hinter, poster); Unit },
        at.romeserver.nativ.feature.requests.LocalSeerrMenu provides { x: at.romeserver.nativ.data.SeerrItem -> cardMenu = at.romeserver.nativ.feature.requests.seerrMenu(graph, x, openSeerr) { toast = it } },
    ) {
    // Tastenkürzel (Linux): Strg+F bzw. „/“ öffnet die Suche
    val nowScreen by androidx.compose.runtime.rememberUpdatedState(screen)
    androidx.compose.runtime.LaunchedEffect(Unit) {
        graph.shortcuts.collect { k ->
            if (nowScreen.route is Route.Player) return@collect
            when (k) { "suche" -> nav.select(Tab.SUCHE); "anfragen" -> nav.select(Tab.ANFRAGEN); "start" -> nav.select(Tab.START); "zufall" -> openRandom() }
        }
    }
    // breit (Linux): Leiste links statt unten; der Player bekommt das ganze Fenster
    val wide = Rs.layout.wide
    val railOn = wide && screen.route !is Route.Player
    Box(Modifier.fillMaxSize().nestedScroll(bar)) {
        Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = screen,
            contentKey = { "${it.tab}/${it.route.key}/${it.depth}" },
            transitionSpec = { transition(initialState, targetState, wide) },
            label = "screen",
        ) { sc ->
            // jede Seite deckt die darunter ganz ab: beim Übergang bleibt die alte Seite stehen, und Seiten ohne eigenen
            // Grund (Bibliothek, Einstellungen) ließen sonst Startseite und Spotlight durchscheinen
            // Platz für die Leiste je Seite, nicht für alle gemeinsam: öffnet oder schließt der Player, ordnet sich so nichts neu an
            Box(Modifier.fillMaxSize().background(Rs.colors.bg).padding(start = if (wide && sc.route !is Route.Player) Rs.layout.rail else 0.dp)) {
            holder.SaveableStateProvider("${sc.tab}/${sc.route.key}/${sc.depth}") {
                val open: (Route) -> Unit = openPrepared
                when (val r = sc.route) {
                    is Route.Detail -> DetailRoute(graph, r, open = open, back = { nav.back() }, home = { nav.home() })
                    is Route.Player -> platformUi.Player(graph, r, open = { open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) }, back = { nav.back() })
                    is Route.Episode -> EpisodeRoute(graph, r, open = open, replace = { nav.replace(it) }, back = { nav.back() }, home = { nav.home() })
                    is Route.Library -> LibraryRoute(graph, r, open = open, back = { nav.back() })
                    Route.Settings -> SettingsRoute(graph, home = settingsHome, open = open, back = { nav.back() }, onRights = { open(Route.Rights) }, onDevice = { open(Route.OnDevice) }, onAdmin = { open(Route.Admin) })
                    is Route.SettingsAt -> SettingsRoute(graph, open = open, back = { nav.back() }, start = r.page, onRights = { open(Route.Rights) }, onDevice = { open(Route.OnDevice) }, onAdmin = { open(Route.Admin) })
                    is Route.SeerrList -> at.romeserver.nativ.feature.requests.SeerrListRoute(graph, r, openSeerr, back = { nav.back() })
                    Route.Underway -> at.romeserver.nativ.feature.requests.WayRoute(graph, open, openSeerr, back = { nav.back() })
                    Route.Best -> at.romeserver.nativ.feature.requests.BestRoute(graph, openSeerr, back = { nav.back() })
                    Route.Genres -> at.romeserver.nativ.feature.requests.GenresRoute(graph, open, back = { nav.back() })
                    Route.Studios -> at.romeserver.nativ.feature.requests.LogosRoute(graph, "st", open, back = { nav.back() })
                    Route.Senders -> at.romeserver.nativ.feature.requests.LogosRoute(graph, "nw", open, back = { nav.back() })
                    Route.Taste -> at.romeserver.nativ.feature.requests.TasteRoute(graph, back = { nav.back() })
                    Route.Rights -> at.romeserver.nativ.feature.requests.RightsRoute(graph, back = { nav.back() })
                    is Route.EditMeta -> at.romeserver.nativ.feature.admin.MetaEditRoute(graph, r, back = { nav.back() })
                    Route.Admin -> at.romeserver.nativ.feature.admin.AdminRoute(graph, open, back = { nav.back() })
                    Route.AdminUsers -> at.romeserver.nativ.feature.admin.AdminUsersRoute(graph, open, back = { nav.back() })
                    is Route.AdminUser -> at.romeserver.nativ.feature.admin.AdminUserRoute(graph, r, back = { nav.back() })
                    Route.AdminLibraries -> at.romeserver.nativ.feature.admin.AdminLibrariesRoute(graph, back = { nav.back() })
                    Route.AdminTasks -> at.romeserver.nativ.feature.admin.AdminTasksRoute(graph, back = { nav.back() })
                    is Route.AdminLogs -> at.romeserver.nativ.feature.admin.AdminLogsRoute(graph, r, open, back = { nav.back() })
                    is Route.AdminLogFile -> at.romeserver.nativ.feature.admin.AdminLogFileRoute(graph, r, back = { nav.back() })
                    Route.AdminPlugins -> at.romeserver.nativ.feature.admin.AdminPluginsRoute(graph, open, back = { nav.back() })
                    Route.AdminIntros -> at.romeserver.nativ.feature.admin.AdminIntrosRoute(graph, open, back = { nav.back() })
                    Route.AdminServer -> at.romeserver.nativ.feature.admin.AdminServerRoute(graph, back = { nav.back() })
                    Route.AdminBackups -> at.romeserver.nativ.feature.admin.AdminBackupsRoute(graph, back = { nav.back() })
                    Route.AdminDevices -> at.romeserver.nativ.feature.admin.AdminDevicesRoute(graph, back = { nav.back() })
                    Route.OnDevice -> at.romeserver.nativ.feature.offline.DownloadsRoute(graph, open, back = { nav.back() })
                    Route.OfflineSettings -> at.romeserver.nativ.feature.offline.DownloadSettingsRoute(graph, back = { nav.back() })
                    Route.Calendar -> at.romeserver.nativ.feature.requests.CalendarRoute(graph, open, openSeerr, back = { nav.back() })
                    is Route.Person -> at.romeserver.nativ.feature.person.PersonRoute(graph, r, open, back = { nav.back() })
                    is Route.Seerr -> at.romeserver.nativ.feature.requests.SeerrRoute(graph, r, open, back = { nav.back() }, home = { nav.home() })
                    is Route.SeerrPerson -> at.romeserver.nativ.feature.person.SeerrPersonRoute(graph, r, open, back = { nav.back() })
                    is Route.SeerrCollection -> at.romeserver.nativ.feature.requests.SeerrCollectionRoute(graph, r, open, back = { nav.back() }, home = { nav.home() })
                    Route.Root -> when (sc.tab) {
                        Tab.START -> HomeRoute(graph, open, onTab = { nav.select(Tab.MERKLISTE) }, openSeerr = openSeerr)
                        Tab.MERKLISTE -> MerklisteRoute(graph, open, onRandom = openRandom)
                        Tab.ANFRAGEN -> at.romeserver.nativ.feature.requests.RequestsRoute(graph, open, openSeerr, onSearch = { nav.select(Tab.SUCHE) }, round = requestsRound)
                        Tab.SUCHE -> at.romeserver.nativ.feature.search.SearchRoute(graph, active = nav.tab == Tab.SUCHE, open, openSeerr)
                    }
                }
            }
            }
        }
        }
        if (wide) {
            val upd by graph.updater.state.collectAsState()
            val sess by graph.sessions.session.collectAsState()
            val avatar by androidx.compose.runtime.produceState<String?>(null, sess, netEpoch) {
                val s0 = sess ?: return@produceState
                repeat(4) { i ->
                    runCatching { graph.repo.userImage(s0) }.onSuccess { value = it; return@produceState }
                    kotlinx.coroutines.delay(1_500L * (i + 1))
                }
            }
            val inSettings = screen.route is Route.Settings || screen.route is Route.SettingsAt
            androidx.compose.animation.AnimatedVisibility(
                railOn, enter = androidx.compose.animation.fadeIn(tween(200)), exit = androidx.compose.animation.fadeOut(tween(150)),
            ) {
                SideRail(
                    selected = nav.tab,
                    onSelect = pick,
                    onHome = { if (nav.tab == Tab.START && nav.depth == 1) toTop.tryEmit(Tab.START); nav.home() },
                    onRandom = openRandom,
                    onSettings = { if (screen.route is Route.Settings) settingsHome++ else openPrepared(Route.Settings) },
                    settingsActive = inSettings,
                    avatarUrl = avatar,
                    userName = sess?.userName.orEmpty(),
                    offline = connState is at.romeserver.nativ.data.Connection.State.Offline,
                    update = upd is at.romeserver.nativ.update.UpdateState.Available || upd is at.romeserver.nativ.update.UpdateState.Ready,
                )
            }
        }
        // Leiste nur auf den Hauptseiten; auf Detailseiten ist sie sofort weg (ohne Bewegung – wie in der bisherigen App).
        // Zurück auf der Hauptseite kommt sie erst, wenn die Seite (bzw. das Folgen-Blatt) weg ist – sonst läge sie darüber.
        var barReady by remember { mutableStateOf(true) }
        androidx.compose.runtime.LaunchedEffect(screen.depth) {
            if (screen.depth > 1) barReady = false
            else if (!barReady) { kotlinx.coroutines.delay(260); barReady = true }
        }
        // kurz ausblenden statt von einem Bild aufs nächste zu verschwinden (das sah wie ein Blitz aus)
        androidx.compose.animation.AnimatedVisibility(
            screen.depth == 1 && !wide, Modifier.align(Alignment.BottomCenter),
            enter = androidx.compose.animation.fadeIn(tween(180)), exit = androidx.compose.animation.fadeOut(tween(140)),
        ) {
            BottomBar(
                selected = nav.tab,
                visible = bar.visible && barReady,
                onSelect = { pick(it); bar.visible = true },
            )
        }
        // Folgen-Blatt: Grund dunkelt ab (Antippen schließt), das Blatt kommt von unten (wie bisher: 360 ms hinein, 250 ms
        // hinaus); Nachbarfolgen gleiten darin seitlich (nächste von rechts)
        var lastSheet by remember { mutableStateOf<Route.Episode?>(null) }
        if (sheet != null) lastSheet = sheet
        androidx.compose.animation.AnimatedVisibility(
            sheet != null && !wide, enter = androidx.compose.animation.fadeIn(tween(300)), exit = androidx.compose.animation.fadeOut(tween(250)),
        ) {
            Box(
                Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f))
                    .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { nav.back() },
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            sheet != null,
            // Rechner: eine Seite neben der Leiste, blendet wie die anderen Seiten ein statt von unten zu kommen
            Modifier.padding(start = if (railOn) Rs.layout.rail else 0.dp),
            enter = if (wide) androidx.compose.animation.fadeIn(tween(220)) else slideInVertically(tween(360, easing = CubicBezierEasing(0.25f, 0.9f, 0.3f, 1f))) { it },
            exit = if (wide) androidx.compose.animation.fadeOut(tween(180)) else slideOutVertically(tween(250, easing = CubicBezierEasing(0.3f, 0.1f, 0.45f, 1f))) { it },
        ) {
            val r0 = lastSheet ?: return@AnimatedVisibility
            // Seite unter dem Blatt: ist es die Serie selbst, braucht die Folge keinen Weg „Zur Serie“
            val belowId = (stack.getOrNull(baseIdx) as? Route.Detail)?.id
            AnimatedContent(
                targetState = r0,
                contentKey = { it.key },
                transitionSpec = {
                    val d = targetState.dir.let { if (it == 0) 1 else it }
                    // deckend schieben statt überblenden: die neue Folge legt sich über die alte, die ein Stück zurückweicht –
                    // so ist in jedem Moment ein ganzes Blatt da und die Seite darunter (Besetzung …) scheint nicht durch
                    slideInHorizontally(tween(320, easing = RsMotion.sheet)) { w -> d * w } togetherWith
                        slideOutHorizontally(tween(320, easing = RsMotion.sheet)) { w -> -d * w / 3 }
                },
                label = "folge",
            ) { er ->
                holder.SaveableStateProvider("sheet/${er.key}") {
                    EpisodeRoute(graph, er, open = openPrepared, replace = { nav.replace(it) }, back = { nav.back() }, home = { nav.home() }, belowId = belowId)
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            randomOpen, enter = androidx.compose.animation.fadeIn(tween(300)), exit = androidx.compose.animation.fadeOut(tween(250)),
        ) {
            Box(
                Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f))
                    .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { randomOpen = false },
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            randomOpen,
            enter = slideInVertically(tween(360, easing = RsMotion.sheet)) { it },
            exit = slideOutVertically(tween(260, easing = CubicBezierEasing(0.3f, 0.1f, 0.45f, 1f))) { it },
        ) {
            at.romeserver.nativ.feature.random.RandomContent(
                random.ui,
                onPrefs = random::set, onRoll = random::roll,
                onPlay = { randomOpen = false; openPrepared(Route.Player(it.id)) },
                onDetails = { randomOpen = false; openPrepared(Route.Detail(it.id, it.title, it.posterUrl, it.backdropUrl, it.logoUrl)) },
                onClose = { randomOpen = false },
                onStage = { random.posterPx = it },
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            cardMenu != null, enter = androidx.compose.animation.fadeIn(tween(220)), exit = androidx.compose.animation.fadeOut(tween(200)),
        ) {
            Box(
                Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f))
                    .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { cardMenu = null },
            )
        }
        var lastMenu by remember { mutableStateOf<at.romeserver.nativ.design.CardMenu?>(null) }
        if (cardMenu != null) lastMenu = cardMenu
        androidx.compose.animation.AnimatedVisibility(
            cardMenu != null,
            enter = slideInVertically(tween(320, easing = RsMotion.sheet)) { it },
            exit = slideOutVertically(tween(230, easing = CubicBezierEasing(0.3f, 0.1f, 0.45f, 1f))) { it },
        ) {
            lastMenu?.let { m -> at.romeserver.nativ.design.CardMenuSheet(m) { cardMenu = null } }
        }
        // „Startseite anpassen“: eigenes Blatt über der Startseite – Reihen verschieben/ein- und ausblenden, die Seite
        // dahinter ordnet sich sofort mit um
        androidx.compose.animation.AnimatedVisibility(editHome, enter = androidx.compose.animation.fadeIn(tween(240)), exit = androidx.compose.animation.fadeOut(tween(200))) {
            Box(
                Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f))
                    .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { editHome = false },
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            editHome,
            enter = slideInVertically(tween(340, easing = RsMotion.sheet)) { it },
            exit = slideOutVertically(tween(240, easing = CubicBezierEasing(0.3f, 0.1f, 0.45f, 1f))) { it },
        ) {
            val rows by graph.homeRows.collectAsState()
            at.romeserver.nativ.feature.home.HomeEditSheet(rows, graph::setHomeRows) { editHome = false }
        }
        androidx.compose.animation.AnimatedVisibility(dlAsk != null, enter = androidx.compose.animation.fadeIn(tween(240)), exit = androidx.compose.animation.fadeOut(tween(200))) {
            Box(
                Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f))
                    .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { dlAsk = null },
            )
        }
        var lastAsk by remember { mutableStateOf<at.romeserver.nativ.feature.offline.DownloadAsk?>(null) }
        if (dlAsk != null) lastAsk = dlAsk
        androidx.compose.animation.AnimatedVisibility(
            dlAsk != null,
            enter = slideInVertically(tween(340, easing = RsMotion.sheet)) { it },
            exit = slideOutVertically(tween(240, easing = CubicBezierEasing(0.3f, 0.1f, 0.45f, 1f))) { it },
        ) {
            val a = lastAsk
            val cur = a?.takeIf { it.seasonId == null }?.let { x -> offMine.firstOrNull { it.id == x.id } }
            at.romeserver.nativ.feature.offline.DownloadSheet(
                dlOffer, cur, remember(dlAsk) { graph.offline.freeBytes() }, graph.offline.wifiOnly,
                ladder = graph.offline.ladder(),
                onStart = { spec, name ->
                    val s = graph.sessions.session.value
                    val o = dlOffer
                    notifAsk()
                    graph.prefs.edit().putBoolean("notes-gefragt", true).apply()
                    if (s != null && o != null) {
                        graph.offline.start(s, o.ids, spec, name)
                        toast = at.romeserver.nativ.design.Toast(if (o.count > 1) "${o.count} Folgen werden geladen" else "Wird heruntergeladen")
                    }
                    dlAsk = null
                },
                onDelete = { cur?.let(graph.offline::delete); dlAsk = null },
                onAll = { dlAsk = null; openPrepared(Route.OnDevice) },
            )
        }
        var lastToast by remember { mutableStateOf<at.romeserver.nativ.design.Toast?>(null) }
        if (toast != null) lastToast = toast
        androidx.compose.animation.AnimatedVisibility(
            toast != null, Modifier.align(Alignment.BottomCenter),
            enter = androidx.compose.animation.fadeIn(tween(200)) + slideInVertically(tween(260, easing = RsMotion.sheet)) { it / 2 },
            exit = androidx.compose.animation.fadeOut(tween(200)),
        ) {
            val nb = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            lastToast?.let { t ->
                at.romeserver.nativ.design.ToastBar(t, Modifier.padding(start = 12.dp, end = 12.dp, bottom = nb + (if (screen.depth == 1) BarSpace else 0.dp) + 12.dp)) {
                    toast = null; t.onAction?.invoke()
                }
            }
        }
        // auf Start zeigt der Kopf selbst „Erneut versuchen“ – dort kein zweiter Offline-Hinweis
        // Seite wird vorbereitet und es dauert (langsame Leitung): nach 250 ms ein feiner Balken ganz oben – sonst nichts
        var slow by remember { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(pending) { slow = false; if (pending) { kotlinx.coroutines.delay(250); slow = true } }
        androidx.compose.animation.AnimatedVisibility(
            pending && slow, Modifier.align(Alignment.TopCenter),
            enter = androidx.compose.animation.fadeIn(tween(150)), exit = androidx.compose.animation.fadeOut(tween(200)),
        ) {
            val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "lädt")
            val x by t.animateFloat(-0.35f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(900, easing = RsMotion.standard)), label = "x")
            val accent = Rs.colors.accentText
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(2.dp)) {
                drawRect(accent, topLeft = androidx.compose.ui.geometry.Offset(size.width * x, 0f), size = androidx.compose.ui.geometry.Size(size.width * 0.35f, size.height))
            }
        }
        if (nav.top !is Route.Player) ConnectionNotice(graph, Modifier.align(Alignment.TopCenter), homeShown = (screen.depth == 1 && nav.tab == Tab.START && sheet == null) || nav.top is Route.OnDevice || (nav.top as? Route.SettingsAt)?.page == at.romeserver.nativ.feature.settings.SettingsPage.DEVICE)
        // nach einem Update einmal kurz: „Aktualisiert auf 2.0.x“
        val upd by graph.updater.state.collectAsStateWithLifecycle()
        val done = upd as? at.romeserver.nativ.update.UpdateState.Updated
        // nach dem Update einmal die Übersicht der Neuerungen, sobald die Startseite steht – statt des kleinen Hinweises
        val news by graph.whatsNew.collectAsState()
        androidx.compose.runtime.SideEffect { bar.held = news }
        val newsDue = remember { graph.prefs.getString("neu-gesehen", null) != at.romeserver.nativ.update.WhatsNew.ID }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            if (!newsDue) return@LaunchedEffect
            kotlinx.coroutines.delay(1_200)
            // aus einer Benachrichtigung gleich in einen Film: erst danach
            androidx.compose.runtime.snapshotFlow { nav.top is Route.Player }.first { !it }
            graph.whatsNew.value = true
        }
        var newsWait by remember { mutableStateOf(newsDue) }
        val closeNews = { newsWait = false; graph.whatsNew.value = false; graph.prefs.edit().putString("neu-gesehen", at.romeserver.nativ.update.WhatsNew.ID).apply() }
        androidx.compose.runtime.LaunchedEffect(done) { if (done != null) { kotlinx.coroutines.delay(3_500); graph.updater.dismissUpdated() } }
        if (nav.top !is Route.Player) ConnectionPill(done?.takeIf { !newsDue }?.let { "Aktualisiert auf ${it.version}" }, 1, Modifier.align(Alignment.TopCenter))
        // neue Version: einmal je Start und Version gleich beim Öffnen melden (abschaltbar unter App & Updates)
        val notifyOn by graph.updater.notify.collectAsStateWithLifecycle()
        var promptFor by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
        var promptClosed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        val avail = upd as? at.romeserver.nativ.update.UpdateState.Available
        androidx.compose.runtime.LaunchedEffect(avail?.rel?.version, notifyOn) {
            if (avail != null && notifyOn && promptFor != avail.rel.version) { promptFor = avail.rel.version; promptClosed = false }
        }
        BackHandler(enabled = promptFor != null && !promptClosed && avail != null) { promptClosed = true }
        val busy = upd is at.romeserver.nativ.update.UpdateState.Available || upd is at.romeserver.nativ.update.UpdateState.Downloading ||
            upd is at.romeserver.nativ.update.UpdateState.Ready || upd is at.romeserver.nativ.update.UpdateState.Installing || upd is at.romeserver.nativ.update.UpdateState.Failed
        androidx.compose.animation.AnimatedVisibility(
            promptFor != null && !promptClosed && busy && nav.top !is Route.Player,
            enter = androidx.compose.animation.fadeIn(tween(220)), exit = androidx.compose.animation.fadeOut(tween(180)),
        ) {
            at.romeserver.nativ.update.UpdatePromptContent(upd, onStart = graph.updater::start, onCancel = graph.updater::cancel, onClose = { promptClosed = true })
        }
        androidx.compose.animation.AnimatedVisibility(news, enter = androidx.compose.animation.fadeIn(tween(240)), exit = androidx.compose.animation.fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f)))
        }
        androidx.compose.animation.AnimatedVisibility(
            news,
            enter = if (Rs.layout.wide) androidx.compose.animation.fadeIn(tween(240)) + scaleIn(tween(300, easing = RsMotion.enter), initialScale = 0.96f) else slideInVertically(tween(380, easing = RsMotion.sheet)) { it },
            exit = if (Rs.layout.wide) androidx.compose.animation.fadeOut(tween(180)) else slideOutVertically(tween(240, easing = CubicBezierEasing(0.3f, 0.1f, 0.45f, 1f))) { it },
        ) {
            // erst hier drin: der zuletzt angemeldete gewinnt, sonst ginge „Zurück“ an die Seite dahinter
            BackHandler(enabled = news) { closeNews() }
            at.romeserver.nativ.update.WhatsNewContent(graph.platform.isDesktop, onClose = closeNews)
        }
        // „Was gefällt dir?“ ist Pflicht, sonst gibt es keine eigenen Empfehlungen – gefragt wird einmal je Konto, nach der Übersicht
        val tasteDue = rememberTasteDue(graph)
        var tasteOn by remember { mutableStateOf(false) }
        // läuft gerade ein Film, wartet die Frage; steht sie einmal da, bleibt sie, bis ausgewählt ist
        androidx.compose.runtime.LaunchedEffect(tasteDue, newsWait, news, nav.top is Route.Player) { tasteOn = tasteDue && (tasteOn || !newsWait && !news && nav.top !is Route.Player) }
        androidx.compose.animation.AnimatedVisibility(tasteOn, enter = androidx.compose.animation.fadeIn(tween(280)), exit = androidx.compose.animation.fadeOut(tween(260))) {
            BackHandler(enabled = tasteOn) {}
            Box(Modifier.fillMaxSize().background(Rs.colors.bg).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
                at.romeserver.nativ.feature.requests.TasteGate(graph) { tasteOn = false }
            }
        }
    }
    }
}

/**
 * Verbindungsmeldung oben – nur, wenn es wirklich etwas zu sagen gibt: der Server ist länger weg, oder er ist nach so einer
 * Meldung wieder da. Wechsel Heimnetz ↔ Tailscale, Profilwechsel, kurze Aussetzer und alles, was im Hintergrund passiert,
 * bleiben still (den Weg zeigt das Zeichen am Profilbild). Auf der Startseite zeigt die Seite „offline“ selbst, und bei den
 * Downloads auf dem Gerät ist es egal.
 */
@Composable
private fun ConnectionNotice(graph: AppGraph, modifier: Modifier, homeShown: Boolean = false) {
    var note by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val session by graph.sessions.session.collectAsState()
    androidx.compose.runtime.LaunchedEffect(owner, session?.server, session?.userId) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            note = null
            // je Sitzung im Vordergrund neu: was in der Hosentasche passiert ist, interessiert beim Öffnen niemanden
            var told = false
            kotlinx.coroutines.flow.combine(graph.conn.state, graph.conn.net, graph.serverDown) { s, net, down ->
                val off = !net || s is at.romeserver.nativ.data.Connection.State.Offline || (s is at.romeserver.nativ.data.Connection.State.Off && down)
                if (!off) null else if (!net) "Kein Netz" else "Server nicht erreichbar"
            }.distinctUntilChanged().collectLatest { why ->
                if (why != null) {
                    if (!told) kotlinx.coroutines.delay(2_500)
                    told = true
                    note = why to 3
                    // einmal sagen genügt – danach zeigt es die rote Wolke am Profilbild, statt dauerhaft über dem Titel zu liegen
                    kotlinx.coroutines.delay(4_000)
                    note = null
                } else {
                    if (told) {
                        told = false
                        // steht die Verbindung auch einen Moment später noch? sonst flackert „weg/da/weg“
                        kotlinx.coroutines.delay(500)
                        note = "Wieder verbunden" to 1
                        kotlinx.coroutines.delay(2_400)
                    }
                    note = null
                }
            }
        }
    }
    val n = note?.takeUnless { homeShown && it.second == 3 }
    ConnectionPill(n?.first, n?.second ?: 0, modifier)
}

/**
 * Die Meldung selbst (zustandslos): kleine dunkle Kapsel wie die Hinweise des Systems – dasselbe Zeichen wie am Profilbild
 * (WLAN grün, Tailscale-Punkte blau, Wolke rot) und ein Wort. Blendet sanft ein und aus.
 */
@Composable
fun ConnectionPill(text: String?, kind: Int, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(text ?: "") }
    var shownKind by remember { mutableStateOf(kind) }
    if (text != null) { shown = text; shownKind = kind }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(50)
    androidx.compose.animation.AnimatedVisibility(
        text != null, modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 6.dp),
        // ruhig: blendet ein und sinkt dabei ein paar Pixel, statt hineinzuspringen
        enter = fadeIn(tween(360, easing = RsMotion.standard)) + slideInVertically(tween(420, easing = RsMotion.standard)) { -it / 3 },
        exit = fadeOut(tween(300, easing = RsMotion.standard)) + slideOutVertically(tween(360, easing = RsMotion.standard)) { -it / 4 },
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.shadow(6.dp, shape, ambientColor = androidx.compose.ui.graphics.Color.Black, spotColor = androidx.compose.ui.graphics.Color.Black)
                .clip(shape).background(androidx.compose.ui.graphics.Color(0xF21C1C1F))
                .border(0.5.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f), shape)
                .padding(start = 13.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(shownKind, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "zeichen") { k ->
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                    when (k) {
                        1 -> androidx.compose.material.Icon(androidx.compose.material.icons.Icons.Rounded.Wifi, null, tint = Status.good, modifier = Modifier.size(18.dp))
                        2 -> at.romeserver.nativ.design.TailscaleMark(Status.info, Modifier.size(14.dp))
                        else -> androidx.compose.material.Icon(androidx.compose.material.icons.Icons.Rounded.CloudOff, null, tint = Status.bad, modifier = Modifier.size(18.dp))
                    }
                }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
            AnimatedContent(
                shown,
                transitionSpec = { fadeIn(tween(200, delayMillis = 60)) togetherWith fadeOut(tween(120)) using androidx.compose.animation.SizeTransform(clip = false) },
                label = "text",
            ) { t -> at.romeserver.nativ.design.RsText(t, Rs.type.cardTitle.copy(fontSize = 14.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), androidx.compose.ui.graphics.Color.White) }
        }
    }
}


/**
 * Übergänge: Bereich wechseln = kurzes Überblenden. Detailseite öffnen = sie blendet ein und kommt dabei ganz leicht näher,
 * die alte Seite tritt zurück. Zurück = umgekehrt.
 */
private fun androidx.compose.animation.AnimatedContentTransitionScope<Screen>.transition(from: Screen, to: Screen, wide: Boolean): ContentTransform = when {
    // Rechner: der Player blendet nur (er füllt das ganze Fenster, Schrumpfen zeigte die Ränder)
    wide && to.route is Route.Player -> fadeIn(tween(180)) togetherWith ExitTransition.KeepUntilTransitionsFinished
    wide && from.route is Route.Player -> EnterTransition.None togetherWith fadeOut(tween(220))
    from.tab != to.tab -> fadeIn(tween(RsMotion.FAST, easing = RsMotion.enter)) togetherWith fadeOut(tween(90))
    // Nachbarfolge (Wischen oder Tipp in der Reihe): nächste kommt von rechts, vorige von links
    from.route is Route.Episode && to.route is Route.Episode && from.depth == to.depth -> {
        val d = (to.route as Route.Episode).dir.let { if (it == 0) 1 else it }
        (slideInHorizontally(tween(320, easing = RsMotion.sheet)) { w -> d * w } + fadeIn(tween(200))) togetherWith
            (slideOutHorizontally(tween(320, easing = RsMotion.sheet)) { w -> -d * w / 3 } + fadeOut(tween(260)))
    }
    // Folgenseite kommt als Blatt von unten (wie bisher: 360 ms, die Seite darunter dunkelt ab)
    to.route is Route.Episode && to.depth > from.depth ->
        slideInVertically(tween(360, easing = CubicBezierEasing(0.25f, 0.9f, 0.3f, 1f))) { it } togetherWith
            fadeOut(tween(360), targetAlpha = 0.5f)
    // zurück: die Folge klappt nach unten weg (250 ms), darunter hellt die Seite wieder auf
    from.route is Route.Episode && to.depth < from.depth ->
        fadeIn(tween(250), initialAlpha = 0.5f) togetherWith
            slideOutVertically(tween(250, easing = CubicBezierEasing(0.3f, 0.1f, 0.45f, 1f))) { it }
    // derselbe Titel in Bibliothek und Seerr: Bild, Poster und Schriftzug bleiben stehen, nur die Angaben wechseln – mit dem
    // üblichen Heranzoomen lägen beide Köpfe kurz verschoben übereinander
    from.route is Route.Detail && to.route is Route.Seerr || from.route is Route.Seerr && to.route is Route.Detail ->
        if (to.depth > from.depth) fadeIn(tween(260, easing = RsMotion.standard)) togetherWith ExitTransition.KeepUntilTransitionsFinished
        else EnterTransition.None togetherWith fadeOut(tween(220, easing = RsMotion.standard))
    // Die untere Seite bleibt dabei voll sichtbar stehen: blenden beide gleichzeitig, scheint für einen Moment der
    // dunkle Grund durch – das wirkte wie ein kurzes Aufblitzen.
    to.depth > from.depth -> (fadeIn(tween(240, easing = RsMotion.enter)) + scaleIn(tween(300, easing = RsMotion.enter), initialScale = 0.96f)) togetherWith
        ExitTransition.KeepUntilTransitionsFinished
    else -> EnterTransition.None togetherWith
        (fadeOut(tween(200, easing = RsMotion.exit)) + scaleOut(tween(220, easing = RsMotion.exit), targetScale = 0.96f))
}.apply { targetContentZIndex = to.depth.toFloat() }

@Composable
private fun ComingSoon(t: Tab) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 16.dp, vertical = 12.dp)) {
        RsText(t.label, Rs.type.pageTitle, Rs.colors.text)
        RsText("Noch nicht verfügbar.", Rs.type.body, Rs.colors.textDim, Modifier.padding(top = 8.dp))
    }
}
