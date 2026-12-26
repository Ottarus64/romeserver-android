package at.romeserver.desktop.player

import androidx.compose.foundation.layout.offset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.desktop.DesktopWindow
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.MoodMode
import at.romeserver.nativ.data.SkipMode
import at.romeserver.nativ.design.LocalRsColors
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.platform.BackHandler
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.model.api.MediaSegmentType
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class Menu { AUDIO, SUBTITLES, SPEED, QUALITY, CHAPTERS }
private enum class Panel { EPISODES, INFO }
private const val NEXT_SECONDS = 30

/** Intro ganz am Anfang (HBO-Logo davor …): Knopf frühestens nach 4 s */
private fun showFrom(sg: Segment): Long =
    if (sg.type == MediaSegmentType.INTRO && sg.startMs < 15_000) maxOf(sg.startMs, 4_000L).coerceAtMost(sg.endMs - 4_000) else sg.startMs

/**
 * Player-Seite am Rechner: Bild von mpv, darüber die Bedienung wie am Handy – aber für Maus und Tastatur:
 * Mausbewegung zeigt die Bedienung (nach 3 s Ruhe geht sie samt Zeiger), Klick = Pause, Doppelklick = Vollbild,
 * Zeitleiste mit Vorschaubild beim Darüberfahren, Lautstärke am Rad bzw. Regler.
 */
