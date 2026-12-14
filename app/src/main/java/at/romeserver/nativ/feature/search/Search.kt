package at.romeserver.nativ.feature.search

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.LibrarySearch
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.data.PersonCard
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.design.PosterCard
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.requests.EmptyNote
import at.romeserver.nativ.feature.requests.SeerrCard
import at.romeserver.nativ.feature.requests.SeerrRef
import at.romeserver.nativ.feature.requests.ref
import at.romeserver.nativ.ui.BarSpace
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/*
 * Suche: Bibliothek und Seerr in einem. Oben die Treffer der eigenen Bibliothek (Filme und Serien, Personen, Folgen),
 * darunter, was es noch nicht gibt – zum Anfragen. Ohne Begriff: zuletzt gesucht. Ergebnisse wechseln weich (alte Treffer
 * bleiben stehen, bis neue da sind).
 */

@Immutable
data class SearchState(
    val query: String = "",
    val lib: LibrarySearch? = null,
    val seerr: List<SeerrItem>? = null,
    val loading: Boolean = false,
    val recent: List<String> = emptyList(),
    val seerrOn: Boolean = true,
)

class SearchViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(SearchState(recent = readRecent(), seerrOn = graph.rs.me.value?.dienste?.seerr != false))
    val state: StateFlow<SearchState> = _state
    private var job: Job? = null

    private fun readRecent() = graph.prefs.getString("rs-search-recent", "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun query(q: String) {
        _state.value = _state.value.copy(query = q)
        job?.cancel()
        val t = q.trim()
        if (t.length < 2) { _state.value = _state.value.copy(lib = null, seerr = null, loading = false); return }
        job = viewModelScope.launch {
            delay(280)                      // kurz warten, bis man fertig getippt hat
            _state.value = _state.value.copy(loading = true)
            val s = graph.sessions.session.value ?: return@launch
            val lib = async { runCatching { graph.repo.search(s, t) }.getOrNull() }
            val sr = async {
                if (graph.rs.me.value?.dienste?.seerr == false) null
                else runCatching { graph.rs.get<SeerrList>("/seerr/suche?q=" + android.net.Uri.encode(t)) }.getOrNull()?.ergebnisse
            }
            _state.value = _state.value.copy(lib = lib.await() ?: LibrarySearch())
            _state.value = _state.value.copy(seerr = sr.await().orEmpty(), loading = false)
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
    SearchContent(
        st, focus = active,
        onQuery = vm::query,
        onRecent = vm::query,
        onForget = vm::forget,
        onCard = { vm.remember(); open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) },
        onEpisode = { vm.remember(); open(Route.Episode(it.id, it.subtitle?.substringAfter(" · ", "").orEmpty(), it.imageUrl)) },
        onPerson = { vm.remember(); open(Route.Person(it.id, it.name, it.imageUrl)) },
        onSeerr = { vm.remember(); openSeerr(it.ref()) },
    )
}

