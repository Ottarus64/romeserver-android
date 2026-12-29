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
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.PickPill
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import at.romeserver.nativ.design.rsPressable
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
 * kommt. Oben Bild, Lebensdaten und Biografie, dann „Bekannt für“ (Eigenes zuerst) und die ganze Filmografie: am Handy eine Liste nach
 * Jahrzehnten, am Rechner eine Posterwand. Was fehlt, trägt ein kleines Plus. Zuordnung über die TMDB-Nummer der Person (steht bei Jellyfin in den Metadaten).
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
    PersonContent(route.name, route.imageUrl, st, onCard = { open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) }, onSeerr = { open(it.ref().route()) }, onPlay = { open(Route.Player(it.id)) }, back = back)
}

@Composable
fun SeerrPersonRoute(graph: AppGraph, route: Route.SeerrPerson, open: (Route) -> Unit, back: () -> Unit) {
    val vm: PersonViewModel = viewModel(key = route.key, factory = viewModelFactory { initializer { PersonViewModel(graph, null, route.id, route.name) } })
    val st by vm.state.collectAsStateWithLifecycle()
    PersonContent(route.name, route.imageUrl, st, onCard = { open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) }, onSeerr = { open(it.ref().route()) }, onPlay = { open(Route.Player(it.id)) }, back = back)
}

