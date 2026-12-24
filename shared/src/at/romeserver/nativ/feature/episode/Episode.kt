package at.romeserver.nativ.feature.episode

import at.romeserver.nativ.design.wheel
import at.romeserver.nativ.design.sheetBox
import at.romeserver.nativ.design.RsFont
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.verticalDrag
import at.romeserver.nativ.design.RsMotion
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Tv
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
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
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
import at.romeserver.nativ.feature.detail.MediaTiles
import at.romeserver.nativ.data.MediaInfo
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.layout.onSizeChanged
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
    /** darf Angaben bearbeiten */
    val admin: Boolean = false,
)

class EpisodeViewModel(private val graph: AppGraph, private val id: String, seriesHint: String?) : ViewModel() {
    private val _state = MutableStateFlow(EpisodeState(all = seriesHint?.let { graph.repo.cachedSeriesEpisodes(it) }))
    val state: StateFlow<EpisodeState> = _state
    private var loadedAt = 0L

    init {
        load()
        viewModelScope.launch { graph.sessions.session.value?.let { s -> if (graph.repo.isAdmin(s)) _state.value = _state.value.copy(admin = true) } }
    }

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
fun EpisodeRoute(graph: AppGraph, route: Route.Episode, open: (Route) -> Unit, replace: (Route) -> Unit, back: () -> Unit, home: () -> Unit, belowId: String? = null) {
    // Serie schon bekannt (aus der Reihe geöffnet) → ihre Folgenliste liegt evtl. schon im Speicher
    val vm: EpisodeViewModel = viewModel(key = "ep:${route.id}", factory = viewModelFactory { initializer { EpisodeViewModel(graph, route.id, route.seriesHint) } })
    val st by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refreshIfOld() }
    val rsMe by graph.rs.me.collectAsStateWithLifecycle()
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
    // Abspielen der Folge schon vorbereiten (Abspiel-Infos liegen bereit, wenn man tippt)
    LaunchedEffect(st.detail) {
        if (st.detail == null) return@LaunchedEffect
        kotlinx.coroutines.delay(300)
        graph.playWarm.forget(route.id)
        graph.playWarm.warm(route.id)
    }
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
            // „Zur Serie“ nur, wenn darunter nicht schon die Serie liegt (z. B. von der Startseite geöffnet)
            onSeries = if ((sid ?: route.seriesHint) != null && (sid ?: route.seriesHint) != belowId) {
                { (sid ?: route.seriesHint)?.let { open(Route.Detail(it, st.detail?.ep?.seriesName.orEmpty(), null, null)) } }
            } else null,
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
            onEditMeta = if ((st.admin || rsMe?.rechte?.metadaten == true) && st.detail != null) ({ open(Route.EditMeta(route.id, st.detail?.title.orEmpty())) }) else null,
            avatarUrl = avatar, userInitial = graph.sessions.session.value?.userName.orEmpty(),
            onAvatar = { open(Route.Settings) },
        )
    }
}

