package at.romeserver.nativ.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import java.io.File

/**
 * Was Android und Linux verschieden machen – der gemeinsame Kern fragt nur hier. Android: RomeserverApp, Linux: Main.
 */
interface Platform {
    /** „android“ oder „linux“ */
    val kind: String
    val isDesktop: Boolean get() = kind == "linux"
    val appVersion: String
    val versionCode: Int
    val debug: Boolean
    /** privater Speicher der App (Android filesDir, Linux ~/.local/share/romeserver) */
    val filesDir: File
    val cacheDir: File
    /** Name dieses Geräts für den Server (Dashboard) */
    val deviceName: String

    fun prefs(name: String): Prefs

    /** Jellyfin-SDK passend zur Plattform (Android setzt den Context dazu) */
    fun jellyfin(configure: org.jellyfin.sdk.JellyfinOptions.Builder.() -> Unit): org.jellyfin.sdk.Jellyfin

    /** kleines Bild holen und auf w×h verkleinern: ARGB-Pixel (für die Farbe eines Titels) */
    suspend fun pixels(url: String, w: Int, h: Int): IntArray?

    /** Link im Browser / passender App öffnen */
    fun openUrl(url: String)

    /** Datei wählen (z. B. NZB); Name und Inhalt, null = abgebrochen */
    suspend fun pickFile(mime: String, extensions: List<String>): Pair<String, ByteArray>?

    /** Text teilen (Fehlerbericht): Android-Teilen, Linux Zwischenablage + Datei */
    fun shareText(subject: String, text: String, file: File? = null)

    /** HDR-Arten des Bildschirms für den Fehlerbericht („HDR10, HLG“ / „keins“) */
    val displayHdr: String get() = "keins"

    /** Kontext für Coil (Android: Context, Linux: PlatformContext.INSTANCE) */
    val coil: coil3.PlatformContext

    /** Fehlerbericht mit Kopfzeilen teilen (Android: Teilen-Menü, Linux: Datei + Zwischenablage) */
    fun report(head: List<Pair<String, String>>)

    // ---- Benachrichtigungen und Widget (nur Android) ----
    val hasNotes: Boolean get() = false
    fun notesAllowed(): Boolean = true
    /** Einstellungen des Systems für die Benachrichtigungen dieser App */
    fun openNotesSettings() {}
    /** Auswahl geändert: regelmäßiges Nachsehen ein- oder ausschalten */
    fun notesChanged() {}
    /** Widget auf den Startbildschirm legen; null = geht hier nicht */
    val pinWidget: (() -> Unit)? get() = null

    // ---- Downloads aufs Gerät ----
    /** Ordner für heruntergeladene Videos */
    val mediaDir: File
    /**
     * Downloads laufen lassen, auch wenn die App im Hintergrund ist (Android: Vordergrund-Dienst).
     * true = der Dienst übernimmt die Warteschlange; false = die App lädt selbst (Linux: läuft ohnehin weiter)
     */
    fun keepDownloading(): Boolean = false
    /** Netz ohne Volumen-Grenze (WLAN/LAN)? – für „Nur über WLAN“ */
    fun unmetered(): Boolean = true
    /** alter Android-Download (DownloadManager) entfernen */
    fun removeLegacyDownload(id: Long) {}
}

val LocalPlatform = staticCompositionLocalOf<Platform> { error("Keine Plattform gesetzt") }

/**
 * Zurück (Android: Zurück-Geste/-Taste; Linux: Esc, Maus-Zurück-Taste) – die Plattform liefert die Umsetzung,
 * der gemeinsame Code ruft nur BackHandler(enabled) { … } auf.
 */
val LocalBack = staticCompositionLocalOf<@Composable (Boolean, () -> Unit) -> Unit> { { _, _ -> } }

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) = LocalBack.current(enabled, onBack)
