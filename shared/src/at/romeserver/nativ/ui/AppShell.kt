package at.romeserver.nativ.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.MoodMode
import at.romeserver.nativ.design.Palette
import at.romeserver.nativ.design.RsColors
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsTheme
import at.romeserver.nativ.design.Splash
import at.romeserver.nativ.design.animated
import at.romeserver.nativ.platform.LocalBack
import at.romeserver.nativ.platform.LocalPlatform
import at.romeserver.nativ.platform.LocalPlatformUi
import at.romeserver.nativ.platform.PlatformUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Die ganze App samt Farben und Startbild – Android (MainActivity) und Linux (Main) zeigen nur das hier.
 * [coldStart]: Startbild zeigen (nicht nach Drehen o. Ä.); [back]: wie die Plattform „Zurück“ meldet.
 */
@Composable
fun AppShell(graph: AppGraph, coldStart: Boolean, ui: PlatformUi, back: @Composable (Boolean, () -> Unit) -> Unit) {
    // Aussehen aus den Einstellungen; bei „Überall“ trägt die ganze App die Farbe des zuletzt besuchten Titels
    val look by graph.look.look.collectAsState()
    val global by graph.look.global.collectAsState()
    val base = RsColors.of(Palette.accent(look.accent), Palette.ground(look.ground))
    val colors = if (look.mood == MoodMode.UEBERALL) base.withMood(global, buttons = false) else base
    RsTheme(animated(colors)) {
        var splash by rememberSaveable { mutableStateOf(coldStart) }
        val appIn = remember { Animatable(if (splash) 0f else 1f) }
        val scope = rememberCoroutineScope()
        val session by graph.sessions.session.collectAsState()
        val homeReady by graph.homeReady.collectAsState()
        // nicht angemeldet → nichts zu laden; sonst bis die Startseite steht (höchstens 8 s)
        var timeUp by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(8_000); timeUp = true }
        Box(Modifier.fillMaxSize()) {
            // die Seite unter dem Startbild kommt beim Abgang ganz leicht näher (wie bisher)
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val t = appIn.value
                    alpha = 0.3f + 0.7f * t
                    scaleX = 0.98f + 0.02f * t; scaleY = scaleX
                },
            ) {
                CompositionLocalProvider(
                    // Linux: breites Layout (Leiste links, größere Karten); Handy wie bisher
                    at.romeserver.nativ.design.LocalLayout provides if (graph.platform.isDesktop) at.romeserver.nativ.design.RsLayout.Wide else at.romeserver.nativ.design.RsLayout.Phone,
                    LocalPlatform provides graph.platform,
                    LocalPlatformUi provides ui,
                    LocalBack provides back,
                ) { RomeserverRoot(graph) }
            }
            if (splash) {
                // Abgang ohne Flug ins Kopf-Zeichen: das Logo tritt leicht nach vorn und blendet aus
                Splash(
                    ready = session == null || homeReady || timeUp,
                    flyTo = null,
                    onLeave = { scope.launch { appIn.animateTo(1f, tween(310, easing = RsMotion.enter)) } },
                    onDone = { splash = false },
                )
            }
        }
    }
}