/**
 * Die Folge als Blatt von unten, so hoch wie ihr Inhalt (darunter bleibt die Seite sichtbar – keine leere Fläche):
 * Griff, Standbild, Medien-Kacheln, Titel, Infozeile, Knöpfe, Beschreibung. Nach unten ziehen schließt, seitlich wischen
 * blättert zur Nachbarfolge. Ist der Inhalt höher als der Bildschirm, scrollt er im Blatt.
 */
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
    onSeries: (() -> Unit)?,
    onEpisode: (EpisodeCard) -> Unit,
    onEpisodePlay: (EpisodeCard) -> Unit,
    hasPrev: Boolean = false,
    hasNext: Boolean = false,
    onSwipe: (Int) -> Unit = {},
    onEditMeta: (() -> Unit)? = null,
    avatarUrl: String? = null,
    userInitial: String = "",
    onAvatar: () -> Unit = {},
) {
    if (Rs.layout.wide) {
        WideEpisode(st, hintTitle, hintImage, onBack, onPlay, onLiked, onFromStart, onPlayed, onSeries, onEpisode, onEpisodePlay, hasPrev, hasNext, onSwipe, onEditMeta)
        return
    }
    val c = Rs.colors
    val d = st.detail
    val ep = d?.ep
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    val scroll = androidx.compose.foundation.rememberScrollState()
    val scope = rememberCoroutineScope()
    // Wischen: seitlich folgt der Inhalt gedämpft (Nachbarfolge), nach unten das ganze Blatt (Schließen)
    val shift = remember { Animatable(0f) }
    val drop = remember { Animatable(0f) }
    // Runterwischen auch mitten im Inhalt: steht der Inhalt ganz oben, gehört ein Zug nach unten dem Blatt (nicht dem
    // Dehn-Effekt am Rand) – über die verschachtelte Scroll-Kette, damit Scrollen und Ziehen nahtlos ineinander gehen
    val pullDown = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var acc = 0f
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                // schon gezogen und jetzt wieder nach oben: erst das Blatt zurück, dann erst scrollen
                if (acc > 0f && available.y < 0f) {
                    val n = (acc + available.y).coerceAtLeast(0f)
                    val used = n - acc
                    acc = n
                    scope.launch { drop.snapTo(acc) }
                    return androidx.compose.ui.geometry.Offset(0f, used)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && available.y > 0f && scroll.value == 0) {
                    acc += available.y
                    scope.launch { drop.snapTo(acc) }
                    return androidx.compose.ui.geometry.Offset(0f, available.y)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (acc <= 0f) return androidx.compose.ui.unit.Velocity.Zero
                val far = acc > with(density) { 110.dp.toPx() } || (acc > with(density) { 30.dp.toPx() } && available.y > 1200f)
                acc = 0f
                if (far) onBack() else drop.animateTo(0f, tween(240, easing = RsMotion.standard))
                return available
            }
        }
    }
    val shape = at.romeserver.nativ.design.sheetShape()

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        // feste Höhe: jede Folge gleich groß – beim Wischen ändert sich nichts an der Form, längerer Text scrollt im Blatt
        val screenH = at.romeserver.nativ.platform.screenDp().height
        val maxH = screenH - top - if (at.romeserver.nativ.design.Rs.layout.wide) 76.dp else 12.dp
        val sheetH = (screenH * 0.81f).coerceIn(560.dp.coerceAtMost(maxH), maxH)
        Column(
            Modifier.sheetBox(900.dp).fillMaxWidth()
                .height(sheetH)
                .graphicsLayer { translationY = drop.value }
                .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape).background(c.bg)
                .border(1.dp, Color.White.copy(alpha = 0.06f), shape)
                .nestedScroll(pullDown)
                .pointerInput(hasPrev, hasNext) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var dx = 0f
                        var dy = 0f
                        var mode = 0  // 1 = seitlich, 2 = nach unten
                        val vt = VelocityTracker()
                        while (mode == 0) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                            if (!ch.pressed || ch.isConsumed) return@awaitEachGesture
                            dx += ch.positionChange().x; dy += ch.positionChange().y
                            when {
                                abs(dx) > 14.dp.toPx() && abs(dx) > abs(dy) * 1.6f -> mode = 1
                                dy > 10.dp.toPx() && dy > abs(dx) && scroll.value == 0 -> mode = 2
                                abs(dy) > 10.dp.toPx() -> return@awaitEachGesture   // gewöhnliches Scrollen im Blatt
                            }
                        }
                        val drag = if (mode == 1) horizontalDrag(down.id) { ch ->
                            dx += ch.positionChange().x
                            vt.addPosition(ch.uptimeMillis, ch.position)
                            ch.consume()
                            val has = if (dx < 0) hasNext else hasPrev
                            val m = if (has) (dx * 0.25f).coerceIn(-70.dp.toPx(), 70.dp.toPx()) else dx * 0.08f
                            scope.launch { shift.snapTo(m) }
                        } else verticalDrag(down.id) { ch ->
                            dy += ch.positionChange().y
                            vt.addPosition(ch.uptimeMillis, ch.position)
                            ch.consume()
                            scope.launch { drop.snapTo(dy.coerceAtLeast(0f)) }
                        }
                        if (mode == 1) {
                            val v = vt.calculateVelocity().x
                            val dir = if (dx < 0) 1 else -1
                            val has = if (dir > 0) hasNext else hasPrev
                            if ((abs(dx) > 72.dp.toPx() || (abs(dx) > 40.dp.toPx() && abs(v) > 1100f)) && has) {
                                onSwipe(dir)
                                scope.launch { kotlinx.coroutines.delay(400); shift.snapTo(0f) }
                            } else scope.launch { shift.animateTo(0f, tween(220)) }
                        } else {
                            val v = vt.calculateVelocity().y
                            if (dy > 110.dp.toPx() || (dy > 30.dp.toPx() && v > 1200f)) onBack()
                            else scope.launch { drop.animateTo(0f, tween(240, easing = RsMotion.standard)) }
                        }
                        @Suppress("UNUSED_EXPRESSION") drag
                    }
                },
        ) {
            // Griff
            Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.26f)))
            }
            // wächst sanft, falls die Angaben erst nach dem Öffnen kommen (statt zu springen)
            // beim seitlichen Ziehen wandert nur der Inhalt – das Blatt selbst bleibt deckend stehen, nichts scheint durch
            Column(
                Modifier
                    .graphicsLayer {
                        translationX = shift.value
                        alpha = 1f - (abs(shift.value) / with(density) { 360.dp.toPx() }).coerceAtMost(0.25f)
                    }
                    .verticalScroll(scroll).animateContentSize(tween(260, easing = RsMotion.standard)).padding(bottom = bottom + 30.dp),
            ) {
                // Standbild: Vorschau aus der Karte sofort, das eigentliche Bild blendet darüber ein (meist dieselbe Adresse)
                Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).background(c.surface2)) {
                    RsImage(hintImage ?: ep?.still, Modifier.fillMaxSize())
                    ep?.still?.takeIf { it != hintImage }?.let { RsImage(it, Modifier.fillMaxSize(), ground = false) }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))))
                    ep?.clock?.let {
                        BasicText(it, style = TextStyle(fontFamily = RsFont.family, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.06.em, color = Color.White), modifier = Modifier.align(Alignment.BottomEnd).padding(end = 13.dp, bottom = 11.dp))
                    }
                    d?.progress?.takeIf { !d.played }?.let { p ->
                        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(p.coerceIn(0.02f, 1f)).height(3.dp).background(c.accent))
                    }
                }
                Column(Modifier.padding(horizontal = 20.dp)) {
                    BasicText(
                        d?.title ?: hintTitle,
                        style = TextStyle(fontFamily = RsFont.family, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, color = Color.White),
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 20.dp),
                    )
                    // S01E01 · Dauer · ★ · Datum (Platz reserviert)
                    Row(Modifier.padding(top = 8.dp).height(24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (ep != null) {
                            val meta = TextStyle(fontFamily = RsFont.family, fontSize = 15.5.sp, lineHeight = 21.sp, color = c.textDim)
                            ep.code.takeIf { it.isNotEmpty() }?.let { BasicText(it, style = meta.copy(color = c.accentText, fontWeight = FontWeight.SemiBold)) }
                            ep.minutes?.let { m -> BasicText(at.romeserver.nativ.data.dauer(m), style = meta) }
                            ep.rating?.let { r ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(GoldStar, null, tint = Color.Unspecified, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    BasicText(String.format(java.util.Locale.US, "%.1f", r), style = meta)
                                }
                            }
                            ep.date?.let { BasicText(it, style = meta) }
                        }
                    }
                    if (d != null) {
                        Spacer(Modifier.height(22.dp))
                        EpisodeActions(d, onPlay, onPlayed, onLiked, onFromStart, onSeries, onEditMeta)
                        // Technik vor der Beschreibung; Sprachen/Untertitel wählt man ohnehin im Player
                        d.media?.tiles?.filter { it.first != MediaInfo.LANG && it.first != MediaInfo.SUBS }?.takeIf { it.isNotEmpty() }?.let { t ->
                            MediaTiles(t.map { it.second }, Modifier.padding(top = 22.dp))
                        }
                        d.overview?.let {
                            ExpandableText(
                                it, Modifier.padding(top = 20.dp), lines = 4,
                                style = TextStyle(fontFamily = RsFont.family, fontSize = 17.sp, lineHeight = 26.sp, color = Color(0xFFE8E9EC)),
                                linkStyle = TextStyle(fontFamily = RsFont.family, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = c.accentText),
                            )
                        }
                    } else if (st.error != null) {
                        RsText("Konnte nicht geladen werden: ${st.error}", Rs.type.body, c.textDim, Modifier.padding(top = 22.dp), maxLines = 3)
                    } else {
                        // Platzhalter in Knopfhöhe, damit das Blatt beim Laden nicht wächst und springt
                        Spacer(Modifier.height(22.dp + 54.dp))
                    }
                }
            }
        }
    }
}

