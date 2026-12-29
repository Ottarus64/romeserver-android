package at.romeserver.nativ.design

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.data.CardStyle as RowStyle
import coil3.compose.AsyncImage
import coil3.compose.asPainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput

/** Druck-Feedback wie im Web: Karte gibt beim Antippen leicht nach (kein Ripple-Fleck) */
@Composable
fun Modifier.rsPressable(onClick: () -> Unit): Modifier = rsPressable(null, onClick)

@Composable
fun Modifier.rsPressable(onPress: (() -> Unit)?, onClick: () -> Unit): Modifier = rsPressable(onPress, null, onClick)

/** wie oben; onLong: langes Drücken (Menü einer Karte) – mit kurzem Ruck */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Modifier.rsPressable(onPress: (() -> Unit)?, onLong: (() -> Unit)?, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    // schon beim Aufsetzen des Fingers (vor dem Loslassen) etwas anstoßen – z. B. die Detailseite vorbereiten
    if (onPress != null) androidx.compose.runtime.LaunchedEffect(pressed) { if (pressed) onPress() }
    // am Rechner: Maus darüber hebt die Karte ganz leicht an und bereitet die Seite schon vor (Klick öffnet sie dann sofort)
    val wide = Rs.layout.wide
    val hovered by src.collectIsHoveredAsState()
    if (wide && onPress != null) androidx.compose.runtime.LaunchedEffect(hovered) { if (hovered) { kotlinx.coroutines.delay(160); onPress() } }
    // mit der Tastatur unterwegs (Tab): zeigen, wo man gerade ist – nach einem Mausklick nicht
    val focused by src.collectIsFocusedAsState()
    val ring = wide && focused && androidx.compose.ui.platform.LocalInputModeManager.current.inputMode == androidx.compose.ui.input.InputMode.Keyboard
    val ringColor = Rs.colors.accentText
    val target = when { pressed -> 0.965f; wide && hovered -> 1.025f; else -> 1f }
    val s by animateFloatAsState(target, tween(if (pressed) 90 else 200, easing = RsMotion.standard), label = "press")
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    return this
        // große Flächen (Zeilen, Titelbilder) nicht vergrößern – das würde beim Drüberfahren alles verrücken
        .graphicsLayer { val z = if (s > 1f && size.width > 470.dp.toPx()) 1f else s; scaleX = z; scaleY = z }
        // Menü einer Karte: am Rechner auch mit der rechten Maustaste
        .then(if (!wide || onLong == null) Modifier else Modifier.pointerInput(onLong) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press && e.buttons.isSecondaryPressed) { e.changes.forEach { it.consume() }; onLong() }
                }
            }
        })
        .then(if (!ring) Modifier else Modifier.drawWithContent {
            drawContent()
            val line = 2.5.dp.toPx(); val short = size.minDimension
            // Runde und Kapseln folgen ihrer Form, Karten bekommen ihre Ecken
            val r = if (short <= 56.dp.toPx()) short / 2 else 12.dp.toPx()
            drawRoundRect(ringColor, androidx.compose.ui.geometry.Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
                androidx.compose.ui.geometry.CornerRadius(r), androidx.compose.ui.graphics.drawscope.Stroke(line))
        })
        .then(if (wide) Modifier.hoverable(src).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand) else Modifier)
        .then(
            if (onLong == null) Modifier.clickable(interactionSource = src, indication = null, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            else Modifier.combinedClickable(
                interactionSource = src, indication = null, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick,
                onLongClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onLong() },
            ),
        )
}

/** Menü einer Karte (langes Drücken): Kopf mit Bild und Titel, darunter die Aktionen – Root zeigt es als Blatt von unten */
@androidx.compose.runtime.Immutable
data class CardMenu(val title: String, val subtitle: String?, val imageUrl: String?, val actions: List<MenuAction>)

data class MenuAction(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val danger: Boolean = false, val onClick: () -> Unit)

/** kurzer Hinweis unten (mit „Rückgängig“) – Root zeigt ihn über der Leiste */
data class Toast(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null)

val LocalCardMenu = androidx.compose.runtime.staticCompositionLocalOf<(CardMenu) -> Unit> { {} }
val LocalToast = androidx.compose.runtime.staticCompositionLocalOf<(Toast) -> Unit> { {} }

/** Detailseite beim Aufsetzen des Fingers vorbereiten (die App setzt das; in Tests/Vorschau tut es nichts) */
/** Selbstlaufende Bewegungen (Spotlight-Wechsel); im Bildschirmfoto-Test aus, sonst wird die Oberfläche nie ruhig */
val LocalAutoPlay = androidx.compose.runtime.staticCompositionLocalOf { true }

