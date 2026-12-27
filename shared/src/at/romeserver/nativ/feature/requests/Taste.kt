package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.design.wheel
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import at.romeserver.nativ.data.TasteItem
import at.romeserver.nativ.design.PlayButton
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * „Was gefällt dir?“: Titel aus der eigenen Bibliothek antippen, die einem gefallen. Die History zeigt nicht immer, was
 * man selbst mag (gemeinsames Konto, nebenbei Gelaufenes) – die Auswahl wird zum stärksten Ausgangspunkt für „Für dich“.
 */
@Immutable
data class TasteState(val items: List<TasteItem>? = null, val picked: List<TasteItem> = emptyList(), val err: String? = null, /** „Nicht interessiert“ – hier lässt es sich zurücknehmen */ val nope: List<Nope> = emptyList())

class TasteViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(TasteState(picked = graph.taste.list.value, nope = graph.nope.list.value))
    val state: StateFlow<TasteState> = _state

    init {
        viewModelScope.launch { graph.nope.list.collect { _state.value = _state.value.copy(nope = it) } }
        viewModelScope.launch {
            val s = graph.sessions.session.value ?: return@launch
            runCatching { graph.repo.tasteCandidates(s) }
                .onSuccess { _state.value = _state.value.copy(items = it) }
                .onFailure { e -> _state.value = _state.value.copy(items = emptyList(), err = e.message) }
        }
    }

    fun again(n: Nope) = graph.nope.remove(n.key)

    fun toggle(t: TasteItem) {
        val p = _state.value.picked
        _state.value = _state.value.copy(picked = if (p.any { it.art == t.art && it.tmdb == t.tmdb }) p.filterNot { it.art == t.art && it.tmdb == t.tmdb } else p + t)
    }

    /** merken und „Für dich“ im Hintergrund neu rechnen */
    fun save() {
        graph.taste.save(_state.value.picked)
        graph.scope.launch {
            runCatching { ForYou.compute(graph, force = true) }
            graph.tasteChanged.value = System.currentTimeMillis()
        }
    }
}

