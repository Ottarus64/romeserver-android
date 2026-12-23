package at.romeserver.nativ.feature.random

import at.romeserver.nativ.design.PickPill
import androidx.compose.foundation.layout.widthIn
import kotlinx.coroutines.ensureActive
import at.romeserver.nativ.design.sheetBox
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SearchOff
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
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.AppGraph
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
 * Zufall – ein Blatt von unten, alles auf einen Blick: oben die Auswahl als kleine Knöpfe, in der Mitte die Bühne mit den
 * Postern, die gerade in Frage kommen (und wie viele es sind), unten „Würfeln“. Beim Würfeln laufen genau diese Poster als
 * Walze durch und bleiben auf dem Treffer stehen; Abspielen, Details und „Nochmal“ erscheinen an derselben Stelle.
 * Nichts wechselt die Seite, das Blatt bleibt immer gleich hoch.
 */

@Immutable
data class RandomUi(
    val prefs: RandomPrefs = RandomPrefs(),
    val genres: List<String> = emptyList(),
    /** wie viele Titel zur Auswahl passen (null = wird gerade gezählt) */
    val count: Int? = null,
    val pick: RandomItem? = null,
    /** alle Poster der Walze von links nach rechts; [hit] steht am Ende in der Mitte. Ruhend: fünf, hit = 2 */
    val strip: List<String?> = emptyList(),
    val hit: Int = 2,
    /** zählt die Würfe – jeder startet die Walze neu (0 = noch nicht gewürfelt) */
    val roll: Int = 0,
    val busy: Boolean = false,
)

/** Zustand und Würfeln (lebt in Root, solange die App läuft – die Auswahl bleibt gemerkt) */
class RandomState(private val graph: AppGraph) {
    var ui by mutableStateOf(RandomUi(prefs = read()))
        private set
    private var pool = emptyList<RandomItem>()
    private val seen = HashSet<String>()
    private var look: kotlinx.coroutines.Job? = null

    private fun read(): RandomPrefs {
        val p = graph.prefs
        val d = RandomPrefs()
        return RandomPrefs(
            src = p.getString("rnd-src", d.src) ?: d.src, type = p.getString("rnd-type", d.type) ?: d.type,
            genre = p.getString("rnd-genre", d.genre) ?: d.genre, decade = p.getString("rnd-dec", d.decade) ?: d.decade,
            minRating = p.getInt("rnd-rate", d.minRating), unplayed = p.getBoolean("rnd-un", d.unplayed),
        )
    }

    /** Blatt geht auf: Auswahl wie zuletzt, Poster und Zahl frisch */
    fun opened() {
        ui = ui.copy(pick = null, busy = false, count = null)
        loadGenres(); preview()
    }

    fun set(p: RandomPrefs) {
        if (ui.busy) return
        val srcChanged = p.src != ui.prefs.src
        val n = if (srcChanged) p.copy(genre = "") else p
        ui = ui.copy(prefs = n, pick = null, count = null)
        seen.clear()
        graph.prefs.edit()
            .putString("rnd-src", n.src).putString("rnd-type", n.type).putString("rnd-genre", n.genre)
            .putString("rnd-dec", n.decade).putInt("rnd-rate", n.minRating).putBoolean("rnd-un", n.unplayed).apply()
        if (srcChanged) loadGenres()
        preview()
    }

    private fun loadGenres() {
        val s = graph.sessions.session.value ?: return
        val src = ui.prefs.src
        graph.scope.launch {
            val list = runCatching { graph.repo.randomGenres(s, src) }.getOrDefault(emptyList())
            if (ui.prefs.src == src) ui = ui.copy(genres = list)
        }
    }