/** Karte liegt eine Weile ruhig im Blick → ihre Detailseite leise vorbereiten (Root setzt es; im Test: nichts) */
val LocalWarm = androidx.compose.runtime.staticCompositionLocalOf<(MediaCard) -> Unit> { {} }

/** sichtbar und nicht nur vorbeigescrollt (die Wirkung endet, wenn die Karte den Bildschirm verlässt) */
@Composable
private fun Modifier.warmWhenSeen(card: MediaCard): Modifier {
    val warm = LocalWarm.current
    // am Rechner bereitet schon die Maus darüber vor – hier nur nachrangig. Reihen sind dort weit über den Rand hinaus
    // vorgebaut: gezählt wird deshalb, was wirklich zu sehen ist, sonst laden beim Start Dutzende Seiten auf einmal
    if (Rs.layout.wide) return this.onVisibilityChanged(minDurationMs = 2_500) { if (it) warm(card) }
    androidx.compose.runtime.LaunchedEffect(card.id) { kotlinx.coroutines.delay(900); warm(card) }
    return this
}

/** Abspielen vorbereiten (Spotlight) – Root setzt es */
val LocalPlayWarm = androidx.compose.runtime.staticCompositionLocalOf<(String) -> Unit> { {} }

val LocalPrefetch = androidx.compose.runtime.staticCompositionLocalOf<(MediaCard) -> Unit> { {} }

@Composable
fun RsText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Start,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color, textAlign = align),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** TMDB-Bilder für den Rechner eine Stufe größer (Server liefert Handygrößen) */
fun sharpUrl(u: String?): String? = u?.replace(SMALL_POSTER, "/w500/")?.replace("/w780/", "/w1280/")
/** TMDB-Bild über die ganze Breite: 1920 statt 1280 Bildpunkte (nur dafür, die Dateien sind fast dreimal so groß) */
fun heroUrl(u: String?): String? = u?.replace(BIG, "/w1920_and_h1080_multi_faces/")
private val BIG = Regex("/w(780|1280)/")
private val SMALL_POSTER = Regex("/w(92|154|185|342)/")

/** Rechner: beim Zeichnen mitteln statt Bildpunkte auszulassen – sonst wirken verkleinerte Bilder und Schriftzüge zackig */
@Composable
fun imageQuality(): androidx.compose.ui.graphics.FilterQuality =
    if (Rs.layout.wide) androidx.compose.ui.graphics.FilterQuality.Medium else androidx.compose.ui.graphics.FilterQuality.Low

/** Bild mit ruhigem Platzhalter (Fläche in Kartenfarbe), weich eingeblendet */
@Composable
fun RsImage(url: String?, modifier: Modifier = Modifier, ground: Boolean = true, soft: Boolean = false, top: Boolean = false, onReady: (() -> Unit)? = null) {
    val c = Rs.colors
    // [top]: oben ansetzen (Gesichter im Hochformat)
    val align = if (top) Alignment.TopCenter else Alignment.Center
    @Suppress("NAME_SHADOWING") val url = if (Rs.layout.wide) sharpUrl(url) else url
    // [soft]: kleine Originale (Standbilder) werden vergrößert – weiche Kurve statt sichtbarer Kästchen
    val quality = if (soft) androidx.compose.ui.graphics.FilterQuality.High else imageQuality()
    val exact = Rs.layout.wide
    val ctx = LocalPlatformContext.current
    // Offline gescheiterte Bilder nach dem Wiederverbinden still neu laden (die anderen bleiben unberührt)
    val epoch = LocalNetEpoch.current
    var failedAt by remember(url) { androidx.compose.runtime.mutableIntStateOf(-1) }
    val retry = if (failedAt in 0 until epoch) epoch else 0
    val nowEpoch by androidx.compose.runtime.rememberUpdatedState(epoch)
    // Liegt das Bild schon im Speicher (vorbereitete Detailseite, eben gesehene Karte), sofort im ersten Bild zeichnen.
    // AsyncImage kennt seine Größe erst nach dem Layout und zeigt ein Bild lang nur den grauen Grund – das blitzte
    // beim Öffnen jeder Seite kurz auf. Darüber liegt trotzdem AsyncImage (falls das gemerkte Bild zu klein ist).
    val cached = remember(url) {
        url?.let { u -> runCatching { coil3.SingletonImageLoader.get(ctx).memoryCache?.get(coil3.memory.MemoryCache.Key(u))?.image?.asPainter(ctx, quality) }.getOrNull() }
    }
    Box(if (ground && cached == null) modifier.background(c.surface2) else modifier) {
        if (cached != null) androidx.compose.foundation.Image(cached, null, Modifier.fillMaxSize(), align, ContentScale.Crop)
        if (url != null) {
            AsyncImage(
                // schon da → ohne Überblenden (sonst würde es über dem gleichen Bild noch einmal einblenden)
                model = ImageRequest.Builder(ctx).data(url).crossfade(if (cached != null) 0 else 180).apply {
                    if (retry > 0) extras[RETRY] = retry
                    // Rechner: genau in der gezeichneten Größe. Sonst nimmt Coil ein schon gemerktes größeres Bild (vorbereitete
                    // Detailseite) und verkleinert es beim Zeichnen nur grob – die Poster wirken dann verpixelt
                    if (exact) precision(coil3.size.Precision.EXACT)
                }.build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = align,
                filterQuality = quality,
                modifier = Modifier.fillMaxSize(),
                onError = { failedAt = nowEpoch },
                onSuccess = { failedAt = -1; onReady?.invoke() },
            )
        }
    }
}

