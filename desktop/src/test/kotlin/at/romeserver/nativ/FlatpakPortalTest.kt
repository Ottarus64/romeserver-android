package at.romeserver.nativ

import at.romeserver.desktop.FlatpakPortal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Meldungen des Flatpak-Portals, wie GIO sie ausgibt */
class FlatpakPortalTest {
    @Test fun laeuft() = FlatpakPortal.parse("({'n_ops': <uint32 2>, 'op': <uint32 0>, 'progress': <uint32 40>, 'status': <uint32 0>},)").let {
        assertEquals(0, it.status); assertEquals(40, it.percent); assertNull(it.error)
    }
    @Test fun nichtsZuTun() = assertEquals(1, FlatpakPortal.parse("({'status': <uint32 1>},)").status)
    @Test fun fehlerMitHochkomma() = FlatpakPortal.parse("({'status': <uint32 3>, 'error': <'x.Failed'>, 'error_message': <\"Can't pull\">},)").let {
        assertEquals(3, it.status); assertEquals("Can't pull", it.error); assertEquals("x.Failed", it.kind)
    }
}
