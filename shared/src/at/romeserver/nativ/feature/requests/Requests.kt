package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.design.wheel
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.RsDownloads
import at.romeserver.nativ.data.RsMe
import at.romeserver.nativ.data.RsRequest
import at.romeserver.nativ.data.RsRequests
import at.romeserver.nativ.data.SeerrGenres
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.data.SeerrSender
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/*
 * Anfragen: Daten und Ablauf. Wie die Seite aussieht, steht in RequestsPage.kt.
 * Was schon da oder angefragt ist, trägt ein Zeichen am Poster. Alles erscheint sofort aus dem Zwischenspeicher.
 */

@Immutable
data class RequestsState(
    val me: RsMe? = null,
    /** Poster für die Kachel „Bestbewertet“ */
    val best: List<String> = emptyList(),
    /** Vermittler nicht erreichbar (und nichts gemerkt) */
    val down: Boolean = false,
    val req: RsRequests? = null,
    val trending: List<SeerrItem>? = null,
    /** alles, was gerade beliebt ist, in der Reihenfolge der Woche (ungesiebt) – Vorrat für das große Bild */
    val hot: List<SeerrItem> = emptyList(),
    val genres: SeerrGenres? = null,
    val sender: SeerrSender? = null,
    val fy: ForYou.Result? = null,
    val activeDownloads: Int = 0,
    /** Rangliste: Trends (zwei Seiten) je Art, aufgefüllt mit „Beliebt“ – je zehn */
    val rankFilme: List<SeerrItem>? = null,
    val rankSerien: List<SeerrItem>? = null,
    /** welche Rangliste gezeigt wird: „film“ oder „serie“ */
    val rank: String = "film",
    /** Empfehlung der Woche und warum */
    val pick: SeerrItem? = null,
    /** die Empfehlungen oben, zum Durchwischen (die erste ist [pick]) */
    val picks: List<SeerrItem> = emptyList(),
    val pickWhy: String? = null,
    /** warum empfohlen, je Titel im Startbild („film:123“) */
    val whys: Map<String, String> = emptyMap(),
    /** neue Staffeln und Lücken in Filmreihen (aus der eigenen Bibliothek) */
    val gaps: LibraryGaps.Result? = null,
    /** laufende Downloads – für den Fortschritt auf den Anfragen */
    val dl: List<at.romeserver.nativ.data.DlEntry> = emptyList(),
    /** angekommen und noch nicht angesehen/weggetippt */
    val arrived: List<RsRequest> = emptyList(),
    /** zählt hoch, wenn etwas weggetippt wurde (damit neu abgeleitet wird) */
    val tick: Int = 0,
    /** „Für dich“ ist gerechnet, auch wenn nichts herauskam (noch nichts geschaut) */
    val fyDone: Boolean = false,
)

/** Rangliste: erst die Trends dieser Art, dann – falls zu wenige – die beliebtesten; ohne Shows, Fernes und schwach Bewertetes */
fun rankOf(trend: List<SeerrItem>, popular: List<SeerrItem>, art: String): List<SeerrItem> =
    (trend.filter { it.art == art } + popular.map { it.copy(art = art) }).filter { x ->
        x.poster != null && ForYou.familiar(x) && x.genres.none { it in ForYou.JUNK } && (x.stimmen < 50 || (x.bewertung ?: 0.0) >= 6.0)
    }.distinctBy { it.tmdb }.take(20)

class RequestsViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(takeReady(graph) ?: fromCache(graph))
    val state: StateFlow<RequestsState> = _state

    /** fertig abgeleitet, gerechnet neben der Oberfläche (dort kostete jede eintreffende Antwort ein paar Bilder) */
    val shown: StateFlow<RequestsState> by lazy {
        _state.map { derive(it) }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, derive(_state.value))
    }

    companion object {
        const val REQ = "/anfragen?filter=alle&seite=1"
        private const val BEST = "/seerr/entdecken?liste=filme&sort=bewertung"
        private fun bestArt(l: SeerrList?) = l?.ergebnisse.orEmpty().filter { it.poster != null && it.stimmen >= 4000 && !ForYou.farAway(it) }.take(4).mapNotNull { it.poster }
        @Volatile private var ready: Pair<String?, RequestsState>? = null
        private fun takeReady(graph: AppGraph) = ready?.takeIf { it.first == graph.sessions.session.value?.userId }?.second.also { ready = null }

        /** kurz nach dem Start: Gemerktes entpacken und das Startbild samt Bildern bereitlegen – beim ersten Öffnen steht alles */
        suspend fun prepare(graph: AppGraph) {
            // noch nie gerechnet (neues Konto, erste Öffnung nach dem Update): jetzt nachholen, dann ist auch „Für dich“ gleich da
            if (graph.rs.me.value?.dienste?.seerr == true && ForYou.cached(graph) == null) kotlinx.coroutines.withTimeoutOrNull(25_000) { runCatching { ForYou.compute(graph) } }
            val st = fromCache(graph)
            RequestsTop(graph).let { t ->
                t.of(st)
                // länger nicht hier gewesen: gleich neue Titel, jetzt sieht noch niemand hin
                t.renew(st, after = 8 * 3600_000L)
                t.warm()
            }
            ready = graph.sessions.session.value?.userId to st
        }

    private fun fromCache(graph: AppGraph): RequestsState {
        val rs = graph.rs
        fun l(k: String) = rs.peek<SeerrList>("/seerr/entdecken?liste=$k")?.first?.ergebnisse
        val tr = l("trending").orEmpty() + l("trending&seite=2").orEmpty()
        return RequestsState(
            hot = tr + l("filme").orEmpty().map { it.copy(art = "film") } + l("serien").orEmpty().map { it.copy(art = "serie") },
            rankFilme = if (tr.isEmpty()) null else rankOf(tr, l("filme").orEmpty(), "film"),
            rankSerien = if (tr.isEmpty()) null else rankOf(tr, l("serien").orEmpty(), "serie"),
            gaps = LibraryGaps.cached(graph),
            dl = rs.peek<RsDownloads>("/downloads")?.first?.eintraege.orEmpty(),
            me = rs.me.value,
            req = rs.peek<RsRequests>(REQ)?.first,
            trending = rs.peek<SeerrList>("/seerr/entdecken?liste=trending")?.first?.ergebnisse,
            genres = rs.peek<SeerrGenres>("/seerr/genres")?.first,
            sender = rs.peek<SeerrSender>("/seerr/sender")?.first,
            best = bestArt(rs.peek<SeerrList>(BEST)?.first),
            fy = ForYou.cached(graph),
            activeDownloads = rs.peek<RsDownloads>("/downloads")?.first?.eintraege?.count { it.zustand == "laedt" || it.zustand == "wartet" } ?: 0,
        )
    }
    }

    private val top = RequestsTop(graph)
    private var last = 0L

    init {
        // etwas geschaut: „Für dich“ im Hintergrund neu rechnen (höchstens alle 15 Minuten) – so wandert Gesehenes raus
        // und Neues kommt rein, ohne dass man die Seite selbst neu laden muss
        viewModelScope.launch {
            var lastFy = 0L
            graph.playChanged.collect { t ->
                if (t <= 0 || t - lastFy < 15 * 60_000L) return@collect
                lastFy = t
                runCatching { ForYou.compute(graph, force = true) }.getOrNull()?.let { r -> _state.value = _state.value.copy(fy = r) }
            }
        }
        viewModelScope.launch { graph.requestsLeft.collect { n -> if (n > 0) renewTop() } }
        // andere Wahl fürs große Bild (Einstellungen): gleich neu auswählen, die Seite ist dann nicht zu sehen
        viewModelScope.launch { graph.look.look.map { it.reqSpot }.distinctUntilChanged().drop(1).collect { renewTop() } }
        // „Nicht interessiert“: der Titel geht sofort, neu gerechnet wird beim Verlassen
        viewModelScope.launch { graph.nope.list.drop(1).collect { again = true; _state.value = _state.value.copy(tick = _state.value.tick + 1) } }
        // „Was gefällt dir?“ gespeichert: neue Empfehlungen übernehmen (gerechnet wird dort im Hintergrund)
        viewModelScope.launch {
            graph.tasteChanged.collect { t ->
                if (t > 0) _state.value = _state.value.copy(fy = ForYou.cached(graph) ?: _state.value.fy, tick = _state.value.tick + 1)
            }
        }
    }

    /** seit der letzten Rechnung etwas abgewählt */
    private var again = false
    /** beim Öffnen schon angefragt – diese Titel stehen nur unter „Meine Anfragen“ */
    @Volatile private var gone: Set<String>? = null

    /** Bereich verlassen: jetzt, wo niemand hinsieht, „Für dich“ übernehmen, oben neu auswählen und gleich vorbereiten */
    private suspend fun renewTop() {
        if (again) { again = false; runCatching { ForYou.compute(graph, force = true) } }
        gone = null
        _state.value = _state.value.copy(fy = ForYou.cached(graph) ?: _state.value.fy, tick = _state.value.tick + 1)
        if (!top.renew(_state.value)) return
        _state.value = _state.value.copy(tick = _state.value.tick + 1)
        top.warm()
        if (graph.rs.me.value?.dienste?.seerr == true) graph.seerrWarm.ahead(top.items)
    }

    /** beim Öffnen des Bereichs: still erneuern (höchstens alle 20 s) */
    fun refresh(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - last < 20_000) return
        last = System.currentTimeMillis()
        val rs = graph.rs
        viewModelScope.launch {
            // wer man ist, weiß die App vom letzten Mal: alles gleich holen, nicht erst darauf warten (spart eine ganze Runde)
            val fresh = async { rs.refreshMe() }
            val known = _state.value.me
            val m = known ?: fresh.await() ?: run {
                if (rs.down.value) _state.value = _state.value.copy(down = _state.value.req == null && _state.value.trending == null)
                return@launch
            }
            if (known == null) _state.value = _state.value.copy(me = m, down = false)
            else launch {
                val n = fresh.await()
                _state.value = if (n != null) _state.value.copy(me = n, down = false) else _state.value.copy(down = rs.down.value && _state.value.req == null && _state.value.trending == null)
            }
            val jobs = buildList {
                if (m.dienste.seerr) {
                    add(async { runCatching { rs.get<RsRequests>(REQ) }.onSuccess { r -> _state.value = _state.value.copy(req = r) } })
                    // Rangliste: zwei Seiten Trends + Beliebt je Art (falls eine Art in den Trends zu kurz kommt)
                    add(async {
                        val parts = listOf("trending", "trending&seite=2", "filme", "serien").map { k -> async { runCatching { rs.get<SeerrList>("/seerr/entdecken?liste=$k") }.getOrNull()?.ergebnisse } }.awaitAll()
                        val tr = parts[0].orEmpty() + parts[1].orEmpty()
                        if (tr.isNotEmpty()) _state.value = _state.value.copy(rankFilme = rankOf(tr, parts[2].orEmpty(), "film"), rankSerien = rankOf(tr, parts[3].orEmpty(), "serie"),
                            hot = tr + parts[2].orEmpty().map { it.copy(art = "film") } + parts[3].orEmpty().map { it.copy(art = "serie") })
                    })
                    add(async { runCatching { rs.get<SeerrGenres>("/seerr/genres") }.onSuccess { g -> _state.value = _state.value.copy(genres = g) } })
                    if (_state.value.best.isEmpty()) add(async { runCatching { rs.kept<SeerrList>(BEST, 24 * 3600_000L) }.onSuccess { l -> _state.value = _state.value.copy(best = bestArt(l)) } })
                    add(async { runCatching { rs.get<SeerrSender>("/seerr/sender") }.onSuccess { g -> _state.value = _state.value.copy(sender = g) } })
                    // steht schon etwas da, kommt Neues erst beim nächsten Öffnen – unter den Augen soll sich nichts umsortieren
                    add(async { ForYou.compute(graph).let { r -> _state.value = _state.value.copy(fy = _state.value.fy ?: r ?: ForYou.cached(graph), fyDone = true) } })
                    add(async { runCatching { LibraryGaps.compute(graph) }.getOrNull()?.let { r -> _state.value = _state.value.copy(gaps = r) } })
                }
                if (m.rechte.downloads != "aus" && (m.dienste.sab || m.dienste.sonarr || m.dienste.radarr)) {
                    add(async {
                        runCatching { rs.get<RsDownloads>("/downloads") }.onSuccess { d ->
                            _state.value = _state.value.copy(dl = d.eintraege, activeDownloads = d.eintraege.count { it.zustand == "laedt" || it.zustand == "wartet" })
                        }
                    })
                }
            }
            jobs.awaitAll()
            if (m.dienste.seerr) launch { _state.value.let { s -> graph.scores.fill(s.fy?.items.orEmpty() + s.fy?.reihe?.items.orEmpty() + s.rankFilme.orEmpty() + s.rankSerien.orEmpty(), 1, deep = true) } }
            // was oben steht, schon vorbereiten – beim Antippen ist die Seite dann sofort vollständig
            if (m.dienste.seerr) _state.value.let { s -> graph.seerrWarm.ahead(top.items + s.fy?.items.orEmpty().take(6) + s.rankFilme.orEmpty().take(3) + s.rankSerien.orEmpty().take(3)) }
        }
    }

    fun rank(r: String) { _state.value = _state.value.copy(rank = r) }

    /** Fortschritt der Downloads still nachladen, solange etwas angefragt lädt (alle 5 s, nur bei offener Seite) */
    suspend fun pollDownloads() {
        runCatching { graph.rs.get<RsDownloads>("/downloads") }.onSuccess { d ->
            _state.value = _state.value.copy(dl = d.eintraege, activeDownloads = d.eintraege.count { it.zustand == "laedt" || it.zustand == "wartet" })
        }
    }

    /** „Neu für dich da“ wegtippen oder angesehen */
    fun ack(id: Int) {
        val set = (graph.prefs.getStringSet("anf-da", emptySet()).orEmpty() + id.toString())
        graph.prefs.edit().putStringSet("anf-da", set).apply()
        _state.value = _state.value.copy(tick = _state.value.tick + 1)
    }

    /**
     * Abgeleitetes: Empfehlungen oben (siehe [RequestsTop]) und „Neu für dich da“.
     */
    fun derive(st: RequestsState): RequestsState {
        var out = st
        top.of(st)?.let { t -> out = out.copy(pick = t.items.firstOrNull(), picks = t.items, pickWhy = t.items.firstOrNull()?.let { t.whys[it.spotId()] }, whys = t.whys) }
        // Angefragtes: vorher schon Angefragtes steht nur unter „Meine Anfragen“; was gerade eben angefragt wurde, bleibt an seinem Platz
        // und bekommt seine Marke – sonst rückte die Reihe unter dem Finger nach
        val asked = st.req?.eintraege.orEmpty().filter { it.tmdb != null }.associate { it.art + it.tmdb to it.status }
        val old = gone ?: asked.keys.toSet().also { if (st.req != null) gone = it }
        val nope = graph.nope.list.value.map { it.key }.toHashSet()
        fun live(l: List<SeerrItem>) = l.filter { x -> (x.art + x.tmdb).let { it !in nope && it !in old } }.map { x -> asked[x.art + x.tmdb]?.takeIf { x.status.isEmpty() }?.let { x.copy(status = it) } ?: x }
        out = out.copy(
            fy = out.fy?.let { f -> f.copy(items = live(f.items), reihe = f.reihe?.let { r -> r.copy(items = live(r.items)) }) },
            rankFilme = out.rankFilme?.let(::live), rankSerien = out.rankSerien?.let(::live),
        )
        // „Neu für dich da“: eigene Anfragen, die angekommen sind. Beim allerersten Mal gilt alles schon Vorhandene als gesehen.
        val rq = st.req
        if (rq != null) {
            val done = rq.eintraege.filter { it.eigen && (it.status == "verfuegbar" || it.status == "teilweise") }
            if (!graph.prefs.contains("anf-da")) graph.prefs.edit().putStringSet("anf-da", done.map { it.id.toString() }.toSet()).apply()
            val ack = graph.prefs.getStringSet("anf-da", emptySet()).orEmpty()
            out = out.copy(arrived = done.filter { it.id.toString() !in ack }.take(2))
        }
        return out
    }
}

