package at.romeserver.nativ.feature.person

import at.romeserver.nativ.design.wheel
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.PickPill
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.data.PersonInfo
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrPersonInfo
import at.romeserver.nativ.feature.requests.SeerrCard
import at.romeserver.nativ.feature.requests.SeerrRef
import at.romeserver.nativ.feature.requests.ref
import at.romeserver.nativ.feature.requests.route
import androidx.compose.ui.text.font.FontWeight
import at.romeserver.nativ.design.ExpandableText
import at.romeserver.nativ.design.HeaderCircle
import at.romeserver.nativ.design.PosterCard
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/*
 * Eine Personenseite für alle (wie in der bisherigen App): egal ob man aus der Bibliothek (Besetzung, Suche) oder aus Seerr
 * kommt. Oben Bild, Lebensdaten und Biografie, darunter die Filmografie als Zeitstrahl: alle Filme und Serien nach Jahren, was in
 * der Bibliothek fehlt, blasser (zum Anfragen). Zuordnung über die TMDB-Nummer der Person (steht bei Jellyfin in den Metadaten).
 * Name und Bild der Karte stehen sofort da, der Rest kommt dazu.
 */

@Immutable
data class PersonState(
    val info: PersonInfo? = null,
    val loading: Boolean = true,
    val seerr: SeerrPersonInfo? = null,
    /** Filmografie: Bibliothek und Seerr zusammen (siehe [Works]) */
    val works: List<Work> = emptyList(),
)

class PersonViewModel(private val graph: AppGraph, private val jfId: String?, private val tmdb0: Int?, private val name: String) : ViewModel() {
    private val _state = MutableStateFlow(PersonState())
    val state: StateFlow<PersonState> = _state

    init {
        viewModelScope.launch {
            val s = graph.sessions.session.value ?: return@launch
            val on = graph.rs.me.value?.dienste?.seerr != false
            fun path(tmdb: Int) = "/seerr/person/$tmdb"
            // Seerr und Bibliothek zugleich fragen (sonst kamen Kopf und Reihen nacheinander)
            val early = if (on && tmdb0 != null) async { runCatching { graph.rs.get<SeerrPersonInfo>(path(tmdb0)) }.getOrNull() } else null
            val id = jfId ?: tmdb0?.let { runCatching { graph.repo.findPerson(s, name, it) }.getOrNull() }
            val info = id?.let { runCatching { graph.repo.person(s, it) }.getOrNull() }
            val tmdb = tmdb0 ?: info?.tmdb
            fun show(p: SeerrPersonInfo?) {
                _state.value = _state.value.copy(info = info, loading = false, seerr = p, works = Works.merge(info, p))
            }
            if (!on || tmdb == null) { show(null); return@launch }
            val known = graph.rs.peek<SeerrPersonInfo>(path(tmdb))?.first
            if (known != null) show(known)
            val ask = early ?: async { runCatching { graph.rs.get<SeerrPersonInfo>(path(tmdb)) }.getOrNull() }
            // alles auf einmal zeigen; antwortet Seerr zäh, nach einer Sekunde die Bibliothek allein
            val got = withTimeoutOrNull(1_000) { ask.await() }
            if (got != null) show(got) else { if (known == null) show(null); ask.await()?.let(::show) }
        }
    }
}

@Composable
fun PersonRoute(graph: AppGraph, route: Route.Person, open: (Route) -> Unit, back: () -> Unit) {
    val vm: PersonViewModel = viewModel(key = "pe:${route.id}", factory = viewModelFactory { initializer { PersonViewModel(graph, route.id, null, route.name) } })
    val st by vm.state.collectAsStateWithLifecycle()
    PersonContent(route.name, route.imageUrl, st, onCard = { open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) }, onSeerr = { open(it.ref().route()) }, back = back)
}

@Composable
fun SeerrPersonRoute(graph: AppGraph, route: Route.SeerrPerson, open: (Route) -> Unit, back: () -> Unit) {
    val vm: PersonViewModel = viewModel(key = route.key, factory = viewModelFactory { initializer { PersonViewModel(graph, null, route.id, route.name) } })
    val st by vm.state.collectAsStateWithLifecycle()
    PersonContent(route.name, route.imageUrl, st, onCard = { open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) }, onSeerr = { open(it.ref().route()) }, back = back)
}

