package at.romeserver.desktop.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.Connection
import at.romeserver.nativ.data.Session
import at.romeserver.nativ.platform.AppInfo
import at.romeserver.nativ.platform.Timber
import at.romeserver.nativ.player.sameIn
import at.romeserver.nativ.player.newSubtitle
import at.romeserver.nativ.player.fileIndex
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.size.Size
import coil3.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.mediaSegmentsApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.subtitleApi
import org.jellyfin.sdk.api.client.extensions.trickplayApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.DirectPlayProfile
import org.jellyfin.sdk.model.api.DlnaProfileType
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.MediaSegmentType
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import org.jellyfin.sdk.model.api.SubtitleProfile
import org.jellyfin.sdk.model.api.TranscodingProfile
import org.jellyfin.sdk.model.api.TrickplayInfoDto
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import java.io.File
import java.util.UUID

/** Folge in der Liste des Players (wie am Handy) */
data class EpisodeEntry(
    val id: String, val seasonId: String?, val seasonName: String?, val number: String, val title: String,
    val imageUrl: String?, val runtime: String?, val progress: Float?, val played: Boolean, val rating: Float? = null, val overview: String? = null,
)

/** Abschnitt zum Überspringen */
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
data class Quality(val label: String, val bitrate: Int)

/**
 * Der Player am Rechner: dieselbe Logik wie am Handy (Spuren samt gemerkter Sprache je Serie, Meldungen an den Server,
 * Folgen mit weiter/zurück und Zufall, Abschnitte, Vorschaubilder, Kapitel, Qualität, Romeserver-Intro, Untertitelsuche,
 * Downloads), nur spielt hier mpv – das kann praktisch jedes Format, also fast immer direkt ohne Umwandeln.
 */
