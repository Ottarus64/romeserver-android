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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.togetherWith
import androidx.compose.ui.text.font.FontWeight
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
import at.romeserver.nativ.design.wheel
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

/** Ansichten des Kalenders: das Wichtige nach Tagen – oder alles, was ins Kino bzw. als neue Serie kommt, als Poster */
internal val CAL_VIEWS = listOf("" to "Alles", "meine" to "Deine Serien", "kino" to "Kino", "neu" to "Neue Serien")

internal fun calView(l: List<CalEntry>, f: String): List<CalEntry> = when (f) {
    // was einen selbst betrifft, dazu nur die größten Neuerscheinungen – sonst ginge die nächste Folge zwischen Kinostarts unter
    "" -> l.filter { it.item == null || it.top || it.status.isNotEmpty() }
    "meine" -> l.filter { it.kind == Kind.EPISODE || (it.art == "serie" && it.status.isNotEmpty()) }
    "kino" -> l.filter { it.kind != Kind.EPISODE && it.art == "film" }
    else -> l.filter { it.kind != Kind.EPISODE && it.art == "serie" }
}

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
                item = r.tmdb?.let { at.romeserver.nativ.data.SeerrItem(r.art, it, r.titel, r.jahr, r.poster, r.hinter, r.status) },
            )
        }
    }
    // Neuerscheinungen der nächsten Monate (Kinostarts, neue Serien) – lassen sich gleich vormerken; viele Seiten, weil danach streng gesiebt wird
    val rel = async {
        if (graph.rs.me.value?.dienste?.seerr == false) emptyList()
        else ((1..8).map { "kino&seite=$it" to "film" } + (1..5).map { "tvbald&seite=$it" to "serie" }).map { (k, art) ->
            async { runCatching { graph.rs.kept<at.romeserver.nativ.data.SeerrList>("/seerr/entdecken?liste=$k", 12 * 3600_000L) }.getOrNull()?.ergebnisse.orEmpty().map { it.copy(art = art) } }
        }.flatMap { it.await() }
    }
    val today = LocalDate.now()
    val requested = req.await()
    val have = requested.mapNotNull { it.tmdb?.let { t -> it.art + t } }.toSet()
    val releases = relevantReleases(rel.await(), ForYou.cached(graph)?.items.orEmpty())
        .mapNotNull { x -> releaseEntry(x, today, have) }.let { l ->
            // die größten des Jahres stehen auch unter „Alles“ – hier zählt nur, wie gefragt sie sind, nicht der Geschmack
            val big = listOf("film" to 24, "serie" to 12).flatMap { (a, n) -> l.filter { it.art == a }.sortedByDescending { it.item?.beliebt ?: 0.0 }.take(n) }.map { it.id }.toSet()
            l.map { if (it.id in big) it.copy(top = true) else it }
        }
    (eps.await() + requested + releases).filter { !it.date.isBefore(today) }.sortedWith(compareBy({ it.date }, { it.title })).also { upcomingCache = it }
}

/**
 * Welche Neuerscheinungen in den Kalender gehören, die gefragtesten zuerst: nichts Fernes (Anime, Fernost, Russland …) und
 * nichts mit fremder Schrift im Titel, keine Reality-, Talk-, Nachrichten-, Seifen- oder Kindersendungen, keine Konzerte,
 * nichts, was kaum jemand beachtet. Der eigene Geschmack (Genres aus „Für dich“) schiebt nur ein wenig.
 */
internal fun relevantReleases(all: List<at.romeserver.nativ.data.SeerrItem>, mine: List<at.romeserver.nativ.data.SeerrItem>): List<at.romeserver.nativ.data.SeerrItem> {
    val gw = HashMap<Int, Int>().apply { mine.forEach { x -> x.genres.take(3).forEach { merge(it, 1, Int::plus) } } }
    val gmax = (gw.values.maxOrNull() ?: 1).toDouble()
    val pool = all.distinctBy { it.art + it.tmdb }.filter { x ->
        !ForYou.farAway(x) && !ForYou.strange(x.titel) && !ForYou.isAnime(x) && x.genres.none { it in ForYou.JUNK || it == 10402 } && x.beliebt >= 2.0 && x.poster != null
    }
    val pmax = pool.maxOfOrNull { it.beliebt }?.takeIf { it > 0 } ?: 1.0
    fun score(x: at.romeserver.nativ.data.SeerrItem): Double {
        val pop = kotlin.math.ln(1 + x.beliebt) / kotlin.math.ln(1 + pmax)
        val taste = if (gw.isEmpty()) 0.0 else x.genres.take(3).maxOfOrNull { (gw[it] ?: 0) / gmax } ?: 0.0
        return 0.8 * pop + 0.2 * taste
    }
    return listOf("film" to 80, "serie" to 40).flatMap { (a, n) -> pool.filter { it.art == a }.sortedByDescending(::score).take(n) }
}