@Composable
fun LinuxPlayerRoute(graph: AppGraph, r: Route.Player, back: () -> Unit) {
    val session = graph.sessions.session.value ?: return
    val scope = rememberCoroutineScope()
    val ctl = remember(r.id) { LinuxPlayer(graph, session, r.id, scope, r.shuffle) }
    DisposableEffect(ctl) {
        ctl.begin(r.fromStart, r.audio, r.sub)
        // Bildschirmschoner/Ruhezustand aus, solange der Player offen ist
        val inhibit = ScreenAwake.hold()
        // Vollbild wie beim letzten Mal
        if (graph.prefs.getBoolean("rs-player-full", false)) DesktopWindow.fullscreen(true)
        onDispose {
            ctl.release()
            inhibit.release()
            DesktopWindow.fullscreen(false)
        }
    }
    // Farbe im Player = Farbstimmung des Titels (bei Folgen der Serie), wie am Handy
    val look by graph.look.look.collectAsState()
    val mood by graph.look.global.collectAsState()
    val pp by graph.play.state.collectAsState()
    val base = Rs.colors
    val art = ctl.moodArt
    var titleMood by remember { mutableStateOf(graph.look.cached(r.id)) }
    LaunchedEffect(art?.key, look.mood) {
        val a = art ?: return@LaunchedEffect
        if (look.mood == MoodMode.AUS) return@LaunchedEffect
        titleMood = graph.look.cached(a.key) ?: runCatching { graph.look.moodOf(a.key, a.backdrop, a.poster) }.getOrNull() ?: titleMood
    }
    val colors = if (look.mood == MoodMode.AUS || !pp.playerMood) base else base.withMood(titleMood ?: mood)
    androidx.compose.runtime.CompositionLocalProvider(LocalRsColors provides colors) {
        PlayerScreen(graph, ctl, back)
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun PlayerScreen(
    graph: AppGraph?, ctl: PlayerModel, back: () -> Unit, pp0: at.romeserver.nativ.data.PlaySettings = at.romeserver.nativ.data.PlaySettings(),
    /** nur für die Bildschirmfotos: gleich mit offenem Menü/Feld (Folgen, Info, Untertitel …) */
    shot: String? = null,
) {
    val pp = graph?.play?.state?.collectAsState()?.value ?: pp0
    var controls by remember { mutableStateOf(true) }
    // Verlassen: erst schwarz, dann aus dem Vollbild, dann erst die Seite. Sonst ordnet sich die schon sichtbare Seite
    // beim Verkleinern des Fensters noch einmal neu an (alles sprang)
    var leaving by remember { mutableStateOf(false) }
    val leave: () -> Unit = { leaving = true }
    val window = androidx.compose.ui.platform.LocalWindowInfo.current
    LaunchedEffect(leaving) {
        if (!leaving) return@LaunchedEffect
        if (ctl.isPlaying) ctl.togglePause()
        delay(130)
        if (!DesktopWindow.isFullscreen) { back(); return@LaunchedEffect }
        val was = window.containerSize
        DesktopWindow.fullscreen(false)
        // bis das Fenster seine neue Größe hat und sie zwei Blicke lang hält (höchstens eine gute halbe Sekunde)
        withTimeoutOrNull(650) {
            var last = was; var calm = 0
            while (calm < 2) { delay(45); val n = window.containerSize; calm = if (n != was && n == last) calm + 1 else 0; last = n }
        }
        back()
    }
    var lastMove by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var poke by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(Menu.entries.firstOrNull { it.name == shot }) }
    var panel by remember { mutableStateOf(Panel.entries.firstOrNull { it.name == shot }) }
    var pos by remember { mutableLongStateOf(0L) }
    var buf by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var scrub by remember { mutableStateOf<Long?>(null) }
    var volHint by remember { mutableIntStateOf(0) }
    var outroDismissed by remember(ctl.currentId) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val full = DesktopWindow.isFullscreen

    BackHandler(enabled = menu != null || panel != null) { menu = null; panel = null }
    BackHandler(enabled = menu == null && panel == null && full && !leaving) { DesktopWindow.fullscreen(false); graph?.prefs?.edit()?.putBoolean("rs-player-full", false)?.apply() }
    BackHandler(enabled = menu == null && panel == null && !full && !leaving, onBack = leave)

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(ctl) {
        while (true) {
            pos = ctl.shownPosition()
            buf = ctl.bufferedMs
            dur = ctl.durationMs.takeIf { it > 0 } ?: ctl.knownDurationMs
            delay(if (controls) 200 else 500)
        }
    }
    // Bedienung geht nach 3 s ohne Mausbewegung (beim Abspielen); der Zeiger mit ihr
    LaunchedEffect(controls, ctl.isPlaying, poke, menu, panel, scrub) {
        if (controls && ctl.isPlaying && menu == null && panel == null && scrub == null && shot == null) { delay(3_000); controls = false }
    }
    LaunchedEffect(volHint) { if (volHint > 0) { delay(1_100); volHint = 0 } }

    val toggleFull: () -> Unit = {
        val now = !DesktopWindow.isFullscreen
        DesktopWindow.fullscreen(now)
        graph?.prefs?.edit()?.putBoolean("rs-player-full", now)?.apply()
        Unit
    }

    val segment = ctl.segments.firstOrNull { pos >= showFrom(it) && pos < it.endMs - 1_000 }?.takeIf { !ctl.intro }
    val mode = when (segment?.type) { MediaSegmentType.INTRO -> pp.skipIntro; MediaSegmentType.OUTRO -> pp.skipOutro; else -> SkipMode.KNOPF }
    val outroNext = ctl.settled && segment?.type == MediaSegmentType.OUTRO && ctl.next != null && !outroDismissed && mode != SkipMode.AUS
    var autoDone by remember { mutableStateOf(setOf<Long>()) }
    LaunchedEffect(segment?.startMs, mode) {
        val sg = segment ?: return@LaunchedEffect
        if (mode != SkipMode.AUTO || sg.startMs in autoDone) return@LaunchedEffect
        autoDone = autoDone + sg.startMs
        if (sg.type == MediaSegmentType.OUTRO && ctl.next != null && pp.autoNext) ctl.playNext() else { ctl.seek(sg.endMs); pos = sg.endMs }
    }

    // unsichtbarer Zeiger, solange die Bedienung zu ist
    val hideCursor = !leaving && !(controls || menu != null || panel != null || ctl.error != null)
    LaunchedEffect(hideCursor) { at.romeserver.desktop.MouseCursor.hide(hideCursor) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { at.romeserver.desktop.MouseCursor.hide(false) } }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(focus).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val handled = when (e.key) {
                    Key.Spacebar, Key.K, Key.MediaPlayPause -> { ctl.togglePause(); true }
                    Key.DirectionLeft, Key.J -> { ctl.seekBy(-pp.backMs.toLong()); pos = ctl.shownPosition(); true }
                    Key.DirectionRight, Key.L -> { ctl.seekBy(pp.fwdMs.toLong()); pos = ctl.shownPosition(); true }
                    Key.DirectionUp -> { ctl.changeVolume(ctl.volume + 5); volHint++; true }
                    Key.DirectionDown -> { ctl.changeVolume(ctl.volume - 5); volHint++; true }
                    Key.M -> { ctl.toggleMute(); volHint++; true }
                    Key.F -> { toggleFull(); true }
                    Key.N -> { if (ctl.next != null) ctl.playNext(); true }
                    Key.P -> { if (ctl.previous != null) ctl.playPrevious(); true }
                    Key.S -> { segment?.let { ctl.seek(it.endMs) }; true }
                    Key.Z -> { ctl.toggleZoom(); true }
                    Key.I -> { panel = if (panel == Panel.INFO) null else Panel.INFO; if (panel == Panel.INFO) controls = false; true }
                    Key.E -> { if (ctl.episodes.size > 1) panel = if (panel == Panel.EPISODES) null else Panel.EPISODES; true }
                    Key.C -> { menu = if (menu == Menu.SUBTITLES) null else Menu.SUBTITLES; controls = true; true }
                    Key.A -> { if (ctl.audioStreams.size > 1) { menu = if (menu == Menu.AUDIO) null else Menu.AUDIO; controls = true }; true }
                    Key.Comma -> { ctl.changeSpeed((ctl.speed - 0.25f).coerceAtLeast(0.5f)); true }
                    Key.Period -> { ctl.changeSpeed((ctl.speed + 0.25f).coerceAtMost(2f)); true }
                    else -> if (e.isCtrlPressed && e.key == Key.W) { leave(); true } else false
                }
                if (handled && e.key != Key.Spacebar && e.key != Key.I) { controls = true; poke++ }
                handled
            }
            .onPointerEvent(PointerEventType.Move) { ev ->
                // nur echte Bewegung zählt: ändert sich unter dem ruhenden Zeiger etwas (Knöpfe blenden aus, der Zeiger wird
                // unsichtbar), meldet das Fenster dieselbe Stelle noch einmal – die Bedienung kam dadurch immer wieder
                val p = ev.changes.firstOrNull()?.position
                val from = lastMove
                if (p != null && (from == null || (p - from).getDistance() > 1.5f)) { lastMove = p; if (from != null || !controls) { controls = true; poke++ } }
            }
            .onPointerEvent(PointerEventType.Scroll) { ev ->
                val dy = ev.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                if (dy != 0f && menu == null && panel == null) { ctl.changeVolume(ctl.volume - (dy * 4).roundToInt()); volHint++ }
            }
            .pointerHoverIcon(PointerIcon.Default),
    ) {
        VideoSurface(ctl, Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(
                onTap = {
                    when {
                        menu != null || panel != null -> { menu = null; panel = null }
                        else -> { ctl.togglePause(); controls = true; poke++ }
                    }
                },
                onDoubleTap = { toggleFull(); ctl.togglePause() },
            )
        })

        if (ctl.buffering && ctl.error == null && (controls || !ctl.quiet)) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(52.dp), color = Rs.colors.accent, strokeWidth = 3.dp)
        }

        AnimatedVisibility(controls && !leaving && ctl.error == null && panel != Panel.INFO, enter = fadeIn(tween(160)), exit = fadeOut(tween(260))) {
            Controls(
                ctl, pos, buf, dur, scrub, full,
                onScrub = { scrub = it; poke++ }, onScrubEnd = { v -> ctl.seek(v); pos = v; scrub = null; poke++ },
                onMenu = { menu = if (menu == it) null else it; poke++ }, back = leave,
                onEpisodes = { panel = Panel.EPISODES }, onInfo = { panel = Panel.INFO; controls = false }, onFull = toggleFull,
                onVolume = { ctl.changeVolume(it); poke++ },
            )
        }

        // Lautstärke (Rad/Tasten), wenn die Bedienung zu ist
        AnimatedVisibility(volHint > 0 && !controls, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(120)), exit = fadeOut(tween(200))) {
            Row(
                Modifier.padding(top = 32.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (ctl.muted || ctl.volume == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.width(160.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(if (ctl.muted) 0f else (ctl.volume / 100f).coerceIn(0f, 1f)).background(Color.White))
                }
                Spacer(Modifier.width(10.dp))
                RsText("${if (ctl.muted) 0 else ctl.volume} %", Rs.type.cardTitle.copy(fontFeatureSettings = "tnum"), Color.White, Modifier.width(48.dp))
            }
        }

        // Abschnitt überspringen (Intro, Rückblick …)
        val skip = segment?.takeIf { !outroNext && mode == SkipMode.KNOPF }
        at.romeserver.nativ.player.SkipButton(
            skip?.let { it.startMs to it.label }, controls, low = 48.dp, high = 150.dp, Modifier.align(Alignment.BottomEnd), inner = Modifier.padding(end = 36.dp),
        ) { skip?.let { ctl.seek(it.endMs) } }

        menu?.let { m -> MenuCard(ctl, m, pos) { menu = null; poke++; runCatching { focus.requestFocus() } } }

        AnimatedVisibility(panel == Panel.EPISODES, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable(remember { MutableInteractionSource() }, indication = null) { panel = null })
        }
        AnimatedVisibility(
            panel == Panel.EPISODES, Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(tween(260)) { it } + fadeIn(tween(200)), exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(180)),
        ) {
            EpisodesList(ctl.episodes, ctl.currentId) { id -> panel = null; ctl.playEpisode(id) }
        }
        AnimatedVisibility(panel == Panel.INFO, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) { InfoCard(ctl) { panel = null } }

        // nächste Folge: beim Abspann (ersetzt „Abspann überspringen“), sonst am Ende der Folge
        val nx = ctl.next
        var nextFor by remember(ctl.currentId) { mutableStateOf<String?>(null) }
        LaunchedEffect(outroNext, nx?.id) { if (nx != null && outroNext) nextFor = nx.id }
        if (nx != null && ((nextFor == nx.id && !outroDismissed) || ctl.ended)) {
            NextCard(nx, auto = pp.autoNext, running = ctl.isPlaying || ctl.ended, onPlay = { ctl.playNext() }, onCancel = { if (ctl.ended) leave() else outroDismissed = true })
        }

        // Zufall: am Anfang kurz zeigen, welche Folge es geworden ist
        var shown by remember { mutableStateOf<String?>(null) }
        val picked = ctl.episodes.firstOrNull { it.id == ctl.currentId }?.takeIf { ctl.shuffle > 0 && ctl.settled && shown != ctl.currentId }
        LaunchedEffect(picked?.id) { val p = picked ?: return@LaunchedEffect; delay(9_000); shown = p.id }
        AnimatedVisibility(picked != null && !controls && panel == null && menu == null, Modifier.matchParentSize(), enter = fadeIn(tween(260)), exit = fadeOut(tween(200))) {
            val e = picked ?: return@AnimatedVisibility
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) { ShuffleCard(e) { shown = e.id } }
        }

        ctl.error?.let { msg ->
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                RsText(msg, Rs.type.body.copy(fontWeight = FontWeight.SemiBold), Color.White)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Rs.colors.accentFill).rsPressable { ctl.retry() }.padding(horizontal = 22.dp, vertical = 11.dp)) {
                        RsText("Erneut versuchen", Rs.type.button, Rs.colors.onAccent)
                    }
                    Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Rs.colors.button).rsPressable(leave).padding(horizontal = 22.dp, vertical = 11.dp)) {
                        RsText("Zurück", Rs.type.button, Color.White)
                    }
                }
            }
        }
        // Vorhang beim Verlassen
        AnimatedVisibility(leaving, enter = fadeIn(tween(110)), exit = fadeOut(tween(0))) { Box(Modifier.fillMaxSize().background(Color.Black)) }
    }
}

