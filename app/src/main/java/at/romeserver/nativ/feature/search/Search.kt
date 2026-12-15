package at.romeserver.nativ.feature.search

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.HitKind
import at.romeserver.nativ.data.IxRow
import at.romeserver.nativ.data.SearchEngine
import at.romeserver.nativ.data.SearchHit
import at.romeserver.nativ.data.SearchIndexFile
import at.romeserver.nativ.data.SearchText
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.data.SeerrPerson
import at.romeserver.nativ.data.ServerHits
import at.romeserver.nativ.data.genreColors
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.detail.GoldStar
import at.romeserver.nativ.feature.requests.SeerrRef
import at.romeserver.nativ.feature.requests.ref
import at.romeserver.nativ.ui.BarSpace
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Suche wie in der bisherigen App: Treffer bei jedem Tastendruck aus dem Verzeichnis im Gerät (Tippfehler, Originaltitel,
 * Umlaute, Wortreihenfolge), kurz danach Folgen und Personen vom Server und – mit + – was es bei Seerr zum Anfragen gibt,
 * in denselben Abschnitten wie die Bibliothek. Treffer als Liste (Bild links, Titel, Jahr · ★ · Kritiken, kurze Beschreibung),
 * Abschnitte in der Reihenfolge ihres besten Treffers, oben Filter-Chips, „Alle … zeigen“. Ohne Begriff: zuletzt gesucht
 * und Stöbern (Genres der Bibliothek).
 */

/** eine Zeile der Treffer, fertig zum Zeichnen */
@Immutable
data class SRow(
    val key: String,
    val kind: HitKind,
    val title: String,
    /** Jahr bzw. „S1:E3 · Serie“ */
    val line: String?,
    val stars: Double? = null,
    val critics: Int? = null,
    val seen: Boolean = false,
    val overview: String? = null,
    val image: String? = null,
    val backdrop: String? = null,
    val logo: String? = null,
    val id: String = "",
    val seerr: SeerrItem? = null,
    val sp: SeerrPerson? = null,
)

@Immutable data class SSection(val k: String, val title: String, val one: String, val rows: List<SRow>, val total: Int)

@Immutable data class Browse(val id: String, val name: String, val color: Long)

@Immutable
data class SearchState(
    val query: String = "",
    val sections: List<SSection> = emptyList(),
    val chips: List<Pair<String, String>> = emptyList(),
    val filter: String = "all",
    val none: Boolean = false,
    /** Server/Seerr sind unterwegs (erst nach einer Weile gezeigt) */
    val busy: Boolean = false,
    val recent: List<String> = emptyList(),
    val browse: List<Browse>? = null,
)

class SearchViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(SearchState(recent = readRecent()))
    val state: StateFlow<SearchState> = _state

    // Verzeichnis (im Gerät, je Konto): alle 10 Minuten still nachgezogen, einmal am Tag ganz neu
    private var idx: SearchIndexFile? = null
    private var prepared: SearchEngine.Prepared? = null
    private var idxJob: Job? = null
    // Server und Seerr je Begriff (normalisiert), die letzten 40
    private val server = LinkedHashMap<String, ServerHits>()
    private val seerr = LinkedHashMap<String, SeerrList>()
    private val seerrFail = HashSet<String>()
    private var lastServer: Pair<String, ServerHits>? = null
    private var lastSeerr: Pair<String, SeerrList>? = null
    private val overviews = HashMap<String, String>()
    private val ovRun = HashSet<String>()
    private var serverJob: Job? = null
    private var seerrJob: Job? = null
    private var renderJob: Job? = null
    private var ovJob: Job? = null
    private var busyJob: Job? = null

    private val file get() = java.io.File(graph.app.filesDir, "rs-suche.json")
    private val seerrOn get() = graph.rs.me.value?.dienste?.seerr != false

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { graph.rs.json.decodeFromString(SearchIndexFile.serializer(), file.readText()) }.getOrNull()
                    ?.takeIf { it.user == graph.sessions.session.value?.userId }
            }?.let { setIndex(it) }
            refreshIndex()
            loadBrowse()
        }
    }

    private suspend fun setIndex(f: SearchIndexFile) {
        idx = f
        prepared = withContext(Dispatchers.Default) { SearchEngine.Prepared(f.rows) }
        render()
    }

    /** Bereich geöffnet: Verzeichnis nachziehen, wenn es älter als 10 Minuten ist */
    fun refreshIndex() {
        val s = graph.sessions.session.value ?: return
        val o = idx
        val now = System.currentTimeMillis()
        if (idxJob?.isActive == true || (o != null && now - o.t < 10 * 60_000)) return
        val full = o == null || now - o.full > 24 * 3600_000L
        idxJob = viewModelScope.launch {
            val since = o?.let { java.time.LocalDateTime.ofEpochSecond((it.t - 120_000) / 1000, 0, java.time.ZoneOffset.UTC) }
            val got = runCatching { graph.repo.searchIndex(s, if (full) null else since) }.getOrNull() ?: return@launch
            val rows = if (full || o == null) got else {
                val map = LinkedHashMap<String, IxRow>()
                o.rows.forEach { map[it.id] = it }
                got.forEach { map[it.id] = it }
                map.values.toList()
            }
            val n = SearchIndexFile(3, s.userId, now, if (full) now else o!!.full, rows)
            withContext(Dispatchers.IO) { runCatching { file.writeText(graph.rs.json.encodeToString(SearchIndexFile.serializer(), n)) } }
            setIndex(n)
        }
    }

    private fun loadBrowse() {
        val s = graph.sessions.session.value ?: return
        val key = "rs-browse"
        val cached = graph.prefs.getString(key, null)?.split('\n')?.mapNotNull { l -> l.split('\t').takeIf { it.size == 3 && it[0] == s.userId }?.let { it[1] to it[2] } }
        fun put(l: List<Pair<String, String>>) {
            val cols = genreColors(l.map { it.second })
            _state.value = _state.value.copy(browse = l.mapIndexed { i, (id, n) -> Browse(id, n, cols[i]) })
        }
        if (!cached.isNullOrEmpty()) put(cached)
        viewModelScope.launch {
            val l = runCatching { graph.repo.browseGenres(s) }.getOrNull() ?: run { if (cached.isNullOrEmpty()) _state.value = _state.value.copy(browse = emptyList()); return@launch }
            put(l)
            graph.prefs.edit().putString(key, l.joinToString("\n") { "${s.userId}\t${it.first}\t${it.second}" }).apply()
        }
    }

    private fun readRecent() = graph.prefs.getString("rs-search-recent", "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun query(q: String) {
        val qn = SearchText.norm(q)
        val was = SearchText.norm(_state.value.query)
        _state.value = _state.value.copy(query = q, filter = if (qn.isEmpty() || !qn.startsWith(was.take(1))) "all" else _state.value.filter)
        render()
        refreshIndex()
        // Server: kurz nach dem Tippen; Seerr etwas später (langsamer)
        serverJob?.cancel()
        if (qn.length >= 2 && !fresh(qn)) serverJob = viewModelScope.launch {
            delay(220)
            val s = graph.sessions.session.value ?: return@launch
            runCatching { graph.repo.searchServer(s, q.trim()) }.onSuccess { r ->
                server[qn] = r; lastServer = qn to r
                while (server.size > 40) server.remove(server.keys.first())
                render()
            }
        }
        seerrJob?.cancel()
        if (seerrOn && qn.length >= 2 && !seerr.containsKey(qn)) seerrJob = viewModelScope.launch {
            delay(350)
            runCatching { graph.rs.get<SeerrList>("/seerr/suche?q=" + android.net.Uri.encode(q.trim())) }
                .onSuccess { l -> seerr[qn] = l; lastSeerr = qn to l; while (seerr.size > 40) seerr.remove(seerr.keys.first()) }
                .onFailure { seerrFail += qn }
            render()
        }
        // „sucht …“ nur zeigen, wenn es wirklich dauert
        busyJob?.cancel()
        _state.value = _state.value.copy(busy = false)
        if (qn.length >= 2) busyJob = viewModelScope.launch {
            delay(650)
            if (serverJob?.isActive == true || seerrJob?.isActive == true) _state.value = _state.value.copy(busy = true)
            serverJob?.join(); seerrJob?.join()
            _state.value = _state.value.copy(busy = false)
        }
    }

    private fun fresh(qn: String): Boolean {
        val d = server[qn] ?: return false
        if (System.currentTimeMillis() - d.t > 5 * 60_000) { server.remove(qn); return false }
        return true
    }

    fun filter(f: String) { _state.value = _state.value.copy(filter = f); render() }

    /** Treffer neu rechnen (im Hintergrund – die letzte Rechnung gewinnt) */
    private fun render() {
        val st = _state.value
        val q = st.query
        val qn = SearchText.norm(q)
        renderJob?.cancel()
        if (qn.isEmpty()) { _state.value = st.copy(sections = emptyList(), chips = emptyList(), none = false); return }
        val s = graph.sessions.session.value
        renderJob = viewModelScope.launch {
            var sv = server[qn]; var svStale = false
            if (sv == null) lastServer?.takeIf { (k, _) -> qn.startsWith(k) || k.startsWith(qn) }?.let { sv = it.second; svStale = true }
            var sr = seerr[qn]; var srStale = false
            if (sr == null) lastSeerr?.takeIf { (k, _) -> qn.startsWith(k) || k.startsWith(qn) }?.let { sr = it.second; srStale = true }
            val ov = HashMap(overviews)
            val r = withContext(Dispatchers.Default) {
                SearchEngine.run(
                    q, prepared, sv, svStale, server.containsKey(qn), sr, srStale, seerrOn, seerr.containsKey(qn) || qn in seerrFail, st.filter, overviews = ov,
                )
            }
            val sections = r.sections.map { sec -> SSection(sec.k, sec.title, sec.one, sec.hits.map { h -> row(h, s, sv, ov) }, sec.total) }
            _state.value = _state.value.copy(sections = sections, chips = r.chips, none = r.none, filter = if (r.chips.none { it.first == _state.value.filter }) "all" else _state.value.filter)
            needOverviews(r.needOverview)
        }
    }

    private fun row(h: SearchHit, s: at.romeserver.nativ.data.Session?, sv: ServerHits?, ov: Map<String, String>): SRow {
        val repo = graph.repo
        h.seerr?.let { x ->
            return SRow(h.key, h.kind, x.titel, x.jahr, stars = x.bewertung?.takeIf { it > 0 && x.stimmen >= 15 }, overview = x.text.ifBlank { null }, image = x.poster, seerr = x)
        }
        h.sp?.let { p -> return SRow(h.key, h.kind, p.name, "Person", image = p.bild, sp = p) }
        h.pe?.let { p -> return SRow(h.key, h.kind, p.name, "Person", image = p.img, id = p.id) }
        h.ep?.let { e ->
            val se = if (e.s != null && e.e != null) "S${e.s}:E${e.e}" else null
            return SRow(h.key, h.kind, e.name, listOfNotNull(e.series.ifBlank { null }, se).joinToString(" · "), seen = e.played, overview = e.overview, image = e.img, id = e.id)
        }
        val l = h.lib!!
        val yr = if (l.y <= 0) null else if (l.k == "s") l.y.toString() + when { l.cont -> " – heute"; l.end > 0 && l.end != l.y -> " – ${l.end}"; else -> "" } else l.y.toString()
        return SRow(
            h.key, h.kind, l.name, yr, stars = l.cr.takeIf { it > 0 }, critics = l.rt.takeIf { it > 0 }?.toInt(), seen = l.played,
            overview = (ov[l.id] ?: sv?.overviews?.get(l.id))?.ifBlank { null },
            image = s?.let { repo.imageUrl(it, l.id, "Primary", l.pt, 420) },
            backdrop = s?.let { repo.imageUrl(it, l.id, "Backdrop", l.bt, 1280) },
            logo = s?.let { repo.imageUrl(it, l.id, "Logo", l.lt, 640) },
            id = l.id,
        )
    }

    /** Beschreibungen nachholen, die das Verzeichnis nicht kennt (nur für die gezeigten Zeilen, gebündelt) */
    private fun needOverviews(ids: List<String>) {
        val want = ids.filter { it !in overviews && it !in ovRun }
        if (want.isEmpty()) return
        ovJob?.cancel()
        ovJob = viewModelScope.launch {
            delay(180)
            val s = graph.sessions.session.value ?: return@launch
            val list = want.take(40)
            ovRun += list
            runCatching { graph.repo.overviews(s, list) }.onSuccess { overviews.putAll(it) }
            ovRun -= list.toSet()
            render()
        }
    }

    /** Begriff merken (wenn ein Treffer geöffnet wird) – neueste zuerst, höchstens acht */
    fun remember() {
        val t = _state.value.query.trim()
        if (t.length < 2) return
        val l = (listOf(t) + _state.value.recent.filter { !it.equals(t, true) }).take(8)
        graph.prefs.edit().putString("rs-search-recent", l.joinToString("\n")).apply()
        _state.value = _state.value.copy(recent = l)
    }

    fun forget(t: String) {
        val l = _state.value.recent - t
        graph.prefs.edit().putString("rs-search-recent", l.joinToString("\n")).apply()
        _state.value = _state.value.copy(recent = l)
    }
}

