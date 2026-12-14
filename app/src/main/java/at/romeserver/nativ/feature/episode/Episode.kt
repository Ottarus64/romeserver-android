package at.romeserver.nativ.feature.episode

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.R
import at.romeserver.nativ.data.Detail
import at.romeserver.nativ.data.EpisodeCard
import at.romeserver.nativ.data.MoodMode
import at.romeserver.nativ.data.TrackChoice
import at.romeserver.nativ.design.AvatarCircle
import at.romeserver.nativ.design.CircleButton
import at.romeserver.nativ.design.ExpandableText
import at.romeserver.nativ.design.HeaderCircle
import at.romeserver.nativ.design.LocalRsColors
import at.romeserver.nativ.design.PlayButton
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.SectionHeader
import at.romeserver.nativ.design.animated
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.detail.AccentLink
import at.romeserver.nativ.feature.detail.CastRow
import at.romeserver.nativ.feature.detail.MediaInfoSection
import at.romeserver.nativ.feature.detail.EpisodeShelf
import at.romeserver.nativ.feature.detail.EpisodeShelfSkeleton
import at.romeserver.nativ.feature.detail.GoldStar
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * Eigene Folgenseite wie in der bisherigen App (Handy): oben das Standbild (16:9, S01E02 und Dauer im Bild, Fortschritt),
 * darunter „Serie › Staffel“ in der Akzentfarbe, Titel, Infozeile (Datum · Dauer · ★ · Qualität · bis 21:43), Knöpfe,
 * Beschreibung, Ton & Untertitel, Technik und die Folgen der Staffel. Kommt als Blatt von unten; nach links/rechts wischen
 * blättert zur nächsten/vorigen Folge (auch über Staffelgrenzen).
 */

data class EpisodeState(
    val detail: Detail? = null,
    /** alle Folgen der Serie (Reihe der Staffel, Nachbarn zum Wischen) */
    val all: List<EpisodeCard>? = null,
    val error: String? = null,
    /** gewählte Spuren (null = was der Player ohnehin nähme) */
    val audio: Int? = null,
    val sub: Int? = null,
)

class EpisodeViewModel(private val graph: AppGraph, private val id: String, seriesHint: String?) : ViewModel() {
    private val _state = MutableStateFlow(EpisodeState(all = seriesHint?.let { graph.repo.cachedSeriesEpisodes(it) }))
    val state: StateFlow<EpisodeState> = _state
    private var loadedAt = 0L

    init { load() }

    private fun show(d: Detail) {
        loadedAt = System.currentTimeMillis()
        _state.value = _state.value.copy(detail = d, error = null)
        val s = graph.sessions.session.value ?: return
        // alle Folgen der Serie (für das Wischen zur Nachbarfolge)
        d.ep?.seriesId?.takeIf { it.isNotEmpty() }?.let { sid ->
            if (_state.value.all == null) graph.repo.cachedSeriesEpisodes(sid)?.let { _state.value = _state.value.copy(all = it) }
            viewModelScope.launch { runCatching { graph.repo.seriesEpisodes(s, sid) }.onSuccess { _state.value = _state.value.copy(all = it) } }
        }
    }

    private fun load() {
        // beim Antippen vorbereitet → steht beim ersten Bild vollständig da
        val ready = graph.preload.ready(id)
        if (ready != null) show(ready)
        else viewModelScope.launch {
            val d = graph.preload.detail(id)
            if (d != null) show(d) else _state.value = _state.value.copy(error = "Konnte nicht geladen werden")
        }
    }

    /** zurück aus dem Player: Fortschritt, Gesehen und „bis“-Zeit still auffrischen */
    fun refreshIfOld() {
        if (loadedAt == 0L || System.currentTimeMillis() - loadedAt < 1_500) return
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            runCatching { graph.repo.detail(s, id, graph.lang) }.onSuccess { d -> loadedAt = System.currentTimeMillis(); _state.value = _state.value.copy(detail = d) }
            val sid = _state.value.detail?.ep?.seriesId ?: return@launch
            runCatching { graph.repo.seriesEpisodes(s, sid, maxAgeMs = 0) }.onSuccess { _state.value = _state.value.copy(all = it) }
        }
    }

    fun audio(i: Int) { _state.value = _state.value.copy(audio = i) }
    fun sub(i: Int) { _state.value = _state.value.copy(sub = i) }

    fun togglePlayed() { graph.preload.forget(id); toggle({ it.played }, { d, v -> d.copy(played = v) }) { s, v -> graph.repo.setPlayed(s, id, v) } }
    fun toggleLiked() { graph.preload.forget(id); toggle({ it.liked }, { d, v -> d.copy(liked = v) }) { s, v -> graph.repo.setLiked(s, id, v) } }

    private fun toggle(get: (Detail) -> Boolean, set: (Detail, Boolean) -> Detail, save: suspend (at.romeserver.nativ.data.Session, Boolean) -> Unit) {
        val s = graph.sessions.session.value ?: return
        val d = _state.value.detail ?: return
        val v = !get(d)
        _state.value = _state.value.copy(detail = set(d, v))
        viewModelScope.launch {
            runCatching { save(s, v) }.onFailure { _state.value.detail?.let { cur -> _state.value = _state.value.copy(detail = set(cur, !v)) } }
        }
    }
}

