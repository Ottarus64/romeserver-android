package at.romeserver.nativ.feature.requests

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.ui.BarSpace
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/*
 * Anfragen (wie in der bisherigen App): oben die eigenen Anfragen (Admins: die letzten) mit Stand, dann „Für dich“
 * (Empfehlungen aus dem, was man schaut), Reihen von Seerr (gerade beliebt, bald im Kino, bald neue Serien), Genres,
 * Studios und Sender. Oben Downloads und Kalender. Alles erscheint sofort aus dem Zwischenspeicher und wird still erneuert.
 */

@Immutable
data class RequestsState(
    val me: RsMe? = null,
    /** Vermittler nicht erreichbar (und nichts gemerkt) */
    val down: Boolean = false,
    val req: RsRequests? = null,
    val trending: List<SeerrItem>? = null,
    val kino: List<SeerrItem>? = null,
    val tvbald: List<SeerrItem>? = null,
    val genres: SeerrGenres? = null,
    val sender: SeerrSender? = null,
    val forYou: List<SeerrItem> = emptyList(),
    val forYouWhy: String? = null,
    /** „“ alle · „film“ · „serie“ */
    val filter: String = "",
    val activeDownloads: Int = 0,
)

class RequestsViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(fromCache())
    val state: StateFlow<RequestsState> = _state

    private fun fromCache(): RequestsState {
        val rs = graph.rs
        return RequestsState(
            me = rs.me.value,
            req = rs.peek<RsRequests>(REQ)?.first,
            trending = rs.peek<SeerrList>("/seerr/entdecken?liste=trending")?.first?.ergebnisse,
            kino = rs.peek<SeerrList>("/seerr/entdecken?liste=kino")?.first?.ergebnisse,
            tvbald = rs.peek<SeerrList>("/seerr/entdecken?liste=tvbald")?.first?.ergebnisse,
            genres = rs.peek<SeerrGenres>("/seerr/genres")?.first,
            sender = rs.peek<SeerrSender>("/seerr/sender")?.first,
            forYou = ForYou.cached(graph)?.first.orEmpty(),
            forYouWhy = ForYou.cached(graph)?.second,
            activeDownloads = rs.peek<RsDownloads>("/downloads")?.first?.eintraege?.count { it.zustand == "laedt" || it.zustand == "wartet" } ?: 0,
        )
    }

    private var last = 0L

    /** beim Öffnen des Bereichs: still erneuern (höchstens alle 20 s) */
    fun refresh(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - last < 20_000) return
        last = System.currentTimeMillis()
        val rs = graph.rs
        viewModelScope.launch {
            val me = rs.refreshMe()
            if (me == null && rs.down.value) { _state.value = _state.value.copy(down = _state.value.req == null && _state.value.trending == null); return@launch }
            _state.value = _state.value.copy(me = me ?: _state.value.me, down = false)
            val m = me ?: return@launch
            val jobs = buildList {
                if (m.dienste.seerr) {
                    add(async { runCatching { rs.get<RsRequests>(REQ) }.onSuccess { r -> _state.value = _state.value.copy(req = r) } })
                    listOf("trending", "kino", "tvbald").forEach { k ->
                        add(async {
                            runCatching { rs.get<SeerrList>("/seerr/entdecken?liste=$k") }.onSuccess { l ->
                                _state.value = when (k) {
                                    "trending" -> _state.value.copy(trending = l.ergebnisse)
                                    "kino" -> _state.value.copy(kino = l.ergebnisse)
                                    else -> _state.value.copy(tvbald = l.ergebnisse)
                                }
                            }
                        })
                    }
                    add(async { runCatching { rs.get<SeerrGenres>("/seerr/genres") }.onSuccess { g -> _state.value = _state.value.copy(genres = g) } })
                    add(async { runCatching { rs.get<SeerrSender>("/seerr/sender") }.onSuccess { g -> _state.value = _state.value.copy(sender = g) } })
                    add(async { ForYou.compute(graph)?.let { (l, why) -> _state.value = _state.value.copy(forYou = l, forYouWhy = why) } })
                }
                if (m.rechte.downloads != "aus" && (m.dienste.sab || m.dienste.sonarr || m.dienste.radarr)) {
                    add(async {
                        runCatching { rs.get<RsDownloads>("/downloads") }.onSuccess { d ->
                            _state.value = _state.value.copy(activeDownloads = d.eintraege.count { it.zustand == "laedt" || it.zustand == "wartet" })
                        }
                    })
                }
            }
            jobs.awaitAll()
        }
    }

    fun filter(f: String) { _state.value = _state.value.copy(filter = f) }

    companion object { const val REQ = "/anfragen?filter=alle&seite=1" }
}

