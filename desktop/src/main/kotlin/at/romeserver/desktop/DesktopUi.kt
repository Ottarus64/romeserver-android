package at.romeserver.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.platform.BackHandler
import at.romeserver.nativ.platform.PlatformUi
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.launch

/** Linux-Bausteine der Oberfläche: Dateidialog des Systems und der mpv-Player */
object DesktopUi : PlatformUi {
    @Composable
    override fun rememberFilePicker(onPicked: (List<Pair<String, ByteArray>>) -> Unit): () -> Unit {
        val scope = rememberCoroutineScope()
        return remember(onPicked) {
            { scope.launch { onPicked(FileChooser.pick(listOf("nzb"), multiple = true, title = "NZB-Dateien wählen")) } }
        }
    }

    @Composable
    override fun rememberVideoPicker(onPicked: (at.romeserver.nativ.platform.PickedFile) -> Unit): () -> Unit {
        val scope = rememberCoroutineScope()
        return remember(onPicked) {
            {
                scope.launch {
                    FileChooser.files(listOf("mp4", "mkv", "mov", "webm", "m4v", "avi", "ts"), multiple = false, title = "Intro-Video wählen").firstOrNull()?.let { f ->
                        onPicked(at.romeserver.nativ.platform.PickedFile(f.name, f.length()) { f.inputStream() })
                    }
                }
            }
        }
    }

    @Composable
    override fun Player(graph: AppGraph, r: Route.Player, open: (at.romeserver.nativ.data.MediaCard) -> Unit, back: () -> Unit) {
        // ohne libmpv (sollte im Flatpak nie vorkommen): ruhiger Hinweis statt Absturz
        if (at.romeserver.desktop.player.LibMpv.lib == null) {
            BackHandler { back() }
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                Text("Zum Abspielen fehlt mpv (libmpv) auf diesem Rechner.", color = Color.White)
            }
            return
        }
        at.romeserver.desktop.player.LinuxPlayerRoute(graph, r, open, back)
    }
}
