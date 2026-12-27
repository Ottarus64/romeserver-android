package at.romeserver.nativ.feature.home

import kotlin.math.floor
import kotlin.math.ceil
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.data.SpotItem
import at.romeserver.nativ.design.LocalAutoPlay
import at.romeserver.nativ.design.LocalPlayWarm
import at.romeserver.nativ.design.LocalPrefetch
import at.romeserver.nativ.design.MetaRow
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsFont
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.imageQuality
import at.romeserver.nativ.design.rsPressable
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val STEPS = 80
private const val STEP_MS = 100L

/**
 * Ablauf des breiten Startbilds. Das nächste Bild liegt schon fertig unter dem gezeigten: Laden, Entpacken und der Weg in
 * die Grafikkarte passieren, während nichts sich bewegt. Beim Wechsel ändern sich nur noch Deckkraft und Größe.
 */
class SpotStage internal constructor(private val n: Int, start: Int) {
    var cur by mutableIntStateOf(start)
        private set
    var next by mutableIntStateOf((start + 1) % n)
        private set
    /** Weg vom gezeigten zum nächsten, 0…1 (nur beim Zeichnen lesen, nie beim Aufbauen) */
    var t by mutableFloatStateOf(0f)
        private set
    var moving by mutableStateOf(false)
        private set
    /** wohin es gehen soll; schnelle Klicks zählen zusammen und werden in einem Wechsel erledigt */
    var want by mutableIntStateOf(start)
        private set
    val ready = mutableStateMapOf<Int, Boolean>()

    fun step(d: Int) { want = ((want + d) % n + n) % n }
    fun to(i: Int) { want = i }

    suspend fun run(onShown: (Int) -> Unit) {
        while (true) {
            snapshotFlow { want != cur }.first { it }
            val go = want
            next = go
            withTimeoutOrNull(900) { snapshotFlow { ready[go] == true }.first { it } }
            // einmal darunter gezeichnet haben, bevor etwas gleitet
            withFrameNanos { }; withFrameNanos { }
            moving = true
            meter?.invoke(true)
            animate(0f, 1f, animationSpec = tween(720, easing = RsMotion.standard)) { v, _ -> t = v }
            Snapshot.withMutableSnapshot { cur = go; t = 0f; moving = false; next = (go + 1) % n }
            meter?.invoke(false)
            onShown(go)
        }
    }

    /** nur zum Messen (--debug): Wechsel beginnt/endet */
    companion object { var meter: ((Boolean) -> Unit)? = null }

    fun textAlpha(i: Int): Float = if (i == cur) (1f - t * 2.4f).coerceIn(0f, 1f) else if (moving) ((t - 0.45f) / 0.55f).coerceIn(0f, 1f) else 0f
    fun near(i: Int): Float = if (i == cur) 1f - t else if (moving && i == next) t else 0f
}

/**
 * Startbild am Rechner (Startseite und Anfragen): Bild randlos, links ein dunkler Verlauf, darauf Logo, Angaben, drei
 * Zeilen Inhalt; die zwei Knöpfe bleiben beim Wechsel stehen. [label]: kleine Zeile darüber (z. B. warum empfohlen).
 */