@Composable
fun RequestsRoute(graph: AppGraph, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit, onSearch: () -> Unit) {
    val vm: RequestsViewModel = viewModel(factory = viewModelFactory { initializer { RequestsViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }
    RequestsContent(
        st,
        onFilter = vm::filter,
        onItem = { openSeerr(it.ref()) },
        onRequest = { r -> requestTap(r, open, openSeerr) },
        onList = { k, t -> open(Route.SeerrList(k, t)) },
        onAllRequests = { open(Route.MyRequests) },
        onDownloads = { open(Route.Downloads) },
        onCalendar = { open(Route.Calendar) },
        onSearch = onSearch,
        onRetry = { vm.refresh(force = true) },
    )
}

/** Anfrage antippen: schon in der Bibliothek → Detailseite, sonst das Anfragen-Blatt */
fun requestTap(r: RsRequest, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit) {
    val jf = r.jfId
    if (jf != null && (r.status == "verfuegbar" || r.status == "teilweise")) open(Route.Detail(jf.let(::dashed), r.titel, r.poster, null))
    else r.tmdb?.let { openSeerr(SeerrRef(r.art, it, r.titel, r.poster, r.hinter, r.status)) }
}

/** Seerr liefert Jellyfin-Kennungen ohne Bindestriche */
fun dashed(id: String): String =
    if (id.length == 32 && !id.contains('-')) "${id.substring(0, 8)}-${id.substring(8, 12)}-${id.substring(12, 16)}-${id.substring(16, 20)}-${id.substring(20)}" else id

@Composable
fun RequestsContent(
    st: RequestsState,
    onFilter: (String) -> Unit,
    onItem: (SeerrItem) -> Unit,
    onRequest: (RsRequest) -> Unit,
    onList: (String, String) -> Unit,
    onAllRequests: () -> Unit,
    onDownloads: () -> Unit,
    onCalendar: () -> Unit,
    onSearch: () -> Unit,
    onRetry: () -> Unit,
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val me = st.me
    val dlOk = me != null && me.rechte.downloads != "aus" && (me.dienste.sab || me.dienste.sonarr || me.dienste.radarr)
    val f = st.filter
    fun ok(x: SeerrItem) = f.isEmpty() || x.art == f
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + BarSpace + 16.dp)) {
        item(key = "head") {
            Column(Modifier.padding(horizontal = 15.dp)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val narrow = maxWidth < 400.dp
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RsText("Anfragen", Rs.type.pageTitle, c.text, Modifier.weight(1f))
                        if (dlOk) ToolPill(Icons.Rounded.Download, if (narrow) null else "Downloads", badge = st.activeDownloads, onClick = onDownloads)
                        Spacer(Modifier.width(8.dp))
                        ToolPill(Icons.Rounded.CalendarMonth, if (narrow) null else "Kalender", onClick = onCalendar)
                    }
                }
                // Suche: führt zur Suche (dort Bibliothek und Seerr zusammen)
                Row(
                    Modifier.padding(top = 16.dp).fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(c.surface).rsPressable(onSearch).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = c.textDim, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(10.dp))
                    RsText("Titel suchen und anfragen", Rs.type.body, c.textDim)
                }
                Row(Modifier.padding(top = 14.dp, bottom = 20.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to "Alle", "film" to "Filme", "serie" to "Serien").forEach { (k, l) -> Chip(l, f == k) { onFilter(k) } }
                }
            }
        }
        // Hinweise statt Inhalt
        when {
            st.down -> item(key = "down") {
                EmptyNote(
                    title = "Anfragen sind gerade nicht erreichbar",
                    text = "Der Romeserver-Vermittler antwortet nicht. Läuft er auf dem Server (Port 8099)?",
                    action = "Erneut versuchen", onAction = onRetry,
                )
            }
            me != null && !me.dienste.seerr -> item(key = "noseerr") {
                EmptyNote(icon = Icons.Rounded.LinkOff, title = "Seerr ist nicht eingerichtet", text = "Auf diesem Server gibt es keine Anfragen." + if (dlOk) " Downloads findest du oben." else "")
            }
        }
        val rq = st.req
        if (rq != null && !rq.verknuepft) item(key = "note") {
            Box(Modifier.padding(horizontal = 15.dp).padding(bottom = 22.dp).fillMaxWidth().clip(RsShapes.card).background(c.surface).padding(14.dp)) {
                RsText("Dein Konto ist noch nicht mit Seerr verbunden – melde dich einmal bei Seerr mit deinem Jellyfin-Konto an, dann kannst du hier anfragen.", Rs.type.body.copy(fontSize = 14.sp, lineHeight = 20.sp), c.textDim, maxLines = 4)
            }
        }
        if (rq != null) {
            val mine = rq.eintraege.filter { f.isEmpty() || it.art == f }
            val open = mine.filter { it.status != "verfuegbar" && it.status != "teilweise" }
            val ready = mine.filter { it.status == "verfuegbar" || it.status == "teilweise" }
            item(key = "req") {
                Shelf(if (rq.alle) "Letzte Anfragen" else "Deine Anfragen", open, key = { it.id }, caption = rq.zahl?.wartet?.takeIf { it > 0 && rq.entscheiden }?.let { "$it warten" }, onAll = onAllRequests) { r ->
                    RequestCard(r, 240.dp, showWho = rq.alle) { onRequest(r) }
                }
            }
            item(key = "ready") {
                Shelf("Verfügbare Anfragen", ready, key = { it.id }, caption = if (rq.alle) "zuletzt angefragt" else "von dir angefragt", onAll = onAllRequests) { r ->
                    RequestCard(r, 240.dp, showWho = rq.alle) { onRequest(r) }
                }
            }
        } else if (me?.dienste?.seerr == true || (me == null && !st.down)) {
            item(key = "sk0") { ShelfSkeleton(wide = true) }
        }
        val fy = st.forYou.filter(::ok)
        item(key = "fy") { Shelf("Für dich", fy, key = { it.art + it.tmdb }, caption = st.forYouWhy) { x -> SeerrCard(x, 142.dp) { onItem(x) } } }
        val tr = st.trending
        if (tr != null) item(key = "trending") { Shelf("Gerade beliebt", tr.filter(::ok), key = { it.art + it.tmdb }, onAll = { onList("trending", "Gerade beliebt") }) { x -> SeerrCard(x, 142.dp) { onItem(x) } } }
        else if (me?.dienste?.seerr != false && !st.down) item(key = "sk1") { ShelfSkeleton() }
        if (f != "serie") st.kino?.let { l -> item(key = "kino") { Shelf("Bald im Kino", l, key = { it.art + it.tmdb }, onAll = { onList("kino", "Bald im Kino") }) { x -> SeerrCard(x, 142.dp, showKind = false) { onItem(x) } } } }
        if (f != "film") st.tvbald?.let { l -> item(key = "tvbald") { Shelf("Bald neue Serien", l, key = { it.art + it.tmdb }, onAll = { onList("tvbald", "Bald neue Serien") }) { x -> SeerrCard(x, 142.dp, showKind = false) { onItem(x) } } } }
        val g = st.genres
        val s = st.sender
        if (f != "serie") {
            g?.film?.takeIf { it.isNotEmpty() }?.let { l -> item(key = "gf") { Shelf("Film-Genres", l, key = { it.id }, gap = 12.dp) { x -> GenreTile(x, 210.dp) { onList("gf-${x.id}", x.name) } } } }
            s?.studios?.takeIf { it.isNotEmpty() }?.let { l -> item(key = "stu") { Shelf("Studios", l, key = { it.id }, gap = 12.dp) { x -> LogoTile(x, 210.dp) { onList("st-${x.id}", x.name) } } } }
        }
        if (f != "film") {
            g?.serie?.takeIf { it.isNotEmpty() }?.let { l -> item(key = "gs") { Shelf("Serien-Genres", l, key = { it.id }, gap = 12.dp) { x -> GenreTile(x, 210.dp) { onList("gs-${x.id}", x.name) } } } }
            s?.sender?.takeIf { it.isNotEmpty() }?.let { l -> item(key = "nw") { Shelf("Sender", l, key = { it.id }, gap = 12.dp) { x -> LogoTile(x, 210.dp) { onList("nw-${x.id}", x.name) } } } }
        }
    }
}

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
                    if (g != gen) return@onSuccess
                    val seen = _state.value.items.map { it.art + it.tmdb }.toHashSet()
                    _state.value = _state.value.copy(items = _state.value.items + l.ergebnisse.filter { seen.add(it.art + it.tmdb) }, page = n, pages = l.seiten.coerceAtLeast(1), loading = false, sortable = l.sortierbar || _state.value.sortable)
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
    SeerrListContent(route.title, st, onSort = vm::sort, onMore = vm::more, onItem = { openSeerr(it.ref()) }, back = back)
}

