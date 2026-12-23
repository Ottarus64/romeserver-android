package at.romeserver.nativ

import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade

class RomeserverApp : Application(), SingletonImageLoader.Factory {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) timber.log.Timber.plant(timber.log.Timber.DebugTree())
        // gemeinsamer Kern: Protokoll, Uhr und Version gehen über die Plattform-Schicht
        at.romeserver.nativ.platform.Timber.sink = { l, m, t ->
            when (l) {
                'd' -> timber.log.Timber.d(t, "%s", m)
                'w' -> timber.log.Timber.w(t, "%s", m)
                'e' -> timber.log.Timber.e(t, "%s", m)
                else -> timber.log.Timber.i(t, "%s", m)
            }
        }
        at.romeserver.nativ.platform.Clock.source = { android.os.SystemClock.elapsedRealtime() }
        at.romeserver.nativ.platform.AppInfo.version = BuildConfig.VERSION_NAME
        at.romeserver.nativ.platform.AppInfo.code = BuildConfig.VERSION_CODE
        // Protokoll für Fehlerberichte (Einstellungen → App & Updates)
        at.romeserver.nativ.diag.Diag.init(this)
        // Update aus der bisherigen Romeserver-App: Anmeldung übernehmen, Reste wegräumen (einmalig, vor dem Graphen)
        val fromOld = at.romeserver.nativ.data.Legacy.run(this)
        graph = AppGraph(
            at.romeserver.nativ.droid.AndroidPlatform(this),
            at.romeserver.nativ.droid.AndroidNetWatch(this),
            makeUpdater = { at.romeserver.nativ.update.AndroidUpdater(this) },
            makeWarm = { at.romeserver.nativ.player.PlayWarm(it) },
        )
        if (fromOld) graph.scope.launch {
            graph.sessions.accounts.value.filter { it.userName.isBlank() }.forEach { s ->
                graph.repo.userName(s)?.let { graph.sessions.rename(s, it) }
            }
        }
        // Leitungsmessung unterwegs sofort beobachten (Wechsel auf Tailscale → im Hintergrund messen)
        graph.bandwidth
        // Widget: nach dem Schauen den neuen Stand zeigen; bei Abmelden oder anderem Konto sofort umstellen
        graph.scope.launch {
            graph.playChanged.collectLatest { t -> if (t > 0) { kotlinx.coroutines.delay(1_500); runCatching { at.romeserver.nativ.widget.Widget.refresh(this@RomeserverApp, graph) } } }
        }
        graph.scope.launch {
            graph.sessions.session.map { it?.let { s -> s.server + "|" + s.userId } }.distinctUntilChanged().drop(1).collectLatest {
                at.romeserver.nativ.note.Notes.clear(this@RomeserverApp)
                at.romeserver.nativ.note.CheckJob.plan(this@RomeserverApp, graph)
                runCatching { at.romeserver.nativ.widget.Widget.refresh(this@RomeserverApp, graph, first = true) }
            }
        }
    }

    // Bilder: großer Speicher-Puffer, damit Reihen beim Zurückscrollen sofort stehen
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.3).build() }
            // Bilder aus Reihen, die noch über den anderen Weg (Heimnetz/Tailscale) geladen wurden, kommen trotzdem an
            .components { add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { graph.conn.http().build() })) }
            .crossfade(180)
            .build()
}
