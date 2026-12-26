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
 * kommt. Oben Bild, Lebensdaten und Biografie, dann was es von ihr in der Bibliothek gibt, darunter die übrigen Filme und
 * Serien aus Seerr zum Anfragen. Zuordnung über die TMDB-Nummer der Person (steht bei Jellyfin in den Metadaten).
 * Name und Bild der Karte stehen sofort da, der Rest kommt dazu.
 */

@Immutable
data class PersonState(
    val info: PersonInfo? = null,
    val loading: Boolean = true,
    val seerr: SeerrPersonInfo? = null,
    /** Seerr-Titel, die es in der Bibliothek (noch) nicht gibt */
    val films: List<SeerrItem> = emptyList(),
    val series: List<SeerrItem> = emptyList(),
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
                val have = info?.ids.orEmpty()
                val rest = p?.rollen.orEmpty().filter { r -> r.poster != null && r.art + ":" + r.tmdb !in have && (r.jf == null || r.jf.replace("-", "") !in have) }.map { it.item() }
                _state.value = _state.value.copy(info = info, loading = false, seerr = p, films = rest.filter { it.art == "film" }, series = rest.filter { it.art == "serie" })
            }
            if (!on || tmdb == null) { show(null); return@launch }
            val known = graph.rs.peek<SeerrPersonInfo>(path(tmdb))?.first
            if (known != null) show(known)
            val ask = early ?: async { runCatching { graph.rs.get<SeerrPersonInfo>(path(tmdb)) }.getOrNull() }
            // alles auf einmal zeigen; antwortet Seerr zäh, nach einer guten halben Sekunde die Bibliothek allein
            val got = withTimeoutOrNull(600) { ask.await() }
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
fun PersonContent(hintName: String, hintImage: String?, st: PersonState, onCard: (MediaCard) -> Unit, onSeerr: (SeerrItem) -> Unit = {}, back: () -> Unit) {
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
    LazyVerticalGrid(
        columns = GridCells.Adaptive(at.romeserver.nativ.design.gridCell(108.dp)), state = grid, modifier = Modifier.fillMaxSize().wheel(grid),
        contentPadding = PaddingValues(start = at.romeserver.nativ.design.gridPad(15.dp), end = at.romeserver.nativ.design.gridPad(15.dp), top = top + 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(12.dp)), verticalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(18.dp)),
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                HeaderCircle(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
                Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(if (at.romeserver.nativ.design.Rs.layout.wide) 220.dp else 112.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(c.surface2), contentAlignment = Alignment.Center) {
                        if (img != null) RsImage(img, Modifier.fillMaxSize()) else Icon(Icons.Rounded.Person, null, tint = c.textDim, modifier = Modifier.size(48.dp))
                    }
                    Spacer(Modifier.width(if (Rs.layout.wide) 34.dp else 18.dp))
                    Column(Modifier.weight(1f)) {
                        RsText(p?.name?.ifBlank { null } ?: sp?.name?.ifBlank { null } ?: hintName, Rs.type.pageTitle.copy(fontSize = if (Rs.layout.wide) 38.sp else 26.sp, lineHeight = if (Rs.layout.wide) 44.sp else 31.sp), c.text, maxLines = 3)
                        sp?.bereich?.let { RsText(department(it), Rs.type.body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), c.accentText, Modifier.padding(top = 4.dp)) }
                        val life = listOfNotNull(born?.let { "* $it" }, died?.let { "† $it" }).joinToString("   ")
                        if (life.isNotEmpty()) RsText(life, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 6.dp), maxLines = 2)
                        place?.let { RsText(it, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2) }
                        if (Rs.layout.wide) bio?.let { ExpandableText(it, Modifier.padding(top = 18.dp).widthIn(max = 860.dp), lines = 6) }
                    }
                }
                if (!Rs.layout.wide) bio?.let { ExpandableText(it, Modifier.padding(top = 18.dp), lines = 5) }
                if (p != null && p.items.isNotEmpty()) Head("In der Bibliothek", if (p.items.size == 1) "1 Titel" else "${p.items.size} Titel")
            }
        }
        if (st.loading) items(6, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
        else items(p?.items.orEmpty().distinctBy { it.id }, key = { it.id }) { card -> BoxWithConstraints(Modifier.fillMaxWidth()) { PosterCard(card, maxWidth) { onCard(card) } } }
        // aus Seerr: was es von ihr sonst noch gibt – zum Anfragen
        listOf("Filme" to st.films, "Serien" to st.series).forEach { (t, l) ->
            if (l.isNotEmpty()) {
                item(key = "h$t", span = { GridItemSpan(maxLineSpan) }) { Head(t, "zum Anfragen") }
                items(l.distinctBy { it.art + it.tmdb }, key = { "s" + it.art + it.tmdb }) { x -> BoxWithConstraints(Modifier.fillMaxWidth()) { SeerrCard(x, maxWidth, showKind = false) { onSeerr(x) } } }
            }
        }
        if (!st.loading && p?.items.isNullOrEmpty() && st.films.isEmpty() && st.series.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
            RsText("In der Bibliothek gibt es nichts mit dieser Person.", Rs.type.body, c.textDim, Modifier.padding(top = 10.dp).height(40.dp))
        }
    }
}

@Composable
private fun Head(title: String, caption: String?) {
    val c = Rs.colors
    Column(Modifier.padding(top = 26.dp)) {
        RsText(title, Rs.type.sectionTitle, c.text)
        caption?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim) }
    }
}

private fun department(d: String) = when (d) {
    "Acting" -> "Schauspiel"; "Directing" -> "Regie"; "Writing" -> "Drehbuch"; "Production" -> "Produktion"; "Sound" -> "Musik"
    "Camera" -> "Kamera"; "Editing" -> "Schnitt"; "Art" -> "Ausstattung"; "Creator" -> "Idee"; else -> d
}

private fun dayDe(iso: String) = at.romeserver.nativ.feature.requests.dayDe(iso)
