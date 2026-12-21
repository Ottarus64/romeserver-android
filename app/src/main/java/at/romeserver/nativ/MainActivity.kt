package at.romeserver.nativ

import android.os.Bundle
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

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
            at.romeserver.nativ.ui.AppShell(
                graph, coldStart = savedInstanceState == null, ui = at.romeserver.nativ.droid.AndroidUi,
                back = { enabled, onBack -> androidx.activity.compose.BackHandler(enabled, onBack) },
            )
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
