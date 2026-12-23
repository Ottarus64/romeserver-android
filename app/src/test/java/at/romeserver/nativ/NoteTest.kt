package at.romeserver.nativ

import android.app.Notification
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import at.romeserver.nativ.data.*
import at.romeserver.nativ.note.Notes
import at.romeserver.nativ.note.Open
import at.romeserver.nativ.widget.WidgetTitle
import at.romeserver.nativ.widget.WidgetViews
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Benachrichtigungen und Widget: Texte, Knöpfe und wohin das Antippen führt */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class NoteTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private fun bmp(w: Int, h: Int, c: Int = 0xFF336699.toInt()) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }
    private fun Notification.t(k: String) = extras.getCharSequence(k)?.toString()

    @Test fun folge() {
        val n = Notes.build(ctx, NewsRepo.episode(NextEpisode("ab12", "s1", "Severance", 2, 4, "Woe's Hollow", 0, null, null)), "u1", bmp(320, 180), bmp(960, 540))
        assertEquals("Severance", n.t(Notification.EXTRA_TITLE)); assertEquals("S2:E4 · Woe's Hollow", n.t(Notification.EXTRA_TEXT))
        assertEquals(listOf("Abspielen"), n.actions.map { it.title.toString() })
        val i = shadowOf(n.contentIntent).savedIntent
        assertEquals("romeserver://app/folge/ab12?u=u1", i.data.toString())
        assertTrue(Links.route(i.data!!.path!!) is at.romeserver.nativ.ui.Route.Episode)
    }

    @Test fun antragMitGenehmigen() {
        val n = Notes.build(ctx, NewsRepo.wish(RsRequest(id = 7, titel = "Dune", von = RsVon("Anna"), jahr = "2026", tmdb = 9)), "u1", bmp(200, 300), null)
        assertEquals(listOf("Genehmigen"), n.actions.map { it.title.toString() })
        assertEquals(7, shadowOf(n.actions[0].actionIntent).savedIntent.getIntExtra("id", 0))
    }

    @Test fun zieleSindVerschieden() = assertNotEquals(Open.intent(ctx, "play/1", "u"), Open.intent(ctx, "folge/1", "u"))

    @Test fun widgetInAllenGroessen() {
        val a = at.romeserver.nativ.design.Palette.accent(null)
        val l = (1..3).map { WidgetTitle(ContinueItem("$it", "T$it", "noch 5 min", 0.4f), bmp(1080, 608), bmp(480, 270), bmp(640, 200, 0xFF000000.toInt()), a.fill, a.on, a.text, null) }
        val v = WidgetViews.all(ctx, l, "u")
        // muss durch die Prozessgrenze passen
        val p = android.os.Parcel.obtain(); v.writeToParcel(p, 0); assertTrue(p.dataSize() > 0); p.recycle()
        assertNotNull(v.apply(ctx, android.widget.FrameLayout(ctx)))
        // schwarzes Logo wird weiß
        val logo = WidgetViews.fit(ctx, l[0].logo!!, 176, 60)!!
        assertEquals(0xFFFFFFFF.toInt(), logo.getPixel(logo.width / 2, logo.height / 2))
    }
}