@Composable
fun EpisodeRoute(graph: AppGraph, route: Route.Episode, open: (Route) -> Unit, replace: (Route) -> Unit, back: () -> Unit, home: () -> Unit) {
    // Serie schon bekannt (aus der Reihe geöffnet) → ihre Folgenliste liegt evtl. schon im Speicher
    val vm: EpisodeViewModel = viewModel(key = "ep:${route.id}", factory = viewModelFactory { initializer { EpisodeViewModel(graph, route.id, route.seriesHint) } })
    val st by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refreshIfOld() }
    val ctx = LocalContext.current
    val avatar by androidx.compose.runtime.produceState<String?>(null) {
        value = graph.sessions.session.value?.let { runCatching { graph.repo.userImage(it) }.getOrNull() }
    }
    // Farbstimmung der Serie (wie auf ihrer Seite – dort meist schon berechnet)
    val look by graph.look.look.collectAsStateWithLifecycle()
    val key = st.detail?.ep?.seriesId?.ifEmpty { null } ?: route.seriesHint
    var mood by remember(route.id) { mutableStateOf(key?.let { graph.look.cached(it) }) }
    LaunchedEffect(st.detail?.id, look.mood) {
        val d = st.detail ?: return@LaunchedEffect
        if (look.mood == MoodMode.AUS) return@LaunchedEffect
        val m = graph.look.moodOf(d.ep?.seriesId?.ifEmpty { null } ?: d.id, d.backdropUrl, d.posterUrl)
        mood = m
        graph.look.visited(m)
    }
    val colors = animated(if (look.mood == MoodMode.AUS) Rs.colors else Rs.colors.withMood(mood))
    val eps = st.all
    val idx = eps?.indexOfFirst { it.id == route.id } ?: -1
    val prev = eps?.getOrNull(idx - 1)?.takeIf { idx > 0 }
    val next = eps?.getOrNull(idx + 1)?.takeIf { idx >= 0 }
    val sid = st.detail?.ep?.seriesId?.ifEmpty { null }
    // Nachbarfolgen schon vorbereiten: Wischen zeigt sie gleich fertig (Bild, Angaben)
    LaunchedEffect(prev?.id, next?.id) {
        kotlinx.coroutines.delay(600)
        next?.let { graph.preload.start(it.id) }
        prev?.let { graph.preload.start(it.id) }
    }
    CompositionLocalProvider(LocalRsColors provides colors) {
        EpisodeContent(
            st, route.title, route.imageUrl,
            onBack = back, onHome = home,
            onPlay = { open(Route.Player(route.id, audio = st.audio, sub = st.sub)) },
            onFromStart = { open(Route.Player(route.id, fromStart = true, audio = st.audio, sub = st.sub)) },
            onPlayed = vm::togglePlayed, onLiked = vm::toggleLiked,
            onAudio = vm::audio, onSub = vm::sub,
            onSeries = { sid?.let { open(Route.Detail(it, st.detail?.ep?.seriesName.orEmpty(), null, st.detail?.backdropUrl)) } },
            onEpisode = { e ->
                if (e.id == route.id) return@EpisodeContent
                val i = eps?.indexOfFirst { it.id == e.id } ?: -1
                replace(Route.Episode(e.id, e.title, e.imageUrl, dir = if (i > idx) 1 else -1, seriesHint = sid))
            },
            onEpisodePlay = { open(Route.Player(it.id)) },
            hasPrev = prev != null, hasNext = next != null,
            onSwipe = { d ->
                val to = if (d > 0) next else prev
                to?.let { replace(Route.Episode(it.id, it.title, it.imageUrl, dir = d, seriesHint = sid)) }
            },
            avatarUrl = avatar, userInitial = graph.sessions.session.value?.userName.orEmpty(),
            onAvatar = { open(Route.Settings) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EpisodeContent(
    st: EpisodeState,
    hintTitle: String,
    hintImage: String?,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onPlay: () -> Unit,
    onFromStart: () -> Unit,
    onPlayed: () -> Unit,
    onLiked: () -> Unit,
    onAudio: (Int) -> Unit,
    onSub: (Int) -> Unit,
    onSeries: () -> Unit,
    onEpisode: (EpisodeCard) -> Unit,
    onEpisodePlay: (EpisodeCard) -> Unit,
    hasPrev: Boolean = false,
    hasNext: Boolean = false,
    onSwipe: (Int) -> Unit = {},
    avatarUrl: String? = null,
    userInitial: String = "",
    onAvatar: () -> Unit = {},
) {
    val c = Rs.colors
    val d = st.detail
    val ep = d?.ep
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // Wischen: Inhalt folgt dem Finger gedämpft (¼, höchstens 70 dp), ab 72 dp oder schnellem Schwung → Nachbarfolge
    val shift = remember { Animatable(0f) }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize()
                .pointerInput(hasPrev, hasNext) {
                    val edge = maxOf(44.dp.toPx(), size.width * 0.14f)
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Ränder gehören der Zurück-Geste des Systems
                        if (down.position.x < edge || down.position.x > size.width - 28.dp.toPx()) return@awaitEachGesture
                        var dx = 0f
                        var dy = 0f
                        var locked = false
                        val vt = VelocityTracker()
                        // erst entscheiden: waagrecht (wir) oder senkrecht (Liste scrollt)
                        while (!locked) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                            if (!ch.pressed || ch.isConsumed) return@awaitEachGesture
                            dx += ch.positionChange().x; dy += ch.positionChange().y
                            if (abs(dy) > 12.dp.toPx() && abs(dy) > abs(dx)) return@awaitEachGesture
                            if (abs(dx) > 14.dp.toPx() && abs(dx) > abs(dy) * 1.6f) locked = true
                        }
                        horizontalDrag(down.id) { ch ->
                            dx += ch.positionChange().x
                            vt.addPosition(ch.uptimeMillis, ch.position)
                            ch.consume()
                            val has = if (dx < 0) hasNext else hasPrev
                            val m = if (has) (dx * 0.25f).coerceIn(-70.dp.toPx(), 70.dp.toPx()) else dx * 0.08f
                            scope.launch { shift.snapTo(m) }
                        }
                        val v = vt.calculateVelocity().x
                        val dir = if (dx < 0) 1 else -1
                        val has = if (dir > 0) hasNext else hasPrev
                        val far = abs(dx) > 72.dp.toPx() || (abs(dx) > 40.dp.toPx() && abs(v) > 1100f)
                        if (far && has) {
                            onSwipe(dir)
                            scope.launch { kotlinx.coroutines.delay(400); shift.snapTo(0f) }
                        } else {
                            scope.launch { shift.animateTo(0f, tween(220)) }
                        }
                    }
                }
                .graphicsLayer {
                    translationX = shift.value
                    alpha = 1f - (abs(shift.value) / with(density) { 360.dp.toPx() }).coerceAtMost(0.25f)
                },
            contentPadding = PaddingValues(top = top + 70.dp, bottom = bottom + 28.dp),
        ) {
            item(key = "img") {
                // Standbild: liegt sofort da (Vorschau aus der Karte), wird beim Laden nicht ersetzt, nur schärfer
                Box(
                    Modifier.padding(horizontal = 18.dp).fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).background(c.surface2),
                ) {
                    // Vorschau aus der Karte liegt sofort da; das eigentliche Standbild blendet darüber ein (meist dieselbe Adresse)
                    RsImage(hintImage ?: ep?.still, Modifier.fillMaxSize())
                    ep?.still?.takeIf { it != hintImage }?.let { RsImage(it, Modifier.fillMaxSize(), ground = false) }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
                    val tag = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.06.em)
                    ep?.code?.takeIf { it.isNotEmpty() }?.let { BasicText(it, style = tag.copy(color = c.accentText), modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp)) }
                    ep?.clock?.let { BasicText(it, style = tag.copy(color = Color.White), modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 10.dp)) }
                    d?.progress?.takeIf { !d.played }?.let { p ->
                        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(p.coerceIn(0.02f, 1f)).height(3.dp).background(c.accent))
                    }
                }
            }
            // Medieninfo als Kacheln direkt unter dem Bild (Bild · Video · Ton · Sprachen · Untertitel · Größe) –
            // der Platz ist immer reserviert, damit beim Laden nichts springt
            item(key = "tiles") {
                val tiles = d?.media?.tiles
                LazyRow(
                    Modifier.padding(top = 14.dp).height(54.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    userScrollEnabled = tiles != null,
                ) {
                    if (tiles == null) items(4) { Box(Modifier.width(76.dp).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(c.surface)) }
                    else items(tiles, key = { it.first }) { (label, value) -> MediaTile(label, value) }
                }
            }
            item(key = "head") {
                Column(Modifier.padding(horizontal = 18.dp)) {
                    BasicText(
                        d?.title ?: hintTitle,
                        style = TextStyle(fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, color = Color.White),
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 18.dp),
                    )
                    // eine ruhige Zeile: S01E01 · Dauer · ★ · Datum (Platz reserviert)
                    Row(Modifier.padding(top = 6.dp).height(22.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (ep != null) {
                            val meta = TextStyle(fontSize = 14.6.sp, lineHeight = 20.sp, color = c.textDim)
                            ep.code.takeIf { it.isNotEmpty() }?.let { BasicText(it, style = meta.copy(color = c.accentText, fontWeight = FontWeight.SemiBold)) }
                            ep.minutes?.let { m -> BasicText(if (m >= 60) "${m / 60} h ${m % 60} Min." else "$m Min.", style = meta) }
                            ep.rating?.let { r ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(GoldStar, null, tint = Color.Unspecified, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    BasicText(String.format(java.util.Locale.US, "%.1f", r), style = meta)
                                }
                            }
                            ep.date?.let { BasicText(it, style = meta) }
                        }
                    }
                }
            }
            if (d == null) {
                if (st.error != null) item(key = "err") { RsText("Konnte nicht geladen werden: ${st.error}", Rs.type.body, c.textDim, Modifier.padding(18.dp), maxLines = 3) }
                return@LazyColumn
            }
            item(key = "actions") {
                Column(Modifier.padding(horizontal = 18.dp)) {
                    Spacer(Modifier.height(18.dp))
                    EpisodeActions(d, onPlay, onPlayed, onLiked, onFromStart)
                    d.overview?.let {
                        ExpandableText(
                            it, Modifier.padding(top = 20.dp), lines = 4,
                            style = TextStyle(fontSize = 17.sp, lineHeight = 25.5.sp, color = Color(0xFFE8E9EC)),
                            linkStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.accentText),
                        )
                    }
                }
            }
        }

        // Kopf: wie auf der Detailseite; weiter unten liegt ein ruhiger Verlauf dahinter
        val past by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { 24.dp.toPx() } } }
        val a by androidx.compose.animation.core.animateFloatAsState(if (past) 1f else 0f, tween(200), label = "kopf")
        // Verlauf: bis unter die Kreise ganz deckend (dort schimmert nichts durch), darunter weich auslaufend
        val solid = with(density) { (top + 60.dp).toPx() / (top + 92.dp).toPx() }
        Box(Modifier.fillMaxWidth().height(top + 92.dp).graphicsLayer { alpha = a }.background(Brush.verticalGradient(0f to c.bg, solid to c.bg, 1f to c.bg.copy(alpha = 0f))))
        Row(Modifier.fillMaxWidth().padding(top = top + 16.dp, start = 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            HeaderCircle(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(10.dp))
            HeaderCircle(onHome) { Image(painterResource(R.drawable.rs_logo_mark), "Start", modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.weight(1f))
            AvatarCircle(avatarUrl, userInitial, onClick = onAvatar)
        }
    }
}

