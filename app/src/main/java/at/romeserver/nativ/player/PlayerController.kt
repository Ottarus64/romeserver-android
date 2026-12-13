package at.romeserver.nativ.player

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.BuildConfig
import at.romeserver.nativ.data.Session
import at.romeserver.nativ.player.deviceprofile.DeviceProfileBuilder
import at.romeserver.nativ.player.source.JellyfinMediaSource
import at.romeserver.nativ.player.source.MediaSourceResolver
import at.romeserver.nativ.player.source.RemoteJellyfinMediaSource
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.api.client.util.AuthorizationHeaderBuilder
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.MediaProtocol
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import org.jellyfin.sdk.model.extensions.inWholeTicks
import timber.log.Timber

/** Nächste Folge (für den Knopf und das automatische Weiterspielen) */
data class NextUp(val id: String, val title: String, val label: String, val imageUrl: String?)

/**
 * Der Player: ExoPlayer mit Jellyfins Medienquellen (Direktwiedergabe, wenn das Handy das Format kann, sonst Umwandlung als HLS),
 * Spuren wie die bisherige App (TrackSelectionHelper), Meldungen an den Server (Start, alle 10 s Fortschritt, Ende → Weiterschauen
 * stimmt überall), nächste Folge. Lebt so lange wie die Player-Seite.
 */
