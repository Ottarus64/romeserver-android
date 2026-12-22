package at.romeserver.nativ.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import at.romeserver.nativ.data.SkipMode
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.scaleIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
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
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.MediaSegmentType

private enum class Menu { AUDIO, SUBTITLES, SPEED, QUALITY, CHAPTERS }
private enum class Panel { EPISODES, INFO }

/** Player-Seite: Vollbild im Querformat, Systemleisten weg, Bildschirm bleibt an, Bild-in-Bild beim Verlassen. */
/** ab wann der Überspringen-Knopf eines Abschnitts erscheint: Intro in den ersten 15 s → frühestens nach 4 s */
private fun showFrom(sg: Segment): Long =
    if (sg.type == MediaSegmentType.INTRO && sg.startMs < 15_000) maxOf(sg.startMs, 4_000L).coerceAtMost(sg.endMs - 4_000) else sg.startMs

@Composable
fun PlayerRoute(graph: AppGraph, itemId: String, fromStart: Boolean = false, audio: Int? = null, sub: Int? = null, shuffle: Int = 0, back: () -> Unit) {
    val ctx = LocalContext.current
    val session = graph.sessions.session.value ?: return
    val scope = rememberCoroutineScope()
    val ctl = remember(itemId) { PlayerController(ctx, graph, session, itemId, scope, fromStart, audio, sub, shuffle) }
    val view = LocalView.current
    val activity = ctx as? ComponentActivity
    var pip by remember { mutableStateOf(activity?.isInPictureInPictureMode == true) }
    DisposableEffect(Unit) {
        val win = activity?.window
        val bars = win?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        win?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val pipListener = Consumer<PictureInPictureModeChangedInfo> { pip = it.isInPictureInPictureMode }
        activity?.addOnPictureInPictureModeChangedListener(pipListener)
        onDispose {
            activity?.removeOnPictureInPictureModeChangedListener(pipListener)
            runCatching { activity?.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()) }
            ctl.release()
            bars?.show(WindowInsetsCompat.Type.systemBars())
            win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            win?.attributes = win?.attributes?.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            activity?.requestedOrientation = activity?.resources?.getInteger(R.integer.rs_ui_orientation) ?: ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    // Bild-in-Bild: läuft das Video, geht der Player beim Verlassen der App von selbst in ein kleines Fenster
    LaunchedEffect(ctl.isPlaying, ctl.videoAspect) {
        val a = ctl.videoAspect.coerceIn(1f / 2.39f, 2.39f)
        runCatching {
            activity?.setPictureInPictureParams(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational((a * 1000).roundToInt(), 1000))
                    .setAutoEnterEnabled(ctl.isPlaying)
                    .setSeamlessResizeEnabled(true)
                    .build(),
            )
        }
    }
    // Bild-im-Bild: die eigene Helligkeit des Players aufheben, das Handy behält seine (sonst wirkt das kleine Fenster
    // neben der hellen Oberfläche dunkel); zurück im Vollbild gilt wieder die gewischte Helligkeit
    var heldLight by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(pip) {
        val win = activity?.window ?: return@LaunchedEffect
        if (pip) {
            val b = win.attributes.screenBrightness
            if (b >= 0f) { heldLight = b; win.attributes = win.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        } else heldLight?.let { b -> win.attributes = win.attributes.apply { screenBrightness = b }; heldLight = null }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        // App im Hintergrund (nicht im Bild-in-Bild): anhalten
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) ctl.pauseForBackground() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // Akzent im Player = Farbstimmung des zuletzt geöffneten Titels (die Detailseite, von der man kommt)
    val look by graph.look.look.collectAsState()
    val mood by graph.look.global.collectAsState()
    val base = at.romeserver.nativ.design.Rs.colors
    val pmood by graph.play.state.collectAsState()
    // Farbe des Titels (bei Folgen: der Serie) – schon gemerkt oder hier aus den Bildern bestimmt; vorher galt nur die Nummer
    // der Folge, die nie eine eigene Farbe hat, und der Player blieb in der Grundfarbe
    val art = ctl.moodArt
    var titleMood by remember { mutableStateOf(graph.look.cached(itemId)) }
    LaunchedEffect(art?.key, look.mood) {
        val a = art ?: return@LaunchedEffect
        if (look.mood == at.romeserver.nativ.data.MoodMode.AUS) return@LaunchedEffect
        titleMood = graph.look.cached(a.key) ?: runCatching { graph.look.moodOf(a.key, a.backdrop, a.poster) }.getOrNull() ?: titleMood
    }
    val colors = if (look.mood == at.romeserver.nativ.data.MoodMode.AUS || !pmood.playerMood) base else base.withMood(titleMood ?: mood)
    // Zurück in die App: erst ins Hochformat drehen (schwarz), dann die Seite zeigen – sonst stand die Detailseite kurz quer
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val portraitUi = remember { activity?.resources?.getInteger(R.integer.rs_ui_orientation) == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    var leaving by remember { mutableStateOf(false) }
    val leave: () -> Unit = {
        if (!leaving) {
            if (!portraitUi || pip || config.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT) back()
            else {
                leaving = true
                ctl.player.pause()
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }
    LaunchedEffect(leaving, config.orientation) {
        if (!leaving) return@LaunchedEffect
        // gedreht → zurück; dreht das Gerät nicht (z. B. Drehsperre-Eigenheiten), nach kurzer Zeit trotzdem
        if (config.orientation != android.content.res.Configuration.ORIENTATION_PORTRAIT) delay(900)
        back()
    }
    androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalRsColors provides colors) {
        Box(Modifier.fillMaxSize()) {
            PlayerScreen(graph, ctl, pip, leave)
            if (leaving) Box(Modifier.fillMaxSize().background(Color.Black))
        }
    }
}

@Composable
private fun PlayerScreen(graph: AppGraph, ctl: PlayerController, pip: Boolean, back: () -> Unit) {
    val ctx = LocalContext.current
    // Einstellungen (Überspringen, Sprunglängen, Gesten, Untertitel) – Änderungen gelten sofort
    val pp by graph.play.state.collectAsState()
    var fast by remember { mutableStateOf(false) }           // gedrückt halten = 2×
    val scope = rememberCoroutineScope()
    // beim Start (und bei jeder neuen Folge/jedem Film) ohne Steuerung – erst ein Tippen holt sie
    var controls by remember { mutableStateOf(false) }
    LaunchedEffect(ctl.currentId) { controls = false }
    // Helligkeit wie in der bisherigen App (Jellyfin-Player der Romeserver-App): Grundlage ist die Helligkeit des Handys.
    //  - heller als sie → das Fenster wird heller, Bedienung und Untertitel im selben Maß gedämpft (nur das Bild wird heller),
    //  - dunkler → das Fenster bleibt, nur das Bild wird über eine schwarze Fläche unter den Untertiteln abgedunkelt.
    // Gewischt wird auf der Kurve des Android-Reglers (HLG), ans Fenster geht der lineare Wert.
    val base = remember { systemLinear(ctx) }
    var vid by remember { mutableFloatStateOf(base) }       // Helligkeit des Bildes, linear 0…1
    fun applyLight(v: Float) {
        vid = v.coerceIn(0f, 1f)
        (ctx as? Activity)?.window?.let { win -> win.attributes = win.attributes.apply { screenBrightness = if (vid >= base) vid else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
    }
    val videoDim = if (vid >= base) 0f else (1f - vid / base).coerceIn(0f, 0.97f)
    val uiDim = if (vid <= base) 1f else Math.pow((base / vid).toDouble(), 0.8).toFloat().coerceIn(0.38f, 1f)
    // Start: genau wie die bisherige App – die Helligkeit des Handys, nichts aufgehellt oder gedämpft
    var poke by remember { mutableIntStateOf(0) }           // jede Berührung verlängert die Anzeige
    var menu by remember { mutableStateOf<Menu?>(null) }
    var panel by remember { mutableStateOf<Panel?>(null) }
    var locked by remember { mutableStateOf(false) }
    var unlockPeek by remember { mutableIntStateOf(0) }
    var zoom by remember { mutableStateOf(graph.prefs.getBoolean("rs-zoom", false)) }
    var pos by remember { mutableLongStateOf(0L) }
    var buf by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var scrub by remember { mutableStateOf<Long?>(null) }
    var swipe by remember { mutableStateOf<Pair<Long, Long>?>(null) }      // (Ziel, Abstand) beim Wisch-Spulen
    var seekHint by remember { mutableStateOf<Pair<Int, Int>?>(null) }   // (Richtung, Zähler) für die Doppeltipp-Anzeige
    var level by remember { mutableStateOf<Pair<Boolean, Float>?>(null) } // (Helligkeit?, Wert) beim Wischen
    // Lautstärketasten: selbst regeln und die eigene Anzeige zeigen – die des Systems legte sich übers Bild und veränderte
    // dabei dessen Helligkeit (HDR wird dann anders zusammengesetzt)
    var keyTick by remember { mutableIntStateOf(0) }
    val keyAudio = remember { ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
    DisposableEffect(Unit) {
        val main = ctx as? at.romeserver.nativ.MainActivity
        main?.keyHook = { e ->
            val up = e.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP
            if (!up && e.keyCode != android.view.KeyEvent.KEYCODE_VOLUME_DOWN) false
            else {
                if (e.action == android.view.KeyEvent.ACTION_DOWN) {
                    keyAudio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                    val max = keyAudio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    level = false to keyAudio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                    keyTick++
                }
                true
            }
        }
        onDispose { main?.keyHook = null }
    }
    LaunchedEffect(keyTick) { if (keyTick > 0) { kotlinx.coroutines.delay(1_100); level = null } }
    var outroDismissed by remember(ctl.currentId) { mutableStateOf(false) }

    BackHandler(enabled = menu != null || panel != null) { menu = null; panel = null }
    BackHandler(enabled = menu == null && panel == null, onBack = back)

    // Zeit regelmäßig ablesen (flüssig genug für die Zeitleiste, ohne den Player zu belasten)
    LaunchedEffect(ctl) {
        while (true) {
            pos = ctl.shownPosition()
            buf = ctl.player.bufferedPosition
            dur = ctl.player.duration.takeIf { it > 0 } ?: ctl.knownDurationMs
            delay(if (controls || swipe != null) 200 else 500)
        }
    }
    // Steuerung blendet sich beim Abspielen nach 3,5 s aus
    LaunchedEffect(controls, ctl.isPlaying, poke, menu, panel, scrub) {
        if (controls && ctl.isPlaying && menu == null && panel == null && scrub == null) { delay(3_500); controls = false }
    }
    LaunchedEffect(seekHint) { if (seekHint != null) { delay(650); seekHint = null } }
    LaunchedEffect(unlockPeek) { if (unlockPeek > 0) { delay(1_400); unlockPeek = 0 } }

    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val activity = ctx as? Activity
    // Intro ganz am Anfang (z. B. HBO-Logo davor bei Sopranos, GoT): Knopf erst nach ein paar Sekunden, nicht schon beim Start
    val segment = ctl.segments.firstOrNull { pos >= showFrom(it) && pos < it.endMs - 1_000 }?.takeIf { !ctl.intro }
    val mode = when (segment?.type) {
        MediaSegmentType.INTRO -> pp.skipIntro
        MediaSegmentType.OUTRO -> pp.skipOutro
        else -> SkipMode.KNOPF
    }
    // nur, wenn die laufende Folge wirklich spielt (direkt nach einem Wechsel passen Stelle/Abschnitte noch zur alten)
    val outroNext = ctl.settled && segment?.type == MediaSegmentType.OUTRO && ctl.next != null && !outroDismissed && mode != SkipMode.AUS
    // „Automatisch“: einmal je Abschnitt von selbst überspringen (wer zurückspult, darf ihn ansehen); beim Abspann mit
    // nächster Folge gleich weiter (wenn „Nächste Folge automatisch“ an ist)
    var autoDone by remember { mutableStateOf(setOf<Long>()) }
    LaunchedEffect(segment?.startMs, mode) {
        val sg = segment ?: return@LaunchedEffect
        if (mode != SkipMode.AUTO || sg.startMs in autoDone) return@LaunchedEffect
        autoDone = autoDone + sg.startMs
        if (sg.type == MediaSegmentType.OUTRO && ctl.next != null && pp.autoNext) ctl.playNext() else { ctl.seek(sg.endMs); pos = sg.endMs }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    player = ctl.player
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    subtitleView?.setBottomPaddingFraction(0.06f)
                    // Dämpfung nur über dem Bild (unter den Untertiteln): HDR, das auf SDR umgerechnet wird, etwas zurücknehmen
                    findViewById<android.view.ViewGroup>(androidx.media3.ui.R.id.exo_content_frame)?.let { frame ->
                        val dim = android.view.View(c).apply { setBackgroundColor(android.graphics.Color.BLACK); alpha = 0f; tag = "rs-dim" }
                        frame.addView(dim, 1, android.view.ViewGroup.LayoutParams(-1, -1))
                    }
                }
            },
            update = {
                it.resizeMode = if (zoom && !pip) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
                // dunkler gewischt: nur das Bild abdunkeln (im Bild-im-Bild nicht – dort steht es neben dem hellen Handy)
                it.findViewWithTag<android.view.View>("rs-dim")?.alpha = if (pip) 0f else videoDim
                // Untertitel-Stil aus den Einstellungen: Größe und Hintergrund (Schatten bleibt für Lesbarkeit)
                val bgA = (pp.subBg * 255 / 100).coerceIn(0, 255)
                // Untertitel weiß; beim Hellerwischen im selben Maß gedämpft wie die Bedienung (bleiben gleich hell, wie bisher)
                val g = (255 * uiDim).roundToInt().coerceIn(0, 255)
                it.subtitleView?.setStyle(
                    CaptionStyleCompat(
                        android.graphics.Color.rgb(g, g, g), android.graphics.Color.argb(bgA, 0, 0, 0), android.graphics.Color.TRANSPARENT,
                        if (bgA > 0) CaptionStyleCompat.EDGE_TYPE_NONE else CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW, android.graphics.Color.BLACK, null,
                    ),
                )
                it.subtitleView?.setFractionalTextSize(0.058f * pp.subSize / 100f)
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (pip) return@Box   // im kleinen Fenster nur das Bild

        // Gesten: Tippen = Steuerung ein/aus, Doppeltippen links/rechts = 10 s zurück/vor, Mitte = Pause, waagrecht wischen = spulen,
        // links senkrecht = Helligkeit, rechts = Lautstärke, zwei Finger auf-/zuziehen = Bild füllen/ganz. Gesperrt: nur Entsperren.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(locked, pp.holdSpeed) {
                        detectTapGestures(
                            // gedrückt halten (ohne zu wischen): solange doppelt so schnell – wie bisher
                            onPress = {
                                if (locked || !pp.holdSpeed) return@detectTapGestures
                                val job = scope.launch {
                                    delay(450)
                                    if (ctl.player.isPlaying) { fast = true; ctl.player.setPlaybackSpeed(2f * ctl.speed) }
                                }
                                tryAwaitRelease()
                                job.cancel()
                                if (fast) { fast = false; ctl.player.setPlaybackSpeed(ctl.speed) }
                            },
                            onTap = {
                                when {
                                    locked -> unlockPeek++
                                    menu != null || panel != null -> { menu = null; panel = null }
                                    else -> { controls = !controls; poke++ }
                                }
                            },
                            onDoubleTap = { o ->
                                if (locked) { unlockPeek++; return@detectTapGestures }
                                when {
                                    o.x < w * 0.38f -> { ctl.seekBy(-pp.backMs.toLong()); pos = ctl.shownPosition(); seekHint = -1 to ((seekHint?.takeIf { it.first < 0 }?.second ?: 0) + 1) }
                                    o.x > w * 0.62f -> { ctl.seekBy(pp.fwdMs.toLong()); pos = ctl.shownPosition(); seekHint = 1 to ((seekHint?.takeIf { it.first > 0 }?.second ?: 0) + 1) }
                                    else -> if (ctl.player.isPlaying) ctl.player.pause() else ctl.player.play()
                                }
                                poke++
                            },
                        )
                    }
                    .pointerInput(locked, pp.swipeSeek) {
                        if (locked || !pp.swipeSeek) return@pointerInput
                        var startPos = 0L
                        var dx = 0f
                        var edge = false
                        detectHorizontalDragGestures(
                            onDragStart = { o ->
                                edge = o.x < w * 0.06f || o.x > w * 0.94f       // Ränder frei lassen (Zurück-Geste des Systems)
                                startPos = ctl.shownPosition(); dx = 0f
                                if (!edge) swipe = startPos to 0L
                            },
                            onDragEnd = { swipe?.let { (t, _) -> ctl.seek(t); pos = t }; swipe = null; poke++ },
                            onDragCancel = { swipe = null },
                        ) { ch, d ->
                            if (edge) return@detectHorizontalDragGestures
                            ch.consume()
                            dx += d
                            // je weiter gewischt, desto schneller (wie bisher): ~90 s pro Bildschirmbreite, weiter außen stärker
                            val f = dx / w
                            val delta = (f * 90_000f * (1f + abs(f) * 2.5f)).toLong()
                            val total = ctl.player.duration.coerceAtLeast(0L)
                            val target = (startPos + delta).coerceIn(0L, if (total > 0) total else Long.MAX_VALUE)
                            swipe = target to (target - startPos)
                        }
                    }
                    .pointerInput(locked, pp.swipeLevels) {
                        if (locked || !pp.swipeLevels) return@pointerInput
                        var left = false
                        var start = 0f
                        var off = false
                        detectVerticalDragGestures(
                            onDragStart = { o ->
                                // nur die äußeren Drittel; Mitte und Ränder oben/unten bleiben frei – sonst verstellte das
                                // Hochwischen in die Startseite (Bild-im-Bild) Helligkeit oder Lautstärke
                                off = (o.x > w * 0.34f && o.x < w * 0.66f) || o.y > h - 56.dp.toPx() || o.y < 36.dp.toPx()
                                if (off) return@detectVerticalDragGestures
                                left = o.x < w / 2
                                start = if (left) linearToPerceived(vid) else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                level = left to start
                            },
                            onDragEnd = { level = null },
                            onDragCancel = { level = null },
                        ) { ch, dy ->
                            if (off) return@detectVerticalDragGestures
                            ch.consume()
                            // ganz von unten nach oben = zwei Drittel der Höhe (wie in der bisherigen App)
                            val v = ((level?.second ?: start) - dy / (h * 0.66f)).coerceIn(0f, 1f)
                            level = left to v
                            if (left) {
                                applyLight(perceivedToLinear(v))
                            } else {
                                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * max).roundToInt(), 0)
                            }
                        }
                    }
                    .pointerInput(locked) {
                        if (locked) return@pointerInput
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var startD = 0f
                            do {
                                val ev = awaitPointerEvent()
                                val p = ev.changes.filter { it.pressed }
                                if (p.size >= 2) {
                                    val d = (p[0].position - p[1].position).getDistance()
                                    if (startD == 0f) startD = d
                                    else if (d / startD > 1.15f && !zoom) { zoom = true; graph.prefs.edit().putBoolean("rs-zoom", true).apply() }
                                    else if (d / startD < 0.87f && zoom) { zoom = false; graph.prefs.edit().putBoolean("rs-zoom", false).apply() }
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
                    RsText("${if (dir < 0) "−" else "+"}${n * (if (dir < 0) pp.backMs else pp.fwdMs) / 1000} s", Rs.type.cardTitle, Color.White)
                }
            }
        }
        // Wisch-Spulen: Vorschaubild, Zielzeit und Abstand
        swipe?.let { (target, delta) ->
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                TrickThumb(ctl, target, 240.dp)
                Row(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (delta < 0) Icons.Rounded.FastRewind else Icons.Rounded.FastForward, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    RsText("${time(target)}  (${if (delta < 0) "−" else "+"}${time(abs(delta))})", Rs.type.button, Color.White)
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

        // kein Ladekreis im Übergang vom Intro zum Film (schwarz und ruhig wie im Kino) – mit offener Steuerung schon
        if (ctl.buffering && ctl.error == null && swipe == null && (controls || !ctl.quiet)) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(46.dp), color = Rs.colors.accent, strokeWidth = 3.dp)
        }

        AnimatedVisibility(controls && !locked && ctl.error == null && swipe == null, Modifier.graphicsLayer { alpha = uiDim }, enter = fadeIn(tween(160)), exit = fadeOut(tween(240))) {
            val src = ctl.source
            Controls(
                ControlsUi(
                    ctl.title, ctl.subtitle, ctl.isPlaying, ctl.buffering, src?.audioStreams?.size ?: 0, src?.subtitleStreams?.size ?: 0,
                    hasNext = ctl.next != null, shuffle = ctl.shuffle > 0, hasPrevious = ctl.previous != null, hasEpisodes = ctl.episodes.size > 1, hasChapters = ctl.chapters.size > 1,
                    chapterMarks = if (dur > 0) ctl.chapters.map { it.startMs.toFloat() / dur }.filter { it > 0.005f && it < 0.995f } else emptyList(),
                    intro = ctl.intro,
                ),
                pos, buf, dur, scrub, onScrub = { scrub = it; poke++ }, onScrubEnd = { v -> ctl.seek(v); pos = v; scrub = null; poke++ },
                onMenu = { menu = Menu.entries[it]; poke++ }, back = back,
                onPlayPause = {
                    if (ctl.player.isPlaying) ctl.player.pause() else { if (ctl.ended) { ctl.seek(0); pos = 0 }; ctl.player.play() }
                    poke++
                },
                onBack10 = { ctl.seekBy(-pp.backMs.toLong()); pos = ctl.shownPosition(); poke++ }, onFwd10 = { ctl.seekBy(pp.fwdMs.toLong()); pos = ctl.shownPosition(); poke++ },
                onNext = { ctl.playNext() }, onPrevious = { ctl.playPrevious() },
                onEpisodes = { panel = Panel.EPISODES }, onInfo = { panel = Panel.INFO; controls = false },
                onLock = { locked = true; controls = false; unlockPeek++ },
                scrubPreview = { p, mod -> TrickThumb(ctl, p, 200.dp, mod) },
            )
        }

        // Abschnitt überspringen (Intro, Rückblick …) wie in der bisherigen App: dunkles Glas, das sich in 12 s von links nach
        // rechts mit der Akzentfarbe füllt – ist es voll, geht der Knopf. Mit der Steuerung (Tippen) ist er wieder da, dann voll.
        val skip = segment?.takeIf { !outroNext && !locked && mode == SkipMode.KNOPF }
        val drain = remember(skip?.startMs) { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(skip?.startMs) {
            if (skip != null) drain.animateTo(1f, tween(12_000, easing = androidx.compose.animation.core.LinearEasing))
        }
        val skipShown = skip != null && (drain.value < 1f || controls)
        AnimatedVisibility(skipShown, Modifier.align(Alignment.BottomEnd).graphicsLayer { alpha = uiDim }, enter = fadeIn(tween(200)) + scaleIn(tween(220), initialScale = 0.94f), exit = fadeOut(tween(260))) {
            val s = skip ?: return@AnimatedVisibility
            val accent = Rs.colors.accentFill
            Row(
                Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(end = 28.dp, bottom = if (controls) 116.dp else 36.dp)
                    .clip(RoundedCornerShape(22.dp))
                    // Grund: dunkles Glas; darüber füllt sich die Akzentfarbe von links nach rechts
                    .background(Color(0xD9282A30))
                    .drawBehind {
                        val f = if (controls) 1f else drain.value
                        drawRect(accent, size = androidx.compose.ui.geometry.Size(size.width * f, size.height))
                    }
                    .rsPressable { ctl.seek(s.endMs) }.padding(start = 16.dp, end = 20.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                RsText(s.label, Rs.type.button, Color.White)
            }
        }

        // Kinomodus: das Intro ist nur wenige Sekunden lang – kein eigener Knopf zum Überspringen
        // gedrückt halten: kleiner Hinweis „2×“ oben
        AnimatedVisibility(fast, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
            Row(
                Modifier.padding(top = 26.dp).clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.FastForward, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                RsText("2×", Rs.type.button, Color.White)
            }
        }

        // gesperrt: nach einem Tippen kurz „Entsperren“ unten links, auf der Höhe der Knopfreihe (dort liegt die Sperre)
        AnimatedVisibility(
            locked && unlockPeek > 0, Modifier.align(Alignment.BottomStart).graphicsLayer { alpha = uiDim },
            enter = fadeIn(tween(120)), exit = fadeOut(tween(160)),
        ) {
            Row(
                Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(start = 28.dp, bottom = 12.dp)
                    .clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.6f))
                    .rsPressable { locked = false; unlockPeek = 0; controls = true; poke++ }.padding(start = 14.dp, end = 18.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.LockOpen, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                RsText("Entsperren", Rs.type.button, Color.White)
            }
        }

        menu?.let { m -> MenuCard(ctl, m, pos) { menu = null; poke++ } }

        AnimatedVisibility(panel == Panel.EPISODES, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable(remember { MutableInteractionSource() }, indication = null) { panel = null })
        }
        AnimatedVisibility(
            panel == Panel.EPISODES, Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(tween(260)) { it } + fadeIn(tween(200)), exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(180)),
        ) {
            EpisodesPanel(ctl) { id -> panel = null; ctl.playEpisode(id) }
        }
        // Info: die Bedienelemente gehen weg, damit nichts durch die Karte scheint und sie die volle Höhe hat
        AnimatedVisibility(panel == Panel.INFO, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) { InfoCard(ctl) { panel = null } }

        // nächste Folge: sie ersetzt beim Abspann den Knopf „Abspann überspringen“ („Jetzt abspielen“ überspringt ihn) und
        // bleibt dann stehen, bis man sich entschieden hat – auch wenn der Abspann vorher endet. Ohne Abspann-Abschnitt
        // kommt sie am Ende der Folge.
        val nx = ctl.next
        var nextFor by remember(ctl.currentId) { mutableStateOf<String?>(null) }
        LaunchedEffect(outroNext, nx?.id) { if (nx != null && outroNext) nextFor = nx.id }
        if (nx != null && ((nextFor == nx.id && !outroDismissed) || ctl.ended)) {
            // wie die Bedienung: beim Hellerwischen nicht mit heller werden
            Box(Modifier.matchParentSize().graphicsLayer { alpha = uiDim }) {
                NextCard(nx, auto = pp.autoNext, running = ctl.isPlaying || ctl.ended, onPlay = { ctl.playNext() }, onCancel = { if (ctl.ended) back() else outroDismissed = true })
            }
        }

        // Zufall: am Anfang jeder Folge kurz zeigen, welche es geworden ist (Nummer, Titel, ein paar Zeilen Inhalt) –
        // keine „Nächste Folge“, die gibt es nur am Ende. Verschwindet nach 9 s oder sobald die Bedienung kommt.
        var shown by remember { mutableStateOf<String?>(null) }
        val picked = ctl.episodes.firstOrNull { it.id == ctl.currentId }?.takeIf { ctl.shuffle > 0 && ctl.settled && shown != ctl.currentId }
        LaunchedEffect(picked?.id) { val p = picked ?: return@LaunchedEffect; delay(9_000); shown = p.id }
        AnimatedVisibility(picked != null && !controls && panel == null && menu == null, Modifier.matchParentSize(), enter = fadeIn(tween(260)), exit = fadeOut(tween(200))) {
            val e = picked ?: return@AnimatedVisibility
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = uiDim }, contentAlignment = Alignment.BottomStart) {
                ShuffleCard(e) { shown = e.id }
            }
        }

        ctl.error?.let { msg ->
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                RsText(msg, Rs.type.body.copy(fontWeight = FontWeight.SemiBold), Color.White)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Rs.colors.accentFill).rsPressable { ctl.retry() }.padding(horizontal = 22.dp, vertical = 11.dp)) {
                        RsText("Erneut versuchen", Rs.type.button, Rs.colors.onAccent)
                    }
                    Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Rs.colors.button).rsPressable(back).padding(horizontal = 22.dp, vertical = 11.dp)) {
                        RsText("Zurück", Rs.type.button, Color.White)
                    }
                }
            }
        }
    }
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
    /** Zufallsmodus: Knopf „Nächste Folge“ zeigt das Zufallszeichen */
    val shuffle: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasEpisodes: Boolean = false,
    val hasChapters: Boolean = false,
    val chapterMarks: List<Float> = emptyList(),
    /** Romeserver-Intro läuft: keine Zeitleiste und keine Spur-Knöpfe, nur der Hinweis */
    val intro: Boolean = false,
)