    /** was in Frage kommt: Zahl und fünf Poster für die Bühne (die alten bleiben stehen, bis die neuen da sind) */
    private fun preview() {
        val s = graph.sessions.session.value ?: return
        look?.cancel()
        pool = emptyList()
        val p = ui.prefs
        look = graph.scope.launch {
            val (l, n) = runCatching { graph.repo.randomItems(s, p) }.getOrNull() ?: return@launch
            load(l.take(5).mapNotNull { it.posterUrl }, 500)
            ensureActive()
            if (ui.prefs != p || ui.busy) return@launch
            pool = l
            val u = l.map { it.posterUrl }
            // die Mitte zuerst, dann nach außen – bei wenigen Titeln bleiben die Ränder leer
            ui = ui.copy(count = n, strip = listOf(u.getOrNull(3), u.getOrNull(1), u.getOrNull(0), u.getOrNull(2), u.getOrNull(4)), hit = 2, roll = 0)
        }
    }

    /** Poster vorab laden, damit die Walze nicht mit leeren Kacheln läuft (höchstens kurz warten) */
    private suspend fun load(urls: List<String>, ms: Long) {
        withTimeoutOrNull(ms) {
            kotlinx.coroutines.coroutineScope {
                urls.map { u -> async { runCatching { coil3.SingletonImageLoader.get(graph.platform.coil).execute(coil3.request.ImageRequest.Builder(graph.platform.coil).data(u).build()) } } }.awaitAll()
            }
        }
    }

    fun roll() {
        if (ui.busy || ui.count == 0) return
        val s = graph.sessions.session.value ?: return
        look?.cancel()
        ui = ui.copy(busy = true)
        graph.scope.launch {
            var left = pool.filter { it.id !in seen }
            var n = ui.count
            if (left.size < 3) runCatching { graph.repo.randomItems(s, ui.prefs) }.getOrNull()?.let { (l, c) ->
                n = c
                left = (left + l.filter { it.id !in seen }).distinctBy { it.id }.ifEmpty { seen.clear(); l }     // alles schon gezeigt → wieder von vorn
            }
            // nicht zweimal hintereinander derselbe, solange es andere gibt
            val pick = left.firstOrNull { it.id != ui.pick?.id } ?: left.firstOrNull()
            if (pick == null) { ui = ui.copy(busy = false, count = n ?: 0, pick = null); return@launch }
            pool = left - pick
            seen += pick.id
            val urls = (left.filter { it.id != pick.id }.mapNotNull { it.posterUrl } + ui.strip.filterNotNull()).filter { it != pick.posterUrl }.distinct().take(8)
            load(listOfNotNull(pick.posterUrl, pick.backdropUrl) + urls, 600)
            val (strip, hit) = stripOf(ui.strip.drop(ui.hit - 2).take(5), urls, pick.posterUrl)
            ui = ui.copy(busy = false, count = n ?: ui.count, pick = pick, strip = strip, hit = hit, roll = ui.roll + 1)
        }
    }
}

/**
 * Walze: vorn genau die fünf Poster, die gerade zu sehen sind (so springt beim Start nichts), dann gemischt – nie zweimal
 * dasselbe hintereinander –, der Treffer, und rechts daneben noch zwei. Gibt die Reihe und die Stelle des Treffers.
 */
internal fun stripOf(now: List<String?>, urls: List<String>, pick: String?): Pair<List<String?>, Int> {
    val out = ArrayList<String?>(now)
    while (out.size < 5) out += null
    if (urls.isEmpty()) return (out + pick) to out.size
    fun next(i: Int) {
        var u = urls[(i + urls.indices.random()) % urls.size]
        if (u == out.last() && urls.size > 1) u = urls[(urls.indexOf(u) + 1) % urls.size]
        out += u
    }
    repeat(13) { next(it) }
    out += pick
    val hit = out.lastIndex
    repeat(2) { next(it) }
    return out to hit
}

private val SRC = listOf("wl" to "Merkliste", "lib" to "Ganze Bibliothek")
private val TYPE = listOf("all" to "Filme und Serien", "Movie" to "Filme", "Series" to "Serien")
private val DECADES = listOf("" to "Alle Jahre", "2020" to "2020er", "2010" to "2010er", "2000" to "2000er", "1990" to "90er", "old" to "Älter")
private val RATINGS = listOf("0" to "Jede Bewertung", "6" to "★ 6+", "7" to "★ 7+", "8" to "★ 8+")
// ruhig anlaufen, schnell durchlaufen, lange ausrollen (wie bisher)
private val ReelEase = CubicBezierEasing(0.3f, 0f, 0.08f, 1f)

