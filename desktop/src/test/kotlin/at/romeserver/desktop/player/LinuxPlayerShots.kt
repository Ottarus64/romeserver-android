package at.romeserver.desktop.player

import androidx.compose.ui.graphics.ImageBitmap
import at.romeserver.nativ.DesktopShots
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.TrickplayInfoDto
import org.junit.Test

private fun stream(i: Int, t: MediaStreamType, title: String) = MediaStream(
    type = t, index = i, displayTitle = title, isInterlaced = false, isDefault = i == 1, isForced = false, isHearingImpaired = false,
    isExternal = false, isTextSubtitleStream = t == MediaStreamType.SUBTITLE, supportsExternalStream = true,
)

/** Player am Rechner ohne Server und ohne Video: erfundener Player, ein Verlauf als Bild */
class LinuxPlayerShots : DesktopShots() {
    private class Fake(
        override val episodes: List<EpisodeEntry> = emptyList(),
        override val segments: List<Segment> = emptyList(),
        override val ended: Boolean = false,
        override val currentId: String = "e3",
        override val positionMs: Long = 1_234_000,
        val zufall: Int = 0,
    ) : PlayerModel {
        override val title = "Severance"
        override val subtitle = "S2:E3 · Who Is Alive?"
        override val error: String? = null
        override val isPlaying = true
        override val buffering = false
        override val quiet = false
        override val intro = false
        override val settled = true
        override val tracksVersion = 1
        override val speed = 1f
        override val volume = 80
        override val muted = false
        override val chapters = listOf(Chapter("Anfang", 0), Chapter("Lumon", 380_000), Chapter("Die Wahl", 1_700_000), Chapter("Abspann", 2_900_000))
        override val trick: TrickplayInfoDto? = null
        override val quality = 0
        override val maxBitrate: Int? = null
        override val knownDurationMs = 3_060_000L
        override val audioStreams = listOf(stream(1, MediaStreamType.AUDIO, "Deutsch - Dolby Digital+ - 5.1 - Standard"), stream(2, MediaStreamType.AUDIO, "Englisch - Dolby Atmos - 7.1"))
        override val subtitleStreams = listOf(stream(3, MediaStreamType.SUBTITLE, "Deutsch - SRT"), stream(4, MediaStreamType.SUBTITLE, "Englisch - PGS"), stream(5, MediaStreamType.SUBTITLE, "Englisch (SDH) - SRT"))
        override val audioIndex: Int? = 1
        override val subIndex = 3
        override val durationMs = 3_060_000L
        override val bufferedMs = 1_600_000L
        override val fromDevice = false
        override val shuffle = zufall
        override val next: EpisodeEntry? get() = episodes.getOrNull(episodes.indexOfFirst { it.id == currentId } + 1)
        override val previous: EpisodeEntry? get() = episodes.getOrNull(episodes.indexOfFirst { it.id == currentId } - 1)
        private var sent = false
        override fun takeFrame(): org.jetbrains.skia.Image? = if (sent) null else { sent = true; frame() }
        override suspend fun awaitFrame() { if (sent) kotlinx.coroutines.awaitCancellation() }
        override fun resize(w: Int, h: Int) = Unit
        override fun shownPosition() = positionMs
        override fun seek(ms: Long) = Unit
        override fun seekBy(delta: Long) = Unit
        override fun togglePause() = Unit
        override fun changeSpeed(v: Float) = Unit
        override fun changeVolume(v: Int) = Unit
        override fun toggleMute() = Unit
        override fun toggleZoom() = Unit
        override fun selectAudio(index: Int) = Unit
        override fun selectSubtitle(index: Int) = Unit
        override suspend fun searchSubtitles(lang: String) = Result.success(emptyList<LinuxPlayer.SubHit>())
        override suspend fun downloadSubtitle(hit: LinuxPlayer.SubHit) = Result.success(Unit)
        override fun changeQuality(q: Int) = Unit
        override fun qualities() = listOf(Quality("Automatisch (zu Hause = Original)", 0), Quality("Original", -1), Quality("4K · 80 Mbit/s", 80_000_000), Quality("1080p · 20 Mbit/s", 20_000_000))
        override fun info() = listOf("Wiedergabe" to "Direkt", "Format" to "MKV", "Video" to "HEVC · 3840×2160 · HDR10 · 23.976 fps", "Dekodierung" to "Grafikkarte (vaapi)", "Ton" to "Deutsch · Dolby Digital+ · 5.1", "Untertitel" to "Deutsch - SRT", INFO_FILE to "Severance.S02E03.Who.Is.Alive.2160p.ATVP.WEB-DL.DDP5.1.HDR.H.265-FLUX.mkv")
        override fun retry() = Unit
        override fun playEpisode(id: String, resume: Boolean) = Unit
        override fun playNext() = Unit
        override fun playPrevious() = Unit
        override suspend fun tile(index: Int): ImageBitmap? = null

        /** ruhiger Verlauf statt eines echten Videobilds */
        private fun frame(): org.jetbrains.skia.Image {
            val w = 480; val h = 270
            val px = ByteArray(w * h * 4)
            for (y in 0 until h) for (x in 0 until w) {
                val o = (y * w + x) * 4
                px[o] = (40 + 60 * x / w).toByte(); px[o + 1] = (60 + 40 * y / h).toByte(); px[o + 2] = (70 + 50 * (x + y) / (w + h)).toByte(); px[o + 3] = -1
            }
            return org.jetbrains.skia.Image.makeRaster(org.jetbrains.skia.ImageInfo(w, h, org.jetbrains.skia.ColorType.RGBA_8888, org.jetbrains.skia.ColorAlphaType.OPAQUE), px, w * 4)
        }
    }