@Composable
fun SeerrListContent(title: String, st: SeerrListState, onSort: (String) -> Unit, onMore: () -> Unit, onItem: (SeerrItem) -> Unit, back: () -> Unit) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val grid = rememberLazyGridState()
    // kurz vor dem Ende weiterladen
    val nearEnd by remember { derivedStateOf { (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > grid.layoutInfo.totalItemsCount - 8 } }
    LaunchedEffect(nearEnd, st.items.size) { if (nearEnd) onMore() }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(108.dp), state = grid, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = top + 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                PageHead(title, null, back)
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

// ---------------------------------------------------------------------------------------------------------------------
// Alle Anfragen: Filter mit Zahlen, Liste mit Stand; Verwalter genehmigen, lehnen ab, löschen, wiederholen

@Immutable
data class MyRequestsState(val filter: String = "alle", val items: List<RsRequest> = emptyList(), val page: Int = 0, val pages: Int = 1, val loading: Boolean = true, val res: RsRequests? = null, val err: String? = null, val busy: Set<Int> = emptySet())

class MyRequestsViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(MyRequestsState(res = graph.rs.peek<RsRequests>(RequestsViewModel.REQ)?.first, items = graph.rs.peek<RsRequests>(RequestsViewModel.REQ)?.first?.eintraege.orEmpty()))
    val state: StateFlow<MyRequestsState> = _state
    private var gen = 0

    init { load(reset = true) }

    fun load(reset: Boolean = false) {
        val s = _state.value
        if (!reset && (s.page >= s.pages || s.loading && s.page > 0)) return
        val g = if (reset) ++gen else gen
        val n = if (reset) 1 else s.page + 1
        _state.value = s.copy(loading = true)
        viewModelScope.launch {
            runCatching { graph.rs.get<RsRequests>("/anfragen?filter=${s.filter}&seite=$n") }
                .onSuccess { r ->
                    if (g != gen) return@onSuccess
                    val list = if (n == 1) r.eintraege else (_state.value.items + r.eintraege).distinctBy { it.id }
                    _state.value = _state.value.copy(items = list, page = n, pages = r.seiten.coerceAtLeast(1), loading = false, res = r, err = null)
                }
                .onFailure { e -> if (g == gen) _state.value = _state.value.copy(loading = false, err = e.message) }
        }
    }

    fun filter(f: String) {
        if (f == _state.value.filter) return
        _state.value = MyRequestsState(filter = f, res = _state.value.res)
        load(reset = true)
    }

    fun act(id: Int, what: String) {
        _state.value = _state.value.copy(busy = _state.value.busy + id)
        viewModelScope.launch {
            runCatching { if (what == "loeschen") graph.rs.raw("DELETE", "/anfragen/$id") else graph.rs.raw("POST", "/anfragen/$id/$what") }
                .onSuccess {
                    graph.rs.dirty()
                    _state.value = _state.value.copy(busy = _state.value.busy - id, items = if (what == "loeschen") _state.value.items.filter { it.id != id } else _state.value.items)
                    if (what != "loeschen") load(reset = true)
                }
                .onFailure { e -> _state.value = _state.value.copy(busy = _state.value.busy - id, err = e.message) }
        }
    }
}

