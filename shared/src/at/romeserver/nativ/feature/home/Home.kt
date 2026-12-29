package at.romeserver.nativ.feature.home

import at.romeserver.nativ.design.wheel
import kotlinx.coroutines.isActive
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.CardStyle
import at.romeserver.nativ.data.HomeSection
import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.data.SpotItem
import at.romeserver.nativ.design.AvatarCircle
import at.romeserver.nativ.design.HeaderCircle
import at.romeserver.nativ.design.MediaRow
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.SkeletonRow
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.ui.BarSpace
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.material.icons.rounded.Check

data class HomeState(
    val spotlight: List<SpotItem> = emptyList(),
    val sections: List<HomeSection> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    /** Server nicht erreichbar (Prüfung von Heimnetz/Tailscale) – Kopf zeigt „Erneut versuchen“, Profilbild die rote Wolke */
    val offline: Boolean = false,
    /** gerade wird geprüft */
    val checking: Boolean = false,
    /** zwei Wege eingerichtet (Text: „weder im Heimnetz noch über Tailscale“) */
    val twoWays: Boolean = false,
    /** das Gerät selbst hat kein Netz */
    val noNet: Boolean = false,
    /** heruntergeladen (offline abspielbar) – das Offline-Bild bietet sie an */
    val downloads: Int = 0,
    /** neue App-Version verfügbar → Punkt am Profilbild */
    val update: Boolean = false,
)

class HomeViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state
    private var loadedAt = 0L
    private var liveAt = 0L

    /** Startseite vom letzten Mal: am Rechner steht sie beim Öffnen sofort da, am Handy springt sie ein, wenn man offline öffnet */
    private val cache = at.romeserver.nativ.data.HomeCache(graph.platform)
    private val instant = graph.platform.isDesktop

    init {
        if (instant) last()?.let { _state.value = it }
        load()
        // während der Player läuft, die Reihen schon im Hintergrund umstellen – beim Zurückkommen steht alles an seinem
        // Platz (sonst wanderte die Folge erst dann sichtbar von „Als Nächstes“ nach „Weiter ansehen“)
        viewModelScope.launch { graph.playChanged.collect { t -> if (t > 0) { liveAt = 0; refresh() } } }
        // Bild oder Titel bearbeitet: sofort in den Karten tauschen, dann still nachladen (Zufallsreihen und Spotlight bleiben stehen)
        viewModelScope.launch {
            graph.metaChanged.collect { m ->
                val st = _state.value
                _state.value = st.copy(
                    spotlight = st.spotlight.map { it.copy(backdropUrl = m.url(it.backdropUrl), logoUrl = m.url(it.logoUrl)) },
                    sections = st.sections.map { sec -> sec.copy(cards = sec.cards.map(m::card)) },
                )
                load(keep = true)
            }
        }
    }

    private fun rows(): List<String> = graph.homeRows.value

    /** Startseite vom letzten Mal (null = noch nie geladen) */
    private fun last(): HomeState? {
        val old = graph.sessions.session.value?.let(cache::read) ?: return null
        val by = old.sections.associateBy { it.key }
        return HomeState(spotlight = old.spotlight, sections = rows().mapNotNull { by[it] }, loading = false).takeIf { it.sections.isNotEmpty() }
    }

    /** aus „Weiter ansehen“ entfernt – dann gehört es auch nicht ins Spotlight */
    private fun gone(c: at.romeserver.nativ.data.MediaCard) = graph.hide.hidden(graph.hide.state.value, "resume", c)

    /** Quellen des Spotlights, wenn „Weiter ansehen“ darin mitlaufen soll (sonst leer) */
    private fun liveFrom(): List<String> = graph.look.look.value.let { if (it.live) it.spotFrom else emptyList() }

    private fun mark(c: at.romeserver.nativ.data.MediaCard) = c.id to c.pk
    /** zuletzt gesehener Stand von „Weiter ansehen“ (Titel und Stelle) */
    private var sig: List<Pair<String, Long?>>? = null

    /**
     * Läuft auf einem anderen Gerät etwas? Eine kleine Abfrage; hat sich nur die Stelle verschoben, wandert der Balken, kam etwas dazu
     * oder ist fertig, holen auch „Als Nächstes“ und das Spotlight nach.
     */
    suspend fun live() {
        if (!graph.look.look.value.live || loadedAt == 0L || _state.value.error != null || loadJob?.isActive == true) return
        val s = graph.sessions.session.value ?: return
        val cards = runCatching { graph.repo.resumeCards(s) }.getOrNull() ?: return
        val now = cards.map(::mark); val old = sig
        if (now == old) return
        sig = now
        // Vorbereitetes kennt noch die alte Stelle – „Fortsetzen“ begänne sonst am falschen Punkt
        (now - old.orEmpty().toSet()).forEach { (id, _) -> graph.playWarm.forget(id); graph.preload.forget(id) }
        if (old != null && old.map { it.first } == now.map { it.first }) {
            _state.value = _state.value.let { st -> st.copy(sections = st.sections.map { if (it.key == "resume") it.copy(cards = cards) else it }) }
            spots(s)
        } else { liveAt = 0; refresh() }
    }

    /** Angefangenes im Spotlight auf den neuen Stand bringen; der Rest bleibt stehen */
    private suspend fun spots(s: at.romeserver.nativ.data.Session) {
        val from = liveFrom()
        if ("resume" !in from || _state.value.spotlight.isEmpty()) return
        val fresh = runCatching { graph.repo.resumeSpots(s, ::gone) }.getOrNull() ?: return
        val n = at.romeserver.nativ.data.Spots.weave(_state.value.spotlight, fresh, from)
        if (n != _state.value.spotlight) _state.value = _state.value.copy(spotlight = n)
    }

    /**
     * Reihen geändert (Blatt „Startseite anpassen“): vorhandene Reihen sofort umordnen bzw. weglassen – nichts lädt neu,
     * nichts springt; neu eingeschaltete still nachholen und an ihrem Platz einsetzen.
     */
    fun applyRows() {
        val keys = rows()
        val cur = _state.value.sections
        if (cur.isEmpty()) return
        val have = cur.associateBy { it.key }
        val now = keys.mapNotNull { have[it] }
        if (now != cur) _state.value = _state.value.copy(sections = now)
        val missing = keys.filter { it !in have }
        val s = graph.sessions.session.value ?: return
        if (missing.isEmpty()) return
        viewModelScope.launch {
            runCatching { graph.repo.home(s, missing, graph.prefs, withSpotlight = false) }.onSuccess { fresh ->
                val by = _state.value.sections.associateBy { it.key } + fresh.sections.associateBy { it.key }
                _state.value = _state.value.copy(sections = rows().mapNotNull { by[it] })
            }
        }
    }

    /** andere Quellen fürs Spotlight gewählt: nur das Spotlight neu holen */
    fun newSpotlight() {
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            runCatching { graph.repo.home(s, emptyList(), graph.prefs, spotFrom = graph.look.look.value.spotFrom, hidden = ::gone) }
                .onSuccess { if (it.spotlight.isNotEmpty()) _state.value = _state.value.copy(spotlight = it.spotlight) }
        }
    }

    private var loadJob: kotlinx.coroutines.Job? = null

    /**
     * Startseite laden. Offline geht es schnell: ohne Netz am Gerät sofort, sonst fragt eine kurze Prüfung (2,5 s) nebenher,
     * ob der Server überhaupt antwortet – die Startseite wartet so nicht auf lange Zeitüberschreitungen. Während eines erneuten
     * Versuchs bleibt das Offline-Bild stehen (kein Gerüst, nichts springt); klappt es, stehen die Reihen da.
     * [keep]: Spotlight und Zufallsreihen nicht neu würfeln.
     */
    fun load(keep: Boolean = false): kotlinx.coroutines.Job {
        val s = graph.sessions.session.value ?: return kotlinx.coroutines.Job()
        loadJob?.cancel()
        return viewModelScope.launch {
            val st = _state.value
            _state.value = st.copy(loading = st.sections.isEmpty() && st.error == null)
            if (!graph.conn.net.value) { fail("Kein Netz"); return@launch }
            val quick = launch {
                val base = graph.conn.current() ?: s.server
                val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.conn.probe(base, 2_500).ok || graph.conn.probe(graph.conn.current() ?: s.server, 4_000).ok }
                if (!ok && _state.value.sections.isEmpty()) fail("Server nicht erreichbar")
            }
            // steht schon etwas da (vom letzten Mal), wird es nur still erneuert; sonst erscheinen die Reihen nach und nach
            val first = _state.value.sections.isEmpty()
            val part: ((at.romeserver.nativ.data.HomeData) -> Unit)? =
                if (instant && first) { d -> _state.value = _state.value.copy(spotlight = d.spotlight, sections = d.sections, loading = false, error = null) } else null
            runCatching { graph.repo.home(s, rows(), graph.prefs, spotFrom = graph.look.look.value.spotFrom, hidden = ::gone, onPart = part) }
                .onSuccess {
                    quick.cancel()
                    val again = loadedAt > 0
                    loadedAt = System.currentTimeMillis(); liveAt = loadedAt
                    // gemerkt wird immer das Frische (das nächste Öffnen zeigt so neue Zufallsreihen); gezeigt nur, was nicht springt
                    graph.scope.launch { cache.write(s, it) }
                    val show = if ((keep && !first) || (!first && !again)) at.romeserver.nativ.data.HomeCache.merge(at.romeserver.nativ.data.HomeData(_state.value.spotlight, _state.value.sections), it, liveFrom()) else it
                    sig = it.sections.firstOrNull { x -> x.key == "resume" }?.cards?.map(::mark)
                    _state.value = HomeState(spotlight = show.spotlight, sections = show.sections, loading = false)
                    graph.serverDown.value = false
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    quick.cancel()
                    // abgelöst (Profilwechsel, neuer Versuch): der Abbruch kommt manchmal als Netzfehler an – keine Meldung wert
                    if (!coroutineContext.isActive) return@launch
                    fail(it.message ?: "Server nicht erreichbar")
                }
        }.also { loadJob = it }
    }

    private fun fail(why: String) {
        // nichts da: lieber die Startseite vom letzten Mal als ein leeres Bild
        val st = if (_state.value.sections.isEmpty()) last() ?: _state.value else _state.value
        _state.value = st.copy(loading = false, error = why)
        graph.serverDown.value = true
    }

    /**
     * Zurück auf Start (z. B. aus dem Player): nur die Reihen, die sich laufend ändern (Weiter ansehen, Als Nächstes, Merkliste),
     * still nachholen und an ihrem Platz austauschen – Spotlight und die übrigen Reihen bleiben stehen (kein Springen, wenig Last).
     * Nach langer Pause (über eine Stunde) oder geänderter Reihen-Auswahl alles neu.
     */
    fun refresh() {
        val now = System.currentTimeMillis()
        // stand die Startseite im Fehler (offline), beim Zurückkommen neu versuchen
        if (_state.value.error != null && loadJob?.isActive != true) { load(); return }
        if (loadedAt == 0L) return
        val keys = rows()
        val shown = _state.value.sections.map { it.key }
        if (now - loadedAt > 3_600_000L || shown.any { it !in keys }) { load(); return }
        if (now - liveAt < 1_500) return
        val s = graph.sessions.session.value ?: return
        val live = keys.filter { it in setOf("resume", "nextup", "watchlist") }
        liveAt = now
        if (keys.any { k -> k !in live && k !in shown && k !in setOf("imdb", "genres") }) { load(); return }
        viewModelScope.launch { spots(s) }
        if (live.isEmpty()) return
        viewModelScope.launch {
            runCatching { graph.repo.home(s, live, graph.prefs, withSpotlight = false) }.onSuccess { fresh ->
                val by = fresh.sections.associateBy { it.key }
                val cur = _state.value.sections
                val merged = keys.mapNotNull { k -> if (k in live) by[k] else cur.firstOrNull { it.key == k } }
                if (merged != cur) _state.value = _state.value.copy(sections = merged)
                by["resume"]?.let { sig = it.cards.map(::mark) }
            }
        }
    }
}

