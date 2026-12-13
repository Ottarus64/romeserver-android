package at.romeserver.nativ.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.R
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private enum class Menu { AUDIO, SUBTITLES, SPEED }

/** Player-Seite: Vollbild im Querformat, Systemleisten weg, Bildschirm bleibt an. Beim Verlassen alles wie vorher. */
@Composable
fun PlayerRoute(graph: AppGraph, itemId: String, back: () -> Unit) {
    val ctx = LocalContext.current
    val session = graph.sessions.session.value ?: return
    val scope = rememberCoroutineScope()
    val ctl = remember(itemId) { PlayerController(ctx, graph, session, itemId, scope) }
    val view = LocalView.current
    val activity = ctx as? Activity
    DisposableEffect(Unit) {
        val win = activity?.window
        val bars = win?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        win?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            ctl.release()
            bars?.show(WindowInsetsCompat.Type.systemBars())
            win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            win?.attributes = win?.attributes?.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            activity?.requestedOrientation = activity?.resources?.getInteger(R.integer.rs_ui_orientation) ?: ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) ctl.pauseForBackground() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    BackHandler(onBack = back)
    PlayerScreen(ctl, back)
}

@Composable
private fun PlayerScreen(ctl: PlayerController, back: () -> Unit) {
    val ctx = LocalContext.current
    var controls by remember { mutableStateOf(true) }
    var poke by remember { mutableIntStateOf(0) }           // jede Berührung verlängert die Anzeige
    var menu by remember { mutableStateOf<Menu?>(null) }
    var zoom by remember { mutableStateOf(false) }
    var pos by remember { mutableLongStateOf(0L) }
    var buf by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var scrub by remember { mutableStateOf<Long?>(null) }
    var seekHint by remember { mutableStateOf<Pair<Int, Int>?>(null) }   // (Richtung, Zähler) für die Doppeltipp-Anzeige
    var level by remember { mutableStateOf<Pair<Boolean, Float>?>(null) } // (Helligkeit?, Wert) beim Wischen

    // Zeit regelmäßig ablesen (flüssig genug für die Zeitleiste, ohne den Player zu belasten)
    LaunchedEffect(ctl) {
        while (true) {
            pos = ctl.player.currentPosition
            buf = ctl.player.bufferedPosition
            dur = ctl.player.duration.coerceAtLeast(0L)
            delay(if (controls) 200 else 1000)
        }
    }
    // Steuerung blendet sich beim Abspielen nach 3,5 s aus
    LaunchedEffect(controls, ctl.isPlaying, poke, menu, scrub) {
        if (controls && ctl.isPlaying && menu == null && scrub == null) { delay(3_500); controls = false }
    }
    LaunchedEffect(seekHint) { if (seekHint != null) { delay(650); seekHint = null } }

    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val activity = ctx as? Activity

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    player = ctl.player
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    subtitleView?.setStyle(
                        CaptionStyleCompat(
                            android.graphics.Color.WHITE, android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW, android.graphics.Color.BLACK, null,
                        ),
                    )
                    subtitleView?.setFractionalTextSize(0.058f)
                    subtitleView?.setBottomPaddingFraction(0.06f)
                }
            },
            update = { it.resizeMode = if (zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT },
            modifier = Modifier.fillMaxSize(),
        )

        // Gesten: Tippen = Steuerung ein/aus, Doppeltippen links/rechts = 10 s zurück/vor, in der Mitte = Pause,
        // links wischen = Helligkeit, rechts = Lautstärke, mit zwei Fingern auf-/zuziehen = Bild füllen/ganz zeigen
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { if (menu != null) menu = null else { controls = !controls; poke++ } },
                            onDoubleTap = { o ->
                                when {
                                    o.x < w * 0.38f -> { ctl.player.seekBack(); seekHint = -1 to ((seekHint?.second ?: 0) + 1) }
                                    o.x > w * 0.62f -> { ctl.player.seekForward(); seekHint = 1 to ((seekHint?.second ?: 0) + 1) }
                                    else -> if (ctl.player.isPlaying) ctl.player.pause() else ctl.player.play()
                                }
                                poke++
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        var left = false
                        var start = 0f
                        detectVerticalDragGestures(
                            onDragStart = { o ->
                                left = o.x < w / 2
                                start = if (left) currentBrightness(activity) else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                level = left to start
                            },
                            onDragEnd = { level = null },
                            onDragCancel = { level = null },
                        ) { ch, dy ->
                            ch.consume()
                            val v = ((level?.second ?: start) - dy / (h * 0.8f)).coerceIn(0f, 1f)
                            level = left to v
                            if (left) {
                                // auf der Kurve des Auges wischen, ans Fenster linear (wie der Regler von Android)
                                activity?.window?.let { win -> win.attributes = win.attributes.apply { screenBrightness = (v * v).coerceAtLeast(0.01f) } }
                            } else {
                                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * max).roundToInt(), 0)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var startD = 0f
                            do {
                                val ev = awaitPointerEvent()
                                val p = ev.changes.filter { it.pressed }
                                if (p.size >= 2) {
                                    val d = (p[0].position - p[1].position).getDistance()
                                    if (startD == 0f) startD = d
                                    else if (d / startD > 1.15f) zoom = true
                                    else if (d / startD < 0.87f) zoom = false
                                }
                            } while (ev.changes.any { it.pressed })
                        }
                    },
            )
        }

        // Doppeltipp-Anzeige
        seekHint?.let { (dir, n) ->
            Box(Modifier.fillMaxSize().padding(horizontal = 64.dp), contentAlignment = if (dir < 0) Alignment.CenterStart else Alignment.CenterEnd) {
                Column(Modifier.clip(RoundedCornerShape(40.dp)).background(Color.Black.copy(alpha = 0.4f)).padding(horizontal = 22.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (dir < 0) Icons.Rounded.Replay10 else Icons.Rounded.Forward10, null, tint = Color.White, modifier = Modifier.size(34.dp))
                    RsText("${if (dir < 0) "−" else "+"}${n * 10} s", Rs.type.cardTitle, Color.White)
                }
            }
        }
        // Helligkeit/Lautstärke
        level?.let { (bright, v) ->
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 28.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (bright) Icons.Rounded.BrightnessMedium else Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.width(140.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(v).background(Color.White))
                }
            }
        }

        if (ctl.buffering && ctl.error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(46.dp), color = Rs.colors.accent, strokeWidth = 3.dp)
        }

        AnimatedVisibility(controls && ctl.error == null, enter = fadeIn(tween(160)), exit = fadeOut(tween(240))) {
            val src = ctl.source
            Controls(
                ControlsUi(ctl.title, ctl.subtitle, ctl.isPlaying, ctl.buffering, src?.audioStreams?.size ?: 0, src?.subtitleStreams?.size ?: 0, ctl.next != null),
                pos, buf, dur, scrub, onScrub = { scrub = it; poke++ }, onScrubEnd = { v -> ctl.player.seekTo(v); scrub = null; poke++ },
                zoom = zoom, onZoom = { zoom = !zoom; poke++ }, onMenu = { menu = Menu.entries[it]; poke++ }, back = back,
                onPlayPause = {
                    if (ctl.player.isPlaying) ctl.player.pause() else { if (ctl.ended) ctl.player.seekTo(0); ctl.player.play() }
                    poke++
                },
                onBack10 = { ctl.player.seekBack(); poke++ }, onFwd10 = { ctl.player.seekForward(); poke++ }, onNext = { ctl.playNext() },
            )
        }

        menu?.let { m -> MenuCard(ctl, m) { menu = null } }

        // Ende einer Folge: nächste Folge mit Countdown
        val nx = ctl.next
        if (ctl.ended && nx != null) NextCard(nx, onPlay = { ctl.playNext() }, onCancel = back)

        ctl.error?.let { msg ->
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                RsText(msg, Rs.type.body.copy(fontWeight = FontWeight.SemiBold), Color.White)
                Spacer(Modifier.height(16.dp))
                Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Rs.colors.button).rsPressable(back).padding(horizontal = 22.dp, vertical = 11.dp)) {
                    RsText("Zurück", Rs.type.button, Color.White)
                }
            }
        }
    }
}