/**
 * Das Blatt (zustandslos, für die Bildschirmfotos). onClose: nach unten gezogen; die Seite darunter dunkelt Root ab.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RandomContent(
    ui: RandomUi,
    onPrefs: (RandomPrefs) -> Unit,
    onRoll: () -> Unit,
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
    val haptic = LocalHapticFeedback.current

    // ---- Ablauf eines Wurfs
    val still = !LocalAutoPlay.current || ui.roll == 0
    var landed by remember(ui.roll) { mutableStateOf(still) }
    val pos = remember(ui.roll) { Animatable(if (still) ui.hit.toFloat() else 2f) }
    val pulse = remember { Animatable(1f) }
    val glow = remember { Animatable(0f) }
    // 0 = Angaben unsichtbar, 1 = Treffer steht da
    val shown = remember(ui.roll) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(ui.roll) {
        if (still) return@LaunchedEffect
        pos.animateTo(ui.hit.toFloat(), tween(2500, easing = ReelEase))
        landed = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        launch { pulse.animateTo(1.06f, tween(210, easing = CubicBezierEasing(0.3f, 0.7f, 0.3f, 1f))); pulse.animateTo(1f, tween(310)) }
        launch { glow.snapTo(0f); glow.animateTo(1f, tween(160)); glow.animateTo(0f, tween(940)) }
        shown.animateTo(1f, tween(420, easing = RsMotion.enter))
    }
    val pick = ui.pick
    val done = pick != null && landed && !ui.busy
    // Würfel über der Mitte, solange nichts gezogen ist – beim Start der Walze geht er weg
    val veil by animateFloatAsState(if (pick == null) 1f else 0f, tween(260), label = "schleier")

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier.sheetBox(780.dp).fillMaxWidth()
                .heightIn(max = at.romeserver.nativ.platform.screenDp().height - top - if (Rs.layout.wide) 76.dp else 12.dp)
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
            // Szenenbild des Treffers füllt den oberen Teil des Blatts und läuft weich in den Grund
            if (pick?.backdropUrl != null) Box(Modifier.fillMaxWidth().height(470.dp).graphicsLayer { alpha = 0.5f * (if (ui.roll == 0) 1f else shown.value) }) {
                RsImage(pick.backdropUrl, Modifier.fillMaxSize(), ground = false)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to c.bg.copy(alpha = 0.55f), 0.35f to c.bg.copy(alpha = 0.15f), 1f to c.bg)))
            }
            Column(Modifier.verticalScroll(scroll).padding(bottom = bottom + 20.dp)) {
                Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(at.romeserver.nativ.design.gripTint(0.26f)))
                }
                Header(ui)
                Filters(ui, onPrefs)
                Stage(ui, pos.value, landed, pulse.value, glow.value, veil, onRoll)
                // feste Höhe: das Blatt springt nicht, egal wie lang der Text ist
                Box(Modifier.fillMaxWidth().height(152.dp).padding(horizontal = 24.dp), contentAlignment = Alignment.TopCenter) {
                    if (pick != null) Info(pick, Modifier.graphicsLayer { val v = if (ui.roll == 0) 1f else shown.value; alpha = v; translationY = (1f - v) * 6.dp.toPx() })
                    else Hint(ui, Modifier.graphicsLayer { alpha = veil }) { onPrefs(RandomPrefs(src = "lib")) }
                }
                AnimatedContent(
                    pick != null, Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(140)) }, label = "knöpfe",
                ) { has ->
                    if (!has) BigButton(Icons.Rounded.Casino, "Würfeln", busy = ui.busy || ui.count == 0, shake = ui.busy, onClick = onRoll)
                    else Row(Modifier.graphicsLayer { alpha = if (done) 1f else 0.45f }, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        BigButton(Icons.Rounded.PlayArrow, "Abspielen", Modifier.weight(1f)) { if (done) pick?.let(onPlay) }
                        at.romeserver.nativ.design.CircleButton(Icons.Outlined.Info, "Details", size = 52.dp) { if (done) pick?.let(onDetails) }
                        at.romeserver.nativ.design.CircleButton(Icons.Rounded.Casino, "Nochmal würfeln", size = 52.dp) { if (done) onRoll() }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(ui: RandomUi) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp), verticalAlignment = Alignment.Bottom) {
        RsText("Zufall", Rs.type.pageTitle.copy(fontSize = 26.sp, lineHeight = 30.sp), c.text, Modifier.weight(1f))
        AnimatedContent(ui.count, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "zahl") { n ->
            RsText(when (n) { null -> " "; 1 -> "1 Titel passt"; else -> "$n Titel passen" }, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 20.sp), c.textDim)
        }
    }
}

/** die Auswahl: was gilt, steht im Knopf; wer nichts eingrenzt, sieht nur ruhige graue Knöpfe */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(ui: RandomUi, onPrefs: (RandomPrefs) -> Unit) {
    val p = ui.prefs
    fun name(l: List<Pair<String, String>>, k: String, none: String? = null) = if (none != null && (k.isEmpty() || k == "0")) none else l.firstOrNull { it.first == k }?.second ?: k
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PickPill(name(SRC, p.src), p.src == "wl", SRC, p.src) { onPrefs(p.copy(src = it)) }
        PickPill(name(TYPE, p.type), p.type != "all", TYPE, p.type) { onPrefs(p.copy(type = it)) }
        val genres = (if (p.genre.isNotEmpty() && p.genre !in ui.genres) listOf(p.genre) else emptyList()) + ui.genres
        PickPill(p.genre.ifEmpty { "Genre" }, p.genre.isNotEmpty(), listOf("" to "Alle Genres") + genres.map { it to it }, p.genre) { onPrefs(p.copy(genre = it)) }
        PickPill(name(DECADES, p.decade, "Jahre"), p.decade.isNotEmpty(), DECADES, p.decade) { onPrefs(p.copy(decade = it)) }
        PickPill(name(RATINGS, p.minRating.toString(), "Bewertung"), p.minRating > 0, RATINGS, p.minRating.toString()) { onPrefs(p.copy(minRating = it.toInt())) }
        at.romeserver.nativ.design.Chip("Ungesehen", p.unplayed) { onPrefs(p.copy(unplayed = !p.unplayed)) }
    }
}