@Composable
fun RequestsRoute(graph: AppGraph, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit, onSearch: () -> Unit, round: Int = 0) {
    val vm: RequestsViewModel = viewModel(factory = viewModelFactory { initializer { RequestsViewModel(graph) } })
    val desk = graph.platform.isDesktop
    val st by vm.shown.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }
    // hier gesehen → keine Benachrichtigung mehr dafür
    LaunchedEffect(st.arrived) { if (st.arrived.isNotEmpty()) graph.news.seen(st.arrived.map { it.id }) }
    // lädt etwas Angefragtes: Fortschritt alle 5 s still nachladen (nur solange die Seite offen ist)
    val loading = st.req?.eintraege?.any { it.status == "laedt" } == true
    LaunchedEffect(loading) { while (loading) { kotlinx.coroutines.delay(5_000); vm.pollDownloads() } }
    // die Seite nimmt die Stimmung der Empfehlung der Woche an – jede Woche ein anderes Gesicht
    val look by graph.look.look.collectAsStateWithLifecycle()
    val pk = st.pick
    // am Rechner bleibt der Grund wie auf der Startseite: das Umfärben baute beim Öffnen die ganze Seite mehrmals neu auf
    val moodKey = pk?.takeIf { !desk }?.let { "sq:${it.art}:${it.tmdb}" }
    var mood by androidx.compose.runtime.remember(moodKey) { androidx.compose.runtime.mutableStateOf(moodKey?.let { graph.look.cached(it) }) }
    LaunchedEffect(moodKey, look.mood) {
        if (moodKey == null || look.mood == at.romeserver.nativ.data.MoodMode.AUS) return@LaunchedEffect
        graph.look.moodOf(moodKey, pk?.hinter, pk?.poster)?.let { mood = it }
    }
    val colors = at.romeserver.nativ.design.animated(if (look.mood == at.romeserver.nativ.data.MoodMode.AUS) Rs.colors else Rs.colors.withMood(mood))
    androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalRsColors provides colors) {
    // neue Runde (länger nicht hier gewesen): die Seite beginnt wieder oben
    androidx.compose.runtime.key(round) { RequestsContent(
        st,
        onItem = { openSeerr(it.ref()) },
        onAdd = { openSeerr(it.ref().copy(request = true)) },
        onRequest = { r -> requestTap(r, open, openSeerr) },
        onWay = { open(Route.Underway) },
        onCalendar = { open(Route.Calendar) },
        onRetry = { vm.refresh(force = true) },
        onRank = vm::rank,
        // „Neu für dich da – ansehen“ führt direkt in die Bibliothek
        onArrived = { r -> vm.ack(r.id); r.jfId?.let { open(Route.Detail(dashed(it), r.titel, r.poster, null)) } ?: requestTap(r, open, openSeerr) },
        onDismiss = { r -> vm.ack(r.id) },
        onGap = { x -> openSeerr(x.ref()) },
        onTaste = { open(Route.Taste) },
        onBrowse = { open(it) },
    ) }
    }
}