    private val eps = (1..9).map { n ->
        EpisodeEntry(
            "e$n", if (n <= 4) "s1" else "s2", if (n <= 4) "Staffel 1" else "Staffel 2", "S${if (n <= 4) 1 else 2}:E$n",
            listOf("Hallo, Frau Cobel", "Goodbye, Mrs. Selvig", "Who Is Alive?", "Woe's Hollow", "Trojan's Horse", "Attila", "Chikhai Bardo", "Sweet Vitriol", "The After Hours")[n - 1],
            "img://${n + 20}", "${44 + n} min", if (n == 3) 0.4f else null, n < 3, rating = 8f + n / 10f,
            overview = "Mark und seine Kollegen stellen sich den Folgen ihres Aufstands, drinnen wie draußen.",
        )
    }

    @Test fun controls() = shot("l07-player") { PlayerScreen(null, Fake(episodes = eps), {}, shot = "BEDIENUNG") }
    @Test fun shuffle() = shot("l13-player-zufall") { PlayerScreen(null, Fake(episodes = eps, zufall = 1), {}, shot = "BEDIENUNG") }
    @Test fun episodes() = shot("l08-player-folgen") { PlayerScreen(null, Fake(episodes = eps), {}, shot = "EPISODES") }
    @Test fun subtitles() = shot("l09-player-untertitel") { PlayerScreen(null, Fake(episodes = eps), {}, shot = "SUBTITLES") }
    @Test fun info() = shot("l10-player-info") { PlayerScreen(null, Fake(episodes = eps), {}, shot = "INFO") }
    @Test fun skipIntro() = shot("l11-player-intro-ueberspringen") {
        PlayerScreen(null, Fake(episodes = eps, segments = listOf(Segment(org.jellyfin.sdk.model.api.MediaSegmentType.INTRO, 60_000, 150_000)), positionMs = 70_000), {})
    }
    @Test fun nextUp() = shot("l12-player-naechste-folge") { PlayerScreen(null, Fake(episodes = eps, ended = true), {}) }
}
