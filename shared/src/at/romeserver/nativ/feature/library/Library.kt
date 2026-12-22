package at.romeserver.nativ.feature.library

import androidx.compose.ui.unit.sp
import at.romeserver.nativ.design.rsPressable
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.HeaderCircle
import at.romeserver.nativ.design.PosterCard
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class LibraryState(val items: List<MediaCard> = emptyList(), val loading: Boolean = true, val sort: String = "name")

class LibraryViewModel(private val graph: AppGraph, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow(LibraryState(sort = graph.prefs.getString("rs-lib-sort@$id", "name") ?: "name"))
    val state: StateFlow<LibraryState> = _state

    init { load() }

    private fun load() {
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            runCatching { graph.repo.library(s, id, _state.value.sort) }
                .onSuccess { _state.value = _state.value.copy(items = it, loading = false) }
                .onFailure { _state.value = _state.value.copy(loading = false) }
        }
    }

    fun sort(k: String) {
        if (k == _state.value.sort) return
        graph.prefs.edit().putString("rs-lib-sort@$id", k).apply()
        _state.value = _state.value.copy(sort = k)
        load()
    }
}

private val SORTS = listOf("name" to "A–Z", "neu" to "Neu hinzugefügt", "bewertung" to "Bewertung", "jahr" to "Jahr")

@Composable
fun LibraryRoute(graph: AppGraph, route: Route.Library, open: (Route) -> Unit, back: () -> Unit) {
    val vm: LibraryViewModel = viewModel(key = "lib:${route.id}", factory = viewModelFactory { initializer { LibraryViewModel(graph, route.id) } })
    val st by vm.state.collectAsStateWithLifecycle()
    LibraryContent(route.title, st, vm::sort, onCard = { open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) }, back = back)
}

/** Bibliothek: alle Titel als Poster-Raster, oben Sortierung (gemerkt je Bibliothek) */
@Composable
fun LibraryContent(title: String, st: LibraryState, onSort: (String) -> Unit, onCard: (MediaCard) -> Unit, back: () -> Unit) {
    val c = Rs.colors
    var unseen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var genre by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    // die häufigsten zuerst; Genres mit nur einem Titel helfen beim Suchen nicht
    val genres = androidx.compose.runtime.remember(st.items) { st.items.flatMap { it.genres }.groupingBy { it }.eachCount().filter { it.value > 1 }.entries.sortedByDescending { it.value }.map { it.key } }
    val shown = androidx.compose.runtime.remember(st.items, unseen, genre) { st.items.filter { (!unseen || !it.played) && (genre == null || genre in it.genres) } }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(at.romeserver.nativ.design.gridCell(108.dp)),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = at.romeserver.nativ.design.gridPad(15.dp), end = at.romeserver.nativ.design.gridPad(15.dp), top = top + 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(12.dp)),
        verticalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(18.dp)),
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
            // was man wählt, steht im Knopf – so passt alles in eine Zeile, ohne dass etwas aus dem Bild läuft
            val filters: @Composable (Modifier) -> Unit = { m ->
                Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickPill(if (st.sort == "neu") "Neu" else SORTS.firstOrNull { it.first == st.sort }?.second ?: "A–Z", false, SORTS, st.sort) { onSort(it) }
                    if (genres.size > 1) PickPill(genre ?: "Genre", genre != null, listOf("" to "Alle Genres") + genres.map { it to it }, genre.orEmpty(), Modifier.weight(1f, fill = false)) { genre = it.ifEmpty { null } }
                    if (unseen || st.items.any { it.played }) Chip("Ungesehen", unseen) { unseen = !unseen }
                }
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeaderCircle(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        RsText(title, Rs.type.pageTitle, c.text)
                        if (!st.loading) RsText(if (shown.size != st.items.size) "${shown.size} von ${st.items.size} Titeln" else "${st.items.size} Titel", Rs.type.cardSub, c.textDim)
                    }
                    // Rechner: Filter rechts neben dem Titel – spart eine Zeile, die Poster beginnen weiter oben
                    if (Rs.layout.wide) { Spacer(Modifier.weight(1f)); filters(Modifier) }
                }
                if (!Rs.layout.wide) filters(Modifier.padding(top = 16.dp))
            }
        }
        if (st.loading) items(12, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
        else if (shown.isEmpty() && st.items.isNotEmpty()) item(key = "leer", span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                RsText("Nichts dabei", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text)
                RsText("Filter zurücksetzen", Rs.type.button, c.accentText, Modifier.padding(top = 6.dp).clip(RsShapes.small).rsPressable { unseen = false; genre = null }.padding(8.dp))
            }
        } else items(shown, key = { it.id }) { card -> BoxWithConstraints(Modifier.fillMaxWidth()) { PosterCard(card, maxWidth) { onCard(card) } } }
    }
}

/** Kapsel mit Auswahl: zeigt, was gilt; Antippen öffnet die Liste. active = es wird gefiltert (getönt wie ein gewählter Chip) */
@Composable
private fun PickPill(label: String, active: Boolean, options: List<Pair<String, String>>, current: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val c = Rs.colors
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val shape = androidx.compose.foundation.shape.CircleShape
    Box(modifier) {
        Row(
            Modifier.height(36.dp).clip(shape).background(if (active) c.accent.copy(alpha = 0.17f) else c.surface)
                .border(1.dp, if (active) c.accent.copy(alpha = 0.45f) else Color.Transparent, shape).rsPressable { open = true }.padding(start = 15.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RsText(label, Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), if (active) c.accentText else c.text, Modifier.weight(1f, fill = false))
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = if (active) c.accentText else c.textDim, modifier = Modifier.padding(start = 2.dp).size(20.dp))
        }
        // Ecken wie die Karten der App (sonst fast eckig)
        androidx.compose.material.MaterialTheme(shapes = androidx.compose.material.MaterialTheme.shapes.copy(medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp))) {
        androidx.compose.material.DropdownMenu(expanded = open, onDismissRequest = { open = false }, offset = androidx.compose.ui.unit.DpOffset(0.dp, 6.dp), modifier = Modifier.background(c.surface2).widthIn(min = 200.dp).heightIn(max = 420.dp)) {
            options.forEach { (k, l) ->
                androidx.compose.material.DropdownMenuItem(onClick = { open = false; if (k != current) onPick(k) }) {
                    RsText(l, Rs.type.body, if (k == current) c.accentText else c.text, Modifier.weight(1f))
                    if (k == current) Icon(Icons.Rounded.Check, "Gewählt", tint = c.accentText, modifier = Modifier.padding(start = 16.dp).size(19.dp))
                }
            }
        }
        }
    }
}