@Composable
fun SearchRoute(graph: AppGraph, active: Boolean, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit) {
    val vm: SearchViewModel = viewModel(factory = viewModelFactory { initializer { SearchViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(active) { if (active) vm.refreshIndex() }
    SearchContent(
        st, focus = active,
        onQuery = vm::query,
        onFilter = vm::filter,
        onRecent = vm::query,
        onForget = vm::forget,
        onBrowse = { open(Route.Library("g:" + it.id, it.name)) },
        onRow = { r ->
            vm.remember()
            when {
                r.seerr != null -> openSeerr(r.seerr.ref())
                r.sp != null -> open(Route.SeerrPerson(r.sp.id, r.sp.name, r.sp.bild))
                r.kind == HitKind.PERSON -> open(Route.Person(r.id, r.title, r.image))
                r.kind == HitKind.EPISODE -> open(Route.Episode(r.id, r.title, r.image))
                else -> open(Route.Detail(r.id, r.title, r.image, r.backdrop, r.logo))
            }
        },
        onAdd = { r -> vm.remember(); r.seerr?.let { openSeerr(it.ref().copy(request = true)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchContent(
    st: SearchState,
    focus: Boolean,
    onQuery: (String) -> Unit,
    onFilter: (String) -> Unit,
    onRecent: (String) -> Unit,
    onForget: (String) -> Unit,
    onBrowse: (Browse) -> Unit,
    onRow: (SRow) -> Unit,
    onAdd: (SRow) -> Unit,
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fr = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    val fm = LocalFocusManager.current
    // Bereich geöffnet → gleich tippen können
    LaunchedEffect(focus) { if (focus && st.query.isEmpty()) runCatching { fr.requestFocus() } }
    val list = rememberLazyListState()
    // Scrollen in den Treffern: Tastatur weg
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) { kb?.hide(); fm.clearFocus() } }
    // neuer Filter: wieder oben anfangen
    LaunchedEffect(st.filter) { list.scrollToItem(0) }
    val has = SearchText.norm(st.query).isNotEmpty()
    Column(Modifier.fillMaxSize()) {
        RsText("Suche", Rs.type.pageTitle, c.text, Modifier.padding(top = top + 16.dp, start = 15.dp, end = 15.dp))
        // Suchfeld
        Row(
            Modifier.padding(top = 14.dp, start = 15.dp, end = 15.dp).fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(c.surface)
                .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(25.dp)).padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = c.textDim, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (st.query.isEmpty()) RsText("Filme, Serien, Personen …", Rs.type.body.copy(fontSize = 16.sp), c.textDim)
                BasicTextField(
                    st.query, onQuery, singleLine = true,
                    textStyle = TextStyle(fontSize = 16.sp, color = c.text), cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { kb?.hide() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(fr),
                )
            }
            if (st.busy) {
                androidx.compose.material.CircularProgressIndicator(Modifier.size(18.dp), color = c.textDim, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            if (st.query.isNotEmpty()) {
                Box(Modifier.size(38.dp).clip(CircleShape).rsPressable { onQuery(""); runCatching { fr.requestFocus() } }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, "Leeren", tint = c.textDim, modifier = Modifier.size(20.dp))
                }
            }
        }
        // Filter: Alle · Filme · Serien … (nur, wenn es mehr als einen Abschnitt gibt)
        if (has && st.chips.isNotEmpty()) {
            Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                st.chips.forEach { (k, l) -> at.romeserver.nativ.design.Chip(l, st.filter == k) { onFilter(k) } }
            }
        }
        LazyColumn(
            state = list, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = if (has) 8.dp else 14.dp, bottom = bottom + BarSpace + 16.dp),
        ) {
            if (!has) {
                if (st.recent.isNotEmpty()) item(key = "rh") {
                    Column(Modifier.padding(horizontal = 15.dp)) {
                        Head("Zuletzt gesucht", null)
                        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            st.recent.forEach { t -> RecentChip(t, { onRecent(t) }, { onForget(t) }) }
                        }
                    }
                }
                item(key = "browse") { BrowseGrid(st.browse, onBrowse, Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) }
                return@LazyColumn
            }
            if (st.none) item(key = "none") {
                Row(Modifier.padding(horizontal = 15.dp, vertical = 18.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.SearchOff, null, tint = c.textDim, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        RsText("Nichts gefunden", Rs.type.button.copy(fontSize = 16.sp), c.text)
                        RsText("für „${st.query.trim()}“ – weder in deiner Bibliothek noch zum Anfragen.", Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, maxLines = 3)
                    }
                }
            }
            st.sections.forEach { sec ->
                item(key = "h:" + sec.k) {
                    Box(Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(220), fadeOutSpec = tween(120))) {
                        Head(sec.title, if (st.filter == "all" && sec.total > 1) sec.total.toString() else null, Modifier.padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 4.dp))
                    }
                }
                items(sec.rows, key = { sec.k + "/" + it.key }) { r ->
                    Box(Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(220), fadeOutSpec = tween(120))) {
                        HitRow(r, { onRow(r) }, { onAdd(r) })
                    }
                }
                if (st.filter == "all" && sec.total > sec.rows.size) item(key = "a:" + sec.k) {
                    Row(
                        Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(220), fadeOutSpec = tween(120))
                            .padding(start = 9.dp, top = 2.dp, bottom = 6.dp).clip(RoundedCornerShape(8.dp)).rsPressable { onFilter(sec.k) }.padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RsText("Alle ${sec.total} ${if (sec.total == 1) sec.one else sec.title} zeigen", Rs.type.button.copy(fontSize = 14.5.sp), c.accentText)
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.accentText, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/** Überschrift eines Abschnitts, daneben klein die Zahl */
@Composable
private fun Head(title: String, count: String?, modifier: Modifier = Modifier) {
    val c = Rs.colors
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        RsText(title, Rs.type.sectionTitle.copy(fontSize = 20.sp, lineHeight = 25.sp), c.text)
        count?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), c.textDim, Modifier.padding(start = 8.dp, bottom = 2.dp)) }
    }
}

/** Treffer als Zeile (wie Affinity): Bild links, Titel, Jahr · ★ · Kritiken, kurze Beschreibung; Anfragen rechts mit + */
@Composable
fun HitRow(r: SRow, onClick: () -> Unit, onAdd: () -> Unit) {
    val c = Rs.colors
    val wide = r.kind == HitKind.EPISODE
    val round = r.kind == HitKind.PERSON
    Row(Modifier.fillMaxWidth().rsPressable(onClick).padding(horizontal = 15.dp, vertical = 7.dp), verticalAlignment = if (round) Alignment.CenterVertically else Alignment.Top) {
        val shape = if (round) CircleShape else RoundedCornerShape(8.dp)
        val mod = when { wide -> Modifier.width(116.dp).aspectRatio(16f / 9f); round -> Modifier.size(60.dp); else -> Modifier.width(60.dp).aspectRatio(2f / 3f) }
        Box(mod.clip(shape).background(c.surface2), contentAlignment = Alignment.Center) {
            val icon = when (r.kind) { HitKind.SERIES, HitKind.EPISODE -> Icons.Rounded.Tv; HitKind.COLLECTION -> Icons.Rounded.VideoLibrary; HitKind.PERSON -> Icons.Rounded.Person; else -> Icons.Rounded.Movie }
            Icon(icon, null, tint = c.textDim.copy(alpha = 0.5f), modifier = Modifier.size(24.dp))
            if (r.image != null) RsImage(r.image, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(top = if (round) 0.dp else 2.dp)) {
            BasicText(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = c.text))
            MetaLine(r, Modifier.padding(top = 3.dp))
            r.overview?.let {
                BasicText(it, Modifier.padding(top = 4.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontSize = 13.sp, lineHeight = 17.5.sp, color = c.textDim.copy(alpha = 0.85f)))
            }
        }
        r.seerr?.let { x ->
            Spacer(Modifier.width(10.dp))
            // anfragbar: + in der Akzentfarbe; schon angefragt: kleine Uhr (gesperrt: Verbot)
            val free = x.status.isEmpty()
            Box(
                Modifier.padding(top = 18.dp).size(40.dp).clip(CircleShape)
                    .background(if (free) c.accentFill.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f))
                    .border(1.dp, if (free) c.accentFill.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f), CircleShape)
                    .rsPressable(if (free) onAdd else onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (free) Icons.Rounded.Add else if (x.status == "gesperrt") Icons.Rounded.Block else Icons.Rounded.Schedule,
                    if (free) "${x.titel} anfragen" else "Angefragt",
                    tint = if (free) c.accentText else c.textDim, modifier = Modifier.size(if (free) 24.dp else 20.dp),
                )
            }
        }
    }
}

