package at.romeserver.nativ.feature.search

import at.romeserver.nativ.design.wheel
import androidx.compose.ui.draw.drawWithCache
import at.romeserver.nativ.design.RsShapes
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.Dp
import at.romeserver.nativ.design.RsFont
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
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
 * in denselben Abschnitten wie die Bibliothek. Oben der beste Treffer groß mit Bild (wie bei Apple TV), darunter die
 * Abschnitte in der Reihenfolge ihres besten Treffers: Poster, Titel, Jahr · ★ und zwei Zeilen Beschreibung; Personen als
 * Reihe runder Bilder. „Alle zeigen“ öffnet einen Abschnitt ganz. Ohne Begriff: zuletzt gesucht und Stöbern.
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

@Immutable data class Browse(val id: String, val name: String, val color: Long, val image: String? = null)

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
    /** eindeutiger bester Treffer (Suchmaschine) – nur dann groß oben */
    val topKey: String? = null,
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
    private var ovJob: Job? = null
    private var serverJob: Job? = null
    private var seerrJob: Job? = null
    private var renderJob: Job? = null
    private var busyJob: Job? = null

    private val file get() = java.io.File(graph.platform.filesDir, "rs-suche.json")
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
        val cached = graph.prefs.getString(key, null)?.split('\n')?.mapNotNull { l ->
            l.split('\t').takeIf { it.size >= 3 && it[0] == s.userId }?.let { at.romeserver.nativ.data.GenreTile(it[1], it[2], it.getOrElse(3) { "" }, it.getOrElse(4) { "" }) }
        }
        fun put(l: List<at.romeserver.nativ.data.GenreTile>) {
            val cols = genreColors(l.map { it.name })
            _state.value = _state.value.copy(browse = l.mapIndexed { i, g -> Browse(g.id, g.name, cols[i], if (g.artId.isEmpty()) null else graph.repo.imageUrl(s, g.artId, "Backdrop", g.artTag, 640)) })
        }
        if (!cached.isNullOrEmpty()) put(cached)
        viewModelScope.launch {
            val l = runCatching { graph.repo.browseGenres(s) }.getOrNull() ?: run { if (cached.isNullOrEmpty()) _state.value = _state.value.copy(browse = emptyList()); return@launch }
            // Bilder gerade nicht zu bekommen: die gemerkten behalten
            val old = cached.orEmpty().associateBy { it.name }
            val full = l.map { g -> if (g.artId.isEmpty()) old[g.name]?.let { g.copy(artId = it.artId, artTag = it.artTag) } ?: g else g }
            if (full != cached) put(full)
            graph.prefs.edit().putString(key, full.joinToString("\n") { "${s.userId}\t${it.id}\t${it.name}\t${it.artId}\t${it.artTag}" }).apply()
        }
    }

    // je Profil (Server + Benutzer) – sonst sah jedes Profil, was die anderen gesucht haben
    private fun recentKey() = "rs-search-recent@" + graph.sessions.session.value?.let { it.server.trimEnd('/') + "|" + it.userId }.orEmpty()

    private fun readRecent() = graph.prefs.getString(recentKey(), "").orEmpty().split('\n').filter { it.isNotBlank() }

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
            runCatching { graph.rs.get<SeerrList>("/seerr/suche?q=" + java.net.URLEncoder.encode(q.trim(), "UTF-8").replace("+", "%20")) }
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
        if (qn.isEmpty()) { _state.value = st.copy(sections = emptyList(), chips = emptyList(), none = false, topKey = null); return }
        val s = graph.sessions.session.value
        renderJob = viewModelScope.launch {
            var sv = server[qn]; var svStale = false
            if (sv == null) lastServer?.takeIf { (k, _) -> qn.startsWith(k) || k.startsWith(qn) }?.let { sv = it.second; svStale = true }
            var sr = seerr[qn]; var srStale = false
            if (sr == null) lastSeerr?.takeIf { (k, _) -> qn.startsWith(k) || k.startsWith(qn) }?.let { sr = it.second; srStale = true }
            val ov = HashMap(overviews)
            val r = withContext(Dispatchers.Default) {
                SearchEngine.run(
                    q, prepared, sv, svStale, server.containsKey(qn), sr, srStale, seerrOn, seerr.containsKey(qn) || qn in seerrFail, st.filter, lim0 = 5, overviews = ov,
                )
            }
            val sections = r.sections.map { sec -> SSection(sec.k, sec.title, sec.one, sec.hits.map { h -> row(h, s, sv, ov) }, sec.total) }
            _state.value = _state.value.copy(sections = sections, chips = r.chips, none = r.none, topKey = r.topKey, filter = if (r.chips.none { it.first == _state.value.filter }) "all" else _state.value.filter)
            needOverviews(r.needOverview)
        }
    }

    private fun row(h: SearchHit, s: at.romeserver.nativ.data.Session?, sv: ServerHits?, ov: Map<String, String>): SRow {
        val repo = graph.repo
        h.seerr?.let { x ->
            return SRow(h.key, h.kind, x.titel, x.jahr, stars = x.bewertung?.takeIf { it > 0 && x.stimmen >= 15 }, overview = x.text.ifBlank { null }, image = x.poster, backdrop = x.hinter?.replace("/w780/", "/w1280/"), seerr = x)
        }
        h.sp?.let { p -> return SRow(h.key, h.kind, p.name, null, image = p.bild, sp = p) }
        h.pe?.let { p -> return SRow(h.key, h.kind, p.name, null, image = p.img, id = p.id) }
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
        graph.prefs.edit().putString(recentKey(), l.joinToString("\n")).apply()
        _state.value = _state.value.copy(recent = l)
    }

    fun forget(t: String) {
        val l = _state.value.recent - t
        graph.prefs.edit().putString(recentKey(), l.joinToString("\n")).apply()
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
    // breit: über die ganze Seite, Treffer als Poster wie in der Bibliothek
    val wide = Rs.layout.wide
    val side = if (wide) Rs.layout.pad - 15.dp else 0.dp
    val cols = if (wide) at.romeserver.nativ.design.gridCols(at.romeserver.nativ.platform.screenDp().width - Rs.layout.rail - Rs.layout.pad * 2) else 1
    Column(Modifier.fillMaxSize()) {
        RsText("Suche", Rs.type.pageTitle, c.text, Modifier.padding(top = top + 16.dp, start = 15.dp + side, end = 15.dp + side))
        // Suchfeld
        Row(
            Modifier.padding(top = 14.dp, start = 15.dp + side, end = 15.dp + side).widthIn(max = if (wide) 860.dp else Dp.Unspecified).fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(c.surface)
                .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(25.dp)).padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = c.textDim, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (st.query.isEmpty()) RsText("Filme, Serien, Personen …", Rs.type.body.copy(fontSize = 16.sp), c.textDim)
                BasicTextField(
                    st.query, onQuery, singleLine = true,
                    textStyle = TextStyle(fontFamily = RsFont.family, fontSize = 16.sp, color = c.text), cursorBrush = SolidColor(c.accent),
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
        LazyColumn(
            state = list, modifier = Modifier.fillMaxSize().wheel(list),
            contentPadding = PaddingValues(top = if (has) 8.dp else 14.dp, bottom = bottom + BarSpace + 16.dp, start = side, end = side),
        ) {
            if (!has) {
                if (st.recent.isNotEmpty()) item(key = "rh") {
                    Column(Modifier.padding(horizontal = 15.dp)) {
                        Head("Zuletzt gesucht", null)
                        if (wide) androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            st.recent.forEach { t -> RecentPill(t, { onRecent(t) }, { onForget(t) }) }
                        } else Column(Modifier.padding(top = 4.dp)) { st.recent.take(5).forEach { t -> RecentRow(t, { onRecent(t) }, { onForget(t) }) } }
                    }
                }
                item(key = "browse") { BrowseGrid(st.browse, onBrowse, Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) }
                return@LazyColumn
            }
            if (st.none) item(key = "none") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    RsText("Nichts gefunden", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text)
                    RsText("Weder in deiner Bibliothek noch zum Anfragen.", Rs.type.body.copy(fontSize = 15.sp), c.textDim, Modifier.padding(top = 6.dp), align = TextAlign.Center)
                }
            }
            // ein Abschnitt ganz geöffnet: zurück zu allen
            if (st.filter != "all") item(key = "back") {
                Row(
                    Modifier.padding(start = 9.dp, top = 6.dp).clip(RoundedCornerShape(8.dp)).rsPressable { onFilter("all") }.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, tint = c.accentText, modifier = Modifier.size(20.dp))
                    RsText("Alle Ergebnisse", Rs.type.button.copy(fontSize = 15.sp), c.accentText)
                }
            }
            // bester Treffer groß oben (nur bei „Alle“ und wenn es ein Bild dazu gibt)
            val first = st.sections.firstOrNull()?.rows?.firstOrNull()
            val top = first?.takeIf { st.filter == "all" && it.key == st.topKey && it.backdrop != null && it.kind != HitKind.PERSON && it.kind != HitKind.EPISODE }
            val head = st.sections.firstOrNull()
            // breit: bester Treffer als Querbild, daneben gleich große Poster aus demselben Abschnitt
            val span = (cols + 1) / 2
            val beside = if (wide && top != null && head != null && head.k != "p" && head.k != "e") head.rows.drop(1).take(cols - span) else emptyList()
            if (wide && top != null) item(key = "top") {
                Column(Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(220), fadeOutSpec = tween(120)).padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 10.dp)) {
                    SecHead(head!!) { onFilter(head.k) }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val one = (maxWidth - HitGap * (cols - 1)) / cols
                        Row(horizontalArrangement = Arrangement.spacedBy(HitGap)) {
                            TopHit(top, { onRow(top) }, { onAdd(top) }, Modifier.width(one * span + HitGap * (span - 1)).height(one * 1.5f), sized = true)
                            beside.forEach { r -> HitCard(r, one, { onRow(r) }, { onAdd(r) }) }
                        }
                    }
                }
            } else if (top != null) item(key = "top") {
                Box(Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(220), fadeOutSpec = tween(120))) {
                    TopHit(top, { onRow(top) }, { onAdd(top) }, Modifier.padding(start = 15.dp, end = 15.dp, top = 10.dp, bottom = 6.dp))
                }
            }
            st.sections.forEach { sec ->
                val rows = if (top != null && sec.rows.firstOrNull() == top) sec.rows.drop(1 + beside.size) else sec.rows
                if (rows.isEmpty()) return@forEach
                if (!(wide && top != null && sec == head)) item(key = "h:" + sec.k) {
                    Box(Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(220), fadeOutSpec = tween(120))) {
                        if (wide) Box(Modifier.padding(start = 15.dp, end = 15.dp, top = 26.dp)) { SecHead(sec) { onFilter(sec.k) } }
                        else Head(sec.title, null, Modifier.padding(start = 15.dp, end = 15.dp, top = 22.dp, bottom = 6.dp))
                    }
                }
                if (sec.k == "p") item(key = "p:row") {
                    // Personen als Reihe runder Bilder
                    LazyRow(contentPadding = PaddingValues(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(220), fadeOutSpec = tween(120))) {
                        items(rows, key = { it.key }) { r -> PersonBubble(r) { onRow(r) } }
                    }
                } else if (wide) {
                    // Folgen sind Querbilder: halb so viele je Zeile
                    val per = if (sec.k == "e") (cols / 2).coerceAtLeast(2) else cols
                    items(rows.chunked(per), key = { sec.k + "/" + it.first().key }) { l ->
                        Box(Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(220), fadeOutSpec = tween(120))) { HitRows(l, per, onRow, onAdd) }
                    }
                } else items(rows, key = { sec.k + "/" + it.key }) { r ->
                    Box(Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(220), fadeOutSpec = tween(120))) {
                        HitRow(r, { onRow(r) }, { onAdd(r) })
                    }
                }
                if (!wide && st.filter == "all" && sec.total > sec.rows.size) item(key = "a:" + sec.k) {
                    Row(
                        Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(220), fadeOutSpec = tween(120))
                            .padding(start = 9.dp, top = 4.dp).clip(RoundedCornerShape(8.dp)).rsPressable { onFilter(sec.k) }.padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RsText("Alle ${sec.total} zeigen", Rs.type.button.copy(fontSize = 15.sp), c.accentText)
                    }
                }
            }
        }
    }
}