/** Neuerscheinung als Kalendereintrag: nur mit Termin im nächsten Jahr, nicht schon da oder angefragt */
fun releaseEntry(x: at.romeserver.nativ.data.SeerrItem, today: LocalDate, have: Set<String>): CalEntry? {
    val d = x.datum?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    if (d.isBefore(today) || d.isAfter(today.plusMonths(12)) || x.jf != null || (x.art + x.tmdb) in have || x.poster == null) return null
    return CalEntry(
        id = "nr${x.art}${x.tmdb}", kind = Kind.OTHER, title = x.titel, sub = if (x.art == "serie") "Serienstart" else "Kinostart",
        imageUrl = x.hinter ?: x.poster, date = d, tmdb = x.tmdb, art = x.art, poster = x.poster, status = x.status, item = x,
    )
}

@Composable
fun CalendarRoute(graph: AppGraph, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit, back: () -> Unit) {
    val vm: CalendarViewModel = viewModel(factory = viewModelFactory { initializer { CalendarViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    CalendarContent(st, onFilter = vm::filter, back = back, onItem = { openSeerr(it.ref()) }, onEntry = { e ->
        if (e.kind == Kind.EPISODE) open(Route.Episode(e.id, e.sub, e.imageUrl, seriesHint = e.seriesId))
        else e.tmdb?.let { openSeerr(SeerrRef(e.art ?: "film", it, e.title, e.poster, e.imageUrl, e.status)) }
    })
}

private val DAY = DateTimeFormatter.ofPattern("EEEE, d. MMMM", java.util.Locale.GERMAN)
private val MONTH_ONLY = DateTimeFormatter.ofPattern("LLLL", java.util.Locale.GERMAN)
private val SHORT = DateTimeFormatter.ofPattern("EEE, d. MMM", java.util.Locale.GERMAN)
private val MONTH = DateTimeFormatter.ofPattern("LLLL yyyy", java.util.Locale.GERMAN)

/** Monat zum Aufklappen: Tage mit Terminen tragen einen Punkt, immer sechs Zeilen, damit beim Blättern nichts springt */
@Composable
fun MonthGrid(month: java.time.YearMonth, marked: Set<LocalDate>, today: LocalDate, modifier: Modifier = Modifier, onDay: (LocalDate) -> Unit = {}) {
    val c = Rs.colors
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).padding(horizontal = 10.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            WEEK.forEach { RsText(it, Rs.type.cardSub.copy(fontSize = 12.sp), c.textDim, Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        val lead = month.atDay(1).dayOfWeek.value - 1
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
                                Modifier.size(36.dp).clip(CircleShape).then(if (isToday) Modifier.background(c.accentFill) else Modifier).then(if (has) Modifier.rsPressable { onDay(d) } else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                RsText(
                                    "$n", Rs.type.body.copy(fontSize = 15.sp, fontWeight = if (has || isToday) FontWeight.SemiBold else FontWeight.Normal),
                                    when { isToday -> c.onAccent; has -> c.text; d.isBefore(today) -> c.textDim.copy(alpha = 0.4f); else -> c.textDim },
                                )
                                if (has) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(5.dp).clip(CircleShape).background(if (isToday) c.onAccent else c.accentFill))
                            }
                        }
                    }
                }
            }
        }
    }
}

private val WEEK = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

