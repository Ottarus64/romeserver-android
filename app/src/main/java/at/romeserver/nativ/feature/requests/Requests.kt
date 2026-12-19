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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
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
import at.romeserver.nativ.data.SeerrGenre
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
 * Anfragen (nach Neptune): oben die Rangliste „Gerade angesagt“ mit großen Zahlen (Filme/Serien), dann „Für dich“ mit
 * Begründung je Karte, „Demnächst“ (neue Folgen und Angefragtes, ein Tipp öffnet den Kalender), die eigenen Anfragen,
 * „Am besten bewertet“ und das Lieblingsgenre – und zum Schluss ruhig „Stöbern“. Nicht mehr; was schon da oder angefragt
 * ist, trägt ein Zeichen am Poster. Alles erscheint sofort aus dem Zwischenspeicher und wird still erneuert.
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
    val fy: ForYou.Result? = null,
    /** „“ alle · „film“ · „serie“ */
    val filter: String = "",
    val activeDownloads: Int = 0,
    /** Rangliste: Trends (zwei Seiten) je Art, aufgefüllt mit „Beliebt“ – je zehn */
    val rankFilme: List<SeerrItem>? = null,
    val rankSerien: List<SeerrItem>? = null,
    /** welche Rangliste gezeigt wird: „film“ oder „serie“ */
    val rank: String = "film",
    /** Demnächst: neue Folgen und angefragte Titel mit Termin */
    val soon: List<at.romeserver.nativ.data.CalEntry>? = null,
    /** Am besten bewertet (Filme und Serien abwechselnd) */
    val top: List<SeerrItem>? = null,
)

/** zehn für die Rangliste: erst die Trends dieser Art, dann – falls zu wenige – die beliebtesten */
fun rankOf(trend: List<SeerrItem>, popular: List<SeerrItem>, art: String): List<SeerrItem> =
    (trend.filter { it.art == art } + popular.map { it.copy(art = art) }).filter { it.poster != null }.distinctBy { it.tmdb }.take(10)

/** zwei Listen abwechselnd (Film, Serie, Film …), ohne Doppelte */
fun interleave(a: List<SeerrItem>, b: List<SeerrItem>): List<SeerrItem> =
    (0 until maxOf(a.size, b.size)).flatMap { i -> listOfNotNull(a.getOrNull(i), b.getOrNull(i)) }.filter { it.poster != null }.distinctBy { it.art + it.tmdb }

class RequestsViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(fromCache())
    val state: StateFlow<RequestsState> = _state

    private fun fromCache(): RequestsState {
        val rs = graph.rs
        fun l(k: String) = rs.peek<SeerrList>("/seerr/entdecken?liste=$k")?.first?.ergebnisse
        val tr = l("trending").orEmpty() + l("trending&seite=2").orEmpty()
        return RequestsState(
            rankFilme = if (tr.isEmpty()) null else rankOf(tr, l("filme").orEmpty(), "film"),
            rankSerien = if (tr.isEmpty()) null else rankOf(tr, l("serien").orEmpty(), "serie"),
            soon = upcomingCache,
            top = l("filme&sort=bewertung")?.let { f -> interleave(f, l("serien&sort=bewertung").orEmpty()) },
            me = rs.me.value,
            req = rs.peek<RsRequests>(REQ)?.first,
            trending = rs.peek<SeerrList>("/seerr/entdecken?liste=trending")?.first?.ergebnisse,
            kino = rs.peek<SeerrList>("/seerr/entdecken?liste=kino")?.first?.ergebnisse,
            tvbald = rs.peek<SeerrList>("/seerr/entdecken?liste=tvbald")?.first?.ergebnisse,
            genres = rs.peek<SeerrGenres>("/seerr/genres")?.first,
            sender = rs.peek<SeerrSender>("/seerr/sender")?.first,
            fy = ForYou.cached(graph),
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
                    // Rangliste: zwei Seiten Trends + Beliebt je Art (falls eine Art in den Trends zu kurz kommt)
                    add(async {
                        val parts = listOf("trending", "trending&seite=2", "filme", "serien").map { k -> async { runCatching { rs.get<SeerrList>("/seerr/entdecken?liste=$k") }.getOrNull()?.ergebnisse } }.awaitAll()
                        val tr = parts[0].orEmpty() + parts[1].orEmpty()
                        if (tr.isNotEmpty()) _state.value = _state.value.copy(rankFilme = rankOf(tr, parts[2].orEmpty(), "film"), rankSerien = rankOf(tr, parts[3].orEmpty(), "serie"))
                    })
                    add(async {
                        val f = async { runCatching { rs.get<SeerrList>("/seerr/entdecken?liste=filme&sort=bewertung") }.getOrNull()?.ergebnisse }
                        val se = async { runCatching { rs.get<SeerrList>("/seerr/entdecken?liste=serien&sort=bewertung") }.getOrNull()?.ergebnisse }
                        val a = f.await(); val b = se.await()
                        if (a != null || b != null) _state.value = _state.value.copy(top = interleave(a.orEmpty(), b.orEmpty()))
                    })
                    add(async { runCatching { rs.get<SeerrGenres>("/seerr/genres") }.onSuccess { g -> _state.value = _state.value.copy(genres = g) } })
                    add(async { runCatching { rs.get<SeerrSender>("/seerr/sender") }.onSuccess { g -> _state.value = _state.value.copy(sender = g) } })
                    add(async { ForYou.compute(graph)?.let { r -> _state.value = _state.value.copy(fy = r) } })
                }
                // Demnächst (auch ohne Seerr: neue Folgen aus der Bibliothek)
                add(async { upcomingEntries(graph)?.let { l -> _state.value = _state.value.copy(soon = l) } })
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

    fun rank(r: String) { _state.value = _state.value.copy(rank = r) }

    companion object { const val REQ = "/anfragen?filter=alle&seite=1" }
}

