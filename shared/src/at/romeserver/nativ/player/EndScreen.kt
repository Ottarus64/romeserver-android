package at.romeserver.nativ.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable

/*
 * Ende einer Folge oder eines Films, für Handy und Rechner gleich: das laufende Video wird klein, daneben steht groß, was als
 * Nächstes kommt. Der Player selbst bleibt, wie er ist – sein Bild wird nur verkleinert gezeichnet (kein neuer Aufbau, kein Ruckeln).
 */

/** Was als Nächstes kommt, fertig für die Anzeige */
@Immutable
data class EndNext(val id: String, val title: String, val line: String, val text: String?, val image: String?)

/** Wann die Übersicht da ist (ohne Oberfläche, damit es sich prüfen lässt) */
@Stable
class EndGate {
    /** für diesen Titel hat der Abspann begonnen */
    private var since by mutableStateOf<String?>(null)
    /** „Abspann ansehen“: für diesen Titel erst wieder ganz am Ende */
    private var full by mutableStateOf<String?>(null)

    fun credits(id: String) { since = id }
    fun watchCredits(id: String) { full = id }
    /** wer den Abspann sehen will, braucht auch keinen Knopf zum Überspringen */
    fun watching(id: String) = full == id

    /**
     * [hasNext]: mit nächster Folge bleibt die Übersicht stehen, auch wenn der Abspann vor der Folge endet. Mit Vorschlägen allein geht das
     * Bild danach wieder auf: bei Filmen kommt oft noch eine Szene.
     */
    fun open(id: String, inCredits: Boolean, ended: Boolean, hasNext: Boolean, hasIdeas: Boolean): Boolean = when {
        !hasNext && !hasIdeas -> false
        ended -> true
        full == id -> false
        hasNext -> since == id
        else -> since == id && inCredits
    }
}

/** Platz des kleinen Bildes (Maße in dp) samt dem Bereich für den Inhalt */
@Immutable
data class EndSpot(val video: Rect, val content: Rect, val big: Boolean) {
    companion object {
        /** [side]: Rand links wegen der Kameraaussparung */
        fun of(w: Float, h: Float, aspect: Float, side: Float = 0f): EndSpot {
            val big = w >= 1000f && h >= 560f
            val a = aspect.coerceIn(0.5f, 3f)
            // hochkant oder fast quadratisch (Tablet, schmales Fenster): Bild oben, Inhalt darunter
            if (w < h * 1.2f) {
                val m = 28f
                val vw = minOf(w - 2 * m, h * 0.36f * a)
                val top = 84f
                val v = Rect(m, top, m + vw, top + vw / a)
                return EndSpot(v, Rect(m, v.bottom + 64f, w - m, h - 24f), big)
            }
            val m = (if (big) (w * 0.055f).coerceAtMost(140f) else 44f) + side
            var vw = if (big) (w * 0.33f).coerceAtMost(760f) else w * 0.33f
            var vh = vw / a
            val max = h * 0.5f
            if (vh > max) { vh = max; vw = vh * a }
            // etwas über der Mitte: darunter steht noch „Abspann ansehen“
            val top = (h - vh) / 2f - 12f
            val gap = if (big) (w * 0.045f).coerceAtMost(96f) else 44f
            return EndSpot(Rect(m, top, m + vw, top + vh), Rect(m + vw + gap, 0f, w - (if (big) m else 36f), h), big)
        }
    }
}

/** sichtbarer Teil des Videos in einer Fläche [w]×[h]; [fill] = Bild füllt die Fläche */
fun shownVideo(w: Float, h: Float, aspect: Float, fill: Boolean): Rect {
    if (fill || aspect <= 0f || w <= 0f || h <= 0f) return Rect(0f, 0f, w, h)
    return if (w / h > aspect) { val vw = h * aspect; Rect((w - vw) / 2, 0f, (w + vw) / 2, h) } else { val vh = w / aspect; Rect(0f, (h - vh) / 2, w, (h + vh) / 2) }
}

