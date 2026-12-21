package at.romeserver.nativ

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import at.romeserver.nativ.data.Legacy
import at.romeserver.nativ.data.SessionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Update aus der alten App: Datenbank genau wie die alte (Room, Schema 5) anlegen und die Übernahme prüfen */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LegacyTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun oldApp() {
        val f = ctx.getDatabasePath("jellyfin").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(f, null).use { d ->
            d.execSQL("CREATE TABLE IF NOT EXISTS `server` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `hostname` TEXT NOT NULL, `last_used_timestamp` INTEGER NOT NULL)")
            d.execSQL("CREATE TABLE IF NOT EXISTS `user` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `server_id` INTEGER NOT NULL, `user_id` TEXT NOT NULL, `access_token` TEXT, `last_login_timestamp` INTEGER NOT NULL, FOREIGN KEY(`server_id`) REFERENCES `server`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )")
            d.execSQL("INSERT INTO server VALUES (1, 'https://jf.example.at/', 200)")
            d.execSQL("INSERT INTO server VALUES (2, 'http://alt.example.at:8096', 100)")
            d.execSQL("INSERT INTO user VALUES (1, 1, 'aaaaaaaa-0000-0000-0000-000000000001', 'tokA', 50)")
            d.execSQL("INSERT INTO user VALUES (2, 1, 'aaaaaaaa-0000-0000-0000-000000000002', 'tokB', 90)")
            d.execSQL("INSERT INTO user VALUES (3, 2, 'aaaaaaaa-0000-0000-0000-000000000003', NULL, 300)") // abgemeldet
        }
        ctx.getSharedPreferences("romeserver_connection", Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", true).putString("local", "http://192.168.1.5:8096").putString("tailscale", "http://100.64.0.2:8096").commit()
        ctx.getSharedPreferences(ctx.packageName + "_preferences", Context.MODE_PRIVATE).edit().putString("x", "y").commit()
        File(ctx.filesDir, "MediaCache").apply { mkdirs(); File(this, "film.bin").writeText("x") }
    }

    @Test
    fun uebernimmtKontenUndRaeumtAuf() {
        oldApp()
        assertTrue(Legacy.run(ctx))
        val s = SessionStore(at.romeserver.nativ.droid.AndroidPlatform(ctx.applicationContext as android.app.Application))
        // nur Konten mit Token; aktuell = zuletzt benutzter Server, dort zuletzt angemeldet
        assertEquals(2, s.accounts.value.size)
        assertEquals("tokB", s.session.value?.token)
        assertEquals("https://jf.example.at", s.session.value?.server)
        assertEquals("aaaaaaaa-0000-0000-0000-000000000002", s.session.value?.userId)
        // Wege übernommen
        val c = ctx.getSharedPreferences("rs-conn", Context.MODE_PRIVATE)
        assertEquals("http://192.168.1.5:8096", c.getString("local", null))
        assertEquals("http://100.64.0.2:8096", c.getString("tailscale", null))
        // Reste weg
        assertFalse(ctx.getDatabasePath("jellyfin").exists())
        assertFalse(File(ctx.filesDir, "MediaCache").exists())
        // nur einmal
        assertFalse(Legacy.run(ctx))
        // Namen nachtragen lässt das aktuelle Konto stehen
        s.rename(s.accounts.value.first(), "Anna")
        assertEquals("tokB", s.session.value?.token)
        assertEquals("Anna", s.accounts.value.first().userName)
    }

    @Test
    fun ohneAlteAppPassiertNichts() {
        assertFalse(Legacy.run(ctx))
        assertTrue(SessionStore(at.romeserver.nativ.droid.AndroidPlatform(ctx.applicationContext as android.app.Application)).accounts.value.isEmpty())
    }
}