/** Fläche, auf der das Bild von mpv liegt: holt jedes neue Bild ab und zeichnet es; meldet die Größe an mpv */
@Composable
private fun VideoSurface(ctl: PlayerModel, modifier: Modifier) {
    var frame by remember { mutableStateOf<org.jetbrains.skia.Image?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    // abgelöste Bilder erst ein paar Bilder später freigeben: Skia zeichnet je nach Ausgabe (Software) verzögert –
    // sofort freigegeben bliebe die Fläche schwarz
    val retired = remember { ArrayDeque<org.jetbrains.skia.Image>() }
    // nur zeichnen, wenn mpv ein neues Bild hat (angehalten ruht alles)
    LaunchedEffect(ctl) {
        while (true) {
            ctl.awaitFrame()
            ctl.takeFrame()?.let { img ->
                frame?.let(retired::addLast)
                frame = img
                tick++
                while (retired.size > 3) retired.removeFirst().close()
            }
        }
    }
    DisposableEffect(Unit) { onDispose { frame?.close(); frame = null; retired.forEach { it.close() }; retired.clear() } }
    Canvas(modifier.onSizeChanged { ctl.resize(it.width, it.height) }) {
        if (tick < 0) return@Canvas
        val img = frame ?: return@Canvas
        drawIntoCanvas { c ->
            c.nativeCanvas.drawImageRect(
                img, org.jetbrains.skia.Rect.makeWH(img.width.toFloat(), img.height.toFloat()),
                org.jetbrains.skia.Rect.makeWH(size.width, size.height),
                org.jetbrains.skia.SamplingMode.LINEAR, null, true,
            )
        }
    }
}

@Composable
private fun Controls(
    ctl: PlayerModel, pos: Long, buf: Long, dur: Long, scrub: Long?, full: Boolean,
    onScrub: (Long) -> Unit, onScrubEnd: (Long) -> Unit, onMenu: (Menu) -> Unit, back: () -> Unit,
    onEpisodes: () -> Unit, onInfo: () -> Unit, onFull: () -> Unit, onVolume: (Int) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.6f), 0.22f to Color.Transparent, 0.66f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
        // oben: zurück, Titel; rechts Folgen
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Round(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück (Esc)", 46, onClick = back)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                RsText(ctl.title, Rs.type.button.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold), Color.White)
                ctl.subtitle?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 14.5.sp), Color.White.copy(alpha = 0.75f)) }
            }
            if (ctl.episodes.size > 1 && !ctl.intro) {
                Row(
                    Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.14f)).rsPressable(onEpisodes).padding(start = 14.dp, end = 18.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.VideoLibrary, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    RsText("Folgen", Rs.type.cardTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), Color.White)
                }
            }
        }
        // Mitte: vorherige, Abspielen/Pause, nächste
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(64.dp), verticalAlignment = Alignment.CenterVertically) {
            val prev = ctl.previous != null && !ctl.intro
            val next = ctl.next != null && !ctl.intro
            // Zufall: beide stehen beschriftet unten rechts
            val sides = ctl.shuffle == 0 && (prev || next)
            if (sides) Box(Modifier.size(56.dp)) { if (prev) Round(Icons.Rounded.SkipPrevious, "Vorherige Folge (P)", 56, bg = false, onClick = ctl::playPrevious) }
            if (!ctl.buffering) Round(if (ctl.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (ctl.isPlaying) "Pause (Leertaste)" else "Abspielen (Leertaste)", 84, onClick = ctl::togglePause)
            else Spacer(Modifier.size(84.dp))
            if (sides) Box(Modifier.size(56.dp)) { if (next) Round(Icons.Rounded.SkipNext, "Nächste Folge (N)", 56, bg = false, onClick = ctl::playNext) }
        }
        if (ctl.intro) {
            RsText("Intro wird abgespielt", Rs.type.button.copy(fontSize = 17.sp), Color.White.copy(alpha = 0.9f), Modifier.align(Alignment.BottomStart).padding(start = 36.dp, bottom = 44.dp))
            return@Box
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 32.dp, end = 32.dp, bottom = 18.dp)) {
            val shown = scrub ?: pos
            Row(verticalAlignment = Alignment.CenterVertically) {
                val num = Rs.type.cardTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
                RsText(time(shown), num, Color.White, Modifier.width(76.dp))
                val marks = if (dur > 0) ctl.chapters.map { it.startMs.toFloat() / dur }.filter { it > 0.005f && it < 0.995f } else emptyList()
                SeekBar(ctl, shown, buf, dur, marks, scrub != null, Modifier.weight(1f), onScrub, onScrubEnd)
                RsText("−" + time((dur - shown).coerceAtLeast(0)), num, Color.White.copy(alpha = 0.8f), Modifier.width(88.dp).padding(start = 12.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (ctl.audioStreams.size > 1) Round(Icons.Rounded.Audiotrack, "Tonspur (A)", 46, bg = false) { onMenu(Menu.AUDIO) }
                Round(Icons.Rounded.Subtitles, "Untertitel (C)", 46, bg = false) { onMenu(Menu.SUBTITLES) }
                Round(Icons.Rounded.Speed, "Geschwindigkeit", 46, bg = false) { onMenu(Menu.SPEED) }
                if (!ctl.fromDevice) Round(QualityIcon, "Qualität", 46, bg = false) { onMenu(Menu.QUALITY) }
                if (ctl.chapters.size > 1) Round(ChapterIcon, "Kapitel", 46, bg = false) { onMenu(Menu.CHAPTERS) }
                Round(Icons.Outlined.Info, "Infos zur Wiedergabe (I)", 46, bg = false, onClick = onInfo)
                Spacer(Modifier.width(10.dp))
                VolumeControl(ctl, onVolume)
                Spacer(Modifier.weight(1f))
                if (ctl.shuffle > 0) {
                    if (ctl.previous != null) Round(Icons.Rounded.SkipPrevious, "Vorherige Folge (P)", 46, bg = false, onClick = ctl::playPrevious)
                    if (ctl.next != null) Row(
                        Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.14f)).rsPressable(ctl::playNext).padding(start = 12.dp, end = 18.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        RsText("Nächste Folge", Rs.type.cardTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), Color.White)
                    }
                }
                Round(if (full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (full) "Vollbild beenden (F)" else "Vollbild (F)", 46, bg = false, onClick = onFull)
            }
        }
    }
}

