package at.romeserver.nativ.feature.random

import at.romeserver.nativ.design.sheetBox
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.RandomItem
import at.romeserver.nativ.data.RandomPrefs
import at.romeserver.nativ.design.LocalAutoPlay
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.detail.GoldStar
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.min

/*
 * Zufall – würfeln mit Auswahl, wie in der bisherigen App: ein Blatt von unten. Erst eingrenzen (Merkliste oder ganze
 * Bibliothek, Filme/Serien, Genre, Jahrzehnt, Mindestbewertung, nur Ungesehenes), dann „Würfeln“: eine Walze aus Postern
 * läuft durch, wird langsamer und bleibt auf dem Treffer stehen. Danach Abspielen, Details, Nochmal oder Auswahl ändern.
 */

enum class RndPage { FILTER, RESULT }

@Immutable
data class RandomUi(
    val prefs: RandomPrefs = RandomPrefs(),
    val genres: List<String> = emptyList(),
    val page: RndPage = RndPage.FILTER,
    val pick: RandomItem? = null,
    /** Poster, die vor dem Treffer durch die Walze laufen */
    val reel: List<String?> = emptyList(),
    /** zählt die Würfe – jeder startet die Walze neu */
    val roll: Int = 0,
    val busy: Boolean = false,
    val none: Boolean = false,
)

/** Zustand und Würfeln (lebt in Root, solange die App läuft – die Auswahl bleibt gemerkt) */
class RandomState(private val graph: AppGraph) {
    var ui by mutableStateOf(RandomUi(prefs = read()))
        private set
    private var pool = emptyList<RandomItem>()
    private val seen = HashSet<String>()
    private var last = emptyList<RandomItem>()

    private fun read(): RandomPrefs {
        val p = graph.prefs
        val d = RandomPrefs()
        return RandomPrefs(
            src = p.getString("rnd-src", d.src) ?: d.src, type = p.getString("rnd-type", d.type) ?: d.type,
            genre = p.getString("rnd-genre", d.genre) ?: d.genre, decade = p.getString("rnd-dec", d.decade) ?: d.decade,
            minRating = p.getInt("rnd-rate", d.minRating), unplayed = p.getBoolean("rnd-un", d.unplayed),
        )
    }

    /** Blatt geht auf: immer mit der Auswahl beginnen, Genres frisch holen */
    fun opened() {
        ui = ui.copy(page = RndPage.FILTER, none = false)
        loadGenres()
    }

    fun set(p: RandomPrefs) {
        val srcChanged = p.src != ui.prefs.src
        val n = if (srcChanged) p.copy(genre = "") else p
        ui = ui.copy(prefs = n)
        pool = emptyList(); seen.clear()
        graph.prefs.edit()
            .putString("rnd-src", n.src).putString("rnd-type", n.type).putString("rnd-genre", n.genre)
            .putString("rnd-dec", n.decade).putInt("rnd-rate", n.minRating).putBoolean("rnd-un", n.unplayed).apply()
        if (srcChanged) loadGenres()
    }

    private fun loadGenres() {
        val s = graph.sessions.session.value ?: return
        val src = ui.prefs.src
        graph.scope.launch {
            val list = runCatching { graph.repo.randomGenres(s, src) }.getOrDefault(emptyList())
            if (ui.prefs.src == src) ui = ui.copy(genres = list)
        }
    }

    fun back() { ui = ui.copy(page = RndPage.FILTER, none = false) }

    fun roll() {
        if (ui.busy) return
        val s = graph.sessions.session.value ?: return
        val again = ui.page == RndPage.RESULT && ui.pick != null
        ui = ui.copy(busy = true)
        graph.scope.launch {
            val list = if (pool.size > 2) pool else runCatching { graph.repo.randomItems(s, ui.prefs) }.getOrNull().orEmpty().let { its ->
                its.filter { it.id !in seen }.ifEmpty { seen.clear(); its }          // alles schon gezeigt → wieder von vorn
            }
            val pick = list.firstOrNull()
            if (pick == null) {
                ui = ui.copy(busy = false, none = true, page = RndPage.RESULT, pick = null)
                return@launch
            }
            pool = list.drop(1)
            seen += pick.id
            // Walze: die übrigen Treffer und die zuletzt gezeigten (ohne den Treffer selbst – der kommt erst am Schluss)
            val fill = (pool + last).filter { it.id != pick.id }.distinctBy { it.id }
            last = listOf(pick) + fill.take(6)
            val urls = fill.mapNotNull { it.posterUrl }.take(8)
            // Poster vorab laden, damit die Walze nicht mit leeren Kacheln läuft (höchstens kurz warten)
            withTimeoutOrNull(if (again) 450L else 700L) {
                (listOfNotNull(pick.posterUrl, pick.backdropUrl) + urls).map { u ->
                    async {
                        runCatching { coil3.SingletonImageLoader.get(graph.platform.coil).execute(coil3.request.ImageRequest.Builder(graph.platform.coil).data(u).build()) }
                    }
                }.awaitAll()
            }
            ui = ui.copy(busy = false, none = false, page = RndPage.RESULT, pick = pick, reel = reelOf(urls, ui.pick?.posterUrl), roll = ui.roll + 1)
        }
    }