/** „2014 · ★ 8,7 · 🍅 72 % · Gesehen“ */
@Composable
private fun MetaLine(r: SRow, modifier: Modifier) {
    val c = Rs.colors
    val st = TextStyle(fontSize = 13.5.sp, lineHeight = 18.sp, color = c.textDim)
    val parts = ArrayList<@Composable androidx.compose.foundation.layout.RowScope.() -> Unit>()
    r.line?.let { l -> parts += { BasicText(l, style = st, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)) } }
    r.stars?.let { v ->
        parts += {
            Icon(GoldStar, null, tint = Color.Unspecified, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
            BasicText(String.format(java.util.Locale.GERMAN, "%.1f", v), style = st)
        }
    }
    r.critics?.let { v ->
        parts += {
            // wie Rotten Tomatoes: frisch rot, faul grün
            Box(Modifier.size(11.dp).clip(CircleShape).background(if (v >= 60) Color(0xFFE5402F) else Color(0xFF6BA544)))
            Spacer(Modifier.width(4.dp))
            BasicText("$v %", style = st)
        }
    }
    if (r.seen) parts += { BasicText("Gesehen", style = st.copy(color = c.accentText)) }
    if (parts.isEmpty()) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, p ->
            if (i > 0) BasicText("  ·  ", style = st.copy(color = c.textDim.copy(alpha = 0.6f)))
            p()
        }
    }
}