/**
 * Anfrage antippen: immer die Seerr-Seite – dort lässt sich weiter anfragen und verwalten (z. B. weitere Staffeln);
 * „Ansehen“ führt von dort in die Bibliothek. Nur ohne TMDB-Nummer direkt zur Bibliothek.
 */
fun requestTap(r: RsRequest, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit) {
    val t = r.tmdb
    if (t != null) openSeerr(SeerrRef(r.art, t, r.titel, r.poster, r.hinter, r.status))
    else r.jfId?.let { open(Route.Detail(dashed(it), r.titel, r.poster, null)) }
}

/** Seerr liefert Jellyfin-Kennungen ohne Bindestriche */
fun dashed(id: String): String =
    if (id.length == 32 && !id.contains('-')) "${id.substring(0, 8)}-${id.substring(8, 12)}-${id.substring(12, 16)}-${id.substring(16, 20)}-${id.substring(20)}" else id

@Composable
fun RequestsContent(
    st: RequestsState,
    onItem: (SeerrItem) -> Unit,
    onAdd: (SeerrItem) -> Unit = onItem,
    onRequest: (RsRequest) -> Unit,
    onWay: () -> Unit,
    onCalendar: () -> Unit,
    onRetry: () -> Unit,
    onRank: (String) -> Unit = {},
    onArrived: (RsRequest) -> Unit = onRequest,
    onDismiss: (RsRequest) -> Unit = {},
    onGap: (SeerrItem) -> Unit = onItem,
    onTaste: () -> Unit = {},
    onBrowse: (Route) -> Unit = {},
) {
    RequestsPage(st, onItem, onAdd, onRequest, onWay, onCalendar, onRetry, onRank, onArrived, onDismiss, onGap, onTaste, onBrowse)
}