/** öffnet das Blatt „Startseite anpassen“ (Root stellt es bereit) */
val LocalEditHome = androidx.compose.runtime.compositionLocalOf<() -> Unit> { {} }

@Composable
fun HomeRoute(graph: AppGraph, open: (Route) -> Unit, onTab: (String) -> Unit = {}, onRandom: (() -> Unit)? = null, openSeerr: (at.romeserver.nativ.feature.requests.SeerrRef) -> Unit = {}) {
    val vm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(graph) } })
    val raw by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh(); graph.settingsSync.pull(force = false) }
    val lookNow by graph.look.look.collectAsStateWithLifecycle()
    // solange die Startseite zu sehen ist: alle 20 s nachsehen, ob am anderen Gerät weitergeschaut wurde; aus dem Hintergrund zurück sofort
    val shownBy = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(shownBy, lookNow.live) {
        if (lookNow.live) shownBy.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            vm.refresh(); graph.hide.pull(); graph.nope.pull()
            var k = 0
            while (true) {
                kotlinx.coroutines.delay(20_000)
                vm.live()
                if (++k % 3 == 0) graph.hide.pull()
                graph.settingsSync.pull(force = false)
            }
        }
    }
    var spotSeen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(lookNow.spotFrom.joinToString()) }
    LaunchedEffect(lookNow.spotFrom) { val n = lookNow.spotFrom.joinToString(); if (n != spotSeen) { spotSeen = n; vm.newSpotlight() } }
    val rowsNow by graph.homeRows.collectAsStateWithLifecycle()
    var rowsSeen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(rowsNow) }
    LaunchedEffect(rowsNow) { if (rowsNow != rowsSeen) { rowsSeen = rowsNow; vm.applyRows() } }
    val cs by graph.conn.state.collectAsStateWithLifecycle()
    val net by graph.conn.net.collectAsStateWithLifecycle()
    var tapped by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val offline = !net || cs is at.romeserver.nativ.data.Connection.State.Offline || (raw.error != null && raw.sections.isEmpty() && !raw.loading)
    // richtig offline (ein Wechsel Heimnetz ↔ Tailscale oder WLAN → mobil dauert nur kurz): danach lädt die Startseite neu
    val hardOff = !net || cs is at.romeserver.nativ.data.Connection.State.Offline
    var wasOff by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(hardOff) {
        if (hardOff) { kotlinx.coroutines.delay(1_200); wasOff = true }
    }
    val upd by graph.updater.state.collectAsStateWithLifecycle()
    val offN = at.romeserver.nativ.feature.offline.LocalOffline.current.mine.count { it.done }
    val st = raw.copy(
        update = upd is at.romeserver.nativ.update.UpdateState.Available || upd is at.romeserver.nativ.update.UpdateState.Ready,
        offline = offline,
        checking = tapped || (offline && cs is at.romeserver.nativ.data.Connection.State.Probing),
        twoWays = graph.conn.local != null && graph.conn.tailscale != null,
        noNet = !net,
        downloads = offN,
    )
    // wieder erreichbar (Netz zurück, Server antwortet) → still neu laden (Fortschritt, Neues); stand die Startseite leer, lädt sie ganz
    val back = net && cs !is at.romeserver.nativ.data.Connection.State.Offline && cs !is at.romeserver.nativ.data.Connection.State.Probing
    LaunchedEffect(back) {
        if (!back) return@LaunchedEffect
        val off = wasOff
        wasOff = false
        if ((raw.error != null || off) && !tapped) vm.load()
    }
    // Splash: wartet auf die erste fertige Startseite (oder ihr Offline-Bild)
    LaunchedEffect(raw.loading) { if (!raw.loading) graph.homeReady.value = true }
    // Erneut versuchen: erst den Weg prüfen (Heimnetz/Tailscale) und abwarten, dann laden – klappt es, stehen die Reihen da
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val retry: () -> Unit = {
        if (!tapped) scope.launch {
            tapped = true
            val t0 = System.currentTimeMillis()
            graph.conn.checkNow()
            vm.load().join()
            // der Hinweis „Wird geprüft …“ soll lesbar sein, nicht nur aufblitzen
            (700 - (System.currentTimeMillis() - t0)).takeIf { it > 0 }?.let { kotlinx.coroutines.delay(it) }
            tapped = false
        }
    }
    val session = graph.sessions.session.value
    // erneut versuchen, sobald die Verbindung wieder da ist (netEpoch) – nicht nur einmal beim Öffnen
    val epoch by graph.netEpoch.collectAsStateWithLifecycle()
    val avatar by produceState<String?>(null, session, epoch, back) {
        val s0 = session ?: return@produceState
        repeat(4) { i ->
            runCatching { graph.repo.userImage(s0) }.onSuccess { value = it; return@produceState }
            kotlinx.coroutines.delay(1_500L * (i + 1))
        }
    }
    // „Bald da“ und „Demnächst“ (Soon.kt); ist ein Download fertig, steht er gleich in der Bibliothek
    val soon = rememberHomeSoon(graph) { vm.load(keep = true) }
    // aus „Weiter ansehen“/„Als Nächstes“ Ausgeblendetes weglassen (leere Reihe → ganz weg)
    val hidden by graph.hide.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.hide.pull(); graph.nope.pull() }
    val shown = androidx.compose.runtime.remember(st, hidden) {
        st.copy(sections = st.sections.map { sec ->
            if (sec.key == "resume" || sec.key == "nextup") sec.copy(cards = sec.cards.filterNot { graph.hide.hidden(hidden, sec.key, it) }) else sec
        }.filter { it.cards.isNotEmpty() || (it.key != "resume" && it.key != "nextup") },
            spotlight = st.spotlight.filterNot { x -> x.from == "resume" && graph.hide.hidden(hidden, "resume", at.romeserver.nativ.data.MediaCard(x.play ?: x.id, x.title, pk = x.pk)) })
    }
    val menu = at.romeserver.nativ.design.LocalCardMenu.current
    val toast = at.romeserver.nativ.design.LocalToast.current
    HomeContent(
        shown, session?.userName.orEmpty(),
        // Folgen (Weiterschauen, Nächste Folgen) öffnen die eigene Folgenseite – als Blatt von unten wie bisher
        onCard = {
            if (it.kind == at.romeserver.nativ.data.Kind.EPISODE) open(Route.Episode(it.id, it.subtitle?.substringAfter(" · ", "").orEmpty(), it.imageUrl, seriesHint = it.seriesId))
            else open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl))
        },
        // langes Drücken: Zur Serie · Aus der Reihe entfernen (mit Rückgängig)
        onLong = { key, card ->
            val name = if (key == "resume") "Weiter ansehen" else "Als Nächstes"
            menu(at.romeserver.nativ.design.CardMenu(card.title, card.subtitle, card.imageUrl, buildList {
                // „Von vorne“ steht hier statt hinter ⋮ auf der Seite (dort war der Knopf „Fortsetzen“ sonst abgeschnitten)
                if (card.progress != null) add(at.romeserver.nativ.design.MenuAction("Von vorne abspielen", Icons.Rounded.Replay) { open(Route.Player(card.id, fromStart = true)) })
                card.seriesId?.let { sid -> add(at.romeserver.nativ.design.MenuAction("Zur Serie", Icons.Rounded.Tv) { open(Route.Detail(sid, card.title, null, null)) }) }
                // Gesehen nur für Folgen und Filme – eine ganze Serie markiert man bewusst auf ihrer Seite
                if (card.kind == at.romeserver.nativ.data.Kind.EPISODE || card.kind == at.romeserver.nativ.data.Kind.MOVIE) {
                    fun mark(v: Boolean) {
                        val s = graph.sessions.session.value ?: return
                        scope.launch {
                            val ok = runCatching { graph.repo.setPlayed(s, card.id, v) }.isSuccess
                            graph.preload.forget(card.id); graph.playWarm.forget(card.id)
                            if (ok) vm.load()
                            toast(at.romeserver.nativ.design.Toast(if (!ok) "Konnte nicht gespeichert werden" else if (v) "Als gesehen markiert" else "Als ungesehen markiert"))
                        }
                    }
                    addAll(at.romeserver.nativ.design.seenActions(card.played, card.progress != null, ::mark))
                }
                if (key == "resume" || key == "nextup") add(at.romeserver.nativ.design.MenuAction("Aus „$name“ entfernen", Icons.Rounded.RemoveCircleOutline, danger = true) {
                    graph.hide.hide(key, card)
                    toast(at.romeserver.nativ.design.Toast("Aus „$name“ entfernt", "Rückgängig") { graph.hide.unhide(key, card.id) })
                })
            }))
        },
        onSpot = { open(Route.Detail(it.id, it.title, null, it.backdropUrl, it.logoUrl)) },
        onRetry = retry,
        onLogout = { open(Route.Settings) },
        onSpotPlay = { open(Route.Player(it.play ?: it.id)) },
        avatarUrl = avatar,
        onPlay = { open(Route.Player(it.id)) },
        onLibrary = { open(Route.Library(it.id, it.title)) },
        onMore = { k -> onTab(k) },
        // eigenes Blatt über der Startseite (Root) statt Sprung in die Einstellungen
        onEdit = LocalEditHome.current,
        onConnection = { open(Route.SettingsAt(at.romeserver.nativ.feature.settings.SettingsPage.CONN)) },
        onDownloads = { open(Route.OnDevice) },
        onRandom = onRandom,
        soon = soon,
        onLoading = { w -> w.tmdb?.let { openSeerr(at.romeserver.nativ.feature.requests.SeerrRef(w.art, it, w.title, w.poster, w.hinter, "laedt")) } ?: open(Route.Underway) },
        onComing = { x ->
            val sid = x.seriesId; val t = x.tmdb
            if (sid != null) open(Route.Detail(sid, x.title, x.poster, null))
            else if (t != null) openSeerr(at.romeserver.nativ.feature.requests.SeerrRef(x.art, t, x.title, x.poster, x.hinter, x.status))
            else open(Route.Underway)
        },
        onCalendar = { open(Route.Calendar) },
    )
}

