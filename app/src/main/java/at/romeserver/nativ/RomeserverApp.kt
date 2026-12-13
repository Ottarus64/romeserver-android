package at.romeserver.nativ

import android.app.Application
import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.SessionStore
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade

/** Einfacher App-Graph ohne DI-Rahmenwerk – wenige, langlebige Bausteine */
class AppGraph(val app: Application) {
    val sessions = SessionStore(app)
    val repo = JellyfinRepo(app)
    val lang = at.romeserver.nativ.player.LangMemory(app)
    val look = at.romeserver.nativ.data.Look(app)
    val prefs: android.content.SharedPreferences = app.getSharedPreferences("rs-app", android.content.Context.MODE_PRIVATE)
    /** für Arbeit, die eine Seite überdauern muss (z. B. dem Server „Wiedergabe beendet“ melden, nachdem der Player zu ist) */
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
}

class RomeserverApp : Application(), SingletonImageLoader.Factory {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) timber.log.Timber.plant(timber.log.Timber.DebugTree())
        graph = AppGraph(this)
    }

    // Bilder: großer Speicher-Puffer, damit Reihen beim Zurückscrollen sofort stehen
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.3).build() }
            .crossfade(180)
            .build()
}
