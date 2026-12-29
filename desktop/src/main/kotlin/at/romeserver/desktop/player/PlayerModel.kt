package at.romeserver.desktop.player

import androidx.compose.ui.graphics.ImageBitmap
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.TrickplayInfoDto

/**
 * Was die Player-Oberfläche vom Player braucht. Der echte ist [LinuxPlayer] (Jellyfin + mpv); für die Bildschirmfotos
 * gibt es einen erfundenen – so lässt sich die Bedienung ohne Server und ohne Video fotografieren.
 */
interface PlayerModel {
    val title: String
    val subtitle: String?
    val error: String?
    val ended: Boolean
    val isPlaying: Boolean
    val buffering: Boolean
    val quiet: Boolean
    val intro: Boolean
    val settled: Boolean
    val tracksVersion: Int
    val speed: Float
    val volume: Int
    val muted: Boolean
    val episodes: List<EpisodeEntry>
    val currentId: String
    val segments: List<Segment>
    val chapters: List<Chapter>
    val trick: TrickplayInfoDto?
    val quality: Int
    val maxBitrate: Int?
    val knownDurationMs: Long
    val audioStreams: List<MediaStream>
    val subtitleStreams: List<MediaStream>
    val audioIndex: Int?
    val subIndex: Int
    val positionMs: Long
    val durationMs: Long
    val bufferedMs: Long
    val fromDevice: Boolean
    val shuffle: Int
    val next: EpisodeEntry?
    val previous: EpisodeEntry?
    /** Seitenverhältnis des Bildes und ob es die Fläche füllt (für das kleine Bild am Ende) */
    val videoAspect: Float get() = 16f / 9f
    val filled: Boolean get() = false
    /** Kennung und Bild des Titels, bei Folgen der Serie */
    val artKey: String? get() = null
    val artImage: String? get() = null
    /** Vorschläge nach einem Film oder der letzten Folge */
    suspend fun ideas(key: String): List<at.romeserver.nativ.data.MediaCard> = emptyList()
    /** Zufall: andere Folge ziehen */
    fun reroll() = Unit

    /** neuestes Bild abholen (gehört danach dem Aufrufer); null = nichts Neues */
    fun takeFrame(): org.jetbrains.skia.Image?
    /** wartet auf das nächste Bild */
    suspend fun awaitFrame()
    /** Größe der Bildfläche in Bildpunkten */
    fun resize(w: Int, h: Int)

    fun shownPosition(): Long
    fun seek(ms: Long)
    fun seekBy(delta: Long)
    fun togglePause()
    fun changeSpeed(v: Float)
    fun changeVolume(v: Int)
    fun toggleMute()
    fun toggleZoom()
    fun selectAudio(index: Int)
    fun selectSubtitle(index: Int)
    suspend fun searchSubtitles(lang: String): Result<List<LinuxPlayer.SubHit>>
    suspend fun downloadSubtitle(hit: LinuxPlayer.SubHit): Result<Unit>
    fun changeQuality(q: Int)
    fun qualities(): List<Quality>
    fun info(): List<Pair<String, String>>
    fun retry()
    fun playEpisode(id: String, resume: Boolean = true)
    fun playNext()
    fun playPrevious()
    suspend fun tile(index: Int): ImageBitmap?
}