@Composable
fun Controls(
    ui: ControlsUi,
    pos: Long, buf: Long, dur: Long, scrub: Long?,
    onScrub: (Long) -> Unit, onScrubEnd: (Long) -> Unit,
    onMenu: (Int) -> Unit, back: () -> Unit,
    onPlayPause: () -> Unit, onBack10: () -> Unit, onFwd10: () -> Unit, onNext: () -> Unit,
    onPrevious: () -> Unit = {}, onEpisodes: () -> Unit = {}, onInfo: () -> Unit = {}, onLock: () -> Unit = {},
    scrubPreview: @Composable (Long, Modifier) -> Unit = { _, _ -> },
) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.62f), 0.28f to Color.Transparent, 0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
        // oben: zurück, Titel; rechts Folgen
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 28.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Round(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", 44, onClick = back)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                RsText(ui.title, Rs.type.button.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), Color.White)
                ui.subtitle?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.5.sp), Color.White.copy(alpha = 0.75f)) }
            }
            if (ui.hasEpisodes && !ui.intro) {
                Row(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.14f)).rsPressable(onEpisodes).padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.VideoLibrary, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    RsText("Folgen", Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), Color.White)
                }
            }

        }
        // Mitte: vorherige Folge, Abspielen/Pause, nächste Folge (10 s vor/zurück per Doppeltipp, ohne eigene Knöpfe)
        if (ui.intro) {
            Box(Modifier.align(Alignment.Center)) {
                if (!ui.buffering) Round(if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (ui.isPlaying) "Pause" else "Abspielen", 76, onClick = onPlayPause)
            }
        } else Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(56.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ui.hasPrevious || ui.hasNext) Box(Modifier.size(52.dp)) { if (ui.hasPrevious) Round(Icons.Rounded.SkipPrevious, "Vorherige Folge", 52, bg = false, onClick = onPrevious) }
            if (!ui.buffering) {
                Round(if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (ui.isPlaying) "Pause" else "Abspielen", 76, onClick = onPlayPause)
            } else Spacer(Modifier.size(76.dp))
            if (ui.hasPrevious || ui.hasNext) Box(Modifier.size(52.dp)) { if (ui.hasNext) Round(if (ui.shuffle) Icons.Rounded.Shuffle else Icons.Rounded.SkipNext, if (ui.shuffle) "Zufällige nächste Folge" else "Nächste Folge", 52, bg = false, onClick = onNext) }
        }
        // unten: Zeitleiste, Knöpfe
        if (ui.intro) {
            // Intro: keine Zeitleiste (sie gehört zum Film), nur ein ruhiger Hinweis
            Row(Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.displayCutout).padding(start = 32.dp, bottom = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                RsText("Intro wird abgespielt", Rs.type.button.copy(fontSize = 16.sp), Color.White.copy(alpha = 0.9f))
            }
        } else Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout).padding(start = 28.dp, end = 28.dp, bottom = 12.dp)) {
            val shown = scrub ?: pos
            Row(verticalAlignment = Alignment.CenterVertically) {
                // feste Breiten und gleich breite Ziffern: die Leiste ändert ihre Länge nie (auch nicht bei „1:00:00“)
                val num = Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
                RsText(time(shown), num, Color.White, Modifier.width(70.dp))
                SeekBar(shown, buf, dur, ui.chapterMarks, scrub != null, Modifier.weight(1f), onScrub, onScrubEnd, scrubPreview)
                RsText("−" + time((dur - shown).coerceAtLeast(0)), num, Color.White.copy(alpha = 0.8f), Modifier.width(82.dp).padding(start = 10.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (ui.audioCount > 1) Round(Icons.Rounded.Audiotrack, "Tonspur", 44, bg = false) { onMenu(Menu.AUDIO.ordinal) }
                // immer da: auch ohne Untertitel lässt sich hier einer suchen
                Round(Icons.Rounded.Subtitles, "Untertitel", 44, bg = false) { onMenu(Menu.SUBTITLES.ordinal) }
                Round(Icons.Rounded.Speed, "Geschwindigkeit", 44, bg = false) { onMenu(Menu.SPEED.ordinal) }
                Round(QualityIcon, "Qualität", 44, bg = false) { onMenu(Menu.QUALITY.ordinal) }
                Round(Icons.Rounded.Lock, "Bildschirm sperren", 44, bg = false, onClick = onLock)
                Round(Icons.Outlined.Info, "Infos zur Wiedergabe", 44, bg = false, onClick = onInfo)
                Spacer(Modifier.weight(1f))
                // nächste Folge: nur das Zeichen, auf ruhiger Fläche
                if (ui.hasNext) Round(Icons.Rounded.SkipNext, "Nächste Folge", 44, onClick = onNext)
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

/**
 * Zeitleiste: gepuffert hell, gesehen in der Akzentfarbe, durchgehend (Kapitel stehen im Menü und im Vorschaubild). Ziehen oder tippen spult; beim Ziehen wird
 * der Knopf größer und darüber steht das Vorschaubild der Stelle.
 */
@Composable
private fun SeekBar(
    pos: Long, buf: Long, dur: Long, marks: List<Float>, dragging: Boolean, modifier: Modifier,
    onScrub: (Long) -> Unit, onEnd: (Long) -> Unit, preview: @Composable (Long, Modifier) -> Unit,
) {
    var last by remember { mutableLongStateOf(0L) }
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier.height(36.dp)
            .pointerInput(dur) {
                detectTapGestures { o -> if (dur > 0) onEnd((o.x / size.width * dur).toLong().coerceIn(0, dur)) }
            }
            .pointerInput(dur) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> last = (o.x / size.width * dur).toLong().coerceIn(0, dur); onScrub(last) },
                    onDragEnd = { onEnd(last) },
                    onDragCancel = { onEnd(last) },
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
        val acc = Rs.colors.accent
        Canvas(Modifier.fillMaxWidth().height(if (dragging) 6.dp else 4.dp)) {
            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2, size.height / 2)
            drawRoundRect(Color.White.copy(alpha = 0.22f), cornerRadius = r)
            drawRoundRect(Color.White.copy(alpha = 0.35f), size = Size(size.width * fb, size.height), cornerRadius = r)
            drawRoundRect(acc, size = Size(size.width * f, size.height), cornerRadius = r)
        }
        val knob = if (dragging) 18.dp else 13.dp
        val x = with(density) { (wPx * f).toDp() - knob / 2 }
        Box(Modifier.offset(x = x).size(knob).clip(CircleShape).background(Color.White))
        if (dragging && dur > 0) {
            val thumbW = 200.dp
            val maxX = with(density) { wPx.toDp() } - thumbW
            val px = (with(density) { (wPx * f).toDp() } - thumbW / 2).coerceIn(0.dp, maxX.coerceAtLeast(0.dp))
            preview(pos, Modifier.offset(x = px, y = (-150).dp))
        }
    }
}

/** Vorschaubild einer Stelle (Trickplay-Kachel vom Server, Ausschnitt), darunter Kapitel; ohne Vorschaubilder nichts */
@Composable
private fun TrickThumb(ctl: PlayerController, posMs: Long, width: Dp, modifier: Modifier = Modifier) {
    val info = ctl.trick ?: return
    val per = (info.tileWidth * info.tileHeight).coerceAtLeast(1)
    val n = (posMs / info.interval.coerceAtLeast(1)).toInt().coerceIn(0, (info.thumbnailCount - 1).coerceAtLeast(0))
    val tileIndex = n / per
    val inTile = n % per
    val tile by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, ctl.currentId, tileIndex) { value = ctl.tile(tileIndex) }
    val chapter = ctl.chapters.lastOrNull { it.startMs <= posMs }?.name
    Column(modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(info.width.toFloat() / info.height.coerceAtLeast(1))
                .clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.6f)),
        ) {
            val img = tile
            if (img != null) {
                Canvas(Modifier.fillMaxSize()) {
                    drawImage(
                        img,
                        srcOffset = IntOffset((inTile % info.tileWidth) * info.width, (inTile / info.tileWidth) * info.height),
                        srcSize = IntSize(info.width, info.height),
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    )
                }
            }
        }
        if (!chapter.isNullOrBlank() && ctl.chapters.size > 1) {
            RsText(chapter, Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold), Color.White, Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun MenuCard(ctl: PlayerController, m: Menu, pos: Long, close: () -> Unit) {
    val src = ctl.source
    val version = ctl.tracksVersion   // (gelesen, damit die Auswahl nach einem Spurwechsel neu gezeichnet wird)
    if (version < 0) return
    // Untertitel: unten „Im Netz suchen …“ – dieselbe Karte zeigt dann Suche und Treffer
    var searching by remember(m) { mutableStateOf(false) }
    if (m == Menu.SUBTITLES && searching) { SubtitleSearch(ctl, back = { searching = false }, close = close); return }
    val items: List<Triple<String, Boolean, () -> Unit>> = when (m) {
        Menu.AUDIO -> src?.audioStreams.orEmpty().map { s -> Triple(s.displayTitle ?: s.language ?: "Tonspur ${s.index}", s === src?.selectedAudioStream, { ctl.selectAudio(s.index); close() }) }
        Menu.SUBTITLES -> listOf(Triple("Aus", src?.selectedSubtitleStream == null, { ctl.selectSubtitle(-1); close() })) +
            src?.subtitleStreams.orEmpty().map { s -> Triple(s.displayTitle ?: s.language ?: "Untertitel ${s.index}", s === src?.selectedSubtitleStream, { ctl.selectSubtitle(s.index); close() }) } +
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

/**
 * Untertitel suchen, in derselben Karte wie die Auswahl: Sprache oben (Deutsch/Englisch), darunter die Treffer –
 * genau passende (gleiche Datei) zuerst, dann die meistgeladenen. Antippen lädt ihn und schaltet ihn gleich ein.
 */
@Composable
private fun SubtitleSearch(ctl: PlayerController, back: () -> Unit, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var lang by remember { mutableStateOf("ger") }
    var hits by remember { mutableStateOf<List<PlayerController.SubHit>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(lang) {
        hits = null; err = null
        ctl.searchSubtitles(lang).onSuccess { hits = it }.onFailure { err = it.message }
    }
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = close)) {
        Column(
            Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.displayCutout).padding(start = 28.dp, bottom = 74.dp).width(360.dp).heightIn(max = 290.dp)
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
                    androidx.compose.material.CircularProgressIndicator(Modifier.size(18.dp), color = Rs.colors.accentText, strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    RsText("Sucht …", Rs.type.cardSub, Color.White.copy(alpha = 0.7f))
                }
                h.isEmpty() -> RsText("Nichts gefunden.", Rs.type.cardSub, Color.White.copy(alpha = 0.7f), Modifier.padding(horizontal = 18.dp, vertical = 14.dp))
                else -> LazyColumn {
                    items(h, key = { it.id }) { x ->
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = busy == null) {
                                busy = x.id
                                scope.launch {
                                    ctl.downloadSubtitle(x).onSuccess { close() }.onFailure { err = it.message }
                                    busy = null
                                }
                            }.padding(horizontal = 18.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                RsText(x.name, Rs.type.body.copy(fontSize = 16.sp), Color.White, maxLines = 1)
                                RsText(if (x.exact) "Passt genau · ${x.meta}" else x.meta, Rs.type.cardSub.copy(fontSize = 13.sp), if (x.exact) Rs.colors.accentText else Color.White.copy(alpha = 0.55f), maxLines = 1)
                            }
                            if (busy == x.id) androidx.compose.material.CircularProgressIndicator(Modifier.padding(start = 10.dp).size(18.dp), color = Rs.colors.accentText, strokeWidth = 2.dp)
                        }
                    }
                }
            }
        }
    }
}

