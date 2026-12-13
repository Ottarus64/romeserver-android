package at.romeserver.nativ.feature.home

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.data.SpotItem
import at.romeserver.nativ.design.MetaRow
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val LOOP = 10_000
private const val AUTO_MS = 8_000L

/**
 * Spotlight (wie im Web / bei Afinity): großes Bild randlos von ganz oben, darauf Logo (sonst Titel), Infozeile und Genres.
 * Beim Wischen gleitet nur das Bild – Text und Logo bleiben stehen und blenden über, die Punkte treten kurz zurück.
 * Blättert alle 8 s von selbst weiter, solange niemand wischt (und nur, solange es zu sehen ist).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Spotlight(items: List<SpotItem>, height: Dp, onOpen: (SpotItem) -> Unit, onPlay: (SpotItem) -> Unit, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    val n = items.size
    val pager = rememberPagerState(initialPage = if (n > 1) (LOOP / 2) - (LOOP / 2) % n else 0) { if (n > 1) LOOP else 1 }
    val bg = Rs.colors.bg

    // von selbst weiter
    if (n > 1) {
        LaunchedEffect(pager.settledPage, pager.isScrollInProgress) {
            if (pager.isScrollInProgress) return@LaunchedEffect
            delay(AUTO_MS)
            pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(750, easing = RsMotion.standard))
        }
    }
    val pos by remember { derivedStateOf { pager.currentPage + pager.currentPageOffsetFraction } }
    val near = pos.roundToInt()
    val off = pos - near
    val cur = items[((near % n) + n) % n]

    Box(modifier.fillMaxWidth().height(height)) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { page ->
            val it = items[page % n]
            RsImage(it.backdropUrl, Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { onOpen(it) })
        }
        // läuft unten in den Hintergrund aus; oben leicht abgedunkelt für Uhrzeit und Symbole
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.35f),
                    0.16f to Color.Transparent,
                    0.42f to Color.Transparent,
                    0.72f to bg.copy(alpha = 0.72f),
                    1f to bg,
                ),
            ),
        )
        // Logo/Titel und Angaben: stehen still, blenden beim Wischen über
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 76.dp)
                .graphicsLayer { alpha = max(0f, 1f - abs(off) * 2.2f) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (cur.logoUrl != null) {
                AsyncImage(
                    model = cur.logoUrl,
                    contentDescription = cur.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.widthIn(max = 280.dp).heightIn(max = 104.dp).fillMaxWidth(0.72f),
                )
            } else {
                RsText(
                    cur.title,
                    TextStyle(fontSize = 32.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
                    Color.White, maxLines = 2, align = TextAlign.Center,
                )
            }
            if (cur.meta.isNotEmpty()) MetaRow(cur.meta, Modifier.padding(top = 16.dp), color = Color.White.copy(alpha = 0.94f), center = true, size = 16f)
            cur.genres?.let { RsText(it, Rs.type.body.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Medium), Color.White.copy(alpha = 0.78f), Modifier.padding(top = 9.dp), align = TextAlign.Center) }
        }
        // Leiste unten: Info links, Punkte in der Mitte, Abspielen rechts (wechselt nicht mit)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp).padding(start = 18.dp, end = 18.dp, bottom = 8.dp)) {
            SpotRound(Modifier.align(Alignment.CenterStart), 44.dp, Color.Black.copy(alpha = 0.32f)) { onOpen(cur) }
            Dots(n, ((near % n) + n) % n, max(0.15f, 1f - abs(off) * 2.4f), Modifier.align(Alignment.Center))
            SpotPlay(Modifier.align(Alignment.CenterEnd)) { onPlay(cur) }
        }
    }
}

@Composable
private fun SpotRound(modifier: Modifier, size: Dp, bg: Color, onClick: () -> Unit) {
    Box(modifier.size(size).clip(CircleShape).background(bg).rsPressable(onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Info, "Details", tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun SpotPlay(modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).background(Rs.colors.accentFill).rsPressable(onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.PlayArrow, "Abspielen", tint = Color.White, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun Dots(n: Int, active: Int, alpha: Float, modifier: Modifier) {
    Row(modifier.graphicsLayer { this.alpha = alpha }, horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(n) { i ->
            val d = minOf(abs(i - active), n - abs(i - active))
            val (s, a) = when (d) { 0 -> 1f to 1f; 1 -> 0.8f to 0.55f; 2 -> 0.65f to 0.4f; else -> 0.5f to 0.3f }
            Box(Modifier.size(8.dp).graphicsLayer { scaleX = s; scaleY = s; this.alpha = a }.clip(CircleShape).background(Color.White))
        }
    }
}