/**
 * Zeichnet die Videofläche bei [p] = 1 klein an ihren Platz, bei 0 unverändert. Beschnitten auf das sichtbare Bild: keine schwarzen
 * Balken im kleinen Fenster, runde Ecken.
 */
fun Modifier.endShrink(p: () -> Float, aspect: Float, fill: Boolean, side: Float = 0f): Modifier = graphicsLayer {
    val t = p()
    if (t <= 0f || size.width <= 0f) return@graphicsLayer
    val shown = shownVideo(size.width, size.height, aspect, fill)
    val spot = EndSpot.of(size.width / density, size.height / density, shown.width / shown.height, side).video
    val s = 1f + (spot.width * density / shown.width - 1f) * t
    transformOrigin = TransformOrigin(0f, 0f)
    scaleX = s; scaleY = s
    translationX = (spot.left * density - shown.left * spot.width * density / shown.width) * t
    translationY = (spot.top * density - shown.top * spot.width * density / shown.width) * t
    val r = 16f * density / s * t
    val cut = Rect(shown.left * t, shown.top * t, size.width + (shown.right - size.width) * t, size.height + (shown.bottom - size.height) * t)
    shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Rounded(RoundRect(cut, CornerRadius(r)))
    }
    clip = true
}

/** Grund hinter dem kleinen Bild: das Bild dessen, was kommt, ruhig abgedunkelt */
@Composable
fun EndGround(image: String?, alpha: () -> Float) {
    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha() }.background(INK)) {
        AnimatedContent(image, transitionSpec = { fadeIn(tween(420)) togetherWith fadeOut(tween(420)) }, label = "grund") { i ->
            if (i != null) RsImage(i, Modifier.fillMaxSize(), ground = false, soft = true) else Box(Modifier.fillMaxSize())
        }
        // links dicht, rechts offener – dort bleibt das Bild erkennbar
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to INK.copy(alpha = 0.96f), 0.45f to INK.copy(alpha = 0.86f), 1f to INK.copy(alpha = 0.5f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to INK.copy(alpha = 0.7f))))
    }
}

/**
 * Inhalt neben dem kleinen Bild. [left]: Sekunden bis zur nächsten Folge (null = sie kommt nicht von selbst).
 * [onCredits] = null: das Video ist schon zu Ende.
 */
@Composable
fun EndContent(
    next: EndNext?, shuffle: Boolean, left: Float?, ideas: List<MediaCard>, aspect: Float, fill: Boolean = false, side: Float = 0f,
    onPlay: () -> Unit, onOther: (() -> Unit)?, onCredits: (() -> Unit)?, onIdea: (MediaCard) -> Unit, back: () -> Unit,
) {
    // nichts darunter anfassen: Tippen holte sonst die Bedienung oder hielte an
    BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) {}) {
        val spot = EndSpot.of(maxWidth.value, maxHeight.value, shownVideo(maxWidth.value, maxHeight.value, aspect, fill).let { it.width / it.height }, side)
        val v = spot.video; val c = spot.content
        val big = spot.big
        Box(
            Modifier.padding(start = (if (big) 32f else 28f + side).dp, top = (if (big) 24 else 20).dp).size(if (big) 46.dp else 42.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.1f)).rsPressable(back),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(23.dp)) }
        if (onCredits != null) {
            // das kleine Bild antippen ist dasselbe wie der Knopf darunter
            Box(Modifier.offset(v.left.dp, v.top.dp).size(v.width.dp, v.height.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).clickable(onClick = onCredits))
            Box(Modifier.offset(v.left.dp, v.bottom.dp + 10.dp).width(v.width.dp), contentAlignment = Alignment.Center) {
                Row(Modifier.clip(CircleShape).rsPressable(onCredits).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.OpenInFull, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                    RsText("Abspann ansehen", Rs.type.button, Color.White.copy(alpha = 0.85f), Modifier.padding(start = 9.dp))
                }
            }
        }
        Box(Modifier.offset(c.left.dp, c.top.dp).size(c.width.dp, c.height.dp), contentAlignment = if (c.top > 0f) Alignment.TopStart else Alignment.CenterStart) {
            if (next != null) AnimatedContent(
                next, contentKey = { it.id },
                transitionSpec = { (fadeIn(tween(260, delayMillis = 90)) + slideInVertically(tween(320, delayMillis = 90, easing = RsMotion.enter)) { it / 14 }) togetherWith fadeOut(tween(120)) }, label = "folge",
            ) { n ->
                Column {
                    EndHead(if (shuffle) "Zufällig als Nächstes" else "Als Nächstes", shuffle, n, big)
                    Row(Modifier.padding(top = if (big) 28.dp else 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        EndButton(if (left == null) "Abspielen" else "Abspielen in ${kotlin.math.ceil(left.toDouble()).toInt().coerceAtLeast(1)}", Icons.Rounded.PlayArrow, true, big, left?.let { 1f - it / END_SECONDS } ?: 1f, onPlay)
                        if (onOther != null) EndButton("Andere Folge", Icons.Rounded.Casino, false, big, 0f, onOther)
                    }
                }
            } else Ideas(ideas, c.width, big, onIdea)
        }
    }
}