private fun currentBrightness(a: Activity?): Float {
    val b = a?.window?.attributes?.screenBrightness ?: -1f
    if (b >= 0f) return kotlin.math.sqrt(b)
    val sys = runCatching { android.provider.Settings.System.getInt(a?.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
    return kotlin.math.sqrt(sys / 255f)
}

/** Was die Steuerung anzeigt – vom Player gelöst, damit sie sich auch ohne Wiedergabe fotografieren lässt */
data class ControlsUi(
    val title: String,
    val subtitle: String?,
    val isPlaying: Boolean,
    val buffering: Boolean,
    val audioCount: Int,
    val subtitleCount: Int,
    val hasNext: Boolean,
)

@Composable
fun Controls(
    ui: ControlsUi,
    pos: Long, buf: Long, dur: Long, scrub: Long?,
    onScrub: (Long) -> Unit, onScrubEnd: (Long) -> Unit,
    zoom: Boolean, onZoom: () -> Unit,
    onMenu: (Int) -> Unit, back: () -> Unit,
    onPlayPause: () -> Unit, onBack10: () -> Unit, onFwd10: () -> Unit, onNext: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.62f), 0.28f to Color.Transparent, 0.62f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))))
        // oben: zurück, Titel
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 28.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Round(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", 44, onClick = back)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                RsText(ui.title, Rs.type.button.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), Color.White)
                ui.subtitle?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.5.sp), Color.White.copy(alpha = 0.75f)) }
            }
        }
        // Mitte: 10 s zurück, Abspielen/Pause, 10 s vor
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Round(Icons.Rounded.Replay10, "10 Sekunden zurück", 56, bg = false, onClick = onBack10)
            if (!ui.buffering) {
                Round(if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (ui.isPlaying) "Pause" else "Abspielen", 76, onClick = onPlayPause)
            } else Spacer(Modifier.size(76.dp))
            Round(Icons.Rounded.Forward10, "10 Sekunden vor", 56, bg = false, onClick = onFwd10)
        }
        // unten: Zeitleiste, Knöpfe
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout).padding(start = 28.dp, end = 28.dp, bottom = 14.dp)) {
            val shown = scrub ?: pos
            Row(verticalAlignment = Alignment.CenterVertically) {
                RsText(time(shown), Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), Color.White, Modifier.width(64.dp))
                SeekBar(shown, buf, dur, Modifier.weight(1f), onScrub, onScrubEnd)
                RsText("−" + time((dur - shown).coerceAtLeast(0)), Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), Color.White.copy(alpha = 0.8f), Modifier.width(72.dp).padding(start = 10.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (ui.audioCount > 1) Round(Icons.Rounded.Audiotrack, "Tonspur", 44, bg = false) { onMenu(0) }
                if (ui.subtitleCount > 0) Round(Icons.Rounded.Subtitles, "Untertitel", 44, bg = false) { onMenu(1) }
                Round(Icons.Rounded.Speed, "Geschwindigkeit", 44, bg = false) { onMenu(2) }
                Round(Icons.Rounded.AspectRatio, if (zoom) "Ganzes Bild" else "Bild füllen", 44, bg = false, active = zoom, onClick = onZoom)
                Spacer(Modifier.weight(1f))
                if (ui.hasNext) {
                    Row(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.16f)).rsPressable(onNext).padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        RsText("Nächste Folge", Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun Round(icon: ImageVector, label: String, size: Int, bg: Boolean = true, active: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(if (bg) Color.Black.copy(alpha = 0.35f) else Color.Transparent).rsPressable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (active) Rs.colors.accentText else Color.White, modifier = Modifier.size((size * 0.56f).dp))
    }
}

/** Zeitleiste: gepuffert hell, gesehen in der Akzentfarbe; ziehen oder tippen spult (beim Ziehen wird der Knopf größer) */
@Composable
private fun SeekBar(pos: Long, buf: Long, dur: Long, modifier: Modifier, onScrub: (Long) -> Unit, onEnd: (Long) -> Unit) {
    var drag by remember { mutableStateOf(false) }
    var last by remember { mutableLongStateOf(0L) }
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier.height(36.dp)
            .pointerInput(dur) {
                detectTapGestures { o -> if (dur > 0) onEnd((o.x / size.width * dur).toLong().coerceIn(0, dur)) }
            }
            .pointerInput(dur) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> drag = true; last = (o.x / size.width * dur).toLong().coerceIn(0, dur); onScrub(last) },
                    onDragEnd = { drag = false; onEnd(last) },
                    onDragCancel = { drag = false; onEnd(last) },
                ) { ch, _ ->
                    ch.consume()
                    last = (ch.position.x / size.width * dur).toLong().coerceIn(0, dur); onScrub(last)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val f = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val fb = if (dur > 0) (buf.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val wPx = constraints.maxWidth
        Box(Modifier.fillMaxWidth().height(if (drag) 6.dp else 4.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.22f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fb).background(Color.White.copy(alpha = 0.35f)))
            Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(Rs.colors.accent))
        }
        val knob = if (drag) 18.dp else 13.dp
        val x = with(density) { (wPx * f).toDp() - knob / 2 }
        Box(Modifier.offset(x = x).size(knob).clip(CircleShape).background(Color.White))
    }
}