/** zählt jedes Wiederverbinden nach „offline“ (Root stellt es bereit) – Bilder und Seiten laden dann nach */
val LocalNetEpoch = androidx.compose.runtime.compositionLocalOf { 0 }
private val RETRY = coil3.Extras.Key(default = 0)

/** Reihen-Titel wie im Web: groß und fett, daneben klein und grau eine Angabe, rechts „Alle ›“ in der Akzentfarbe */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, caption: String? = null, onAll: (() -> Unit)? = null) {
    val c = Rs.colors
    Row(
        modifier.fillMaxWidth().padding(start = Rs.layout.pad, end = Rs.layout.pad - 5.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        // Titel bekommt den ganzen Platz bis „Alle“ (nicht nur die Hälfte), die Angabe daneben schrumpft notfalls zuerst
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
            RsText(title, Rs.type.sectionTitle, c.text, Modifier.weight(1f, fill = false))
            caption?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), c.textDim, Modifier.padding(start = 10.dp, bottom = 3.dp)) }
        }
        if (onAll != null) {
            Row(Modifier.clickable(onClick = onAll).padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                RsText("Alle", Rs.type.button.copy(fontSize = 15.sp), c.accentText)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.accentText, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Gesehen-Haken (grün) bzw. Zahl ungesehener Folgen oben links – rechts oben tragen die Poster schon die Bewertung */
@Composable
private fun Indicator(card: MediaCard, modifier: Modifier) {
    val c = Rs.colors
    when {
        card.played -> Box(modifier.padding(6.dp).size(22.dp).clip(CircleShape).background(at.romeserver.nativ.design.WatchedFill), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
        }
        card.unplayed != null -> Box(modifier.padding(6.dp).height(22.dp).clip(RoundedCornerShape(11.dp)).background(c.accentFill).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
            RsText(card.unplayed.toString(), Rs.type.label.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold), Rs.colors.onAccent)
        }
    }
}

/** Fortschritt unten im Bild: dunkle Spur, gesehen in der Akzentfarbe */
@Composable
private fun Progress(p: Float?, modifier: Modifier) {
    if (p == null || p <= 0f) return
    Box(modifier.fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.5f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(Rs.colors.accentFill))
    }
}

private val CardTitle @Composable get() = Rs.type.cardTitle.copy(fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
private val CardSub @Composable get() = Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp)

/** Querformat-Karte (Weiter ansehen, Als Nächstes): Bild 16:9 mit Fortschritt und kleinem Abspielknopf, Titel/Unterzeile mittig */
@Composable
fun WideCard(card: MediaCard, width: Dp, onClick: () -> Unit, onPlay: (() -> Unit)? = null, onLong: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val c = Rs.colors
    val pre = LocalPrefetch.current
    Column(modifier.width(width).warmWhenSeen(card).rsPressable({ pre(card) }, onLong, onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RsShapes.card)) {
            RsImage(card.imageUrl, Modifier.fillMaxSize())
            Progress(card.progress, Modifier.align(Alignment.BottomStart))
            if (card.playable && onPlay != null) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp).size(28.dp).clip(CircleShape).background(c.accentFill).clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.PlayArrow, "Abspielen", tint = Rs.colors.onAccent, modifier = Modifier.size(18.dp)) }
            }
        }
        Spacer(Modifier.height(9.dp))
        RsText(card.title, CardTitle, c.text.copy(alpha = 0.86f), align = TextAlign.Center)
        card.subtitle?.let { RsText(it, CardSub, c.textDim, align = TextAlign.Center) }
    }
}