@Composable
internal fun WideSpotlight(
    items: List<SpotItem>, height: Dp, onOpen: (SpotItem) -> Unit, onPlay: (SpotItem) -> Unit, modifier: Modifier,
    action: ImageVector, actionLabel: String, warm: Boolean, onSettle: ((SpotItem) -> Unit)?, label: (SpotItem) -> String?,
) {
    val n = items.size
    var saved by rememberSaveable { mutableIntStateOf(0) }
    // Ändert sich die Liste (am anderen Gerät weitergeschaut), bleibt der gezeigte Titel stehen
    val last = remember { arrayOfNulls<String>(1) }
    val st = remember(items.map { it.id }) { SpotStage(n, items.indexOfFirst { it.id == last[0] }.let { if (it >= 0) it else saved % n }) }
    val auto = LocalAutoPlay.current && LocalSpotAuto.current
    val cur = items[st.cur]
    androidx.compose.runtime.SideEffect { last[0] = cur.id }
    // Balken im aktiven Punkt: zehnmal je Sekunde reicht (gut einen drittel Bildpunkt je Schritt), dazwischen ruht die Seite
    var prog by remember { mutableFloatStateOf(if (auto) 0f else 1f) }
    if (n > 1) {
        LaunchedEffect(st) { st.run { saved = it } }
        if (auto) LaunchedEffect(st, st.cur, st.want) {
            prog = 0f
            if (st.want != st.cur) return@LaunchedEffect
            for (k in 1..STEPS) { delay(STEP_MS); prog = k / STEPS.toFloat() }
            st.step(1)
        }
    }
    val pre = LocalPrefetch.current
    val playWarm = LocalPlayWarm.current
    LaunchedEffect(cur.id) {
        delay(1_200)
        onSettle?.invoke(cur)
        if (!warm) return@LaunchedEffect
        pre(MediaCard(id = cur.id, title = cur.title, backdropUrl = cur.backdropUrl, logoUrl = cur.logoUrl))
        delay(1_800)
        playWarm(cur.play ?: cur.id)
    }

    val bg = Rs.colors.bg
    val pad = Rs.layout.pad
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val shown = if (st.next == st.cur) listOf(st.cur) else listOf(st.next, st.cur)
    // das wartende Bild ist etwas größer – am Rand abschneiden
    Box(modifier.fillMaxWidth().height(height).clipToBounds().hoverable(hover).clickable(remember { MutableInteractionSource() }, indication = null) { onOpen(items[st.cur]) }) {
        shown.forEach { i ->
            key(items[i].id) {
                DisposableEffect(Unit) { onDispose { st.ready.remove(i) } }
                RsImage(
                    items[i].backdropUrl,
                    Modifier.fillMaxSize().zIndex(if (i == st.cur) 1f else 0f).graphicsLayer {
                        clip = true
                        if (i == st.cur) alpha = 1f - st.t
                        else { val z = 1f + 0.04f * (1f - st.t); scaleX = z; scaleY = z }
                    },
                    onReady = { st.ready[i] = true },
                )
            }
        }
        Box(
            // nur zeichnen, wo die Verläufe zu sehen sind: über die ganze Fläche kosteten sie ohne gute Grafik mehr als alles andere zusammen
            Modifier.fillMaxSize().zIndex(2f).drawWithCache {
                val w = size.width; val h = size.height
                val side = Brush.horizontalGradient(0f to bg.copy(alpha = 0.94f), 0.28f to bg.copy(alpha = 0.62f), 0.58f to Color.Transparent, endX = w)
                val down = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 0.14f to Color.Transparent, 0.55f to Color.Transparent, 0.86f to bg.copy(alpha = 0.8f), 1f to bg, endY = h)
                onDrawBehind {
                    drawRect(side, size = Size(ceil(w * 0.58f), h))
                    drawRect(down, size = Size(w, ceil(h * 0.14f)))
                    val y = floor(h * 0.55f)
                    drawRect(down, topLeft = Offset(0f, y), size = Size(w, h - y))
                }
            },
        )
        shown.forEach { i ->
            key("t" + items[i].id) {
                SpotText(items[i], label(items[i]), Modifier.align(Alignment.BottomStart).zIndex(3f).padding(start = pad + 4.dp, bottom = 144.dp).widthIn(max = 640.dp).graphicsLayer { alpha = st.textAlpha(i) })
            }
        }
        Row(Modifier.align(Alignment.BottomStart).zIndex(4f).padding(start = pad + 4.dp, bottom = 70.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // beim Wechsel zählt schon, was gerade hereinkommt
            WidePill(action, actionLabel, Rs.colors.accentFill, Rs.colors.onAccent) { onPlay(items[st.want]) }
            WidePill(Icons.Outlined.Info, "Details", Color.White.copy(alpha = 0.16f)) { onOpen(items[st.want]) }
        }
        if (n > 1) {
            SpotDots(n, st, { prog }, Modifier.align(Alignment.BottomEnd).zIndex(4f).padding(end = pad + 4.dp, bottom = 74.dp))
            SpotArrow(hovered, true, Modifier.align(Alignment.CenterStart).zIndex(4f).padding(start = 12.dp)) { st.step(-1) }
            SpotArrow(hovered, false, Modifier.align(Alignment.CenterEnd).zIndex(4f).padding(end = 12.dp)) { st.step(1) }
        }
    }
}

