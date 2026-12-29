package at.romeserver.nativ.feature.search

import at.romeserver.nativ.design.wheel
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.rounded.History
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsShapes
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.Dp
import at.romeserver.nativ.design.RsFont
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.itemsIndexed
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
 * Suche: Treffer bei jedem Tastendruck aus dem Verzeichnis im Gerät (Tippfehler, Originaltitel, Umlaute, Wortreihenfolge),
 * kurz danach Folgen und Personen vom Server und – mit + – was es bei Seerr zum Anfragen gibt. Oben der beste Treffer groß,
 * darunter je Art eine Reihe mit Postern. Reihen haben eine feste Höhe: Was später eintrifft, hängt sich seitlich an, die
 * Seite selbst rückt nie ([settle]). Die Kapseln unter dem Suchfeld öffnen eine Art ganz als Raster.
 */

/** ein Treffer, fertig zum Zeichnen */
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
    /** noch nichts Passendes da, Antwort unterwegs: ruhige Platzhalter statt leerer Seite */
    val waiting: Boolean = false,
    val recent: List<String> = emptyList(),
    val browse: List<Browse>? = null,
    /** eindeutiger bester Treffer (Suchmaschine) – nur dann groß oben */
    val topKey: String? = null,
)

/**
 * Spätere Antworten zum selben Begriff einordnen, ohne dass etwas springt: Was schon steht, behält seinen Platz, Neues hängt
 * sich hinten an. Ausnahme: der neue Treffer ist der beste seiner Reihe – dann kommt er nach vorn (die Reihe schiebt weich).
 */
