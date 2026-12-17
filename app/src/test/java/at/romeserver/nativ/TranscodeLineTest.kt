package at.romeserver.nativ

import at.romeserver.nativ.data.TranscodeNow
import at.romeserver.nativ.data.transcodeLine
import org.junit.Assert.assertEquals
import org.junit.Test

/** Zeile unter umgewandelten Downloads: Faktor, Restzeit, Beschleunigung nur wenn bekannt */
class TranscodeLineTest {
    @Test fun adminMitQsv() {
        // 50-Min.-Folge, nach 60 s sind 40 % fertig → 20× Echtzeit, noch 1,5 Min.
        assertEquals("20× Echtzeit · noch 2 Min. · QSV", transcodeLine(TranscodeNow(40.0, 480f, "qsv", false), 60_000, 3_000_000))
    }

    @Test fun keinAdminZeigtKeineBeschleunigung() {
        assertEquals("3,8× Echtzeit · noch 36 Min.", transcodeLine(TranscodeNow(10.0, 89f, null, false), 240_000, 9_000_000))
    }

    @Test fun adminOhneHardware() {
        assertEquals("20× Echtzeit · noch 2 Min. · ohne Hardware", transcodeLine(TranscodeNow(40.0, 480f, "none", false), 60_000, 3_000_000))
    }

    @Test fun bildUebernommenOhneFortschritt() {
        assertEquals("Bild wird übernommen", transcodeLine(TranscodeNow(null, null, null, true), 5_000, 3_000_000))
    }
}