@Composable
private fun RecentChip(t: String, onClick: () -> Unit, onForget: () -> Unit) {
    val c = Rs.colors
    Row(
        Modifier.height(38.dp).clip(RoundedCornerShape(19.dp)).background(c.surface).border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(19.dp))
            .rsPressable(onClick).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Schedule, null, tint = c.textDim, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        RsText(t, Rs.type.body.copy(fontSize = 14.5.sp), c.text)
        Box(Modifier.size(30.dp).clip(CircleShape).rsPressable(onForget), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "„$t“ vergessen", tint = c.textDim.copy(alpha = 0.7f), modifier = Modifier.size(15.dp))
        }
    }
}

/** Stöbern: große Farbkacheln nur mit dem Namen des Genres (zwei je Zeile) */
@Composable
private fun BrowseGrid(list: List<Browse>?, onBrowse: (Browse) -> Unit, modifier: Modifier) {
    if (list != null && list.isEmpty()) return
    val c = Rs.colors
    Column(modifier) {
        Head("Stöbern", null, Modifier.padding(top = 10.dp, bottom = 12.dp))
        val tiles = list?.take(8)
        (0 until 4).forEach { row ->
            Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                (0 until 2).forEach { col ->
                    val g = tiles?.getOrNull(row * 2 + col)
                    val mod = Modifier.weight(1f).height(76.dp).clip(RoundedCornerShape(14.dp))
                    if (g == null) Box(mod.background(if (tiles == null) c.surface else Color.Transparent))
                    else Box(
                        mod.background(
                            androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(g.color), Color(g.color).copy(alpha = 0.72f).compositeOverBlack())),
                        ).rsPressable { onBrowse(g) }.padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        BasicText(g.name, maxLines = 2, style = TextStyle(fontSize = 16.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Start))
                    }
                }
            }
        }
    }
}

private fun Color.compositeOverBlack(): Color = Color(red * alpha, green * alpha, blue * alpha, 1f)
