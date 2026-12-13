package at.romeserver.nativ.feature.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.Detail
import at.romeserver.nativ.data.EpisodeCard
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.CircleButton
import at.romeserver.nativ.design.ExpandableText
import at.romeserver.nativ.design.MediaRow
import at.romeserver.nativ.design.MetaRow
import at.romeserver.nativ.design.PeopleRow
import at.romeserver.nativ.design.PlayButton
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.RowStyle
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.ui.Route
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class DetailState(
    val detail: Detail? = null,
    val error: String? = null,
    val season: Int = 0,
    val episodes: Map<String, List<EpisodeCard>> = emptyMap(),
    val similar: List<MediaCard> = emptyList(),
)

class DetailViewModel(private val graph: AppGraph, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow(DetailState())
    val state: StateFlow<DetailState> = _state

    init { load() }

    private var loadedAt = 0L

    /** beim Zurückkommen (z. B. aus dem Player): Fortschritt/Gesehen still auffrischen */
    fun refreshIfOld() {
        if (loadedAt == 0L || System.currentTimeMillis() - loadedAt < 1_500) return
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            runCatching { graph.repo.detail(s, id) }.onSuccess { d -> loadedAt = System.currentTimeMillis(); _state.value = _state.value.copy(detail = d) }
            val sid = _state.value.detail?.seasons?.getOrNull(_state.value.season)?.id ?: return@launch
            runCatching { graph.repo.episodes(s, id, sid) }.onSuccess { eps -> _state.value = _state.value.copy(episodes = _state.value.episodes + (sid to eps)) }
        }
    }

    private fun load() {
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            runCatching { graph.repo.detail(s, id) }
                .onSuccess { d ->
                    loadedAt = System.currentTimeMillis()
                    _state.value = _state.value.copy(detail = d, season = d.startSeason, error = null)
                    d.seasons.getOrNull(d.startSeason)?.let { loadSeason(it.id) }
                }
                .onFailure { _state.value = _state.value.copy(error = it.message ?: "Fehler beim Laden") }
        }
        viewModelScope.launch {
            val sim = graph.repo.similar(s, id)
            _state.value = _state.value.copy(similar = sim)
        }
    }

    private fun loadSeason(seasonId: String) {
        val s = graph.sessions.session.value ?: return
        val sid = _state.value.detail?.id ?: return
        if (_state.value.episodes.containsKey(seasonId)) return
        viewModelScope.launch {
            runCatching { graph.repo.episodes(s, sid, seasonId) }.onSuccess { eps ->
                _state.value = _state.value.copy(episodes = _state.value.episodes + (seasonId to eps))
            }
        }
    }

    fun selectSeason(i: Int) {
        val d = _state.value.detail ?: return
        _state.value = _state.value.copy(season = i)
        d.seasons.getOrNull(i)?.let { loadSeason(it.id) }
    }

    // Gesehen/Merkliste: sofort umschalten, im Hintergrund speichern; geht es schief, zurück
    fun togglePlayed() = toggle({ it.played }, { d, v -> d.copy(played = v) }) { s, v -> graph.repo.setPlayed(s, id, v) }
    fun toggleLiked() = toggle({ it.liked }, { d, v -> d.copy(liked = v) }) { s, v -> graph.repo.setLiked(s, id, v) }

    private fun toggle(get: (Detail) -> Boolean, set: (Detail, Boolean) -> Detail, save: suspend (at.romeserver.nativ.data.Session, Boolean) -> Unit) {
        val s = graph.sessions.session.value ?: return
        val d = _state.value.detail ?: return
        val v = !get(d)
        _state.value = _state.value.copy(detail = set(d, v))
        viewModelScope.launch {
            runCatching { save(s, v) }.onFailure {
                _state.value.detail?.let { cur -> _state.value = _state.value.copy(detail = set(cur, !v)) }
            }
        }
    }
}

@Composable
fun DetailRoute(graph: AppGraph, route: Route.Detail, open: (Route) -> Unit, back: () -> Unit) {
    val vm: DetailViewModel = viewModel(key = "detail:${route.id}", factory = viewModelFactory { initializer { DetailViewModel(graph, route.id) } })
    val st by vm.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.refreshIfOld() }
    DetailContent(
        st, route.title, route.imageUrl,
        onBack = back,
        onPlay = { open(Route.Player(route.id)) },
        onPlayed = vm::togglePlayed,
        onLiked = vm::toggleLiked,
        onSeason = vm::selectSeason,
        onEpisode = { open(Route.Detail(it.id, it.title, it.imageUrl)) },
        onCard = { open(Route.Detail(it.id, it.title, it.imageUrl)) },
    )
}

