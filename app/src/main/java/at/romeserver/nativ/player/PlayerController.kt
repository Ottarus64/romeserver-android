package at.romeserver.nativ.player

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.BuildConfig
import at.romeserver.nativ.data.Session
import at.romeserver.nativ.player.deviceprofile.DeviceProfileBuilder
import at.romeserver.nativ.player.source.PlaybackDetails
import at.romeserver.nativ.player.source.ExternalSubtitleStream
import at.romeserver.nativ.player.source.JellyfinMediaSource
import at.romeserver.nativ.player.source.MediaSourceResolver
import at.romeserver.nativ.player.source.RemoteJellyfinMediaSource
import coil3.SingletonImageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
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
import androidx.media3.exoplayer.DefaultRenderersFactory
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.mediaSegmentsApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.trickplayApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.subtitleApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.api.client.util.AuthorizationHeaderBuilder
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.MediaProtocol
import org.jellyfin.sdk.model.api.MediaSegmentType
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import org.jellyfin.sdk.model.api.TrickplayInfoDto
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import org.jellyfin.sdk.model.extensions.inWholeTicks
import timber.log.Timber

/** Folge in der Liste des Players (und für weiter/zurück) */
data class EpisodeEntry(
    val id: String,
    val seasonId: String?,
    val seasonName: String?,
    val number: String,
    val title: String,
    val imageUrl: String?,
    val runtime: String?,
    val progress: Float?,
    val played: Boolean,
    val rating: Float? = null,
    val overview: String? = null,
)

/** Abschnitt zum Überspringen (Intro, Rückblick, Vorschau, Werbung, Abspann) */
data class Segment(val type: MediaSegmentType, val startMs: Long, val endMs: Long) {
    val label: String get() = when (type) {
        MediaSegmentType.INTRO -> "Intro überspringen"
        MediaSegmentType.RECAP -> "Rückblick überspringen"
        MediaSegmentType.PREVIEW -> "Vorschau überspringen"
        MediaSegmentType.COMMERCIAL -> "Werbung überspringen"
        MediaSegmentType.OUTRO -> "Abspann überspringen"
        else -> "Überspringen"
    }
}

data class Chapter(val name: String, val startMs: Long)

/** bitrate: 0 = Automatisch, -1 = Original, sonst Höchstrate in bit/s */
data class Quality(val label: String, val bitrate: Int)

/**
 * Der Player: ExoPlayer mit Jellyfins Medienquellen (Direktwiedergabe, wenn das Handy das Format kann, sonst Umwandlung als HLS),
 * Spuren wie die bisherige App (TrackSelectionHelper) samt gemerkter Sprache je Serie, Meldungen an den Server, Folgenliste mit
 * weiter/zurück, Abschnitte zum Überspringen, Vorschaubilder beim Spulen (Trickplay), Kapitel und Qualitätswahl.
 */
/**
 * Eine gemeinsame Verbindung für alle Wiedergaben: Verbindungen zum Server bleiben offen (keine neue Verschlüsselung je Folge,
 * schnellerer Start beim Weiterschalten); großzügige Wartezeit beim Lesen, weil der Server beim Umwandeln erst anlaufen muss.
 */
private var httpClient: OkHttpClient? = null