@Composable
fun PersonContent(hintName: String, hintImage: String?, st: PersonState, onCard: (MediaCard) -> Unit, onSeerr: (SeerrItem) -> Unit = {}, first: WorkFilter = WorkFilter(), back: () -> Unit) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val p = st.info
    val sp = st.seerr
    // Angaben: Bibliothek zuerst, sonst Seerr. Das Foto bleibt, das zuerst stand (meist das der angetippten Karte).
    val img = hintImage ?: p?.imageUrl ?: sp?.bild
    val bio = p?.overview ?: sp?.bio?.ifBlank { null }
    val born = p?.born ?: sp?.geboren?.let(::dayDe)
    val died = p?.died ?: sp?.gestorben?.let(::dayDe)
    val place = p?.place ?: sp?.ort
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val wide = Rs.layout.wide
    var f by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = FilterSaver) { androidx.compose.runtime.mutableStateOf(first) }
    val works = remember(st.works, f) { Works.show(st.works, f) }
    val gap = at.romeserver.nativ.design.gridGap(12.dp)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(at.romeserver.nativ.design.gridCell(108.dp)), state = grid, modifier = Modifier.fillMaxSize().wheel(grid),
        contentPadding = PaddingValues(start = at.romeserver.nativ.design.gridPad(15.dp), end = at.romeserver.nativ.design.gridPad(15.dp), top = top + 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(12.dp)), verticalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(18.dp)),
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                HeaderCircle(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
                Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(if (wide) 220.dp else 112.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(c.surface2), contentAlignment = Alignment.Center) {
                        if (img != null) RsImage(img, Modifier.fillMaxSize()) else Icon(Icons.Rounded.Person, null, tint = c.textDim, modifier = Modifier.size(48.dp))
                    }
                    Spacer(Modifier.width(if (wide) 34.dp else 18.dp))
                    Column(Modifier.weight(1f)) {
                        RsText(p?.name?.ifBlank { null } ?: sp?.name?.ifBlank { null } ?: hintName, Rs.type.pageTitle.copy(fontSize = if (wide) 38.sp else 26.sp, lineHeight = if (wide) 44.sp else 31.sp), c.text, maxLines = 3)
                        sp?.bereich?.let { RsText(department(it), Rs.type.body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), c.accentText, Modifier.padding(top = 4.dp)) }
                        val life = listOfNotNull(born?.let { "* $it" }, died?.let { "† $it" }).joinToString("   ")
                        if (life.isNotEmpty()) RsText(life, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 6.dp), maxLines = 2)
                        place?.let { RsText(it, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2) }
                        if (wide) bio?.let { ExpandableText(it, Modifier.padding(top = 18.dp).widthIn(max = 860.dp), lines = 6) }
                    }
                }
                if (!wide) bio?.let { ExpandableText(it, Modifier.padding(top = 18.dp), lines = 5) }
                if (st.works.isNotEmpty()) {
                    RsText("Filmografie", Rs.type.sectionTitle, c.text, Modifier.padding(top = 26.dp))
                    val mine = works.count { it.card != null }
                    RsText((if (works.size == 1) "1 Titel" else "${works.size} Titel") + if (mine > 0) " · $mine in der Bibliothek" else "", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 2.dp))
                    Filters(st.works, f) { f = it }
                }
            }
        }
        if (st.loading) items(6, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
        else itemsIndexed(works, key = { _, w -> w.key }) { i, w ->
            // Zeitstrahl: ein Punkt mit der Jahreszahl, wo ein Jahr beginnt; die Linie läuft über die Karten weiter
            val head = i == 0 || works[i - 1].year != w.year
            Column(Modifier.fillMaxWidth()) {
                YearLine(if (head) w.year?.toString() ?: if (w.card != null) "Ohne Jahr" else "Angekündigt" else null, gap)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val sub = listOfNotNull(if (w.series && f.series == null) "Serie" else null, w.note.ifEmpty { null }).joinToString(" · ")
                    if (w.card != null) PosterCard(w.card.copy(subtitle = sub.ifEmpty { null }), maxWidth) { onCard(w.card) }
                    // nicht in der Bibliothek: blasser; schon Angefragtes trägt seine Marke
                    else if (w.item != null) SeerrCard(w.item, maxWidth, note = sub, modifier = Modifier.graphicsLayer { alpha = 0.6f }) { onSeerr(w.item) }
                }
            }
        }
        if (!st.loading && works.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
            RsText(if (st.works.isEmpty()) "Zu dieser Person gibt es keine Titel." else "Nichts in dieser Auswahl.", Rs.type.body, c.textDim, Modifier.padding(top = 24.dp).height(40.dp))
        }
    }
}

