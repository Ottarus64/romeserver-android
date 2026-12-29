package at.romeserver.nativ.feature.requests

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsLayout
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import at.romeserver.nativ.data.SeerrGenres
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.data.SeerrSender
import at.romeserver.nativ.data.genreColors
import at.romeserver.nativ.design.CardMenu
import at.romeserver.nativ.design.MenuAction
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.Segmented
import at.romeserver.nativ.design.Toast
import at.romeserver.nativ.design.gridCell
import at.romeserver.nativ.design.gridGap
import at.romeserver.nativ.design.gridPad
import at.romeserver.nativ.design.wheel
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/*
 * Stöbern: die Kacheln auf der Anfragen-Seite und ihre eigenen Seiten (Bestbewertet, Genres, Studios, Sender). Dazu das Menü eines Titels
 * (langes Drücken bzw. Rechtsklick) mit „Nicht interessiert“.
 */

/** Menü eines Seerr-Titels – überall, wo sein Poster steht */
fun seerrMenu(graph: AppGraph, x: SeerrItem, openSeerr: (SeerrRef) -> Unit, toast: (Toast) -> Unit): CardMenu {
    val key = x.art + x.tmdb
    val off = graph.nope.list.value.any { it.key == key }
    return CardMenu(x.titel, listOfNotNull(if (x.art == "serie") "Serie" else "Film", x.jahr).joinToString(" · "), x.hinter ?: x.poster, buildList {
        if (x.status.isEmpty() && x.jf == null) add(MenuAction("Anfragen", Icons.Rounded.Add) { openSeerr(x.ref().copy(request = true)) })
        add(MenuAction("Details", Icons.Outlined.Info) { openSeerr(x.ref()) })
        if (off) add(MenuAction("Wieder empfehlen", Icons.Rounded.Add) { graph.nope.remove(key); toast(Toast("Wird wieder empfohlen")) })
        else add(MenuAction("Nicht interessiert", Icons.Rounded.NotInterested) {
            graph.nope.add(x)
            toast(Toast("Wird nicht mehr empfohlen", "Rückgängig") { graph.nope.remove(key) })
        })
    })
}

@Immutable
data class BestState(val films: List<SeerrItem>? = null, val series: List<SeerrItem>? = null, val kind: String = "film")

/** Platzhalter, bis klar ist, was gilt; Gemerktes steht sofort da */
class BestViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(load())
    val state: StateFlow<BestState> = _state

    private fun path(k: String, p: Int) = "/seerr/entdecken?liste=$k&sort=bewertung" + if (p > 1) "&seite=$p" else ""
    private fun open(l: List<SeerrItem>, art: String) = graph.nope.list.value.map { it.key }.toSet().let { no -> bestOf(l.map { it.copy(art = art) }, 60, graph.scores.map.value).filter { it.art + it.tmdb !in no } }.takeIf { it.isNotEmpty() }
    /** gemerkte Seiten: sofort da */
    private fun load() = BestState(
        open((1..PAGES).flatMap { graph.rs.peek<SeerrList>(path("filme", it))?.first?.ergebnisse.orEmpty() }, "film"),
        open((1..PAGES).flatMap { graph.rs.peek<SeerrList>(path("serien", it))?.first?.ergebnisse.orEmpty() }, "serie"),
    )

    init {
        viewModelScope.launch {
            // oben stehen bei TMDB auch Neues mit wenigen Stimmen und Anime – nach dem Aussieben sollen genug echte Klassiker bleiben
            suspend fun all(k: String, art: String) = (1..PAGES).map { p -> async { runCatching { graph.rs.kept<SeerrList>(path(k, p), 12 * 3600_000L) }.getOrNull()?.ergebnisse.orEmpty() } }.awaitAll().flatten().let { l ->
                    // erst die IMDb-Wertungen, dann zeigen: sonst sortierte sich die Seite vor den Augen um
                    graph.scores.fill(l.map { it.copy(art = art) }.filter(ForYou::familiar), 12_000, deep = true)
                    open(l, art)
                }
            val f = async { all("filme", "film") }; val s = async { all("serien", "serie") }
            _state.value = _state.value.copy(films = f.await() ?: _state.value.films ?: emptyList())
            _state.value = _state.value.copy(series = s.await() ?: _state.value.series ?: emptyList())
        }
    }

    fun kind(k: String) { _state.value = _state.value.copy(kind = k) }
    private companion object { const val PAGES = 8 }
}