/** die nächsten Tage nebeneinander, ab heute zum Weiterwischen; Tage mit Terminen tragen einen Punkt und springen dorthin */
@Composable
private fun DayStrip(state: androidx.compose.foundation.lazy.LazyListState, days: Int, marked: Set<LocalDate>, today: LocalDate, side: androidx.compose.ui.unit.Dp, onDay: (LocalDate) -> Unit) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    val gap = if (wide) 10.dp else 7.dp
    at.romeserver.nativ.design.HoverRow(state) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val inner = maxWidth - side * 2
            // am Handy genau eine Woche, am Rechner so viele Tage, wie bequem nebeneinander passen
            val w = at.romeserver.nativ.design.colDp(inner, gap, if (wide) ((inner + gap) / (68.dp + gap)).toInt().coerceAtLeast(7) else 7)
            androidx.compose.foundation.lazy.LazyRow(state = state, contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(gap)) {
                items(days, key = { it }) { i ->
                    val d = today.plusDays(i.toLong())
                    val on = i == 0
                    val has = d in marked
                    Column(
                        Modifier.width(w).clip(RoundedCornerShape(16.dp)).background(if (on) c.accentFill else c.surface).then(if (has) Modifier.rsPressable { onDay(d) } else Modifier).padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RsText(WEEK[d.dayOfWeek.value - 1], Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), if (on) c.onAccent.copy(alpha = 0.85f) else c.textDim)
                        RsText("${d.dayOfMonth}", Rs.type.body.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold), if (on) c.onAccent else if (has) c.text else c.textDim)
                        Box(Modifier.padding(top = 4.dp).size(5.dp).clip(CircleShape).background(if (!has) androidx.compose.ui.graphics.Color.Transparent else if (on) c.onAccent else c.accentFill))
                    }
                }
            }
        }
    }
}

/**
 * Tage auf Zeilen verteilt (Rechner): kleine Tage teilen sich eine Zeile, damit rechts nichts leer bleibt; ein Tag, der
 * nicht mehr passt, beginnt eine neue, und einer mit mehr Terminen als Spalten läuft über mehrere.
 */
internal fun calRows(days: Map<LocalDate, List<CalEntry>>, cols: Int): List<List<Pair<LocalDate, List<CalEntry>>>> {
    val out = ArrayList<ArrayList<Pair<LocalDate, List<CalEntry>>>>()
    var left = 0
    days.forEach { (d, l) ->
        l.chunked(cols).forEach { part ->
            if (part.size > left) { out.add(ArrayList()); left = cols }
            out.last().add(d to part); left -= part.size
        }
    }
    return out
}

fun dayLabel(d: LocalDate, today: LocalDate = LocalDate.now()): String = when (d) {
    today -> "Heute"
    today.plusDays(1) -> "Morgen"
    else -> d.format(DAY)
}