    /** vorn das Poster, das gerade steht (nichts springt), dann gemischt, nie zweimal dasselbe hintereinander */
    private fun reelOf(urls: List<String>, prev: String?): List<String?> {
        if (urls.isEmpty()) return emptyList()
        val out = ArrayList<String?>()
        out += prev ?: urls.first()
        var lastU = out.first()
        repeat(17) { i ->
            var u = urls[(i + (0 until urls.size).random()) % urls.size]
            if (u == lastU && urls.size > 1) u = urls[(urls.indexOf(u) + 1) % urls.size]
            out += u; lastU = u
        }
        return out
    }
}

private val DECADES = listOf("" to "Alle", "2020" to "2020er", "2010" to "2010er", "2000" to "2000er", "1990" to "90er", "old" to "Älter")
private val RATINGS = listOf(0 to "Alle", 6 to "★ 6+", 7 to "★ 7+", 8 to "★ 8+")
// ruhig anlaufen, schnell durchlaufen, lange ausrollen (wie bisher)
private val ReelEase = CubicBezierEasing(0.3f, 0f, 0.08f, 1f)

/**
 * Das Blatt (zustandslos, für die Bildschirmfotos). onClose: nach unten gezogen; die Seite darunter dunkelt Root ab.
 */
@Composable
fun RandomContent(
    ui: RandomUi,
    onPrefs: (RandomPrefs) -> Unit,
    onRoll: () -> Unit,
    onBack: () -> Unit,
    onPlay: (RandomItem) -> Unit,
    onDetails: (RandomItem) -> Unit,
    onClose: () -> Unit,
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scroll = rememberScrollState()
    val drop = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val shape = at.romeserver.nativ.design.sheetShape()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.sheetBox(780.dp).fillMaxWidth()
                .heightIn(max = at.romeserver.nativ.platform.screenDp().height - top - if (at.romeserver.nativ.design.Rs.layout.wide) 76.dp else 12.dp)
                .graphicsLayer { translationY = drop.value }
                .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape).background(c.bg)
                .border(1.dp, Color.White.copy(alpha = 0.06f), shape)
                // nach unten ziehen schließt (wenn ganz oben)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var dy = 0f
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                            if (!ch.pressed || ch.isConsumed) return@awaitEachGesture
                            dy += ch.positionChange().y
                            if (dy > 10.dp.toPx() && scroll.value == 0) break
                            if (abs(dy) > 10.dp.toPx() || abs(ch.positionChange().x) > 14.dp.toPx()) return@awaitEachGesture
                        }
                        var total = dy
                        verticalDrag(down.id) { ch ->
                            total += ch.positionChange().y
                            ch.consume()
                            scope.launch { drop.snapTo(total.coerceAtLeast(0f)) }
                        }
                        if (total > with(density) { 110.dp.toPx() }) onClose()
                        else scope.launch { drop.animateTo(0f, tween(240, easing = RsMotion.standard)) }
                    }
                },
        ) {
            Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.26f)))
            }
            Box(Modifier.verticalScroll(scroll).padding(bottom = bottom + 20.dp)) {
                // Auswahl ↔ Ergebnis gleiten seitlich (wie Bereiche der Einstellungen); die Höhe gleitet mit
                AnimatedContent(
                    targetState = ui.page,
                    transitionSpec = {
                        val d = if (targetState == RndPage.RESULT) 1 else -1
                        (slideInHorizontally(tween(340, easing = RsMotion.sheet)) { w -> d * w * 2 / 5 } + fadeIn(tween(240))) togetherWith
                            (slideOutHorizontally(tween(300, easing = RsMotion.sheet)) { w -> -d * w / 4 } + fadeOut(tween(200)))
                    },
                    label = "zufall",
                ) { page ->
                    if (page == RndPage.FILTER) FilterPage(ui, onPrefs, onRoll)
                    else if (ui.none || ui.pick == null) NonePage(onBack)
                    else ResultPage(ui, ui.pick, onRoll, onBack, onPlay, onDetails)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterPage(ui: RandomUi, onPrefs: (RandomPrefs) -> Unit, onRoll: () -> Unit) {
    val c = Rs.colors
    val p = ui.prefs
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 2.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(c.accentFill), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Casino, null, tint = Color.White, modifier = Modifier.size(25.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                RsText("Zufall", Rs.type.sectionTitle.copy(fontSize = 21.sp), c.text)
                RsText("Filter wählen, dann würfeln.", Rs.type.body.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2)
            }
        }
        Group("Aus") {
            Chips(listOf("wl" to "Merkliste", "lib" to "Ganze Bibliothek"), p.src) { onPrefs(p.copy(src = it)) }
        }
        Group("Was") {
            Chips(listOf("all" to "Alles", "Movie" to "Filme", "Series" to "Serien"), p.type) { onPrefs(p.copy(type = it)) }
        }
        Group("Genre") {
            // eine Zeile zum Wischen, die bis an den Rand läuft
            val genres = listOf("") + (if (p.genre.isNotEmpty() && p.genre !in ui.genres) listOf(p.genre) else emptyList()) + ui.genres
            val st = rememberLazyListState()
            LazyRow(
                Modifier.padding(horizontal = 0.dp).layoutBleed(20.dp), state = st,
                contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(genres, key = { it }) { g -> Chip(if (g.isEmpty()) "Alle" else g, g == p.genre) { onPrefs(p.copy(genre = g)) } }
            }
        }
        Group("Jahre") { Chips(DECADES, p.decade) { onPrefs(p.copy(decade = it)) } }
        Group("Bewertung") { Chips(RATINGS.map { it.first.toString() to it.second }, p.minRating.toString()) { onPrefs(p.copy(minRating = it.toInt())) } }
        // Nur Ungesehenes
        Row(
            Modifier.padding(top = 4.dp, bottom = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.18f))
                .rsPressable { onPrefs(p.copy(unplayed = !p.unplayed)) }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                RsText("Nur Ungesehenes", Rs.type.button.copy(fontSize = 15.5.sp), c.text)
                RsText("Schon Gesehenes bleibt draußen", Rs.type.body.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 2.dp))
            }
            Switch(p.unplayed)
        }
        BigButton(Icons.Rounded.Casino, "Würfeln", busy = ui.busy, shake = ui.busy, onClick = onRoll)
    }
}

