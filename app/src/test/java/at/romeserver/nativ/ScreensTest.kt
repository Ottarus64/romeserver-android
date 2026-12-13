package at.romeserver.nativ

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import at.romeserver.nativ.data.HomeSection
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsTheme
import at.romeserver.nativ.feature.home.HomeContent
import at.romeserver.nativ.feature.home.HomeState
import at.romeserver.nativ.feature.login.LoginContent
import at.romeserver.nativ.feature.login.LoginState
import at.romeserver.nativ.ui.BottomBar
import at.romeserver.nativ.ui.Tab
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.test.FakeImageLoaderEngine
import coil3.asImage
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Bildschirmfotos ohne Gerät: Robolectric zeichnet die echten Compose-Bildschirme (native Grafik).
 * Die Bilder landen in build/shots und werden in CI als Artefakt hochgeladen – so sehe ich jede Änderung, bevor sie aufs Handy kommt.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi", application = android.app.Application::class)
@OptIn(ExperimentalCoilApi::class)
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    private val palette = listOf(0xFF5B6B7A, 0xFF8A5A44, 0xFF3F5D4A, 0xFF6A4F7A, 0xFF7A6A3F, 0xFF44627A, 0xFF7A4450, 0xFF4F6F6F).map { it.toInt() }

    @Before
    fun images() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val engine = FakeImageLoaderEngine.Builder().apply {
            (0 until 40).forEach { i -> intercept("img://$i", fakeImage(palette[i % palette.size], palette[(i + 3) % palette.size]).asImage()) }
        }.default(fakeImage(0xFF333333.toInt(), 0xFF222222.toInt()).asImage()).build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ctx).components { add(engine) }.build())
    }

    /** Platzhalter-Bild mit sanftem Verlauf (sieht auf dem Foto eher nach Poster aus als eine flache Fläche) */
    private fun fakeImage(a: Int, b: Int): Bitmap {
        val bmp = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888)
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 400f, 600f, a, b, Shader.TileMode.CLAMP) }
        Canvas(bmp).drawRect(0f, 0f, 400f, 600f, p)
        return bmp
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent {
            RsTheme { Box(Modifier.fillMaxSize().background(Rs.colors.bg)) { content() } }
        }
        rule.waitForIdle()
        Thread.sleep(300)
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(System.getProperty("rs.shots") ?: "build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun card(i: Int, title: String, sub: String?, progress: Float? = null) =
        MediaCard(id = "c$i", title = title, subtitle = sub, imageUrl = "img://$i", progress = progress)

    private val sections = listOf(
        HomeSection("resume", "Weiterschauen", true, listOf(
            card(0, "Breaking Bad", "S1:E2 · Die Katze ist im Sack", 0.35f),
            card(1, "Vikings", "S1:E3 · Der Zorn der Nordmänner", 0.7f),
            card(2, "Tenet", "2020", 0.2f),
        )),
        HomeSection("movies", "Kürzlich hinzugefügte Filme", false, listOf(
            card(3, "You Can See Everything", "2026"), card(4, "Tenet", "2020"), card(5, "Die Rückkehr der Jedi-Ritter", "1983"),
            card(6, "Matrix", "1999"),
        )),
        HomeSection("series", "Kürzlich hinzugefügte Serien", false, listOf(
            card(7, "South Park", "1997"), card(8, "Severance", "2022"), card(9, "Dark", "2017"),
        )),
    )

    @Test fun home() = shot("01-start") {
        HomeContent(HomeState(sections = sections, loading = false), "Romeo", {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }

    @Test fun homeLoading() = shot("02-start-laedt") {
        HomeContent(HomeState(loading = true), "Romeo", {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }

    @Test fun homeError() = shot("03-start-fehler") {
        HomeContent(HomeState(loading = false, error = "timeout"), "Romeo", {}, {}, {})
    }

    @Test fun barMerkliste() = shot("04-leiste-merkliste") {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.MERKLISTE, true, {}) }
    }

    @Test fun login() = shot("05-anmelden") {
        LoginContent(LoginState(server = "romeserver.at"), {}, {}, {}, {})
    }

    @Test fun loginError() = shot("06-anmelden-fehler") {
        LoginContent(LoginState(server = "romeserver.at", user = "romeo", password = "x", error = "Server nicht gefunden.\nhttp://192.168.1.5:8096: keine Antwort (Zeitüberschreitung)\nhttp://192.168.1.5: Verbindung abgelehnt / nicht erreichbar\nhttps://192.168.1.5: kein HTTPS"), {}, {}, {}, {})
    }
}