/** Seerr-Titel als Bild im Startbild: Titel, Jahr · ★ · Film/Serie, Genres */
internal fun SeerrItem.spot(scores: Map<String, at.romeserver.nativ.data.Score> = emptyMap()) = at.romeserver.nativ.data.SpotItem(
    id = "$art:$tmdb", title = titel, backdropUrl = at.romeserver.nativ.design.heroUrl(hinter), logoUrl = null,
    meta = listOfNotNull(
        jahr?.let { at.romeserver.nativ.data.Meta.Text(it) },
        score(scores)?.let { at.romeserver.nativ.data.Meta.Stars(it.toFloat()) },
        at.romeserver.nativ.data.Meta.Badge(if (art == "serie") "Serie" else "Film"),
    ),
    genres = genres.mapNotNull { at.romeserver.nativ.data.TMDB_GENRES[it] }.take(3).joinToString(" • ").ifEmpty { null },
    overview = text.ifBlank { null },
)

// ---------------------------------------------------------------------------------------------------------------------
// Liste („Alle“, Genre, Studio, Sender): Raster, lädt beim Scrollen weiter; sortierbar, wo Seerr es kann

@Immutable
data class SeerrListState(val items: List<SeerrItem> = emptyList(), val page: Int = 0, val pages: Int = 1, val loading: Boolean = true, val sort: String = "", val sortable: Boolean = false, val err: String? = null)