@Composable
fun PersonContent(
    hintName: String, hintImage: String?, st: PersonState, onCard: (MediaCard) -> Unit, onSeerr: (SeerrItem) -> Unit = {}, onPlay: (MediaCard) -> Unit = {},
    /** null = Hauptaufgabe der Person */
    first: WorkFilter? = null, back: () -> Unit,
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val p = st.info
    val sp = st.seerr
    // Angaben: Bibliothek zuerst, sonst Seerr. Das Foto bleibt, das zuerst stand (meist das der angetippten Karte).
    val img = hintImage ?: p?.imageUrl ?: sp?.bild
    val bio = p?.overview ?: sp?.bio?.ifBlank { null }
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val wide = Rs.layout.wide
    val main = remember(st.works, sp?.bereich) { Works.main(st.works, sp?.bereich) }
    // solange nichts gewählt ist, gilt die Hauptaufgabe – auch wenn Seerr erst später antwortet
    var picked by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = FilterSaver) { androidx.compose.runtime.mutableStateOf(first) }
    val f = picked ?: WorkFilter(job = main)
    val works = remember(st.works, f) { Works.show(st.works, f) }
    val known = remember(st.works, main) { Works.known(st.works, main) }
    val pad = at.romeserver.nativ.design.gridPad(18.dp)
    LazyVerticalGrid(
        columns = if (wide) GridCells.Adaptive(at.romeserver.nativ.design.gridCell(108.dp)) else GridCells.Fixed(1), state = grid, modifier = Modifier.fillMaxSize().wheel(grid),
        contentPadding = PaddingValues(start = pad, end = pad, top = top + 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(12.dp)), verticalArrangement = Arrangement.spacedBy(if (wide) at.romeserver.nativ.design.gridGap(18.dp) else 0.dp),
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                HeaderCircle(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
                Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(if (wide) 190.dp else 108.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                        // Gesichter sitzen im Hochformat oben
                        if (img != null) RsImage(img, Modifier.fillMaxSize(), top = true) else Icon(Icons.Rounded.Person, null, tint = c.textDim, modifier = Modifier.size(48.dp))
                    }
                    Spacer(Modifier.width(if (wide) 36.dp else 18.dp))
                    Column(Modifier.weight(1f)) {
                        RsText(p?.name?.ifBlank { null } ?: sp?.name?.ifBlank { null } ?: hintName, Rs.type.pageTitle.copy(fontSize = if (wide) 40.sp else 27.sp, lineHeight = if (wide) 46.sp else 32.sp), c.text, maxLines = 3)
                        (main?.label ?: sp?.bereich?.let(::department))?.let { RsText(it, Rs.type.body.copy(fontWeight = FontWeight.SemiBold), c.accentText, Modifier.padding(top = 3.dp)) }
                        val born = p?.born ?: sp?.geboren?.let(::dayDe); val died = p?.died ?: sp?.gestorben?.let(::dayDe); val place = p?.place ?: sp?.ort
                        val life = listOfNotNull(if (born != null || place != null) listOfNotNull("geboren", born, place?.let { "in $it" }).joinToString(" ") else null, died?.let { "gestorben $it" }).joinToString(" · ")
                        if (life.isNotEmpty()) RsText(life, Rs.type.body.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 4.dp), maxLines = 3)
                        if (wide) bio?.let { ExpandableText(it, Modifier.padding(top = 14.dp).widthIn(max = 860.dp), lines = 3) }
                    }
                }
                if (!wide) bio?.let { ExpandableText(it, Modifier.padding(top = 18.dp), lines = 3) }
                if (known.isNotEmpty()) {
                    RsText("Bekannt für", Rs.type.sectionTitle, c.text, Modifier.padding(top = 28.dp, bottom = 13.dp))
                    Known(known, pad, onCard, onSeerr, onPlay)
                }
                if (st.works.isNotEmpty()) {
                    Row(Modifier.padding(top = 28.dp), verticalAlignment = Alignment.Bottom) {
                        RsText("Filmografie", Rs.type.sectionTitle, c.text)
                        RsText(if (works.size == 1) "1 Titel" else "${works.size} Titel", Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(start = 10.dp, bottom = 3.dp))
                    }
                    Filters(st.works, main, f) { picked = it }
                }
            }
        }
        if (st.loading) {
            if (wide) items(8, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
            else items(5, key = { "sk$it" }) { Box(Modifier.padding(top = 14.dp).width(58.dp).height(87.dp).clip(RoundedCornerShape(10.dp)).background(c.surface)) }
        } else if (wide) items(works, key = { it.key }) { w ->
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val sub = listOfNotNull(w.year?.toString() ?: if (w.card == null) "Angekündigt" else null, if (w.series && f.series == null) "Serie" else null, w.role?.let { "als $it" }).joinToString(" · ")
                WorkPoster(w, maxWidth, sub, null, onCard, onSeerr)
            }
        } else itemsIndexed(works, key = { _, w -> w.key }) { i, w ->
            Column {
                // nach Jahrzehnten; nach Bekanntheit geordnet ergäbe das keinen Sinn
                if (f.sort != WorkSort.BEKANNT && (i == 0 || Works.decade(works[i - 1]) != Works.decade(w)))
                    RsText(Works.decade(w), Rs.type.sectionTitle.copy(fontSize = 19.sp, lineHeight = 24.sp), c.text, Modifier.padding(top = if (i == 0) 16.dp else 24.dp, bottom = 6.dp))
                WorkRow(w, f, onCard, onSeerr, onPlay)
            }
        }
        if (!st.loading && works.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
            RsText(if (st.works.isEmpty()) "Zu dieser Person gibt es keine Titel." else "Nichts in dieser Auswahl.", Rs.type.body, c.textDim, Modifier.padding(top = 24.dp).height(40.dp))
        }
    }
    // unter der Uhrzeit: die Liste läuft weich aus statt durch sie hindurch
    if (top > 0.dp) Box(Modifier.fillMaxWidth().height(top + 14.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(0.55f to c.bg, 1f to c.bg.copy(alpha = 0f))))
}

