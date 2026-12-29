package at.romeserver.nativ.feature.merkliste

import at.romeserver.nativ.design.wheel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.CircleButton
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.PosterCard
import at.romeserver.nativ.ui.BarSpace
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class WlFilter(val label: String) { ALLE("Alle"), FILME("Filme"), SERIEN("Serien") }

data class MerklisteState(
    val items: List<MediaCard> = emptyList(),
    val loading: Boolean = true,
    val filter: WlFilter = WlFilter.ALLE,
    val hidePlayed: Boolean = false,
) {
    val shown: List<MediaCard> get() = items.filter {
        (filter == WlFilter.ALLE || (filter == WlFilter.FILME && it.kind == Kind.MOVIE) || (filter == WlFilter.SERIEN && it.kind == Kind.SERIES)) &&
            (!hidePlayed || !it.played)
    }
}

class MerklisteViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(MerklisteState())
    val state: StateFlow<MerklisteState> = _state

    init {
        load()
        viewModelScope.launch { graph.metaChanged.collect { m -> _state.value = _state.value.copy(items = _state.value.items.map(m::card)); load() } }
    }

    /** beim Zurückkommen auf den Bereich still auffrischen (auf einer Detailseite kann sich etwas geändert haben) */
    fun load() {
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            runCatching { graph.repo.merkliste(s) }
                .onSuccess { _state.value = _state.value.copy(items = it, loading = false) }
                .onFailure { _state.value = _state.value.copy(loading = false) }
        }
    }

    fun filter(f: WlFilter) { _state.value = _state.value.copy(filter = f) }
    fun hidePlayed() { _state.value = _state.value.copy(hidePlayed = !_state.value.hidePlayed) }
}

@Composable
fun MerklisteRoute(graph: AppGraph, open: (Route) -> Unit, onRandom: (() -> Unit)? = null) {
    val vm: MerklisteViewModel = viewModel(factory = viewModelFactory { initializer { MerklisteViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.load() }
    MerklisteContent(st, onFilter = vm::filter, onHidePlayed = vm::hidePlayed, onCard = { open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) }, onRandom = onRandom)
}

@Composable
fun MerklisteContent(st: MerklisteState, onFilter: (WlFilter) -> Unit, onHidePlayed: () -> Unit, onCard: (MediaCard) -> Unit, onRandom: (() -> Unit)? = null) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val haptic = LocalHapticFeedback.current
    val shown = st.shown
    val grid = rememberLazyGridState()
    at.romeserver.nativ.ui.ToTop(at.romeserver.nativ.ui.Tab.MERKLISTE, grid)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(at.romeserver.nativ.design.gridCell(108.dp)),
        state = grid,
        modifier = Modifier.fillMaxSize().wheel(grid),
        contentPadding = PaddingValues(start = at.romeserver.nativ.design.gridPad(16.dp), end = at.romeserver.nativ.design.gridPad(16.dp), top = top + 8.dp, bottom = bottom + BarSpace + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(10.dp)),
        verticalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(16.dp)),
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        RsText("Merkliste", Rs.type.pageTitle, c.text)
                        if (!st.loading) RsText(if (shown.size == 1) "1 Titel" else "${shown.size} Titel", Rs.type.cardSub, c.textDim, Modifier.padding(top = 2.dp))
                    }
                    // Zufall: das Würfel-Blatt (mit Auswahl); ohne das (Test) wie bisher einen Titel aus der Liste öffnen
                    if (shown.isNotEmpty() || onRandom != null) CircleButton(Icons.Rounded.Casino, "Zufall") {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (onRandom != null) onRandom() else onCard(shown.random())
                    }
                }
                Row(Modifier.padding(top = 14.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WlFilter.entries.forEach { f -> Chip(f.label, st.filter == f) { onFilter(f) } }
                    Spacer(Modifier.weight(1f))
                    Chip("Ungesehen", st.hidePlayed) { onHidePlayed() }
                }
            }
        }
        if (st.loading) {
            items(9, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
        } else if (shown.isEmpty()) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                RsText(
                    if (st.items.isEmpty()) "Noch nichts gemerkt. Auf einer Detailseite mit dem Lesezeichen merken." else "Nichts in dieser Auswahl.",
                    Rs.type.body, c.textDim, Modifier.fillMaxWidth().padding(top = 40.dp), maxLines = 3, align = TextAlign.Center,
                )
            }
        } else {
            items(shown, key = { it.id }) { card -> GridPoster(card) { onCard(card) } }
        }
    }
}

@Composable
private fun GridPoster(card: MediaCard, onClick: () -> Unit) {
    // gleiche Karte wie in den Reihen, nur in voller Spaltenbreite
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        PosterCard(card, maxWidth, onClick)
    }
}