/** bester Treffer: breites Bild, darauf Logo bzw. Titel und Jahr · ★ · Art; bei Anfragen rechts unten das + */
@Composable
private fun TopHit(r: SRow, onClick: () -> Unit, onAdd: () -> Unit, modifier: Modifier, sized: Boolean = false) {
    val c = Rs.colors
    val warm = at.romeserver.nativ.feature.requests.LocalSeerrWarm.current
    Box((if (sized) modifier else modifier.fillMaxWidth().aspectRatio(16f / 9f)).clip(RoundedCornerShape(16.dp)).background(c.surface).rsPressable({ r.seerr?.let { warm(it.art, it.tmdb, it.hinter, it.poster) } }, onClick)) {
        RsImage(r.backdrop, Modifier.fillMaxSize(), ground = false)
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(if (sized) 26.dp else 16.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                if (r.logo != null) coil3.compose.AsyncImage(filterQuality = at.romeserver.nativ.design.imageQuality(),
                    model = r.logo, contentDescription = r.title, contentScale = androidx.compose.ui.layout.ContentScale.Fit, alignment = Alignment.BottomStart,
                    modifier = Modifier.fillMaxWidth(0.62f).height(if (sized) 92.dp else 58.dp),
                ) else BasicText(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = RsFont.family, fontSize = if (sized) 34.sp else 24.sp, lineHeight = if (sized) 39.sp else 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
                val kind = when (r.kind) { HitKind.SERIES -> "Serie"; HitKind.COLLECTION -> "Sammlung"; else -> "Film" }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val st = TextStyle(fontFamily = RsFont.family, fontSize = 14.sp, lineHeight = 18.sp, color = Color.White.copy(alpha = 0.85f))
                    BasicText(listOfNotNull(kind, r.line).joinToString("  ·  "), style = st)
                    r.stars?.let { v ->
                        BasicText("  ·  ", style = st)
                        Icon(GoldStar, null, tint = Color.Unspecified, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        BasicText(String.format(java.util.Locale.US, "%.1f", v), style = st)
                    }
                }
            }
            r.seerr?.let { x ->
                val free = x.status.isEmpty()
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(if (free) c.accentFill else Color.Black.copy(alpha = 0.45f)).rsPressable(if (free) onAdd else onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (free) Icons.Rounded.Add else Icons.Rounded.Schedule, if (free) "Anfragen" else "Angefragt", tint = if (free) c.onAccent else Color.White, modifier = Modifier.size(if (free) 26.dp else 21.dp))
                }
            }
        }
    }
}