@Composable
fun RequestsRoute(graph: AppGraph, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit, onSearch: () -> Unit) {
    val vm: RequestsViewModel = viewModel(factory = viewModelFactory { initializer { RequestsViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }
    RequestsContent(
        st,
        onItem = { openSeerr(it.ref()) },
        onAdd = { openSeerr(it.ref().copy(request = true)) },
        onRequest = { r -> requestTap(r, open, openSeerr) },
        onList = { k, t ->
            // Studio/Sender: das Logo kommt mit auf die Seite
            val id = k.substringAfter('-').toIntOrNull()
            val logo = when {
                k.startsWith("st-") -> st.sender?.studios?.firstOrNull { it.id == id }?.logo
                k.startsWith("nw-") -> st.sender?.sender?.firstOrNull { it.id == id }?.logo
                else -> null
            }
            open(Route.SeerrList(k, t, logo))
        },
        onAllRequests = { open(Route.MyRequests) },
        onDownloads = { open(Route.Downloads) },
        onCalendar = { open(Route.Calendar) },
        onRetry = { vm.refresh(force = true) },
        onRank = vm::rank,
        onSoon = { e ->
            if (e.kind == at.romeserver.nativ.data.Kind.EPISODE) open(Route.Episode(e.id, e.sub, e.imageUrl, seriesHint = e.seriesId))
            else e.tmdb?.let { openSeerr(SeerrRef(e.art ?: "film", it, e.title, e.poster, e.imageUrl, e.status)) }
        },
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
    onItem: (SeerrItem) -> Unit,
    onAdd: (SeerrItem) -> Unit = onItem,
    onRequest: (RsRequest) -> Unit,
    onList: (String, String) -> Unit,
    onAllRequests: () -> Unit,
    onDownloads: () -> Unit,
    onCalendar: () -> Unit,
    onRetry: () -> Unit,
    onRank: (String) -> Unit = {},
    onSoon: (at.romeserver.nativ.data.CalEntry) -> Unit = {},
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val me = st.me
    val dlOk = me != null && me.rechte.downloads != "aus" && (me.dienste.sab || me.dienste.sonarr || me.dienste.radarr)
    val seerrOn = me?.dienste?.seerr != false && !st.down
    val list = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + 74.dp, bottom = bottom + BarSpace + 16.dp)) {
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
            // 1) Rangliste „Gerade angesagt“ mit großen Zahlen – Filme oder Serien
            if (seerrOn) item(key = "rank") {
                val l = if (st.rank == "serie") st.rankSerien else st.rankFilme
                Column(Modifier.fillMaxWidth().padding(bottom = 34.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 15.dp, end = 15.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        RsText("Gerade angesagt", Rs.type.sectionTitle, c.text, Modifier.weight(1f))
                        Chip("Filme", st.rank != "serie") { onRank("film") }
                        Spacer(Modifier.width(8.dp))
                        Chip("Serien", st.rank == "serie") { onRank("serie") }
                    }
                    // fester Platz: kommt die Liste oder wird umgeschaltet, springt nichts
                    androidx.compose.animation.AnimatedContent(
                        l, contentKey = { st.rank + (it?.size ?: -1) },
                        transitionSpec = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, 60)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) },
                        label = "rang",
                    ) { items ->
                        if (items == null) Row(Modifier.padding(horizontal = 15.dp).height(186.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            repeat(3) { Box(Modifier.padding(start = 52.dp).width(120.dp).height(180.dp).clip(RsShapes.card).background(c.surface)) }
                        } else androidx.compose.foundation.lazy.LazyRow(
                            contentPadding = PaddingValues(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) { itemsIndexed(items, key = { _, x -> x.art + x.tmdb }) { i, x -> RankCard(i + 1, x) { onItem(x) } } }
                    }
                }
            }
            // 2) Für dich – mit Begründung je Karte
            st.fy?.items?.takeIf { it.isNotEmpty() }?.let { l ->
                item(key = "fy") {
                    Shelf("Für dich", l, key = { it.art + it.tmdb }, caption = st.fy.why) { x ->
                        SeerrCard(x, 142.dp, note = st.fy.wegen[x.art + x.tmdb]?.let { "wie „$it“" }) { onItem(x) }
                    }
                }
            }
            // 3) Demnächst – neue Folgen und Angefragtes; „Alle“ öffnet den Kalender
            st.soon?.takeIf { it.isNotEmpty() }?.let { l ->
                item(key = "soon") { Shelf("Demnächst", l.take(20), key = { it.id }, onAll = onCalendar, gap = 14.dp) { e -> UpcomingCard(e, 236.dp) { onSoon(e) } } }
            }
            // 4) eigene Anfragen (Admins: die letzten) – der Stand steht auf dem Bild
            if (rq != null) item(key = "req") {
                Shelf(
                    if (rq.alle) "Letzte Anfragen" else "Deine Anfragen", rq.eintraege, key = { it.id },
                    caption = rq.zahl?.wartet?.takeIf { it > 0 && rq.entscheiden }?.let { if (it == 1) "1 wartet" else "$it warten" }, onAll = onAllRequests,
                ) { r -> RequestCard(r, 240.dp, showWho = rq.alle) { onRequest(r) } }
            } else if (seerrOn) item(key = "sk0") { ShelfSkeleton(wide = true) }
            // 5) Am besten bewertet und das Lieblingsgenre – mehr nicht
            st.top?.takeIf { it.isNotEmpty() }?.let { l ->
                item(key = "top") { Shelf("Am besten bewertet", l, key = { it.art + it.tmdb }) { x -> SeerrCard(x, 142.dp, note = x.stars()) { onItem(x) } } }
            }
            st.fy?.gen?.let { g ->
                item(key = "gen") { Shelf("Top bewertet: ${g.name}", g.items, key = { it.art + it.tmdb }, onAll = { onList(g.list, g.name) }) { x -> SeerrCard(x, 142.dp) { onItem(x) } } }
            }
            // 6) Stöbern: Genres und Sender in einer ruhigen Reihe
            val g = st.genres
            val snd = st.sender
            val genres = g?.film.orEmpty()
            val logos = snd?.sender.orEmpty().take(12)
            if (genres.isNotEmpty() || logos.isNotEmpty()) item(key = "browse") {
                val cols = remember(genres) { at.romeserver.nativ.data.genreColors(genres.map { it.name }) }
                Column(Modifier.fillMaxWidth().padding(bottom = 34.dp)) {
                    at.romeserver.nativ.design.SectionHeader("Stöbern")
                    androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(genres, key = { _, x -> "g" + x.id }) { i, x -> GenreTile(x, 200.dp, cols[i]) { onList("gf-${x.id}", x.name) } }
                        items(logos, key = { "n" + it.id }) { x -> LogoTile(x, 200.dp) { onList("nw-${x.id}", x.name) } }
                    }
                }
            }
        }
        // Kopf wie auf der Startseite: Zeichen links, rechts Kalender und Downloads; weggescrollt liegt ein ruhiger Verlauf dahinter
        val past by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
        val a by androidx.compose.animation.core.animateFloatAsState(if (past) 1f else 0f, androidx.compose.animation.core.tween(200), label = "kopf")
        val bg = c.bg
        Box(Modifier.fillMaxWidth().height(top + 86.dp).graphicsLayer { alpha = a }.background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0.92f), bg.copy(alpha = 0f)))))
        Row(Modifier.fillMaxWidth().padding(top = top + 16.dp, start = 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            at.romeserver.nativ.design.HeaderCircle(onClick = {}) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(at.romeserver.nativ.R.drawable.rs_logo_mark), "Romeserver", modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            // Titel nur, solange kein Bild dahinter liegt (wie die anderen Bereiche)
            RsText("Anfragen", Rs.type.sectionTitle.copy(fontSize = 22.sp), c.text)
            Spacer(Modifier.weight(1f))
            at.romeserver.nativ.design.HeaderCircle(onClick = onCalendar) {
                Icon(Icons.Rounded.CalendarMonth, "Kalender", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(21.dp))
            }
            if (dlOk) {
                Spacer(Modifier.width(10.dp))
                Box {
                    at.romeserver.nativ.design.HeaderCircle(onClick = onDownloads) {
                        Icon(Icons.Rounded.Download, "Downloads", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(22.dp))
                    }
                    if (st.activeDownloads > 0) Box(
                        Modifier.align(Alignment.TopEnd).size(18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.accentFill),
                        contentAlignment = Alignment.Center,
                    ) { RsText(st.activeDownloads.coerceAtMost(9).toString(), Rs.type.cardSub.copy(fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), androidx.compose.ui.graphics.Color.White) }
                }
            }
        }
    }
}

