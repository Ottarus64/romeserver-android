package at.romeserver.nativ

import at.romeserver.nativ.data.Connection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Adressen der beiden Wege: so, wie man sie eintippt, sollen sie funktionieren */
class ConnectionTest {
    @Test fun normalize() {
        assertEquals("http://192.168.68.50:8096", Connection.normalize("192.168.68.50"))
        assertEquals("http://192.168.68.50:8096", Connection.normalize(" 192.168.68.50:8096/ "))
        assertEquals("http://romeserver.tail4f2a.ts.net:8096", Connection.normalize("romeserver.tail4f2a.ts.net"))
        assertEquals("https://jf.example.at", Connection.normalize("https://jf.example.at/"))
        assertEquals("http://100.101.102.103:8920", Connection.normalize("http://100.101.102.103:8920"))
        assertNull(Connection.normalize("   "))
    }

    @Test fun lan() {
        assertTrue(Connection.isLan("192.168.68.50"))
        assertTrue(Connection.isLan("10.0.0.2"))
        assertTrue(Connection.isLan("nas.local"))
        // Tailscale (100.64.0.0/10) und Namen im Netz zählen als „unterwegs“
        assertFalse(Connection.isLan("100.101.102.103"))
        assertFalse(Connection.isLan("romeserver.tail4f2a.ts.net"))
    }
}