/** Zeile darüber, Titel, Angaben und Inhalt – dieselbe Form am Ende einer Folge und beim Start im Zufallsmodus */
@Composable
private fun EndHead(label: String, shuffle: Boolean, n: EndNext, big: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (shuffle) Icon(Icons.Rounded.Shuffle, null, tint = Rs.colors.accentText, modifier = Modifier.padding(end = 8.dp).size(if (big) 21.dp else 18.dp))
        RsText(label, Rs.type.button.copy(fontSize = if (big) 18.sp else 15.sp), Rs.colors.accentText)
    }
    RsText(
        n.title, Rs.type.pageTitle.copy(fontSize = if (big) 46.sp else 29.sp, lineHeight = if (big) 54.sp else 35.sp), Color.White,
        Modifier.padding(top = if (big) 8.dp else 4.dp).widthIn(max = 820.dp), maxLines = 2,
    )
    RsText(n.line, Rs.type.body.copy(fontSize = if (big) 18.sp else 15.sp, lineHeight = if (big) 25.sp else 21.sp), Color.White.copy(alpha = 0.7f), Modifier.padding(top = 4.dp))
    n.text?.let {
        RsText(it, Rs.type.body.copy(fontSize = if (big) 17.sp else 14.5.sp, lineHeight = if (big) 25.sp else 20.sp), Color.White.copy(alpha = 0.85f), Modifier.padding(top = if (big) 14.dp else 8.dp).widthIn(max = if (big) 680.dp else 520.dp), maxLines = 3)
    }
}

/** Hauptknopf füllt sich, während die Zeit läuft; der zweite bleibt ruhig */
@Composable
private fun EndButton(text: String, icon: ImageVector, main: Boolean, big: Boolean, fill: Float, onClick: () -> Unit) {
    val c = Rs.colors
    val accent = c.accentFill
    Row(
        Modifier.height(if (big) 54.dp else 46.dp).clip(CircleShape).background(if (main) accent.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.13f))
            .drawBehind { if (main) drawRect(accent, size = Size(size.width * fill.coerceIn(0f, 1f), size.height)) }
            .rsPressable(onClick).padding(start = if (big) 20.dp else 16.dp, end = if (big) 26.dp else 21.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(if (big) 25.dp else 22.dp))
        // gleich breite Ziffern: sonst zuckt der Knopf jede Sekunde
        RsText(text, Rs.type.button.copy(fontSize = if (big) 17.sp else 15.sp, fontFeatureSettings = "tnum"), Color.White, Modifier.padding(start = 9.dp))
    }
}

