package at.romeserver.nativ

import at.romeserver.nativ.update.WhatsNew
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Zu jedem großen Update (3.4, 3.5 …) gehört eine neue Übersicht – vergisst man sie, bleibt der Bau hier stehen */
class BigUpdateTest {
    private val version = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "VERSION") }.first { it.isFile }.readLines().first().trim()

    @Test fun uebersichtPasstZurNummer() = assertEquals("Neue Übersicht in update/WhatsNew.kt schreiben", version.split('.').take(2).joinToString("."), WhatsNew.ID)

    @Test fun introNenntSie() { assertTrue(WhatsNew.INTRO.contains(WhatsNew.ID)); assertTrue(WhatsNew.android.size >= 3 && WhatsNew.linux.size >= 3) }
}
