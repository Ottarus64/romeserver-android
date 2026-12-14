package at.romeserver.nativ.feature.requests

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.CalEntry
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.RsRequests
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/*
 * Kalender: was demnächst kommt – neue Folgen der Serien in der Bibliothek (aus Jellyfin) und angefragte Titel, die bald
 * erscheinen (aus Seerr). Nach Tagen geordnet („Heute“, „Morgen“, „Freitag, 19. Dezember“), nichts aus der Vergangenheit.
 */

@Immutable
data class CalendarState(val entries: List<CalEntry> = emptyList(), val loading: Boolean = true, val filter: String = "")

class CalendarViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(CalendarState())
    val state: StateFlow<CalendarState> = _state

    init {
        viewModelScope.launch {
            val s = graph.sessions.session.value ?: run { _state.value = _state.value.copy(loading = false); return@launch }
            val eps = async { runCatching { graph.repo.upcoming(s) }.getOrDefault(emptyList()) }
            val req = async {
                if (graph.rs.me.value?.dienste?.seerr == false) emptyList()
                else runCatching { graph.rs.get<RsRequests>("/anfragen?filter=demnaechst&seite=1") }.getOrNull()?.eintraege.orEmpty().mapNotNull { r ->
                    val t = r.erscheint ?: return@mapNotNull null
                    val d = java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                    CalEntry(
                        id = "rq${r.id}", kind = Kind.OTHER, title = r.titel, sub = if (r.art == "serie") "Angefragte Serie" + (r.staffeln?.takeIf { it.isNotEmpty() }?.let { " · " + seasonsText(it) } ?: "") else "Angefragter Film",
                        imageUrl = r.hinter ?: r.poster, date = d, tmdb = r.tmdb, art = r.art, poster = r.poster, status = r.status,
                    )
                }
            }
            val all = (eps.await() + req.await()).sortedWith(compareBy({ it.date }, { it.title }))
            _state.value = CalendarState(all, loading = false, filter = _state.value.filter)
        }
    }

    fun filter(f: String) { _state.value = _state.value.copy(filter = f) }
}

@Composable
fun CalendarRoute(graph: AppGraph, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit, back: () -> Unit) {
    val vm: CalendarViewModel = viewModel(factory = viewModelFactory { initializer { CalendarViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    CalendarContent(st, onFilter = vm::filter, back = back, onEntry = { e ->
        if (e.kind == Kind.EPISODE) open(Route.Episode(e.id, e.sub, e.imageUrl, seriesHint = e.seriesId))
        else e.tmdb?.let { openSeerr(SeerrRef(e.art ?: "film", it, e.title, e.poster, e.imageUrl, e.status)) }
    })
}

private val DAY = DateTimeFormatter.ofPattern("EEEE, d. MMMM", java.util.Locale.GERMAN)

fun dayLabel(d: LocalDate, today: LocalDate = LocalDate.now()): String = when (d) {
    today -> "Heute"
    today.plusDays(1) -> "Morgen"
    else -> d.format(DAY)
}

@Composable
fun CalendarContent(st: CalendarState, onFilter: (String) -> Unit, onEntry: (CalEntry) -> Unit, back: () -> Unit, today: LocalDate = LocalDate.now()) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val shown = st.entries.filter { st.filter.isEmpty() || (st.filter == "serie") == (it.kind == Kind.EPISODE || it.art == "serie") }
    val days = shown.groupBy { it.date }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 24.dp)) {
        item(key = "head") {
            Column(Modifier.padding(horizontal = 15.dp)) {
                PageHead("Kalender", "Neue Folgen und Angefragtes", back)
                Row(Modifier.padding(top = 16.dp, bottom = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to "Alles", "serie" to "Serien", "film" to "Filme").forEach { (k, l) -> Chip(l, st.filter == k) { onFilter(k) } }
                }
            }
        }
        if (st.loading) items(5, key = { "sk$it" }) { Box(Modifier.padding(horizontal = 15.dp, vertical = 8.dp).fillMaxWidth().height(76.dp).clip(RsShapes.card).background(c.surface)) }
        else if (shown.isEmpty()) item(key = "empty") {
            EmptyNote(icon = Icons.Rounded.EventBusy, title = "Gerade nichts angekündigt", text = "Neue Folgen deiner Serien und angefragte Titel mit Termin erscheinen hier.")
        }
        days.forEach { (d, list) ->
            item(key = "d$d") {
                RsText(dayLabel(d, today), Rs.type.sectionTitle.copy(fontSize = 19.sp), if (d == today) c.accentText else c.text, Modifier.padding(start = 15.dp, end = 15.dp, top = 22.dp, bottom = 6.dp))
            }
            items(list, key = { it.id }) { e ->
                Row(Modifier.fillMaxWidth().rsPressable { onEntry(e) }.padding(horizontal = 15.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(118.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface)) {
                        RsImage(e.imageUrl, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        RsText(e.title, Rs.type.button.copy(fontSize = 15.5.sp), c.text, maxLines = 2)
                        if (e.sub.isNotBlank()) RsText(e.sub, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2)
                        if (e.kind != Kind.EPISODE && e.status.isNotEmpty()) StatusPill(e.status, Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}

