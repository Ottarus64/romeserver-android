package at.romeserver.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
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
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.io.File

/**
 * Skalierung für große Bildschirme: Java kennt unter Linux nur GDK_SCALE. Ist nichts gesetzt, nach der Auflösung des
 * Bildschirms (aus /sys, ohne AWT – das muss vor dem ersten Fenster feststehen): 4K → 2×, 1440p → 1,25×.
 */
private fun uiScale() {
    if (System.getProperty("sun.java2d.uiScale") != null || System.getenv("GDK_SCALE") != null) return
    val h = runCatching {
        java.io.File("/sys/class/drm").listFiles().orEmpty()
            .filter { java.io.File(it, "status").takeIf { f -> f.exists() }?.readText()?.trim() == "connected" }
            .mapNotNull { java.io.File(it, "modes").takeIf { f -> f.exists() }?.readLines()?.firstOrNull()?.substringAfter('x')?.toIntOrNull() }
            .maxOrNull()
    }.getOrNull() ?: return
    val scale = when { h >= 2000 -> "2"; h >= 1400 -> "1.25"; else -> return }
    System.setProperty("sun.java2d.uiScale", scale)
}

/** Fensterklasse wie die .desktop-Datei – so zeigen Dock und Alt+Tab das richtige Symbol */
private fun wmClass() = runCatching {
    val tk = java.awt.Toolkit.getDefaultToolkit()
    tk.javaClass.getDeclaredField("awtAppClassName").apply { isAccessible = true }.set(tk, "at.romeserver.Romeserver")
}

@OptIn(ExperimentalComposeUiApi::class, kotlinx.coroutines.FlowPreview::class)
fun main(args: Array<String>) {
    uiScale()
    wmClass()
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
    application {
        // erstes Öffnen: 16:9, gut 80 % des Bildschirms; danach wie zuletzt
        val screen = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrNull()
        val defW = screen?.let { minOf(it.width * 0.82f, it.height * 0.82f * 16f / 9f) } ?: 1440f
        val state = rememberWindowState(
            placement = if (win.getBoolean("max", false)) WindowPlacement.Maximized else WindowPlacement.Floating,
            position = if (win.contains("x")) WindowPosition(win.getFloat("x", 0f).dp, win.getFloat("y", 0f).dp) else WindowPosition.PlatformDefault,
            size = DpSize(win.getFloat("w", defW).dp, win.getFloat("h", defW * 9f / 16f).dp),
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
                    e.key == Key.Escape -> DesktopBack.dispatch() || (state.placement == WindowPlacement.Fullscreen).also { if (it) DesktopWindow.fullscreen(false) }
                    e.key == Key.DirectionLeft && e.isAltPressed -> DesktopBack.dispatch()
                    // Strg+F: Suche; Strg+Q: beenden
                    e.key == Key.F && e.isCtrlPressed -> { graph.shortcuts.tryEmit("suche"); true }
                    // Strg + Plus/Minus/0: Größe der Oberfläche, wie im Browser (auch auf dem Ziffernblock)
                    e.isCtrlPressed && (e.key == Key.Plus || e.key == Key.Equals || e.key == Key.NumPadAdd) -> { graph.look.zoomStep(1); true }
                    e.isCtrlPressed && (e.key == Key.Minus || e.key == Key.NumPadSubtract) -> { graph.look.zoomStep(-1); true }
                    e.isCtrlPressed && (e.key == Key.Zero || e.key == Key.NumPad0) -> { graph.look.zoomStep(0); true }
                    e.key == Key.Q && e.isCtrlPressed -> { exitApplication(); true }
                    e.key == Key.F11 -> {
                        state.placement = if (state.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
                        true
                    }
                    else -> false
                }
            },
        ) {
            window.minimumSize = Dimension(960, 600)
            // Größe und Lage merken (ohne Vollbild, das ist nur vorübergehend)
            LaunchedEffect(state) {
                snapshotFlow { Triple(state.size, state.position, state.placement) }.debounce(600).collect { (sz, pos, pl) ->
                    if (pl == WindowPlacement.Fullscreen) return@collect
                    win.edit().apply {
                        putBoolean("max", pl == WindowPlacement.Maximized)
                        if (pl == WindowPlacement.Floating) {
                            putFloat("w", sz.width.value); putFloat("h", sz.height.value)
                            if (pos is WindowPosition.Absolute) { putFloat("x", pos.x.value); putFloat("y", pos.y.value) }
                        }
                    }.apply()
                }
            }
            // zurück ins Fenster nach einer Pause: Netz neu prüfen (wie onResume am Handy)
            val focused by androidx.compose.runtime.rememberUpdatedState(window.isFocused)
            LaunchedEffect(Unit) {
                var was = true
                snapshotFlow { focused }.collect { f -> if (f && !was) { graph.conn.onForeground(); graph.updater.check() }; was = f }
            }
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
        }
    }
}