/** Gruppe mit kleiner Überschrift in Großbuchstaben */
@Composable
private fun Group(label: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(bottom = 16.dp)) {
        RsText(label.uppercase(), Rs.type.label.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp), Rs.colors.textDim, Modifier.padding(bottom = 8.dp))
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(opts: List<Pair<String, String>>, cur: String, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        opts.forEach { (v, label) -> Chip(label, v == cur) { onPick(v) } }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Box(
        Modifier.height(36.dp).clip(CircleShape).background(if (on) c.accent.copy(alpha = 0.22f) else c.button).rsPressable(onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { RsText(label, Rs.type.button.copy(fontSize = 14.sp), if (on) c.accentText else c.textDim) }
}

@Composable
private fun Switch(on: Boolean) {
    val c = Rs.colors
    val x by animateFloatAsState(if (on) 1f else 0f, tween(220, easing = CubicBezierEasing(0.3f, 0.7f, 0.3f, 1f)), label = "an")
    Box(Modifier.width(46.dp).height(28.dp).clip(CircleShape).background(androidx.compose.ui.graphics.lerp(Color(0xFF4A4C55), c.accentFill, x))) {
        Box(Modifier.offset(x = 3.dp + 18.dp * x, y = 3.dp).size(22.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White))
    }
}

/** Großer Knopf in der Akzentfarbe (Würfeln, Abspielen); beim Würfeln wackelt der Würfel */
@Composable
private fun BigButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, busy: Boolean = false, shake: Boolean = false, onClick: () -> Unit) {
    val c = Rs.colors
    val t = rememberInfiniteTransition(label = "würfel")
    val r by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(keyframes { durationMillis = 500; -18f at 125; 18f at 375; 0f at 500 }, RepeatMode.Restart),
        label = "r",
    )
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(c.accentFill)
            .graphicsLayer { alpha = if (busy) 0.6f else 1f }.rsPressable { if (!busy) onClick() },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = if (shake) r else 0f })
        Spacer(Modifier.width(8.dp))
        RsText(label, Rs.type.button.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), Color.White)
    }
}