internal fun settle(old: List<SSection>, new: List<SSection>): List<SSection> {
    val by = new.associateBy { it.k }
    val had = old.mapTo(HashSet()) { it.k }
    return old.mapNotNull { o ->
        val n = by[o.k] ?: return@mapNotNull null
        val now = n.rows.associateBy { it.key }
        val was = o.rows.mapTo(HashSet()) { it.key }
        val lead = n.rows.take(1).filter { it.key !in was }
        n.copy(rows = lead + o.rows.mapNotNull { now[it.key] } + n.rows.drop(lead.size).filter { it.key !in was })
    } + new.filter { it.k !in had }
}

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
    private var serverJob: Job? = null
    private var seerrJob: Job? = null
    private var renderJob: Job? = null
    private var busyJob: Job? = null
    private var aheadJob: Job? = null
    /** Begriff und Filter, zu denen gerade Treffer stehen – kommt mehr dazu, wird nur noch angehängt */
    private var shown: String? = null
    /** Begriff, bei dem nicht länger auf Server und Seerr gewartet wird */
    private var patient: String? = null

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
        if (qn != was) patient = null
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
                .onSuccess { l -> seerr[qn] = l; lastSeerr = qn to l; while (seerr.size > 40) seerr.remove(seerr.keys.first()); ahead(l) }
                .onFailure { seerrFail += qn }
            render()
        }
        // „sucht …“ nur zeigen, wenn es wirklich dauert
        busyJob?.cancel()
        _state.value = _state.value.copy(busy = false)
        if (qn.length >= 2) busyJob = viewModelScope.launch {
            delay(650)
            // nur Ungefähres im Gerät: so lange auf Besseres gewartet, jetzt zeigen, was da ist
            patient = qn
            render()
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

    /** Seiten der ersten Anfragen-Treffer leise vorbereiten – beim Antippen stehen sie dann sofort vollständig da */
    private fun ahead(l: SeerrList) {
        aheadJob?.cancel()
        aheadJob = viewModelScope.launch {
            delay(500)
            graph.seerrWarm.ahead(l.ergebnisse.filter { it.poster != null && it.jf == null }.take(5))
        }
    }

    fun filter(f: String) { _state.value = _state.value.copy(filter = f); render() }

    /** Treffer neu rechnen (im Hintergrund – die letzte Rechnung gewinnt) */
    private fun render() {
        val st = _state.value
        val q = st.query
        val qn = SearchText.norm(q)
        renderJob?.cancel()
        if (qn.isEmpty()) { shown = null; aheadJob?.cancel(); _state.value = st.copy(sections = emptyList(), chips = emptyList(), none = false, topKey = null, waiting = false); return }
        val s = graph.sessions.session.value
        renderJob = viewModelScope.launch {
            var sv = server[qn]; var svStale = false
            if (sv == null) lastServer?.takeIf { (k, _) -> qn.startsWith(k) || k.startsWith(qn) }?.let { sv = it.second; svStale = true }
            var sr = seerr[qn]; var srStale = false
            if (sr == null) lastSeerr?.takeIf { (k, _) -> qn.startsWith(k) || k.startsWith(qn) }?.let { sr = it.second; srStale = true }
            val r = withContext(Dispatchers.Default) {
                SearchEngine.run(
                    q, prepared, sv, svStale, server.containsKey(qn), sr, srStale, seerrOn, seerr.containsKey(qn) || qn in seerrFail, st.filter, lim0 = 16,
                )
            }
            val fresh = r.sections.map { sec -> SSection(sec.k, sec.title, sec.one, sec.hits.map { h -> row(h, s) }, sec.total) }
            val now = _state.value
            val id = "$qn|${st.filter}"
            val more = shown == id
            // neuer Begriff und im Gerät passt nichts richtig: kurz warten, statt Ungefähres zu zeigen, das gleich wieder weicht
            val done = server.containsKey(qn) && (!seerrOn || seerr.containsKey(qn) || qn in seerrFail)
            if (!more && !r.strong && !done && qn.length >= 2 && patient != qn && st.filter == "all") {
                _state.value = now.copy(waiting = now.sections.isEmpty(), none = false)
                return@launch
            }
            shown = id
            val sections = if (more) settle(now.sections, fresh) else fresh
            // der große Treffer oben steht oder fällt mit dem ersten Zeigen – später schöbe er alles nach unten
            val top = if (more) now.topKey?.takeIf { k -> sections.firstOrNull()?.rows?.any { it.key == k } == true } else r.topKey
            _state.value = now.copy(
                sections = sections, chips = r.chips, none = r.none, topKey = top, waiting = !r.none && sections.isEmpty(),
                filter = if (r.chips.none { it.first == now.filter }) "all" else now.filter,
            )
        }
    }

    private fun row(h: SearchHit, s: at.romeserver.nativ.data.Session?): SRow {
        val repo = graph.repo
        h.seerr?.let { x ->
            return SRow(h.key, h.kind, x.titel, x.jahr, stars = x.bewertung?.takeIf { it > 0 && x.stimmen >= 15 }, image = x.poster, backdrop = x.hinter?.replace("/w780/", "/w1280/"), seerr = x)
        }
        h.sp?.let { p -> return SRow(h.key, h.kind, p.name, null, image = p.bild, sp = p) }
        h.pe?.let { p -> return SRow(h.key, h.kind, p.name, null, image = p.img, id = p.id) }
        h.ep?.let { e ->
            val se = if (e.s != null && e.e != null) "S${e.s}:E${e.e}" else null
            return SRow(h.key, h.kind, e.name, listOfNotNull(e.series.ifBlank { null }, se).joinToString(" · "), seen = e.played, image = e.img, id = e.id)
        }
        val l = h.lib!!
        val yr = if (l.y <= 0) null else if (l.k == "s") l.y.toString() + when { l.cont -> " – heute"; l.end > 0 && l.end != l.y -> " – ${l.end}"; else -> "" } else l.y.toString()
        return SRow(
            h.key, h.kind, l.name, yr, stars = l.cr.takeIf { it > 0 }, critics = l.rt.takeIf { it > 0 }?.toInt(), seen = l.played,
            image = s?.let { repo.imageUrl(it, l.id, "Primary", l.pt, 420) },
            backdrop = s?.let { repo.imageUrl(it, l.id, "Backdrop", l.bt, 1280) },
            logo = s?.let { repo.imageUrl(it, l.id, "Logo", l.lt, 640) },
            id = l.id,
        )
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

/** Kapseln unter dem Suchfeld: immer dieselben, damit sich nichts verschiebt, wenn Personen oder Folgen später eintreffen */
private val KINDS = listOf("all" to "Alle", "m" to "Filme", "s" to "Serien", "p" to "Personen", "e" to "Folgen", "c" to "Sammlungen")

private enum class Pane { STOEBERN, TREFFER, NICHTS }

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
    val away = { kb?.hide(); fm.clearFocus() }
    val pad = Rs.layout.pad
    val wide = Rs.layout.wide
    val pane = when { SearchText.norm(st.query).isEmpty() -> Pane.STOEBERN; st.none -> Pane.NICHTS; else -> Pane.TREFFER }
    Column(Modifier.fillMaxSize()) {
        RsText("Suche", Rs.type.pageTitle, c.text, Modifier.padding(top = top + 16.dp, start = pad, end = pad))
        // Suchfeld
        Row(
            Modifier.padding(top = 14.dp, start = pad, end = pad).widthIn(max = if (wide) 720.dp else Dp.Unspecified).fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(c.surface)
                .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(25.dp)).padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // sucht noch: der Kreis nimmt den Platz der Lupe ein, das Feld selbst bleibt ruhig
            Crossfade(st.busy, Modifier.size(22.dp), animationSpec = tween(180), label = "sucht") { b ->
                if (b) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { androidx.compose.material.CircularProgressIndicator(Modifier.size(17.dp), color = c.textDim, strokeWidth = 2.dp) }
                else Icon(Icons.Rounded.Search, null, tint = c.textDim, modifier = Modifier.size(22.dp))
            }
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
            if (st.query.isNotEmpty()) {
                Box(Modifier.size(38.dp).clip(CircleShape).rsPressable { onQuery(""); runCatching { fr.requestFocus() } }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, "Leeren", tint = c.textDim, modifier = Modifier.size(20.dp))
                }
            }
        }
        // Stöbern ↔ Treffer: ruhig überblenden statt umschalten
        AnimatedContent(
            pane, Modifier.fillMaxSize(), label = "suche",
            transitionSpec = { fadeIn(tween(200, delayMillis = 60)) togetherWith fadeOut(tween(90)) },
        ) { p ->
            when (p) {
                Pane.STOEBERN -> {
                    val list = rememberLazyListState()
                    at.romeserver.nativ.ui.ToTop(at.romeserver.nativ.ui.Tab.SUCHE, list)
                    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) away() }
                    LazyColumn(state = list, modifier = Modifier.fillMaxSize().wheel(list), contentPadding = PaddingValues(top = 22.dp, bottom = bottom + BarSpace + 16.dp)) {
                        if (st.recent.isNotEmpty()) item(key = "rh") {
                            Column(Modifier.padding(horizontal = pad)) {
                                Head("Zuletzt gesucht")
                                if (wide) androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    st.recent.forEach { t -> RecentPill(t, { onRecent(t) }, { onForget(t) }) }
                                } else Column(Modifier.padding(top = 4.dp)) { st.recent.take(5).forEach { t -> RecentRow(t, { onRecent(t) }, { onForget(t) }) } }
                            }
                        }
                        item(key = "browse") { BrowseGrid(st.browse, onBrowse, Modifier.padding(horizontal = pad, vertical = 12.dp)) }
                    }
                }
                Pane.NICHTS -> Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Search, null, tint = c.textDim.copy(alpha = 0.5f), modifier = Modifier.size(44.dp))
                    RsText("Nichts gefunden", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text, Modifier.padding(top = 14.dp))
                    RsText("Weder in deiner Bibliothek noch zum Anfragen.", Rs.type.body.copy(fontSize = 15.sp), c.textDim, Modifier.padding(top = 6.dp), maxLines = 2, align = TextAlign.Center)
                }
                Pane.TREFFER -> Results(st, bottom + BarSpace + 16.dp, away, onFilter, onRow, onAdd)
            }
        }
    }
}