/** Bibliothek: Bild der Bibliothek (16:9, mit Schriftzug), Name mittig darunter */
@Composable
fun LibraryCard(card: MediaCard, width: Dp, onClick: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.width(width).rsPressable(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RsShapes.card)) { RsImage(card.imageUrl, Modifier.fillMaxSize()) }
        Spacer(Modifier.height(9.dp))
        RsText(card.title, CardTitle.copy(fontSize = 16.sp), c.text.copy(alpha = 0.86f), align = TextAlign.Center)
    }
}

/** Hochformat-Poster 2:3, Titel und Jahr mittig darunter */
@Composable
fun PosterCard(card: MediaCard, width: Dp, onClick: () -> Unit) {
    val c = Rs.colors
    val pre = LocalPrefetch.current
    Column(Modifier.width(width).warmWhenSeen(card).rsPressable({ pre(card) }, onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card)) {
            RsImage(card.imageUrl, Modifier.fillMaxSize())
            Progress(card.progress, Modifier.align(Alignment.BottomStart))
            Indicator(card, Modifier.align(Alignment.TopStart))
        }
        Spacer(Modifier.height(9.dp))
        RsText(card.title, CardTitle.copy(fontSize = 15.sp), c.text.copy(alpha = 0.86f), align = TextAlign.Center)
        card.subtitle?.let { RsText(it, CardSub, c.textDim, align = TextAlign.Center) }
    }
}

/**
 * Rangliste (Von Kritikern empfohlen): große umrandete Zahl in einem eigenen Streifen links (gut ein Drittel der Posterbreite),
 * sie verschwindet zum Teil hinter dem Poster – Poster gleich groß wie in den anderen Reihen.
 */
@Composable
fun RankCard(card: MediaCard, rank: Int, width: Dp, onClick: () -> Unit) {
    val c = Rs.colors
    val zone = width * 0.36f
    val pre = LocalPrefetch.current
    Column(Modifier.width(width + zone).warmWhenSeen(card).rsPressable({ pre(card) }, onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio((width + zone) / (width * 1.5f))) {
            val big = if (rank >= 10) 0.9f else 1.12f
            androidx.compose.foundation.text.BasicText(
                rank.toString(),
                style = TextStyle(
                fontFamily = RsFont.family,
                    fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (width * big).toSp() },
                    fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.07).em, lineHeight = 0.74.em,
                    // nur die Kontur, hell auf dem Grund (wie die Rangliste im Web); das Poster deckt den Rest ab
                    color = c.text.copy(alpha = 0.5f), drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = with(androidx.compose.ui.platform.LocalDensity.current) { 2.dp.toPx() }),
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.align(Alignment.BottomStart).offset(x = -(width * 0.02f), y = width * 0.16f),
            )
            Box(Modifier.align(Alignment.BottomEnd).width(width).aspectRatio(2f / 3f).clip(RsShapes.card)) {
                RsImage(card.imageUrl, Modifier.fillMaxSize())
                Indicator(card, Modifier.align(Alignment.TopStart))
            }
        }
        Spacer(Modifier.height(9.dp))
        Column(Modifier.padding(start = zone).width(width), horizontalAlignment = Alignment.CenterHorizontally) {
            RsText(card.title, CardTitle.copy(fontSize = 15.sp), c.text.copy(alpha = 0.86f), align = TextAlign.Center)
            card.subtitle?.let { RsText(it, CardSub, c.textDim, align = TextAlign.Center) }
        }
    }
}

const val POSTER_W = 142
const val WIDE_W = 240

