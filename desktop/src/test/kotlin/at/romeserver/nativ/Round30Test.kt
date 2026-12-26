package at.romeserver.nativ

import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.data.MetaChange
import at.romeserver.nativ.data.SettingsSync
import at.romeserver.nativ.data.SyncValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Regeln hinter Abgleich, Bildtausch und Filmbildern */
class Round30Test {
    private val vorgabe = mapOf("accent" to "Terrakotta", "ground" to "grau")

    @Test fun ersterAbgleichBewahrtEingestelltes() {
        val hier = SettingsSync.stamp(mapOf("accent" to "Blau", "ground" to "grau"), null, vorgabe, 500)
        assertEquals(1L, hier.getValue("accent").t); assertEquals(0L, hier.getValue("ground").t)
        // das andere Gerät stand auf Vorgaben, war aber zuerst da
        val m = SettingsSync.merge(hier, mapOf("accent" to SyncValue("Terrakotta", 0), "ground" to SyncValue("schwarz", 1)))
        assertEquals("Blau", m.getValue("accent").v); assertEquals("schwarz", m.getValue("ground").v)
    }

    @Test fun juengsteAenderungGilt() {
        val alt = mapOf("accent" to SyncValue("Blau", 100), "ground" to SyncValue("grau", 100))
        val hier = SettingsSync.stamp(mapOf("accent" to "Rot", "ground" to "grau"), alt, vorgabe, 900)
        assertEquals(SyncValue("Rot", 900), hier.getValue("accent")); assertEquals(100L, hier.getValue("ground").t)
        val m = SettingsSync.merge(hier, mapOf("accent" to SyncValue("Grün", 500), "ground" to SyncValue("schwarz", 600)))
        assertEquals("Rot", m.getValue("accent").v); assertEquals("schwarz", m.getValue("ground").v)
    }

    @Test fun neuesBildTauschtNurSeineKennung() {
        val id = "0f3a1b2c-0000-1111-2222-333344445555"
        val m = MetaChange(id.replace("-", ""), mapOf("Primary" to "neu", "Backdrop" to "neuB"))
        val c = MediaCard(id, "Film", imageUrl = "http://s/Items/$id/Images/Primary?maxWidth=420&tag=alt&quality=90", backdropUrl = "http://s/Items/$id/Images/Backdrop?tag=altB", logoUrl = "http://s/Items/$id/Images/Logo?tag=l", kind = Kind.MOVIE)
        val n = m.card(c)
        assertEquals("http://s/Items/$id/Images/Primary?maxWidth=420&tag=neu&quality=90", n.imageUrl)
        assertEquals("http://s/Items/$id/Images/Backdrop?tag=neuB", n.backdropUrl); assertEquals(c.logoUrl, n.logoUrl)
        val fremd = c.copy(imageUrl = "http://s/Items/anderes/Images/Primary?tag=alt")
        assertEquals(fremd.imageUrl, m.card(fremd).imageUrl); assertNull(m.url(null))
    }

    @Test fun filmbildNaheDerStelle() {
        val k = listOf(0L to "a", 100L to "b", 200L to null, 300L to "d")
        assertEquals(1, JellyfinRepo.frameAt(k, 150)); assertEquals(1, JellyfinRepo.frameAt(k, 250)); assertEquals(3, JellyfinRepo.frameAt(k, 999))
        // am Anfang nicht das Studio-Zeichen; ohne Kapitelbilder nichts
        assertEquals(1, JellyfinRepo.frameAt(k, 5)); assertNull(JellyfinRepo.frameAt(listOf(0L to null, 100L to null), 150)); assertNull(JellyfinRepo.frameAt(emptyList(), 1))
    }
}