private fun http(graph: AppGraph): OkHttpClient = httpClient ?: graph.conn.http()
        // Heimnetz ↔ Tailscale: das Video kommt nach einem Wechsel über den neuen Weg (gemeinsamer Pool, Umbiegen)
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(40, java.util.concurrent.TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build().also { httpClient = it }

class PlayerController(
    private val context: Context,
    private val graph: AppGraph,
    private val session: Session,
    itemId: String,
    private val scope: CoroutineScope,
    fromStart: Boolean = false,
    /** auf der Folgenseite gewählte Spuren (Index im Medium; Untertitel -1 = aus) */
    startAudio: Int? = null,
    startSub: Int? = null,
    /** Zufallsmodus (über den Zufallsknopf gestartet): 0 aus, 1 alle Folgen, 2 nur ungesehene – dann ist auch „Nächste Folge“ zufällig */
    val shuffle: Int = 0,
) : TrackHost, Player.Listener {
    private val api: ApiClient = graph.repo.client(session)
    private val userId = UUID.fromString(session.userId)
    private val resolver = MediaSourceResolver(api)
    // einmal je App-Start im Hintergrund ermittelt (PlayWarm) – nicht bei jedem Start erneut alle Decoder abfragen
    private val profile get() = warmer.profile

    val trackSelector = DefaultTrackSelector(context)
    private val tracks = TrackSelectionHelper(this, trackSelector)

    private fun authHeader(): String = AuthorizationHeaderBuilder.buildHeader(
        clientName = api.clientInfo.name,
        clientVersion = api.clientInfo.version,
        deviceId = api.deviceInfo.id,
        deviceName = api.deviceInfo.name,
        accessToken = api.accessToken,
    )

    // Anfragen an den eigenen Server bekommen die Anmeldung als Kopfzeile (nicht in der Adresse)
    private val dataSource = ResolvingDataSource.Factory(
        DefaultDataSource.Factory(context, OkHttpDataSource.Factory(http(graph)).setUserAgent("Romeserver/${BuildConfig.VERSION_NAME}")),
    ) { spec ->
        if (spec.uri.authority == api.baseUrl?.toUri()?.authority) spec.withRequestHeaders(mapOf("Authorization" to authHeader())) else spec
    }

    /*
     * Decoder: Bildspur über MediaCodec (Dolby Vision Profil 7 als HEVC/HDR10, sonst schwarzes Bild), Ton zusätzlich über
     * Jellyfins FFmpeg-Decoder – DTS, TrueHD, AC-3/E-AC-3 laufen so auch auf Handys ohne eigenen Decoder direkt, statt
     * stumm zu bleiben oder umgewandelt werden zu müssen. Scheitert ein Decoder schon beim Start, nimmt ExoPlayer den nächsten.
     */
    // „HDR hell darstellen“ gilt ab der nächsten Einrichtung des Decoders (also ab dem nächsten Titel)
    /**
     * HDR bleibt HDR, wenn der Bildschirm es kann (wie bei Jellyfin, Plex, VLC). Nur auf Bildschirmen ohne HDR rechnet der
     * Decoder auf SDR um – sonst wirkte das Bild dort blass. [hdrToSdr] = gerade wird umgerechnet.
     */
    var hdrToSdr by mutableStateOf(false)
        private set
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    /**
     * Manche Decoder scheitern schon beim Einrichten, wenn man sie um die Umrechnung bittet (ERROR_CODE_DECODER_INIT_FAILED –
     * dann ging gar kein HDR/Dolby Vision mehr). Dann ohne Bitte erneut, und das Gerät merkt es sich: beim nächsten Mal gleich
     * ohne (das Bild hellt dann das System auf, Android 15+: setDesiredHdrHeadroom).
     */
    @Volatile private var sdrOff = graph.prefs.getBoolean(NO_SDR, false)
    private var triedNoSdr = false
    /**
     * Ruckelt es, während der Decoder HDR auf SDR umrechnet (schwächere Handys schaffen das bei 4K nicht flüssig), wird die
     * Umrechnung fürs Gerät abgeschaltet und an derselben Stelle neu gestartet – das Bild bleibt dann HDR, läuft aber flüssig.
     * Maß: mehr als 45 verworfene Bilder innerhalb von 15 s (ein kurzer Hänger beim Spulen zählt so nicht).
     */
    private var dropWindow = 0L
    private var dropCount = 0
    private val lagWatch = object : androidx.media3.exoplayer.analytics.AnalyticsListener {
        override fun onDroppedVideoFrames(eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            if (!hdrToSdr || sdrOff || !player.isPlaying) return
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - dropWindow > 15_000) { dropWindow = now; dropCount = 0 }
            dropCount += droppedFrames
            if (dropCount < 45) return
            Timber.w("HDR→SDR ruckelt (%d Bilder verworfen) – Umrechnung für dieses Gerät aus", dropCount)
            sdrOff = true
            graph.prefs.edit().putBoolean(NO_SDR, true).apply()
            val src = source ?: return
            scope.launch { restart(src.selectedAudioStreamIndex, src.selectedSubtitleStreamIndex) }
        }
    }

    private val hdrPanel = DolbyVision.displaySupportsHdr(context)
    /** auf Android ist das Vorbereiten der ganze PlayWarm (Geräteprofil, Abspiel-Infos) */
    private val warmer get() = graph.playWarm as PlayWarm

    private val renderers = DolbyVision.RenderersFactory(context, { !sdrOff && !hdrPanel }) { v ->
        mainHandler.post {
            if (v != hdrToSdr || hdrInput) Timber.i("HDR-Status: %s", runCatching { hdrToSdr = v; hdrLine() }.getOrNull())
            hdrToSdr = v
        }
    }
        .setEnableDecoderFallback(true)
        .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

    val player: ExoPlayer = ExoPlayer.Builder(context, renderers)
        .setTrackSelector(trackSelector)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource, SeekableMkvFactory()))
        // Puffer: nach 1 s Vorrat loslegen (schneller Start, auch über Tailscale), nach einem Hänger aber 4 s sammeln,
        // damit es nicht gleich wieder stockt; bis 2 min vorladen
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(30_000, 120_000, 1_000, 4_000).build())
        .setSeekBackIncrementMs(SEEK_MS)
        .setSeekForwardIncrementMs(SEEK_MS)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .build()
        // EventLogger: Decoder, Formate, Fehler ins Protokoll (Fehlerbericht)
        .also { it.addListener(this); it.addAnalyticsListener(androidx.media3.exoplayer.util.EventLogger()); it.addAnalyticsListener(lagWatch) }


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
    var videoAspect by mutableStateOf(16f / 9f)
        private set

    var episodes by mutableStateOf<List<EpisodeEntry>>(emptyList())
        private set
    var currentId by mutableStateOf(itemId)
        private set
    var segments by mutableStateOf<List<Segment>>(emptyList())
        private set

    /**
     * Die laufende Folge spielt wirklich (nach einem Wechsel erst, wenn das neue Bild läuft). Vorher passen Stelle und
     * Abschnitte noch zur alten Folge – daraus entstand am Anfang von Folge 2 die Karte „Nächste Folge: 3“.
     */
    var settled by mutableStateOf(false)
        private set
    var chapters by mutableStateOf<List<Chapter>>(emptyList())
        private set
    var trick by mutableStateOf<TrickplayInfoDto?>(null)
        private set
    /** Qualitätswahl: 0 = Automatisch (zu Hause Original, unterwegs passend zur Leitung), -1 = Original, sonst Höchstrate */
    var quality by mutableStateOf(0)
    /** tatsächlich geltende Grenze dieser Wiedergabe (null = keine) */
    var maxBitrate by mutableStateOf<Int?>(null)
        private set

    // Qualität je nach Weg: zu Hause die Wahl „Zuhause“, über Tailscale die Wahl „Unterwegs“ (Einstellungen → Qualität)
    private fun away() = (graph.conn.state.value as? at.romeserver.nativ.data.Connection.State.Online)?.kind == at.romeserver.nativ.data.Connection.Kind.TAILSCALE

    private suspend fun cap(): Int? {
        val (q, c) = warmer.cap()
        quality = q
        return c
    }

    // ---- Kinomodus (Romeserver-Intro): vor einem Film laufen erst die Intros des Plugins „Local Intros“ ----
    /** gerade läuft ein Intro (Steuerung zeigt nur „Intro überspringen“) */
    var intro by mutableStateOf(false)
        private set
    private val introQueue = ArrayDeque<UUID>()
    private var introMain: UUID? = null
    private var introMainResume = false
    private var introsChecked = false

    /** Übergang Intro → Intro/Film: ohne Ladekreis (solange die Steuerung zu ist) – bis das Bild wieder läuft */
    var quiet by mutableStateOf(false)
        private set

    /** nächstes Intro oder – wenn keins mehr – der Film */
    private suspend fun nextIntroOrMain() {
        quiet = true
        val n = introQueue.removeFirstOrNull()
        if (n != null) { intro = true; load(n, resume = false, asIntro = true); return }
        intro = false
        introMain?.let { load(it, resume = introMainResume) }
    }

    /** „Intro überspringen“: gleich zum Film */
    fun skipIntros() {
        introQueue.clear()
        scope.launch { nextIntroOrMain() }
    }

    val currentIndex: Int get() = episodes.indexOfFirst { it.id == currentId }
    val next: EpisodeEntry? get() = if (shuffle > 0) shuffleNext() else currentIndex.takeIf { it >= 0 }?.let { episodes.getOrNull(it + 1) }
    val previous: EpisodeEntry? get() =
        if (shuffle > 0) shuffleBack.lastOrNull()?.let { id -> episodes.firstOrNull { it.id == id } }
        else currentIndex.takeIf { it > 0 }?.let { episodes.getOrNull(it - 1) }

    // Zufall: die nächste Folge wird je Folge einmal gezogen (die Vorschau „Nächste Folge“ und der Knopf zeigen dieselbe);
    // schon in dieser Runde Gesehenes kommt nicht noch einmal, Specials bleiben draußen
    private val shuffleBack = mutableStateListOf<String>()
    private var shuffleMemo: Pair<String, EpisodeEntry?>? = null
    private var rolls by mutableIntStateOf(0)
    /** „Andere Folge“: neu würfeln, aber nicht dieselbe noch einmal */
    fun reroll() {
        val old = next?.id
        val base = episodes.filter { it.id != currentId && it.id != old && it.number != "Special" && (shuffle == 1 || !it.played) }
        val pick = base.filter { it.id !in shuffleBack }.ifEmpty { base }.randomOrNull() ?: return
        shuffleMemo = currentId to pick
        rolls++
    }
    private fun shuffleNext(): EpisodeEntry? {
        if (episodes.isEmpty() || rolls < 0) return null
        shuffleMemo?.let { (k, v) -> if (k == currentId) return v }
        val base = episodes.filter { it.id != currentId && it.number != "Special" && (shuffle == 1 || !it.played) }
        val pick = base.filter { it.id !in shuffleBack }.ifEmpty { base }.randomOrNull()
        shuffleMemo = currentId to pick
        return pick
    }

    /** Vorschläge nach einem Film oder der letzten Folge: ähnliche Titel der Bibliothek, Ungesehenes zuerst */
    suspend fun ideas(key: String) = graph.repo.similar(session, key).filter { it.id != currentId && it.imageUrl != null }.sortedBy { it.played }

    private var currentItem: BaseItemDto? = null

    /**
     * Für die Farbe des Players: Schlüssel wie auf der Detailseite (bei Folgen die Serie) und deren Bilder – so passt die
     * Farbe auch, wenn man direkt von der Startseite in eine Folge springt, und bleibt bei der nächsten Folge dieselbe.
     */
    data class MoodArt(val key: String, val backdrop: String?, val poster: String?)
    var moodArt by mutableStateOf<MoodArt?>(null)
        private set

    private fun artOf(i: BaseItemDto): MoodArt {
        val ep = i.type == BaseItemKind.EPISODE
        val key = (if (ep) i.seriesId else null) ?: i.id
        val bdId = if (ep) i.parentBackdropItemId ?: i.seriesId else i.id
        val bdTag = if (ep) i.parentBackdropImageTags?.firstOrNull() else i.backdropImageTags?.firstOrNull()
        val poTag = if (ep) i.seriesPrimaryImageTag else i.imageTags?.get(ImageType.PRIMARY)
        fun url(id: UUID?, t: ImageType, tag: String?) = if (id != null && tag != null) runCatching { api.imageApi.getItemImageUrl(itemId = id, imageType = t, tag = tag, maxWidth = 300) }.getOrNull() else null
        return MoodArt(key.toString(), url(bdId, ImageType.BACKDROP, bdTag), url(if (ep) i.seriesId else i.id, ImageType.PRIMARY, poTag))
    }
    /** Länge laut Server – für die Zeitleiste, solange der Player sie noch nicht kennt (sonst stünde sie erst bei 0) */
    var knownDurationMs by mutableStateOf(0L)
        private set
    private var progressJob: Job? = null
    private var triedTranscode = false
    private var triedReconnect = false
    // Unterwegs: stockt es trotz Grenze immer wieder, wird die Grenze gesenkt (Zeitpunkte der letzten Nachlade-Pausen)
    private val stalls = ArrayDeque<Long>()
    private var lowered = 0
    private var startReported = false
    // Spurwahl (gemerkte Sprache) gleich, wenn die Spuren bekannt sind – nicht erst bei „bereit“: sonst lädt der Player
    // den Anfang mit der falschen Spur und muss danach noch einmal neu puffern
    private var initialTracksDone = false
    private var trickSourceId: UUID? = null
    private val tiles = LruCache<Int, ImageBitmap>(12)

    override val mediaSourceOrNull: JellyfinMediaSource? get() = source
    override val playerOrNull: Player get() = player

    // ---- Springen ----
    // Während eines Sprungs zeigt die Zeitleiste das Ziel, bis der Player dort wirklich spielt. Vorher sprang sie nach dem
    // Loslassen kurz an die alte Stelle zurück (die Anzeige liest die Zeit nur alle 200 ms) und dann wieder nach vorne.
    private var seekTarget: Long? = null
    private var seekAt = 0L

    fun seek(ms: Long) {
        val d = player.duration
        val t = if (d > 0) ms.coerceIn(0L, d) else ms.coerceAtLeast(0L)
        seekTarget = t
        seekAt = android.os.SystemClock.uptimeMillis()
        player.seekTo(t)
    }

    /** ±10 s: mehrmals schnell hintereinander zählt vom letzten Ziel aus, nicht von der noch alten Stelle */
    fun seekBy(delta: Long) = seek((seekTarget ?: player.currentPosition) + delta)

    fun shownPosition(): Long {
        val p = player.currentPosition
        val t = seekTarget ?: return p
        val settled = player.playbackState == Player.STATE_READY && kotlin.math.abs(p - t) < 1_500
        if (settled || android.os.SystemClock.uptimeMillis() - seekAt > 4_000) { seekTarget = null; return p }
        return t
    }

    init {
        scope.launch { load(UUID.fromString(itemId), resume = !fromStart, audioIndex = startAudio, subtitleIndex = startSub, learn = startAudio != null || startSub != null) }
    }

    /** Eintrag laden und abspielen. resume: an der gemerkten Stelle weiter */
    private suspend fun load(
        id: UUID,
        resume: Boolean,
        at: Duration? = null,
        audioIndex: Int? = null,
        subtitleIndex: Int? = null,
        noDirect: Boolean = false,
        learn: Boolean = false,
        asIntro: Boolean = false,
    ): Unit = coroutineScope {
        error = null
        ended = false
        buffering = true
        // auf dem Gerät geladen → von dort (schneller, kein Netz nötig, spart Daten)
        if (!asIntro) graph.offline.playable(id.toString())?.let { e -> return@coroutineScope loadLocal(e, resume, at, audioIndex, subtitleIndex) }
        local = null
        maxBitrate = cap()
        // Auf der Detailseite schon vorbereitet? Dann liegen Eintrag, Abspiel-Infos und Intros bereit (nur beim ersten
        // Start ohne eigene Spurwahl – sonst passt die Anfrage nicht)
        // (ließ sich dort nichts finden – z. B. Serie ohne Folgen –, wie gewohnt selbst nachfragen)
        val warm = (if (!asIntro && at == null && audioIndex == null && subtitleIndex == null && !noDirect) warmer.take(id.toString(), maxBitrate) else null)
            ?.takeIf { it.target.await() != null }
        if (warm != null) {
            val t = warm.target.await()
            Timber.d("Start aus Vorbereitung: %s → %s", id, t)
            // Serie: gleich die vorbereitete Folge (statt erst nachzufragen)
            if (t != null && t != id) { warmer.adopt(t.toString(), warm); return@coroutineScope load(t, resume = true) }
        }
        // Eintrag und Abspiel-Infos gleichzeitig holen (spart beim Start eine ganze Runde zum Server); bei einer Serie
        // wird die vorab gestellte Anfrage einfach verworfen
        val itemD = warm?.item ?: async { runCatching { withContext(Dispatchers.IO) { api.userLibraryApi.getItem(itemId = id, userId = userId).content } }.getOrNull() }
        // Intros gleich mit anfragen (statt erst nach dem Eintrag); gebraucht werden sie nur von Anfang an
        val introsD = warm?.intros ?: if (!asIntro && !introsChecked && graph.play.value.intro) async {
            runCatching { withContext(Dispatchers.IO) { api.userLibraryApi.getIntros(itemId = id, userId = userId).content.items.orEmpty() } }
                .onFailure { Timber.w(it, "Intros nicht abrufbar") }.getOrDefault(emptyList())
        } else null
        val early = warm?.src ?: async {
            resolver.resolveMediaSource(
                itemId = id, deviceProfile = profile, maxStreamingBitrate = maxBitrate, startTime = at ?: Duration.ZERO,
                audioStreamIndex = audioIndex, subtitleStreamIndex = subtitleIndex,
                enableDirectPlay = if (noDirect) false else null, enableDirectStream = if (noDirect) false else null,
                itemHint = itemD,
            )
        }
        val item = itemD.await()
        // Serie: die nächste Folge, sonst die erste („Neu starten“: immer die erste)
        if (item?.type == BaseItemKind.SERIES) {
            val sid = item.id
            val ep = runCatching {
                withContext(Dispatchers.IO) {
                    (if (resume) api.tvShowsApi.getNextUp(GetNextUpRequest(userId = userId, seriesId = sid, limit = 1)).content.items.orEmpty().firstOrNull() else null)
                        ?: JellyfinRepo.firstEpisode(api.tvShowsApi.getEpisodes(GetEpisodesRequest(seriesId = sid, userId = userId, limit = 200)).content.items.orEmpty())
                }
            }.getOrNull()
            early.cancel(); introsD?.cancel()
            if (ep == null) { error = "Keine Folge gefunden"; buffering = false; return@coroutineScope }
            return@coroutineScope load(ep.id, resume = resume)
        }
        // Kinomodus: vor einem Film (von Anfang an) erst die Intros
        if (!asIntro && !introsChecked) {
            introsChecked = true
            val fromZero = at == null && (!resume || (item?.userData?.playbackPositionTicks ?: 0L) < 600_000_000L)
            // wie Jellyfin selbst (Kinomodus): vor Filmen und Folgen, wenn von Anfang an gespielt wird; welche Intros es
            // gibt, entscheidet das Plugin auf dem Server
            if ((item?.type == BaseItemKind.MOVIE || item?.type == BaseItemKind.EPISODE) && graph.play.value.introFor.allows(item.type == BaseItemKind.EPISODE) && fromZero) {
                val intros = introsD?.await().orEmpty()
                Timber.i("Kinomodus: %d Intros für %s", intros.size, id)
                if (intros.isNotEmpty()) {
                    early.cancel()
                    introQueue.clear(); introQueue.addAll(intros.map { it.id })
                    introMain = id
                    introMainResume = false
                    title = item.name.orEmpty()
                    subtitle = "Romeserver-Intro"
                    return@coroutineScope nextIntroOrMain()
                }
            }
        }
        if (introsD?.isCompleted == false) introsD.cancel()
        if (asIntro) {
            // Intro: nur abspielen – Titel, Kapitel, Abschnitte, Folgen bleiben die des Films; nichts an den Server melden
            val src = early.await().onFailure { Timber.w(it, "Intro %s nicht abspielbar", id) }.getOrNull() ?: run { return@coroutineScope nextIntroOrMain() }
            source = src
            startReported = false
            initialTracksDone = true
            player.setMediaItem(mediaItem(src))
            player.prepare()
            player.playWhenReady = true
            return@coroutineScope
        }
        currentItem = item
        currentId = id.toString()
        item?.let { moodArt = artOf(it) }
        if (item != null) {
            title = (if (item.type == BaseItemKind.EPISODE) item.seriesName else item.name).orEmpty()
            subtitle = if (item.type == BaseItemKind.EPISODE) {
                val s = item.parentIndexNumber; val e = item.indexNumber
                listOfNotNull(if (s != null && e != null) "S$s:E$e" else null, item.name).joinToString(" · ")
            } else item.productionYear?.toString()
            chapters = item.chapters.orEmpty().map { Chapter(it.name?.ifBlank { null } ?: "Kapitel", it.startPositionTicks / 10_000L) }
        }
        val start = at ?: if (resume) (item?.userData?.playbackPositionTicks ?: 0L).let { (it / 10_000L).milliseconds } else Duration.ZERO
        // Die Startzeit geht nur bei Umwandlung in die Anfrage ein; die vorab gestellte gilt, solange sie zur Stelle passt
        // (direkt abgespielt wird ohnehin gesprungen)
        val pre = early.await().getOrNull()?.takeIf { it.playMethod != PlayMethod.TRANSCODE || start == (at ?: Duration.ZERO) }
        var src = pre ?: resolver.resolveMediaSource(
            itemId = id,
            deviceProfile = profile,
            maxStreamingBitrate = maxBitrate,
            startTime = start,
            audioStreamIndex = audioIndex,
            subtitleStreamIndex = subtitleIndex,
            enableDirectPlay = if (noDirect) false else null,
            enableDirectStream = if (noDirect) false else null,
        ).getOrElse {
            error = if (it is PlayerException.NetworkFailure) "Server nicht erreichbar" else "Dieser Titel lässt sich nicht abspielen"
            buffering = false
            return@coroutineScope
        }
        // gemerkte Sprache der Serie (nur, wenn nicht gerade von Hand eine Spur gewählt wurde)
        if (audioIndex == null && subtitleIndex == null) src = conduct(src, id, start)
        // auf der Folgenseite gewählt → für die Serie merken (wie eine Wahl im Player)
        if (learn) graph.lang.learn(item, src.selectedAudioStream, src.selectedSubtitleStream)
        src.startTime = start
        source = src
        startReported = false
        initialTracksDone = false
        knownDurationMs = (item?.runTimeTicks ?: 0L) / 10_000L
        triedReconnect = false
        prepareTrickplay(item, src)
        // gleich an der richtigen Stelle öffnen (nicht erst vorne laden und dann springen)
        player.setMediaItem(mediaItem(src), start.inWholeMilliseconds)
        player.prepare()
        player.playWhenReady = true
        Timber.d("Wiedergabe %s über %s", id, src.playMethod)
        scope.launch { loadSegments(id) }
        scope.launch { loadEpisodes(item) }
        Unit
    }

    /** Datei auf dem Gerät, die gerade läuft (null = vom Server) */
    private var local: java.io.File? = null
    /** spielt vom Gerät (geladen) – dann gibt es keine Untertitelsuche am Server */
    val fromDevice: Boolean get() = local != null

    /**
     * Download abspielen: Eintrag und Spuren stehen in der Download-Datei, der Server wird nicht gebraucht. Die Stelle zum
     * Weiterschauen: was der Server weiß (kurz gefragt, falls erreichbar), sonst die offline gemerkte.
     */
    private suspend fun loadLocal(e: at.romeserver.nativ.data.OfflineEntry, resume: Boolean, at: Duration?, audio: Int?, sub: Int?) {
        val (saved, info) = graph.offline.meta(e) ?: run { error = "Download beschädigt – bitte neu laden"; buffering = false; return }
        val fresh = if (e.dirty) null else kotlinx.coroutines.withTimeoutOrNull(1_500) {
            runCatching { withContext(Dispatchers.IO) { api.userLibraryApi.getItem(itemId = saved.id, userId = userId).content } }.getOrNull()
        }
        val item = fresh ?: saved
        local = java.io.File(e.file)
        maxBitrate = null
        currentItem = item
        currentId = item.id.toString()
        moodArt = artOf(item)
        title = (if (item.type == BaseItemKind.EPISODE) item.seriesName else item.name).orEmpty()
        subtitle = if (item.type == BaseItemKind.EPISODE) {
            val sn = item.parentIndexNumber; val en = item.indexNumber
            listOfNotNull(if (sn != null && en != null) "S$sn:E$en" else null, item.name).joinToString(" · ")
        } else item.productionYear?.toString()
        chapters = item.chapters.orEmpty().map { Chapter(it.name?.ifBlank { null } ?: "Kapitel", it.startPositionTicks / 10_000L) }
        val serverPos = fresh?.userData?.playbackPositionTicks?.let { it / 10_000L }
        val start = at ?: if (resume) (serverPos ?: e.posMs).milliseconds else Duration.ZERO
        val src = RemoteJellyfinMediaSource(
            item.id, item, info.copy(supportsDirectPlay = true, supportsDirectStream = false, supportsTranscoding = false), "rs-offline",
            null, null, PlaybackDetails(start, audio, sub),
        )
        src.startTime = start
        source = src
        startReported = false
        initialTracksDone = false
        knownDurationMs = (item.runTimeTicks ?: 0L) / 10_000L
        triedReconnect = false
        player.setMediaItem(mediaItem(src), start.inWholeMilliseconds)
        player.prepare()
        player.playWhenReady = true
        Timber.i("Wiedergabe %s vom Gerät (%s)", item.id, e.quality)
        scope.launch { loadSegments(item.id) }
        scope.launch { loadEpisodes(item) }
    }

    /** gemerkte Sprache anwenden: direkt nur umschalten; wird umgewandelt/eingebrannt, den Server mit den Spuren neu fragen */
    private suspend fun conduct(src: RemoteJellyfinMediaSource, id: UUID, start: Duration): RemoteJellyfinMediaSource {
        val pick = graph.lang.pick(src.item?.seriesId?.toString(), src.mediaStreams) ?: return src
        val audio = pick.audio?.let { i -> src.mediaStreams.getOrNull(i) }
        val sub = pick.sub.takeIf { it >= 0 }?.let { i -> src.mediaStreams.getOrNull(i) }
        if ((audio == null || audio === src.selectedAudioStream) && sub === src.selectedSubtitleStream) return src
        val viaServer = src.playMethod == PlayMethod.TRANSCODE || audio?.isExternal == true ||
            sub?.deliveryMethod == SubtitleDeliveryMethod.ENCODE || src.selectedSubtitleStream?.deliveryMethod == SubtitleDeliveryMethod.ENCODE
        if (!viaServer) {
            if (audio != null) src.selectAudioStream(audio)
            src.selectSubtitleStream(sub)
            return src
        }
        return resolver.resolveMediaSource(
            itemId = id, mediaSourceId = src.id, deviceProfile = profile, maxStreamingBitrate = maxBitrate, startTime = start,
            audioStreamIndex = audio?.index ?: src.selectedAudioStreamIndex, subtitleStreamIndex = sub?.index ?: -1,
        ).getOrNull() ?: src
    }

    private fun mediaItem(src: RemoteJellyfinMediaSource): MediaItem {
        local?.let { f ->
            // vom Gerät: die Datei, Untertitel daneben als Dateien
            val subs = src.externalSubtitleStreams.map { st ->
                MediaItem.SubtitleConfiguration.Builder(android.net.Uri.fromFile(java.io.File(st.deliveryUrl)))
                    .setId("${ExternalSubtitleStream.ID_PREFIX}${st.index}").setLabel(st.displayTitle).setMimeType(st.mimeType).setLanguage(st.language).build()
            }
            return MediaItem.Builder().setMediaId(src.itemId.toString()).setUri(android.net.Uri.fromFile(f)).setSubtitleConfigurations(subs).build()
        }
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
                .setId("${ExternalSubtitleStream.ID_PREFIX}${st.index}")
                .setLabel(st.displayTitle)
                .setMimeType(st.mimeType)
                .setLanguage(st.language)
                .build()
        }
        return MediaItem.Builder().setMediaId(src.itemId.toString()).setUri(url).setMimeType(mime).setSubtitleConfigurations(subs).build()
    }

    // ---- Folgen ----

    /** alle Folgen der Serie (einmal je Serie) – für die Liste im Player und weiter/zurück über Staffelgrenzen */
    private suspend fun loadEpisodes(item: BaseItemDto?) {
        val sid = item?.seriesId
        if (item?.type != BaseItemKind.EPISODE || sid == null) { episodes = emptyList(); return }
        if (episodes.any { it.id == item.id.toString() }) return
        val list = runCatching {
            withContext(Dispatchers.IO) { api.tvShowsApi.getEpisodes(GetEpisodesRequest(seriesId = sid, userId = userId, fields = listOf(org.jellyfin.sdk.model.api.ItemFields.OVERVIEW))).content.items.orEmpty() }
        }.getOrDefault(emptyList())
        episodes = list.map { e ->
            val s = e.parentIndexNumber; val n = e.indexNumber
            EpisodeEntry(
                id = e.id.toString(),
                seasonId = e.seasonId?.toString(),
                seasonName = e.seasonName,
                number = when {
                    s == 0 -> "Special"
                    s != null && n != null -> "S$s:E$n"
                    n != null -> "Folge $n"
                    else -> ""
                },
                title = e.name.orEmpty(),
                imageUrl = e.imageTags?.get(ImageType.PRIMARY)?.let { tag -> api.imageApi.getItemImageUrl(itemId = e.id, imageType = ImageType.PRIMARY, tag = tag, maxWidth = 400) },
                runtime = e.runTimeTicks?.let { t -> (t / 600_000_000L).toInt().takeIf { it > 0 }?.let { at.romeserver.nativ.data.dauer(it) } },
                progress = e.userData?.playedPercentage?.let { (it / 100.0).toFloat() }?.takeIf { it > 0f },
                played = e.userData?.played == true,
                rating = e.communityRating?.takeIf { it > 0f },
                overview = e.overview?.replace(Regex("\\s+"), " ")?.trim()?.ifEmpty { null },
            )
        }
    }

    fun playEpisode(id: String, resume: Boolean = true) {
        // Abschnitte und „läuft“ sofort zurücksetzen – nicht erst, wenn die neue Folge geladen ist
        segments = emptyList()
        settled = false
        scope.launch {
            reportStopped()
            triedTranscode = false
            load(UUID.fromString(id), resume = resume)
        }
    }

    fun playNext() {
        val n = next ?: return
        if (shuffle > 0) shuffleBack += currentId
        playEpisode(n.id, resume = false)
    }
    fun playPrevious() {
        val p = previous ?: return
        if (shuffle > 0) { shuffleBack.removeAt(shuffleBack.lastIndex); shuffleMemo = p.id to episodes.firstOrNull { it.id == currentId } }
        playEpisode(p.id, resume = false)
    }

    // ---- Abschnitte, Vorschaubilder ----

    private suspend fun loadSegments(id: UUID) {
        segments = runCatching {
            withContext(Dispatchers.IO) {
                api.mediaSegmentsApi.getItemSegments(
                    itemId = id,
                    includeSegmentTypes = listOf(MediaSegmentType.INTRO, MediaSegmentType.OUTRO, MediaSegmentType.RECAP, MediaSegmentType.PREVIEW, MediaSegmentType.COMMERCIAL),
                ).content.items.orEmpty()
            }
        }.getOrDefault(emptyList()).map { Segment(it.type, it.startTicks / 10_000L, it.endTicks / 10_000L) }.filter { it.endMs - it.startMs >= 3_000 }
    }

    private fun prepareTrickplay(item: BaseItemDto?, src: RemoteJellyfinMediaSource) {
        tiles.evictAll()
        val norm = src.id.replace("-", "").lowercase()
        trick = item?.trickplay?.entries?.firstOrNull { it.key.replace("-", "").lowercase() == norm }?.value
            ?.values?.minByOrNull { kotlin.math.abs(it.width - 320) }
        trickSourceId = runCatching {
            UUID.fromString(if (norm.length == 32) "${norm.substring(0, 8)}-${norm.substring(8, 12)}-${norm.substring(12, 16)}-${norm.substring(16, 20)}-${norm.substring(20)}" else src.id)
        }.getOrNull()
    }

    /** Kachel mit Vorschaubildern laden (zwischengespeichert); null, wenn es keine gibt */
    suspend fun tile(index: Int): ImageBitmap? {
        tiles.get(index)?.let { return it }
        val info = trick ?: return null
        val sid = trickSourceId ?: return null
        val url = api.trickplayApi.getTrickplayTileImageUrl(itemId = UUID.fromString(currentId), width = info.width, index = index, mediaSourceId = sid)
        val req = ImageRequest.Builder(context).data(url)
            .httpHeaders(NetworkHeaders.Builder().set("Authorization", authHeader()).build())
            .size(Size.ORIGINAL).allowHardware(false).build()
        val bmp = runCatching { SingletonImageLoader.get(context).execute(req).image?.toBitmap()?.asImageBitmap() }.getOrNull() ?: return null
        tiles.put(index, bmp)
        return bmp
    }

    // ---- Auswahl ----

    fun changeSpeed(v: Float) {
        speed = v
        player.playbackParameters = PlaybackParameters(v)
    }

    fun selectAudio(index: Int) {
        scope.launch {
            val chosen = source?.mediaStreams?.getOrNull(index)
            tracks.selectAudioTrack(index)
            graph.lang.learn(currentItem, chosen, source?.selectedSubtitleStream)
            tracksVersion++
        }
    }

    fun selectSubtitle(index: Int) {
        scope.launch {
            val chosen = if (index >= 0) source?.mediaStreams?.getOrNull(index) else null
            tracks.selectSubtitleTrack(index)
            graph.lang.learn(currentItem, source?.selectedAudioStream, chosen)
            tracksVersion++
        }
    }

    /** ein gefundener Untertitel (OpenSubtitles o. Ä. über den Server) */
    data class SubHit(val id: String, val name: String, val meta: String, val exact: Boolean)

    /**
     * Untertitel im Netz suchen (Sprache dreistellig, z. B. „ger“/„eng“). Braucht beim Server das Recht „Untertitel
     * verwalten“ und einen Anbieter wie OpenSubtitles; sonst kommt eine verständliche Meldung statt einer leeren Liste.
     */
    suspend fun searchSubtitles(lang: String): Result<List<SubHit>> = runCatching {
        val id = source?.itemId ?: error("Kein Titel")
        withContext(Dispatchers.IO) { api.subtitleApi.searchRemoteSubtitles(id, lang).content }
            .sortedWith(compareByDescending<org.jellyfin.sdk.model.api.RemoteSubtitleInfo> { it.isHashMatch == true }.thenByDescending { it.downloadCount ?: 0 })
            // die besten acht genügen – mehr braucht man kaum, und die Karte bleibt klein
            .take(8)
            .map { r ->
                val meta = listOfNotNull(
                    r.providerName, r.format?.uppercase(), r.downloadCount?.takeIf { it > 0 }?.let { "%,d Downloads".format(java.util.Locale.GERMANY, it) },
                    if (r.hearingImpaired == true) "für Hörgeschädigte" else null, if (r.forced == true) "nur Fremdsprache" else null,
                    if (r.machineTranslated == true || r.aiTranslated == true) "maschinell übersetzt" else null,
                ).joinToString(" · ")
                SubHit(r.id.orEmpty(), r.name ?: "Untertitel", meta, r.isHashMatch == true)
            }
    }.recoverCatching { e ->
        val code = (e as? org.jellyfin.sdk.api.client.exception.InvalidStatusException)?.status
        throw IllegalStateException(when (code) { 401, 403 -> "Dein Konto darf keine Untertitel laden (Recht „Untertitel verwalten“ am Server)."; else -> "Suche fehlgeschlagen. Ist am Server ein Untertitel-Anbieter eingerichtet?" })
    }

    /**
     * Untertitel laden und gleich einschalten: der Server speichert ihn neben dem Film und liest den Titel neu ein
     * (dauert ein paar Sekunden) – so lange wird nachgesehen, dann an derselben Stelle mit dem neuen Untertitel weiter.
     */
    suspend fun downloadSubtitle(hit: SubHit): Result<Unit> = runCatching {
        val src = source ?: error("Kein Titel")
        val id = src.itemId
        val uid = UUID.fromString(graph.sessions.session.value?.userId ?: error("Nicht angemeldet"))
        suspend fun streams() = withContext(Dispatchers.IO) { api.userLibraryApi.getItem(itemId = id, userId = uid).content.mediaStreams.orEmpty() }
        val before = streams()
        withContext(Dispatchers.IO) { api.subtitleApi.downloadRemoteSubtitles(id, hit.id) }
        var now = before
        var fresh: Int? = null
        repeat(20) {
            if (fresh == null) { delay(1_000); now = streams(); fresh = now.newSubtitle(before)?.index }
        }
        val idx = fresh ?: error("Geladen, aber der Server hat ihn noch nicht eingelesen – gleich noch einmal ins Menü schauen.")
        // die laufende Tonspur ausdrücklich behalten – unter ihrer neuen Nummer (der neue Untertitel schiebt alle weiter)
        val playing = src.sourceInfo.mediaStreams.orEmpty().ifEmpty { before }
        restart(audio = src.selectedAudioStreamIndex?.let { playing.sameIn(it, now) }, sub = idx)
        Unit
    }

    /** Qualität: Höchst-Datenrate setzen (null = Original) und an derselben Stelle neu starten; wird gemerkt */
    fun changeQuality(q: Int) {
        quality = q
        // gilt für den Weg, über den gerade gespielt wird (zu Hause bzw. unterwegs) – wie in den Einstellungen
        graph.play.update { if (away()) it.copy(qAway = q) else it.copy(qHome = q) }
        scope.launch { restart(source?.selectedAudioStreamIndex, source?.selectedSubtitleStreamIndex) }
    }

    fun qualities(): List<Quality> {
        val v = source?.selectedVideoStream
        val w = v?.width ?: 1920
        val h = v?.height ?: 1080
        val maxW = if (h > 0 && w * 9 < h * 16) h * 16 / 9 else w
        val maxH = when {
            maxW >= 3800 -> 2160
            maxW >= 1900 -> 1080
            maxW >= 1260 -> 720
            maxW >= 620 -> 480
            else -> 360
        }
        val all = listOf(
            2160 to 80_000_000, 1080 to 40_000_000, 1080 to 20_000_000, 1080 to 10_000_000,
            720 to 8_000_000, 720 to 4_000_000, 480 to 3_000_000, 480 to 1_500_000, 360 to 720_000,
        )
        val auto = if (away()) graph.bandwidth.measured()?.let { "Automatisch · Leitung ~${it / 1_000_000} Mbit/s" } ?: "Automatisch" else "Automatisch (zu Hause = Original)"
        return listOf(Quality(auto, 0), Quality("Original", -1)) + all.filter { it.first <= maxH }.map { (hh, b) ->
            Quality("${if (hh == 2160) "4K" else "${hh}p"} · ${if (b >= 1_000_000) "${b / 1_000_000} Mbit/s" else "${b / 1000} kbit/s"}", b)
        }
    }

    /** Angaben zur laufenden Wiedergabe (Infofenster); Dateiname zuletzt */
    /** Video ist HDR (HDR10, HDR10+, HLG, Dolby Vision) – laut Server, unabhängig davon, was der Decoder daraus macht */
    val hdrInput: Boolean get() = source?.selectedVideoStream?.videoRangeType?.serialName?.let { it != "SDR" && it != "Unknown" } == true

    /** Dolby Vision (auch mit HDR10-Rückfall): läuft immer als HDR, nie umgerechnet */
    val dolbyVision: Boolean get() = source?.selectedVideoStream?.videoRangeType?.serialName?.startsWith("DOVI") == true

    /**
     * Was mit HDR gerade passiert – zum Prüfen in „Wiedergabe“ (ⓘ): als HDR ans Display (der Normalfall), auf einem
     * Bildschirm ohne HDR im Decoder auf SDR umgerechnet, oder gar nicht umgerechnet (dann wirkt das Bild blass).
     */
    fun hdrLine(): String? {
        val t = source?.selectedVideoStream?.videoRangeType?.serialName?.takeIf { it != "SDR" && it != "Unknown" } ?: return "Nein (SDR-Video)"
        val name = t.replace("DOVI", "Dolby Vision").replace("WithHDR10", " + HDR10").replace("WithSDR", "").replace("WithHLG", " + HLG")
        return when {
            hdrPanel -> "$name → als HDR ans Display ✓"
            hdrToSdr -> "$name → Display ohne HDR: auf SDR umgerechnet ✓"
            else -> "$name → nicht umgerechnet (Farben evtl. blass)"
        }
    }

    fun info(): List<Pair<String, String>> {
        val src = source ?: return emptyList()
        val v = src.selectedVideoStream
        val a = src.selectedAudioStream
        val fmt = player.videoFormat
        return buildList {
            add("Wiedergabe" to when (src.playMethod) {
                PlayMethod.DIRECT_PLAY -> "Direkt"
                PlayMethod.DIRECT_STREAM -> "Direkt (neu verpackt)"
                PlayMethod.TRANSCODE -> "Umgewandelt vom Server"
            })
            src.sourceInfo.container?.let { add("Format" to it.uppercase()) }
            v?.let { s ->
                add("Video" to listOfNotNull(s.codec?.uppercase(), if (s.width != null && s.height != null) "${s.width}×${s.height}" else null,
                    s.videoRangeType?.serialName?.takeIf { it != "SDR" && it != "Unknown" }, s.realFrameRate?.let { "%.3g fps".format(it) }).joinToString(" · "))
            }
            if (src.playMethod == PlayMethod.TRANSCODE && fmt != null) {
                add("Gesendet" to listOfNotNull(fmt.sampleMimeType?.substringAfter('/')?.uppercase(), if (fmt.width > 0) "${fmt.width}×${fmt.height}" else null).joinToString(" · "))
            }
            // Jellyfins Anzeigename enthält Sprache, Format und Kanäle schon („Deutsch - Dolby Digital+ - 5.1“)
            a?.let { s -> add("Ton" to (s.displayTitle?.replace(" - ", " · ") ?: listOfNotNull(s.language, s.codec?.uppercase(), s.channelLayout).joinToString(" · "))) }
            add("Untertitel" to (src.selectedSubtitleStream?.displayTitle ?: "Aus"))
            hdrLine()?.let { add("HDR" to it) }
            src.sourceInfo.bitrate?.let { add("Datenrate" to "%.1f Mbit/s".format(it / 1_000_000f)) }
            graph.bandwidth.measured()?.let { add("Leitung (Tailscale)" to "${it / 1_000_000} Mbit/s gemessen") }
            maxBitrate?.let { add("Begrenzt auf" to "${it / 1_000_000} Mbit/s" + if (quality == 0) " (automatisch)" else "") }
            // Dateiname ganz unten (ohne Ordner) – welche Fassung gerade läuft; die Karte zeigt sein Ende
            src.sourceInfo.path?.substringAfterLast('/')?.substringAfterLast('\\')?.takeIf { it.isNotBlank() }?.let { add(INFO_FILE to it) }
        }
    }

    // Umwandlung/externe Spur: mit der neuen Spur an derselben Stelle neu starten
    override suspend fun restartWithAudio(stream: MediaStream): Boolean = restart(audio = stream.index, sub = source?.selectedSubtitleStreamIndex)
    // Untertitel wechseln ändert nie die Tonspur (die gerade laufende wird mitgegeben, nicht neu bestimmt)
    override suspend fun restartWithSubtitle(stream: MediaStream?): Boolean = restart(audio = source?.selectedAudioStream?.index ?: source?.selectedAudioStreamIndex, sub = stream?.index ?: -1)

    private suspend fun restart(audio: Int?, sub: Int?, noDirect: Boolean = false): Boolean {
        val src = source ?: return false
        val pos = player.currentPosition.milliseconds
        reportStopped()
        load(src.itemId, resume = false, at = pos, audioIndex = audio, subtitleIndex = sub, noDirect = noDirect)
        return true
    }

    fun retry() {
        val src = source
        scope.launch {
            if (src != null) restart(src.selectedAudioStreamIndex, src.selectedSubtitleStreamIndex) else load(UUID.fromString(currentId), resume = true)
        }
    }

    // ---- Player-Ereignisse ----

    override fun onIsPlayingChanged(playing: Boolean) {
        isPlaying = playing
        if (playing && !intro) settled = true
        scope.launch { reportProgress() }
    }

    override fun onVideoSizeChanged(size: VideoSize) {
        if (size.width > 0 && size.height > 0) videoAspect = size.width * size.pixelWidthHeightRatio / size.height
    }

    override fun onPlaybackStateChanged(state: Int) {
        buffering = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
        if (state == Player.STATE_READY || state == Player.STATE_ENDED) quiet = false
        if (state == Player.STATE_BUFFERING && startReported && !intro) onStall()
        // ohne Umrechnungs-Bitte lief es → fürs Gerät merken
        if (state == Player.STATE_READY && triedNoSdr && !graph.prefs.getBoolean(NO_SDR, false)) graph.prefs.edit().putBoolean(NO_SDR, true).apply()
        when (state) {
            Player.STATE_READY -> if (!startReported && !intro) {
                startReported = true
                if (!initialTracksDone) { initialTracksDone = true; tracks.selectInitialTracks() }
                tracksVersion++
                scope.launch {
                    reportStart()
                    // erst mit einer gemeldeten Stelle steht die Folge bei Jellyfin unter „Weiter ansehen“
                    delay(4_000)
                    reportProgress()
                    graph.playChanged.value = System.currentTimeMillis()
                }
                startProgressLoop()
            }
            Player.STATE_ENDED -> if (intro) {
                scope.launch { nextIntroOrMain() }
            } else {
                ended = true
                scope.launch { reportStopped(finished = true) }
            }
        }
    }

    override fun onTracksChanged(t: Tracks) {
        if (!initialTracksDone && !intro && !t.isEmpty) { initialTracksDone = true; tracks.selectInitialTracks() }
        tracksVersion++
    }

    override fun onPlayerError(e: PlaybackException) {
        Timber.w(e, "Wiedergabefehler")
        // ein Intro geht nicht → einfach weiter (zum nächsten bzw. zum Film)
        if (intro) { scope.launch { nextIntroOrMain() }; return }
        val src = source
        // Verbindung kurz weg (Netzwechsel): einmal an derselben Stelle neu verbinden
        val network = e.errorCode in PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED..PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        if (src != null && network && !triedReconnect) {
            triedReconnect = true
            scope.launch { delay(1_500); restart(src.selectedAudioStreamIndex, src.selectedSubtitleStreamIndex) }
            return
        }
        // Decoder lässt sich mit der HDR→SDR-Bitte nicht einrichten: dasselbe noch einmal ohne Bitte
        val decoder = e.errorCode in PlaybackException.ERROR_CODE_DECODER_INIT_FAILED..PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED
        if (src != null && decoder && !sdrOff && !triedNoSdr) {
            triedNoSdr = true
            sdrOff = true
            Timber.w("Decoder scheitert mit HDR→SDR – erneut ohne")
            scope.launch { restart(src.selectedAudioStreamIndex, src.selectedSubtitleStreamIndex) }
            return
        }
        // Direktwiedergabe scheitert (Format doch nicht abspielbar): einmal mit Umwandlung durch den Server versuchen
        if (src != null && src.playMethod != PlayMethod.TRANSCODE && !triedTranscode && !network) {
            triedTranscode = true
            scope.launch { restart(src.selectedAudioStreamIndex, src.selectedSubtitleStreamIndex, noDirect = true) }
            return
        }
        error = if (network) "Verbindung zum Server verloren" else "Wiedergabe fehlgeschlagen (${e.errorCodeName})"
        buffering = false
    }

    /**
     * Unterwegs mit „Automatisch“: dreimal Nachladen innerhalb einer Minute = die Leitung schafft die Datenrate nicht
     * (Messung zu optimistisch, Tailscale über Relais …). Dann die Grenze senken und an derselben Stelle weiter.
     */
    private fun onStall() {
        if (!away() || quality != 0 || lowered >= 3) return
        val now = android.os.SystemClock.elapsedRealtime()
        stalls.addLast(now)
        while (stalls.isNotEmpty() && now - stalls.first() > 60_000) stalls.removeFirst()
        if (stalls.size < 3) return
        stalls.clear()
        lowered++
        val src = source ?: return
        graph.bandwidth.lower()
        Timber.i("Unterwegs stockt es – Datenrate gesenkt (%d.)", lowered)
        scope.launch { restart(src.selectedAudioStreamIndex, src.selectedSubtitleStreamIndex) }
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
        val pos = player.currentPosition
        val paused = !player.isPlaying
        val sent = runCatching {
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
        }.isSuccess
        // vom Gerät: Stelle auch dort merken (offline → später melden)
        if (local != null) graph.offline.position(src.itemId.toString(), pos, false, sent)
    }

    private fun reportStopped(finished: Boolean = false) {
        val src = source ?: return
        if (!startReported) return
        startReported = false
        progressJob?.cancel()
        val pos = player.currentPosition
        val dur = player.duration
        val id = src.itemId
        val seen = finished || (dur > 0 && pos > dur * 0.92)
        // eigene Liste nachziehen (Fortschritt/gesehen), ohne neu zu laden
        episodes = episodes.map {
            if (it.id == id.toString()) it.copy(played = it.played || seen, progress = if (seen) null else (pos.toFloat() / dur.coerceAtLeast(1)).takeIf { p -> p > 0.01f }) else it
        }
        val fromDevice = local != null
        graph.scope.launch {
            val sent = runCatching {
                api.playStateApi.reportPlaybackStopped(
                    PlaybackStopInfo(itemId = id, positionTicks = pos.milliseconds.inWholeTicks, playSessionId = src.playSessionId, liveStreamId = src.liveStreamId, failed = false),
                )
                // fast ganz gesehen → als gesehen markieren (wie die bisherige App)
                if (seen) api.playStateApi.markPlayedItem(itemId = id, userId = userId)
            }.isSuccess
            if (fromDevice) graph.offline.position(id.toString(), pos, seen, sent)
            // gesehen → „Als Nächstes“ rückt weiter; die Startseite holt es gleich (läuft oft noch die nächste Folge)
            if (seen && sent) graph.playChanged.value = System.currentTimeMillis()
        }
    }

    /** Player-Seite geht zu: dem Server das Ende melden (läuft im App-Bereich weiter), alles freigeben */
    fun release() {
        warmer.released()
        graph.preload.clear()
        player.pause()
        reportStopped()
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

/** Schlüssel der Dateizeile im Infofenster */
const val INFO_FILE = "Datei"

/** Gerät kann HDR nicht im Decoder auf SDR umrechnen (gemerkt nach einem gescheiterten Versuch) */
private const val NO_SDR = "p-hdr-sdr-geht-nicht"
