package at.romeserver.nativ.feature.home

import at.romeserver.nativ.design.RsFont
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.AutoAwesome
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
import at.romeserver.nativ.design.LocalPlayWarm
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
import kotlinx.coroutines.launch

private const val LOOP = 10_000
private const val AUTO_MS = 8_000L

/**
 * Spotlight (wie im Web / bei Afinity): großes Bild randlos von ganz oben, darauf Logo (sonst Titel), Infozeile und Genres.
 * Beim Wischen gleitet nur das Bild – Text und Logo bleiben stehen und blenden über, die Punkte treten kurz zurück.
 * Blättert alle 8 s von selbst weiter, solange niemand wischt (und nur, solange es zu sehen ist).
 */
@OptIn(ExperimentalFoundationApi::class)
/** Spotlight wechselt von selbst (Einstellungen → Aussehen) – Root stellt es bereit */
val LocalSpotAuto = androidx.compose.runtime.compositionLocalOf { true }

@Composable
fun Spotlight(
    items: List<SpotItem>, height: Dp, onOpen: (SpotItem) -> Unit, onPlay: (SpotItem) -> Unit, modifier: Modifier = Modifier,
    /** Knopf rechts: Abspielen (Bibliothek) oder Anfragen (Seerr) */
    action: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.PlayArrow, actionLabel: String = "Abspielen",
    /** Titel der Bibliothek: die gezeigte Detailseite schon vorbereiten (bei Seerr gibt es dafür nichts) */
    warm: Boolean = true,
    /** bleibt ein Titel eine Weile stehen (z. B. Seerr-Angaben vorladen) */
    onSettle: ((SpotItem) -> Unit)? = null,
    /** kleine Zeile über dem Titel (z. B. warum empfohlen) */
    label: (SpotItem) -> String? = { null },
) {
    if (items.isEmpty()) return
    if (Rs.layout.wide) { WideSpotlight(items, height, onOpen, onPlay, modifier, action, actionLabel, warm, onSettle, label); return }
    val n = items.size
    val pager = rememberPagerState(initialPage = if (n > 1) (LOOP / 2) - (LOOP / 2) % n else 0) { if (n > 1) LOOP else 1 }
    // Ändert sich die Liste (am anderen Gerät weitergeschaut), bleibt der gezeigte Titel stehen: Seite → Titel neu verankern
    val last = remember { arrayOfNulls<String>(1) }
    val anchor = remember(items.map { it.id }) {
        val p = pager.currentPage
        items.indexOfFirst { it.id == last[0] }.let { i -> (if (i >= 0) i else p % n) - p }
    }
    fun at(page: Int) = Math.floorMod(page + anchor, n)
    val bg = Rs.colors.bg
    // von selbst weiter (abschaltbar: Einstellungen → Aussehen)
    val auto = at.romeserver.nativ.design.LocalAutoPlay.current && LocalSpotAuto.current
    val turn = androidx.compose.runtime.rememberCoroutineScope()
    if (n > 1 && auto) {
        LaunchedEffect(pager.settledPage, pager.isScrollInProgress) {
            if (pager.isScrollInProgress) return@LaunchedEffect
            delay(AUTO_MS)
            // Blättern außerhalb dieses Effekts: es setzt selbst „wird gescrollt“ – das startete den Effekt neu und brach
            // das eigene Blättern gleich wieder ab (deshalb lief der Balken voll und nichts passierte)
            turn.launch { pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(750, easing = RsMotion.standard)) }
        }
    }
    val pos by remember { derivedStateOf { pager.currentPage + pager.currentPageOffsetFraction } }
    val near = pos.roundToInt()
    val off = pos - near
    val cur = items[at(near)]
    androidx.compose.runtime.SideEffect { last[0] = cur.id }
    // Fortschritt bis zum nächsten Bild (füllt den aktiven Punkt): läuft nur, solange niemand wischt
    val prog = remember { androidx.compose.animation.core.Animatable(if (auto) 0f else 0.4f) }
    if (auto) LaunchedEffect(pager.settledPage, pager.isScrollInProgress) {
        prog.snapTo(0f)
        if (n > 1 && !pager.isScrollInProgress) prog.animateTo(1f, tween(AUTO_MS.toInt(), easing = androidx.compose.animation.core.LinearEasing))
    }
    // das gezeigte Bild schon vorbereiten (wer tippt, landet sofort auf der fertigen Seite)
    val pre = at.romeserver.nativ.design.LocalPrefetch.current
    val playWarm = LocalPlayWarm.current
    if (onSettle != null) LaunchedEffect(cur.id) { delay(1_200); onSettle(cur) }
    if (warm) LaunchedEffect(cur.id, cur.play) {
        delay(1_200)
        pre(at.romeserver.nativ.data.MediaCard(id = cur.id, title = cur.title, backdropUrl = cur.backdropUrl, logoUrl = cur.logoUrl))
        // bleibt man länger auf dem Titel, auch das Abspielen vorbereiten (Knopf ▶ startet dann sofort)
        delay(1_800)
        playWarm(cur.play ?: cur.id)
    }

    Box(modifier.fillMaxWidth().height(height)) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { page ->
            val it = items[at(page)]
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
            label(cur)?.let { l ->
                Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFFFFD84D), modifier = Modifier.size(15.dp))
                    RsText(l, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold), Color.White.copy(alpha = 0.92f), Modifier.padding(start = 7.dp), maxLines = 1)
                }
            }
            if (cur.logoUrl != null) {
                AsyncImage(filterQuality = at.romeserver.nativ.design.imageQuality(),
                    model = cur.logoUrl,
                    contentDescription = cur.title,
                    contentScale = ContentScale.Fit,
                    // etwas größer als bisher (280 × 104)
                    modifier = Modifier.widthIn(max = 330.dp).heightIn(max = 128.dp).fillMaxWidth(0.82f),
                )
            } else {
                RsText(
                    cur.title,
                    TextStyle(fontFamily = RsFont.family, fontSize = 32.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
                    Color.White, maxLines = 2, align = TextAlign.Center,
                )
            }
            if (cur.meta.isNotEmpty()) MetaRow(cur.meta, Modifier.padding(top = 16.dp), color = Color.White.copy(alpha = 0.94f), center = true, size = 16f)
            cur.genres?.let { RsText(it, Rs.type.body.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Medium), Color.White.copy(alpha = 0.78f), Modifier.padding(top = 9.dp), align = TextAlign.Center) }
        }
        // Leiste unten: Info links, Punkte in der Mitte, Abspielen rechts (wechselt nicht mit)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp).padding(start = 18.dp, end = 18.dp, bottom = 8.dp)) {
            SpotRound(Modifier.align(Alignment.CenterStart), 44.dp, Color.Black.copy(alpha = 0.32f)) { onOpen(cur) }
            // ohne Wechsel von selbst: aktiver Punkt einfach voll (kein Balken, der nie ankommt)
            Dots(n, pos + anchor, if (LocalSpotAuto.current) prog.value else 1f, Modifier.align(Alignment.Center))
            SpotPlay(Modifier.align(Alignment.CenterEnd), action, actionLabel) { onPlay(cur) }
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
private fun SpotPlay(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).background(Rs.colors.accentFill).rsPressable(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Rs.colors.onAccent, modifier = Modifier.size(if (icon == Icons.Rounded.PlayArrow) 30.dp else 27.dp))
    }
}

/**
 * Punkte: der aktive wird zur Kapsel und füllt sich bis zum nächsten Bild; beim Wischen wandert die Kapsel fließend
 * mit dem Finger von Punkt zu Punkt (Breite und Helligkeit folgen der Position).
 */
@Composable
private fun Dots(n: Int, pos: Float, progress: Float, modifier: Modifier) {
    val p = ((pos % n) + n) % n
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(n) { i ->
            // Nähe zur aktuellen Stelle (im Kreis gerechnet): 1 = aktiv, 0 = weit weg
            val dist = abs(p - i).let { minOf(it, n - it) }
            val near = (1f - dist).coerceIn(0f, 1f)
            val w = 7.dp + 17.dp * near
            Box(
                Modifier.width(w).height(7.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.32f + 0.18f * near)),
            ) {
                // Füllung nur im (fast) ganz aktiven Punkt
                if (near > 0.5f) Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).graphicsLayer { alpha = (near - 0.5f) * 2f }.background(Color.White))
            }
        }
    }
}