/** Person: rundes Bild, Name darunter */
@Composable
private fun PersonBubble(r: SRow, onClick: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.width(if (Rs.layout.wide) 144.dp else 104.dp).rsPressable(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(if (Rs.layout.wide) 140.dp else 100.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Person, null, tint = c.textDim.copy(alpha = 0.5f), modifier = Modifier.size(34.dp))
            if (r.image != null) RsImage(r.image, Modifier.fillMaxSize())
        }
        RsText(r.title, Rs.type.cardSub.copy(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.9f), Modifier.padding(top = 8.dp), maxLines = 2, align = TextAlign.Center)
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

/** Treffer als Zeile: Poster links, Titel, Jahr · ★, zwei Zeilen Beschreibung – Anfragen rechts mit + (angefragt: Uhr) */
@Composable
fun HitRow(r: SRow, onClick: () -> Unit, onAdd: () -> Unit) {
    val c = Rs.colors
    val wide = r.kind == HitKind.EPISODE
    val round = r.kind == HitKind.PERSON
    val warm = at.romeserver.nativ.feature.requests.LocalSeerrWarm.current
    Row(
        Modifier.fillMaxWidth().rsPressable({ r.seerr?.let { warm(it.art, it.tmdb, it.hinter, it.poster) } }, onClick).padding(horizontal = 15.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = if (round) CircleShape else RoundedCornerShape(9.dp)
        // größer: Poster sind das, woran man einen Titel erkennt
        val mod = when { wide -> Modifier.width(170.dp).aspectRatio(16f / 9f); round -> Modifier.size(88.dp); else -> Modifier.width(94.dp).aspectRatio(2f / 3f) }
        Box(mod.clip(shape).background(c.surface2), contentAlignment = Alignment.Center) {
            val icon = when (r.kind) { HitKind.SERIES, HitKind.EPISODE -> Icons.Rounded.Tv; HitKind.COLLECTION -> Icons.Rounded.VideoLibrary; HitKind.PERSON -> Icons.Rounded.Person; else -> Icons.Rounded.Movie }
            Icon(icon, null, tint = c.textDim.copy(alpha = 0.45f), modifier = Modifier.size(26.dp))
            if (r.image != null) RsImage(r.image, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            BasicText(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = RsFont.family, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, color = c.text))
            MetaLine(r, Modifier.padding(top = 3.dp))
            r.overview?.let {
                BasicText(it, Modifier.padding(top = 6.dp), maxLines = 3, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, lineHeight = 19.5.sp, color = c.textDim.copy(alpha = 0.85f)))
            }
        }
        r.seerr?.let { x ->
            val free = x.status.isEmpty()
            Box(Modifier.padding(start = 6.dp).size(44.dp).clip(CircleShape).rsPressable(if (free) onAdd else onClick), contentAlignment = Alignment.Center) {
                Icon(
                    if (free) Icons.Rounded.Add else if (x.status == "gesperrt") Icons.Rounded.Block else Icons.Rounded.Schedule,
                    if (free) "${x.titel} anfragen" else "Angefragt",
                    tint = if (free) c.accentText else c.textDim.copy(alpha = 0.7f), modifier = Modifier.size(if (free) 28.dp else 21.dp),
                )
            }
        }
    }
}

/** Abstand der Treffer-Poster am Rechner */
private val HitGap = 20.dp

/** Abschnitt am Rechner: Überschrift, rechts „Alle 12 zeigen“ */
@Composable
private fun SecHead(sec: SSection, onAll: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        RsText(sec.title, Rs.type.sectionTitle, Rs.colors.text, Modifier.weight(1f))
        if (sec.total > sec.rows.size) RsText("Alle ${sec.total} zeigen", Rs.type.button, Rs.colors.accentText, Modifier.clip(RoundedCornerShape(8.dp)).rsPressable(onAll).padding(horizontal = 6.dp, vertical = 4.dp))
    }
}