@Composable
fun HomeContent(
    st: HomeState,
    userName: String,
    onCard: (MediaCard) -> Unit,
    onSpot: (SpotItem) -> Unit,
    onRetry: () -> Unit,
    onLogout: () -> Unit,
    onSpotPlay: (SpotItem) -> Unit = onSpot,
    avatarUrl: String? = null,
    onPlay: (MediaCard) -> Unit = onCard,
    onLibrary: (MediaCard) -> Unit = onCard,
    onMore: (String) -> Unit = {},
    onEdit: () -> Unit = {},
    /** Würfel im Kopf (Zufall); null = keiner */
    onRandom: (() -> Unit)? = null,
    /** „Bald da“ (lädt gerade) steht über „Kürzlich hinzugefügt“, „Demnächst“ (erscheint erst) darunter */
    soon: HomeSoon = HomeSoon(),
    onLoading: (at.romeserver.nativ.feature.requests.WayItem) -> Unit = {},
    onComing: (Coming) -> Unit = {},
    onCalendar: () -> Unit = {},
    today: java.time.LocalDate = java.time.LocalDate.now(),
    /** langes Drücken auf eine Querkarte: (Reihe, Karte) */
    onLong: (String, MediaCard) -> Unit = { _, _ -> },
    onConnection: () -> Unit = onEdit,
    onDownloads: () -> Unit = {},
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = at.romeserver.nativ.design.pageListState()
    at.romeserver.nativ.ui.ToTop(at.romeserver.nativ.ui.Tab.START, list)
    val screenH = at.romeserver.nativ.platform.screenDp().height
    // Spotlight wie bisher: die Leiste mit Info/Punkten/Abspielen liegt bei gut 60 % der Bildschirmhöhe
    val wide = Rs.layout.wide
    val spotH = if (wide) (screenH * 0.66f).coerceIn(480.dp, 880.dp) else (screenH * 0.61f + 36.dp).coerceAtLeast(470.dp)
    val spot = st.spotlight.isNotEmpty()
    // nichts zu zeigen und offline/Fehler: ruhiges Offline-Bild (steht still, nichts zu scrollen). Sonst bleibt die Startseite vom
    // letzten Mal stehen, und oben im Kopf steht „Offline“ mit dem Weg zu den Downloads
    val empty = st.sections.isEmpty() && st.spotlight.isEmpty() && !st.loading && (st.error != null || st.offline)
    Box(Modifier.fillMaxSize()) {
        androidx.compose.animation.AnimatedContent(
            empty,
            transitionSpec = { fadeIn(tween(280, delayMillis = 60)) togetherWith fadeOut(tween(200)) },
            label = "offline",
        ) { off ->
        if (off) OfflineContent(st.twoWays, st.checking, onRetry, onConnection, noNet = st.noNet, downloads = st.downloads, onDownloads = onDownloads)
        else
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().wheel(list),
            contentPadding = PaddingValues(top = if (spot || st.loading) 0.dp else top + 72.dp, bottom = bottom + BarSpace + 12.dp),
        ) {
            if (spot) item(key = "spot") {
                Spotlight(st.spotlight, spotH, onOpen = onSpot, onPlay = onSpotPlay, modifier = Modifier.padding(bottom = 20.dp))
            }
            when {
                st.loading -> {
                    item(key = "sk0") { SpotSkeleton(spotH) }
                    item(key = "sk1") { SkeletonRow(CardStyle.WIDE) }
                    item(key = "sk2") { SkeletonRow(CardStyle.POSTER) }
                }
                else -> {
                    // der Weg eines Titels: lädt gerade → neu da → erscheint erst noch
                    val cut = st.sections.indexOfFirst { it.key.startsWith("lat") }.let { if (it < 0) st.sections.size else it }
                    val end = st.sections.indexOfLast { it.key.startsWith("lat") }.let { if (it < 0) cut else it + 1 }
                    items(st.sections.subList(0, cut), key = { it.key }) { sec -> HomeSectionView(sec, onCard, onLibrary, onMore, onPlay, onLong) }
                    if (soon.loading.isNotEmpty()) item(key = "soon") { LoadingShelf(soon.loading, onLoading) }
                    items(st.sections.subList(cut, end), key = { it.key }) { sec -> HomeSectionView(sec, onCard, onLibrary, onMore, onPlay, onLong) }
                    if (soon.coming.isNotEmpty()) item(key = "coming") { ComingShelf(soon.coming, today, onCalendar, onComing) }
                    items(st.sections.subList(end, st.sections.size), key = { it.key }) { sec -> HomeSectionView(sec, onCard, onLibrary, onMore, onPlay, onLong) }
                    item(key = "edit") {
                        Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 24.dp), contentAlignment = Alignment.Center) {
                            Row(
                                Modifier.clip(RoundedCornerShape(50)).background(Rs.colors.button).rsPressable(onEdit).padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Tune, null, tint = Rs.colors.textDim, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                RsText("Startseite anpassen", Rs.type.cardTitle.copy(fontSize = 14.sp), Rs.colors.textDim)
                            }
                        }
                    }
                }
            }
        }
        }
        // Sobald das Spotlight weggescrollt ist, liegt ein ruhiger Verlauf hinter dem Kopf – sonst kollidieren Kreise und Karten
        val past by androidx.compose.runtime.remember { androidx.compose.runtime.derivedStateOf { list.firstVisibleItemIndex > 0 && !wide } }
        val a by androidx.compose.animation.core.animateFloatAsState(if (past) 1f else 0f, androidx.compose.animation.core.tween(200), label = "kopf")
        // ruhig: Hintergrundton, etwas dunkler; hinter der Statusleiste deckend, hinter den Kreisen halb, dann weich aus
        // (schwarz und ganz deckend war zu auffällig)
        val k = androidx.compose.ui.graphics.lerp(Rs.colors.bg, androidx.compose.ui.graphics.Color.Black, 0.35f)
        Box(
            Modifier.fillMaxWidth().height(top + 80.dp).graphicsLayer { alpha = a }
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to k, 0.4f to k.copy(alpha = 0.9f), 0.75f to k.copy(alpha = 0.45f), 1f to k.copy(alpha = 0f))),
        )
        // Kopf: Romeserver-Zeichen und Profilbild schweben über allem und bleiben beim Scrollen stehen (wie bisher);
        // breit sitzen beide in der Leiste links – oben bleibt nur „Erneut versuchen“, wenn offline
        if (wide) {
            Box(Modifier.fillMaxWidth().padding(top = 18.dp), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(
                    st.offline,
                    enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(220), initialScale = 0.92f),
                    exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180)),
                ) { OfflinePill(st.checking, st.downloads, onRetry, onDownloads) }
            }
        } else
        Row(Modifier.fillMaxWidth().padding(top = top + 16.dp, start = 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            HeaderCircle(onClick = {}) {
                Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(at.romeserver.nativ.design.RsLogoMark), "Romeserver", modifier = Modifier.size(22.dp))
            }
            // offline: „Erneut versuchen“ in der Mitte des Kopfs (wie bei Afinity)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(
                    st.offline,
                    enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(220), initialScale = 0.92f),
                    exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180)),
                ) { OfflinePill(st.checking, st.downloads, onRetry, onDownloads) }
            }
            // Zufall: Würfel neben dem Profilbild (wie der Würfel in der bisherigen App)
            if (onRandom != null && !st.offline) {
                HeaderCircle(onClick = onRandom) {
                    Icon(Icons.Rounded.Casino, "Zufall", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.size(10.dp))
            }
            AvatarCircle(avatarUrl, userName, onClick = onLogout, offline = st.offline, dot = st.update)
        }
    }
}

