package at.romeserver.nativ

import android.os.Bundle
import kotlinx.coroutines.launch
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
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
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
                RomeserverRoot(graph)
            }
        }
    }

    // nach einer Pause neu prüfen: das Handy kann inzwischen im anderen Netz sein (Android meldet das nach dem Schlafen nicht immer)
    override fun onResume() {
        super.onResume()
        (application as RomeserverApp).graph.conn.onForeground()
    }
}
