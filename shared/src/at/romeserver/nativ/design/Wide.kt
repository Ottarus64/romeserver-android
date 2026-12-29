package at.romeserver.nativ.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.foundation.gestures.animateScrollBy
import kotlinx.coroutines.launch

/**
 * Reihe mit Pfeilen für die Maus (nur breit): am Rechner wischt niemand – fährt der Zeiger über die Reihe, erscheinen
 * links/rechts runde Pfeile, ein Klick blättert eine gute Bildschirmbreite weiter. [arrowY]: Mitte der Bilder von oben
 * (null = Mitte der ganzen Reihe).
 */
@Composable
fun HoverRow(state: LazyListState, modifier: Modifier = Modifier, arrowY: Dp? = null, content: @Composable BoxScope.() -> Unit) {
    if (!Rs.layout.wide) {
        Box(modifier, content = content)
        return
    }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier.hoverable(hover)) {
        content()
        val step = constraints.maxWidth * 0.78f
        val align = { start: Boolean ->
            if (arrowY == null) (if (start) Alignment.CenterStart else Alignment.CenterEnd)
            else (if (start) Alignment.TopStart else Alignment.TopEnd)
        }
        val y = arrowY?.let { max(0.dp, it - 22.dp) } ?: 0.dp
        RowArrow(hovered && state.canScrollBackward, true, Modifier.align(align(true)).padding(top = y, start = 10.dp)) {
            scope.launch { state.animateScrollBy(-step, tween(420, easing = RsMotion.standard)) }
        }
        RowArrow(hovered && state.canScrollForward, false, Modifier.align(align(false)).padding(top = y, end = 10.dp)) {
            scope.launch { state.animateScrollBy(step, tween(420, easing = RsMotion.standard)) }
        }
    }
}

@Composable
private fun RowArrow(visible: Boolean, left: Boolean, modifier: Modifier, onClick: () -> Unit) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(tween(140)), exit = fadeOut(tween(160))) {
        Box(
            Modifier.size(44.dp).shadow(10.dp, CircleShape).clip(CircleShape).background(Color(0xE6202226))
                .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape).rsPressable(onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (left) Icons.AutoMirrored.Rounded.KeyboardArrowLeft else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                if (left) "Zurück" else "Weiter", tint = Color.White, modifier = Modifier.size(28.dp),
            )
        }
    }
}

/** Seitenrand links/rechts für Reihen (Handy 15 dp, breit mehr) */
@Composable
fun rowPadding(): PaddingValues = PaddingValues(horizontal = Rs.layout.pad)

/** Kartengröße passend zum Layout (Handy unverändert) */
@Composable
fun cardDp(phone: Dp): Dp = phone * Rs.layout.cards

/** Breite des Bereichs, in dem eine Lese-Seite steckt (Downloads in den Einstellungen); null = das ganze Fenster */
val LocalPane = androidx.compose.runtime.compositionLocalOf<Dp?> { null }

/**
 * Lese-Seiten (Meine Anfragen, Downloads, Verwaltung) am Rechner: links bündig mit allen anderen Seiten und über die ganze
 * Breite; nur auf sehr breiten Bildschirmen bleibt rechts Platz ([readEnd]). Die Seiten selbst geben 15 dp dazu. Handy: 0.
 */
@Composable
fun readSide(): Dp {
    LocalPane.current?.let { return max(0.dp, (it - 1760.dp) / 2) + 7.dp }
    return if (Rs.layout.wide) Rs.layout.pad - 15.dp else 0.dp
}

@Composable
fun readEnd(): Dp = if (LocalPane.current != null || !Rs.layout.wide) readSide() else readSide() + max(0.dp, Rs.layout.inner - 1760.dp)

/** Spalten für Zeilen und Abschnitte solcher Seiten: zwei, sobald jede bequem breit ist */
@Composable
fun readCols(): Int = if (Rs.layout.wide && (LocalPane.current ?: Rs.layout.inner) >= 1000.dp) 2 else 1

/**
 * Blätter: am Handy randlos von unten; breit als Fenster in der Mitte (alle Ecken rund) – am Rechner schaut man in die
 * Bildmitte, nicht an den unteren Rand.
 */
@Composable
fun Modifier.sheetBox(max: Dp = 680.dp): Modifier =
    if (Rs.layout.wide) this.fillMaxHeight().wrapContentHeight(Alignment.CenterVertically).padding(vertical = 28.dp).widthIn(max = max) else this

@Composable
fun sheetShape(corner: Dp = 24.dp): androidx.compose.ui.graphics.Shape =
    if (Rs.layout.wide) androidx.compose.foundation.shape.RoundedCornerShape(corner)
    else androidx.compose.foundation.shape.RoundedCornerShape(topStart = corner, topEnd = corner)

/** Raster (Bibliothek, Merkliste, Suche, Person …): breit etwa so groß wie in den Reihen der Startseite, überall gleich */
@Composable
fun gridCell(phone: Dp): Dp = if (Rs.layout.wide) phone * (if (Rs.layout.railWide) 1.355f else 1.21f) else phone

/** Abstände im Raster: breit luftiger, passend zu den größeren Postern */
@Composable
fun gridGap(phone: Dp): Dp = if (Rs.layout.wide) phone + 8.dp else phone