/** Lautstärke: Zeichen (Klick = stumm) und ein Regler, der beim Darüberfahren aufgeht */
@Composable
private fun VolumeControl(ctl: PlayerModel, onVolume: (Int) -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Row(Modifier.hoverable(hover), verticalAlignment = Alignment.CenterVertically) {
        Round(if (ctl.muted || ctl.volume == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "Ton aus/an (M)", 46, bg = false, onClick = ctl::toggleMute)
        AnimatedVisibility(hovered, enter = fadeIn(tween(120)), exit = fadeOut(tween(200))) {
            val acc = Rs.colors.accent
            Box(
                Modifier.width(120.dp).height(30.dp).pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull() ?: continue
                            if (ch.pressed) onVolume((ch.position.x / size.width * 100).roundToInt().coerceIn(0, 100))
                        }
                    }
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                val f = if (ctl.muted) 0f else (ctl.volume / 100f).coerceIn(0f, 1f)
                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                    drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = r)
                    drawRoundRect(acc, size = Size(size.width * f, size.height), cornerRadius = r)
                }
                Box(Modifier.offset(x = 120.dp * f - 6.dp).size(12.dp).clip(CircleShape).background(Color.White))
            }
        }
    }
}

@Composable
private fun Round(icon: ImageVector, label: String, size: Int, bg: Boolean = true, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.size(size.dp).clip(CircleShape).hoverable(hover)
            .background(when { bg -> Color.Black.copy(alpha = if (hovered) 0.5f else 0.35f); hovered -> Color.White.copy(alpha = 0.12f); else -> Color.Transparent })
            .rsPressable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size((size * 0.54f).dp))
    }
}