@Composable
fun TasteRoute(graph: AppGraph, back: () -> Unit) {
    val vm: TasteViewModel = viewModel(factory = viewModelFactory { initializer { TasteViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    TasteContent(st, onToggle = vm::toggle, onDone = { vm.save(); back() }, back = back, onAgain = vm::again)
}

/** beim ersten Öffnen, solange nichts ausgewählt ist: ohne Zurück, erst mit drei Titeln geht es weiter ([back] = null im Inhalt) */
@Composable
fun TasteGate(graph: AppGraph, onDone: () -> Unit) {
    val vm: TasteViewModel = viewModel(key = "pflicht", factory = viewModelFactory { initializer { TasteViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    // Netz genau jetzt weg oder kaum Titel da: niemanden festhalten, beim nächsten Start kommt die Frage wieder
    androidx.compose.runtime.LaunchedEffect(st.items) { if (st.items?.let { it.size < at.romeserver.nativ.data.TasteStore.MIN } == true) onDone() }
    TasteContent(st, onToggle = vm::toggle, onDone = { vm.save(); onDone() }, back = null)
}

@Composable
fun TasteContent(st: TasteState, onToggle: (TasteItem) -> Unit, onDone: () -> Unit, back: (() -> Unit)?, onAgain: (Nope) -> Unit = {}) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val keys = st.picked.map { it.art + it.tmdb }.toHashSet()
    // schon Gewähltes steht vorn (auch wenn es nicht mehr unter den Vorschlägen ist)
    val list = st.items?.let { l -> st.picked + l.filter { it.art + it.tmdb !in keys } }
    Box(Modifier.fillMaxSize()) {
        val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(at.romeserver.nativ.design.gridCell(104.dp)), state = grid, modifier = Modifier.fillMaxSize().wheel(grid),
            contentPadding = PaddingValues(start = at.romeserver.nativ.design.gridPad(15.dp), end = at.romeserver.nativ.design.gridPad(15.dp), top = top + 16.dp, bottom = bottom + 110.dp),
            horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(12.dp)), verticalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(16.dp)),
        ) {
            item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(bottom = 4.dp)) {
                    PageHead("Was gefällt dir?", null, back)
                    RsText(
                        if (back == null) "Such dir mindestens drei Titel aus, die du magst. Daraus entstehen deine Empfehlungen, am Handy und am PC. Ändern kannst du das jederzeit unter Anfragen."
                        else "Tippe an, was dir gefällt, mindestens drei.",
                        Rs.type.body.copy(fontSize = 15.sp, lineHeight = 20.sp), c.textDim, Modifier.widthIn(max = 720.dp).padding(top = 14.dp), maxLines = 4,
                    )
                }
            }
            if (back != null && st.nope.isNotEmpty()) item(key = "nicht", span = { GridItemSpan(maxLineSpan) }) { NopeRow(st.nope, onAgain) }
            if (list == null) items(12, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
            else items(list, key = { it.art + it.tmdb }) { t ->
                BoxWithConstraints(Modifier.fillMaxWidth()) { TasteCard(t, t.art + t.tmdb in keys) { onToggle(t) } }
            }
            if (list != null && list.isEmpty()) item(key = "leer", span = { GridItemSpan(maxLineSpan) }) {
                EmptyNote(title = "Keine Titel gefunden", text = st.err ?: "In der Bibliothek gibt es nichts mit TMDB-Angaben.")
            }
        }
        // unten: Fertig mit Anzahl, auf einem Verlauf (die Poster laufen darunter weich aus)
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to c.bg.copy(alpha = 0f), 0.35f to c.bg.copy(alpha = 0.92f), 1f to c.bg))
                .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = bottom + 18.dp),
        ) {
            val n = st.picked.size
            val left = at.romeserver.nativ.data.TasteStore.MIN - n
            PlayButton(
                if (left > 0) "Noch $left auswählen" else "Fertig · $n ausgewählt", Icons.Rounded.Check,
                // breit: Knopf in der Mitte statt über die ganze Breite
                Modifier.align(Alignment.Center).widthIn(max = if (at.romeserver.nativ.design.Rs.layout.wide) 420.dp else androidx.compose.ui.unit.Dp.Infinity).fillMaxWidth().height(52.dp)
                    .graphicsLayer { alpha = if (left > 0) 0.5f else 1f }, onClick = { if (left <= 0) onDone() },
            )
        }
    }
}

/** „Nicht interessiert“: kleine Poster, antippen holt den Titel zurück */
@Composable
private fun NopeRow(l: List<Nope>, onAgain: (Nope) -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp)) {
        RsText("Nicht interessiert", Rs.type.cardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), c.text)
        RsText("Antippen, damit es wieder empfohlen wird.", Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim)
        val row = at.romeserver.nativ.design.rowListState()
        at.romeserver.nativ.design.HoverRow(row) {
            androidx.compose.foundation.lazy.LazyRow(Modifier.padding(top = 12.dp), state = row, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(l.size, key = { l[it].key }) { i ->
                    val n = l[i]
                    Box(Modifier.animateItem().size(64.dp, 96.dp).clip(RsShapes.card).background(c.surface).rsPressable { onAgain(n) }) {
                        RsImage(n.poster, Modifier.fillMaxSize().graphicsLayer { alpha = 0.45f })
                        Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Undo, "„${n.title}“ wieder empfehlen", tint = Color.White, modifier = Modifier.align(Alignment.Center).size(24.dp))
                    }
                }
            }
        }
    }
}

/** Poster zum Antippen: gewählt = Akzentrahmen und Haken, der Rest bleibt ruhig */
@Composable
private fun TasteCard(t: TasteItem, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().rsPressable(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)
                .then(if (on) Modifier.border(3.dp, c.accentFill, RsShapes.card) else Modifier),
        ) {
            RsImage(t.poster, Modifier.fillMaxSize().graphicsLayer { alpha = if (on) 1f else 0.92f })
            if (on) Box(
                Modifier.align(Alignment.TopEnd).padding(7.dp).size(26.dp).clip(CircleShape).background(c.accentFill),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Check, "Gewählt", tint = Rs.colors.onAccent, modifier = Modifier.size(18.dp)) }
        }
        Spacer(Modifier.height(7.dp))
        RsText(t.title, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 17.sp), if (on) c.text else c.textDim, maxLines = 1, align = TextAlign.Center)
    }
}
