package at.romeserver.nativ

import android.os.Bundle
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import at.romeserver.nativ.design.RsTheme
import at.romeserver.nativ.design.RsColors
import at.romeserver.nativ.design.Palette
import at.romeserver.nativ.design.animated
import at.romeserver.nativ.data.MoodMode
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import at.romeserver.nativ.ui.RomeserverRoot

class MainActivity : ComponentActivity() {
    /** Tasten zuerst an den Player (Lautstärketasten: eigene Anzeige statt der des Systems) */
    var keyHook: ((android.view.KeyEvent) -> Boolean)? = null

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean = keyHook?.invoke(event) == true || super.dispatchKeyEvent(event)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Android zeigt nur den ruhigen Grund (ohne Zeichen) und gibt sofort an unser Startbild ab – gleicher Ton, unsichtbar
        installSplashScreen().setOnExitAnimationListener { it.remove() }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val graph = (application as RomeserverApp).graph
        // schon angemeldet, aber noch keine Wege eingerichtet (Update von einer älteren Version): jetzt nachholen
        graph.sessions.session.value?.let { s ->
            if (!graph.conn.enabled) graph.scope.launch { runCatching { graph.conn.autoSetup(s.server) } }
        }
        setContent {
            // Aussehen aus den Einstellungen; bei „Überall“ trägt die ganze App die Farbe des zuletzt besuchten Titels
            val look by graph.look.look.collectAsState()
            val global by graph.look.global.collectAsState()
            val base = RsColors.of(Palette.accent(look.accent), Palette.ground(look.ground))
            val colors = if (look.mood == MoodMode.UEBERALL) base.withMood(global, buttons = false) else base
            RsTheme(animated(colors)) {
                // Startbild nur beim Kaltstart (nicht nach Drehen o. Ä.)
                var splash by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(savedInstanceState == null) }
                val appIn = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (splash) 0f else 1f) }
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val session by graph.sessions.session.collectAsState()
                val homeReady by graph.homeReady.collectAsState()
                // nicht angemeldet → nichts zu laden; sonst bis die Startseite steht (höchstens 8 s)
                var timeUp by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(8_000); timeUp = true }
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                    // die Seite unter dem Startbild kommt beim Abgang ganz leicht näher (wie bisher)
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().graphicsLayer {
                            val t = appIn.value
                            alpha = 0.3f + 0.7f * t
                            scaleX = 0.98f + 0.02f * t; scaleY = scaleX
                        },
                    ) {
                        // gemeinsamer Kern: Plattform, Android-Bausteine und die Zurück-Geste
                        androidx.compose.runtime.CompositionLocalProvider(
                            at.romeserver.nativ.platform.LocalPlatform provides graph.platform,
                            at.romeserver.nativ.platform.LocalPlatformUi provides at.romeserver.nativ.droid.AndroidUi,
                            at.romeserver.nativ.platform.LocalBack provides { enabled, onBack -> androidx.activity.compose.BackHandler(enabled, onBack) },
                        ) { RomeserverRoot(graph) }
                    }
                    if (splash) {
                        // Abgang ohne Flug ins Kopf-Zeichen: das Logo tritt leicht nach vorn und blendet aus
                        at.romeserver.nativ.design.Splash(
                            ready = session == null || homeReady || timeUp,
                            flyTo = null,
                            onLeave = { scope.launch { appIn.animateTo(1f, androidx.compose.animation.core.tween(310, easing = at.romeserver.nativ.design.RsMotion.enter)) } },
                            onDone = { splash = false },
                        )
                    }
                }
            }
        }
    }

    // nach einer Pause neu prüfen: das Handy kann inzwischen im anderen Netz sein (Android meldet das nach dem Schlafen nicht immer)
    override fun onResume() {
        super.onResume()
        val g = (application as RomeserverApp).graph
        g.conn.onForeground()
        // Updates: höchstens alle 6 h nachsehen; zurück aus „Unbekannte Apps installieren“ → weiter installieren
        g.updater.onResume()
        g.updater.check()
    }
}