class SeerrListViewModel(private val graph: AppGraph, private val key: String) : ViewModel() {
    private val _state = MutableStateFlow(SeerrListState())
    val state: StateFlow<SeerrListState> = _state
    private var gen = 0

    init { more() }

    fun more() {
        val s = _state.value
        if (s.page >= s.pages || (s.loading && s.page > 0)) return
        val g = gen
        _state.value = s.copy(loading = true)
        viewModelScope.launch {
            val n = s.page + 1
            runCatching { graph.rs.get<SeerrList>("/seerr/entdecken?liste=$key&seite=$n" + (if (s.sort.isNotEmpty()) "&sort=${s.sort}" else "")) }
                .onSuccess { l ->
                    // die Wertungen gleich dazu, sonst stünden sie erst nach und nach unter den Postern
                    val fit = l.ergebnisse.filter(ForYou::familiar)
                    graph.scores.fill(fit, 1_500)
                    if (g != gen) return@onSuccess
                    val seen = _state.value.items.map { it.art + it.tmdb }.toHashSet()
                    val new = fit.filter { seen.add(it.art + it.tmdb) }
                    _state.value = _state.value.copy(items = _state.value.items + new, page = n, pages = l.seiten.coerceAtLeast(1), loading = false, sortable = l.sortierbar || _state.value.sortable)
                    // fast alles ausgesiebt: gleich weiter, sonst stößt das Scrollen nichts mehr an
                    if (new.size < 6 && n < l.seiten) more()
                }
                .onFailure { e -> if (g == gen) _state.value = _state.value.copy(loading = false, err = e.message) }
        }
    }

