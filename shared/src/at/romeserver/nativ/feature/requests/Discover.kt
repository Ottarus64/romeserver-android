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
import androidx.compose.runtime.Composable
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
 * Stöbern auf eigenen Seiten: „Bestbewertet“ und die Kacheln für Genres, Studios und Sender. Dazu das Menü eines Titels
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

class BestViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(load())
    val state: StateFlow<BestState> = _state

    private fun path(k: String, p: Int) = "/seerr/entdecken?liste=$k&sort=bewertung" + if (p > 1) "&seite=$p" else ""
    private fun open(l: List<SeerrItem>, art: String) = graph.nope.list.value.map { it.key }.toSet().let { no -> bestOf(l.map { it.copy(art = art) }, 60).filter { it.art + it.tmdb !in no } }.takeIf { it.isNotEmpty() }
    /** gemerkte Seiten: sofort da */
    private fun load() = BestState(
        open((1..PAGES).flatMap { graph.rs.peek<SeerrList>(path("filme", it))?.first?.ergebnisse.orEmpty() }, "film"),
        open((1..PAGES).flatMap { graph.rs.peek<SeerrList>(path("serien", it))?.first?.ergebnisse.orEmpty() }, "serie"),
    )

    init {
        viewModelScope.launch {
            // oben stehen bei TMDB auch Neues mit wenigen Stimmen und Anime – nach dem Aussieben sollen genug echte Klassiker bleiben
            suspend fun all(k: String, art: String) = (1..PAGES).map { p -> async { runCatching { graph.rs.kept<SeerrList>(path(k, p), 12 * 3600_000L) }.getOrNull()?.ergebnisse.orEmpty() } }.awaitAll().flatten().let { open(it, art) }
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
                PageHead("Bestbewertet", null, back, Modifier.padding(bottom = 6.dp)) { Segmented(listOf("film" to "Filme", "serie" to "Serien"), st.kind, onKind) }
            }
            if (l == null) items(12, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(Rs.colors.surface)) }
            else items(l, key = { it.art + it.tmdb }) { x -> BoxWithConstraints(Modifier.fillMaxWidth()) { SeerrCard(x, maxWidth, note = listOfNotNull(x.jahr, x.stars()).joinToString(" · ")) { onItem(x) } } }
            if (l != null && l.isEmpty()) item(key = "leer", span = { GridItemSpan(maxLineSpan) }) { EmptyNote(icon = Icons.Rounded.Inbox, title = "Hier ist nichts", text = "Konnte nicht geladen werden, oder du hast schon alles.") }
        }
    }
}

@Composable
fun BrowseRoute(graph: AppGraph, tab: String, open: (Route) -> Unit, back: () -> Unit) {
    var g by remember { mutableStateOf(graph.rs.peek<SeerrGenres>("/seerr/genres")?.first) }
    var s by remember { mutableStateOf(graph.rs.peek<SeerrSender>("/seerr/sender")?.first) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (g == null) g = runCatching { graph.rs.get<SeerrGenres>("/seerr/genres") }.getOrNull()
        if (s == null) s = runCatching { graph.rs.get<SeerrSender>("/seerr/sender") }.getOrNull()
        // nicht erreichbar: das sagen, statt die Seite leer zu lassen
        g = g ?: SeerrGenres(); s = s ?: SeerrSender()
    }
    BrowseContent(g, s, tab, onList = { k, t ->
        // Studio/Sender: das Logo kommt mit auf die Seite
        val id = k.substringAfter('-').toIntOrNull()
        val logo = when {
            k.startsWith("st-") -> s?.studios?.firstOrNull { it.id == id }?.logo
            k.startsWith("nw-") -> s?.sender?.firstOrNull { it.id == id }?.logo
            else -> null
        }
        open(Route.SeerrList(k, t, logo))
    }, back = back)
}

/** Genres (Filme/Serien) oder Studios/Sender als Kacheln über die ganze Breite */
@Composable
fun BrowseContent(g: SeerrGenres?, s: SeerrSender?, tab: String, onList: (String, String) -> Unit, back: () -> Unit) {
    val genres = tab == "gf" || tab == "gs"
    val tabs = if (genres) listOf("gf" to "Filme", "gs" to "Serien") else listOf("st" to "Studios", "nw" to "Sender")
    var want by rememberSaveable { mutableStateOf(tab) }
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
            item(key = "head") { PageHead(if (genres) "Genres" else if (wide) "Studios und Sender" else "Studios", null, back, Modifier.padding(bottom = 20.dp)) { Segmented(tabs, want, { want = it }, segment = 82.dp) } }
            item(key = "raster") {
                AnimatedContent(want, transitionSpec = { fadeIn(tween(220, 60)) togetherWith fadeOut(tween(140)) }, label = "stöbern") { t ->
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        if (t == "gf" || t == "gs") {
                            val l = (if (t == "gf") g?.film else g?.serie).orEmpty()
                            if (g != null && l.isEmpty()) BrowseEmpty()
                            val tint = remember(l) { genreColors(l.map { it.name }) }
                            l.withIndex().chunked(cols).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { r.forEach { (i, x) -> GenreTile(x, w, tint[i]) { onList("$t-${x.id}", x.name) } } } }
                        } else {
                            val l = (if (t == "st") s?.studios else s?.sender).orEmpty()
                            if (s != null && l.isEmpty()) BrowseEmpty()
                            l.chunked(cols).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { r.forEach { x -> LogoTile(x, w) { onList("$t-${x.id}", x.name) } } } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseEmpty() = EmptyNote(title = "Gerade nicht erreichbar", text = "Seerr antwortet nicht. Versuch es später noch einmal.")