/** Handy: Reihe zum Wischen bis an den Rand; am Rechner so viele, wie nebeneinander passen */
@Composable
private fun Known(l: List<Work>, pad: Dp, onCard: (MediaCard) -> Unit, onSeerr: (SeerrItem) -> Unit, onPlay: (MediaCard) -> Unit) {
    fun sub(w: Work) = w.year?.toString() ?: "Angekündigt"
    if (Rs.layout.wide) BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = at.romeserver.nativ.design.gridGap(12.dp)
        // dieselben Spalten wie die Wand darunter
        val n = ((maxWidth + gap) / (at.romeserver.nativ.design.gridCell(108.dp) + gap)).toInt().coerceAtLeast(3)
        // auf ganze Pixel abrunden, sonst bleibt für das letzte Poster zu wenig Platz
        val w = with(androidx.compose.ui.platform.LocalDensity.current) { ((constraints.maxWidth - gap.roundToPx() * (n - 1)) / n).toDp() }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) { l.take(n).forEach { WorkPoster(it, w, sub(it), onPlay, onCard, onSeerr) } }
    } else LazyRow(
        // über den Seitenrand hinaus, damit die Poster nicht mitten im Bild abgeschnitten werden
        Modifier.layout { m, k -> val e = pad.roundToPx(); val pl = m.measure(k.copy(minWidth = 0, maxWidth = k.maxWidth + 2 * e)); layout(k.maxWidth, pl.height) { pl.place(-e, 0) } },
        contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) { items(l, key = { it.key }) { WorkPoster(it, 136.dp, sub(it), onPlay, onCard, onSeerr) } }
}

/** Poster mit einem kleinen runden Zeichen: Abspielen (Bibliothek, nur wo [onPlay] da ist) oder Plus (fehlt noch) */
@Composable
private fun WorkPoster(w: Work, width: Dp, sub: String, onPlay: ((MediaCard) -> Unit)?, onCard: (MediaCard) -> Unit, onSeerr: (SeerrItem) -> Unit) {
    Box(Modifier.width(width)) {
        if (w.card != null) PosterCard(w.card.copy(subtitle = sub.ifEmpty { null }), width) { onCard(w.card) }
        else if (w.item != null) SeerrCard(w.item, width, note = sub) { onSeerr(w.item) }
        val play = onPlay != null && w.card != null
        if (play || w.card == null && w.item?.status.isNullOrEmpty()) Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f), contentAlignment = Alignment.BottomEnd) {
            Box(
                Modifier.padding(8.dp).size(34.dp).clip(CircleShape).background(Color(0xD9202125)).rsPressable { if (play) onPlay!!(w.card!!) else w.item?.let(onSeerr) },
                contentAlignment = Alignment.Center,
            ) { Icon(if (play) Icons.Rounded.PlayArrow else Icons.Rounded.Add, if (play) "Abspielen" else "Anfragen", tint = Color.White, modifier = Modifier.size(if (play) 21.dp else 19.dp)) }
        }
    }
}

/** Zeile der Filmografie: Poster, Titel, Jahr und Aufgabe; rechts abspielen oder anfragen */
@Composable
private fun WorkRow(w: Work, f: WorkFilter, onCard: (MediaCard) -> Unit, onSeerr: (SeerrItem) -> Unit, onPlay: (MediaCard) -> Unit) {
    val c = Rs.colors
    val pre = at.romeserver.nativ.design.LocalPrefetch.current
    val warm = at.romeserver.nativ.feature.requests.LocalSeerrWarm.current
    Row(
        Modifier.fillMaxWidth().rsPressable({ w.card?.let(pre) ?: w.item?.let { warm(it.art, it.tmdb, it.hinter, it.poster) } }) { w.card?.let(onCard) ?: w.item?.let(onSeerr) }.padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(58.dp).height(87.dp).clip(RoundedCornerShape(10.dp)).background(c.surface)) { RsImage(w.card?.imageUrl ?: w.item?.poster, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f).padding(horizontal = 15.dp)) {
            RsText(w.title, Rs.type.body.copy(fontSize = 16.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold), c.text, maxLines = 2)
            val sub = listOfNotNull(w.year?.toString(), if (w.series && f.series == null) "Serie" else null, w.note.ifEmpty { null }).joinToString(" · ")
            if (sub.isNotEmpty()) RsText(sub, Rs.type.body.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 1)
        }
        val status = w.item?.status.orEmpty()
        if (w.card != null) Round(Icons.Rounded.PlayArrow, "Abspielen", c.accentText, 24.dp) { onPlay(w.card) }
        else if (status.isNotEmpty()) at.romeserver.nativ.feature.requests.StatusPill(status)
        else Round(Icons.Rounded.Add, "Anfragen", c.text, 21.dp) { w.item?.let(onSeerr) }
    }
}