@Composable
private fun MenuCard(ctl: PlayerController, m: Menu, close: () -> Unit) {
    val src = ctl.source
    val version = ctl.tracksVersion   // (gelesen, damit die Auswahl nach einem Spurwechsel neu gezeichnet wird)
    if (version < 0) return
    val items: List<Triple<String, Boolean, () -> Unit>> = when (m) {
        Menu.AUDIO -> src?.audioStreams.orEmpty().map { s -> Triple(s.displayTitle ?: s.language ?: "Tonspur ${s.index}", s === src?.selectedAudioStream, { ctl.selectAudio(s.index); close() }) }
        Menu.SUBTITLES -> listOf(Triple("Aus", src?.selectedSubtitleStream == null, { ctl.selectSubtitle(-1); close() })) +
            src?.subtitleStreams.orEmpty().map { s -> Triple(s.displayTitle ?: s.language ?: "Untertitel ${s.index}", s === src?.selectedSubtitleStream, { ctl.selectSubtitle(s.index); close() }) }
        Menu.SPEED -> listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).map { v -> Triple(if (v == 1f) "Normal" else "${v.toString().replace('.', ',')}×", abs(ctl.speed - v) < 0.01f, { ctl.changeSpeed(v); close() }) }
    }
    Box(Modifier.fillMaxSize().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = close)) {
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 28.dp, bottom = 74.dp).width(320.dp).heightIn(max = 300.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xF2202125)).verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
        ) {
            RsText(when (m) { Menu.AUDIO -> "Tonspur"; Menu.SUBTITLES -> "Untertitel"; Menu.SPEED -> "Geschwindigkeit" },
                Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold), Color.White.copy(alpha = 0.6f), Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
            items.forEach { (label, sel, act) ->
                Row(Modifier.fillMaxWidth().clickable(onClick = act).padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp)) { if (sel) Icon(Icons.Rounded.Check, null, tint = Rs.colors.accentText, modifier = Modifier.size(20.dp)) }
                    Spacer(Modifier.width(10.dp))
                    RsText(label, Rs.type.body.copy(fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal), Color.White)
                }
            }
        }
    }
}