/** Bühne: die Poster nebeneinander, das mittlere groß; während des Wurfs laufen sie durch */
@Composable
private fun Stage(ui: RandomUi, pos: Float, landed: Boolean, pulse: Float, glow: Float, veil: Float, onRoll: () -> Unit) {
    val c = Rs.colors
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val tw = min(maxWidth.value * 0.44f, 184f).dp
        val h = tw * 1.5f
        val center = maxWidth / 2
        Box(
            Modifier.fillMaxWidth().height(h + 40.dp)
                // an den Rändern weich ausblenden
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.16f to Color.Black, 0.84f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
        ) {
            val step = tw * 1.1f
            // von außen nach innen zeichnen: die Mitte liegt oben
            ui.strip.indices.filter { abs(it - pos) <= 2.6f }.sortedByDescending { abs(it - pos) }.forEach { i ->
                val u = ui.strip[i]
                val d = i - pos
                val near = min(abs(d), 1.4f)
                val hit = i == ui.hit && landed && ui.pick != null
                if (u == null && !hit) return@forEach
                androidx.compose.runtime.key(i) {
                    Box(
                        Modifier.offset(x = center - tw / 2 + step * d, y = 18.dp).width(tw).height(h)
                            .graphicsLayer {
                                val s = (1f - near * 0.17f) * (if (hit) pulse else 1f)
                                scaleX = s; scaleY = s
                                alpha = 1f - min(abs(d), 1f) * 0.55f
                            },
                    ) {
                        Box(Modifier.fillMaxSize().shadow(18.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(c.surface)) {
                            RsImage(u, Modifier.fillMaxSize())
                            if (u == null) RsText(ui.pick?.title.orEmpty(), Rs.type.button, c.text, Modifier.align(Alignment.Center).padding(12.dp), maxLines = 4, align = TextAlign.Center)
                        }
                        if (hit && glow > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = glow }.border(2.dp, c.accent, RoundedCornerShape(14.dp)))
                    }
                }
            }
            // noch nichts gezogen: die Mitte ist verdeckt, der Würfel lädt zum Antippen ein
            if (veil > 0f && ui.count != 0) Box(
                Modifier.offset(x = center - tw / 2, y = 18.dp).width(tw).height(h).graphicsLayer { alpha = veil }.clip(RoundedCornerShape(14.dp))
                    .background(c.surface.copy(alpha = 0.86f)).border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp)).rsPressable { if (ui.pick == null) onRoll() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Casino, "Würfeln", tint = c.accentText, modifier = Modifier.size(64.dp)) }
            if (ui.count == 0) Icon(Icons.Rounded.SearchOff, null, tint = c.textDim, modifier = Modifier.align(Alignment.Center).size(56.dp))
        }
    }
}