private val FilterSaver = androidx.compose.runtime.saveable.listSaver<WorkFilter, Any?>(
    { listOf(it.series, it.job?.name, it.mine, it.genre, it.sort.name) },
    { l -> WorkFilter(l[0] as Boolean?, (l[1] as String?)?.let(Job::valueOf), l[2] as Boolean, l[3] as String?, WorkSort.valueOf(l[4] as String)) },
)

/** Stück des Zeitstrahls über einer Karte: mit [year] Punkt und Jahr, sonst nur die Linie; [gap]: bis zur nächsten Karte */
@Composable
private fun YearLine(year: String?, gap: androidx.compose.ui.unit.Dp) {
    val c = Rs.colors
    val line = Color.White.copy(alpha = 0.13f)
    Row(Modifier.fillMaxWidth().height(28.dp).padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (year != null) {
            Box(Modifier.size(9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.accent))
            RsText(year, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold), c.text, Modifier.padding(start = 7.dp, end = 9.dp))
        }
        Box(Modifier.weight(1f).height(1.5.dp).drawBehind { drawRect(line, size = size.copy(width = size.width + gap.toPx())) })
    }
}

/** Handy: zwei Zeilen zum Wischen (Aufgaben, darunter der Rest); am Rechner passt alles in eine */
@Composable
private fun Filters(all: List<Work>, f: WorkFilter, onFilter: (WorkFilter) -> Unit) {
    val jobs = remember(all) { Works.jobs(all) }
    val genres = remember(all) { Works.genres(all) }
    val both = remember(all) { all.any { it.series } && all.any { !it.series } }
    val some = remember(all) { all.any { it.card != null } && all.any { it.card == null } }
    // in einer Zeile zum Wischen gibt es keine Breite, an der sich die Kapsel ausrichten könnte
    val cap = Modifier.widthIn(max = 260.dp)
    val tasks: @Composable () -> Unit = {
        if (jobs.isNotEmpty()) Chip("Alles", f.job == null) { onFilter(f.copy(job = null)) }
        jobs.forEach { j -> Chip(j.label, f.job == j) { onFilter(f.copy(job = if (f.job == j) null else j)) } }
    }
    val rest: @Composable () -> Unit = {
        if (both) PickPill(when (f.series) { null -> "Filme & Serien"; true -> "Serien"; false -> "Filme" }, f.series != null, listOf("" to "Filme & Serien", "f" to "Filme", "s" to "Serien"), when (f.series) { null -> ""; true -> "s"; false -> "f" }, cap) {
            onFilter(f.copy(series = when (it) { "f" -> false; "s" -> true; else -> null }))
        }
        if (some) Chip("In der Bibliothek", f.mine) { onFilter(f.copy(mine = !f.mine)) }
        PickPill(f.sort.label, f.sort != WorkSort.NEU, WorkSort.entries.map { it.name to it.label }, f.sort.name, cap) { onFilter(f.copy(sort = WorkSort.valueOf(it))) }
        if (genres.size > 1) PickPill(f.genre ?: "Genre", f.genre != null, listOf("" to "Alle Genres") + genres.map { it to it }, f.genre.orEmpty(), cap) { onFilter(f.copy(genre = it.ifEmpty { null })) }
    }
    @Composable fun line(content: @Composable () -> Unit) = Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) { content() }
    Column(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (Rs.layout.wide) line { tasks(); if (jobs.isNotEmpty()) Spacer(Modifier.width(14.dp)); rest() }
        else { if (jobs.isNotEmpty()) line(tasks); line(rest) }
    }
}

private fun department(d: String) = when (d) {
    "Acting" -> "Schauspiel"; "Directing" -> "Regie"; "Writing" -> "Drehbuch"; "Production" -> "Produktion"; "Sound" -> "Musik"
    "Camera" -> "Kamera"; "Editing" -> "Schnitt"; "Art" -> "Ausstattung"; "Creator" -> "Idee"; else -> d
}

private fun dayDe(iso: String) = at.romeserver.nativ.feature.requests.dayDe(iso)