@Composable
private fun SecondButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, filled: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Rs.colors
    Row(
        modifier.height(if (filled) 52.dp else 44.dp).clip(RoundedCornerShape(16.dp)).background(if (filled) c.button else Color.Transparent)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }.rsPressable { if (enabled) onClick() }.padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (filled) c.text else c.textDim, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        RsText(label, Rs.type.button.copy(fontSize = 15.sp), if (filled) c.text else c.textDim)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultPage(ui: RandomUi, it: RandomItem, onRoll: () -> Unit, onBack: () -> Unit, onPlay: (RandomItem) -> Unit, onDetails: (RandomItem) -> Unit) {
    val c = Rs.colors
    val auto = LocalAutoPlay.current
    val haptic = LocalHapticFeedback.current
    // läuft die Walze? Dann Platzhalter statt Angaben (gleiche Höhe – nichts springt)
    // je Wurf neu (sonst stünde der neue Treffer ein Bild lang schon fertig da, bevor die Walze anläuft)
    val still = !auto || ui.reel.isEmpty()
    val target = ui.reel.size.toFloat()
    var landed by remember(ui.roll) { mutableStateOf(still) }
    val pos = remember(ui.roll) { Animatable(if (still) target else 0f) }
    val pulse = remember { Animatable(1f) }
    val glow = remember { Animatable(0f) }
    val shown = remember(ui.roll) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(ui.roll) {
        if (still) return@LaunchedEffect
        pos.animateTo(target, tween(2700, easing = ReelEase))
        landed = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        launch { pulse.animateTo(1.06f, tween(210, easing = CubicBezierEasing(0.3f, 0.7f, 0.3f, 1f))); pulse.animateTo(1f, tween(310)) }
        launch { glow.snapTo(0f); glow.animateTo(1f, tween(160)); glow.animateTo(0f, tween(940)) }
        shown.animateTo(1f, tween(420, easing = RsMotion.enter))
    }
    Column(Modifier.fillMaxWidth()) {
        // Bühne: Hintergrundbild oben (blendet beim Treffer ein), Walze in der Mitte
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val tw = min(maxWidth.value * 0.46f, 180f).dp
            val h = tw * 1.5f
            val center = maxWidth / 2
            Box(Modifier.matchParentSize().graphicsLayer { alpha = 0.42f * shown.value }) {
                RsImage(it.backdropUrl, Modifier.fillMaxSize(), ground = false)
                // oben und unten weich in den Grund – keine harte Kante unter dem Griff
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to c.bg, 0.16f to Color.Transparent, 0.4f to Color.Transparent, 1f to c.bg)))
            }
            Box(
                Modifier.fillMaxWidth().height(h + 40.dp)
                    // an den Rändern weich ausblenden
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.18f to Color.Black, 0.82f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                    },
            ) {
                val tiles = ui.reel + it.posterUrl + ui.reel.take(2)
                val step = tw * 1.1f
                tiles.forEachIndexed { i, u ->
                    val d = i - pos.value
                    if (abs(d) > 2.6f) return@forEachIndexed
                    val cl = min(abs(d), 1.4f)
                    val hit = i == ui.reel.size && landed
                    Box(
                        Modifier.offset(x = center - tw / 2 + step * d, y = 20.dp).width(tw).height(h)
                            .graphicsLayer {
                                val s = (1f - cl * 0.17f) * (if (hit) pulse.value else 1f)
                                scaleX = s; scaleY = s
                                alpha = 1f - min(abs(d), 1f) * 0.55f
                            },
                    ) {
                        Box(Modifier.fillMaxSize().shadow(18.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(c.surface)) {
                            RsImage(u, Modifier.fillMaxSize())
                            if (u == null && i == ui.reel.size) {
                                RsText(it.title, Rs.type.button, c.text, Modifier.align(Alignment.Center).padding(12.dp), maxLines = 4, align = TextAlign.Center)
                            }
                        }
                        if (hit && glow.value > 0f) {
                            Box(Modifier.fillMaxSize().graphicsLayer { alpha = glow.value }.border(2.dp, c.accent, RoundedCornerShape(14.dp)))
                        }
                    }
                }
            }
        }
        // Angaben: Titel, Infozeile, Genres, drei Zeilen Text – feste Form, damit das Blatt bei jedem Wurf gleich hoch bleibt
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 16.dp)) {
            Column(Modifier.fillMaxWidth().graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 6.dp.toPx() }, horizontalAlignment = Alignment.CenterHorizontally) {
                RsText(it.title, Rs.type.sectionTitle.copy(fontSize = 21.sp, lineHeight = 26.sp), c.text, align = TextAlign.Center)
                Row(Modifier.padding(top = 6.dp).height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    val meta = Rs.type.body.copy(fontSize = 14.sp, lineHeight = 18.sp)
                    val parts = ArrayList<@Composable () -> Unit>()
                    it.year?.let { y -> parts += { RsText(y.toString(), meta, c.textDim) } }
                    it.rating?.let { r ->
                        parts += {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(GoldStar, null, tint = Color.Unspecified, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                RsText(String.format(java.util.Locale.US, "%.1f", r), meta, c.textDim)
                            }
                        }
                    }
                    it.extent?.let { e -> parts += { RsText(e, meta, c.textDim) } }
                    it.official?.let { o -> parts += { RsText(o, meta, c.textDim) } }
                    parts.forEachIndexed { i, p -> if (i > 0) RsText(" · ", meta, c.textDim); p() }
                }
                FlowRow(Modifier.padding(top = 10.dp).height(24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    it.genres.forEach { g ->
                        Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.07f)).padding(horizontal = 10.dp, vertical = 3.dp)) {
                            RsText(g, Rs.type.cardSub.copy(fontSize = 12.5.sp, lineHeight = 17.sp), c.textDim)
                        }
                    }
                }
                Box(Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = (14.5f * 1.45f * 3).dp)) {
                    it.overview?.let { o -> RsText(o, Rs.type.body.copy(fontSize = 14.5.sp, lineHeight = 21.sp), c.textDim, maxLines = 3) }
                }
            }
            if (shown.value < 1f) Skeleton(Modifier.matchParentSize().graphicsLayer { alpha = 1f - shown.value })
        }
        // Knöpfe: Abspielen · Details, darunter Nochmal · Auswahl ändern (während die Walze läuft gedämpft)
        Column(Modifier.padding(horizontal = 20.dp).graphicsLayer { alpha = if (landed && !ui.busy) 1f else 0.45f }) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(Icons.Rounded.PlayArrow, "Abspielen", Modifier.weight(1.4f)) { if (landed) onPlay(it) }
                SecondButton(Icons.Outlined.Info, "Details", Modifier.weight(1f)) { if (landed) onDetails(it) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                SecondButton(Icons.Rounded.Refresh, "Nochmal", filled = false, enabled = landed && !ui.busy, onClick = onRoll)
                Spacer(Modifier.width(6.dp))
                SecondButton(Icons.Rounded.Tune, "Auswahl ändern", filled = false, enabled = landed, onClick = onBack)
            }
        }
    }
}