@Composable
fun CalendarContent(st: CalendarState, onFilter: (String) -> Unit, onEntry: (CalEntry) -> Unit, back: () -> Unit, today: LocalDate = LocalDate.now(), onItem: (at.romeserver.nativ.data.SeerrItem) -> Unit = {}, startMonth: Boolean = false) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val shown = remember(st.entries, st.filter) { calView(st.entries, st.filter) }
    val days = remember(shown) { shown.groupBy { it.date } }
    val wide = Rs.layout.wide
    val side = Rs.layout.pad
    val filters: @Composable (Modifier) -> Unit = { m ->
        Row(m.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CAL_VIEWS.forEach { (k, l) -> Chip(l, st.filter == k) { onFilter(k) } }
        }
    }
    if (st.filter == "kino" || st.filter == "neu") {
        ReleaseWall(shown, st.loading, today, filters, onItem, back)
        return
    }
    val cols = if (wide) at.romeserver.nativ.design.gridCols(Rs.layout.inner) else 1
    val rows = remember(days, cols, wide) { if (wide) calRows(days, cols) else emptyList() }
    // Platz jedes Tages in der Liste (Kopf = 0) – ein Tipp auf einen Tag springt dorthin
    val place = remember(days, rows) {
        if (wide) HashMap<LocalDate, Int>().apply { rows.forEachIndexed { i, r -> r.forEach { (d, _) -> putIfAbsent(d, i + 1) } } }
        else { var i = 1; days.mapValues { (_, l) -> i.also { i += 1 + l.size } } }
    }
    val list = at.romeserver.nativ.design.pageListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val jump: (LocalDate) -> Unit = { d -> place[d]?.let { i -> scope.launch { list.animateScrollToItem(i) } } }
    var month by remember { androidx.compose.runtime.mutableStateOf(java.time.YearMonth.from(today)) }
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(startMonth) }
    val strip = at.romeserver.nativ.design.rowListState()
    // bis zum letzten Termin, mindestens vier Wochen
    val span = remember(days) { ((days.keys.maxOrNull()?.toEpochDay() ?: 0L) - today.toEpochDay() + 1).toInt().coerceIn(28, 120) }
    val stripMonth by remember { androidx.compose.runtime.derivedStateOf { java.time.YearMonth.from(today.plusDays(strip.firstVisibleItemIndex.toLong())) } }

    LazyColumn(Modifier.fillMaxSize().wheel(list), state = list, contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 24.dp)) {
        item(key = "head") {
            Column {
                Column(Modifier.padding(horizontal = side)) { PageHead("Kalender", null, back); filters(Modifier.padding(top = 16.dp)) }
                Row(Modifier.fillMaxWidth().padding(start = side, end = side - 8.dp, top = 18.dp, bottom = 8.dp).height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                    val m = if (open) month else stripMonth
                    RsText(m.format(if (m.year == today.year) MONTH_ONLY else MONTH).replaceFirstChar { it.uppercase() }, Rs.type.groupTitle, c.text, Modifier.weight(1f))
                    if (open) {
                        val canPrev = month > java.time.YearMonth.from(today)
                        MonthArrow(true, canPrev) { month = month.minusMonths(1) }
                        MonthArrow(false, true) { month = month.plusMonths(1) }
                    }
                    RsText(if (open) "Zuklappen" else "Monat zeigen", Rs.type.button.copy(fontSize = 14.5.sp), c.accentText, Modifier.clip(RoundedCornerShape(10.dp)).rsPressable { if (!open) month = stripMonth; open = !open }.padding(horizontal = 8.dp, vertical = 7.dp))
                }
                androidx.compose.animation.AnimatedContent(open, label = "monat", transitionSpec = {
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200, delayMillis = 80)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(100)) using
                        androidx.compose.animation.SizeTransform(clip = true) { _, _ -> androidx.compose.animation.core.tween(260, easing = at.romeserver.nativ.design.RsMotion.standard) }
                }) { o ->
                    if (o) MonthGrid(month, days.keys, today, Modifier.padding(horizontal = side).then(if (wide) Modifier.widthIn(max = 520.dp) else Modifier), jump)
                    else DayStrip(strip, span, days.keys, today, side, jump)
                }
            }
        }
        if (st.loading && shown.isEmpty()) items(5, key = { "sk$it" }) { Box(Modifier.padding(horizontal = side, vertical = 8.dp).padding(top = if (it == 0) 16.dp else 0.dp).fillMaxWidth().height(76.dp).clip(RsShapes.card).background(c.surface)) }
        else if (shown.isEmpty()) item(key = "empty") { EmptyNote(icon = Icons.Rounded.EventBusy, title = "Gerade nichts angekündigt", text = "Keine Termine.") }
        if (wide) items(rows, key = { r -> r.first().second.first().id }) { r ->
            val gap = at.romeserver.nativ.design.gridGap(12.dp)
            val w = at.romeserver.nativ.design.colDp(Rs.layout.inner, gap, cols)
            Row(Modifier.padding(start = side, end = side, top = 28.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                r.forEach { (d, l) ->
                    Column {
                        // läuft ein Tag über mehrere Zeilen, steht er nur einmal da
                        RsText(if (place[d] == rows.indexOf(r) + 1) shortDay(d, today) else "", Rs.type.groupTitle, c.text, Modifier.padding(bottom = 11.dp), maxLines = 1)
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            l.forEach { e -> PosterMark(e.title, e.sub, e.poster ?: e.imageUrl, w, status = e.status, mark = null, dim = false) { onEntry(e) } }
                        }
                    }
                }
            }
        } else days.forEach { (d, l) ->
            item(key = "d$d") { RsText(dayLabel(d, today), Rs.type.groupTitle, c.text, Modifier.padding(start = side, end = side, top = 24.dp, bottom = 6.dp)) }
            items(l.size, key = { l[it].id }) { i -> if (i == 0 && d == today) TodayCard(l[i], side) { onEntry(l[i]) } else EntryRow(l[i], side) { onEntry(l[i]) } }
        }
    }
    at.romeserver.nativ.design.StatusFade()
}