/** Treffer als Poster (Rechner): wie in der Bibliothek; zum Anfragen rechts unten das +, Angefragtes mit Uhr */
@Composable
private fun HitCard(r: SRow, width: Dp, onClick: () -> Unit, onAdd: () -> Unit) {
    val c = Rs.colors
    val warm = at.romeserver.nativ.feature.requests.LocalSeerrWarm.current
    Column(Modifier.width(width).rsPressable({ r.seerr?.let { warm(it.art, it.tmdb, it.hinter, it.poster) } }, onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(if (r.kind == HitKind.EPISODE) 16f / 9f else 2f / 3f).clip(RsShapes.card).background(c.surface2), contentAlignment = Alignment.Center) {
            val icon = when (r.kind) { HitKind.SERIES, HitKind.EPISODE -> Icons.Rounded.Tv; HitKind.COLLECTION -> Icons.Rounded.VideoLibrary; HitKind.PERSON -> Icons.Rounded.Person; else -> Icons.Rounded.Movie }
            Icon(icon, null, tint = c.textDim.copy(alpha = 0.45f), modifier = Modifier.size(38.dp))
            if (r.image != null) RsImage(r.image, Modifier.fillMaxSize())
            r.seerr?.let { x ->
                val free = x.status.isEmpty()
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(10.dp).size(42.dp).clip(CircleShape).background(if (free) c.accentFill else Color.Black.copy(alpha = 0.6f)).rsPressable(if (free) onAdd else onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (free) Icons.Rounded.Add else if (x.status == "gesperrt") Icons.Rounded.Block else Icons.Rounded.Schedule,
                        if (free) "${x.titel} anfragen" else "Angefragt", tint = if (free) c.onAccent else Color.White, modifier = Modifier.size(if (free) 25.dp else 20.dp),
                    )
                }
            }
        }
        RsText(r.title, Rs.type.cardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.9f), Modifier.padding(top = 10.dp), align = TextAlign.Center)
        MetaLine(r, Modifier.padding(top = 1.dp))
    }
}