@Composable
fun MediaRow(
    title: String,
    cards: List<MediaCard>,
    style: RowStyle,
    onCard: (MediaCard) -> Unit,
    onAll: (() -> Unit)? = null,
    caption: String? = null,
    onPlay: ((MediaCard) -> Unit)? = null,
    /** Postergröße: Start 142 dp, Detailseiten 160 dp (wie bisher) */
    cardWidth: Dp = POSTER_W.dp,
    /** langes Drücken auf eine Querkarte (Menü) */
    onLong: ((MediaCard) -> Unit)? = null,
) {
    // steht vorn eine neue Karte (z. B. die nächste Folge unter „Als Nächstes“), an den Anfang springen – sonst hielt die
    // Reihe die alte erste Karte im Blick und die neue lag links außerhalb. Sonst bleibt die Stelle (auch nach Zurück).
    val rowState = rowListState()
    val first = cards.firstOrNull()?.id
    var seenFirst by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(first) }
    androidx.compose.runtime.LaunchedEffect(first) {
        if (first != seenFirst) { seenFirst = first; rowState.scrollToItem(0) }
    }
    // breit: alle Karten etwas größer (Poster der Detailseiten wie bisher etwas größer als auf Start)
    // breit überall gleich große Poster
    val cw = (if (Rs.layout.wide) POSTER_W.dp else cardWidth) * Rs.layout.cards
    val pw = POSTER_W.dp * Rs.layout.cards
    // Bibliotheken eine mehr je Reihe als „Weiter ansehen“
    val ww = if (style == RowStyle.LIBRARY) libDp(WIDE_W.dp) else tileDp(WIDE_W.dp)
    Column(Modifier.fillMaxWidth().padding(bottom = 34.dp)) {
        SectionHeader(title, caption = caption, onAll = onAll)
        // Pfeile (nur am Rechner) auf Höhe der Bildmitte
        val imgH = when (style) { RowStyle.WIDE, RowStyle.LIBRARY -> ww * 9f / 16f; RowStyle.RANK -> pw * 1.5f; else -> cw * 1.5f }
        HoverRow(rowState, arrowY = imgH / 2) {
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = Rs.layout.pad),
            horizontalArrangement = Arrangement.spacedBy(if (style == RowStyle.RANK) 6.dp else 19.dp),
        ) {
            when (style) {
                RowStyle.RANK -> itemsIndexed(cards.distinctBy { it.id }, key = { _, it -> it.id }) { i, card -> RankCard(card, i + 1, pw) { onCard(card) } }
                else -> items(cards.distinctBy { it.id }, key = { it.id }) { card ->
                    when (style) {
                        // weich heraus, wenn eine Karte ausgeblendet wird (und wieder hinein beim Rückgängig)
                        RowStyle.WIDE -> WideCard(card, ww, { onCard(card) }, onPlay?.let { p -> { p(card) } }, onLong?.let { l -> { l(card) } }, Modifier.animateItem())
                        RowStyle.LIBRARY -> LibraryCard(card, ww) { onCard(card) }
                        else -> PosterCard(card, cw) { onCard(card) }
                    }
                }
            }
        }
        }
    }
}

/** Ruhiger Platzhalter beim ersten Laden (kein Flackern: gleiche Maße wie die echte Reihe) */
@Composable
fun SkeletonRow(style: RowStyle) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 34.dp)) {
        Box(Modifier.padding(start = Rs.layout.pad, bottom = 14.dp).width(150.dp).height(22.dp).clip(RsShapes.small).background(c.surface))
        Row(Modifier.padding(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(19.dp)) {
            repeat(if (Rs.layout.wide) 8 else 4) {
                val m = if (style == RowStyle.POSTER) Modifier.width(POSTER_W.dp * Rs.layout.cards).aspectRatio(2f / 3f) else Modifier.width(if (style == RowStyle.LIBRARY) libDp(WIDE_W.dp) else tileDp(WIDE_W.dp)).aspectRatio(16f / 9f)
                Box(m.clip(RsShapes.card).background(c.surface))
            }
        }
    }
}

@Composable
fun RsButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, primary: Boolean = true, onClick: () -> Unit) {
    val c = Rs.colors
    val bg = when {
        !enabled -> c.button
        // der kräftige Ton: auf dem hellen Akzent war weiße Schrift zu blass
        primary -> c.accentFill
        else -> c.button
    }
    Box(
        modifier
            .height(50.dp)
            // Kapsel wie Abspielen und Anfragen – eine Knopfform in der ganzen App
            .clip(RsShapes.pill)
            .background(bg)
            .then(if (enabled) Modifier.rsPressable(onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        RsText(text, Rs.type.button, if (!enabled) c.textDim else if (primary) c.onAccent else c.text)
    }
}

/** sanfter Verlauf unter der Statusleiste, damit Uhrzeit/Symbole auf hellen Bildern lesbar bleiben */
@Composable
fun TopScrim(modifier: Modifier = Modifier, height: Dp = 96.dp) {
    Box(
        modifier.fillMaxWidth().height(height).background(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)),
        ),
    )
}
