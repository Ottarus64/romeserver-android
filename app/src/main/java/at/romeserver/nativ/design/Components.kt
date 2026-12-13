package at.romeserver.nativ.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import at.romeserver.nativ.data.MediaCard
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade

/** Druck-Feedback wie im Web: Karte gibt beim Antippen leicht nach (kein Ripple-Fleck) */
@Composable
fun Modifier.rsPressable(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.965f else 1f, tween(if (pressed) 90 else 180, easing = RsMotion.standard), label = "press")
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = src, indication = null, onClick = onClick)
}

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

/** Bild mit ruhigem Platzhalter (Fläche in Kartenfarbe), weich eingeblendet */
@Composable
fun RsImage(url: String?, modifier: Modifier = Modifier) {
    val c = Rs.colors
    Box(modifier.background(c.surface2)) {
        if (url != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalPlatformContext.current).data(url).crossfade(180).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, onAll: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RsText(title, Rs.type.sectionTitle, Rs.colors.text, Modifier.weight(1f))
        if (onAll != null) {
            RsText("Alle ›", Rs.type.cardSub, Rs.colors.textDim, Modifier.clickable(onClick = onAll).padding(6.dp))
        }
    }
}

/** Querformat-Karte (Weiterschauen): Bild 16:9 mit Fortschritt, Titel und Unterzeile mittig darunter */
@Composable
fun WideCard(card: MediaCard, width: Dp, onClick: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.width(width).rsPressable(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RsShapes.card)) {
            RsImage(card.imageUrl, Modifier.fillMaxSize())
            val p = card.progress
            if (p != null && p > 0f) {
                Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                        .background(Color.Black.copy(alpha = 0.45f)),
                ) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(c.accent))
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        RsText(card.title, Rs.type.cardTitle, c.text, align = TextAlign.Center)
        card.subtitle?.let { RsText(it, Rs.type.cardSub, c.textDim, align = TextAlign.Center) }
    }
}

/** Hochformat-Poster 2:3 mit Titel und Jahr darunter */
@Composable
fun PosterCard(card: MediaCard, width: Dp, onClick: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.width(width).rsPressable(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card)) {
            RsImage(card.imageUrl, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(7.dp))
        RsText(card.title, Rs.type.cardTitle, c.text)
        card.subtitle?.let { RsText(it, Rs.type.cardSub, c.textDim) }
    }
}

enum class RowStyle { WIDE, POSTER }

@Composable
fun MediaRow(title: String, cards: List<MediaCard>, style: RowStyle, onCard: (MediaCard) -> Unit, onAll: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        SectionHeader(title, onAll = onAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (style == RowStyle.WIDE) 12.dp else 10.dp),
        ) {
            items(cards, key = { it.id }) { card ->
                when (style) {
                    RowStyle.WIDE -> WideCard(card, 244.dp) { onCard(card) }
                    RowStyle.POSTER -> PosterCard(card, 140.dp) { onCard(card) }
                }
            }
        }
    }
}

/** Ruhiger Platzhalter beim ersten Laden (kein Flackern: gleiche Maße wie die echte Reihe) */
@Composable
fun SkeletonRow(style: RowStyle) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        Box(Modifier.padding(start = 16.dp, bottom = 12.dp).width(140.dp).height(18.dp).clip(RsShapes.small).background(c.surface))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(if (style == RowStyle.WIDE) 12.dp else 10.dp)) {
            repeat(4) {
                val m = if (style == RowStyle.WIDE) Modifier.width(244.dp).aspectRatio(16f / 9f) else Modifier.width(140.dp).aspectRatio(2f / 3f)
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
        primary -> c.accent
        else -> c.button
    }
    Box(
        modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(if (enabled) Modifier.rsPressable(onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        RsText(text, Rs.type.button, if (enabled) Color.White else c.textDim)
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