@Composable
fun SearchContent(
    st: SearchState,
    focus: Boolean,
    onQuery: (String) -> Unit,
    onRecent: (String) -> Unit,
    onForget: (String) -> Unit,
    onCard: (MediaCard) -> Unit,
    onEpisode: (MediaCard) -> Unit,
    onPerson: (PersonCard) -> Unit,
    onSeerr: (SeerrItem) -> Unit,
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fr = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    val fm = LocalFocusManager.current
    // Bereich geöffnet → gleich tippen können
    LaunchedEffect(focus) { if (focus && st.query.isEmpty()) runCatching { fr.requestFocus() } }
    val grid = rememberLazyGridState()
    // Scrollen in den Treffern: Tastatur weg
    LaunchedEffect(grid.isScrollInProgress) { if (grid.isScrollInProgress) { kb?.hide(); fm.clearFocus() } }
    val lib = st.lib
    val seerr = st.seerr.orEmpty().filter { it.jf == null }
    Column(Modifier.fillMaxSize()) {
        // Suchfeld
        Row(
            Modifier.padding(top = top + 14.dp, start = 15.dp, end = 15.dp, bottom = 6.dp).fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(c.surface).padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = c.textDim, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (st.query.isEmpty()) RsText("Filme, Serien, Personen", Rs.type.body.copy(fontSize = 16.sp), c.textDim)
                BasicTextField(
                    st.query, onQuery, singleLine = true,
                    textStyle = TextStyle(fontSize = 16.sp, color = c.text), cursorBrush = SolidColor(c.accent),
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
        LazyVerticalGrid(
            columns = GridCells.Adaptive(108.dp), state = grid, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = 10.dp, bottom = bottom + BarSpace + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (st.query.trim().length < 2) {
                if (st.recent.isEmpty()) item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyNote(icon = Icons.Rounded.Search, title = "Suchen", text = "In deiner Bibliothek und bei Seerr – was es noch nicht gibt, kannst du gleich anfragen.")
                } else {
                    item(key = "rh", span = { GridItemSpan(maxLineSpan) }) { RsText("Zuletzt gesucht", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text, Modifier.padding(top = 6.dp)) }
                    items(st.recent, key = { "r$it" }, span = { GridItemSpan(maxLineSpan) }) { t ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).rsPressable { onRecent(t) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.History, null, tint = c.textDim, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            RsText(t, Rs.type.body.copy(fontSize = 16.sp), c.text, Modifier.weight(1f))
                            Box(Modifier.size(36.dp).clip(CircleShape).rsPressable { onForget(t) }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, "Entfernen", tint = c.textDim, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                return@LazyVerticalGrid
            }
            if (lib == null) {
                items(9, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
                return@LazyVerticalGrid
            }
            val none = lib.titles.isEmpty() && lib.episodes.isEmpty() && lib.people.isEmpty() && seerr.isEmpty() && !st.loading
            if (none) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                EmptyNote(icon = Icons.Rounded.SearchOff, title = "Nichts gefunden", text = "Zu „${st.query.trim()}“ gibt es nichts – weder in der Bibliothek noch bei Seerr.")
            }
            if (lib.titles.isNotEmpty()) {
                item(key = "th", span = { GridItemSpan(maxLineSpan) }) { Head("In der Bibliothek", "${lib.titles.size} Titel") }
                items(lib.titles, key = { "t" + it.id }) { card -> BoxWithConstraints(Modifier.fillMaxWidth()) { PosterCard(card, maxWidth) { onCard(card) } } }
            }
            if (lib.people.isNotEmpty()) item(key = "pp", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Head("Personen", null)
                    LazyRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(lib.people, key = { it.id }) { p ->
                            Column(Modifier.width(84.dp).rsPressable { onPerson(p) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(78.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                                    if (p.imageUrl != null) RsImage(p.imageUrl, Modifier.fillMaxSize())
                                    else Icon(Icons.Rounded.Person, null, tint = c.textDim, modifier = Modifier.size(34.dp))
                                }
                                RsText(p.name, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium), c.text, Modifier.padding(top = 7.dp), maxLines = 2, align = TextAlign.Center)
                            }
                        }
                    }
                }
            }
            if (lib.episodes.isNotEmpty()) {
                item(key = "eh", span = { GridItemSpan(maxLineSpan) }) { Head("Folgen", null) }
                items(lib.episodes, key = { "e" + it.id }, span = { GridItemSpan(maxLineSpan) }) { e ->
                    Row(Modifier.fillMaxWidth().rsPressable { onEpisode(e) }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(132.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface)) { RsImage(e.imageUrl, Modifier.fillMaxSize()) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            RsText(e.title, Rs.type.button.copy(fontSize = 15.5.sp), c.text)
                            e.subtitle?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, maxLines = 2) }
                        }
                    }
                }
            }
            if (seerr.isNotEmpty()) {
                item(key = "sh", span = { GridItemSpan(maxLineSpan) }) { Head("Zum Anfragen", "noch nicht in der Bibliothek") }
                items(seerr, key = { "s" + it.art + it.tmdb }) { x -> BoxWithConstraints(Modifier.fillMaxWidth()) { SeerrCard(x, maxWidth) { onSeerr(x) } } }
            } else if (st.loading && st.seerrOn) {
                item(key = "sl", span = { GridItemSpan(maxLineSpan) }) { Head("Zum Anfragen", "sucht bei Seerr …") }
            }
        }
    }
}

/** Überschrift einer Gruppe (wie die Reihen-Titel, aber bündig mit dem Raster) */
@Composable
private fun Head(title: String, caption: String?) {
    val c = Rs.colors
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
        RsText(title, Rs.type.sectionTitle, c.text)
        caption?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), c.textDim, Modifier.padding(start = 10.dp, bottom = 3.dp)) }
    }
}