@Composable
private fun Hint(ui: RandomUi, modifier: Modifier, onReset: () -> Unit) {
    val c = Rs.colors
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (ui.count == 0) {
            RsText("Dazu passt gerade nichts", Rs.type.sectionTitle.copy(fontSize = 21.sp, lineHeight = 26.sp), c.text, Modifier.padding(top = 10.dp), align = TextAlign.Center)
            RsText("Auswahl zurücksetzen", Rs.type.button, c.accentText, Modifier.padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).rsPressable(onReset).padding(horizontal = 12.dp, vertical = 8.dp))
        } else {
            RsText("Was läuft heute?", Rs.type.sectionTitle.copy(fontSize = 21.sp, lineHeight = 26.sp), c.text, Modifier.padding(top = 10.dp), align = TextAlign.Center)
            RsText("Grenz ein, worauf du Lust hast, oder lass den Würfel ganz allein entscheiden.", Rs.type.body.copy(fontSize = 15.sp, lineHeight = 21.sp), c.textDim, Modifier.padding(top = 6.dp).widthIn(max = 360.dp), maxLines = 3, align = TextAlign.Center)
        }
    }
}

/** Titel, Infozeile, Genres, zwei Zeilen Text */
@Composable
private fun Info(it: RandomItem, modifier: Modifier) {
    val c = Rs.colors
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        RsText(it.title, Rs.type.sectionTitle.copy(fontSize = 22.sp, lineHeight = 27.sp), c.text, Modifier.padding(top = 8.dp), align = TextAlign.Center)
        Row(Modifier.padding(top = 5.dp).height(20.dp), verticalAlignment = Alignment.CenterVertically) {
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
            parts.forEachIndexed { i, p -> if (i > 0) RsText("  ·  ", meta, c.textDim); p() }
        }
        if (it.genres.isNotEmpty()) RsText(it.genres.joinToString(" • "), Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.accentText, Modifier.padding(top = 5.dp))
        it.overview?.let { o -> RsText(o, Rs.type.body.copy(fontSize = 15.sp, lineHeight = 21.sp), c.textDim, Modifier.padding(top = 9.dp).widthIn(max = 560.dp), maxLines = 2, align = TextAlign.Center) }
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
        modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(c.accentFill)
            .graphicsLayer { alpha = if (busy) 0.6f else 1f }.rsPressable { if (!busy) onClick() },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Rs.colors.onAccent, modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = if (shake) r else 0f })
        Spacer(Modifier.width(8.dp))
        RsText(label, Rs.type.button.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), Rs.colors.onAccent)
    }
}