/** Platzhalter für die Angaben, solange die Walze läuft (gleiche Form wie der Text, ruhiger Schimmer) */
@Composable
private fun Skeleton(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "schimmer")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "x")
    val auto = LocalAutoPlay.current
    val brush = Brush.horizontalGradient(
        0f to Color.White.copy(alpha = 0.06f), ((if (auto) x else 0.5f)).coerceIn(0f, 1f) to Color.White.copy(alpha = 0.13f), 1f to Color.White.copy(alpha = 0.06f),
    )
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 2.dp).fillMaxWidth(0.55f).height(22.dp).clip(RoundedCornerShape(8.dp)).background(brush))
        Box(Modifier.padding(top = 10.dp).fillMaxWidth(0.4f).height(13.dp).clip(RoundedCornerShape(7.dp)).background(brush))
        Box(Modifier.padding(top = 12.dp).fillMaxWidth(0.46f).height(22.dp).clip(CircleShape).background(brush))
        Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(brush))
        Box(Modifier.padding(top = 9.dp).fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(brush))
        Box(Modifier.padding(top = 9.dp).fillMaxWidth(0.62f).align(Alignment.Start).height(12.dp).clip(RoundedCornerShape(6.dp)).background(brush))
    }
}

@Composable
private fun NonePage(onBack: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.SearchOff, null, tint = c.textDim, modifier = Modifier.size(40.dp))
        RsText("Nichts gefunden", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text, Modifier.padding(top = 12.dp))
        RsText("Mit dieser Auswahl passt kein Titel.", Rs.type.body, c.textDim, Modifier.padding(top = 6.dp), maxLines = 3, align = TextAlign.Center)
        SecondButton(Icons.Rounded.Tune, "Auswahl ändern", Modifier.padding(top = 20.dp), onClick = onBack)
    }
}

/** Zeile läuft über das Seitenpolster hinaus bis an den Rand des Blatts */
private fun Modifier.layoutBleed(by: androidx.compose.ui.unit.Dp): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val extra = (by * 2).roundToPx()
        val p = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra, minWidth = constraints.minWidth + extra))
        layout(constraints.maxWidth, p.height) { p.place(-by.roundToPx(), 0) }
    },
)

/** Kind des Treffers – für Root (Details: Film/Serie öffnen) */
fun RandomItem.isSeries() = kind == Kind.SERIES
