package at.romeserver.desktop.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.TrickplayInfoDto
import java.io.File

/**
 * Nur zum Prüfen am Rechner (`romeserver --play datei.mkv`): eine Datei ohne Server abspielen – Bild, Bedienung,
 * Tastatur, Vollbild und Tempo lassen sich so ohne Jellyfin testen.
 */
class FilePlayer(private val file: File) : PlayerModel {
    private val mpv = Mpv(mapOf("vo" to "libmpv", "config" to "no", "terminal" to "no", "osc" to "no", "idle" to "yes", "keep-open" to "yes", "hwdec" to "auto-safe")) { e ->
        when (e) {
            is MpvEvent.Property -> when (e.name) {
                "time-pos" -> (e.value as? Double)?.let { positionMs = (it * 1000).toLong() }
                "duration" -> (e.value as? Double)?.let { durationMs = (it * 1000).toLong() }
                "demuxer-cache-time" -> (e.value as? Double)?.let { bufferedMs = (it * 1000).toLong() }
                "pause" -> { paused = e.value == true; isPlaying = !paused }
                "eof-reached" -> ended = e.value == true
            }
            MpvEvent.PlaybackRestart -> buffering = false
            MpvEvent.VideoReconfig -> tuner.onVideo()
            else -> Unit
        }
    }
    private val renderer = MpvRenderer(mpv)
    private val tuner: PictureTuner = PictureTuner(mpv, renderer, null) { 0 }
    private var paused = false

    override val title = file.nameWithoutExtension
    override val subtitle: String? = "Datei"
    override val error: String? = null
    override var ended by mutableStateOf(false)
    override var isPlaying by mutableStateOf(false)
    override var buffering by mutableStateOf(true)
    override val quiet = false
    override val intro = false
    override val settled = true
    override val tracksVersion = 0
    override var speed by mutableStateOf(1f)
    override var volume by mutableStateOf(100)
    override var muted by mutableStateOf(false)
    override val episodes = emptyList<EpisodeEntry>()
    override val currentId = "datei"
    override val segments = emptyList<Segment>()
    override val chapters = emptyList<Chapter>()
    override val trick: TrickplayInfoDto? = null
    override val quality = -1
    override val maxBitrate: Int? = null
    override val knownDurationMs = 0L
    override val audioStreams = emptyList<MediaStream>()
    override val subtitleStreams = emptyList<MediaStream>()
    override val audioIndex: Int? = null
    override val subIndex = -1
    @Volatile override var positionMs = 0L
    @Volatile override var durationMs = 0L
    @Volatile override var bufferedMs = 0L
    override val fromDevice = true
    override val shuffle = 0
    override val next: EpisodeEntry? = null
    override val previous: EpisodeEntry? = null

    init {
        listOf("time-pos", "duration", "demuxer-cache-time").forEach { mpv.observe(it, LibMpv.FMT_DOUBLE) }
        listOf("pause", "eof-reached").forEach { mpv.observe(it, LibMpv.FMT_FLAG) }
    }

    fun begin() = Thread {
        if (renderer.start()) mpv.command("loadfile", file.absolutePath)
    }.start()

    fun release() { renderer.stop(); mpv.destroy() }

    override fun takeFrame() = renderer.take()
    override suspend fun awaitFrame() { renderer.frames.receive() }
    override fun resize(w: Int, h: Int) = renderer.resize(w, h)
    override fun shownPosition() = positionMs
    override fun seek(ms: Long) = mpv.command("seek", (ms / 1000.0).toString(), "absolute")
    override fun seekBy(delta: Long) = seek(positionMs + delta)
    override fun togglePause() = mpv.set("pause", if (paused) "no" else "yes")
    override fun changeSpeed(v: Float) { speed = v; mpv.set("speed", v.toString()) }
    override fun changeVolume(v: Int) { volume = v.coerceIn(0, 130); mpv.set("volume", volume.toString()) }
    override fun toggleMute() { muted = !muted; mpv.set("mute", if (muted) "yes" else "no") }
    override fun toggleZoom() = Unit
    override fun selectAudio(index: Int) = Unit
    override fun selectSubtitle(index: Int) = Unit
    override suspend fun searchSubtitles(lang: String) = Result.success(emptyList<LinuxPlayer.SubHit>())
    override suspend fun downloadSubtitle(hit: LinuxPlayer.SubHit) = Result.success(Unit)
    override fun changeQuality(q: Int) = Unit
    override fun qualities() = emptyList<Quality>()
    override fun info() = listOf("Datei" to file.name, "Dekodierung" to (mpv.getString("hwdec-current") ?: "?"), "Video" to (mpv.getString("video-codec") ?: "?"))
    override fun retry() = Unit
    override fun playEpisode(id: String, resume: Boolean) = Unit
    override fun playNext() = Unit
    override fun playPrevious() = Unit
    override suspend fun tile(index: Int): ImageBitmap? = null
}

/** Player-Seite für eine Datei (siehe [FilePlayer]) – mit Farben und Zurück wie in der App */
@androidx.compose.runtime.Composable
fun TestPlayer(file: File, close: () -> Unit) {
    val p = androidx.compose.runtime.remember { FilePlayer(file) }
    androidx.compose.runtime.DisposableEffect(p) { p.begin(); onDispose { p.release() } }
    at.romeserver.nativ.design.RsTheme(at.romeserver.nativ.design.RsColors.of(at.romeserver.nativ.design.Palette.accent("Stahlblau"), at.romeserver.nativ.design.Palette.ground("grau"))) {
        androidx.compose.runtime.CompositionLocalProvider(
            at.romeserver.nativ.platform.LocalBack provides at.romeserver.desktop.DesktopBack.handler,
        ) { at.romeserver.nativ.design.WideFrame { PlayerScreen(null, p, close) } }
    }
}