@Composable
private fun SpotSkeleton(h: Dp) {
    Box(Modifier.fillMaxWidth().height(h).background(Brush.verticalGradient(listOf(Rs.colors.surface, Rs.colors.bg))))
}

/** eine Reihe der Startseite; unter den Bibliotheken eine feine Linie (wie bisher) */
@Composable
private fun HomeSectionView(
    sec: at.romeserver.nativ.data.HomeSection,
    onCard: (MediaCard) -> Unit,
    onLibrary: (MediaCard) -> Unit,
    onMore: (String) -> Unit,
    onPlay: (MediaCard) -> Unit,
    onLong: (String, MediaCard) -> Unit,
) {
    Column {
        MediaRow(
            sec.title, sec.cards, sec.style,
            onCard = if (sec.style == CardStyle.LIBRARY) onLibrary else onCard,
            onAll = sec.more?.let { k -> { onMore(k) } },
            caption = sec.caption,
            onPlay = onPlay,
            onLong = if (sec.style == CardStyle.WIDE) { c -> onLong(sec.key, c) } else null,
        )
        if (sec.style == CardStyle.LIBRARY) {
            Box(Modifier.padding(start = Rs.layout.pad, end = Rs.layout.pad, bottom = 30.dp).fillMaxWidth().height(1.dp).background(Rs.colors.border))
        }
    }
}