/** Folge zu Ende: nächste Folge kommt nach 8 s von selbst (abbrechen = zurück zur Seite) */
@Composable
private fun NextCard(n: NextUp, onPlay: () -> Unit, onCancel: () -> Unit) {
    var left by remember(n.id) { mutableIntStateOf(8) }
    LaunchedEffect(n.id) { while (left > 0) { delay(1_000); left-- }; onPlay() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.BottomEnd) {
        Row(
            Modifier.padding(36.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xF2202125)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(176.dp).height(99.dp).clip(RoundedCornerShape(10.dp))) { RsImage(n.imageUrl, Modifier.fillMaxSize()) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.width(220.dp)) {
                RsText("Nächste Folge in $left s", Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold), Rs.colors.accentText)
                RsText(n.label, Rs.type.cardSub, Color.White.copy(alpha = 0.7f), Modifier.padding(top = 4.dp))
                RsText(n.title, Rs.type.button, Color.White, maxLines = 2)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Rs.colors.accent).rsPressable(onPlay).padding(horizontal = 16.dp, vertical = 8.dp)) {
                        RsText("Jetzt abspielen", Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), Color.White)
                    }
                    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.14f)).rsPressable(onCancel).padding(horizontal = 16.dp, vertical = 8.dp)) {
                        RsText("Schließen", Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), Color.White)
                    }
                }
            }
        }
    }
}

private fun time(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