@Composable
fun BestRoute(graph: AppGraph, openSeerr: (SeerrRef) -> Unit, back: () -> Unit) {
    val vm: BestViewModel = viewModel(factory = viewModelFactory { initializer { BestViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    BestContent(st, vm::kind, { openSeerr(it.ref()) }, back)
}

/** „Bestbewertet“: was wirklich viele sehr gut finden und noch nicht in der Bibliothek ist */
@Composable
fun BestContent(st: BestState, onKind: (String) -> Unit, onItem: (SeerrItem) -> Unit, back: () -> Unit) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    AnimatedContent(st.kind, transitionSpec = { fadeIn(tween(200, 40)) togetherWith fadeOut(tween(140)) }, label = "bestbewertet") { k ->
        val grid = rememberLazyGridState()
        val l = if (k == "serie") st.series else st.films
        LazyVerticalGrid(
            columns = GridCells.Adaptive(gridCell(108.dp)), state = grid, modifier = Modifier.fillMaxSize().wheel(grid),
            contentPadding = PaddingValues(start = gridPad(15.dp), end = gridPad(15.dp), top = top + 16.dp, bottom = bottom + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(gridGap(12.dp)), verticalArrangement = Arrangement.spacedBy(gridGap(18.dp)),
        ) {
            item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
                PageHead("Bestbewertet", "Nach IMDb", back, Modifier.padding(bottom = 6.dp)) { Segmented(listOf("film" to "Filme", "serie" to "Serien"), st.kind, onKind) }
            }
            if (l == null) items(12, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(Rs.colors.surface)) }
            else items(l, key = { it.art + it.tmdb }) { x -> BoxWithConstraints(Modifier.fillMaxWidth()) { SeerrCard(x, maxWidth, note = listOfNotNull(x.jahr, x.stars()).joinToString(" · ")) { onItem(x) } } }
            if (l != null && l.isEmpty()) item(key = "leer", span = { GridItemSpan(maxLineSpan) }) { EmptyNote(icon = Icons.Rounded.Inbox, title = "Hier ist nichts", text = "Konnte nicht geladen werden, oder du hast schon alles.") }
        }
    }
}

@Composable
fun GenresRoute(graph: AppGraph, open: (Route) -> Unit, back: () -> Unit) {
    var g by remember { mutableStateOf(graph.rs.peek<SeerrGenres>("/seerr/genres")?.first) }
    // nicht erreichbar: das sagen, statt die Seite leer zu lassen
    androidx.compose.runtime.LaunchedEffect(Unit) { if (g == null) g = runCatching { graph.rs.get<SeerrGenres>("/seerr/genres") }.getOrNull() ?: SeerrGenres() }
    GenresContent(g, onList = { k, t -> open(Route.SeerrList(k, t)) }, back = back)
}

/** Studios ([kind] st) oder Sender (nw) – zwei Seiten, gleicher Aufbau */
@Composable
fun LogosRoute(graph: AppGraph, kind: String, open: (Route) -> Unit, back: () -> Unit) {
    var s by remember { mutableStateOf(graph.rs.peek<SeerrSender>("/seerr/sender")?.first) }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (s == null) s = runCatching { graph.rs.get<SeerrSender>("/seerr/sender") }.getOrNull() ?: SeerrSender() }
    LogosContent(if (kind == "st") "Studios" else "Sender", s?.let { if (kind == "st") it.studios else it.sender }, onOpen = { x -> open(Route.SeerrList("$kind-${x.id}", x.name, x.logo)) }, back = back)
}

@Composable
fun GenresContent(g: SeerrGenres?, onList: (String, String) -> Unit, back: () -> Unit) {
    var want by rememberSaveable { mutableStateOf("gf") }
    TilePage("Genres", back, { Segmented(listOf("gf" to "Filme", "gs" to "Serien"), want, { want = it }) }) { cols, gap, w ->
        AnimatedContent(want, transitionSpec = { fadeIn(tween(220, 60)) togetherWith fadeOut(tween(140)) }, label = "genres") { t ->
            val l = (if (t == "gf") g?.film else g?.serie).orEmpty()
            val tint = remember(l) { genreColors(l.map { it.name }) }
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                if (g != null && l.isEmpty()) BrowseEmpty()
                l.withIndex().chunked(cols).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { r.forEach { (i, x) -> GenreTile(x, w, tint[i]) { onList("$t-${x.id}", x.name) } } } }
            }
        }
    }
}

@Composable
fun LogosContent(title: String, l: List<at.romeserver.nativ.data.SeerrLogo>?, onOpen: (at.romeserver.nativ.data.SeerrLogo) -> Unit, back: () -> Unit) {
    TilePage(title, back, {}) { cols, gap, w ->
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            if (l != null && l.isEmpty()) BrowseEmpty()
            l.orEmpty().chunked(cols).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { r.forEach { x -> LogoTile(x, w) { onOpen(x) } } } }
        }
    }
}

/** Seite voller Kacheln: Kopf, darunter so viele Spalten, wie gut hineinpassen */
@Composable
private fun TilePage(title: String, back: () -> Unit, end: @Composable () -> Unit, body: @Composable (cols: Int, gap: androidx.compose.ui.unit.Dp, w: androidx.compose.ui.unit.Dp) -> Unit) {
    val wide = Rs.layout.wide
    val gap = if (wide) 14.dp else 12.dp
    val pad = gridPad(15.dp)
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val inner = maxWidth - pad * 2
        val cols = if (wide) ((inner + gap) / (212.dp + gap)).toInt().coerceAtLeast(3) else (inner / 160.dp).toInt().coerceAtLeast(2)
        val w = at.romeserver.nativ.design.colDp(inner, gap, cols)
        val list = at.romeserver.nativ.design.pageListState()
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().wheel(list), contentPadding = PaddingValues(start = pad, end = pad, top = top + 16.dp, bottom = bottom + 24.dp)) {
            item(key = "head") { PageHead(title, null, back, Modifier.padding(bottom = 20.dp), end) }
            item(key = "raster") { body(cols, gap, w) }
        }
    }
}