/** Poster je Zeile in Sammlungen: so groß wie in den Reihen der Detailseiten („Ähnliches“, 160 dp) – am Handy zwei */
@Composable
fun setCols(content: Dp): Int =
    if (Rs.layout.wide) ((content + 20.dp) / (108.dp * (if (Rs.layout.railWide) 1.59f else 1.42f) + 20.dp)).toInt().coerceAtLeast(3)
    else ((content + 12.dp) / (cardDp(160.dp) + 12.dp)).toInt().coerceAtLeast(2)

/** Querkarten: Handy das übergebene Maß, breit so viele, dass die Reihe voll ist */
@Composable
fun tileDp(phone: Dp, part: Float = 1f): Dp = if (Rs.layout.wide) Rs.layout.tile * part else phone

/** Bibliotheken: breit etwas kleiner als die übrigen Querkarten */
@Composable
fun libDp(phone: Dp): Dp = if (Rs.layout.wide) Rs.layout.lib else phone

/**
 * Am Rechner bauen Seiten ein Stück über den Rand hinaus vor: was man herunterscrollt, ist samt Bildern schon da, statt
 * erst dann einzublenden (das spart nur am Handy Strom). Main setzt es; Handy und Fototests: gewöhnliche Liste.
 */
val LocalPageList = androidx.compose.runtime.staticCompositionLocalOf<@Composable () -> LazyListState> { { androidx.compose.foundation.lazy.rememberLazyListState() } }
/** dasselbe für Reihen (seitlich) */
val LocalRowList = androidx.compose.runtime.staticCompositionLocalOf<@Composable () -> LazyListState> { { androidx.compose.foundation.lazy.rememberLazyListState() } }

/** Mausrad: am Rechner gleitet die Seite dem Rad nach (Main setzt es); Handy und Fototests: nichts */
val LocalWheel = androidx.compose.runtime.staticCompositionLocalOf<@Composable (androidx.compose.foundation.gestures.ScrollableState) -> Modifier> { { Modifier } }

@Composable
fun Modifier.wheel(state: androidx.compose.foundation.gestures.ScrollableState): Modifier = this.then(LocalWheel.current(state))

@Composable
fun pageListState(): LazyListState = LocalPageList.current()

@Composable
fun rowListState(): LazyListState = LocalRowList.current()

/** Spalten der Poster-Raster am Rechner bei [width] nutzbarer Breite – gleich viele wie in der Bibliothek */
@Composable
fun gridCols(width: Dp): Int = ((width + gridGap(12.dp)) / (gridCell(108.dp) + gridGap(12.dp))).toInt().coerceAtLeast(3)

/**
 * Breite einer Karte, wenn [cols] nebeneinander passen sollen: auf ganze Bildpunkte abgerundet. Mit gebrochenen Breiten
 * rundet jede Karte für sich auf, und die letzte der Reihe bekam den zu kleinen Rest.
 */
@Composable
fun colDp(total: Dp, gap: Dp, cols: Int): Dp = with(androidx.compose.ui.platform.LocalDensity.current) { ((total.toPx().toInt() - gap.roundToPx() * (cols - 1)) / cols).toDp() }

/** Griff der Blätter: am Rechner zieht niemand daran – dort unsichtbar */
@Composable
fun gripTint(alpha: Float): androidx.compose.ui.graphics.Color = if (Rs.layout.wide) androidx.compose.ui.graphics.Color.Transparent else androidx.compose.ui.graphics.Color.White.copy(alpha = alpha)

/** Rand der Raster: Handy wie bisher, breit wie die Reihen */
@Composable
fun gridPad(phone: Dp): Dp = if (Rs.layout.wide) Rs.layout.pad else phone

/**
 * Rahmen der Rechner-App: misst das Fenster, vergrößert die ganze Oberfläche passend und rechnet daraus das Layout.
 * [percent]: eigene Größe aus den Einstellungen (Strg + Plus/Minus). App und Fototests nutzen denselben Rahmen.
 */
@Composable
fun WideFrame(percent: Int = 100, content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    // ganz am Anfang kennt das Fenster seine Größe noch nicht
    val win = at.romeserver.nativ.platform.screenDp()
    val raw = if (win.width < 480.dp) 1366.dp else win.width
    val want = RsLayout.zoom(raw, percent, if (win.height < 300.dp) Dp.Infinity else win.height)
    // Maximieren, Vollbild, neue Größe gewählt: sofort. Beim Ziehen am Rand erst, wenn man kurz innehält – sonst springt
    // mitten in der Bewegung immer wieder die ganze Schrift
    val hold = remember { Hold(raw, percent, want) }
    var calm by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    if (percent != hold.percent || kotlin.math.abs((raw - hold.raw).value) > 120f) hold.z = want
    hold.raw = raw; hold.percent = percent
    androidx.compose.runtime.LaunchedEffect(want) { kotlinx.coroutines.delay(180); if (hold.z != want) { hold.z = want; calm++ } }
    val z = calm.let { hold.z }
    val layout = remember(raw, z) { RsLayout.wide(raw / z) }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * z, d.fontScale),
        LocalLayout provides layout,
        content = content,
    )
}

/** zuletzt benutzte Vergrößerung samt Fensterbreite (kein State: wird beim Zeichnen gleich mitgeführt) */
private class Hold(var raw: Dp, var percent: Int, var z: Float)
