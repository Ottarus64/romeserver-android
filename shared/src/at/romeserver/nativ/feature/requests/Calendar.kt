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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.foundation.layout.size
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
        upcomingCache?.let { _state.value = CalendarState(it, loading = false) }
        viewModelScope.launch {
            val all = upcomingEntries(graph) ?: run { _state.value = _state.value.copy(loading = false); return@launch }
            _state.value = CalendarState(all, loading = false, filter = _state.value.filter)
        }
    }

    fun filter(f: String) { _state.value = _state.value.copy(filter = f) }
}

/** zuletzt geladen – Kalender und „Demnächst“ erscheinen beim nächsten Öffnen sofort */
@Volatile var upcomingCache: List<CalEntry>? = null

/**
 * Was demnächst kommt: neue Folgen der Serien in der Bibliothek (Jellyfin) und angefragte Titel mit Termin (Seerr),
 * nach Datum. Gemeinsam für den Kalender und die Reihe „Demnächst“ auf der Anfragen-Seite. null = keine Sitzung.
 */
suspend fun upcomingEntries(graph: AppGraph): List<CalEntry>? = kotlinx.coroutines.coroutineScope {
    val s = graph.sessions.session.value ?: return@coroutineScope null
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
    // Neuerscheinungen der nächsten Monate (Kinostarts, neue Serien) – lassen sich gleich vormerken
    val rel = async {
        if (graph.rs.me.value?.dienste?.seerr == false) emptyList()
        else listOf("kino", "kino&seite=2", "tvbald", "tvbald&seite=2").map { k ->
            async { runCatching { graph.rs.get<at.romeserver.nativ.data.SeerrList>("/seerr/entdecken?liste=$k") }.getOrNull()?.ergebnisse.orEmpty() }
        }.flatMap { it.await() }
    }
    val today = LocalDate.now()
    val requested = req.await()
    val have = requested.mapNotNull { it.tmdb?.let { t -> it.art + t } }.toSet()
    val releases = relevantReleases(rel.await(), ForYou.cached(graph)?.items.orEmpty())
        .mapNotNull { x -> releaseEntry(x, today, have) }
    (eps.await() + requested + releases).filter { !it.date.isBefore(today) }.sortedWith(compareBy({ it.date }, { it.title })).also { upcomingCache = it }
}

/**
 * Welche Neuerscheinungen in den Kalender gehören: nichts Fernes (Anime, Fernost, Russland …), keine Reality-, Talk-,
 * Nachrichten-, Seifen- oder Kindersendungen, nichts, was kaum jemand beachtet. Der Rest wird nach Bekanntheit und
 * Geschmack (Genres aus „Für dich“) gewertet; es bleiben höchstens 14 Filme und 10 Serien.
 */
internal fun relevantReleases(all: List<at.romeserver.nativ.data.SeerrItem>, mine: List<at.romeserver.nativ.data.SeerrItem>): List<at.romeserver.nativ.data.SeerrItem> {
    val skip = setOf(10762, 10763, 10764, 10766, 10767)
    val gw = HashMap<Int, Int>().apply { mine.forEach { x -> x.genres.take(3).forEach { merge(it, 1, Int::plus) } } }
    val gmax = (gw.values.maxOrNull() ?: 1).toDouble()
    val pool = all.distinctBy { it.art + it.tmdb }.filter { x ->
        !ForYou.farAway(x) && !ForYou.isAnime(x) && x.genres.none { it in skip } && x.beliebt >= (if (x.art == "serie") 8.0 else 5.0) && x.hinter != null
    }
    val pmax = pool.maxOfOrNull { it.beliebt }?.takeIf { it > 0 } ?: 1.0
    fun score(x: at.romeserver.nativ.data.SeerrItem): Double {
        val pop = kotlin.math.ln(1 + x.beliebt) / kotlin.math.ln(1 + pmax)
        val taste = if (gw.isEmpty()) 0.0 else x.genres.take(3).maxOfOrNull { (gw[it] ?: 0) / gmax } ?: 0.0
        return 0.6 * pop + 0.4 * taste
    }
    val films = pool.filter { it.art == "film" }.sortedByDescending(::score).take(14)
    val shows = pool.filter { it.art == "serie" }.sortedByDescending(::score).take(10)
    return films + shows
}