/** Treffer nebeneinander (breite Fenster) */
@Composable
private fun HitRows(l: List<SRow>, cols: Int, onRow: (SRow) -> Unit, onAdd: (SRow) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 15.dp, end = 15.dp, bottom = 24.dp)) {
        val one = (maxWidth - HitGap * (cols - 1)) / cols
        Row(horizontalArrangement = Arrangement.spacedBy(HitGap)) { l.forEach { r -> HitCard(r, one, { onRow(r) }, { onAdd(r) }) } }
    }
}

/** „2014 · ★ 8.7“ */
@Composable
private fun MetaLine(r: SRow, modifier: Modifier) {
    val c = Rs.colors
    val st = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, lineHeight = 19.sp, color = c.textDim)
    if (r.line == null && r.stars == null) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        r.line?.let { BasicText(it, style = st, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)) }
        r.stars?.let { v ->
            if (r.line != null) BasicText("  ·  ", style = st.copy(color = c.textDim.copy(alpha = 0.6f)))
            Icon(GoldStar, null, tint = Color.Unspecified, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
            BasicText(String.format(java.util.Locale.US, "%.1f", v), style = st)
        }
    }
}

@Composable
private fun RecentRow(t: String, onClick: () -> Unit, onForget: () -> Unit) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().height(44.dp).rsPressable(onClick), verticalAlignment = Alignment.CenterVertically) {
        RsText(t, Rs.type.body.copy(fontSize = 16.sp), c.text.copy(alpha = 0.9f), Modifier.weight(1f))
        Box(Modifier.size(40.dp).clip(CircleShape).rsPressable(onForget), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "„$t“ vergessen", tint = c.textDim.copy(alpha = 0.6f), modifier = Modifier.size(17.dp))
        }
    }
}

