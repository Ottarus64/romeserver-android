package at.romeserver.nativ.droid

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.platform.PlatformUi
import at.romeserver.nativ.ui.Route

/** Android-Bausteine der Oberfläche: System-Dateiauswahl, ExoPlayer, Benachrichtigungs-Erlaubnis */
object AndroidUi : PlatformUi {
    @Composable
    override fun rememberFilePicker(onPicked: (List<Pair<String, ByteArray>>) -> Unit): () -> Unit {
        val ctx = LocalContext.current
        // gleich einlesen: Android gibt den Zugriff auf die Dateien sonst wieder ab
        val l = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            onPicked(uris.mapNotNull { u ->
                val name = runCatching {
                    ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                }.getOrNull() ?: "upload.nzb"
                runCatching { ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } }.getOrNull()?.let { name to it }
            })
        }
        return { l.launch("*/*") }
    }

    @Composable
    override fun Player(graph: AppGraph, r: Route.Player, back: () -> Unit) =
        at.romeserver.nativ.player.PlayerRoute(graph, r.id, r.fromStart, r.audio, r.sub, r.shuffle, back = back)

    @Composable
    override fun rememberNotificationAsk(): () -> Unit {
        val ctx = LocalContext.current
        val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        return {
            if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(
                    ctx, android.Manifest.permission.POST_NOTIFICATIONS,
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) runCatching { l.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}