    fun sort(k: String) {
        if (k == _state.value.sort) return
        gen++
        _state.value = SeerrListState(sort = k, sortable = true)
        more()
    }
}

private val LIST_SORTS = listOf("" to "Beliebt", "neu" to "Neu", "bewertung" to "Bewertung", "alt" to "Alt")

@Composable
fun SeerrListRoute(graph: AppGraph, route: Route.SeerrList, openSeerr: (SeerrRef) -> Unit, back: () -> Unit) {
    val vm: SeerrListViewModel = viewModel(key = "sl:${route.key}", factory = viewModelFactory { initializer { SeerrListViewModel(graph, route.list) } })
    val st by vm.state.collectAsStateWithLifecycle()
    SeerrListContent(route.title, st, onSort = vm::sort, onMore = vm::more, onItem = { openSeerr(it.ref()) }, back = back, logo = route.logo)
}

@Composable
fun SeerrListContent(title: String, st: SeerrListState, onSort: (String) -> Unit, onMore: () -> Unit, onItem: (SeerrItem) -> Unit, back: () -> Unit, logo: String? = null) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val grid = rememberLazyGridState()
    // kurz vor dem Ende weiterladen
    val nearEnd by remember { derivedStateOf { (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > grid.layoutInfo.totalItemsCount - 8 } }
    LaunchedEffect(nearEnd, st.items.size) { if (nearEnd) onMore() }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(at.romeserver.nativ.design.gridCell(108.dp)), state = grid, modifier = Modifier.fillMaxSize().wheel(grid),
        contentPadding = PaddingValues(start = at.romeserver.nativ.design.gridPad(15.dp), end = at.romeserver.nativ.design.gridPad(15.dp), top = top + 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(12.dp)), verticalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(18.dp)),
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                if (logo != null) {
                    // Studio/Sender: das Logo statt der Überschrift – mittig, immer gleich viel Platz (nichts springt, wenn es lädt)
                    at.romeserver.nativ.design.HeaderCircle(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(24.dp)) }
                    Box(Modifier.fillMaxWidth().height(112.dp).padding(horizontal = 40.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                        coil3.compose.AsyncImage(filterQuality = at.romeserver.nativ.design.imageQuality(), model = logo, contentDescription = title, contentScale = androidx.compose.ui.layout.ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                } else PageHead(title, null, back)
                if (st.sortable) {
                    Row(Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LIST_SORTS.forEach { (k, l) -> Chip(l, st.sort == k) { onSort(k) } }
                    }
                }
            }
        }
        items(st.items, key = { it.art + it.tmdb }) { x -> BoxWithConstraints(Modifier.fillMaxWidth()) { SeerrCard(x, maxWidth) { onItem(x) } } }
        if (st.loading) items(if (st.items.isEmpty()) 12 else 3, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
        if (!st.loading && st.items.isEmpty()) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyNote(icon = Icons.Rounded.Inbox, title = if (st.err != null) "Konnte nicht geladen werden" else "Hier ist nichts", text = st.err)
        }
    }
}