@Composable
fun DetailContent(
    st: DetailState,
    hintTitle: String,
    hintImage: String?,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onPlayed: () -> Unit,
    onLiked: () -> Unit,
    onSeason: (Int) -> Unit,
    onEpisode: (EpisodeCard) -> Unit,
    onCard: (MediaCard) -> Unit,
) {
    val c = Rs.colors
    val d = st.detail
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val heroH = (LocalConfiguration.current.screenHeightDp.dp * 0.56f).coerceIn(340.dp, 560.dp)
    val list = rememberLazyListState()
    val density = LocalDensity.current

    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 28.dp)) {
            item(key = "hero") { Hero(d, hintTitle, hintImage, heroH) }
            if (d == null) {
                if (st.error != null) item(key = "err") {
                    RsText("Konnte nicht geladen werden: ${st.error}", Rs.type.body, c.textDim, Modifier.padding(16.dp), maxLines = 3)
                }
                return@LazyColumn
            }
            item(key = "meta") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    if (d.meta.isNotEmpty()) MetaRow(d.meta, Modifier.padding(top = 14.dp))
                    Actions(d, onPlay, onPlayed, onLiked, Modifier.padding(top = 18.dp))
                    d.tagline?.let {
                        RsText(it, Rs.type.body.copy(fontStyle = FontStyle.Italic), c.textDim, Modifier.padding(top = 20.dp), maxLines = 2)
                    }
                    d.overview?.let { ExpandableText(it, Modifier.padding(top = if (d.tagline != null) 8.dp else 20.dp)) }
                    d.genres?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(top = 12.dp)) }
                    Spacer(Modifier.height(26.dp))
                }
            }
            if (d.kind == Kind.SERIES && d.seasons.isNotEmpty()) {
                item(key = "seasons") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 14.dp),
                    ) {
                        itemsIndexed(d.seasons, key = { _, s -> s.id }) { i, s -> Chip(s.name, i == st.season) { onSeason(i) } }
                    }
                }
                val eps = d.seasons.getOrNull(st.season)?.let { st.episodes[it.id] }
                if (eps == null) {
                    items(3, key = { "eps$it" }) { EpisodeSkeleton() }
                } else {
                    items(eps, key = { it.id }) { e -> EpisodeRow(e) { onEpisode(e) } }
                }
                item(key = "sp") { Spacer(Modifier.height(22.dp)) }
            }
            item(key = "people") { PeopleRow("Besetzung", d.people) {} }
            if (st.similar.isNotEmpty()) item(key = "similar") { MediaRow("Ähnliche Titel", st.similar, RowStyle.POSTER, onCard = onCard) }
        }

        // Oben: Zurück-Knopf; beim Scrollen über das Bild hinaus kommt eine ruhige Titelleiste
        val barAlpha by remember {
            derivedStateOf {
                val past = list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { (heroH - 120.dp).toPx() }
                if (past) 1f else 0f
            }
        }
        val a by animateFloatAsState(barAlpha, tween(180), label = "bar")
        Box(Modifier.fillMaxWidth().height(top + 56.dp).graphicsLayer { alpha = a }.background(c.bg.copy(alpha = 0.96f)))
        Row(Modifier.padding(top = top).height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.32f * (1f - a) + 0f)).rsPressable(onBack),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(10.dp))
            RsText(d?.title ?: hintTitle, Rs.type.button, c.text, Modifier.graphicsLayer { alpha = a })
        }
    }
}

/** Kopf: großes Bild randlos von oben, unten Poster und Logo (sonst Titel) */
@Composable
private fun Hero(d: Detail?, hintTitle: String, hintImage: String?, heroH: Dp) {
    val c = Rs.colors
    val bd = d?.backdropUrl ?: hintImage
    Box(Modifier.fillMaxWidth().height(heroH + 70.dp)) {
        Box(Modifier.fillMaxWidth().height(heroH)) {
            RsImage(bd, Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.35f), 0.18f to Color.Transparent, 0.5f to Color.Transparent,
                        0.8f to c.bg.copy(alpha = 0.75f), 1f to c.bg,
                    ),
                ),
            )
        }
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            val poster = d?.posterUrl
            if (poster != null || d == null) {
                Box(Modifier.width(112.dp).aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface2)) {
                    if (poster != null) RsImage(poster, Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                d?.episodeLabel?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), c.textDim, Modifier.padding(bottom = 4.dp)) }
                val logo = d?.logoUrl
                if (logo != null && d.kind != Kind.EPISODE) {
                    AsyncImage(
                        model = logo, contentDescription = d.title, contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 92.dp).widthIn(max = 260.dp),
                    )
                } else {
                    RsText(
                        d?.title ?: hintTitle,
                        TextStyle(fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp),
                        c.text, maxLines = 3,
                    )
                }
            }
        }
    }
}

@Composable
private fun Actions(d: Detail, onPlay: () -> Unit, onPlayed: () -> Unit, onLiked: () -> Unit, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PlayButton(if (d.progress != null) "Fortsetzen" else "Abspielen", Icons.Rounded.PlayArrow, onClick = onPlay)
        Spacer(Modifier.weight(1f))
        CircleButton(Icons.Rounded.Check, if (d.played) "Gesehen" else "Als gesehen markieren", active = d.played, onClick = onPlayed)
        CircleButton(if (d.liked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Merkliste", active = d.liked, onClick = onLiked)
    }
    d.progress?.let { p ->
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(Rs.colors.accent))
        }
    }
}

@Composable
private fun EpisodeRow(e: EpisodeCard, onClick: () -> Unit) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().rsPressable(onClick).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(148.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface2)) {
            RsImage(e.imageUrl, Modifier.fillMaxSize())
            e.progress?.let { p ->
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.45f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(c.accent))
                }
            }
            if (e.played) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            RsText(listOfNotNull(e.label.ifEmpty { null }, e.runtime).joinToString(" · "), Rs.type.cardSub, c.textDim)
            RsText(e.title, Rs.type.cardTitle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold), c.text, Modifier.padding(top = 2.dp), maxLines = 2)
            e.overview?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 12.5.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 4.dp), maxLines = 2) }
        }
    }
}

@Composable
private fun EpisodeSkeleton() {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp)) {
        Box(Modifier.width(148.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(70.dp).height(10.dp).clip(RsShapes.small).background(c.surface))
            Box(Modifier.fillMaxWidth(0.8f).height(13.dp).clip(RsShapes.small).background(c.surface))
            Box(Modifier.fillMaxWidth(0.6f).height(10.dp).clip(RsShapes.small).background(c.surface))
        }
    }
}