/** zuletzt gesucht, breit: Kapsel mit × */
@Composable
private fun RecentPill(t: String, onClick: () -> Unit, onForget: () -> Unit) {
    val c = Rs.colors
    Row(Modifier.height(40.dp).clip(CircleShape).background(c.surface).rsPressable(onClick).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RsText(t, Rs.type.body, c.text.copy(alpha = 0.9f))
        Box(Modifier.size(34.dp).clip(CircleShape).rsPressable(onForget), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "„$t“ vergessen", tint = c.textDim.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * Bild nur als Motiv in der Farbfläche: ohne eigene Farben und weich eingerechnet – helle Stellen hellen die Kachelfarbe
 * auf, dunkle dunkeln sie ab. So bleibt jede Kachel klar in ihrer Farbe.
 */
private fun Modifier.asMotif(strength: Float): Modifier = drawWithCache {
    val paint = androidx.compose.ui.graphics.Paint().apply {
        alpha = strength
        blendMode = androidx.compose.ui.graphics.BlendMode.Overlay
        colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) })
    }
    onDrawWithContent {
        val cv = drawContext.canvas
        cv.saveLayer(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero, size), paint)
        drawContent()
        cv.restore()
    }
}

/** Stöbern: Farbkacheln je Genre, darin leise ein Bild aus der eigenen Bibliothek (Handy zwei je Zeile, breit vier) */
@Composable
private fun BrowseGrid(list: List<Browse>?, onBrowse: (Browse) -> Unit, modifier: Modifier) {
    if (list != null && list.isEmpty()) return
    val c = Rs.colors
    val cols = if (Rs.layout.wide) 4 else 2
    val gap = if (Rs.layout.wide) 16.dp else 12.dp
    Column(modifier) {
        Head("Stöbern", null, Modifier.padding(top = 10.dp, bottom = 12.dp))
        val tiles = list?.take(if (Rs.layout.wide) 12 else 8)
        (0 until ((tiles?.size ?: 8) + cols - 1) / cols).forEach { row ->
            Row(Modifier.padding(bottom = gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                (0 until cols).forEach { col ->
                    val g = tiles?.getOrNull(row * cols + col)
                    val mod = Modifier.weight(1f).aspectRatio(if (Rs.layout.wide) 2.1f else 1.9f).clip(RsShapes.card)
                    if (g == null) Box(if (tiles == null) mod.background(c.surface) else mod)
                    else Box(
                        mod.background(Color(g.color)).rsPressable { onBrowse(g) },
                    ) {
                        if (g.image != null) RsImage(g.image, Modifier.fillMaxSize().asMotif(0.33f), ground = false)
                        // unten eine Spur dunkler: der Name bleibt auch auf Gelb und hellen Bildstellen gut lesbar
                        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.30f))))
                        BasicText(
                            g.name, Modifier.align(Alignment.BottomStart).padding(horizontal = 14.dp, vertical = 11.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = RsFont.family, fontSize = if (Rs.layout.wide) 19.sp else 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = Color.White),
                        )
                    }
                }
            }
        }
    }
}