/**
 * Zeitleiste: gepuffert hell, gesehen in der Akzentfarbe. Darüberfahren zeigt Vorschaubild und Zeit der Stelle,
 * Klicken springt, Ziehen spult (mit Vorschau).
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun SeekBar(
    ctl: PlayerModel, pos: Long, buf: Long, dur: Long, marks: List<Float>, dragging: Boolean, modifier: Modifier,
    onScrub: (Long) -> Unit, onEnd: (Long) -> Unit,
) {
    val density = LocalDensity.current
    var hoverX by remember { mutableStateOf<Float?>(null) }
    var wPx by remember { mutableIntStateOf(1) }
    BoxWithConstraints(
        modifier.height(40.dp).onSizeChanged { wPx = it.width.coerceAtLeast(1) }
            .onPointerEvent(PointerEventType.Move) { hoverX = it.changes.firstOrNull()?.position?.x }
            .onPointerEvent(PointerEventType.Exit) { hoverX = null }
            .pointerInput(dur) {
                awaitPointerEventScope {
                    var down = false
                    var last = 0L
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull() ?: continue
                        val t = if (dur > 0) (ch.position.x / size.width * dur).toLong().coerceIn(0, dur) else 0L
                        if (ch.pressed) { down = true; last = t; onScrub(t); ch.consume() }
                        else if (down) { down = false; onEnd(last) }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val f = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val fb = if (dur > 0) (buf.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val acc = Rs.colors.accent
        val hovered = hoverX != null
        Canvas(Modifier.fillMaxWidth().height(if (dragging || hovered) 6.dp else 4.dp)) {
            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2, size.height / 2)
            drawRoundRect(Color.White.copy(alpha = 0.22f), cornerRadius = r)
            drawRoundRect(Color.White.copy(alpha = 0.35f), size = Size(size.width * fb, size.height), cornerRadius = r)
            hoverX?.let { hx -> if (!dragging) drawRoundRect(Color.White.copy(alpha = 0.25f), size = Size(hx.coerceIn(0f, size.width), size.height), cornerRadius = r) }
            drawRoundRect(acc, size = Size(size.width * f, size.height), cornerRadius = r)
        }
        val knob = if (dragging || hovered) 16.dp else 12.dp
        val x = with(density) { (wPx * f).toDp() } - knob / 2
        Box(Modifier.offset(x = x).size(knob).clip(CircleShape).background(Color.White))
        // Vorschau: beim Ziehen an der Stelle, sonst beim Darüberfahren
        val previewMs = if (dragging) pos else hoverX?.let { hx -> if (dur > 0) (hx / wPx * dur).toLong().coerceIn(0, dur) else null }
        if (previewMs != null && dur > 0) {
            val thumbW = 224.dp
            val maxX = with(density) { wPx.toDp() } - thumbW
            val at = with(density) { (if (dragging) wPx * f else hoverX ?: 0f).toDp() }
            val px = (at - thumbW / 2).coerceIn(0.dp, maxX.coerceAtLeast(0.dp))
            Preview(ctl, previewMs, thumbW, Modifier.offset(x = px, y = (-(if (ctl.trick != null) 104 else 30)).dp))
        }
    }
}

/** Vorschaubild (Trickplay-Kachel), Kapitel und Zeit einer Stelle */
@Composable
private fun Preview(ctl: PlayerModel, posMs: Long, width: Dp, modifier: Modifier) {
    val info = ctl.trick
    val chapter = ctl.chapters.lastOrNull { it.startMs <= posMs }?.name?.takeIf { ctl.chapters.size > 1 }
    Column(modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        if (info != null) {
            val per = (info.tileWidth * info.tileHeight).coerceAtLeast(1)
            val n = (posMs / info.interval.coerceAtLeast(1)).toInt().coerceIn(0, (info.thumbnailCount - 1).coerceAtLeast(0))
            val tile by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, ctl.currentId, n / per) { value = ctl.tile(n / per) }
            val inTile = n % per
            Box(
                Modifier.fillMaxWidth().aspectRatio(info.width.toFloat() / info.height.coerceAtLeast(1)).clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.6f)).border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
            ) {
                tile?.let { img ->
                    Canvas(Modifier.fillMaxSize()) {
                        drawImage(
                            img, srcOffset = IntOffset((inTile % info.tileWidth) * info.width, (inTile / info.tileWidth) * info.height),
                            srcSize = IntSize(info.width, info.height), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RsText(time(posMs), Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), Color.White)
            chapter?.let { RsText("  ·  $it", Rs.type.cardSub, Color.White.copy(alpha = 0.8f), maxLines = 1) }
        }
    }
}