/** Bilder für die Kacheln unter „Stöbern“ */
@Immutable
data class BrowseArt(val best: List<String> = emptyList(), val genres: SeerrGenres? = null, val sender: SeerrSender? = null)

/**
 * „Stöbern“ auf der Anfragen-Seite: vier gleich gebaute Kacheln – ein kleiner Fächer aus drei Karten (Poster, Szenen in der Farbe
 * ihres Genres, Logos) und darunter der Name.
 */
@Composable
internal fun BrowseTiles(art: BrowseArt, onOpen: (Route) -> Unit) {
    val wide = Rs.layout.wide
    val gap = if (wide) RsLayout.GAP else 12.dp
    val inner = if (wide) Rs.layout.inner else at.romeserver.nativ.platform.screenDp().width - Rs.layout.pad * 2
    val cols = if (wide && inner > 1000.dp) 4 else 2
    val w = at.romeserver.nativ.design.colDp(inner, gap, cols)
    val films = art.genres?.film.orEmpty()
    val tints = remember(films) { genreColors(films.map { it.name }) }
    val tiles = listOf<Triple<String, Route, @Composable (Int, Modifier) -> Unit>>(
        Triple("Bestbewertet", Route.Best) { i, m -> RsImage(art.best.getOrNull(i), m) },
        Triple("Genres", Route.Genres) { i, m -> films.getOrNull(i)?.let { GenrePic(it, tints[i], m) } },
        Triple("Studios", Route.Studios) { i, m -> LogoPic(art.sender?.studios?.getOrNull(if (i == 0) 3 else i), m) },
        Triple("Sender", Route.Senders) { i, m -> LogoPic(art.sender?.sender?.getOrNull(i), m) },
    )
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        ChapterHeader("Stöbern")
        Column(Modifier.padding(horizontal = Rs.layout.pad), verticalArrangement = Arrangement.spacedBy(gap)) {
            tiles.chunked(cols).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { r.forEach { (t, go, pic) -> BrowseTile(t, w, posters = go == Route.Best, pic) { onOpen(go) } } } }
        }
    }
}

@Composable
private fun BrowseTile(title: String, w: androidx.compose.ui.unit.Dp, posters: Boolean, pic: @Composable (Int, Modifier) -> Unit, onClick: () -> Unit) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    val high = w * (if (wide) 0.62f else 0.80f)
    // Poster hochkant, Szenen und Logos quer – beide füllen etwa gleich viel
    val cw = w * (if (posters) (if (wide) 0.25f else 0.30f) else (if (wide) 0.42f else 0.48f))
    val ch = if (posters) cw * 1.5f else cw * 0.62f
    Column(Modifier.width(w).height(high).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(c.surface).rsPressable(onClick)) {
        Box(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp), contentAlignment = Alignment.Center) {
            // hinten links und rechts, vorne die Mitte
            for (i in listOf(1, 2, 0)) {
                val side = when (i) { 1 -> -1f; 2 -> 1f; else -> 0f }
                Box(
                    Modifier.graphicsLayer {
                        translationX = side * cw.toPx() * (if (posters) 0.74f else 0.40f); translationY = if (side == 0f) 0f else ch.toPx() * 0.06f
                        rotationZ = side * 9f; val s = if (side == 0f) 1f else 0.88f; scaleX = s; scaleY = s
                    }.size(cw, ch).shadow(if (side == 0f) 10.dp else 3.dp, androidx.compose.foundation.shape.RoundedCornerShape(9.dp)).clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp)).background(LOGO_CARD),
                ) {
                    pic(i, Modifier.fillMaxSize())
                    if (side != 0f) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = if (posters) 0.36f else 0.22f)))
                }
            }
        }
        RsText(title, Rs.type.groupTitle.copy(fontSize = if (wide) 19.sp else 17.sp, lineHeight = if (wide) 25.sp else 22.sp), c.text, Modifier.padding(start = 16.dp, end = 12.dp, bottom = 13.dp), maxLines = 1)
    }
}

/** Grund einer Logokarte: etwas heller als die Kachel, damit der Fächer sich abhebt */
private val LOGO_CARD = androidx.compose.ui.graphics.Color(0xFF343944)

@Composable
private fun LogoPic(l: at.romeserver.nativ.data.SeerrLogo?, m: Modifier) {
    if (l?.logo != null) coil3.compose.AsyncImage(l.logo, null, m.padding(horizontal = 14.dp, vertical = 10.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit, filterQuality = at.romeserver.nativ.design.imageQuality())
}

@Composable
private fun BrowseEmpty() = EmptyNote(title = "Gerade nicht erreichbar", text = "Seerr antwortet nicht. Versuch es später noch einmal.")