/** Kachel der Medieninfo: oben klein die Bezeichnung, darunter der Wert */
@Composable
private fun MediaTile(label: String, value: String) {
    val c = Rs.colors
    Column(
        Modifier.fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(c.surface).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(label, style = TextStyle(fontSize = 11.5.sp, lineHeight = 14.sp, color = c.textDim))
        BasicText(value, maxLines = 1, style = TextStyle(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = c.text), modifier = Modifier.padding(top = 1.dp))
    }
}

/** Knöpfe der Folge: Abspielen/Fortsetzen, Gesehen, Merkliste, ⋮ (Von vorne) – Flächen in der Stimmungsfarbe */
@Composable
private fun EpisodeActions(d: Detail, onPlay: () -> Unit, onPlayed: () -> Unit, onLiked: () -> Unit, onFromStart: () -> Unit) {
    var more by remember { mutableStateOf(false) }
    val resume = d.progress != null && !d.played
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PlayButton(if (resume) "Fortsetzen" else "Abspielen", Icons.Rounded.PlayArrow, Modifier.height(52.dp), onClick = onPlay)
        CircleButton(Icons.Rounded.Check, if (d.played) "Gesehen" else "Als gesehen markieren", size = 48.dp, active = d.played, onClick = onPlayed)
        CircleButton(if (d.liked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Merkliste", size = 48.dp, active = d.liked, onClick = onLiked)
        if (resume) Box {
            CircleButton(Icons.Rounded.MoreVert, "Mehr", size = 48.dp) { more = true }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }, modifier = Modifier.background(Rs.colors.surface2)) {
                DropdownMenuItem(onClick = { more = false; onFromStart() }) { RsText("Von vorne abspielen", Rs.type.body, Rs.colors.text) }
            }
        }
    }
}
