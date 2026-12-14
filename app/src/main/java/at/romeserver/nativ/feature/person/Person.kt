package at.romeserver.nativ.feature.person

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
import kotlinx.coroutines.launch

/*
 * Person (aus Besetzung oder Suche): Bild, Lebensdaten, Biografie – darunter alles, was es von ihr in der Bibliothek gibt.
 * Name und Bild der Karte stehen sofort da, der Rest kommt dazu.
 */

@Immutable
data class PersonState(val info: PersonInfo? = null, val loading: Boolean = true)

class PersonViewModel(private val graph: AppGraph, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow(PersonState())
    val state: StateFlow<PersonState> = _state

    init {
        viewModelScope.launch {
            val s = graph.sessions.session.value ?: return@launch
            runCatching { graph.repo.person(s, id) }
                .onSuccess { _state.value = PersonState(it, false) }
                .onFailure { _state.value = PersonState(null, false) }
        }
    }
}

@Composable
fun PersonRoute(graph: AppGraph, route: Route.Person, open: (Route) -> Unit, back: () -> Unit) {
    val vm: PersonViewModel = viewModel(key = "pe:${route.id}", factory = viewModelFactory { initializer { PersonViewModel(graph, route.id) } })
    val st by vm.state.collectAsStateWithLifecycle()
    PersonContent(route.name, route.imageUrl, st, onCard = { open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) }, back = back)
}

@Composable
fun PersonContent(hintName: String, hintImage: String?, st: PersonState, onCard: (MediaCard) -> Unit, back: () -> Unit) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val p = st.info
    LazyVerticalGrid(
        columns = GridCells.Adaptive(108.dp), modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = top + 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                HeaderCircle(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
                Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(112.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(c.surface2), contentAlignment = Alignment.Center) {
                        val img = p?.imageUrl ?: hintImage
                        if (img != null) RsImage(img, Modifier.fillMaxSize()) else Icon(Icons.Rounded.Person, null, tint = c.textDim, modifier = Modifier.size(48.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        RsText(p?.name?.ifBlank { null } ?: hintName, Rs.type.pageTitle.copy(fontSize = 26.sp, lineHeight = 31.sp), c.text, maxLines = 3)
                        val life = listOfNotNull(p?.born?.let { "* $it" }, p?.died?.let { "† $it" }).joinToString("   ")
                        if (life.isNotEmpty()) RsText(life, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 6.dp), maxLines = 2)
                        p?.place?.let { RsText(it, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2) }
                    }
                }
                p?.overview?.let { ExpandableText(it, Modifier.padding(top = 18.dp), lines = 5) }
                if (p != null && p.items.isNotEmpty()) {
                    RsText("In der Bibliothek", Rs.type.sectionTitle, c.text, Modifier.padding(top = 26.dp))
                    RsText(if (p.items.size == 1) "1 Titel" else "${p.items.size} Titel", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
                }
            }
        }
        if (st.loading) items(6, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
        else items(p?.items.orEmpty(), key = { it.id }) { card -> BoxWithConstraints(Modifier.fillMaxWidth()) { PosterCard(card, maxWidth) { onCard(card) } } }
        if (!st.loading && p?.items.isNullOrEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
            RsText("In der Bibliothek gibt es nichts mit dieser Person.", Rs.type.body, c.textDim, Modifier.padding(top = 10.dp).height(40.dp))
        }
    }
}