private val REQ_FILTERS = listOf("alle" to "Alle", "wartet" to "Wartet", "verarbeitung" to "In Arbeit", "demnaechst" to "Demnächst", "verfuegbar" to "Verfügbar")

@Composable
fun MyRequestsRoute(graph: AppGraph, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit, back: () -> Unit) {
    val vm: MyRequestsViewModel = viewModel(factory = viewModelFactory { initializer { MyRequestsViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    MyRequestsContent(st, onFilter = vm::filter, onMore = { vm.load() }, onOpen = { requestTap(it, open, openSeerr) }, onAct = vm::act, back = back)
}

@Composable
fun MyRequestsContent(st: MyRequestsState, onFilter: (String) -> Unit, onMore: () -> Unit, onOpen: (RsRequest) -> Unit, onAct: (Int, String) -> Unit, back: () -> Unit) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > list.layoutInfo.totalItemsCount - 5 } }
    LaunchedEffect(nearEnd, st.items.size) { if (nearEnd) onMore() }
    val r = st.res
    val manage = r?.entscheiden == true
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 24.dp)) {
        item(key = "head") {
            Column(Modifier.padding(horizontal = 15.dp)) {
                PageHead(if (r?.alle == true) "Alle Anfragen" else "Deine Anfragen", r?.let { "${it.gesamt} insgesamt" }, back)
                Row(Modifier.padding(top = 16.dp, bottom = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    REQ_FILTERS.forEach { (k, l) ->
                        val n = when (k) { "alle" -> r?.zahl?.alle; "wartet" -> r?.zahl?.wartet; "verarbeitung" -> r?.zahl?.verarbeitung; "verfuegbar" -> r?.zahl?.verfuegbar; else -> null }
                        Chip(if (n != null && n > 0) "$l · $n" else l, st.filter == k) { onFilter(k) }
                    }
                }
            }
        }
        items(st.items, key = { it.id }) { q -> RequestRow(q, showWho = r?.alle == true, manage = manage, busy = q.id in st.busy, onOpen = { onOpen(q) }, onAct = { onAct(q.id, it) }) }
        if (st.loading && st.items.isEmpty()) items(6, key = { "sk$it" }) {
            Box(Modifier.padding(horizontal = 15.dp, vertical = 8.dp).fillMaxWidth().height(96.dp).clip(RsShapes.card).background(c.surface))
        }
        if (!st.loading && st.items.isEmpty()) item(key = "empty") {
            EmptyNote(icon = Icons.Rounded.Inbox, title = if (st.err != null) "Konnte nicht geladen werden" else "Keine Anfragen", text = st.err ?: "Was du anfragst, erscheint hier mit seinem Stand.")
        }
    }
}

