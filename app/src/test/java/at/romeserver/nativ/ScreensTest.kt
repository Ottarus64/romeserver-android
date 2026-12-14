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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import at.romeserver.nativ.data.HomeSection
import at.romeserver.nativ.data.EpisodeInfo
import at.romeserver.nativ.data.MediaInfo
import at.romeserver.nativ.data.ExtLink
import at.romeserver.nativ.data.TrackChoice
import at.romeserver.nativ.feature.detail.EpView
import at.romeserver.nativ.feature.episode.EpisodeContent
import at.romeserver.nativ.feature.episode.EpisodeState
import at.romeserver.nativ.data.CardStyle
import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.LookPrefs
import at.romeserver.nativ.data.MoodMode
import at.romeserver.nativ.design.Mood
import at.romeserver.nativ.design.Palette
import at.romeserver.nativ.design.RsColors
import at.romeserver.nativ.feature.library.LibraryContent
import at.romeserver.nativ.feature.library.LibraryState
import at.romeserver.nativ.feature.settings.SettingsContent
import at.romeserver.nativ.feature.settings.ConnUi
import at.romeserver.nativ.ui.ConnectionPill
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

    /** wie in der bisherigen App eingestellt: Stahlblau auf Grau */
    private val stahl = RsColors.of(Palette.accent("Stahlblau"), Palette.ground("grau"))

    private fun shot(name: String, colors: RsColors = stahl, act: () -> Unit = {}, content: @Composable () -> Unit) {
        rule.setContent {
            // Spotlight steht still, damit das Foto ruhig wird (Fortschritt fest bei 40 %)
            androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalAutoPlay provides false) {
                RsTheme(colors) { Box(Modifier.fillMaxSize().background(Rs.colors.bg)) { content() } }
            }
        }
        rule.waitForIdle()
        act()
        rule.waitForIdle()
        Thread.sleep(300)
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(System.getProperty("rs.shots") ?: "build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun card(i: Int, title: String, sub: String?, progress: Float? = null, played: Boolean = false, unplayed: Int? = null, playable: Boolean = false) =
        MediaCard(id = "c$i", title = title, subtitle = sub, imageUrl = "img://$i", progress = progress, played = played, unplayed = unplayed, playable = playable)

    private val sections = listOf(
        HomeSection("library", "Meine Medien", CardStyle.LIBRARY, listOf(card(30, "Filme", null), card(31, "Serien", null), card(32, "Dokus", null))),
        HomeSection("resume", "Weiterschauen", CardStyle.WIDE, listOf(
            card(0, "Breaking Bad", "S1:E2 · Die Katze ist im Sack", 0.35f, playable = true),
            card(1, "Vikings", "S1:E3 · Der Zorn der Nordmänner", 0.7f, playable = true),
            card(2, "Tenet", "2020", 0.2f, playable = true),
        )),
        HomeSection("latm", "Kürzlich hinzugefügte Filme", CardStyle.POSTER, listOf(
            card(3, "You Can See Everything", "2026"), card(4, "Tenet", "2020", played = true), card(5, "Die Rückkehr der Jedi-Ritter", "1983"),
            card(6, "Matrix", "1999"),
        ), more = "latm"),
        HomeSection("lats", "Kürzlich hinzugefügte Serien", CardStyle.POSTER, listOf(
            card(7, "South Park", "1997 – heute", unplayed = 12), card(8, "Severance", "2022 – heute", unplayed = 3), card(9, "Dark", "2017 – 2020", played = true),
        )),
        HomeSection("imdb", "Bestenliste", CardStyle.RANK, listOf(
            card(10, "Die Verurteilten", "1994"), card(11, "Der Pate", "1972"), card(12, "The Dark Knight", "2008"),
        ), caption = "IMDb Top 250"),
    )

    private val spot = listOf(
        SpotItem("s1", "Dune: Part Two", "img://12", null, listOf(Meta.Stars(8.2f), Meta.Critics(92), Meta.Text("2024"), Meta.Badge("12")), "Science-Fiction • Abenteuer"),
        SpotItem("s2", "Severance", "img://13", null, listOf(Meta.Stars(8.7f), Meta.Text("2 Staffeln"), Meta.Badge("16")), "Drama • Mystery"),
        SpotItem("s3", "Tenet", "img://14", null, emptyList(), null),
    )

    private val movie = Detail(
        id = "m1", kind = Kind.MOVIE, title = "You Can See Everything", backdropUrl = "img://20", logoUrl = null, posterUrl = "img://3",
        meta = listOf(Meta.Text("2026"), Meta.Text("2h 54m"), Meta.Stars(8.7f), Meta.Critics(97)),
        tagline = "Die Wahrheit hat ihren Preis.",
        media = MediaInfo(listOf(
            "res" to "4K", "hdr" to "Dolby Vision", "video" to "HEVC 10 Bit", "audio" to "Dolby TrueHD Atmos 7.1",
            "lang" to "DE · EN", "subs" to "UT DE · EN", "rate" to "58,9 Mbit/s", "size" to "48,2 GB",
        )),
        overview = "34 Tage vor ihrer Inhaftierung lädt die berüchtigte Theranos-Gründerin Elizabeth Holmes ein skeptisches Filmteam ein, " +
            "jeden ihrer Schritte zu begleiten. Was als Rechtfertigung gedacht ist, wird zu einem Porträt über Ehrgeiz, Täuschung und " +
            "die Frage, wie viel man sehen kann, wenn man nur hinschaut.",
        genres = "Dokumentarfilm • Drama", progress = 0.42f, played = false, liked = true,
        people = listOf(PersonCard("p1", "Elizabeth Holmes", "sie selbst", "img://21"), PersonCard("p2", "Erin Lee Carr", "Regie", null), PersonCard("p3", "Billy Evans", "er selbst", "img://22")),
    )

    private val series = movie.copy(
        id = "x1", kind = Kind.SERIES, title = "Severance", meta = listOf(Meta.Text("2022 - heute"), Meta.Stars(8.7f)),
        tagline = null, progress = null, liked = false,
        seasons = listOf(
            SeasonRef("se1", "Staffel 1", "img://26", unplayed = 0, played = true, year = 2022, rating = 8.6f, count = 9),
            SeasonRef("se2", "Staffel 2", "img://27", unplayed = 7, year = 2025, rating = 8.7f, count = 10,
                overview = "Mark und seine Kollegen stellen sich den Folgen ihres Aufstands – drinnen wie draußen.",
                imdbUrl = "https://www.imdb.com/title/tt11280740/episodes/?season=2"),
        ),
        startSeason = 1,
        airTime = "Läuft freitags um 09:00",
        links = listOf(ExtLink("IMDb", "x"), ExtLink("TVDB", "x"), ExtLink("TMDB", "x"), ExtLink("Trakt", "x")),
    )

    private val eps = listOf(
        EpisodeCard("e1", "Hallo, Frau Cobel", "Folge 1", "Mark kehrt zur Arbeit zurück und findet sein Team verändert vor.", "img://23", "56m", null, true, rating = 8.4f, index = 1, minutes = 56, seasonId = "se2"),
        EpisodeCard("e2", "Goodbye, Mrs. Selvig", "Folge 2", "Die Innies planen ihren nächsten Schritt, während draußen jemand Verdacht schöpft.", "img://24", "49m", 0.6f, false, rating = 8.1f, index = 2, minutes = 49, seasonId = "se2"),
        EpisodeCard("e3", "Who Is Alive?", "Folge 3", null, "img://25", "51m", null, false, index = 3, minutes = 51, seasonId = "se2"),
    )

    private val episode = movie.copy(
        id = "e2", kind = Kind.EPISODE, title = "Goodbye, Mrs. Selvig", progress = 0.6f, played = false, liked = false, tagline = null,
        overview = "Die Innies planen ihren nächsten Schritt, während draußen jemand Verdacht schöpft. Mark trifft eine Entscheidung, die alles verändert.",
        media = MediaInfo(listOf(
            "res" to "4K", "hdr" to "Dolby Vision", "video" to "HEVC 10 Bit", "audio" to "Dolby Digital+ 5.1",
            "lang" to "DE · EN", "subs" to "UT DE · EN", "rate" to "18,4 Mbit/s", "size" to "6,1 GB",
        )),
        ep = EpisodeInfo(
            seriesId = "x1", seriesName = "Severance", seasonId = "se2", seasonName = "Staffel 2", code = "S02E02", still = "img://24", clock = "49:12",
            date = "24.01.2025", minutes = 49, rating = 8.1f, quality = "4K", positionMs = 1_800_000, runtimeMs = 2_952_000,
            tech = listOf("4K", "Dolby Vision", "HEVC", "DD+", "5.1", "18,4 Mbps", "UT", "6,1 GB"),
            audio = listOf(TrackChoice(1, "Deutsch - Dolby Digital+ - 5.1 - Standard"), TrackChoice(2, "Englisch - Dolby Digital+ - 5.1")),
            subs = listOf(TrackChoice(3, "Deutsch - SRT"), TrackChoice(4, "Englisch - SRT")), audioDefault = 1, subDefault = -1,
        ),
    )

    @Test fun detailMovie() = shot("07-detail-film") {
        DetailContent(DetailState(detail = movie, similar = sections[1].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun detailSeries() = shot("08-detail-serie") {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    /** Farbstimmung aus erfundenen Bildpunkten: kühles Blau (wie Attack on Titan) und warmes Gold (wie Kill Bill) */
    private fun moodOf(vararg rgb: Int): RsColors {
        val px = rgb.flatMap { c -> List(60) { k -> Mood.Px((c shr 16 and 255) + k % 7 - 3, (c shr 8 and 255) + k % 5 - 2, (c and 255) + k % 3 - 1, 1.0) } }
        return stahl.withMood(Mood.of(px))
    }

    @Test fun detailMoodBlue() = shot("14-detail-stimmung-blau", moodOf(0x1E3A5A, 0x2E5A84, 0x0E1620, 0x6A8AA8)) {
        DetailContent(DetailState(detail = movie.copy(backdropUrl = "img://5"), similar = sections[2].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun detailMoodGold() = shot("15-detail-stimmung-gold", moodOf(0xC8961E, 0x8A5A10, 0x1A1208, 0xE8C860)) {
        DetailContent(DetailState(detail = series.copy(backdropUrl = "img://4"), season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun settings() = shot("16-einstellungen") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), "Romeo", "http://192.168.68.50:8096", null, JellyfinRepo.DEFAULT, {}, {}, {}, {})
    }

    @Test fun settingsTerrakotta() = shot("17-einstellungen-terrakotta", RsColors.of(Palette.accent("Terrakotta"), Palette.ground("schwarz"))) {
        SettingsContent(LookPrefs(accent = "Terrakotta", ground = "schwarz", mood = MoodMode.UEBERALL), "Romeo", "http://192.168.68.50:8096", null, JellyfinRepo.DEFAULT, {}, {}, {}, {})
    }

    @Test fun library() = shot("18-bibliothek") {
        val cards = (3..17).map { card(it, listOf("Matrix", "Dark", "Tenet", "Severance", "Dune", "Arrival")[it % 6], "${1990 + it}", played = it % 4 == 0) }
        LibraryContent("Filme", LibraryState(items = cards, loading = false), {}, {}, {})
    }

    // weiter unten: Poster-, Serien- und Bestenliste
    @Test fun homeLower() = shot("19-start-unten", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 200f), center.copy(y = top + 100f), 400) }
    }) {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }

    @Test fun detailSeriesList() = shot("20-detail-serie-liste") {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps), view = EpView.LISTE), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    // halb hinunter: Sendezeit, Links, Staffelkopf und Folgenreihe
    @Test fun detailSeriesMid() = shot("26-detail-serie-staffel", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 150f), center.copy(y = bottom - 150f - height * 0.55f), 700) }
    }) {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps), similar = sections[2].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun detailSeriesListMid() = shot("27-detail-serie-liste-staffel", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 150f), center.copy(y = bottom - 150f - height * 0.55f), 700) }
    }) {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps), view = EpView.LISTE), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun detailSeriesLower() = shot("21-detail-serie-folgen", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 150f), center.copy(y = top + 150f), 500) }
    }) {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps), similar = sections[2].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun seasonSheet() = shot("22-staffelwahl") {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {}, seasonSheet = true)
    }

    /** Folge als Blatt über der Serienseite (wie in der App: Grund abgedunkelt) */
    @Composable
    private fun overSeries(content: @Composable () -> Unit) {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {})
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)))
        content()
    }

    @Test fun episodePage() = shot("23-folge", moodOf(0x1E3A5A, 0x2E5A84, 0x0E1620, 0x6A8AA8)) {
        overSeries { EpisodeContent(EpisodeState(detail = episode, all = eps), "", "img://24", {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
    }

    @Test fun episodeLong() = shot("24-folge-lang") {
        val long = episode.copy(overview = episode.overview + " " + episode.overview + " " + episode.overview)
        overSeries { EpisodeContent(EpisodeState(detail = long, all = eps), "", "img://24", {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
    }

    @Test fun episodeLoading() = shot("25-folge-laedt") {
        overSeries { EpisodeContent(EpisodeState(), "Goodbye, Mrs. Selvig", "img://24", {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
    }

    @Test fun settingsConnection() = shot("28-einstellungen-verbindung") {
        SettingsContent(
            LookPrefs(accent = "Stahlblau"), "Romeo", "http://192.168.68.50:8096", null, JellyfinRepo.DEFAULT, {}, {}, {}, {},
            conn = ConnUi(
                status = "Über Tailscale · 84 ms", kind = 2, local = "192.168.68.50:8096", tailscale = "romeserver.tail4f2a.ts.net:8096",
                testLocal = false to "keine Antwort", testTailscale = true to "erreichbar · 84 ms · Romeserver",
            ),
        )
    }

    @Test fun connectionPill() = shot("29-hinweis-tailscale") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize()) { ConnectionPill("Über Tailscale verbunden", 2, Modifier.align(Alignment.TopCenter)) }
    }

    @Test fun splash() = shot("30-startbild") {
        at.romeserver.nativ.design.SplashFrame(ring = 1f, tri = 1f, word = 1f, glow = 1f)
    }

    @Test fun splashBuilding() = shot("31-startbild-aufbau") {
        at.romeserver.nativ.design.SplashFrame(ring = 0.8f, tri = 0.35f, word = 0.2f, glow = 0.5f)
    }

    @Test fun offline() = shot("32-offline") {
        HomeContent(HomeState(loading = false, error = "keine Antwort", offline = true, twoWays = true), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }

    @Test fun offlineWithContent() = shot("33-offline-mit-inhalt") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false, offline = true), "Romeo", {}, {}, {}, {})
    }

    @Test fun detailMedia() = shot("34-detail-medieninfo", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 150f), center.copy(y = bottom - 150f - height * 0.6f), 700) }
    }) {
        DetailContent(DetailState(detail = movie, similar = sections[2].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    private fun settingsWith(update: at.romeserver.nativ.update.UpdateState = at.romeserver.nativ.update.UpdateState.Idle) = @Composable {
        SettingsContent(
            LookPrefs(accent = "Stahlblau"), "Romeo", "http://192.168.68.50:8096", null, JellyfinRepo.DEFAULT, {}, {}, {}, {},
            play = at.romeserver.nativ.data.PlaySettings(skipIntro = at.romeserver.nativ.data.SkipMode.AUTO, subBg = 35), update = update,
        )
    }

    private val rel = at.romeserver.nativ.update.Release(
        "0.1.21", "x", 11_400_000, "2026-12-14", listOf("Startbild, Offline-Seite und kleinere App", "Folgenseite schlicht, Medieninfo", "Qualität unterwegs automatisch"),
    )

    @Test fun updateAvailable() = shot("35-update-verfuegbar", content = settingsWith(at.romeserver.nativ.update.UpdateState.Available(rel)))

    @Test fun updateLoading() = shot("36-update-laedt", content = settingsWith(at.romeserver.nativ.update.UpdateState.Downloading(rel, 0.42f)))

    @Test fun settingsPlay() = shot("37-einstellungen-abspielen", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 100f), center.copy(y = top + 100f), 900) }
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 100f), center.copy(y = bottom - 100f - height * 0.5f), 900) }
    }, content = settingsWith())

    @Test fun settingsSubs() = shot("38-einstellungen-untertitel", act = {
        repeat(3) { rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 100f), center.copy(y = top + 100f), 900) } }
    }, content = settingsWith())

    @Test fun detailLoading() = shot("09-detail-laedt") {
        DetailContent(DetailState(), "Tenet", "img://4", {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun merkliste() = shot("10-merkliste") {
        val cards = (3..14).map { card(it, listOf("Matrix", "Dark", "Tenet", "Severance", "Dune", "Arrival")[it % 6], "${1990 + it}") }
        MerklisteContent(MerklisteState(items = cards, loading = false), {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.MERKLISTE, true, {}) }
    }

    private val rndPick = at.romeserver.nativ.data.RandomItem(
        id = "r1", title = "Arrival", kind = Kind.MOVIE, year = 2016, rating = 7.9f, extent = "1 Std 56 Min", official = "12",
        genres = listOf("Science-Fiction", "Drama", "Mystery"),
        overview = "Als weltweit zwölf rätselhafte Raumschiffe landen, soll die Sprachwissenschaftlerin Louise Banks herausfinden, " +
            "ob die Besucher in friedlicher Absicht gekommen sind – und stößt dabei auf eine Sprache, die alles verändert.",
        posterUrl = "img://5", backdropUrl = "img://20", logoUrl = null,
    )

    @Test fun randomFilter() = shot("40-zufall-auswahl") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
        at.romeserver.nativ.feature.random.RandomContent(
            at.romeserver.nativ.feature.random.RandomUi(
                prefs = at.romeserver.nativ.data.RandomPrefs(type = "Movie", decade = "2010"),
                genres = listOf("Abenteuer", "Action", "Animation", "Dokumentarfilm", "Drama", "Komödie", "Krimi", "Science-Fiction"),
            ),
            {}, {}, {}, {}, {}, {},
        )
    }

    @Test fun randomResult() = shot("41-zufall-treffer") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
        at.romeserver.nativ.feature.random.RandomContent(
            at.romeserver.nativ.feature.random.RandomUi(
                page = at.romeserver.nativ.feature.random.RndPage.RESULT, pick = rndPick,
                reel = listOf("img://3", "img://4", "img://6", "img://7", "img://8"), roll = 1,
            ),
            {}, {}, {}, {}, {}, {},
        )
    }

    /** Romeserver-Intro läuft: keine Zeitleiste, nur der Hinweis */
    @Test
    @Config(qualifiers = "w915dp-h412dp-xxhdpi")
    fun playerIntro() = shot("39-player-intro") {
        Box(Modifier.fillMaxSize()) {
            coil3.compose.AsyncImage(model = "img://20", contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            at.romeserver.nativ.player.Controls(
                at.romeserver.nativ.player.ControlsUi("You Can See Everything", "Romeserver-Intro", isPlaying = true, buffering = false, audioCount = 1, subtitleCount = 0, hasNext = false, intro = true),
                pos = 4_000, buf = 9_000, dur = 12_000, scrub = null, onScrub = {}, onScrubEnd = {},
                onMenu = {}, back = {}, onPlayPause = {}, onBack10 = {}, onFwd10 = {}, onNext = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-xxhdpi")
    fun player() = shot("11-player") {
        Box(Modifier.fillMaxSize()) {
            coil3.compose.AsyncImage(model = "img://20", contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            at.romeserver.nativ.player.Controls(
                at.romeserver.nativ.player.ControlsUi("Severance", "S2:E3 · Who Is Alive?", isPlaying = true, buffering = false, audioCount = 2, subtitleCount = 3, hasNext = true,
                    hasPrevious = true, hasEpisodes = true, hasChapters = true, chapterMarks = listOf(0.12f, 0.31f, 0.55f, 0.83f)),
                pos = 1_234_000, buf = 1_600_000, dur = 3_060_000, scrub = null, onScrub = {}, onScrubEnd = {},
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
                    if (n == 6) 0.4f else null, n < 6, rating = 7.6f + n * 0.1f,
                    overview = "Mark und seine Kollegen stellen sich den Folgen ihres Aufstands, drinnen wie draußen. Helly ringt mit einer Entscheidung.")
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
        // Platzhalter statt echter Adresse – das Repository ist öffentlich
        LoginContent(LoginState(server = "192.168.1.5:8096"), {}, {}, {}, {})
    }

    @Test fun loginError() = shot("06-anmelden-fehler") {
        LoginContent(LoginState(server = "192.168.1.5", user = "benutzer", password = "x", error = "Server nicht gefunden.\nhttp://192.168.1.5:8096: keine Antwort (Zeitüberschreitung)\nhttp://192.168.1.5: Verbindung abgelehnt / nicht erreichbar\nhttps://192.168.1.5: kein HTTPS"), {}, {}, {}, {})
    }
}