class LinuxPlayer(
    private val graph: AppGraph,
    private val session: Session,
    itemId: String,
    private val scope: CoroutineScope,
    override val shuffle: Int = 0,
) : PlayerModel {
    private val api: ApiClient = graph.repo.client(session)
    private val userId = UUID.fromString(session.userId)
    private val prefs = graph.prefs

    // ---- Zustand für die Oberfläche ----
    override var title by mutableStateOf(""); private set
    override var subtitle by mutableStateOf<String?>(null); private set
    override var error by mutableStateOf<String?>(null); private set
    override var ended by mutableStateOf(false); private set
    override var isPlaying by mutableStateOf(false); private set
    override var buffering by mutableStateOf(true); private set
    override var tracksVersion by mutableStateOf(0); private set
    override var speed by mutableStateOf(1f); private set
    override var volume by mutableStateOf(prefs.getInt(VOL, 100)); private set
    override var muted by mutableStateOf(false); private set
    override var episodes by mutableStateOf<List<EpisodeEntry>>(emptyList()); private set
    override var currentId by mutableStateOf(itemId); private set
    override var segments by mutableStateOf<List<Segment>>(emptyList()); private set
    override var settled by mutableStateOf(false); private set
    override var chapters by mutableStateOf<List<Chapter>>(emptyList()); private set
    override var trick by mutableStateOf<TrickplayInfoDto?>(null); private set
    override var quality by mutableStateOf(0)
    override var maxBitrate by mutableStateOf<Int?>(null); private set
    override var intro by mutableStateOf(false); private set
    override var quiet by mutableStateOf(false); private set
    override var knownDurationMs by mutableStateOf(0L); private set
    var zoom by mutableStateOf(prefs.getBoolean("rs-zoom", false)); private set
    data class MoodArt(val key: String, val backdrop: String?, val poster: String?)
    var moodArt by mutableStateOf<MoodArt?>(null); private set

    /** Spuren der laufenden Quelle (Jellyfin-Angaben) und welche gerade läuft */
    override var audioStreams by mutableStateOf<List<MediaStream>>(emptyList()); private set
    override var subtitleStreams by mutableStateOf<List<MediaStream>>(emptyList()); private set
    override var audioIndex by mutableStateOf<Int?>(null); private set
    override var subIndex by mutableStateOf(-1); private set

    // ---- schnell wechselnde Werte: nur gelesen, wenn die Oberfläche nachsieht (nicht bei jedem Bild neu zeichnen) ----
    @Volatile override var positionMs = 0L; private set
    @Volatile override var durationMs = 0L; private set
    @Volatile override var bufferedMs = 0L; private set

    private var source: MediaSourceInfo? = null
    private var playMethod: PlayMethod = PlayMethod.DIRECT_PLAY
    private var playSessionId: String? = null
    private var currentItem: BaseItemDto? = null
    private var local: File? = null
    override val fromDevice: Boolean get() = local != null
    private var startReported = false
    private var progressJob: Job? = null
    private var triedTranscode = false
    private var pendingStartMs = 0L
    private val stalls = ArrayDeque<Long>()
    private var lowered = 0
    private val tiles = HashMap<Int, ImageBitmap>()
    private var trickSourceId: UUID? = null

    // Kinomodus (Romeserver-Intro)
    private val introQueue = ArrayDeque<UUID>()
    private var introMain: UUID? = null
    private var introsChecked = false

    // Zufall
    private val shuffleBack = mutableStateListOf<String>()
    private var shuffleMemo: Pair<String, EpisodeEntry?>? = null

    // Jellyfin-Spur (Index) → mpv-Spur (id)
    @Volatile private var audioMap: Map<Int, Int> = emptyMap()
    @Volatile private var subMap: Map<Int, Int> = emptyMap()

    // ---- mpv ----
    private val ui = scope
    private val mpv: Mpv = Mpv(options()) { e -> onMpv(e) }
    val renderer = MpvRenderer(mpv)
    private val tuner = PictureTuner(mpv, renderer, prefs) { graph.play.value.picture }
    override fun takeFrame() = renderer.take()
    override suspend fun awaitFrame() { renderer.frames.receive() }
    override fun resize(w: Int, h: Int) = renderer.resize(w, h)

    private fun options(): Map<String, String> {
        val pp = graph.play.value
        return buildMap {
            put("vo", "libmpv")
            put("config", "no"); put("load-scripts", "no"); put("ytdl", "no"); put("terminal", "no")
            put("osc", "no"); put("osd-level", "0"); put("input-default-bindings", "no"); put("input-vo-keyboard", "no")
            put("idle", "yes"); put("keep-open", "yes")
            // Hardware-Dekodierung, wo sie sicher läuft (VA-API, NVDEC …); sonst rechnet die CPU
            put("hwdec", "auto-safe")
            // HDR/Dolby Vision auf normalen Bildschirmen sauber umrechnen
            put("tone-mapping", "auto"); put("hdr-compute-peak", "yes")
            // Puffer: großzügig (Tailscale), schneller Start
            put("cache", "yes"); put("demuxer-max-bytes", "400MiB"); put("demuxer-readahead-secs", "90"); put("cache-pause-wait", "3")
            put("network-timeout", "40")
            put("user-agent", "Romeserver/${AppInfo.version} (Linux)")
            put("audio-client-name", "Romeserver")
            put("volume-max", "130")
            put("volume", prefs.getInt(VOL, 100).toString())
            // Untertitel wie am Handy: Größe und Hintergrund aus den Einstellungen
            put("sub-font", "Roboto"); put("sub-bold", "no")
            put("sub-scale", (pp.subSize / 100.0).toString())
            put("sub-margin-y", "46")
            put("sub-color", "%.2f".format(java.util.Locale.US, pp.subLight / 100.0).let { "$it/$it/$it" })
            if (pp.subBg > 0) {
                put("sub-border-style", "background-box")
                put("sub-back-color", "0/0/0/" + "%.2f".format(java.util.Locale.US, pp.subBg / 100.0))
            } else {
                put("sub-border-size", "2.2"); put("sub-shadow-offset", "1.2"); put("sub-shadow-color", "0/0/0/0.6")
            }
            put("sub-ass-override", "scale")
            if (zoom) put("panscan", "1.0")
        }
    }

    init {
        mpv.observe("time-pos", LibMpv.FMT_DOUBLE)
        mpv.observe("duration", LibMpv.FMT_DOUBLE)
        mpv.observe("demuxer-cache-time", LibMpv.FMT_DOUBLE)
        mpv.observe("pause", LibMpv.FMT_FLAG)
        mpv.observe("paused-for-cache", LibMpv.FMT_FLAG)
        mpv.observe("seeking", LibMpv.FMT_FLAG)
        mpv.observe("eof-reached", LibMpv.FMT_FLAG)
        mpv.observe("core-idle", LibMpv.FMT_FLAG)
    }

    /** startet Bild und erste Wiedergabe (nach dem Anlegen, sobald die Fläche da ist) */
    fun begin(fromStart: Boolean, startAudio: Int?, startSub: Int?) {
        scope.launch(Dispatchers.IO) {
            if (!renderer.start()) { error = "Videoausgabe nicht möglich (${renderer.failed ?: "OpenGL"})"; buffering = false; return@launch }
            load(UUID.fromString(currentId), resume = !fromStart, audio = startAudio, sub = startSub, learn = startAudio != null || startSub != null)
        }
    }

    private var paused = false
    override var videoAspect by mutableStateOf(16f / 9f); private set
    override val filled get() = zoom
    override val artKey get() = moodArt?.key
    override val artImage get() = moodArt?.backdrop
    override suspend fun ideas(key: String) = graph.repo.similar(session, key).filter { it.id != currentId && it.imageUrl != null }.sortedBy { it.played }
    private var cacheWait = false
    private var seeking = false

    private fun onMpv(e: MpvEvent) {
        when (e) {
            is MpvEvent.Property -> when (e.name) {
                "time-pos" -> (e.value as? Double)?.let { positionMs = (it * 1000).toLong() }
                "duration" -> (e.value as? Double)?.let { durationMs = (it * 1000).toLong() }
                "demuxer-cache-time" -> (e.value as? Double)?.let { bufferedMs = (it * 1000).toLong() }
                "pause" -> { paused = e.value == true; updatePlaying() }
                "paused-for-cache" -> {
                    val was = cacheWait
                    cacheWait = e.value == true; updatePlaying()
                    if (cacheWait && !was && startReported && !intro) onStall()
                }
                "seeking" -> { seeking = e.value == true; updatePlaying() }
                "eof-reached" -> if (e.value == true) onEnded()
            }
            MpvEvent.FileLoaded -> ui.launch { onLoaded() }
            MpvEvent.VideoReconfig -> { mpv.getDouble("video-params/aspect")?.toFloat()?.takeIf { it > 0.2f }?.let { videoAspect = it }; tuner.onVideo() }
            MpvEvent.PlaybackRestart -> { quiet = false; seeking = false; updatePlaying() }
            is MpvEvent.EndFile -> if (e.reason == LibMpv.END_ERROR) ui.launch { onError(e.error) }
            else -> Unit
        }
    }

    private fun updatePlaying() {
        val playing = !paused && !cacheWait && !ended
        buffering = cacheWait || (seeking && !paused)
        if (playing != isPlaying) {
            isPlaying = playing
            if (playing && !intro) settled = true
            ui.launch { reportProgress() }
        }
    }

    // ---- Laden ----

    /** Grenze der Datenrate: zu Hause die Wahl „Zuhause“, über Tailscale „Unterwegs“ (Automatisch = gemessene Leitung) */
    private suspend fun cap(): Int? {
        val away = (graph.conn.state.value as? Connection.State.Online)?.kind == Connection.Kind.TAILSCALE
        val q = if (away) graph.play.value.qAway else graph.play.value.qHome
        quality = q
        return when { q > 0 -> q; q < 0 -> null; else -> graph.bandwidth.autoCap() }
    }

    private suspend fun load(
        id: UUID, resume: Boolean, atMs: Long? = null, audio: Int? = null, sub: Int? = null,
        noDirect: Boolean = false, learn: Boolean = false, asIntro: Boolean = false,
    ): Unit = coroutineScope {
        error = null; ended = false; buffering = true
        if (!asIntro) graph.offline.playable(id.toString())?.let { e -> return@coroutineScope loadLocal(e, resume, atMs, audio, sub) }
        local = null
        maxBitrate = cap()
        val itemD = async(Dispatchers.IO) { runCatching { api.userLibraryApi.getItem(itemId = id, userId = userId).content }.getOrNull() }
        val introsD = if (!asIntro && !introsChecked && graph.play.value.intro) async(Dispatchers.IO) {
            runCatching { api.userLibraryApi.getIntros(itemId = id, userId = userId).content.items.orEmpty() }.getOrDefault(emptyList())
        } else null
        val item = itemD.await()
        // Serie: die nächste Folge, sonst die erste („Neu starten“: immer die erste)
        if (item?.type == BaseItemKind.SERIES) {
            val ep = withContext(Dispatchers.IO) {
                runCatching {
                    (if (resume) api.tvShowsApi.getNextUp(GetNextUpRequest(userId = userId, seriesId = item.id, limit = 1)).content.items.orEmpty().firstOrNull() else null)
                        ?: at.romeserver.nativ.data.JellyfinRepo.firstEpisode(api.tvShowsApi.getEpisodes(GetEpisodesRequest(seriesId = item.id, userId = userId, limit = 200)).content.items.orEmpty())
                }.getOrNull()
            }
            introsD?.cancel()
            if (ep == null) { error = "Keine Folge gefunden"; buffering = false; return@coroutineScope }
            return@coroutineScope load(ep.id, resume = resume)
        }
        // Kinomodus: vor Filmen und Folgen von Anfang an erst die Intros
        if (!asIntro && !introsChecked) {
            introsChecked = true
            val fromZero = atMs == null && (!resume || (item?.userData?.playbackPositionTicks ?: 0L) < 600_000_000L)
            if ((item?.type == BaseItemKind.MOVIE || item?.type == BaseItemKind.EPISODE) && graph.play.value.introFor.allows(item.type == BaseItemKind.EPISODE) && fromZero) {
                val intros = introsD?.await().orEmpty()
                if (intros.isNotEmpty()) {
                    introQueue.clear(); introQueue.addAll(intros.map { it.id })
                    introMain = id
                    title = item.name.orEmpty(); subtitle = "Romeserver-Intro"
                    return@coroutineScope nextIntroOrMain()
                }
            }
        }
        if (asIntro) {
            val info = playbackInfo(id, null, null, null, false) ?: return@coroutineScope nextIntroOrMain()
            source = info.first; playMethod = PlayMethod.DIRECT_PLAY; playSessionId = info.second
            startReported = false
            mpv.commandSync("change-list", "http-header-fields", "clr", "")
            mpv.commandSync("change-list", "http-header-fields", "append", "Authorization: ${graph.repo.authHeader(session)}")
            mpv.set("start", "none")
            mpv.command("loadfile", streamUrl(id, info.first), "replace")
            mpv.set("pause", "no")
            return@coroutineScope
        }
        currentItem = item
        currentId = id.toString()
        item?.let { moodArt = artOf(it); applyItem(it) }
        val start = atMs ?: if (resume) (item?.userData?.playbackPositionTicks ?: 0L) / 10_000L else 0L
        var pick = audio to sub
        val res = playbackInfo(id, start, audio, sub, noDirect) ?: run {
            error = "Dieser Titel lässt sich nicht abspielen"; buffering = false; return@coroutineScope
        }
        var src = res.first
        // gemerkte Sprache der Serie (nur ohne eigene Wahl)
        if (audio == null && sub == null) {
            graph.lang.pick(item?.seriesId?.toString(), src.mediaStreams.orEmpty())?.let { p -> pick = (p.audio ?: src.defaultAudioStreamIndex) to p.sub }
        }
        val wantAudio = pick.first ?: src.defaultAudioStreamIndex
        val wantSub = pick.second ?: (src.defaultSubtitleStreamIndex ?: -1)
        // umgewandelt: Tonspur und eingebrannte Untertitel macht der Server – passt die Wahl nicht, mit ihr neu fragen
        if (src.transcodingUrl != null && src.supportsDirectPlay != true &&
            (wantAudio != src.defaultAudioStreamIndex || burned(src, wantSub) != burned(src, src.defaultSubtitleStreamIndex ?: -1))
        ) {
            playbackInfo(id, start, wantAudio, wantSub, noDirect)?.let { src = it.first }
        }
        if (learn) graph.lang.learn(item, src.mediaStreams?.firstOrNull { it.index == wantAudio }, src.mediaStreams?.firstOrNull { it.index == wantSub })
        source = src
        playSessionId = res.second
        playMethod = if (src.supportsDirectPlay == true && !noDirect) PlayMethod.DIRECT_PLAY else if (src.supportsDirectStream == true && !noDirect) PlayMethod.DIRECT_STREAM else PlayMethod.TRANSCODE
        setStreams(src, wantAudio, wantSub)
        knownDurationMs = (item?.runTimeTicks ?: 0L) / 10_000L
        startReported = false
        prepareTrickplay(item, src)
        pendingStartMs = start
        val url = when (playMethod) {
            PlayMethod.TRANSCODE -> api.createUrl(requireNotNull(src.transcodingUrl))
            else -> streamUrl(id, src)
        }
        // Anmeldung als Kopfzeile für alle Abrufe (Video, Untertitel-Dateien). Nicht als Liste setzen: der Wert enthält
        // Kommas, die mpv sonst als Trenner nähme – „append“ übernimmt ihn als Ganzes
        mpv.commandSync("change-list", "http-header-fields", "clr", "")
        mpv.commandSync("change-list", "http-header-fields", "append", "Authorization: ${graph.repo.authHeader(session)}")
        // an der richtigen Stelle öffnen (nicht vorn laden und dann springen); umgewandelt beginnt der Server schon dort
        mpv.set("start", if (playMethod == PlayMethod.TRANSCODE || start <= 0) "none" else "%.3f".format(java.util.Locale.US, start / 1000.0))
        mpv.command("loadfile", url, "replace")
        mpv.set("pause", "no")
        Timber.i("Wiedergabe %s über %s", id, playMethod)
        scope.launch(Dispatchers.IO) { loadSegments(id) }
        scope.launch(Dispatchers.IO) { loadEpisodes(item) }
    }

    private fun burned(src: MediaSourceInfo, idx: Int): Boolean =
        src.mediaStreams?.firstOrNull { it.index == idx }?.deliveryMethod == SubtitleDeliveryMethod.ENCODE

    private fun applyItem(item: BaseItemDto) {
        title = (if (item.type == BaseItemKind.EPISODE) item.seriesName else item.name).orEmpty()
        subtitle = if (item.type == BaseItemKind.EPISODE) {
            val s = item.parentIndexNumber; val e = item.indexNumber
            listOfNotNull(if (s != null && e != null) "S$s:E$e" else null, item.name).joinToString(" · ")
        } else item.productionYear?.toString()
        chapters = item.chapters.orEmpty().map { Chapter(it.name?.ifBlank { null } ?: "Kapitel", it.startPositionTicks / 10_000L) }
    }

    private fun setStreams(src: MediaSourceInfo, audio: Int?, sub: Int) {
        val all = src.mediaStreams.orEmpty()
        audioStreams = all.filter { it.type == MediaStreamType.AUDIO }
        subtitleStreams = all.filter { it.type == MediaStreamType.SUBTITLE }
        audioIndex = audio ?: audioStreams.firstOrNull()?.index
        subIndex = sub
        tracksVersion++
    }

    private fun streamUrl(id: UUID, src: MediaSourceInfo): String =
        api.videosApi.getVideoStreamUrl(itemId = id, static = true, mediaSourceId = src.id, playSessionId = playSessionId, deviceId = api.deviceInfo.id)

    /** Abspiel-Infos vom Server: mpv kann (fast) alles direkt; umgewandelt wird nur bei begrenzter Datenrate */
    private suspend fun playbackInfo(id: UUID, startMs: Long?, audio: Int?, sub: Int?, noDirect: Boolean): Pair<MediaSourceInfo, String?>? = withContext(Dispatchers.IO) {
        runCatching {
            val r = api.mediaInfoApi.getPostedPlaybackInfo(
                itemId = id,
                data = PlaybackInfoDto(
                    userId = userId, maxStreamingBitrate = maxBitrate ?: 400_000_000, startTimeTicks = startMs?.let { it * 10_000L },
                    audioStreamIndex = audio, subtitleStreamIndex = sub,
                    mediaSourceId = if (audio != null || sub != null) id.toString().replace("-", "") else null,
                    deviceProfile = profile(), enableDirectPlay = !noDirect, enableDirectStream = !noDirect, enableTranscoding = true,
                    autoOpenLiveStream = true,
                ),
            ).content
            val ms = r.mediaSources.firstOrNull() ?: return@runCatching null
            ms to r.playSessionId
        }.onFailure { Timber.w(it, "Abspiel-Infos") }.getOrNull()
    }

    /**
     * Geräteprofil am Rechner: alles direkt (mpv kann jedes Format), Untertitel eingebettet oder als Datei daneben.
     * Dolby Vision ohne HDR10-Rückfall (Profil 5) lässt der Server umwandeln – sonst würde es grün/lila.
     */
    private fun profile(): DeviceProfile {
        val subs = listOf("srt", "subrip", "ass", "ssa", "vtt", "webvtt", "sub", "smi", "pgs", "pgssub", "dvdsub", "dvbsub", "mov_text", "ttml")
        return DeviceProfile(
            name = "Romeserver Linux",
            maxStreamingBitrate = maxBitrate ?: 400_000_000, maxStaticBitrate = 400_000_000,
            directPlayProfiles = listOf(DirectPlayProfile(container = "", type = DlnaProfileType.VIDEO), DirectPlayProfile(container = "", type = DlnaProfileType.AUDIO)),
            transcodingProfiles = listOf(
                TranscodingProfile(
                    type = DlnaProfileType.VIDEO, container = "ts", videoCodec = "hevc,h264", audioCodec = "aac,ac3,eac3,mp3,opus,flac",
                    protocol = MediaStreamProtocol.HLS, conditions = emptyList(),
                ),
            ),
            containerProfiles = emptyList(),
            codecProfiles = listOf(
                org.jellyfin.sdk.model.api.CodecProfile(
                    type = org.jellyfin.sdk.model.api.CodecType.VIDEO, codec = "hevc,av1",
                    conditions = listOf(
                        org.jellyfin.sdk.model.api.ProfileCondition(
                            condition = org.jellyfin.sdk.model.api.ProfileConditionType.NOT_EQUALS,
                            property = org.jellyfin.sdk.model.api.ProfileConditionValue.VIDEO_RANGE_TYPE, value = "DOVI", isRequired = false,
                        ),
                    ),
                    applyConditions = emptyList(),
                ),
            ),
            subtitleProfiles = subs.flatMap { f -> listOf(SubtitleProfile(format = f, method = SubtitleDeliveryMethod.EMBED), SubtitleProfile(format = f, method = SubtitleDeliveryMethod.EXTERNAL)) },
        )
    }

    /** Download vom Gerät abspielen (Angaben stehen in der Download-Datei) */
    private suspend fun loadLocal(e: at.romeserver.nativ.data.OfflineEntry, resume: Boolean, atMs: Long?, audio: Int?, sub: Int?) {
        val (saved, info) = graph.offline.meta(e) ?: run { error = "Download beschädigt – bitte neu laden"; buffering = false; return }
        val fresh = if (e.dirty) null else kotlinx.coroutines.withTimeoutOrNull(1_500) {
            withContext(Dispatchers.IO) { runCatching { api.userLibraryApi.getItem(itemId = saved.id, userId = userId).content }.getOrNull() }
        }
        val item = fresh ?: saved
        local = File(e.file)
        maxBitrate = null
        currentItem = item
        currentId = item.id.toString()
        moodArt = artOf(item)
        applyItem(item)
        val serverPos = fresh?.userData?.playbackPositionTicks?.let { it / 10_000L }
        val start = atMs ?: if (resume) (serverPos ?: e.posMs) else 0L
        source = info; playMethod = PlayMethod.DIRECT_PLAY; playSessionId = null
        val pick = if (audio == null && sub == null) graph.lang.pick(item.seriesId?.toString(), info.mediaStreams.orEmpty()) else null
        setStreams(info, audio ?: pick?.audio ?: info.defaultAudioStreamIndex, sub ?: pick?.sub ?: (info.defaultSubtitleStreamIndex ?: -1))
        knownDurationMs = (item.runTimeTicks ?: 0L) / 10_000L
        startReported = false
        pendingStartMs = start
        mpv.set("start", if (start <= 0) "none" else "%.3f".format(java.util.Locale.US, start / 1000.0))
        mpv.command("loadfile", e.file, "replace")
        mpv.set("pause", "no")
        scope.launch(Dispatchers.IO) { loadSegments(item.id) }
        scope.launch(Dispatchers.IO) { loadEpisodes(item) }
    }

    /** Datei geöffnet: Spuren zuordnen, Untertitel-Dateien hinzufügen, gewählte Spuren einschalten, Start melden */
    private suspend fun onLoaded() {
        if (intro) { buffering = false; return }
        val src = source ?: return
        withContext(Dispatchers.IO) {
            // externe Untertitel (Datei neben dem Video) als eigene Spur dazu
            val ext = subtitleStreams.filter { it.isExternal && it.deliveryMethod == SubtitleDeliveryMethod.EXTERNAL || (local != null && it.isExternal) }
            val extMap = HashMap<Int, Int>()
            ext.forEach { s ->
                val url = if (local != null) s.deliveryUrl ?: s.path else s.deliveryUrl?.let { api.createUrl(it) }
                if (url != null && mpv.commandSync("sub-add", url, "auto", s.displayTitle ?: s.language ?: "Untertitel", s.language ?: "")) {
                    trackIdOf("sub", external = url)?.let { extMap[s.index] = it }
                }
            }
            val tracks = readTracks()
            // eingebettete Spuren: mpvs ff-index ist der Platz in der Videodatei (Jellyfin zählt davor noch die Untertitel-Dateien
            // mit – ohne Umrechnen lief dort die falsche Tonspur); umgewandelt gibt es nur je eine
            val streams = src.mediaStreams.orEmpty()
            fun byFile(type: String) = tracks.filter { it.type == type && !it.external }.associate { it.ffIndex to it.id }
            fun own(list: List<MediaStream>, type: String) = byFile(type).let { t -> list.mapNotNull { s -> streams.fileIndex(s.index)?.let { t[it] }?.let { s.index to it } }.toMap() }
            audioMap = if (playMethod == PlayMethod.TRANSCODE) audioIndex?.let { a -> tracks.firstOrNull { it.type == "audio" }?.let { mapOf(a to it.id) } }.orEmpty()
                else own(audioStreams, "audio")
            subMap = own(subtitleStreams, "sub") + extMap
            applyTracks()
        }
        if (!startReported) {
            startReported = true
            scope.launch { reportStart(); delay(4_000); reportProgress(); graph.playChanged.value = System.currentTimeMillis() }
            startProgressLoop()
        }
    }

    private data class Track(val id: Int, val type: String, val ffIndex: Int, val external: Boolean, val file: String?)

    private fun readTracks(): List<Track> {
        val n = mpv.getString("track-list/count")?.toIntOrNull() ?: 0
        return (0 until n).mapNotNull { i ->
            val id = mpv.getString("track-list/$i/id")?.toIntOrNull() ?: return@mapNotNull null
            Track(
                id, mpv.getString("track-list/$i/type").orEmpty(), mpv.getString("track-list/$i/ff-index")?.toIntOrNull() ?: -1,
                mpv.getString("track-list/$i/external") == "yes", mpv.getString("track-list/$i/external-filename"),
            )
        }
    }

    private fun trackIdOf(type: String, external: String): Int? = readTracks().lastOrNull { it.type == type && it.external && it.file == external }?.id

    private fun applyTracks() {
        audioIndex?.let { a -> audioMap[a]?.let { mpv.set("aid", it.toString()) } }
        if (subIndex < 0) mpv.set("sid", "no")
        else {
            val s = subtitleStreams.firstOrNull { it.index == subIndex }
            // eingebrannt (umgewandelt): ist schon im Bild
            if (s?.deliveryMethod == SubtitleDeliveryMethod.ENCODE && playMethod == PlayMethod.TRANSCODE) mpv.set("sid", "no")
            else subMap[subIndex]?.let { mpv.set("sid", it.toString()) } ?: mpv.set("sid", "no")
        }
        tracksVersion++
    }

    private suspend fun nextIntroOrMain() {
        quiet = true
        val n = introQueue.removeFirstOrNull()
        if (n != null) { intro = true; load(n, resume = false, asIntro = true); return }
        intro = false
        introMain?.let { load(it, resume = false) }
    }

    fun skipIntros() { introQueue.clear(); scope.launch { nextIntroOrMain() } }

    private fun artOf(i: BaseItemDto): MoodArt {
        val ep = i.type == BaseItemKind.EPISODE
        val key = (if (ep) i.seriesId else null) ?: i.id
        val bdId = if (ep) i.parentBackdropItemId ?: i.seriesId else i.id
        val bdTag = if (ep) i.parentBackdropImageTags?.firstOrNull() else i.backdropImageTags?.firstOrNull()
        val poTag = if (ep) i.seriesPrimaryImageTag else i.imageTags?.get(ImageType.PRIMARY)
        fun url(id: UUID?, t: ImageType, tag: String?) = if (id != null && tag != null) runCatching { api.imageApi.getItemImageUrl(itemId = id, imageType = t, tag = tag, maxWidth = 300) }.getOrNull() else null
        return MoodArt(key.toString(), url(bdId, ImageType.BACKDROP, bdTag), url(if (ep) i.seriesId else i.id, ImageType.PRIMARY, poTag))
    }

    // ---- Folgen ----

    val currentIndex: Int get() = episodes.indexOfFirst { it.id == currentId }
    override val next: EpisodeEntry? get() = if (shuffle > 0) shuffleNext() else currentIndex.takeIf { it >= 0 }?.let { episodes.getOrNull(it + 1) }
    override val previous: EpisodeEntry? get() =
        if (shuffle > 0) shuffleBack.lastOrNull()?.let { id -> episodes.firstOrNull { it.id == id } }
        else currentIndex.takeIf { it > 0 }?.let { episodes.getOrNull(it - 1) }

    private var rolls by mutableIntStateOf(0)
    override fun reroll() {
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

    private suspend fun loadEpisodes(item: BaseItemDto?) {
        val sid = item?.seriesId
        if (item?.type != BaseItemKind.EPISODE || sid == null) { episodes = emptyList(); return }
        if (episodes.any { it.id == item.id.toString() }) return
        val list = runCatching {
            api.tvShowsApi.getEpisodes(GetEpisodesRequest(seriesId = sid, userId = userId, fields = listOf(ItemFields.OVERVIEW))).content.items.orEmpty()
        }.getOrDefault(emptyList())
        episodes = list.map { e ->
            val s = e.parentIndexNumber; val n = e.indexNumber
            EpisodeEntry(
                id = e.id.toString(), seasonId = e.seasonId?.toString(), seasonName = e.seasonName,
                number = when { s == 0 -> "Special"; s != null && n != null -> "S$s:E$n"; n != null -> "Folge $n"; else -> "" },
                title = e.name.orEmpty(),
                imageUrl = e.imageTags?.get(ImageType.PRIMARY)?.let { tag -> api.imageApi.getItemImageUrl(itemId = e.id, imageType = ImageType.PRIMARY, tag = tag, maxWidth = 400) },
                runtime = e.runTimeTicks?.let { t -> (t / 600_000_000L).toInt().takeIf { it > 0 }?.let { at.romeserver.nativ.data.dauer(it) } },
                progress = e.userData?.playedPercentage?.let { (it / 100.0).toFloat() }?.takeIf { it > 0f },
                played = e.userData?.played == true, rating = e.communityRating?.takeIf { it > 0f },
                overview = e.overview?.replace(Regex("\\s+"), " ")?.trim()?.ifEmpty { null },
            )
        }
    }

    override fun playEpisode(id: String, resume: Boolean) {
        segments = emptyList(); settled = false
        scope.launch { reportStopped(); triedTranscode = false; load(UUID.fromString(id), resume = resume) }
    }

    override fun playNext() {
        val n = next ?: return
        if (shuffle > 0) shuffleBack += currentId
        playEpisode(n.id, resume = false)
    }

    override fun playPrevious() {
        val p = previous ?: return
        if (shuffle > 0) { shuffleBack.removeAt(shuffleBack.lastIndex); shuffleMemo = p.id to episodes.firstOrNull { it.id == currentId } }
        playEpisode(p.id, resume = false)
    }

    // ---- Abschnitte, Vorschaubilder ----

    private suspend fun loadSegments(id: UUID) {
        segments = runCatching {
            api.mediaSegmentsApi.getItemSegments(
                itemId = id,
                includeSegmentTypes = listOf(MediaSegmentType.INTRO, MediaSegmentType.OUTRO, MediaSegmentType.RECAP, MediaSegmentType.PREVIEW, MediaSegmentType.COMMERCIAL),
            ).content.items.orEmpty()
        }.getOrDefault(emptyList()).map { Segment(it.type, it.startTicks / 10_000L, it.endTicks / 10_000L) }.filter { it.endMs - it.startMs >= 3_000 }
    }

    private fun prepareTrickplay(item: BaseItemDto?, src: MediaSourceInfo) {
        synchronized(tiles) { tiles.clear() }
        val norm = src.id.orEmpty().replace("-", "").lowercase()
        trick = item?.trickplay?.entries?.firstOrNull { it.key.replace("-", "").lowercase() == norm }?.value?.values?.minByOrNull { kotlin.math.abs(it.width - 320) }
        trickSourceId = runCatching {
            UUID.fromString(if (norm.length == 32) "${norm.substring(0, 8)}-${norm.substring(8, 12)}-${norm.substring(12, 16)}-${norm.substring(16, 20)}-${norm.substring(20)}" else src.id)
        }.getOrNull()
    }

    override suspend fun tile(index: Int): ImageBitmap? {
        synchronized(tiles) { tiles[index] }?.let { return it }
        val info = trick ?: return null
        val sid = trickSourceId ?: return null
        val url = api.trickplayApi.getTrickplayTileImageUrl(itemId = UUID.fromString(currentId), width = info.width, index = index, mediaSourceId = sid)
        val req = ImageRequest.Builder(PlatformContext.INSTANCE).data(url)
            .httpHeaders(NetworkHeaders.Builder().set("Authorization", graph.repo.authHeader(session)).build()).size(Size.ORIGINAL).build()
        val bmp = runCatching { SingletonImageLoader.get(PlatformContext.INSTANCE).execute(req).image?.toBitmap()?.asComposeImageBitmap() }.getOrNull() ?: return null
        synchronized(tiles) { if (tiles.size > 12) tiles.clear(); tiles[index] = bmp }
        return bmp
    }

    // ---- Bedienung ----

    // Während eines Sprungs zeigt die Zeitleiste das Ziel, bis mpv dort spielt (kein Zurückspringen der Anzeige)
    private var seekTarget: Long? = null
    private var seekAt = 0L

    override fun seek(ms: Long) {
        val d = durationMs.takeIf { it > 0 } ?: knownDurationMs
        val t = if (d > 0) ms.coerceIn(0L, d) else ms.coerceAtLeast(0L)
        seekTarget = t; seekAt = System.currentTimeMillis()
        if (ended) { ended = false }
        mpv.command("seek", (t / 1000.0).toString(), "absolute")
    }

    override fun seekBy(delta: Long) = seek((seekTarget ?: positionMs) + delta)

    override fun shownPosition(): Long {
        val p = positionMs
        val t = seekTarget ?: return p
        if ((!seeking && kotlin.math.abs(p - t) < 1_500) || System.currentTimeMillis() - seekAt > 4_000) { seekTarget = null; return p }
        return t
    }

    override fun togglePause() {
        if (ended) { ended = false; seek(0) }
        mpv.set("pause", if (paused) "no" else "yes")
    }

    fun pause() = mpv.set("pause", "yes")

    override fun changeSpeed(v: Float) { speed = v; mpv.set("speed", v.toString()); tuner.speed(v) }

    override fun changeVolume(v: Int) {
        volume = v.coerceIn(0, 130)
        if (muted && volume > 0) toggleMute()
        mpv.set("volume", volume.toString())
        prefs.edit().putInt(VOL, volume).apply()
    }

    override fun toggleMute() { muted = !muted; mpv.set("mute", if (muted) "yes" else "no") }

    override fun toggleZoom() {
        zoom = !zoom
        mpv.set("panscan", if (zoom) "1.0" else "0.0")
        prefs.edit().putBoolean("rs-zoom", zoom).apply()
    }

    override fun selectAudio(index: Int) {
        val chosen = audioStreams.firstOrNull { it.index == index }
        graph.lang.learn(currentItem, chosen, subtitleStreams.firstOrNull { it.index == subIndex })
        if (playMethod == PlayMethod.TRANSCODE || audioMap[index] == null) { scope.launch { restart(index, subIndex) }; return }
        audioIndex = index
        applyTracks()
    }

    override fun selectSubtitle(index: Int) {
        val chosen = if (index >= 0) subtitleStreams.firstOrNull { it.index == index } else null
        graph.lang.learn(currentItem, audioStreams.firstOrNull { it.index == audioIndex }, chosen)
        val needServer = playMethod == PlayMethod.TRANSCODE && (chosen?.deliveryMethod == SubtitleDeliveryMethod.ENCODE || burned(source ?: return, subIndex))
        if (needServer || (index >= 0 && subMap[index] == null && local == null)) { scope.launch { restart(audioIndex, index) }; return }
        subIndex = index
        applyTracks()
    }

    data class SubHit(val id: String, val name: String, val meta: String, val exact: Boolean)

    override suspend fun searchSubtitles(lang: String): Result<List<SubHit>> = runCatching {
        val id = UUID.fromString(currentId)
        withContext(Dispatchers.IO) { api.subtitleApi.searchRemoteSubtitles(id, lang).content }
            .sortedWith(compareByDescending<org.jellyfin.sdk.model.api.RemoteSubtitleInfo> { it.isHashMatch == true }.thenByDescending { it.downloadCount ?: 0 })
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

    /** Untertitel laden, warten bis der Server ihn eingelesen hat, dann an derselben Stelle mit ihm weiter (Ton bleibt) */
    override suspend fun downloadSubtitle(hit: SubHit): Result<Unit> = runCatching {
        val id = UUID.fromString(currentId)
        suspend fun streams() = withContext(Dispatchers.IO) { api.userLibraryApi.getItem(itemId = id, userId = userId).content.mediaStreams.orEmpty() }
        val before = streams()
        withContext(Dispatchers.IO) { api.subtitleApi.downloadRemoteSubtitles(id, hit.id) }
        var now = before; var fresh: Int? = null
        repeat(20) { if (fresh == null) { delay(1_000); now = streams(); fresh = now.newSubtitle(before)?.index } }
        val idx = fresh ?: error("Geladen, aber der Server hat ihn noch nicht eingelesen – gleich noch einmal ins Menü schauen.")
        // die Nummern sind durch den neuen Untertitel weitergerutscht: dieselbe Tonspur unter ihrer neuen Nummer
        val playing = source?.mediaStreams.orEmpty().ifEmpty { before }
        restart(audio = audioIndex?.let { playing.sameIn(it, now) }, sub = idx)
        Unit
    }

    override fun changeQuality(q: Int) {
        quality = q
        val away = (graph.conn.state.value as? Connection.State.Online)?.kind == Connection.Kind.TAILSCALE
        graph.play.update { if (away) it.copy(qAway = q) else it.copy(qHome = q) }
        scope.launch { restart(audioIndex, subIndex) }
    }

    override fun qualities(): List<Quality> {
        val v = source?.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO }
        val w = v?.width ?: 1920; val h = v?.height ?: 1080
        val maxW = if (h > 0 && w * 9 < h * 16) h * 16 / 9 else w
        val maxH = when { maxW >= 3800 -> 2160; maxW >= 1900 -> 1080; maxW >= 1260 -> 720; maxW >= 620 -> 480; else -> 360 }
        val all = listOf(2160 to 80_000_000, 1080 to 40_000_000, 1080 to 20_000_000, 1080 to 10_000_000, 720 to 8_000_000, 720 to 4_000_000, 480 to 3_000_000, 480 to 1_500_000, 360 to 720_000)
        val away = (graph.conn.state.value as? Connection.State.Online)?.kind == Connection.Kind.TAILSCALE
        val auto = if (away) graph.bandwidth.measured()?.let { "Automatisch · Leitung ~${it / 1_000_000} Mbit/s" } ?: "Automatisch" else "Automatisch (zu Hause = Original)"
        return listOf(Quality(auto, 0), Quality("Original", -1)) + all.filter { it.first <= maxH }.map { (hh, b) ->
            Quality("${if (hh == 2160) "4K" else "${hh}p"} · ${if (b >= 1_000_000) "${b / 1_000_000} Mbit/s" else "${b / 1000} kbit/s"}", b)
        }
    }

    override fun info(): List<Pair<String, String>> {
        val src = source ?: return emptyList()
        val v = src.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO }
        val a = audioStreams.firstOrNull { it.index == audioIndex }
        return buildList {
            add("Wiedergabe" to if (local != null) "Vom Rechner (Download)" else when (playMethod) {
                PlayMethod.DIRECT_PLAY -> "Direkt"; PlayMethod.DIRECT_STREAM -> "Direkt (neu verpackt)"; PlayMethod.TRANSCODE -> "Umgewandelt vom Server"
            })
            src.container?.let { add("Format" to it.uppercase()) }
            v?.let { s ->
                add("Video" to listOfNotNull(s.codec?.uppercase(), if (s.width != null && s.height != null) "${s.width}×${s.height}" else null,
                    s.videoRangeType?.serialName?.takeIf { it != "SDR" && it != "Unknown" }, s.realFrameRate?.let { "%.3g fps".format(it) }).joinToString(" · "))
            }
            mpv.getString("hwdec-current")?.takeIf { it.isNotBlank() && it != "no" }?.let { add("Dekodierung" to "Grafikkarte ($it)") } ?: add("Dekodierung" to "Prozessor")
            if (renderer.frameMs > 0) add("Bildberechnung" to "%.1f ms je Bild".format(renderer.frameMs) + when (renderer.level?.level ?: 0) { 0 -> ""; 1 -> " · vereinfacht"; else -> " · vereinfacht, kleiner" })
            a?.let { s -> add("Ton" to (s.displayTitle?.replace(" - ", " · ") ?: listOfNotNull(s.language, s.codec?.uppercase(), s.channelLayout).joinToString(" · "))) }
            add("Untertitel" to (subtitleStreams.firstOrNull { it.index == subIndex }?.displayTitle ?: "Aus"))
            v?.videoRangeType?.serialName?.takeIf { it != "SDR" && it != "Unknown" }?.let { t ->
                add("HDR" to t.replace("DOVI", "Dolby Vision").replace("WithHDR10", " + HDR10").replace("WithSDR", "").replace("WithHLG", " + HLG") + " → für den Bildschirm umgerechnet")
            }
            src.bitrate?.let { add("Datenrate" to "%.1f Mbit/s".format(it / 1_000_000f)) }
            graph.bandwidth.measured()?.let { add("Leitung (Tailscale)" to "${it / 1_000_000} Mbit/s gemessen") }
            maxBitrate?.let { add("Begrenzt auf" to "${it / 1_000_000} Mbit/s" + if (quality == 0) " (automatisch)" else "") }
            src.path?.substringAfterLast('/')?.substringAfterLast('\\')?.takeIf { it.isNotBlank() }?.let { add(INFO_FILE to it) }
        }
    }

    private suspend fun restart(audio: Int?, sub: Int?, noDirect: Boolean = false) {
        val id = UUID.fromString(currentId)
        val pos = positionMs
        reportStopped()
        load(id, resume = false, atMs = pos, audio = audio, sub = sub, noDirect = noDirect)
    }

    override fun retry() { scope.launch { restart(audioIndex, subIndex) } }

    private fun onEnded() {
        if (intro) { scope.launch { nextIntroOrMain() }; return }
        if (ended) return
        ended = true
        updatePlaying()
        scope.launch { reportStopped(finished = true) }
    }

    private fun onError(code: Int) {
        Timber.w("mpv konnte nicht abspielen: %d", code)
        if (intro) { scope.launch { nextIntroOrMain() }; return }
        if (playMethod != PlayMethod.TRANSCODE && !triedTranscode && local == null) {
            triedTranscode = true
            scope.launch { restart(audioIndex, subIndex, noDirect = true) }
            return
        }
        error = "Wiedergabe fehlgeschlagen"
        buffering = false
    }

    /** unterwegs mit „Automatisch“: dreimal Nachladen in einer Minute → Grenze senken (wie am Handy) */
    private fun onStall() {
        val away = (graph.conn.state.value as? Connection.State.Online)?.kind == Connection.Kind.TAILSCALE
        if (!away || quality != 0 || lowered >= 3) return
        val now = System.currentTimeMillis()
        stalls.addLast(now)
        while (stalls.isNotEmpty() && now - stalls.first() > 60_000) stalls.removeFirst()
        if (stalls.size < 3) return
        stalls.clear(); lowered++
        graph.bandwidth.lower()
        scope.launch { restart(audioIndex, subIndex) }
    }

    // ---- Meldungen an den Server ----

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch { while (isActive) { delay(10_000); reportProgress() } }
    }

    private suspend fun reportStart() {
        val id = runCatching { UUID.fromString(currentId) }.getOrNull() ?: return
        runCatching {
            withContext(Dispatchers.IO) {
                api.playStateApi.reportPlaybackStart(
                    PlaybackStartInfo(
                        itemId = id, playMethod = playMethod, playSessionId = playSessionId, mediaSourceId = source?.id,
                        audioStreamIndex = audioIndex, subtitleStreamIndex = subIndex.takeIf { it >= 0 },
                        isPaused = paused, isMuted = muted, canSeek = true, positionTicks = pendingStartMs * 10_000L,
                        repeatMode = RepeatMode.REPEAT_NONE, playbackOrder = PlaybackOrder.DEFAULT,
                    ),
                )
            }
        }
    }

    private suspend fun reportProgress() {
        if (!startReported) return
        val id = runCatching { UUID.fromString(currentId) }.getOrNull() ?: return
        val pos = positionMs
        val sent = runCatching {
            withContext(Dispatchers.IO) {
                api.playStateApi.reportPlaybackProgress(
                    PlaybackProgressInfo(
                        itemId = id, playMethod = playMethod, playSessionId = playSessionId, mediaSourceId = source?.id,
                        audioStreamIndex = audioIndex, subtitleStreamIndex = subIndex.takeIf { it >= 0 },
                        isPaused = paused, isMuted = muted, canSeek = true, positionTicks = pos * 10_000L,
                        repeatMode = RepeatMode.REPEAT_NONE, playbackOrder = PlaybackOrder.DEFAULT,
                    ),
                )
            }
        }.isSuccess
        if (local != null) graph.offline.position(currentId, pos, false, sent)
    }

    private fun reportStopped(finished: Boolean = false) {
        if (!startReported) return
        startReported = false
        progressJob?.cancel()
        val pos = positionMs
        val dur = durationMs.takeIf { it > 0 } ?: knownDurationMs
        val idS = currentId
        val id = runCatching { UUID.fromString(idS) }.getOrNull() ?: return
        val seen = finished || (dur > 0 && pos > dur * 0.92)
        episodes = episodes.map { if (it.id == idS) it.copy(played = it.played || seen, progress = if (seen) null else (pos.toFloat() / dur.coerceAtLeast(1)).takeIf { p -> p > 0.01f }) else it }
        val fromDev = local != null
        val ps = playSessionId
        val ms = source?.id
        graph.scope.launch {
            val sent = runCatching {
                api.playStateApi.reportPlaybackStopped(PlaybackStopInfo(itemId = id, mediaSourceId = ms, positionTicks = pos * 10_000L, playSessionId = ps, failed = false))
                if (seen) api.playStateApi.markPlayedItem(itemId = id, userId = userId)
            }.isSuccess
            if (fromDev) graph.offline.position(idS, pos, seen, sent)
            if (seen && sent) graph.playChanged.value = System.currentTimeMillis()
        }
    }

    /** Player geht zu: Ende melden, mpv und Bildausgabe freigeben */
    fun release() {
        graph.preload.clear()
        mpv.set("pause", "yes")
        reportStopped()
        tuner.stop()
        renderer.stop()
        mpv.destroy()
    }

    companion object {
        private const val VOL = "rs-volume"
    }
}

/** Schlüssel der Dateizeile im Infofenster */
const val INFO_FILE = "Datei"