/** Seerr-Titel als Bild im Startbild: Titel, Jahr · ★ · Film/Serie, Genres */
private fun SeerrItem.spot() = at.romeserver.nativ.data.SpotItem(
    id = "$art:$tmdb", title = titel, backdropUrl = hinter?.replace("/w780/", "/w1280/"), logoUrl = null,
    meta = listOfNotNull(
        jahr?.let { at.romeserver.nativ.data.Meta.Text(it) },
        bewertung?.takeIf { it > 0 && stimmen >= 15 }?.let { at.romeserver.nativ.data.Meta.Stars(it.toFloat()) },
        at.romeserver.nativ.data.Meta.Badge(if (art == "serie") "Serie" else "Film"),
    ),
    genres = genres.mapNotNull { at.romeserver.nativ.data.TMDB_GENRES[it] }.take(3).joinToString(" • ").ifEmpty { null },
)

/** Genres: große Farbkacheln nur mit dem Namen (wie Stöbern in der Suche), seitlich scrollbar */
@Composable
private fun GenreShelf(title: String, list: List<SeerrGenre>, onGenre: (SeerrGenre) -> Unit) {
    val cols = remember(list) { at.romeserver.nativ.data.genreColors(list.map { it.name }) }
    val idx = remember(list) { list.withIndex().associate { it.value.id to it.index } }
    Shelf(title, list, key = { it.id }, gap = 12.dp) { x -> GenreTile(x, 240.dp, cols[idx[x.id] ?: 0]) { onGenre(x) } }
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
        columns = GridCells.Adaptive(108.dp), state = grid, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = top + 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                if (logo != null) {
                    // Studio/Sender: das Logo statt der Überschrift – mittig, immer gleich viel Platz (nichts springt, wenn es lädt)
                    at.romeserver.nativ.design.HeaderCircle(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(24.dp)) }
                    Box(Modifier.fillMaxWidth().height(112.dp).padding(horizontal = 40.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                        coil3.compose.AsyncImage(model = logo, contentDescription = title, contentScale = androidx.compose.ui.layout.ContentScale.Fit, modifier = Modifier.fillMaxSize())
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