/** Eine Anfrage in der Liste: Poster, Titel, Jahr/Staffeln, wer und wann, Stand; darunter die Knöpfe für Verwalter */
@Composable
private fun RequestRow(q: RsRequest, showWho: Boolean, manage: Boolean, busy: Boolean, onOpen: () -> Unit, onAct: (String) -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().rsPressable(onOpen).padding(horizontal = 15.dp, vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(58.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(c.surface)) { at.romeserver.nativ.design.RsImage(q.poster, Modifier.fillMaxSize()) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                RsText(q.titel, Rs.type.button.copy(fontSize = 16.sp), c.text, maxLines = 2)
                RsText(listOfNotNull(if (q.art == "serie") "Serie" else "Film", q.jahr, q.staffeln?.takeIf { it.isNotEmpty() }?.let { seasonsText(it) }).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(top = 2.dp))
                RsText(listOfNotNull(if (showWho) q.von.name.ifBlank { null } else null, ago(q.wann)).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
                StatusPill(q.status, Modifier.padding(top = 6.dp), text = statusLine(q))
            }
        }
        // Verwalter: Wartendes genehmigen/ablehnen, Fehlgeschlagenes wiederholen; löschen (auch die eigene, solange sie wartet)
        val canDecide = manage && q.status == "wartet"
        val canRetry = manage && q.status == "fehler"
        val canDelete = manage || (q.eigen && q.status == "wartet")
        if (canDecide || canRetry || canDelete) {
            Row(Modifier.padding(start = 72.dp, top = 8.dp).graphicsLayer { alpha = if (busy) 0.5f else 1f }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canDecide) { SmallButton("Genehmigen", primary = true) { if (!busy) onAct("genehmigen") }; SmallButton("Ablehnen") { if (!busy) onAct("ablehnen") } }
                if (canRetry) SmallButton("Wiederholen") { if (!busy) onAct("wiederholen") }
                if (canDelete) SmallButton(if (!manage) "Zurückziehen" else "Löschen") { if (!busy) onAct("loeschen") }
            }
        }
    }
}