@Composable
private fun MenuCard(ctl: PlayerModel, m: Menu, pos: Long, close: () -> Unit) {
    if (ctl.tracksVersion < 0) return
    var searching by remember(m) { mutableStateOf(false) }
    if (m == Menu.SUBTITLES && searching) { SubtitleSearch(ctl, back = { searching = false }, close = close); return }
    val items: List<Triple<String, Boolean, () -> Unit>> = when (m) {
        Menu.AUDIO -> ctl.audioStreams.map { s -> Triple(s.displayTitle ?: s.language ?: "Tonspur ${s.index}", s.index == ctl.audioIndex, { ctl.selectAudio(s.index); close() }) }
        Menu.SUBTITLES -> listOf(Triple("Aus", ctl.subIndex < 0, { ctl.selectSubtitle(-1); close() })) +
            ctl.subtitleStreams.map { s -> Triple(s.displayTitle ?: s.language ?: "Untertitel ${s.index}", s.index == ctl.subIndex, { ctl.selectSubtitle(s.index); close() }) } +
            (if (!ctl.fromDevice) listOf(Triple("Untertitel suchen", false, { searching = true })) else emptyList())
        Menu.SPEED -> listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).map { v -> Triple(if (v == 1f) "Normal" else "${v.toString().replace('.', ',')}×", abs(ctl.speed - v) < 0.01f, { ctl.changeSpeed(v); close() }) }
        Menu.QUALITY -> ctl.qualities().map { q -> Triple(q.label, q.bitrate == ctl.quality, { if (q.bitrate != ctl.quality) ctl.changeQuality(q.bitrate); close() }) }
        Menu.CHAPTERS -> {
            val cur = ctl.chapters.indexOfLast { it.startMs <= pos }
            ctl.chapters.mapIndexed { i, c -> Triple("${time(c.startMs)}   ${c.name}", i == cur, { ctl.seek(c.startMs); close() }) }
        }
    }
    val title = when (m) { Menu.AUDIO -> "Tonspur"; Menu.SUBTITLES -> "Untertitel"; Menu.SPEED -> "Geschwindigkeit"; Menu.QUALITY -> "Qualität"; Menu.CHAPTERS -> "Kapitel" }
    MenuList(title, items, close)
}

/** ruhige dunkle Karte unten links über der Knopfreihe; Klick daneben schließt */
@Composable
private fun MenuList(title: String, items: List<Triple<String, Boolean, () -> Unit>>, close: () -> Unit) {
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = close)) {
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 32.dp, bottom = 118.dp).width(340.dp).heightIn(max = 420.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xF2202125)).border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
        ) {
            RsText(title, Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold), Color.White.copy(alpha = 0.6f), Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
            items.forEach { (label, sel, act) ->
                val hover = remember { MutableInteractionSource() }
                val hovered by hover.collectIsHoveredAsState()
                Row(
                    Modifier.fillMaxWidth().hoverable(hover).background(if (hovered) Color.White.copy(alpha = 0.07f) else Color.Transparent).clickable(onClick = act)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(22.dp)) { if (sel) Icon(Icons.Rounded.Check, null, tint = Rs.colors.accentText, modifier = Modifier.size(20.dp)) }
                    Spacer(Modifier.width(10.dp))
                    RsText(label, Rs.type.body.copy(fontSize = 16.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal), Color.White, maxLines = 1)
                }
            }
        }
    }
}