/** ruhige dunkle Karte mit Auswahl (unten links, über der Zeitleiste) – Antippen daneben schließt */
@Composable
fun MenuList(title: String, items: List<Triple<String, Boolean, () -> Unit>>, close: () -> Unit) {
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = close)) {
        Column(
            Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.displayCutout).padding(start = 28.dp, bottom = 74.dp).width(300.dp).heightIn(max = 290.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xF2202125)).verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
        ) {
            RsText(title, Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold), Color.White.copy(alpha = 0.6f), Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
            items.forEach { (label, sel, act) ->
                Row(Modifier.fillMaxWidth().clickable(onClick = act).padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp)) { if (sel) Icon(Icons.Rounded.Check, null, tint = Rs.colors.accentText, modifier = Modifier.size(20.dp)) }
                    Spacer(Modifier.width(10.dp))
                    RsText(label, Rs.type.body.copy(fontSize = 17.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal), Color.White, maxLines = 1)
                }
            }
        }
    }
}

/** Folgenliste rechts: Staffeln oben, die laufende Folge hervorgehoben und gleich im Blick */
@Composable
fun EpisodesPanel(ctl: PlayerController, onPlay: (String) -> Unit) = EpisodesList(ctl.episodes, ctl.currentId, onPlay)

@Composable
fun EpisodesList(eps: List<EpisodeEntry>, currentId: String, onPlay: (String) -> Unit) {
    val cur = eps.firstOrNull { it.id == currentId }
    val seasons = eps.map { it.seasonId to (it.seasonName ?: "Staffel") }.distinct()
    var season by remember { mutableStateOf(cur?.seasonId ?: seasons.firstOrNull()?.first) }
    val shown = eps.filter { it.seasonId == season }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = shown.indexOfFirst { it.id == currentId }.coerceAtLeast(0))
    Column(
        Modifier.fillMaxHeight().width(480.dp).clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)).background(Color(0xF51B1C20))
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .padding(top = 18.dp),
    ) {
        RsText("Folgen", Rs.type.button.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), Color.White, Modifier.padding(horizontal = 20.dp))
        if (seasons.size > 1) {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)) {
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
                Row(
                    Modifier.fillMaxWidth().background(if (now) Color.White.copy(alpha = 0.07f) else Color.Transparent).clickable { if (!now) onPlay(e.id) }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(Modifier.width(150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.06f))) {
                        RsImage(e.imageUrl, Modifier.fillMaxSize())
                        e.progress?.let { p ->
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.45f))) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(Rs.colors.accentFill))
                            }
                        }
                        if (now) {
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                                RsText("Läuft", Rs.type.cardSub.copy(fontWeight = FontWeight.Bold), Color.White)
                            }
                        } else if (e.played) {
                            Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp).clip(CircleShape).background(Rs.colors.accentFill), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Check, null, tint = Rs.colors.onAccent, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    // Folge · Dauer · ★, Titel, dann so viel Beschreibung, wie neben das Bild passt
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
                        RsText(e.title, Rs.type.cardTitle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold), Color.White, maxLines = 1)
                        e.overview?.let {
                            RsText(it, Rs.type.cardSub.copy(fontSize = 12.5.sp, lineHeight = 16.5.sp), Color.White.copy(alpha = 0.55f), Modifier.padding(top = 3.dp), maxLines = 3)
                        }
                    }
                }
            }
        }
    }
}