class PlayerController(
    context: Context,
    private val graph: AppGraph,
    private val session: Session,
    itemId: String,
    private val scope: CoroutineScope,
) : TrackHost, Player.Listener {
    private val api: ApiClient = graph.repo.client(session)
    private val userId = UUID.fromString(session.userId)
    private val resolver = MediaSourceResolver(api)
    private val profile by lazy { DeviceProfileBuilder().getDeviceProfile() }

    val trackSelector = DefaultTrackSelector(context)
    private val tracks = TrackSelectionHelper(this, trackSelector)

    // Anfragen an den eigenen Server bekommen die Anmeldung als Kopfzeile (nicht in der Adresse)
    private val dataSource = ResolvingDataSource.Factory(
        DefaultDataSource.Factory(context, OkHttpDataSource.Factory(OkHttpClient()).setUserAgent("Romeserver/${BuildConfig.VERSION_NAME}")),
    ) { spec ->
        if (spec.uri.authority == api.baseUrl?.toUri()?.authority) {
            spec.withRequestHeaders(
                mapOf(
                    "Authorization" to AuthorizationHeaderBuilder.buildHeader(
                        clientName = api.clientInfo.name,
                        clientVersion = api.clientInfo.version,
                        deviceId = api.deviceInfo.id,
                        deviceName = api.deviceInfo.name,
                        accessToken = api.accessToken,
                    ),
                ),
            )
        } else spec
    }

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setTrackSelector(trackSelector)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
        // großzügiger Puffer: übers Heimnetz/Tailscale lieber etwas mehr vorladen als stocken
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(30_000, 120_000, 1_500, 3_000).build())
        .setSeekBackIncrementMs(SEEK_MS)
        .setSeekForwardIncrementMs(SEEK_MS)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .build()
        .also { it.addListener(this) }

    // Kopfhörer-/Bluetooth-Tasten und System-Medienbedienung
    private val mediaSession = MediaSession.Builder(context, player).setId("rs-${UUID.randomUUID()}").build()

    var source by mutableStateOf<RemoteJellyfinMediaSource?>(null)
        private set
    var title by mutableStateOf("")
        private set
    var subtitle by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var next by mutableStateOf<NextUp?>(null)
        private set
    var ended by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var buffering by mutableStateOf(true)
        private set
    /** Spuren geändert → Menüs neu zeichnen */
    var tracksVersion by mutableStateOf(0)
        private set
    var speed by mutableStateOf(1f)
        private set

    private var currentItem: BaseItemDto? = null
    private var progressJob: Job? = null
    private var triedTranscode = false
    private var startReported = false

    override val mediaSourceOrNull: JellyfinMediaSource? get() = source
    override val playerOrNull: Player get() = player

    init {
        scope.launch { load(UUID.fromString(itemId), resume = true) }
    }

    /** Eintrag laden und abspielen. resume: an der gemerkten Stelle weiter */
    private suspend fun load(
        id: UUID,
        resume: Boolean,
        at: Duration? = null,
        audioIndex: Int? = null,
        subtitleIndex: Int? = null,
        noDirect: Boolean = false,
    ) {
        error = null
        ended = false
        buffering = true
        var item = runCatching { withContext(Dispatchers.IO) { api.userLibraryApi.getItem(itemId = id, userId = userId).content } }.getOrNull()
        // Serie: die nächste Folge (sonst die erste) abspielen
        if (item?.type == BaseItemKind.SERIES) {
            val ep = runCatching {
                withContext(Dispatchers.IO) {
                    api.tvShowsApi.getNextUp(GetNextUpRequest(userId = userId, seriesId = item!!.id, limit = 1)).content.items.orEmpty().firstOrNull()
                        ?: api.tvShowsApi.getEpisodes(GetEpisodesRequest(seriesId = item!!.id, userId = userId, limit = 1)).content.items.orEmpty().firstOrNull()
                }
            }.getOrNull()
            if (ep == null) { error = "Keine Folge gefunden"; buffering = false; return }
            return load(ep.id, resume = true)
        }
        currentItem = item
        if (item != null) {
            title = (if (item.type == BaseItemKind.EPISODE) item.seriesName else item.name).orEmpty()
            subtitle = if (item.type == BaseItemKind.EPISODE) {
                val s = item.parentIndexNumber; val e = item.indexNumber
                listOfNotNull(if (s != null && e != null) "S$s:E$e" else null, item.name).joinToString(" · ")
            } else item.productionYear?.toString()
        }
        val start = at ?: if (resume) (item?.userData?.playbackPositionTicks ?: 0L).let { (it / 10_000L).milliseconds } else Duration.ZERO
        val result = resolver.resolveMediaSource(
            itemId = id,
            deviceProfile = profile,
            startTime = start,
            audioStreamIndex = audioIndex,
            subtitleStreamIndex = subtitleIndex,
            enableDirectPlay = if (noDirect) false else null,
            enableDirectStream = if (noDirect) false else null,
        )
        val src = result.getOrElse {
            error = when (it) {
                is PlayerException.NetworkFailure -> "Server nicht erreichbar"
                else -> "Dieser Titel lässt sich nicht abspielen"
            }
            buffering = false
            return
        }
        src.startTime = start
        source = src
        startReported = false
        player.setMediaItem(mediaItem(src))
        player.prepare()
        if (start > Duration.ZERO) player.seekTo(start.inWholeMilliseconds)
        player.playWhenReady = true
        Timber.d("Wiedergabe %s über %s", id, src.playMethod)
        findNext(item)
    }

    private fun mediaItem(src: RemoteJellyfinMediaSource): MediaItem {
        val info = src.sourceInfo
        val (url, mime) = when (src.playMethod) {
            PlayMethod.DIRECT_PLAY -> if (info.protocol == MediaProtocol.HTTP) {
                requireNotNull(info.path) to MimeTypes.APPLICATION_M3U8
            } else {
                api.videosApi.getVideoStreamUrl(itemId = src.itemId, static = true, playSessionId = src.playSessionId, mediaSourceId = src.id, deviceId = api.deviceInfo.id) to null
            }
            PlayMethod.DIRECT_STREAM -> api.videosApi.getVideoStreamByContainerUrl(
                itemId = src.itemId, container = requireNotNull(info.container), playSessionId = src.playSessionId, mediaSourceId = src.id, deviceId = api.deviceInfo.id,
            ) to null
            PlayMethod.TRANSCODE -> api.createUrl(requireNotNull(info.transcodingUrl)) to MimeTypes.APPLICATION_M3U8
        }
        val subs = src.externalSubtitleStreams.map { st ->
            MediaItem.SubtitleConfiguration.Builder(api.createUrl(st.deliveryUrl).toUri())
                .setId("${at.romeserver.nativ.player.source.ExternalSubtitleStream.ID_PREFIX}${st.index}")
                .setLabel(st.displayTitle)
                .setMimeType(st.mimeType)
                .setLanguage(st.language)
                .build()
        }
        return MediaItem.Builder().setMediaId(src.itemId.toString()).setUri(url).setMimeType(mime).setSubtitleConfigurations(subs).build()
    }

    /** Folge: die nächste der Serie suchen (für „Nächste Folge“) */
    private suspend fun findNext(item: BaseItemDto?) {
        next = null
        val sid = item?.seriesId ?: return
        if (item.type != BaseItemKind.EPISODE) return
        val list = runCatching {
            withContext(Dispatchers.IO) {
                api.tvShowsApi.getEpisodes(GetEpisodesRequest(seriesId = sid, userId = userId, startItemId = item.id, limit = 2)).content.items.orEmpty()
            }
        }.getOrDefault(emptyList())
        val n = list.getOrNull(1) ?: return
        val s = n.parentIndexNumber; val e = n.indexNumber
        next = NextUp(
            id = n.id.toString(),
            title = n.name.orEmpty(),
            label = if (s != null && e != null) "S$s:E$e" else "Nächste Folge",
            imageUrl = n.imageTags?.get(ImageType.PRIMARY)?.let { tag ->
                api.imageApi.getItemImageUrl(itemId = n.id, imageType = ImageType.PRIMARY, tag = tag, maxWidth = 480)
            },
        )
    }

    fun playNext() {
        val n = next ?: return
        scope.launch {
            reportStopped()
            load(UUID.fromString(n.id), resume = false)
        }
    }

    fun changeSpeed(v: Float) {
        speed = v
        player.playbackParameters = PlaybackParameters(v)
    }

    fun selectAudio(index: Int) { scope.launch { tracks.selectAudioTrack(index); tracksVersion++ } }
    fun selectSubtitle(index: Int) { scope.launch { tracks.selectSubtitleTrack(index); tracksVersion++ } }

    // Umwandlung/externe Spur: mit der neuen Spur an derselben Stelle neu starten
    override suspend fun restartWithAudio(stream: MediaStream): Boolean = restart(audio = stream.index, sub = source?.selectedSubtitleStreamIndex)
    override suspend fun restartWithSubtitle(stream: MediaStream?): Boolean = restart(audio = source?.selectedAudioStreamIndex, sub = stream?.index ?: -1)

    private suspend fun restart(audio: Int?, sub: Int?, noDirect: Boolean = false): Boolean {
        val src = source ?: return false
        val pos = player.currentPosition.milliseconds
        reportStopped()
        load(src.itemId, resume = false, at = pos, audioIndex = audio, subtitleIndex = sub, noDirect = noDirect)
        return true
    }

    // ---- Player-Ereignisse ----

    override fun onIsPlayingChanged(playing: Boolean) {
        isPlaying = playing
        scope.launch { reportProgress() }
    }

    override fun onPlaybackStateChanged(state: Int) {
        buffering = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
        when (state) {
            Player.STATE_READY -> if (!startReported) {
                startReported = true
                tracks.selectInitialTracks()
                tracksVersion++
                scope.launch { reportStart() }
                startProgressLoop()
            }
            Player.STATE_ENDED -> {
                ended = true
                scope.launch { reportStopped(finished = true) }
            }
        }
    }

    override fun onTracksChanged(t: Tracks) { tracksVersion++ }

    override fun onPlayerError(e: PlaybackException) {
        Timber.w(e, "Wiedergabefehler")
        val src = source
        // Direktwiedergabe scheitert (Format doch nicht abspielbar): einmal mit Umwandlung durch den Server versuchen
        if (src != null && src.playMethod != PlayMethod.TRANSCODE && !triedTranscode) {
            triedTranscode = true
            scope.launch { restart(src.selectedAudioStreamIndex, src.selectedSubtitleStreamIndex, noDirect = true) }
            return
        }
        error = "Wiedergabe fehlgeschlagen (${e.errorCodeName})"
        buffering = false
    }

    // ---- Meldungen an den Server ----

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                delay(10_000)
                reportProgress()
            }
        }
    }

    private suspend fun reportStart() {
        val src = source ?: return
        runCatching {
            withContext(Dispatchers.IO) {
                api.playStateApi.reportPlaybackStart(
                    PlaybackStartInfo(
                        itemId = src.itemId, playMethod = src.playMethod, playSessionId = src.playSessionId, liveStreamId = src.liveStreamId,
                        audioStreamIndex = src.selectedAudioStream?.index, subtitleStreamIndex = src.selectedSubtitleStream?.index,
                        isPaused = !player.isPlaying, isMuted = false, canSeek = true, positionTicks = src.startTime.inWholeTicks,
                        repeatMode = RepeatMode.REPEAT_NONE, playbackOrder = PlaybackOrder.DEFAULT,
                    ),
                )
            }
        }
    }

    private suspend fun reportProgress() {
        val src = source ?: return
        if (!startReported) return
        val pos = withContext(Dispatchers.Main) { player.currentPosition }
        val paused = withContext(Dispatchers.Main) { !player.isPlaying }
        runCatching {
            withContext(Dispatchers.IO) {
                api.playStateApi.reportPlaybackProgress(
                    PlaybackProgressInfo(
                        itemId = src.itemId, playMethod = src.playMethod, playSessionId = src.playSessionId, liveStreamId = src.liveStreamId,
                        audioStreamIndex = src.selectedAudioStream?.index, subtitleStreamIndex = src.selectedSubtitleStream?.index,
                        isPaused = paused, isMuted = false, canSeek = true, positionTicks = pos.milliseconds.inWholeTicks,
                        repeatMode = RepeatMode.REPEAT_NONE, playbackOrder = PlaybackOrder.DEFAULT,
                    ),
                )
            }
        }
    }

    private suspend fun reportStopped(finished: Boolean = false) {
        val src = source ?: return
        if (!startReported) return
        startReported = false
        progressJob?.cancel()
        val pos = withContext(Dispatchers.Main) { player.currentPosition }
        val dur = withContext(Dispatchers.Main) { player.duration }
        runCatching {
            withContext(Dispatchers.IO) {
                api.playStateApi.reportPlaybackStopped(
                    PlaybackStopInfo(itemId = src.itemId, positionTicks = pos.milliseconds.inWholeTicks, playSessionId = src.playSessionId, liveStreamId = src.liveStreamId, failed = false),
                )
                // fast ganz gesehen → als gesehen markieren (wie die bisherige App)
                if (finished || (dur > 0 && pos > dur * 0.92)) api.playStateApi.markPlayedItem(itemId = src.itemId, userId = userId)
            }
        }
    }

    /** Player-Seite geht zu: dem Server das Ende melden (läuft im App-Bereich weiter), alles freigeben */
    fun release() {
        player.pause()
        val src = source
        val reported = startReported
        val pos = player.currentPosition
        val dur = player.duration
        progressJob?.cancel()
        graph.scope.launch {
            if (src != null && reported) runCatching {
                api.playStateApi.reportPlaybackStopped(
                    PlaybackStopInfo(itemId = src.itemId, positionTicks = pos.milliseconds.inWholeTicks, playSessionId = src.playSessionId, liveStreamId = src.liveStreamId, failed = false),
                )
                if (dur > 0 && pos > dur * 0.92) api.playStateApi.markPlayedItem(itemId = src.itemId, userId = userId)
            }
        }
        mediaSession.release()
        player.removeListener(this)
        player.release()
    }

    fun pauseForBackground() {
        player.pause()
        scope.launch { reportProgress() }
    }

    companion object {
        const val SEEK_MS = 10_000L
    }
}