/** Neuerscheinung als Kalendereintrag: nur mit Termin in den nächsten vier Monaten, nicht schon da oder angefragt */
fun releaseEntry(x: at.romeserver.nativ.data.SeerrItem, today: LocalDate, have: Set<String>): CalEntry? {
    val d = x.datum?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    if (d.isBefore(today) || d.isAfter(today.plusMonths(4)) || x.jf != null || (x.art + x.tmdb) in have || x.poster == null) return null
    return CalEntry(
        id = "nr${x.art}${x.tmdb}", kind = Kind.OTHER, title = x.titel, sub = if (x.art == "serie") "Serienstart" else "Kinostart",
        imageUrl = x.hinter ?: x.poster, date = d, tmdb = x.tmdb, art = x.art, poster = x.poster, status = x.status,
    )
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
private val MONTH = DateTimeFormatter.ofPattern("LLLL yyyy", java.util.Locale.GERMAN)

/**
 * Monatsansicht über der Liste: Tage mit Terminen tragen einen Punkt, heute ist umrandet. Immer sechs Zeilen hoch,
 * damit beim Blättern nichts springt; Tage ohne Termin sind ruhig und nicht antippbar.
 */
@Composable
fun MonthGrid(
    month: java.time.YearMonth, marked: Set<LocalDate>, today: LocalDate, modifier: Modifier = Modifier,
    canPrev: Boolean = true, onPrev: () -> Unit = {}, onNext: () -> Unit = {}, onDay: (LocalDate) -> Unit = {},
) {
    val c = Rs.colors
    Column(modifier.fillMaxWidth().clip(RsShapes.card).background(c.surface).padding(horizontal = 10.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RsText(month.format(MONTH).replaceFirstChar { it.uppercase() }, Rs.type.button.copy(fontSize = 17.sp), c.text, Modifier.weight(1f))
            Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).then(if (canPrev) Modifier.rsPressable(onPrev) else Modifier), contentAlignment = Alignment.Center) {
                androidx.compose.material.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Voriger Monat", tint = if (canPrev) c.accentText else c.textDim.copy(alpha = 0.35f))
            }
            Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).rsPressable(onNext), contentAlignment = Alignment.Center) {
                androidx.compose.material.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Nächster Monat", tint = c.accentText)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach {
                RsText(it, Rs.type.cardSub.copy(fontSize = 12.sp), c.textDim, Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        val first = month.atDay(1)
        val lead = first.dayOfWeek.value - 1
        for (row in 0 until 6) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                for (col in 0 until 7) {
                    val n = row * 7 + col - lead + 1
                    val d = if (n in 1..month.lengthOfMonth()) month.atDay(n) else null
                    val has = d != null && d in marked
                    Box(Modifier.weight(1f).height(38.dp), contentAlignment = Alignment.Center) {
                        if (d != null) {
                            val isToday = d == today
                            Box(
                                Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                    .then(if (isToday) Modifier.background(c.accent.copy(alpha = 0.22f)) else Modifier)
                                    .then(if (has) Modifier.rsPressable { onDay(d) } else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                RsText(
                                    "$n", Rs.type.body.copy(fontSize = 15.sp, fontWeight = if (has || isToday) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal),
                                    when { isToday -> c.accentText; has -> c.text; d.isBefore(today) -> c.textDim.copy(alpha = 0.4f); else -> c.textDim },
                                )
                                if (has) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(5.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.accentFill))
                            }
                        }
                    }
                }
            }
        }
    }
}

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
    // Platz jedes Tages in der Liste (Kopf = 0) – ein Tipp auf einen Tag im Monat springt dorthin
    val wide = Rs.layout.wide
    val full = at.romeserver.nativ.platform.screenDp().width - Rs.layout.rail
    val cols = if (wide && full > 1300.dp) 2 else 1
    val at = remember(days, cols) { var i = 1; days.mapValues { (_, l) -> i.also { i += 1 + (l.size + cols - 1) / cols } } }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var month by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(java.time.YearMonth.from(today)) }
    val filters: @Composable (Modifier) -> Unit = { m ->
        Row(m.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("" to "Alles", "serie" to "Serien", "film" to "Filme").forEach { (k, l) -> Chip(l, st.filter == k) { onFilter(k) } }
        }
    }
    val grid: @Composable (Modifier) -> Unit = { m ->
        MonthGrid(
            month, days.keys, today, m,
            canPrev = month > java.time.YearMonth.from(today),
            onPrev = { month = month.minusMonths(1) }, onNext = { month = month.plusMonths(1) },
            onDay = { d -> at[d]?.let { i -> scope.launch { list.animateScrollToItem(i) } } },
        )
    }
    fun androidx.compose.foundation.lazy.LazyListScope.entries() {
        if (st.loading) items(5, key = { "sk$it" }) { Box(Modifier.padding(horizontal = 15.dp, vertical = 8.dp).fillMaxWidth().height(76.dp).clip(RsShapes.card).background(c.surface)) }
        else if (shown.isEmpty()) item(key = "empty") {
            EmptyNote(icon = Icons.Rounded.EventBusy, title = "Gerade nichts angekündigt", text = "Keine Termine.")
        }
        days.forEach { (d, l) ->
            item(key = "d$d") {
                RsText(dayLabel(d, today), Rs.type.sectionTitle.copy(fontSize = 19.sp), if (d == today) c.accentText else c.text, Modifier.padding(start = 15.dp, end = 15.dp, top = 22.dp, bottom = 6.dp))
            }
            items(l.chunked(cols), key = { it.first().id }) { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { e -> Box(Modifier.weight(1f)) { EntryRow(e) { onEntry(e) } } }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    // breit: links der Monat (bleibt stehen), rechts die Termine zum Scrollen
    if (wide) {
        val pad = Rs.layout.pad
        Column(Modifier.fillMaxSize().padding(top = top + 16.dp)) {
            Box(Modifier.padding(horizontal = pad)) { PageHead("Kalender", "Neue Folgen, Angefragtes und Neuerscheinungen", back) }
            Row(Modifier.padding(top = 18.dp).fillMaxSize()) {
                Column(Modifier.padding(start = pad).width(if (full > 1300.dp) 480.dp else 380.dp)) {
                    filters(Modifier)
                    grid(Modifier.padding(top = 16.dp))
                }
                LazyColumn(Modifier.weight(1f).fillMaxSize(), state = list, contentPadding = PaddingValues(start = 25.dp, end = pad - 15.dp, bottom = bottom + 24.dp)) {
                    // Platzhalter statt des Kopfs, damit die Zählung der Tage dieselbe bleibt
                    item(key = "head") { Spacer(Modifier.height(1.dp)) }
                    entries()
                }
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 24.dp)) {
        item(key = "head") {
            Column(Modifier.padding(horizontal = 15.dp)) {
                PageHead("Kalender", "Neue Folgen, Angefragtes und Neuerscheinungen", back)
                filters(Modifier.padding(top = 16.dp, bottom = 6.dp))
                grid(Modifier.padding(top = 12.dp, bottom = 4.dp))
            }
        }
        entries()
    }
}

/** ein Termin: Bild, Titel, was es ist */
@Composable
private fun EntryRow(e: CalEntry, onClick: () -> Unit) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().rsPressable(onClick).padding(horizontal = 15.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(if (Rs.layout.wide) 168.dp else 118.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface)) {
            RsImage(e.imageUrl, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            RsText(e.title, Rs.type.button.copy(fontSize = 16.sp), c.text, maxLines = 2)
            if (e.sub.isNotBlank()) RsText(e.sub, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2)
            if (e.kind != Kind.EPISODE && e.status.isNotEmpty()) StatusPill(e.status, Modifier.padding(top = 6.dp))
        }
    }
}