/** Treffer: Kapseln, bester Treffer groß, darunter je Art eine Reihe – oder eine Art ganz als Raster */
@Composable
private fun Results(st: SearchState, bottom: Dp, onScroll: () -> Unit, onFilter: (String) -> Unit, onRow: (SRow) -> Unit, onAdd: (SRow) -> Unit) {
    val wide = Rs.layout.wide
    val pad = Rs.layout.pad
    val list = rememberLazyListState()
    at.romeserver.nativ.ui.ToTop(at.romeserver.nativ.ui.Tab.SUCHE, list)
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) onScroll() }
    // neuer Begriff oder Filter: wieder oben anfangen
    LaunchedEffect(st.filter, SearchText.norm(st.query)) { list.scrollToItem(0) }
    // was schon einmal da war, erscheint beim Weitertippen und Zurückscrollen nicht noch einmal
    val seen = remember { HashSet<String>() }
    val there = remember(st.chips, st.sections) { (st.chips.map { it.first } + st.sections.map { it.k }).toSet() + "all" }
    // am Rechner so groß wie in den übrigen Reihen, am Handy knapp drei nebeneinander
    val card = if (wide) at.romeserver.nativ.design.POSTER_W.dp * Rs.layout.cards else 126.dp
    val gap = if (wide) 19.dp else 13.dp
    val across = if (wide) at.romeserver.nativ.design.gridCols(Rs.layout.inner) else 3
    val first = st.sections.firstOrNull()
    val hero = first?.rows?.firstOrNull { it.key == st.topKey }?.takeIf { st.filter == "all" && it.backdrop != null }
    Column(Modifier.fillMaxSize()) {
        val bar = rememberScrollState()
        Row(Modifier.padding(top = 12.dp, bottom = 4.dp).fillMaxWidth().horizontalScroll(bar).padding(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KINDS.forEach { (k, name) ->
                val on = k in there
                val a by animateFloatAsState(if (on) 1f else 0.38f, tween(200), label = "kapsel")
                Chip(name, st.filter == k, Modifier.graphicsLayer { alpha = a }) { if (on) onFilter(k) }
            }
        }
        Box(Modifier.fillMaxSize()) {
        // Platzhalter liegen dahinter und gehen erst weg, während die Treffer schon kommen: dazwischen ist es nie leer
        androidx.compose.animation.AnimatedVisibility(st.waiting && st.sections.isEmpty(), enter = fadeIn(tween(1)), exit = fadeOut(tween(320))) {
            Box(Modifier.padding(top = 10.dp)) { Waiting(card, gap) }
        }
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().wheel(list), contentPadding = PaddingValues(top = 10.dp, bottom = bottom)) {
            if (st.sections.isEmpty()) return@LazyColumn
            if (st.filter != "all") {
                // eine Art ganz: Raster wie in der Bibliothek (Folgen sind Querbilder, davon halb so viele)
                item(key = "grid") { Spacer(Modifier.height(6.dp)) }
                val rows = first!!.rows
                val cols = if (first.k == "e") (across / 2).coerceAtLeast(if (wide) 2 else 1) else across
                itemsIndexed(rows.chunked(cols), key = { _, l -> "g/" + l.first().key }) { y, l ->
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = pad, end = pad, bottom = if (wide) 24.dp else 18.dp)) {
                        val one = at.romeserver.nativ.design.colDp(maxWidth, gap, cols)
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            l.forEachIndexed { x, r ->
                                val m = Modifier.popIn("g/" + r.key, (y * cols + x).coerceAtMost(9), seen)
                                if (r.kind == HitKind.PERSON) PersonBubble(r, m.width(one)) { onRow(r) } else HitCard(r, one, m, { onRow(r) }, { onAdd(r) })
                            }
                        }
                    }
                }
                return@LazyColumn
            }
            // Handy: bester Treffer über die ganze Breite; am Rechner steht er groß am Anfang seiner Reihe
            if (hero != null && !wide) item(key = "top") {
                Box(Modifier.animateItem(fadeInSpec = tween(200), placementSpec = tween(260), fadeOutSpec = tween(110)).popIn("top/" + hero.key, 0, seen)) {
                    TopHit(hero, { onRow(hero) }, { onAdd(hero) }, Modifier.padding(start = pad, end = pad, top = 4.dp, bottom = 22.dp))
                }
            }
            itemsIndexed(st.sections, key = { _, s -> s.k }) { y, sec ->
                val rows = if (hero != null && sec === first) sec.rows.filter { it.key != hero.key } else sec.rows
                if (rows.isEmpty() && !(wide && hero != null && sec === first)) return@itemsIndexed
                Column(Modifier.animateItem(fadeInSpec = tween(200), placementSpec = tween(260), fadeOutSpec = tween(110)).fillMaxWidth().padding(bottom = if (wide) 30.dp else 24.dp)) {
                    SecHead(sec, Modifier.padding(start = pad, end = pad - 6.dp)) { onFilter(sec.k) }
                    val row = at.romeserver.nativ.design.rowListState()
                    val h = card * 1.5f
                    at.romeserver.nativ.design.HoverRow(row, arrowY = when (sec.k) { "p" -> 70.dp; "e" -> card * 0.55f; else -> h / 2 }) {
                        LazyRow(state = row, contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            if (wide && hero != null && sec === first) item(key = "top/" + hero.key) {
                                TopHit(hero, { onRow(hero) }, { onAdd(hero) }, Modifier.popIn("top/" + hero.key, 0, seen).width(h * 16f / 9f).height(h), sized = true)
                            }
                            itemsIndexed(rows, key = { _, r -> r.key }) { x, r ->
                                val m = Modifier.animateItem(fadeInSpec = null, placementSpec = tween(260, easing = RsMotion.standard), fadeOutSpec = tween(110)).popIn(sec.k + "/" + r.key, (x + y * 2).coerceAtMost(9), seen)
                                when (r.kind) {
                                    HitKind.PERSON -> PersonBubble(r, m.width(if (wide) 144.dp else 104.dp)) { onRow(r) }
                                    HitKind.EPISODE -> HitCard(r, card * 1.95f, m, { onRow(r) }, { onAdd(r) })
                                    else -> HitCard(r, card, m, { onRow(r) }, { onAdd(r) })
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

/** erscheint einmal: kurz nacheinander einblenden und ein kleines Stück aufsteigen; danach steht es einfach da */
@Composable
private fun Modifier.popIn(key: String, i: Int, seen: MutableSet<String>): Modifier {
    val fresh = remember(key) { seen.add(key) }
    val a = remember(key) { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(key) { if (a.value < 1f) { delay(i * 24L); a.animateTo(1f, tween(260, easing = RsMotion.enter)) } }
    return this.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 12.dp.toPx() }
}

/** noch nichts da: zwei Reihen stille Flächen, genau so groß wie die Poster danach */
@Composable
private fun Waiting(card: Dp, gap: Dp) {
    val c = Rs.colors
    // geht es schnell, sieht man sie gar nicht
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(140); a.animateTo(1f, tween(240)) }
    val n = if (Rs.layout.wide) (Rs.layout.inner / card).toInt() + 1 else 3
    Column(Modifier.graphicsLayer { alpha = a.value }) {
        repeat(2) {
            Box(Modifier.padding(start = Rs.layout.pad, top = 5.dp, bottom = 17.dp).size(92.dp, 18.dp).clip(RoundedCornerShape(6.dp)).background(c.surface))
            Row(Modifier.horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(gap)) {
                repeat(n) { Box(Modifier.size(card, card * 1.5f).clip(RsShapes.card).background(c.surface)) }
            }
            Spacer(Modifier.height(74.dp))
        }
    }
}

/** Überschrift einer Reihe, rechts „Alle 12“ (öffnet die Art ganz) */
@Composable
private fun SecHead(sec: SSection, modifier: Modifier, onAll: () -> Unit) {
    Row(modifier.fillMaxWidth().padding(bottom = 8.dp).height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        RsText(sec.title, Rs.type.sectionTitle, Rs.colors.text, Modifier.weight(1f))
        if (sec.total > 3) RsText("Alle ${sec.total}", Rs.type.button, Rs.colors.accentText, Modifier.clip(RoundedCornerShape(8.dp)).rsPressable(onAll).padding(horizontal = 6.dp, vertical = 4.dp))
    }
}

/** bester Treffer: breites Bild, darauf Logo bzw. Titel und Jahr · ★ · Art; bei Anfragen rechts unten das + */
@Composable
private fun TopHit(r: SRow, onClick: () -> Unit, onAdd: () -> Unit, modifier: Modifier, sized: Boolean = false) {
    val c = Rs.colors
    // Bild, Logo und Angaben erscheinen zusammen (höchstens eine halbe Sekunde warten)
    var art by remember(r.key) { mutableStateOf(false) }
    var logo by remember(r.key) { mutableStateOf(r.logo == null) }
    LaunchedEffect(r.key) { delay(500); art = true; logo = true }
    val a by animateFloatAsState(if (art && logo) 1f else 0f, tween(220), label = "gross")
    val warm = at.romeserver.nativ.feature.requests.LocalSeerrWarm.current
    Box((if (sized) modifier else modifier.fillMaxWidth().aspectRatio(16f / 9f)).clip(RoundedCornerShape(16.dp)).background(c.surface).rsPressable({ r.seerr?.let { warm(it.art, it.tmdb, it.hinter, it.poster) } }, onClick)) {
        RsImage(r.backdrop, Modifier.fillMaxSize(), ground = false, onReady = { art = true })
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().graphicsLayer { alpha = a }.padding(if (sized) 24.dp else 16.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                if (r.logo != null) coil3.compose.AsyncImage(filterQuality = at.romeserver.nativ.design.imageQuality(),
                    model = r.logo, contentDescription = r.title, contentScale = androidx.compose.ui.layout.ContentScale.Fit, alignment = Alignment.BottomStart,
                    modifier = Modifier.fillMaxWidth(0.62f).height(if (sized) 80.dp else 58.dp), onSuccess = { logo = true }, onError = { logo = true },
                ) else BasicText(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = RsFont.family, fontSize = if (sized) 30.sp else 24.sp, lineHeight = if (sized) 35.sp else 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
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
private fun PersonBubble(r: SRow, modifier: Modifier, onClick: () -> Unit) {
    val c = Rs.colors
    Column(modifier.rsPressable(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(if (Rs.layout.wide) 140.dp else 100.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Person, null, tint = c.textDim.copy(alpha = 0.5f), modifier = Modifier.size(34.dp))
            if (r.image != null) RsImage(r.image, Modifier.fillMaxSize())
        }
        RsText(r.title, Rs.type.cardSub.copy(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.9f), Modifier.padding(top = 8.dp), maxLines = 2, align = TextAlign.Center)
    }
}

/** Überschrift auf der Stöber-Seite */
@Composable
private fun Head(title: String, modifier: Modifier = Modifier) = RsText(title, Rs.type.sectionTitle.copy(fontSize = 20.sp, lineHeight = 25.sp), Rs.colors.text, modifier)

/** Treffer als Poster: wie in der Bibliothek; zum Anfragen rechts unten das +, Angefragtes mit Uhr */
@Composable
private fun HitCard(r: SRow, width: Dp, modifier: Modifier = Modifier, onClick: () -> Unit, onAdd: () -> Unit) {
    val c = Rs.colors
    val warm = at.romeserver.nativ.feature.requests.LocalSeerrWarm.current
    val big = Rs.layout.wide
    Column(modifier.width(width).rsPressable({ r.seerr?.let { warm(it.art, it.tmdb, it.hinter, it.poster) } }, onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(if (r.kind == HitKind.EPISODE) 16f / 9f else 2f / 3f).clip(RsShapes.card).background(c.surface2), contentAlignment = Alignment.Center) {
            val icon = when (r.kind) { HitKind.SERIES, HitKind.EPISODE -> Icons.Rounded.Tv; HitKind.COLLECTION -> Icons.Rounded.VideoLibrary; HitKind.PERSON -> Icons.Rounded.Person; else -> Icons.Rounded.Movie }
            Icon(icon, null, tint = c.textDim.copy(alpha = 0.45f), modifier = Modifier.size(38.dp))
            if (r.image != null) RsImage(r.image, Modifier.fillMaxSize())
            r.seerr?.let { x ->
                val free = x.status.isEmpty()
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(if (big) 10.dp else 7.dp).size(if (big) 42.dp else 36.dp).clip(CircleShape).background(if (free) c.accentFill else Color.Black.copy(alpha = 0.6f)).rsPressable(if (free) onAdd else onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (free) Icons.Rounded.Add else if (x.status == "gesperrt") Icons.Rounded.Block else Icons.Rounded.Schedule,
                        if (free) "${x.titel} anfragen" else "Angefragt", tint = if (free) c.onAccent else Color.White, modifier = Modifier.size(if (free) (if (big) 25.dp else 22.dp) else 18.dp),
                    )
                }
            }
        }
        RsText(r.title, Rs.type.cardTitle.copy(fontSize = if (big) 16.sp else 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.9f), Modifier.padding(top = 9.dp), align = TextAlign.Center)
        MetaLine(r, Modifier.padding(top = 1.dp))
    }
}

/** „2014 · ★ 8.7“ */
@Composable
private fun MetaLine(r: SRow, modifier: Modifier) {
    val c = Rs.colors
    val st = TextStyle(fontFamily = RsFont.family, fontSize = 14.sp, lineHeight = 18.sp, color = c.textDim)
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
        Icon(Icons.Rounded.History, null, tint = c.textDim.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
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
        Head("Stöbern", Modifier.padding(top = 10.dp, bottom = 12.dp))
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
