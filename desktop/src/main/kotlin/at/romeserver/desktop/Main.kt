package at.romeserver.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.nucleusframework.application.Window
import dev.nucleusframework.application.nucleusApplication
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.runtime.collectAsState
import dev.nucleusframework.window.WindowBackground
import androidx.compose.ui.window.rememberWindowState
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.design.RsLogoMark
import at.romeserver.nativ.platform.AppInfo
import at.romeserver.nativ.platform.Clock
import at.romeserver.nativ.platform.Timber
import at.romeserver.nativ.platform.Warmer
import at.romeserver.nativ.ui.AppShell
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath
import java.io.File

/** Auflösung des größten angeschlossenen Bildschirms (aus /sys); null = nicht zu erfahren */
private val screenPx: Pair<Int, Int>? by lazy {
    runCatching {
        File("/sys/class/drm").listFiles().orEmpty()
            .filter { File(it, "status").takeIf { f -> f.exists() }?.readText()?.trim() == "connected" }
            .mapNotNull { File(it, "modes").takeIf { f -> f.exists() }?.readLines()?.firstOrNull() }
            .mapNotNull { m -> val w = m.substringBefore('x').toIntOrNull(); val h = m.substringAfter('x').takeWhile(Char::isDigit).toIntOrNull(); if (w != null && h != null) w to h else null }
            .maxByOrNull { it.second }
    }.getOrNull()
}

/**
 * Skalierung für große Bildschirme: Die Einstellung des Desktops gilt. Steht sie auf 100 %, nach der Auflösung (aus /sys):
 * 4K → 2×, 1440p → 1,25× – sonst wäre am großen Monitor alles winzig.
 */
private val screenBoost: Float by lazy {
    val h = screenPx?.second ?: 0
    when { h >= 2000 -> 2f; h >= 1400 -> 1.25f; else -> 1f }
}