@Composable
private fun Round(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, size: Dp, onClick: () -> Unit) =
    Box(Modifier.size(42.dp).clip(CircleShape).background(Rs.colors.surface).rsPressable(onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = tint, modifier = Modifier.size(size)) }

private val FilterSaver = androidx.compose.runtime.saveable.listSaver<WorkFilter?, Any?>(
    { if (it == null) emptyList() else listOf(it.series, it.job?.name, it.mine, it.genre, it.sort.name) },
    { l -> if (l.isEmpty()) null else WorkFilter(l[0] as Boolean?, (l[1] as String?)?.let(Job::valueOf), l[2] as Boolean, l[3] as String?, WorkSort.valueOf(l[4] as String)) },
)

/** Aufgaben als Kapseln, die der Person zuerst; der Rest (Art, Bibliothek, Genre, Reihenfolge) klappt hinter einem Knopf auf */
@Composable
private fun Filters(all: List<Work>, main: Job?, f: WorkFilter, onFilter: (WorkFilter) -> Unit) {
    val c = Rs.colors
    val jobs = remember(all, main) { Works.jobs(all).sortedByDescending { it == main } }
    val genres = remember(all) { Works.genres(all) }
    val both = remember(all) { all.any { it.series } && all.any { !it.series } }
    val some = remember(all) { all.any { it.card != null } && all.any { it.card == null } }
    val active = f.series != null || f.mine || f.genre != null || f.sort != WorkSort.NEU
    var more by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    // in einer Zeile zum Wischen gibt es keine Breite, an der sich die Kapsel ausrichten könnte
    val cap = Modifier.widthIn(max = 260.dp)
    @Composable fun line(m: Modifier, content: @Composable () -> Unit) = Row(
        m.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) { content() }
    Column(Modifier.padding(top = 13.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            line(Modifier.weight(1f, fill = !Rs.layout.wide)) {
                jobs.forEach { j -> Chip(j.label, f.job == j) { onFilter(f.copy(job = j)) } }
                if (jobs.isNotEmpty()) Chip("Alles", f.job == null) { onFilter(f.copy(job = null)) }
            }
            val on = more || active
            Box(
                Modifier.padding(start = 10.dp).size(38.dp).clip(CircleShape).background(if (on) c.accent.copy(alpha = 0.17f) else c.surface).rsPressable { more = !more }, contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Tune, "Filter", tint = if (on) c.accentText else c.text, modifier = Modifier.size(20.dp)) }
        }
        androidx.compose.animation.AnimatedVisibility(more) {
            line(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                if (both) PickPill(when (f.series) { null -> "Filme & Serien"; true -> "Serien"; false -> "Filme" }, f.series != null, listOf("" to "Filme & Serien", "f" to "Filme", "s" to "Serien"), when (f.series) { null -> ""; true -> "s"; false -> "f" }, cap) {
                    onFilter(f.copy(series = when (it) { "f" -> false; "s" -> true; else -> null }))
                }
                if (some) Chip("In der Bibliothek", f.mine) { onFilter(f.copy(mine = !f.mine)) }
                PickPill(f.sort.label, f.sort != WorkSort.NEU, WorkSort.entries.map { it.name to it.label }, f.sort.name, cap) { onFilter(f.copy(sort = WorkSort.valueOf(it))) }
                if (genres.size > 1) PickPill(f.genre ?: "Genre", f.genre != null, listOf("" to "Alle Genres") + genres.map { it to it }, f.genre.orEmpty(), cap) { onFilter(f.copy(genre = it.ifEmpty { null })) }
            }
        }
    }
}

private fun department(d: String) = when (d) {
    "Acting" -> "Schauspiel"; "Directing" -> "Regie"; "Writing" -> "Drehbuch"; "Production" -> "Produktion"; "Sound" -> "Musik"
    "Camera" -> "Kamera"; "Editing" -> "Schnitt"; "Art" -> "Ausstattung"; "Creator" -> "Idee"; else -> d
}

private fun dayDe(iso: String) = at.romeserver.nativ.feature.requests.dayDe(iso)