/**
 * Folgenseite am Rechner: eine ganze Seite statt eines Blatts, auf ruhigem Grund ohne Hintergrundbild – oben das Standbild
 * der Folge mit Titel, darunter Knöpfe, Beschreibung und Technik, dann alle Folgen der Staffel; oben rechts blättern Pfeile
 * zur Nachbarfolge. Das Standbild bleibt bewusst mäßig groß: Viele liegen am Server nur mit 400–640 Bildpunkten vor.
 */
@Composable
private fun WideEpisode(
    st: EpisodeState, hintTitle: String, hintImage: String?, onBack: () -> Unit, onPlay: () -> Unit, onLiked: () -> Unit, onFromStart: () -> Unit, onPlayed: () -> Unit,
    onSeries: (() -> Unit)?, onEpisode: (EpisodeCard) -> Unit, onEpisodePlay: (EpisodeCard) -> Unit, hasPrev: Boolean, hasNext: Boolean, onSwipe: (Int) -> Unit, onEditMeta: (() -> Unit)?,
) {
    val c = Rs.colors
    val d = st.detail
    val ep = d?.ep
    val screenH = at.romeserver.nativ.platform.screenDp().height
    val posterTop = 104.dp
    val list = at.romeserver.nativ.design.pageListState()
    val me = remember(st.all, d?.id) { st.all?.firstOrNull { it.id == d?.id } }
    val season = remember(st.all, me) { if (me == null) emptyList() else st.all.orEmpty().filter { it.season == me.season } }
    val meta = remember(d) {
        if (ep == null) emptyList() else listOfNotNull(
            ep.minutes?.let { m -> at.romeserver.nativ.data.Meta.Text(at.romeserver.nativ.data.dauer(m)) },
            ep.rating?.let { at.romeserver.nativ.data.Meta.Stars(it) },
            ep.date?.let { at.romeserver.nativ.data.Meta.Text(it) },
        ).ifEmpty { listOf(at.romeserver.nativ.data.Meta.Text(ep.code)) }
    }
    // deckt die Seite darunter ganz ab (auch für Klicks)
    Box(Modifier.fillMaxSize().background(c.bg).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().wheel(list), contentPadding = PaddingValues(bottom = 40.dp)) {
            item(key = "kopf") {
                at.romeserver.nativ.feature.detail.WideHero(
                    backdrop = null, hintBackdrop = null, poster = ep?.still ?: hintImage, logo = null, title = d?.title ?: hintTitle,
                    label = ep?.let { listOfNotNull(it.seriesName?.ifBlank { null }, it.code.ifBlank { null }).joinToString("  ·  ") } ?: " ",
                    meta = meta, posterTop = posterTop, labelColor = c.accentText, full = false,
                    side = {
                        if (d != null) {
                            Spacer(Modifier.height(26.dp))
                            EpisodeActions(d, onPlay, onPlayed, onLiked, onFromStart, onSeries, onEditMeta)
                            d.overview?.let {
                                ExpandableText(
                                    it, Modifier.padding(top = 26.dp).widthIn(max = 1000.dp), lines = 4,
                                    style = TextStyle(fontFamily = RsFont.family, fontSize = 17.75.sp, lineHeight = 27.sp, color = c.text.copy(alpha = 0.95f)),
                                    linkStyle = TextStyle(fontFamily = RsFont.family, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = c.accentText),
                                )
                            }
                            d.media?.tiles?.filter { it.first != MediaInfo.LANG && it.first != MediaInfo.SUBS }?.takeIf { it.isNotEmpty() }?.let { t ->
                                MediaTiles(t.map { it.second }, Modifier.padding(top = 26.dp))
                            }
                        }
                    },
                    ratio = 16f / 9f, imageH = (screenH * 0.27f).coerceIn(200.dp, 260.dp), onImage = if (d != null) onPlay else null,
                    over = {
                        ep?.clock?.let {
                            Box(Modifier.align(Alignment.BottomEnd).padding(14.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xB80A0B0E)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                BasicText(it, style = TextStyle(fontFamily = RsFont.family, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White))
                            }
                        }
                        d?.progress?.takeIf { !d.played }?.let { p ->
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.Black.copy(alpha = 0.5f))) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(c.accentFill))
                            }
                        }
                    },
                )
                if (d == null && st.error != null) RsText("Konnte nicht geladen werden: ${st.error}", Rs.type.body, c.textDim, Modifier.padding(horizontal = Rs.layout.pad), maxLines = 3)
            }
            if (season.size > 1) {
                item(key = "staffel") { SectionHeader(me?.season?.let { if (it == 0) "Specials" else "Staffel $it" } ?: "Folgen", caption = "${season.size} Folgen") }
                items(season, key = { it.id }) { e -> at.romeserver.nativ.feature.detail.EpisodeListRow(e, e.id == d?.id, { onEpisode(e) }, { onEpisodePlay(e) }) }
            }
        }
        at.romeserver.nativ.feature.detail.DetailTopBar(list, posterTop, onBack, {}, null, "", {})
        if (hasPrev || hasNext) Row(Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(-1 to hasPrev, 1 to hasNext).forEach { (dir, on) ->
                Box(Modifier.graphicsLayer { alpha = if (on) 1f else 0.35f }) {
                    HeaderCircle({ if (on) onSwipe(dir) }) {
                        Icon(
                            if (dir < 0) Icons.AutoMirrored.Rounded.KeyboardArrowLeft else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            if (dir < 0) "Vorige Folge" else "Nächste Folge", tint = Color.White, modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Knöpfe der Folge: Abspielen/Fortsetzen, Gesehen, Merkliste, Serie, ⋮ (Von vorne) – Flächen in der Stimmungsfarbe.
 * Etwas kleinere Kreise als beim Film, damit auch fünf Knöpfe in eine Zeile passen; Abspielen gibt notfalls nach.
 */
@Composable
private fun EpisodeActions(d: Detail, onPlay: () -> Unit, onPlayed: () -> Unit, onLiked: () -> Unit, onFromStart: () -> Unit, onSeries: (() -> Unit)?, onEditMeta: (() -> Unit)? = null) {
    var more by remember { mutableStateOf(false) }
    val resume = d.progress != null && !d.played
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlayButton(if (resume) "Fortsetzen" else "Abspielen", Icons.Rounded.PlayArrow, Modifier.weight(1f, fill = false).height(54.dp), onClick = onPlay)
        // Gesehen gibt es hier nicht mehr als Knopf – nur noch beim langen Drücken auf eine Folge (Serie, Startseite)
        CircleButton(if (d.liked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Merkliste", size = 48.dp, active = d.liked, tint = at.romeserver.nativ.design.WatchlistTint, onClick = onLiked)
        // zur Serie – nur wenn darunter nicht schon die Serie liegt
        onSeries?.let { CircleButton(Icons.Rounded.Tv, "Zur Serie", size = 48.dp, onClick = it) }
        val off = at.romeserver.nativ.feature.offline.LocalOffline.current
        at.romeserver.nativ.feature.offline.DownloadButton(off.mine.firstOrNull { it.id == d.id }) {
            off.ask(at.romeserver.nativ.feature.offline.DownloadAsk(d.id))
        }
        onEditMeta?.let { CircleButton(Icons.Rounded.Edit, "Angaben bearbeiten", size = 48.dp, onClick = it) }
        // (kein ⋮ mehr: „Von vorne abspielen“ liegt im Menü der Karte – gedrückt halten in „Weiter ansehen“)
    }
}
