package at.romeserver.nativ.player

import android.os.SystemClock
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.player.deviceprofile.DeviceProfileBuilder
import at.romeserver.nativ.player.source.MediaSourceResolver
import at.romeserver.nativ.player.source.RemoteJellyfinMediaSource
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import timber.log.Timber
import java.util.UUID

/**
 * Abspielen vorbereiten, solange man noch auf der Detailseite oder Folge ist: Eintrag, Abspiel-Infos des Servers
 * (PlaybackInfo) und – im Kinomodus – die Intros liegen beim Tippen auf „Abspielen“ schon bereit. Der Player muss dann
 * nicht erst zum Server, sondern öffnet gleich die Datei. Bei einer Serie wird die nächste Folge vorbereitet.
 *
 * Das Geräteprofil (welche Formate das Handy selbst kann) wird einmal je App-Start im Hintergrund ermittelt; das
 * Abfragen aller Decoder dauert auf manchen Geräten spürbar und lag bisher bei jedem Start im Weg.
 */
class PlayWarm(private val graph: AppGraph) : at.romeserver.nativ.platform.Warmer {
    val profile: DeviceProfile by lazy { DeviceProfileBuilder().getDeviceProfile() }

    init {
        graph.scope.launch(Dispatchers.Default) { runCatching { profile } }
    }

    class Entry(
        val at: Long,
        val cap: Int?,
        /** was wirklich gespielt wird (bei einer Serie die nächste Folge) */
        val target: Deferred<UUID?>,
        val item: Deferred<BaseItemDto?>,
        val src: Deferred<Result<RemoteJellyfinMediaSource>>,
        val intros: Deferred<List<BaseItemDto>>?,
    )

    private val map = HashMap<String, Entry>()
    private val inflight = HashSet<String>()
    @Volatile private var releasedAt = 0L

    private fun fresh(e: Entry?) = e != null && SystemClock.elapsedRealtime() - e.at < 90_000

    /** Grenze der Datenrate wie im Player: zu Hause „Zuhause“, über Tailscale „Unterwegs“ (0 = Automatisch) */
    suspend fun cap(): Pair<Int, Int?> {
        val away = (graph.conn.state.value as? at.romeserver.nativ.data.Connection.State.Online)?.kind == at.romeserver.nativ.data.Connection.Kind.TAILSCALE
        val q = if (away) graph.play.value.qAway else graph.play.value.qHome
        return q to when {
            q > 0 -> q
            q < 0 -> null
            else -> graph.bandwidth.autoCap()
        }
    }

    /** id (Film, Folge oder Serie) zum Abspielen vorbereiten; schon vorbereitet → nichts tun */
    override fun warm(id: String) {
        synchronized(map) { if (fresh(map[id]) || !inflight.add(id)) return }
        val s = graph.sessions.session.value ?: run { synchronized(map) { inflight.remove(id) }; return }
        graph.scope.launch {
            // gerade erst gestoppt: dem Server kurz Zeit lassen, die neue Stelle zu speichern (sonst stimmt „Fortsetzen“ nicht)
            val wait = 2_500 - (SystemClock.elapsedRealtime() - releasedAt)
            if (wait > 0) kotlinx.coroutines.delay(wait)
            val api = graph.repo.client(s)
            val uid = UUID.fromString(s.userId)
            val (_, cap) = cap()
            val req = UUID.fromString(id)
            // Serie → nächste Folge (sonst die erste), sonst der Eintrag selbst
            val first = async { runCatching { api.userLibraryApi.getItem(itemId = req, userId = uid).content }.getOrNull() }
            val target = async {
                val it = first.await() ?: return@async null
                if (it.type != BaseItemKind.SERIES) return@async it.id
                runCatching {
                    api.tvShowsApi.getNextUp(GetNextUpRequest(userId = uid, seriesId = it.id, limit = 1)).content.items.orEmpty().firstOrNull()
                        ?: at.romeserver.nativ.data.JellyfinRepo.firstEpisode(api.tvShowsApi.getEpisodes(GetEpisodesRequest(seriesId = it.id, userId = uid, limit = 200)).content.items.orEmpty())
                }.getOrNull()?.id
            }
            val item = async {
                val t = target.await() ?: return@async null
                if (t == req) first.await() else runCatching { api.userLibraryApi.getItem(itemId = t, userId = uid).content }.getOrNull()
            }
            val src = async {
                val t = target.await() ?: return@async Result.failure(PlayerException.UnsupportedContent())
                MediaSourceResolver(api).resolveMediaSource(itemId = t, deviceProfile = profile, maxStreamingBitrate = cap, itemHint = item)
            }
            val intros = if (graph.play.value.intro) async {
                val t = target.await() ?: return@async emptyList()
                runCatching { api.userLibraryApi.getIntros(itemId = t, userId = uid).content.items.orEmpty() }.getOrDefault(emptyList())
            } else null
            synchronized(map) { map[id] = Entry(SystemClock.elapsedRealtime(), cap, target, item, src, intros); inflight.remove(id) }
            Timber.d("Abspielen vorbereitet: %s", id)
        }
    }

    /** Vorbereitetes für id nehmen (nur einmal – jede Wiedergabe bekommt ihre eigene Sitzung), wenn die Grenze noch passt */
    fun take(id: String, cap: Int?): Entry? = synchronized(map) {
        map.remove(id)?.takeIf { fresh(it) && it.cap == cap && !(it.src.isCompleted && it.src.getCompletedOrNull()?.isFailure == true) }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun <T> Deferred<T>.getCompletedOrNull(): T? = runCatching { getCompleted() }.getOrNull()

    /** Serie → Folge: das Vorbereitete gilt dann für die Folge selbst */
    fun adopt(id: String, e: Entry) = synchronized(map) { map[id] = e }

    /** nach Gesehen/Fortschritt: nicht mit alten Angaben starten */
    override fun forget(id: String) = synchronized(map) { map.remove(id); Unit }

    /** Player zu: alles Vorbereitete ist veraltet (Stelle, Gesehen) */
    fun released() = synchronized(map) { map.clear(); releasedAt = SystemClock.elapsedRealtime() }
}