/** Untertitel im Netz suchen (Deutsch/Englisch), genau passende zuerst; Klick lädt ihn und schaltet ihn ein */
@Composable
private fun SubtitleSearch(ctl: PlayerModel, back: () -> Unit, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var lang by remember { mutableStateOf("ger") }
    var hits by remember { mutableStateOf<List<LinuxPlayer.SubHit>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(lang) { hits = null; err = null; ctl.searchSubtitles(lang).onSuccess { hits = it }.onFailure { err = it.message } }
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = close)) {
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 32.dp, bottom = 118.dp).width(420.dp).heightIn(max = 400.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xF2202125)).clickable(remember { MutableInteractionSource() }, indication = null) {}.padding(vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = back), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
                }
                RsText("Untertitel suchen", Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold), Color.White.copy(alpha = 0.6f), Modifier.weight(1f))
                listOf("ger" to "Deutsch", "eng" to "Englisch").forEach { (k, n) ->
                    val sel = k == lang
                    Box(
                        Modifier.padding(start = 6.dp).height(30.dp).clip(RoundedCornerShape(15.dp)).background(if (sel) Rs.colors.accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                            .clickable { lang = k }.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { RsText(n, Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold), if (sel) Rs.colors.accentText else Color.White) }
                }
            }
            val h = hits
            when {
                err != null -> RsText(err!!, Rs.type.cardSub, Color.White.copy(alpha = 0.7f), Modifier.padding(horizontal = 18.dp, vertical = 14.dp), maxLines = 3)
                h == null -> Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Rs.colors.accentText, strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    RsText("Sucht …", Rs.type.cardSub, Color.White.copy(alpha = 0.7f))
                }
                h.isEmpty() -> RsText("Nichts gefunden.", Rs.type.cardSub, Color.White.copy(alpha = 0.7f), Modifier.padding(horizontal = 18.dp, vertical = 14.dp))
                else -> LazyColumn {
                    items(h, key = { it.id }) { x ->
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = busy == null) {
                                busy = x.id
                                scope.launch { ctl.downloadSubtitle(x).onSuccess { close() }.onFailure { err = it.message }; busy = null }
                            }.padding(horizontal = 18.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                RsText(x.name, Rs.type.body.copy(fontSize = 15.sp), Color.White, maxLines = 1)
                                RsText(if (x.exact) "Passt genau · ${x.meta}" else x.meta, Rs.type.cardSub.copy(fontSize = 12.5.sp), if (x.exact) Rs.colors.accentText else Color.White.copy(alpha = 0.55f), maxLines = 1)
                            }
                            if (busy == x.id) CircularProgressIndicator(Modifier.padding(start = 10.dp).size(18.dp), color = Rs.colors.accentText, strokeWidth = 2.dp)
                        }
                    }
                }
            }
        }
    }
}

/** Folgenliste rechts: Staffeln oben, laufende Folge hervorgehoben */
@Composable
fun EpisodesList(eps: List<EpisodeEntry>, currentId: String, onPlay: (String) -> Unit) {
    val cur = eps.firstOrNull { it.id == currentId }
    val seasons = eps.map { it.seasonId to (it.seasonName ?: "Staffel") }.distinct()
    var season by remember { mutableStateOf(cur?.seasonId ?: seasons.firstOrNull()?.first) }
    val shown = eps.filter { it.seasonId == season }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = shown.indexOfFirst { it.id == currentId }.coerceAtLeast(0))
    Column(
        Modifier.fillMaxHeight().width(520.dp).clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)).background(Color(0xF51B1C20))
            .clickable(remember { MutableInteractionSource() }, indication = null) {}.padding(top = 22.dp),
    ) {
        RsText("Folgen", Rs.type.button.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold), Color.White, Modifier.padding(horizontal = 22.dp))
        if (seasons.size > 1) {
            LazyRow(contentPadding = PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)) {
                items(seasons, key = { it.first ?: "x" }) { (id, name) ->
                    val sel = id == season
                    Box(
                        Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(if (sel) Rs.colors.accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f))
                            .clickable { season = id }.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) { RsText(name, Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), if (sel) Rs.colors.accentText else Color.White) }
                }
            }
        }
        LazyColumn(state = list, contentPadding = PaddingValues(vertical = 8.dp)) {
            items(shown, key = { it.id }) { e ->
                val now = e.id == currentId
                val hover = remember { MutableInteractionSource() }
                val hovered by hover.collectIsHoveredAsState()
                Row(
                    Modifier.fillMaxWidth().hoverable(hover).background(if (now) Color.White.copy(alpha = 0.08f) else if (hovered) Color.White.copy(alpha = 0.05f) else Color.Transparent)
                        .clickable { if (!now) onPlay(e.id) }.padding(horizontal = 22.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(Modifier.width(168.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.06f))) {
                        RsImage(e.imageUrl, Modifier.fillMaxSize())
                        e.progress?.let { p ->
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.45f))) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(Rs.colors.accentFill))
                            }
                        }
                        if (now) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                            RsText("Läuft", Rs.type.cardSub.copy(fontWeight = FontWeight.Bold), Color.White)
                        } else if (e.played) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp).clip(CircleShape).background(Rs.colors.accentFill), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, null, tint = Rs.colors.onAccent, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RsText(listOfNotNull(e.number.ifEmpty { null }, e.runtime).joinToString(" · "), Rs.type.cardSub, if (now) Rs.colors.accentText else Color.White.copy(alpha = 0.6f))
                            e.rating?.let { r ->
                                Spacer(Modifier.width(8.dp))
                                Icon(at.romeserver.nativ.feature.detail.GoldStar, null, tint = Color.Unspecified, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(3.dp))
                                RsText(String.format(java.util.Locale.US, "%.1f", r), Rs.type.cardSub, Color.White.copy(alpha = 0.6f))
                            }
                        }
                        RsText(e.title, Rs.type.cardTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), Color.White, maxLines = 1)
                        e.overview?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), Color.White.copy(alpha = 0.55f), Modifier.padding(top = 3.dp), maxLines = 3) }
                    }
                }
            }
        }
    }
}

