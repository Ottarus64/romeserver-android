package at.romeserver.desktop

import at.romeserver.nativ.platform.Platform
import at.romeserver.nativ.platform.Prefs
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.size.Size
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Linux-Seite des gemeinsamen Kerns. Ordner nach XDG (im Flatpak zeigen die Variablen in die eigene Sandbox):
 * Einstellungen ~/.config/romeserver, Daten ~/.local/share/romeserver, Zwischenspeicher ~/.cache/romeserver.
 */
class DesktopPlatform(override val appVersion: String, override val versionCode: Int, override val debug: Boolean) : Platform {
    override val kind = "linux"

    private fun xdg(env: String, fallback: String): File =
        File(System.getenv(env)?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/" + fallback), "romeserver").apply { mkdirs() }

    val configDir: File = xdg("XDG_CONFIG_HOME", ".config")
    override val filesDir: File = xdg("XDG_DATA_HOME", ".local/share")
    override val cacheDir: File = xdg("XDG_CACHE_HOME", ".cache")
    override val mediaDir: File get() = File(filesDir, "Offline").apply { mkdirs() }

    /** Rechnername – aus /etc/hostname statt über DNS (das kann ohne Netz Sekunden dauern) */
    override val deviceName: String by lazy {
        runCatching { File("/etc/hostname").readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: System.getenv("HOSTNAME")?.takeIf { it.isNotBlank() } ?: "Linux"
    }

    override val coil: PlatformContext get() = PlatformContext.INSTANCE

    private val prefsCache = HashMap<String, FilePrefs>()
    override fun prefs(name: String): Prefs = synchronized(prefsCache) {
        prefsCache.getOrPut(name) { FilePrefs(File(configDir, "$name.json")) }
    }

    /** beim Beenden alles Ausstehende schreiben */
    fun flushPrefs() {
        synchronized(prefsCache) { prefsCache.values.toList() }.forEach { it.flush() }
        FilePrefs.drain()
    }

    /** feste Geräte-Kennung für den Server (Android leitet sie aus dem Gerät ab, hier einmal erzeugt und gemerkt) */
    private val deviceId: String by lazy {
        val p = prefs("rs-device")
        p.getString("id", null) ?: UUID.randomUUID().toString().also { p.edit().putString("id", it).commit() }
    }

    override fun jellyfin(configure: org.jellyfin.sdk.JellyfinOptions.Builder.() -> Unit): org.jellyfin.sdk.Jellyfin =
        org.jellyfin.sdk.createJellyfin {
            deviceInfo = org.jellyfin.sdk.model.DeviceInfo(id = deviceId, name = deviceName)
            configure()
        }

    override suspend fun pixels(url: String, w: Int, h: Int): IntArray? = runCatching {
        val req = ImageRequest.Builder(PlatformContext.INSTANCE).data(url).size(Size.ORIGINAL).build()
        val bmp = SingletonImageLoader.get(PlatformContext.INSTANCE).execute(req).image?.toBitmap() ?: return null
        withContext(Dispatchers.Default) {
            // auf w×h verkleinern (gefiltert, wie Androids scale(…, true)) und als ARGB auslesen
            val src = Image.makeFromBitmap(bmp)
            val dst = org.jetbrains.skia.Bitmap().apply { allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)) }
            Canvas(dst).use { it.drawImageRect(src, Rect.makeWH(src.width.toFloat(), src.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true) }
            val b = dst.readPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL), w * 4, 0, 0) ?: return@withContext null
            IntArray(w * h) { i ->
                val o = i * 4
                ((b[o + 3].toInt() and 0xFF) shl 24) or ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 1].toInt() and 0xFF) shl 8) or (b[o].toInt() and 0xFF)
            }
        }
    }.getOrNull()

    /** über xdg-open (im Flatpak geht das über das Portal an den Standard-Browser) */
    override fun openUrl(url: String) {
        runCatching { ProcessBuilder("xdg-open", url).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start() }
            .onFailure { runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) } }
    }

    override suspend fun pickFile(mime: String, extensions: List<String>): Pair<String, ByteArray>? =
        FileChooser.pick(extensions, multiple = false).firstOrNull()

    /** Linux hat kein Teilen-Menü: Text in die Zwischenablage, Datei (falls da) im Dateimanager zeigen */
    override fun shareText(subject: String, text: String, file: File?) {
        runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
        file?.let { openUrl(it.toURI().toString()) }
    }

    override val displayHdr: String get() = "keins"

    /** Fehlerbericht: Kopf + Protokoll als Datei in „Downloads“, Inhalt zusätzlich in der Zwischenablage, Datei öffnen */
    override fun report(head: List<Pair<String, String>>) {
        val all = listOf(
            "App" to "$appVersion (Linux)",
            "System" to osName(),
            "Java" to (System.getProperty("java.runtime.version") ?: "?"),
            "Flatpak" to (if (System.getenv("FLATPAK_ID") != null) "ja" else "nein"),
        ) + head
        val text = buildString {
            all.forEach { (k, v) -> append(k).append(": ").append(v).append('\n') }
            append('\n')
            append(DesktopLog.dump())
        }
        val dir = downloadDir()
        val f = File(dir, "Romeserver-Bericht-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")) + ".txt")
        runCatching { f.writeText(text) }
        shareText("Romeserver-Fehlerbericht", text, f.takeIf { it.exists() })
    }

    private fun osName(): String = runCatching {
        File("/etc/os-release").readLines().firstOrNull { it.startsWith("PRETTY_NAME=") }?.substringAfter('=')?.trim('"')
    }.getOrNull() ?: System.getProperty("os.name")

    /** Downloads-Ordner des Benutzers (xdg-user-dirs), sonst ~/Downloads */
    private fun downloadDir(): File {
        val home = System.getProperty("user.home")
        val fromCfg = runCatching {
            File(System.getenv("XDG_CONFIG_HOME") ?: "$home/.config", "user-dirs.dirs").readLines()
                .firstOrNull { it.startsWith("XDG_DOWNLOAD_DIR=") }?.substringAfter('=')?.trim('"')?.replace("\$HOME", home)
        }.getOrNull()
        return File(fromCfg ?: "$home/Downloads").takeIf { it.isDirectory } ?: File(home)
    }
}