@Composable
private fun Ideas(all: List<MediaCard>, width: Float, big: Boolean, onIdea: (MediaCard) -> Unit) {
    val gap = if (big) 20f else 14f
    val want = if (big) 178f else 104f
    // so viele, wie ganz hineinpassen
    val n = ((width + gap) / (want + gap)).toInt().coerceIn(2, 6)
    val w = minOf(want, (width - gap * (n - 1)) / n)
    Column {
        RsText("Das könnte dir jetzt gefallen", Rs.type.sectionTitle.copy(fontSize = if (big) 28.sp else 22.sp, lineHeight = if (big) 36.sp else 28.sp), Color.White)
        Row(Modifier.padding(top = if (big) 22.dp else 14.dp), horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
            all.take(n).forEach { x ->
                Column(Modifier.width(w.dp).rsPressable { onIdea(x) }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f))) { RsImage(x.imageUrl, Modifier.fillMaxSize()) }
                    RsText(x.title, Rs.type.cardTitle.copy(fontSize = if (big) 16.sp else 14.sp, lineHeight = if (big) 21.sp else 18.sp, fontWeight = FontWeight.SemiBold), Color.White, Modifier.padding(top = 8.dp), maxLines = 1)
                    x.subtitle?.let { RsText(it, Rs.type.cardSub.copy(fontSize = if (big) 14.sp else 12.5.sp, lineHeight = 17.sp), Color.White.copy(alpha = 0.65f), maxLines = 1) }
                }
            }
        }
    }
}

/**
 * Zufallsmodus, einmal beim Start: welche Folge es geworden ist. Keine Karte im Bild, sondern dieselbe Schrift wie am Ende einer Folge auf
 * einem weichen Schatten; „Ansehen“ füllt sich, solange der Hinweis noch bleibt.
 */
@Composable
fun ShuffleIntro(n: EndNext, left: Float, side: Float = 0f, onOther: () -> Unit, onClose: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val big = maxWidth >= 1000.dp && maxHeight >= 560.dp
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to INK.copy(alpha = 0.88f), 0.5f to INK.copy(alpha = 0.45f), 0.78f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to INK.copy(alpha = 0.55f))))
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = (if (big) 64f else 36f + side).dp, bottom = if (big) 60.dp else 30.dp)
                .width(if (big) 720.dp else 500.dp),
        ) {
            EndHead("Zufällig gewählt", true, n, big)
            Row(Modifier.padding(top = if (big) 26.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EndButton("Ansehen", Icons.Rounded.PlayArrow, true, big, 1f - left, onClose)
                EndButton("Andere Folge", Icons.Rounded.Casino, false, big, 0f, onOther)
            }
        }
    }
}

/** zählt herunter, solange [running]; bleibt die Folge dieselbe, geht es nach einer Pause dort weiter */
@Composable
fun rememberCountdown(key: Any?, seconds: Int, running: Boolean, onDone: () -> Unit): Float {
    val a = remember(key) { Animatable(seconds.toFloat()) }
    val done by rememberUpdatedState(onDone)
    // genau einmal melden: zwischen „weiter“ und der neuen Folge kann die Wiedergabe noch einmal umspringen
    val fired = remember(key) { booleanArrayOf(false) }
    LaunchedEffect(a, running) {
        if (!running || fired[0]) return@LaunchedEffect
        a.animateTo(0f, tween((a.value * 1000).toInt(), easing = LinearEasing))
        fired[0] = true
        done()
    }
    return a.value
}

/** Standbilder kommen für die Folgenliste klein; als Grund braucht es sie groß */
fun largeStill(url: String?): String? = url?.replace(Regex("maxWidth=\\d+"), "maxWidth=1600")

/** so lange bleibt Zeit, bevor die nächste Folge von selbst beginnt */
const val END_SECONDS = 15
/** so lange steht der Hinweis im Zufallsmodus */
const val SHUFFLE_SECONDS = 9
private val INK = Color(0xFF0D0E10)