@Composable
private fun MonthArrow(left: Boolean, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Box(Modifier.size(36.dp).clip(CircleShape).then(if (on) Modifier.rsPressable(onClick) else Modifier), contentAlignment = Alignment.Center) {
        androidx.compose.material.Icon(if (left) Icons.AutoMirrored.Rounded.KeyboardArrowLeft else Icons.AutoMirrored.Rounded.KeyboardArrowRight, if (left) "Voriger Monat" else "Nächster Monat", tint = if (on) c.accentText else c.textDim.copy(alpha = 0.35f))
    }
}

private fun shortDay(d: LocalDate, today: LocalDate): String = when (d) { today -> "Heute"; today.plusDays(1) -> "Morgen"; else -> d.format(SHORT) }

/** alles, was kommt, als Poster nach Monaten; unter jedem Titel der Tag */
@Composable
private fun ReleaseWall(l: List<CalEntry>, loading: Boolean, today: LocalDate, filters: @Composable (Modifier) -> Unit, onItem: (at.romeserver.nativ.data.SeerrItem) -> Unit, back: () -> Unit) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val side = at.romeserver.nativ.design.gridPad(15.dp)
    val full: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> androidx.compose.foundation.lazy.grid.GridItemSpan = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }
    val months = remember(l) { l.filter { it.item != null }.distinctBy { it.art + it.tmdb }.groupBy { java.time.YearMonth.from(it.date) }.toSortedMap() }
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(at.romeserver.nativ.design.gridCell(108.dp)), state = grid, modifier = Modifier.fillMaxSize().wheel(grid),
        contentPadding = PaddingValues(start = side, end = side, top = top + 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(12.dp)), verticalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(18.dp)),
    ) {
        item(key = "head", span = full) { Column { PageHead("Kalender", null, back); filters(Modifier.padding(top = 16.dp)) } }
        if (loading && l.isEmpty()) items(12, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(Rs.colors.surface)) }
        else if (l.isEmpty()) item(key = "empty", span = full) { EmptyNote(icon = Icons.Rounded.EventBusy, title = "Gerade nichts angekündigt", text = "Keine Termine.") }
        months.forEach { (m, xs) ->
            item(key = "m$m", span = full) { RsText(m.format(if (m.year == today.year) MONTH_ONLY else MONTH), Rs.type.groupTitle, Rs.colors.text, Modifier.padding(top = 10.dp)) }
            items(xs.size, key = { xs[it].id }) { i ->
                val e = xs[i]
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) { SeerrCard(e.item!!, maxWidth, note = when (e.date) { today -> "Heute"; today.plusDays(1) -> "Morgen"; else -> e.date.format(SHORT) }) { onItem(e.item) } }
            }
        }
    }
}

/** was heute kommt, groß mit Bild */
@Composable
private fun TodayCard(e: CalEntry, side: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val white = androidx.compose.ui.graphics.Color.White
    Box(Modifier.padding(horizontal = side, vertical = 6.dp).fillMaxWidth().aspectRatio(2f).clip(RoundedCornerShape(18.dp)).background(Rs.colors.surface).rsPressable(onClick)) {
        RsImage(e.imageUrl ?: e.poster, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.35f to androidx.compose.ui.graphics.Color.Transparent, 1f to androidx.compose.ui.graphics.Color(0xE60D0E10))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            RsText(e.title, Rs.type.groupTitle, white, maxLines = 1)
            if (e.sub.isNotBlank()) RsText(e.sub, Rs.type.body.copy(fontSize = 14.5.sp, lineHeight = 19.sp), white.copy(alpha = 0.8f), Modifier.padding(top = 1.dp), maxLines = 1)
        }
    }
}

/** ein Termin: Poster, Titel, was es ist */
@Composable
private fun EntryRow(e: CalEntry, side: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().rsPressable(onClick).padding(horizontal = side, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(52.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(9.dp)).background(c.surface)) { RsImage(e.poster ?: e.imageUrl, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            RsText(e.title, Rs.type.body.copy(fontSize = 16.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold), c.text, maxLines = 2)
            if (e.sub.isNotBlank()) RsText(e.sub, Rs.type.body.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 1.dp), maxLines = 2)
            // dass es „demnächst“ kommt, sagt schon der Kalender
            if (e.kind != Kind.EPISODE && e.status.isNotEmpty() && e.status != "demnaechst") StatusPill(e.status, Modifier.padding(top = 6.dp))
        }
    }
}