@Composable
private fun SpotText(x: SpotItem, label: String?, modifier: Modifier) {
    Column(modifier) {
        if (x.logoUrl != null) AsyncImage(
            model = x.logoUrl, contentDescription = x.title, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart, filterQuality = imageQuality(),
            modifier = Modifier.widthIn(max = 460.dp).heightIn(max = 160.dp),
        ) else RsText(
            x.title, TextStyle(fontFamily = RsFont.family, fontSize = 52.sp, lineHeight = 56.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp),
            Color.White, maxLines = 2,
        )
        if (x.meta.isNotEmpty()) MetaRow(x.meta, Modifier.padding(top = 20.dp), color = Color.White.copy(alpha = 0.94f), size = 16.5f)
        x.genres?.let { RsText(it, Rs.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), Color.White.copy(alpha = 0.74f), Modifier.padding(top = 10.dp)) }
        label?.let { RsText(it, Rs.type.body.copy(fontSize = 16.sp, lineHeight = 22.sp), Color.White.copy(alpha = 0.74f), Modifier.padding(top = 8.dp), maxLines = 1) }
        x.overview?.let { RsText(it, Rs.type.body.copy(fontSize = 16.sp, lineHeight = 24.sp), Color.White.copy(alpha = 0.84f), Modifier.padding(top = 16.dp), maxLines = 3) }
    }
}

/** Punkte in einer einzigen Zeichenfläche: Kapsel und Balken laufen, ohne dass die Seite neu aufgebaut wird */
@Composable
private fun SpotDots(n: Int, st: SpotStage, progress: () -> Float, modifier: Modifier) {
    val small = 7.dp; val grow = 17.dp; val gap = 6.dp
    Canvas(
        modifier.width(small * n + grow + gap * (n - 1)).height(40.dp).pointerInput(st) {
            detectTapGestures { p ->
                var x = 0f
                for (i in 0 until n) {
                    x += small.toPx() + grow.toPx() * st.near(i) + gap.toPx()
                    if (p.x < x - gap.toPx() / 2 || i == n - 1) { st.to(i); break }
                }
            }
        },
    ) {
        val h = small.toPx(); val top = (size.height - h) / 2; val r = CornerRadius(h / 2)
        var x = 0f
        for (i in 0 until n) {
            val near = st.near(i)
            val w = h + grow.toPx() * near
            drawRoundRect(Color.White.copy(alpha = 0.32f + 0.18f * near), Offset(x, top), Size(w, h), r)
            if (i == st.cur) {
                val a = ((near - 0.5f) * 2f).coerceIn(0f, 1f)
                if (a > 0f) clipRect(x, top, x + w * progress(), top + h) { drawRoundRect(Color.White.copy(alpha = a), Offset(x, top), Size(w, h), r) }
            }
            x += w + gap.toPx()
        }
    }
}

@Composable
internal fun WidePill(icon: ImageVector, label: String, bg: Color, fg: Color = Color.White, onClick: () -> Unit) {
    Row(
        Modifier.height(48.dp).clip(CircleShape).background(bg).rsPressable(onClick).padding(start = 20.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(if (icon == Icons.Rounded.PlayArrow) 28.dp else 22.dp))
        Spacer(Modifier.width(8.dp))
        RsText(label, Rs.type.button.copy(fontSize = 16.sp), fg)
    }
}

@Composable
private fun SpotArrow(visible: Boolean, left: Boolean, modifier: Modifier, onClick: () -> Unit) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(tween(140)), exit = fadeOut(tween(160))) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.38f)).rsPressable(onClick), contentAlignment = Alignment.Center) {
            Icon(
                if (left) Icons.AutoMirrored.Rounded.KeyboardArrowLeft else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                if (left) "Voriges" else "Nächstes", tint = Color.White, modifier = Modifier.size(32.dp),
            )
        }
    }
}
