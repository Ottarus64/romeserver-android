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
import at.romeserver.nativ.data.Detail
import at.romeserver.nativ.data.EpisodeCard
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.Meta
import at.romeserver.nativ.data.PersonCard
import at.romeserver.nativ.data.SeasonRef
import at.romeserver.nativ.data.SpotItem
import at.romeserver.nativ.feature.detail.DetailContent
import at.romeserver.nativ.feature.detail.DetailState
import at.romeserver.nativ.feature.merkliste.MerklisteContent
import at.romeserver.nativ.feature.merkliste.MerklisteState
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

    private val spot = listOf(
        SpotItem("s1", "Dune: Part Two", "img://12", null, listOf(Meta.Stars(8.2f), Meta.Critics(92), Meta.Text("2024"), Meta.Badge("12")), "Science-Fiction • Abenteuer"),
        SpotItem("s2", "Severance", "img://13", null, listOf(Meta.Stars(8.7f), Meta.Text("2 Staffeln"), Meta.Badge("16")), "Drama • Mystery"),
        SpotItem("s3", "Tenet", "img://14", null, emptyList(), null),
    )

    private val movie = Detail(
        id = "m1", kind = Kind.MOVIE, title = "You Can See Everything", backdropUrl = "img://20", logoUrl = null, posterUrl = "img://3",
        meta = listOf(Meta.Text("2026"), Meta.Text("2h 54m"), Meta.Stars(8.7f), Meta.Critics(97), Meta.Badge("12")),
        tagline = "Die Wahrheit hat ihren Preis.",
        overview = "34 Tage vor ihrer Inhaftierung lädt die berüchtigte Theranos-Gründerin Elizabeth Holmes ein skeptisches Filmteam ein, " +
            "jeden ihrer Schritte zu begleiten. Was als Rechtfertigung gedacht ist, wird zu einem Porträt über Ehrgeiz, Täuschung und " +
            "die Frage, wie viel man sehen kann, wenn man nur hinschaut.",
        genres = "Dokumentarfilm • Drama", progress = 0.42f, played = false, liked = true,
        people = listOf(PersonCard("p1", "Elizabeth Holmes", "sie selbst", "img://21"), PersonCard("p2", "Erin Lee Carr", "Regie", null), PersonCard("p3", "Billy Evans", "er selbst", "img://22")),
    )

    private val series = movie.copy(
        id = "x1", kind = Kind.SERIES, title = "Severance", meta = listOf(Meta.Text("2 Staffeln"), Meta.Stars(8.7f), Meta.Badge("16")),
        tagline = null, progress = null, liked = false,
        seasons = listOf(SeasonRef("se1", "Staffel 1"), SeasonRef("se2", "Staffel 2")), startSeason = 1,
    )

    private val eps = listOf(
        EpisodeCard("e1", "Hallo, Frau Cobel", "Folge 1", "Mark kehrt zur Arbeit zurück und findet sein Team verändert vor.", "img://23", "56m", null, true),
        EpisodeCard("e2", "Goodbye, Mrs. Selvig", "Folge 2", "Die Innies planen ihren nächsten Schritt.", "img://24", "49m", 0.6f, false),
        EpisodeCard("e3", "Who Is Alive?", "Folge 3", null, "img://25", "51m", null, false),
    )

    @Test fun detailMovie() = shot("07-detail-film") {
        DetailContent(DetailState(detail = movie, similar = sections[1].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun detailSeries() = shot("08-detail-serie") {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun detailLoading() = shot("09-detail-laedt") {
        DetailContent(DetailState(), "Tenet", "img://4", {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun merkliste() = shot("10-merkliste") {
        val cards = (3..14).map { card(it, listOf("Matrix", "Dark", "Tenet", "Severance", "Dune", "Arrival")[it % 6], "${1990 + it}") }
        MerklisteContent(MerklisteState(items = cards, loading = false), {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.MERKLISTE, true, {}) }
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-xxhdpi")
    fun player() = shot("11-player") {
        Box(Modifier.fillMaxSize()) {
            coil3.compose.AsyncImage(model = "img://20", contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            at.romeserver.nativ.player.Controls(
                at.romeserver.nativ.player.ControlsUi("Severance", "S2:E3 · Who Is Alive?", isPlaying = true, buffering = false, audioCount = 2, subtitleCount = 3, hasNext = true,
                    hasPrevious = true, hasEpisodes = true, hasChapters = true, chapterMarks = listOf(0.12f, 0.31f, 0.55f, 0.83f)),
                pos = 1_234_000, buf = 1_600_000, dur = 3_060_000, scrub = null, onScrub = {}, onScrubEnd = {}, zoom = false, onZoom = {},
                onMenu = {}, back = {}, onPlayPause = {}, onBack10 = {}, onFwd10 = {}, onNext = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-xxhdpi")
    fun playerEpisodes() = shot("12-player-folgen") {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            coil3.compose.AsyncImage(model = "img://21", contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            val eps = (1..9).map { n ->
                at.romeserver.nativ.player.EpisodeEntry("e$n", if (n <= 4) "s1" else "s2", if (n <= 4) "Staffel 1" else "Staffel 2", "S${if (n <= 4) 1 else 2}:E$n",
                    listOf("Hallo, Frau Cobel", "Goodbye, Mrs. Selvig", "Who Is Alive?", "Woe's Hollow", "Trojan's Horse")[n % 5], "img://${n + 3}", "${45 + n} Min.",
                    if (n == 6) 0.4f else null, n < 6)
            }
            at.romeserver.nativ.player.EpisodesList(eps, "e6") {}
        }
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-xxhdpi")
    fun playerMenu() = shot("13-player-menue") {
        Box(Modifier.fillMaxSize()) {
            coil3.compose.AsyncImage(model = "img://22", contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            at.romeserver.nativ.player.MenuList("Untertitel", listOf(
                Triple("Aus", false, {}), Triple("Deutsch - SRT", true, {}), Triple("Englisch - PGS", false, {}), Triple("Englisch (SDH) - SRT", false, {}),
            )) {}
        }
    }

    @Test fun home() = shot("01-start") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }

    @Test fun homeLoading() = shot("02-start-laedt") {
        HomeContent(HomeState(loading = true), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }

    @Test fun homeError() = shot("03-start-fehler") {
        HomeContent(HomeState(loading = false, error = "timeout"), "Romeo", {}, {}, {}, {})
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