/** Infos zur Wiedergabe: direkt oder umgewandelt, Formate, Dekodierung, Datenrate */
@Composable
private fun InfoCard(ctl: PlayerModel, close: () -> Unit) {
    val rows = remember(ctl.tracksVersion, ctl.maxBitrate, ctl.isPlaying) { ctl.info() }
    BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = close)) {
        Column(
            Modifier.padding(start = 32.dp, top = 28.dp).width(460.dp).heightIn(max = maxHeight - 56.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color(0xB3141518)).border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                .clickable(remember { MutableInteractionSource() }, indication = null) {}.padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RsText("Wiedergabe", Rs.type.button.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), Color.White, Modifier.weight(1f))
                Icon(Icons.Rounded.Close, "Schließen", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(22.dp).clickable(onClick = close))
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.verticalScroll(rememberScrollState())) {
                rows.forEach { (k, v) ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        RsText(k, Rs.type.body.copy(fontSize = 14.sp), Color.White.copy(alpha = 0.55f), Modifier.width(118.dp))
                        if (k == INFO_FILE) androidx.compose.foundation.text.BasicText(
                            v, Modifier.weight(1f), style = Rs.type.body.copy(fontSize = 14.sp, color = Color.White),
                            overflow = androidx.compose.ui.text.style.TextOverflow.StartEllipsis, softWrap = false, maxLines = 1,
                        ) else RsText(v, Rs.type.body.copy(fontSize = 14.sp), Color.White, Modifier.weight(1f), maxLines = 2)
                    }
                }
                RsText(
                    "Tasten: Leertaste Pause · ←/→ spulen · ↑/↓ Lautstärke · F Vollbild · N nächste Folge · C Untertitel · S Abschnitt überspringen",
                    Rs.type.cardSub.copy(fontSize = 12.5.sp, lineHeight = 17.sp), Color.White.copy(alpha = 0.45f), Modifier.padding(top = 12.dp), maxLines = 3,
                )
            }
        }
    }
}

/** nächste Folge: 30 s Zeit, dann kommt sie von selbst; angehalten zählt es nicht weiter */
@Composable
private fun NextCard(n: EpisodeEntry, auto: Boolean, running: Boolean, onPlay: () -> Unit, onCancel: () -> Unit) {
    var left by remember(n.id) { mutableIntStateOf(NEXT_SECONDS) }
    LaunchedEffect(n.id, auto, running) {
        if (!auto || !running) return@LaunchedEffect
        while (left > 0) { delay(1_000); left-- }
        onPlay()
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Row(
            Modifier.padding(36.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xF2202125)).border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(18.dp)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(192.dp).height(108.dp).clip(RoundedCornerShape(10.dp))) { RsImage(n.imageUrl, Modifier.fillMaxSize()) }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.width(260.dp)) {
                RsText(if (auto) "Nächste Folge in $left s" else "Nächste Folge", Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold), Rs.colors.accentText)
                RsText(n.number, Rs.type.cardSub, Color.White.copy(alpha = 0.7f), Modifier.padding(top = 4.dp))
                RsText(n.title, Rs.type.button, Color.White, maxLines = 2)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Rs.colors.accentFill).rsPressable(onPlay).padding(horizontal = 16.dp, vertical = 8.dp)) {
                        RsText("Jetzt abspielen", Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), Rs.colors.onAccent)
                    }
                    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.14f)).rsPressable(onCancel).padding(horizontal = 16.dp, vertical = 8.dp)) {
                        RsText("Schließen", Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), Color.White)
                    }
                }
            }
        }
    }
}

/** „Zufällig gewählt“: welche Folge der Zufall gezogen hat – Klick schließt */
@Composable
private fun ShuffleCard(e: EpisodeEntry, onClose: () -> Unit) {
    Row(
        Modifier.padding(36.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xF2202125)).clickable(onClick = onClose).padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(192.dp).height(108.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.06f))) { RsImage(e.imageUrl, Modifier.fillMaxSize()) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.width(340.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shuffle, null, tint = Rs.colors.accentText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                RsText("Zufällig gewählt · ${e.number}", Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold), Rs.colors.accentText)
            }
            RsText(e.title, Rs.type.button.copy(fontSize = 17.sp), Color.White, Modifier.padding(top = 4.dp), maxLines = 1)
            e.overview?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), Color.White.copy(alpha = 0.7f), Modifier.padding(top = 4.dp), maxLines = 3) }
        }
    }
}

private fun time(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** Qualität: drei steigende Balken (wie am Handy) */
private val QualityIcon: ImageVector by lazy {
    ImageVector.Builder("Qualitaet", 24.dp, 24.dp, 24f, 24f).apply {
        val fill = androidx.compose.ui.graphics.SolidColor(Color.White)
        fun bar(x: Float, top: Float) = addPath(
            androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M${x + 1f},$top h1.6 a1,1 0 0 1 1,1 V19 a1,1 0 0 1 -1,1 h-1.6 a1,1 0 0 1 -1,-1 V${top + 1f} a1,1 0 0 1 1,-1 z",
            ).toNodes(),
            fill = fill,
        )
        bar(3.5f, 14f); bar(9.6f, 9f); bar(15.7f, 4f)
    }.build()
}

/** Kapitel: drei Zeilen mit Punkten davor */
private val ChapterIcon: ImageVector by lazy {
    ImageVector.Builder("Kapitel", 24.dp, 24.dp, 24f, 24f).apply {
        val fill = androidx.compose.ui.graphics.SolidColor(Color.White)
        listOf(6f, 12f, 18f).forEach { y ->
            addPath(androidx.compose.ui.graphics.vector.PathParser().parsePathString("M4,${y - 1.3f} a1.3,1.3 0 1 1 0,2.6 a1.3,1.3 0 1 1 0,-2.6 z M8,${y - 1f} h12 a1,1 0 0 1 0,2 h-12 a1,1 0 0 1 0,-2 z").toNodes(), fill = fill)
        }
    }.build()
}
