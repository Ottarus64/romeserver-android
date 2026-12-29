package at.romeserver.nativ.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Bausteine der Oberfläche, die nur die Plattform kann: Dateiauswahl, Player, Benachrichtigungs-Erlaubnis.
 * Android: Activity-Ergebnisse und ExoPlayer; Linux: Dateidialog und mpv.
 */
interface PlatformUi {
    /** gibt eine Funktion zurück, die die Dateiauswahl öffnet; gewählte Dateien (Name, Inhalt) kommen an [onPicked] */
    @Composable fun rememberFilePicker(onPicked: (List<Pair<String, ByteArray>>) -> Unit): () -> Unit

    /** ein Video wählen – wird nicht eingelesen, sondern beim Hochladen gelesen (Intros sind schnell mehrere hundert MB) */
    @Composable fun rememberVideoPicker(onPicked: (PickedFile) -> Unit): () -> Unit = { }

    /** der Player (füllt den ganzen Bildschirm); [open]: nach dem Verlassen einen vorgeschlagenen Titel öffnen */
    @Composable fun Player(graph: at.romeserver.nativ.AppGraph, r: at.romeserver.nativ.ui.Route.Player, open: (at.romeserver.nativ.data.MediaCard) -> Unit, back: () -> Unit)

    /** einmal nach der Erlaubnis für Benachrichtigungen fragen (Android 13+; Linux: nichts) */
    @Composable fun rememberNotificationAsk(): () -> Unit = { }
}

/** size -1 = unbekannt */
class PickedFile(val name: String, val size: Long, val open: () -> java.io.InputStream)

val LocalPlatformUi = staticCompositionLocalOf<PlatformUi> { error("Keine Plattform-Oberfläche gesetzt") }

/** Version der App – von der Plattform beim Start gesetzt (gilt auch in den Bildschirm-Tests) */
object AppInfo {
    @Volatile var version: String = "0.0.1"
    @Volatile var code: Int = 0
    @Volatile var desktop: Boolean = false
    /** wie das eigene Gerät heißt („auf dem Gerät“ am Handy, „auf dem Rechner“ unter Linux) */
    val device: String get() = if (desktop) "Rechner" else "Gerät"
}