/** Infos zur Wiedergabe: direkt oder umgewandelt, Formate, Datenrate */
@Composable
private fun InfoCard(ctl: PlayerController, close: () -> Unit) {
    val rows = remember(ctl.source, ctl.tracksVersion, ctl.maxBitrate) { ctl.info() }
    // oben links, durchscheinend – das Bild bleibt sichtbar; Tippen daneben schließt. Passt sie nicht, scrollt sie
    BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = close)) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(start = 28.dp, top = 24.dp).width(420.dp).heightIn(max = maxHeight - 48.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color(0xA6141518)).border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                .clickable(remember { MutableInteractionSource() }, indication = null) {}.padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RsText("Wiedergabe", Rs.type.button.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), Color.White, Modifier.weight(1f))
                Icon(Icons.Rounded.Close, "Schließen", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(22.dp).clickable(onClick = close))
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.verticalScroll(rememberScrollState())) {
                rows.forEach { (k, v) ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        RsText(k, Rs.type.body.copy(fontSize = 14.sp), Color.White.copy(alpha = 0.55f), Modifier.width(112.dp))
                        if (k == INFO_FILE) {
                            // Dateiname: eine Zeile, vorne gekürzt – hinten stehen Quelle, Codec und Releasegruppe
                            androidx.compose.foundation.text.BasicText(
                                v, Modifier.weight(1f), style = Rs.type.body.copy(fontSize = 14.sp, color = Color.White),
                                overflow = androidx.compose.ui.text.style.TextOverflow.StartEllipsis, softWrap = false, maxLines = 1,
                            )
                        } else {
                            RsText(v, Rs.type.body.copy(fontSize = 14.sp), Color.White, Modifier.weight(1f), maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

/**
 * nächste Folge: 30 s Zeit zum Entscheiden, dann kommt sie von selbst; angehalten zählt es nicht weiter.
 * Schließen = weiterschauen bzw. zurück.
 */
@Composable
private fun NextCard(n: EpisodeEntry, auto: Boolean = true, running: Boolean = true, onPlay: () -> Unit, onCancel: () -> Unit) {
    var left by remember(n.id) { mutableIntStateOf(NEXT_SECONDS) }
    LaunchedEffect(n.id, auto, running) {
        if (!auto || !running) return@LaunchedEffect
        while (left > 0) { delay(1_000); left-- }
        onPlay()
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Row(
            Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(28.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xF2202125)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(168.dp).height(95.dp).clip(RoundedCornerShape(10.dp))) { RsImage(n.imageUrl, Modifier.fillMaxSize()) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.width(230.dp)) {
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

/** „Zufällig gewählt“: Bild, Nummer, Titel und Inhalt der Folge, die der Zufall gezogen hat – Antippen schließt */
@Composable
internal fun ShuffleCard(e: EpisodeEntry, onClose: () -> Unit) {
    Row(
        Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(28.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xF2202125))
            .clickable(onClick = onClose).padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(168.dp).height(95.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.06f))) { RsImage(e.imageUrl, Modifier.fillMaxSize()) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.width(300.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Shuffle, null, tint = Rs.colors.accentText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                RsText("Zufällig gewählt · ${e.number}", Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold), Rs.colors.accentText)
            }
            RsText(e.title, Rs.type.button, Color.White, Modifier.padding(top = 4.dp), maxLines = 1)
            e.overview?.takeIf { it.isNotBlank() }?.let { RsText(it, Rs.type.cardSub.copy(lineHeight = 17.sp), Color.White.copy(alpha = 0.72f), Modifier.padding(top = 4.dp), maxLines = 3) }
        }
    }
}

/** so lange bleibt Zeit, bevor die nächste Folge von selbst beginnt */
private const val NEXT_SECONDS = 30

private fun time(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/**
 * Qualität: drei steigende Balken (wie Empfangsstärke) – ruhiger als das kastige „HQ“ und sofort als „mehr oder weniger“
 * lesbar.
 */
private val QualityIcon: ImageVector by lazy {
    ImageVector.Builder("Qualitaet", 24.dp, 24.dp, 24f, 24f).apply {
        val fill = androidx.compose.ui.graphics.SolidColor(Color.White)
        fun bar(x: Float, top: Float) = addPath(
            androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M${x + 1f},$top h1.6 a1,1 0 0 1 1,1 V19 a1,1 0 0 1 -1,1 h-1.6 a1,1 0 0 1 -1,-1 V${top + 1f} a1,1 0 0 1 1,-1 z",
            ).toNodes(),
            fill = fill,
        )
        bar(3.5f, 14f)
        bar(9.6f, 9f)
        bar(15.7f, 4f)
    }.build()
}

// Kurve des Android-Helligkeitsreglers (HLG, wie BrightnessUtils): Reglerstellung ↔ Lichtmenge
private const val HLG_R = 0.5f
private const val HLG_A = 0.17883277f
private const val HLG_B = 0.28466892f
private const val HLG_C = 0.55991073f
private const val HLG_MAX = 12f

internal fun perceivedToLinear(v: Float): Float {
    val x = v.coerceIn(0f, 1f)
    val r = if (x <= HLG_R) (x / HLG_R) * (x / HLG_R) else kotlin.math.exp((x - HLG_C) / HLG_A) + HLG_B
    return (r / HLG_MAX).coerceIn(0f, 1f)
}

internal fun linearToPerceived(v: Float): Float {
    val n = v.coerceIn(0f, 1f) * HLG_MAX
    val r = if (n <= 1f) HLG_R * kotlin.math.sqrt(n) else HLG_A * kotlin.math.ln(n - HLG_B) + HLG_C
    return r.coerceIn(0f, 1f)
}

/** Helligkeit des Handys (linear), wie in der bisherigen App; mindestens 5 % */
private fun systemLinear(ctx: android.content.Context): Float =
    runCatching { android.provider.Settings.System.getInt(ctx.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f).coerceIn(0.05f, 1f)
