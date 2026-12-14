package at.romeserver.nativ

import at.romeserver.nativ.data.releaseGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Releasegruppe aus Dateinamen: Radarr/Sonarr- und Szene-Schreibweise; Titel mit Bindestrich sind keine Gruppe */
class ReleaseGroupTest {
    @Test fun gruppen() {
        assertEquals("W4K", releaseGroup("/filme/Der Herr der Ringe Die Gefahrten (2001) [imdbid-tt0120737] - {Extended} [German DL][Bluray-2160p][DV HDR10][TrueHD Atmos 7.1][HEVC]-W4K.mkv"))
        assertEquals("SPARKS", releaseGroup("Film.2001.1080p.BluRay.x264-SPARKS.mkv"))
        assertEquals("WvF", releaseGroup("D:\\serien\\Show.S01E01.German.DL.1080p.WEB.h264-WvF.mkv"))
        assertEquals("GROUP", releaseGroup("Title [HEVC]-GROUP[rarbg].mkv"))
    }

    @Test fun keineGruppe() {
        assertNull(releaseGroup("Young Sheldon - S01E22 - Titel WEBDL-1080p.mkv"))
        assertNull(releaseGroup("Titel (2001) - 2160p.mkv"))
        assertNull(releaseGroup("Titel (2001) [Bluray-2160p].mkv"))
        assertNull(releaseGroup("Ant-Man.mkv"))
        assertNull(releaseGroup("X-Men (2000).mkv"))
        assertNull(releaseGroup(null))
    }
}
