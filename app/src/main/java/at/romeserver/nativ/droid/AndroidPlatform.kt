package at.romeserver.nativ.droid

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import at.romeserver.nativ.BuildConfig
import at.romeserver.nativ.platform.Platform
import at.romeserver.nativ.platform.Prefs
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import androidx.core.graphics.scale
import java.io.File

/** Android-Seite des gemeinsamen Kerns: Speicher, Jellyfin-SDK mit Context, Bilder, Teilen, Downloads */
class AndroidPlatform(private val app: Application) : Platform {
    override val kind = "android"
    override val appVersion: String = BuildConfig.VERSION_NAME
    override val versionCode: Int = BuildConfig.VERSION_CODE
    override val debug: Boolean = BuildConfig.DEBUG
    override val filesDir: File get() = app.filesDir
    override val cacheDir: File get() = app.cacheDir
    override val deviceName: String get() = android.os.Build.MODEL
    override val coil: coil3.PlatformContext get() = app

    private val prefsCache = HashMap<String, Prefs>()
    override fun prefs(name: String): Prefs = synchronized(prefsCache) {
        prefsCache.getOrPut(name) { AndroidPrefs(app.getSharedPreferences(name, Context.MODE_PRIVATE)) }
    }

    override fun jellyfin(configure: org.jellyfin.sdk.JellyfinOptions.Builder.() -> Unit): org.jellyfin.sdk.Jellyfin =
        org.jellyfin.sdk.createJellyfin {
            context = app
            configure()
        }

    override suspend fun pixels(url: String, w: Int, h: Int): IntArray? = runCatching {
        val req = ImageRequest.Builder(app).data(url).size(Size.ORIGINAL).allowHardware(false).build()
        val bmp = SingletonImageLoader.get(app).execute(req).image?.toBitmap() ?: return null
        val s = bmp.scale(w, h, true)
        IntArray(w * h).also { s.getPixels(it, 0, w, 0, 0, w, h) }
    }.getOrNull()

    override fun openUrl(url: String) {
        runCatching { app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Android wählt Dateien über das System-Fenster (siehe Berechtigungen-Seite); hier nicht nötig */
    override suspend fun pickFile(mime: String, extensions: List<String>): Pair<String, ByteArray>? = null

    override fun shareText(subject: String, text: String, file: File?) {
        runCatching {
            app.startActivity(
                Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text), subject)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    @Suppress("DEPRECATION")
    override val displayHdr: String
        get() = runCatching {
            val disp = app.getSystemService(android.hardware.display.DisplayManager::class.java)?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            disp?.hdrCapabilities?.supportedHdrTypes?.joinToString { when (it) { 1 -> "Dolby Vision"; 2 -> "HDR10"; 3 -> "HLG"; 4 -> "HDR10+"; else -> "$it" } }
        }.getOrNull().orEmpty().ifEmpty { "keins" }

    override fun report(head: List<Pair<String, String>>) =
        at.romeserver.nativ.diag.Diag.share(app, listOf("App" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${app.packageName}") + head)

    override val mediaDir: File get() = app.getExternalFilesDir("Offline") ?: File(app.filesDir, "Offline")

    override fun keepDownloading(): Boolean =
        runCatching { androidx.core.content.ContextCompat.startForegroundService(app, Intent(app, at.romeserver.nativ.data.OfflineService::class.java)) }.isSuccess

    /** im WLAN (oder Ethernet)? – auch hinter Tailscale (VPN), dann zählt das Netz darunter */
    override fun unmetered(): Boolean {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        @Suppress("DEPRECATION")
        return cm.allNetworks.any { n ->
            val c = cm.getNetworkCapabilities(n) ?: return@any false
            c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))
        }
    }

    override val hasNotes get() = true
    override fun notesAllowed() = at.romeserver.nativ.note.Notes.allowed(app)
    override fun openNotesSettings() {
        runCatching { app.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, app.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    override fun notesChanged() { (app as? at.romeserver.nativ.RomeserverApp)?.let { at.romeserver.nativ.note.CheckJob.plan(it, it.graph) } }

    /** nur, wo der Startbildschirm das Anheften anbietet */
    override val pinWidget: (() -> Unit)?
        get() {
            val m = android.appwidget.AppWidgetManager.getInstance(app) ?: return null
            if (!m.isRequestPinAppWidgetSupported) return null
            return { runCatching { m.requestPinAppWidget(android.content.ComponentName(app, at.romeserver.nativ.widget.ContinueWidget::class.java), null, null) } }
        }

    override fun removeLegacyDownload(id: Long) {
        runCatching { app.getSystemService(android.app.DownloadManager::class.java)?.remove(id) }
    }
}

/** Androids SharedPreferences hinter der gemeinsamen Schnittstelle */
class AndroidPrefs(val sp: android.content.SharedPreferences) : Prefs {
    override fun getString(key: String, def: String?) = sp.getString(key, def)
    override fun getBoolean(key: String, def: Boolean) = sp.getBoolean(key, def)
    override fun getInt(key: String, def: Int) = sp.getInt(key, def)
    override fun getLong(key: String, def: Long) = sp.getLong(key, def)
    override fun getFloat(key: String, def: Float) = sp.getFloat(key, def)
    override fun getStringSet(key: String, def: Set<String>?): Set<String>? = sp.getStringSet(key, def)
    override fun contains(key: String) = sp.contains(key)
    override val all: Map<String, *> get() = sp.all
    override fun edit(): Prefs.Editor = Ed(sp.edit())

    private class Ed(val e: android.content.SharedPreferences.Editor) : Prefs.Editor {
        override fun putString(key: String, value: String?) = apply { e.putString(key, value) }
        override fun putBoolean(key: String, value: Boolean) = apply { e.putBoolean(key, value) }
        override fun putInt(key: String, value: Int) = apply { e.putInt(key, value) }
        override fun putLong(key: String, value: Long) = apply { e.putLong(key, value) }
        override fun putFloat(key: String, value: Float) = apply { e.putFloat(key, value) }
        override fun putStringSet(key: String, value: Set<String>?) = apply { e.putStringSet(key, value) }
        override fun remove(key: String) = apply { e.remove(key) }
        override fun clear() = apply { e.clear() }
        override fun apply() = e.apply()
        override fun commit() = e.commit()
    }
}