@OptIn(ExperimentalComposeUiApi::class, kotlinx.coroutines.FlowPreview::class)
fun main(args: Array<String>) {
    // Name wie die .desktop-Datei – so zeigen Dock und Alt+Tab das richtige Symbol
    System.setProperty("nucleus.app.id", "at.romeserver.Romeserver")
    val version = System.getProperty("romeserver.version") ?: "0.0.1"
    val debug = "--debug" in args
    DesktopLog.echo = debug
    Timber.sink = { l, m, t -> DesktopLog.add(l, m, t) }
    Clock.source = { System.nanoTime() / 1_000_000 }
    AppInfo.version = version
    AppInfo.code = version.substringAfterLast('.').toIntOrNull() ?: 0
    AppInfo.desktop = true
    // Schrift vor allem anderen: die Textstile übernehmen sie beim Anlegen
    at.romeserver.nativ.design.RsFont.family = Fonts.roboto()
    if ("--vorwaermen" in args) { WarmUp.run(); kotlin.system.exitProcess(0) }

    val platform = DesktopPlatform(version, AppInfo.code, debug)
    val graph = AppGraph(
        platform, LinuxNetWatch(),
        makeUpdater = { DesktopUpdater(version, platform) },
        makeWarm = { object : Warmer {} },
    )
    // Bilder: großer Speicher-Puffer + Platten-Zwischenspeicher, damit Reihen beim Zurückscrollen und nach dem Neustart sofort stehen
    SingletonImageLoader.setSafe { ctx: PlatformContext ->
        ImageLoader.Builder(ctx)
            .memoryCache { MemoryCache.Builder().maxSizePercent(ctx, 0.3).build() }
            .diskCache { DiskCache.Builder().directory(File(platform.cacheDir, "bilder").toOkioPath()).maxSizeBytes(768L * 1024 * 1024).build() }
            .components { add(SharpDecoder.Factory()); add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { graph.conn.http().build() })) }
            .crossfade(180)
            .build()
    }
    graph.sessions.session.value?.let { s ->
        if (!graph.conn.enabled) graph.scope.launch { runCatching { graph.conn.autoSetup(s.server) } }
    }
    graph.bandwidth
    Runtime.getRuntime().addShutdownHook(Thread { platform.flushPrefs() })

    val win = platform.prefs("rs-window")
    nucleusApplication(args, enableSingleInstance = false) {
        // erstes Öffnen: 16:9 in ruhiger Größe; danach wie zuletzt (wo das Fenster steht, bestimmt unter Wayland der Desktop)
        val start = win.getString("start", null) ?: "zuletzt"
        val normal = DpSize((win.getFloat("w", 1440f) * screenBoost).dp, (win.getFloat("h", 810f) * screenBoost).dp)
        val state = rememberWindowState(
            placement = if (start == "max" || start == "zuletzt" && win.getBoolean("max", false)) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = if (win.contains("breite")) DesktopWindow.sane(DpSize(win.getFloat("breite", 0f).dp, win.getFloat("hoehe", 0f).dp), normal, screenPx?.let { (w, h) -> DpSize(w.dp, h.dp) }) else normal,
        )
        DesktopWindow.state = state
        Window(
            onCloseRequest = ::exitApplication,
            state = state,
            title = "Romeserver",
            icon = rememberVectorPainter(RsLogoMark),
            onPreviewKeyEvent = { e ->
                if (e.type != KeyEventType.KeyDown) false
                else when {
                    // Esc: erst wer „Zurück“ übernimmt (Menü, Player, Seite); sonst Vollbild beenden
                    e.key == Key.Escape -> DesktopBack.dispatch() || DesktopWindow.isFullscreen.also { if (it) DesktopWindow.fullscreen(false) }
                    e.key == Key.DirectionLeft && e.isAltPressed -> DesktopBack.dispatch()
                    // Strg+F: Suche; Strg+Q: beenden
                    e.key == Key.F && e.isCtrlPressed -> { graph.shortcuts.tryEmit("suche"); true }
                    // Strg + Plus/Minus/0: Größe der Oberfläche, wie im Browser (auch auf dem Ziffernblock)
                    e.isCtrlPressed && (e.key == Key.Plus || e.key == Key.Equals || e.key == Key.NumPadAdd) -> { graph.look.zoomStep(1); true }
                    e.isCtrlPressed && (e.key == Key.Minus || e.key == Key.NumPadSubtract) -> { graph.look.zoomStep(-1); true }
                    e.isCtrlPressed && (e.key == Key.Zero || e.key == Key.NumPad0) -> { graph.look.zoomStep(0); true }
                    e.key == Key.Q && e.isCtrlPressed -> { exitApplication(); true }
                    e.key == Key.F11 -> {
                        DesktopWindow.fullscreen(!DesktopWindow.isFullscreen)
                        true
                    }
                    else -> false
                }
            },
        ) {
            LaunchedEffect(Unit) { nucleusWindow.setMinimumSize(DpSize(760.dp, 480.dp)) }
            // beim Größerziehen und Umschalten ist der neue Streifen kurz leer: gleich in der Farbe der App statt grau oder weiß
            val ground = graph.look.look.collectAsState().value.ground
            WindowBackground(at.romeserver.nativ.design.Palette.ground(ground).bg)
            val clip = androidx.compose.ui.platform.LocalClipboardManager.current
            androidx.compose.runtime.SideEffect { DesktopWindow.copy = { t -> clip.setText(androidx.compose.ui.text.AnnotatedString(t)) } }
            androidx.compose.runtime.DisposableEffect(nucleusWindow) {
                DesktopWindow.native = { nucleusWindow.setFullscreen(it) }
                if (start == "voll") DesktopWindow.fullscreen(true)
                onDispose { DesktopWindow.native = null }
            }
            LaunchedEffect(state) { snapshotFlow { state.placement }.collect { DesktopWindow.placed(it) } }
            // Größe merken (ohne Vollbild, das ist nur vorübergehend)
            LaunchedEffect(state) {
                snapshotFlow { state.size to state.placement }.debounce(600).collect { (sz, pl) ->
                    if (pl == WindowPlacement.Fullscreen) return@collect
                    win.edit().apply {
                        putBoolean("max", pl == WindowPlacement.Maximized)
                        if (pl == WindowPlacement.Floating) {
                            putFloat("breite", sz.width.value); putFloat("hoehe", sz.height.value)
                        }
                    }.apply()
                }
            }
            // zurück ins Fenster nach einer Pause: Netz neu prüfen (wie onResume am Handy)
            LaunchedEffect(Unit) {
                var was = true
                nucleusWindow.focusFlow.collect { f -> if (f && !was) { graph.conn.onForeground(); graph.updater.check() }; was = f }
            }
            val info = androidx.compose.ui.platform.LocalWindowInfo.current
            if (debug && "--vollbild" in args) LaunchedEffect(Unit) { DesktopWindow.probe { info.containerSize }; exitApplication() }
            else if (debug) LaunchedEffect(Unit) { StartMeter.run(graph, tour = "--rundgang" in args, scroll = "--scrollen" in args) }
            val d0 = androidx.compose.ui.platform.LocalDensity.current
            val d1 = if (d0.density > 1.01f) d0 else androidx.compose.ui.unit.Density(d0.density * screenBoost, d0.fontScale)
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides d1,
            ) { Ahead.Host {
            Box(
                Modifier.fillMaxSize().onPointerEvent(PointerEventType.Press) { ev ->
                    if (ev.button == PointerButton.Back) DesktopBack.dispatch()
                },
            ) {
                // Prüfen ohne Server: --play datei.mkv spielt nur die Datei (Bild, Bedienung, Tasten)
                val testFile = args.indexOf("--play").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }?.let(::File)
                if (testFile != null) {
                    at.romeserver.desktop.player.TestPlayer(testFile) { exitApplication() }
                } else AppShell(graph, coldStart = true, ui = DesktopUi, back = DesktopBack.handler)
            }
            } }
        }
    }
}
