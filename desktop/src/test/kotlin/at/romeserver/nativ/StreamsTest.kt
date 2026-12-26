package at.romeserver.nativ

import at.romeserver.nativ.player.fileIndex
import at.romeserver.nativ.player.newSubtitle
import at.romeserver.nativ.player.sameIn
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Ein heruntergeladener Untertitel verschiebt alle Nummern – die Tonspur muss trotzdem dieselbe bleiben */
class StreamsTest {
    private fun s(i: Int, t: MediaStreamType, lang: String? = null, ext: Boolean = false, path: String? = null) = kotlinx.serialization.json.Json.decodeFromString<MediaStream>(
        """{"Index":$i,"Type":"${t.serialName}","Language":${lang?.let { "\"$it\"" }},"IsExternal":$ext,"Path":${path?.let { "\"$it\"" }},
        "IsInterlaced":false,"IsDefault":false,"IsForced":false,"IsHearingImpaired":false,"IsTextSubtitleStream":false,"SupportsExternalStream":false,
        "VideoRange":"Unknown","VideoRangeType":"Unknown","AudioSpatialFormat":"None"}""",
    )

    private val vorher = listOf(s(0, MediaStreamType.VIDEO), s(1, MediaStreamType.AUDIO, "ger"), s(2, MediaStreamType.AUDIO, "eng"), s(3, MediaStreamType.SUBTITLE, "ger"))
    private val nachher = listOf(
        s(0, MediaStreamType.SUBTITLE, "eng", true, "/a.eng.srt"), s(1, MediaStreamType.VIDEO), s(2, MediaStreamType.AUDIO, "ger"), s(3, MediaStreamType.AUDIO, "eng"), s(4, MediaStreamType.SUBTITLE, "ger"),
    )

    @Test fun tonspurBleibt() {
        assertEquals(2, vorher.sameIn(1, nachher)); assertEquals("ger", nachher[2].language)
        assertEquals(3, vorher.sameIn(2, nachher)); assertEquals(4, vorher.sameIn(3, nachher))
    }

    @Test fun platzInDerDatei() {
        assertEquals(1, nachher.fileIndex(2)); assertEquals(3, nachher.fileIndex(4)); assertNull(nachher.fileIndex(0)); assertEquals(1, vorher.fileIndex(1))
    }

    @Test fun neuerUntertitelGefunden() {
        assertEquals(0, nachher.newSubtitle(vorher)?.index)
        // schon ein eigener da: der zweite ist der neue, auch wenn er weiter vorn einsortiert wird
        val zwei = listOf(s(0, MediaStreamType.SUBTITLE, "eng", true, "/a.0.srt")) + nachher.map { it.copy(index = it.index + 1) }
        assertEquals(0, zwei.newSubtitle(nachher)?.index); assertEquals(1, nachher.sameIn(0, zwei)); assertEquals(3, nachher.sameIn(2, zwei))
        assertNull(nachher.newSubtitle(nachher))
    }
}
