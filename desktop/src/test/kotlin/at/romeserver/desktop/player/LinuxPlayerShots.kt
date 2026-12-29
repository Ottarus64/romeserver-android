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
        val vorschlaege: Boolean = false,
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
        override val artKey = "x"
        override val artImage = "img://7"
        override suspend fun ideas(key: String) = if (!vorschlaege) emptyList() else (1..7).map { at.romeserver.nativ.data.MediaCard("i$it", listOf("Arrival", "Sicario", "Blade Runner 2049", "Prisoners", "Tenet", "Dune", "Dark")[it - 1], "${2012 + it}", "img://${it + 4}") }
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

    /** Szene eine Weile laufen lassen; [each] = Mausereignisse je Schritt */
    private fun androidx.compose.ui.ImageComposeScene.laufen(ms: Long, each: (Int) -> Unit = {}): ByteArray {
        val end = System.nanoTime() + ms * 1_000_000; var i = 0; var last = render(System.nanoTime())
        while (System.nanoTime() < end) { each(i++); Thread.sleep(16); last.close(); last = render(System.nanoTime()) }
        return org.jetbrains.skia.Bitmap().run { allocN32Pixels(last.width, last.height); last.readPixels(this); readPixels()!! }
    }
    /** wie viel im unteren Teil (Zeitleiste und Knöpfe) deutlich hell ist */
    private fun hell(px: ByteArray, w: Int, h: Int): Int { var n = 0; for (y in h * 3 / 4 until h) for (x in 0 until w) if ((px[(y * w + x) * 4].toInt() and 0xFF) > 190) n++; return n }

    /** Bedienung geht weg, auch wenn das Fenster dieselbe Mausstelle immer wieder meldet – und kommt bei echter Bewegung zurück */
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test fun controlsHide() {
        val w = 1280; val h = 720
        val scene = androidx.compose.ui.ImageComposeScene(w, h, androidx.compose.ui.unit.Density(1f)) { PlayerScreen(null, Fake(episodes = eps), {}) }
        try {
            fun move(x: Float) = scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, androidx.compose.ui.geometry.Offset(x, 300f))
            val an = hell(scene.laufen(700) { move(600f) }, w, h)
            // 3 s plus Ausblenden; auf einem ausgelasteten Rechner darf es länger dauern
            var aus = an; val bis = System.nanoTime() + 15_000_000_000
            while (aus >= an / 10 && System.nanoTime() < bis) aus = hell(scene.laufen(500) { move(600f) }, w, h)
            org.junit.Assert.assertTrue("an $an, aus $aus", an > 300 && aus < an / 10)
            val wieder = hell(scene.laufen(700) { move(600f + it * 4) }, w, h)
            org.junit.Assert.assertTrue("wieder da: $wieder", wieder > an / 2)
        } finally { scene.close() }
    }

    /** Verlassen: erst ganz schwarz, dann erst zurück */
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test fun leaveIsBlackFirst() {
        val w = 1280; val h = 720; var back = false
        val scene = androidx.compose.ui.ImageComposeScene(w, h, androidx.compose.ui.unit.Density(1f)) { PlayerScreen(null, Fake(episodes = eps), { back = true }) }
        try {
            scene.laufen(500)
            val at = androidx.compose.ui.geometry.Offset(44f, 44f)
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, at); scene.laufen(60)
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, at, button = androidx.compose.ui.input.pointer.PointerButton.Primary)
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, at, button = androidx.compose.ui.input.pointer.PointerButton.Primary)
            org.junit.Assert.assertFalse(back)
            val px = scene.laufen(500)
            org.junit.Assert.assertTrue("zurück gemeldet", back)
            org.junit.Assert.assertEquals("schwarz", 0, (0 until w * h).count { i -> (0..2).any { (px[i * 4 + it].toInt() and 0xFF) > 8 } })
        } finally { scene.close() }
    }

    @Test fun controls() = shot("l07-player") { PlayerScreen(null, Fake(episodes = eps), {}, shot = "BEDIENUNG") }
    @Test fun shuffle() = shot("l13-player-zufall") { PlayerScreen(null, Fake(episodes = eps, zufall = 1), {}, shot = "BEDIENUNG") }
    @Test fun episodes() = shot("l08-player-folgen") { PlayerScreen(null, Fake(episodes = eps), {}, shot = "EPISODES") }
    @Test fun subtitles() = shot("l09-player-untertitel") { PlayerScreen(null, Fake(episodes = eps), {}, shot = "SUBTITLES") }
    @Test fun info() = shot("l10-player-info") { PlayerScreen(null, Fake(episodes = eps), {}, shot = "INFO") }
    @Test fun skipIntro() = shot("l11-player-intro-ueberspringen") {
        PlayerScreen(null, Fake(episodes = eps, segments = listOf(Segment(org.jellyfin.sdk.model.api.MediaSegmentType.INTRO, 60_000, 150_000)), positionMs = 70_000), {})
    }
    // läuft noch: das Bild ist klein und die Bedienung weg, auch ohne Mausbewegung
    @Test fun nextUp() = shot("l12-player-naechste-folge") {
        PlayerScreen(null, Fake(episodes = eps, segments = listOf(Segment(org.jellyfin.sdk.model.api.MediaSegmentType.OUTRO, 2_900_000, 3_050_000)), positionMs = 2_950_000), {})
    }
    @Test fun nextUpSmall() = shot("l12b-player-naechste-folge-klein", w = 1366, h = 768) { PlayerScreen(null, Fake(episodes = eps, ended = true, zufall = 1), {}) }
    @Test fun movieEnd() = shot("l12c-player-film-ende") { PlayerScreen(null, Fake(ended = true, vorschlaege = true), {}) }
    @Test fun shuffleIntro() = shot("l14-player-zufall-start") {
        androidx.compose.foundation.layout.Box { PlayerScreen(null, Fake(), {}); at.romeserver.nativ.player.ShuffleIntro(at.romeserver.nativ.player.EndNext("e", "Woe’s Hollow", "Severance · S2:E4 · 50 min", eps[3].overview, null), 0.6f, onOther = {}) {} }
    }
}
