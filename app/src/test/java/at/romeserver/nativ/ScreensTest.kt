package at.romeserver.nativ

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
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
            "lang" to "DE · EN", "subs" to "UT DE · EN", "rate" to "58,9 Mbit/s", "size" to "48,2 GB", "group" to "W4K",
        )),
        overview = "34 Tage vor ihrer Inhaftierung lädt die berüchtigte Theranos-Gründerin Elizabeth Holmes ein skeptisches Filmteam ein, " +
            "jeden ihrer Schritte zu begleiten. Was als Rechtfertigung gedacht ist, wird zu einem Porträt über Ehrgeiz, Täuschung und " +
            "die Frage, wie viel man sehen kann, wenn man nur hinschaut.",
        genres = "Dokumentarfilm • Drama", progress = 0.42f, played = false, liked = true, remainMin = 64,
        people = listOf(PersonCard("p1", "Elizabeth Holmes", "sie selbst", "img://21"), PersonCard("p2", "Erin Lee Carr", "Regie", null), PersonCard("p3", "Billy Evans", "er selbst", "img://22")),
    )

    private val series = movie.copy(
        id = "x1", kind = Kind.SERIES, title = "Severance", meta = listOf(Meta.Text("2022 - heute"), Meta.Stars(8.7f)),
        tagline = null, progress = 0.6f, liked = false, seen = 12, total = 20, nextLabel = "S2:E3", remainMin = 14,
        seasons = listOf(
            SeasonRef("se1", "Staffel 1", "img://26", unplayed = 0, played = true, year = 2022, rating = 8.6f, count = 9),
            SeasonRef("se2", "Staffel 2", "img://27", unplayed = 7, year = 2025, rating = 8.7f, count = 10,
                overview = "Mark und seine Kollegen stellen sich den Folgen ihres Aufstands – drinnen wie draußen.",
                imdbUrl = "https://www.imdb.com/title/tt11280740/episodes/?season=2"),
        ),
        startSeason = 1,
        airTime = "Läuft freitags um 09:00",
        links = listOf(ExtLink("Seerr", "seerr:serie:1"), ExtLink("IMDb", "x"), ExtLink("TVDB", "x"), ExtLink("TMDB", "x"), ExtLink("Trakt", "x")),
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
            "lang" to "DE · EN", "subs" to "UT DE · EN", "rate" to "18,4 Mbit/s", "size" to "6,1 GB", "group" to "FLUX",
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

    private val accts = listOf(
        at.romeserver.nativ.feature.settings.AccountUi("Romeo", "192.168.68.50:8096", true, "a"),
        at.romeserver.nativ.feature.settings.AccountUi("Anna", "192.168.68.50:8096", false, "b"),
    )

    @Test fun settings() = shot("16-einstellungen") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {},
            conn = ConnUi(status = "Im Heimnetz · 12 ms", kind = 1),
            lang = at.romeserver.nativ.player.LangMemory.Prefs(listOf(at.romeserver.nativ.player.LangMemory.Rule("eng", "eng"), at.romeserver.nativ.player.LangMemory.Rule("deu", "none")), true, 12))
    }

    /** Profilwechsel mitten im Ablauf: altes Profil gleitet weg, neues federt herein, Ring läuft */
    @Test fun profileSwitch() = shot("68-profilwechsel") {
        Box(Modifier.fillMaxSize()) { at.romeserver.nativ.ui.SwitchCurtainFrame("Romeo", null, "Anna", null, 1f, 0.85f, 0.6f, 0f) }
    }

    @Test fun settingsUsers() = shot("67-einstellungen-konto") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "konto", onRights = {})
    }

    @Test fun settingsPlay() = shot("65-einstellungen-wiedergabe") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "wiedergabe")
    }

    @Test fun settingsLang() = shot("66-einstellungen-sprache") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "sprache",
            lang = at.romeserver.nativ.player.LangMemory.Prefs(listOf(at.romeserver.nativ.player.LangMemory.Rule("eng", "eng"), at.romeserver.nativ.player.LangMemory.Rule("deu", "none"), at.romeserver.nativ.player.LangMemory.Rule("jpn", "deu")), true, 12))
    }

    @Test fun settingsTerrakotta() = shot("17-einstellungen-terrakotta", RsColors.of(Palette.accent("Terrakotta"), Palette.ground("schwarz"))) {
        SettingsContent(LookPrefs(accent = "Terrakotta", ground = "schwarz", mood = MoodMode.UEBERALL), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "aussehen")
    }

    @Test fun library() = shot("18-bibliothek") {
        val cards = (3..17).map { card(it, listOf("Matrix", "Dark", "Tenet", "Severance", "Dune", "Arrival")[it % 6], "${1990 + it}", played = it % 4 == 0) }
        LibraryContent("Filme", LibraryState(items = cards, loading = false), {}, {}, {})
    }

    // weiter unten: Poster-, Serien- und Bestenliste
    @Test fun homeLower() = shot("19-start-unten", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 200f), center.copy(y = top + 100f), 400) }
    }) {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {}, soon = reqs.take(3))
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
            LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "verbindung",
            conn = ConnUi(
                status = "Über Tailscale · 84 ms", kind = 2, local = "192.168.68.50:8096", tailscale = "romeserver.tail4f2a.ts.net:8096",
                testLocal = false to "keine Antwort", testTailscale = true to "erreichbar · 84 ms · Romeserver",
            ),
        )
    }

    @Test fun connectionPill() = shot("29-hinweis-tailscale") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize()) { ConnectionPill("Tailscale", 2, Modifier.align(Alignment.TopCenter)) }
    }

    // sicher offline, obwohl vorhin Reihen geladen waren: das Offline-Bild mit den Downloads statt veralteter Reihen
    @Test fun homeOfflineMitReihen() = shot("79-start-offline-statt-reihen") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false, offline = true, offlineView = true, twoWays = true, downloads = 3), "Romeo", {}, {}, {}, {})
    }

    // Staffelkopf mit Gesehen-Knopf (gesehen = grün) und Zufall nur aus Ungesehenem (Punkt)
    @Test fun seenRepair() = shot("80-staffel-gesehen-zufall") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(Rs.colors.bg).padding(top = 40.dp)) {
            at.romeserver.nativ.feature.detail.SeasonHead(
                at.romeserver.nativ.data.SeasonRef("s1", "Staffel 1", played = true, unplayed = 0, year = 1997, count = 13),
                many = true, episodes = 13, view = at.romeserver.nativ.feature.detail.EpView.REIHE, onPick = {}, onView = {}, onShuffle = {}, onLink = {}, onPlayed = {},
            )
            Box(Modifier.padding(top = 24.dp))
            at.romeserver.nativ.feature.detail.SeasonHead(
                at.romeserver.nativ.data.SeasonRef("s2", "Staffel 2", unplayed = 18, year = 1998, count = 18),
                many = true, episodes = 18, view = at.romeserver.nativ.feature.detail.EpView.REIHE, onPick = {}, onView = {}, onShuffle = {}, onLink = {}, onPlayed = {},
                shuffleUnseen = true, onShuffleMode = {},
            )
        }
    }

    // alle drei Meldungen untereinander (Heimnetz, Tailscale, Server weg)
    @Test fun connectionPills() = shot("29b-hinweise-alle") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(Rs.colors.bg), horizontalAlignment = Alignment.CenterHorizontally) {
            ConnectionPill("Heimnetz", 1)
            ConnectionPill("Tailscale", 2)
            ConnectionPill("Server nicht erreichbar", 3)
            ConnectionPill("Kein Netz", 3)
        }
    }

    @Test fun splash() = shot("30-startbild") {
        at.romeserver.nativ.design.SplashFrame(ring = 1f, tri = 1f, word = 1f, glow = 1f)
    }

    // vor der Schrift-Animation: vom Schriftzug darf nichts zu sehen sein
    @Test fun splashNoWord() = shot("32-startbild-vor-schrift") {
        at.romeserver.nativ.design.SplashFrame(ring = 1f, tri = 1f, word = 0f, glow = 1f)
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
            LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "app",
            play = at.romeserver.nativ.data.PlaySettings(skipIntro = at.romeserver.nativ.data.SkipMode.AUTO, subBg = 35), update = update,
        )
    }

    private val rel = at.romeserver.nativ.update.Release(
        "0.1.21", "x", 11_400_000, "2026-12-14", listOf("Startbild, Offline-Seite und kleinere App", "Folgenseite schlicht, Medieninfo", "Qualität unterwegs automatisch"),
    )

    @Test fun updateAvailable() = shot("35-update-verfuegbar", content = settingsWith(at.romeserver.nativ.update.UpdateState.Available(rel)))

    @Test fun updateLoading() = shot("36-update-laedt", content = settingsWith(at.romeserver.nativ.update.UpdateState.Downloading(rel, 0.42f)))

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

    // ---- Anfragen, Downloads, Kalender, Suche, Person ----
    private fun si(n: Int, t: String, art: String = "film", st: String = "", y: String = "2024", r: Double = 7.4) =
        at.romeserver.nativ.data.SeerrItem(art = art, tmdb = 1000 + n, titel = t, jahr = y, poster = "img://${n % 14 + 3}", hinter = "img://${n % 6 + 20}", status = st, bewertung = r, stimmen = 900)
    private val seerrRow = listOf(si(1, "Dune: Part Three"), si(2, "The Bear", "serie", "verfuegbar"), si(3, "Sinners", st = "wartet"), si(4, "Andor", "serie"), si(5, "Weapons", st = "laedt"), si(6, "Severance", "serie"))
    private val reqs = listOf(
        at.romeserver.nativ.data.RsRequest(1, "film", "Sinners", "2025", "img://5", "img://20", eigen = true, status = "laedt", von = at.romeserver.nativ.data.RsVon("Romeo"), wann = System.currentTimeMillis() - 2 * 86400_000L, tmdb = 1),
        at.romeserver.nativ.data.RsRequest(2, "serie", "The Last of Us", "2023", "img://7", "img://21", eigen = true, status = "demnaechst", erscheint = System.currentTimeMillis() + 9 * 86400_000L, staffeln = listOf(2), von = at.romeserver.nativ.data.RsVon("Romeo"), wann = System.currentTimeMillis() - 5 * 3600_000L, tmdb = 2),
        at.romeserver.nativ.data.RsRequest(3, "film", "Weapons", "2025", "img://9", "img://22", eigen = false, status = "wartet", von = at.romeserver.nativ.data.RsVon("Anna"), wann = System.currentTimeMillis() - 40 * 60_000L, tmdb = 3),
        at.romeserver.nativ.data.RsRequest(4, "serie", "Andor", "2022", "img://11", "img://23", eigen = true, status = "verfuegbar", staffeln = listOf(1, 2), von = at.romeserver.nativ.data.RsVon("Romeo"), wann = System.currentTimeMillis() - 12 * 86400_000L, tmdb = 4),
    )
    private val rsMe = at.romeserver.nativ.data.RsMe(id = "u", name = "Romeo", admin = true, rechte = at.romeserver.nativ.data.RsRechte("alle", true, true, true, true), v = 7,
        dienste = at.romeserver.nativ.data.RsDienste(true, true, true, true), kategorien = listOf("filme", "serien"))

    private val reihen = listOf(
        at.romeserver.nativ.feature.requests.LibraryGaps.Reihe(10, "Dune", "img://4", "img://20", listOf(si(511, "Dune").copy(jf = "a"), si(512, "Dune: Part Two").copy(jf = "b"), si(513, "Dune: Part Three"))),
        at.romeserver.nativ.feature.requests.LibraryGaps.Reihe(11, "John Wick", "img://6", "img://21", listOf(si(521, "John Wick").copy(jf = "a"), si(522, "Kapitel 2").copy(jf = "b"), si(523, "Kapitel 3"), si(524, "Kapitel 4", st = "angefragt"), si(525, "Ballerina"), si(526, "Kapitel 5"), si(527, "Kapitel 6"))),
    )
    private val tasteItems = (0 until 15).map { at.romeserver.nativ.data.TasteItem(if (it % 3 == 2) "serie" else "film", 700 + it, listOf("Dune", "Arrival", "Severance", "Heat", "Alien", "Andor", "Sicario", "Prisoners", "The Bear", "Drive", "Her", "Dark", "Blade Runner", "Zodiac", "Fargo")[it], 2015, "img://${it % 14 + 3}") }
    private val reqState = at.romeserver.nativ.feature.requests.RequestsState(
        me = rsMe, req = at.romeserver.nativ.data.RsRequests(reqs, 1, 4, alle = true, entscheiden = true, zahl = at.romeserver.nativ.data.RsZahl(4, 1, 2, 1)),
        trending = seerrRow.map { it.copy(status = "") } + seerrRow.map { it.copy(tmdb = it.tmdb + 70) }, kino = seerrRow.reversed(), tvbald = seerrRow,
        genres = at.romeserver.nativ.data.SeerrGenres(
            listOf(at.romeserver.nativ.data.SeerrGenre(28, "Action", "img://20"), at.romeserver.nativ.data.SeerrGenre(35, "Komödie", "img://21"), at.romeserver.nativ.data.SeerrGenre(18, "Drama", "img://22")),
            listOf(at.romeserver.nativ.data.SeerrGenre(18, "Drama", "img://23"), at.romeserver.nativ.data.SeerrGenre(10765, "Sci-Fi & Fantasy", "img://20")),
        ),
        fy = at.romeserver.nativ.feature.requests.ForYou.Result(
            seerrRow.drop(2), "Aus dem, was du schaust",
            listOf(at.romeserver.nativ.feature.requests.ForYou.Because("Dune", "film", seerrRow.reversed())),
            at.romeserver.nativ.feature.requests.ForYou.TopGenre(878, "Science-Fiction", "gf-878", seerrRow),
            seerrRow.drop(2).associate { (it.art + it.tmdb) to "Severance" },
        ),
        activeDownloads = 2,
        rankFilme = (1..10).map { si(it + 200, listOf("Dune: Part Three", "Sinners", "Weapons", "Nosferatu", "Conclave", "Anora", "Flow", "Wicked", "Gladiator II", "The Brutalist")[it - 1], st = if (it == 3) "verfuegbar" else "") },
        rankSerien = seerrRow,
        soon = listOf(
            at.romeserver.nativ.data.CalEntry("e1", Kind.EPISODE, "Severance", "S3:E1 · Hallo, Ms. Cobel", "img://24", java.time.LocalDate.now()),
            at.romeserver.nativ.data.CalEntry("e2", Kind.EPISODE, "The Bear", "S4:E5", "img://23", java.time.LocalDate.now().plusDays(1)),
            at.romeserver.nativ.data.CalEntry("r1", Kind.OTHER, "Dune: Part Three", "Angefragter Film", "img://20", java.time.LocalDate.now().plusDays(9), tmdb = 9, art = "film", status = "demnaechst"),
        ),
        top = seerrRow.map { it.copy(status = "", stimmen = 4000) }.reversed(),
        topFilme = seerrRow.map { it.copy(status = "", stimmen = 9000, bewertung = 8.4, art = "film") },
        topSerien = seerrRow.reversed().map { it.copy(status = "", stimmen = 4000, bewertung = 8.6, art = "serie") },
        pick = si(301, "Pluribus", "serie", y = "2025", r = 8.1).copy(genres = listOf(18, 10765), text = "Die unglücklichste Frau der Welt soll die Welt vor dem Glück retten. Eine Serie vom Schöpfer von „Breaking Bad“ – leise, seltsam und sehr komisch."),
        pickWhy = "Gerade angesagt – und passt zu „Severance“",
        name = "Romeo Beispiel",
        dl = listOf(at.romeserver.nativ.data.DlEntry(id = "d1", titel = "Sinners", tmdb = 1, zustand = "laedt", prozent = 63.0, eta = 720)),
        arrived = listOf(reqs[3]),
        gaps = at.romeserver.nativ.feature.requests.LibraryGaps.Result(
            seasons = listOf(
                at.romeserver.nativ.feature.requests.LibraryGaps.NewSeason(si(401, "The Bear", "serie"), 4, 4),
                at.romeserver.nativ.feature.requests.LibraryGaps.NewSeason(si(402, "Slow Horses", "serie"), 5, 5),
                at.romeserver.nativ.feature.requests.LibraryGaps.NewSeason(si(403, "Reacher", "serie"), 3, 3),
            ),
            reihen = reihen,
        ),
    )


    @Composable private fun requestsPage(st: at.romeserver.nativ.feature.requests.RequestsState) = at.romeserver.nativ.feature.requests.RequestsContent(
        st, onItem = {}, onRequest = {}, onList = { _, _ -> }, onAllRequests = {}, onDownloads = {}, onCalendar = {}, onRetry = {},
    )

    @Test fun requests() = shot("42-anfragen") {
        requestsPage(reqState)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.ANFRAGEN, true, {}) }
    }

    @Test fun requestsBelow() = shot("57-anfragen-unten", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 200f), center.copy(y = top + 200f), 500) }
    }) {
        requestsPage(reqState)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.ANFRAGEN, true, {}) }
    }

    @Test fun requestsMiddle() = shot("81-anfragen-mitte", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 200f), center.copy(y = top + 300f), 500) }
    }) {
        requestsPage(reqState)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.ANFRAGEN, true, {}) }
    }

    @Test fun requestsDeep() = shot("82-anfragen-tief", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 150f), center.copy(y = top + 150f), 300) }
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 150f), center.copy(y = top + 150f), 300) }
    }) {
        requestsPage(reqState)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.ANFRAGEN, true, {}) }
    }

    // Hinweis beim Öffnen: neue Version
    @Test fun updatePrompt() = shot("86-update-hinweis") {
        at.romeserver.nativ.update.UpdatePromptContent(
            at.romeserver.nativ.update.UpdateState.Available(at.romeserver.nativ.update.Release("n-2.0.73", "", 31_000_000, "", listOf("Player: Zeitleiste ohne Lücken", "Nächste Folge: 30 Sekunden Zeit", "Hinweis bei neuen Versionen"))),
            {}, {}, {},
        )
    }

    // „Was gefällt dir?“ – drei gewählt
    @Test fun taste() = shot("84-was-gefaellt-dir") {
        at.romeserver.nativ.feature.requests.TasteContent(
            at.romeserver.nativ.feature.requests.TasteState(items = tasteItems, picked = listOf(tasteItems[1], tasteItems[4], tasteItems[8])), {}, {}, {},
        )
    }

    // Filmreihen mit Lücken und die Bitte um Lieblingstitel
    @Test fun seriesGaps() = shot("85-filmreihen-luecken") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(vertical = 16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
            at.romeserver.nativ.feature.requests.TastePrompt(listOf("img://3", "img://5", "img://7"), {})
            reihen.forEach { r -> androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 15.dp)) { at.romeserver.nativ.feature.requests.SeriesGapCard(r, 300.dp) {} } }
        }
    }

    // der Weg einer Anfrage in allen Stationen
    @Test fun requestJourney() = shot("83-anfrage-weg") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                at.romeserver.nativ.feature.requests.JourneyCard(reqs[2], 180.dp, showWho = true, pct = null, eta = null) {}
                at.romeserver.nativ.feature.requests.JourneyCard(reqs[1], 180.dp, showWho = false, pct = null, eta = null) {}
            }
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                at.romeserver.nativ.feature.requests.JourneyCard(reqs[0], 180.dp, showWho = false, pct = 63.0, eta = 720) {}
                at.romeserver.nativ.feature.requests.JourneyCard(reqs[3], 180.dp, showWho = false, pct = null, eta = null) {}
            }
            at.romeserver.nativ.feature.requests.ArrivedCard(reqs[3], {}, {})
        }
    }

    @Test fun requestsDown() = shot("43-anfragen-nicht-erreichbar") {
        requestsPage(at.romeserver.nativ.feature.requests.RequestsState(down = true))
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.ANFRAGEN, true, {}) }
    }

    @Test fun seerrList() = shot("44-anfragen-liste") {
        at.romeserver.nativ.feature.requests.SeerrListContent(
            "Action", at.romeserver.nativ.feature.requests.SeerrListState(items = seerrRow + seerrRow.map { it.copy(tmdb = it.tmdb + 50) }, page = 1, pages = 3, loading = false, sortable = true), {}, {}, {}, {},
        )
    }

    /** Studio-Seite: Logo statt Überschrift */
    @Test fun studioList() = shot("63-studio") {
        at.romeserver.nativ.feature.requests.SeerrListContent(
            "A24", at.romeserver.nativ.feature.requests.SeerrListState(items = seerrRow + seerrRow.map { it.copy(tmdb = it.tmdb + 50) }, page = 1, pages = 3, loading = false, sortable = true),
            {}, {}, {}, {}, logo = "img://25",
        )
    }

    @Test fun myRequests() = shot("45-anfragen-alle") {
        at.romeserver.nativ.feature.requests.MyRequestsContent(
            at.romeserver.nativ.feature.requests.MyRequestsState(items = reqs, page = 1, pages = 1, loading = false,
                res = at.romeserver.nativ.data.RsRequests(reqs, 1, 4, alle = true, entscheiden = true, zahl = at.romeserver.nativ.data.RsZahl(4, 1, 2, 1))),
            {}, {}, {}, { _, _ -> }, {},
        )
    }

    private val seerrFilm = at.romeserver.nativ.data.SeerrTitle(
        art = "film", tmdb = 1, titel = "Sinners", jahr = "2025", laufzeit = 137, genres = listOf("Horror", "Thriller", "Drama"),
        text = "Zwei Zwillingsbrüder kehren in ihre Heimatstadt zurück, um neu anzufangen – und stellen fest, dass ein noch größeres Übel auf sie wartet.",
        poster = "img://5", hinter = "img://20", tagline = "Tanz mit dem Teufel", fsk = "FSK 16", bewertung = 7.6,
        bewertungen = at.romeserver.nativ.data.SeerrRatings(7.6, 1800, at.romeserver.nativ.data.SeerrRt(97, 96), at.romeserver.nativ.data.SeerrImdb(7.7)),
        besetzung = listOf(at.romeserver.nativ.data.SeerrCast(1, "Michael B. Jordan", "Smoke", "img://21"), at.romeserver.nativ.data.SeerrCast(2, "Hailee Steinfeld", "Mary", null)),
        regie = listOf("Ryan Coogler"), studio = listOf("Warner Bros."), erschienen = "2025-04-16", digital = "2025-06-03", zustand = "Erschienen",
        verknuepft = true, darf = at.romeserver.nativ.data.SeerrDarf(anfragen = true, vierk = true, verwalten = true, erweitert = true, melden = false, admin = true),
        kontingent = at.romeserver.nativ.data.SeerrQuota(10, 7, 7), trailer = "x",
    )

    @Composable private fun seerrPage(ui: at.romeserver.nativ.feature.requests.SeerrUi) {
        at.romeserver.nativ.feature.requests.SeerrPageContent(
            ui, onBack = {}, avatarUrl = null, userInitial = "R", onRequest = {}, onLibrary = {}, onLink = {}, onMenu = {}, onManage = { _, _ -> },
            onSeason = {}, onPerson = {}, onCollection = {}, onItem = {},
        )
        at.romeserver.nativ.feature.requests.SeerrOverlays(ui, {}, {}, {}, {}, {}, {}, {}, {})
    }

    private val filmUi = at.romeserver.nativ.feature.requests.SeerrUi(
        ref = at.romeserver.nativ.feature.requests.SeerrRef("film", 1, "Sinners", "img://5", "img://20"),
        d = seerrFilm.copy(sammlung = at.romeserver.nativ.data.SeerrCollRef(9, "Sinners – Die Sammlung", "img://6", "img://22")), similar = seerrRow, alike = seerrRow.reversed(),
    )

    @Test fun seerrFilmPage() = shot("46-anfragen-film") { seerrPage(filmUi) }

    @Test fun seerrFilmBelow() = shot("58-anfragen-film-unten", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 200f), center.copy(y = top + 200f), 500) }
    }) { seerrPage(filmUi) }

    @Test fun seerrRequestSheet() = shot("59-anfrage-blatt") { seerrPage(filmUi.copy(sheet = true)) }

    @Test fun seerrSeriesSheet() = shot("47-anfragen-serie", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 300f), center.copy(y = top + 300f), 500) }
    }) {
        val d = seerrFilm.copy(
            art = "serie", titel = "The Last of Us", jahr = "2023", laufzeit = 55, fsk = "FSK 16", genres = listOf("Drama", "Sci-Fi & Fantasy"), zustand = "Läuft",
            staffeln = listOf(
                at.romeserver.nativ.data.SeerrSeason(1, "Staffel 1", 9, "2023", "img://7", st = "verfuegbar"),
                at.romeserver.nativ.data.SeerrSeason(2, "Staffel 2", 7, "2025", "img://8"),
                at.romeserver.nativ.data.SeerrSeason(3, "Staffel 3", 0, null, null),
            ),
            anfragen = listOf(at.romeserver.nativ.data.SeerrTitleReq(7, "wartet", "Anna", false, System.currentTimeMillis() - 3600_000L, false, listOf(3), darfLoeschen = true, darfEntscheiden = true)),
            status = "teilweise",
        )
        seerrPage(at.romeserver.nativ.feature.requests.SeerrUi(ref = at.romeserver.nativ.feature.requests.SeerrRef("serie", 2, "The Last of Us", "img://7", "img://21"), d = d, sel = setOf(2, 3)))
    }

    private val seriesD = seerrFilm.copy(
        art = "serie", titel = "The Last of Us", jahr = "2023", laufzeit = 55, status = "teilweise", jf = "abc",
        staffeln = listOf(
            at.romeserver.nativ.data.SeerrSeason(1, "Staffel 1", 9, "2023", "img://7", st = "verfuegbar"),
            at.romeserver.nativ.data.SeerrSeason(2, "Staffel 2", 7, "2025", "img://8"),
            at.romeserver.nativ.data.SeerrSeason(3, "Staffel 3", 0, null, null),
        ),
    )

    @Test fun seerrSeriesRequest() = shot("60-anfrage-blatt-serie") {
        seerrPage(at.romeserver.nativ.feature.requests.SeerrUi(ref = at.romeserver.nativ.feature.requests.SeerrRef("serie", 2, "The Last of Us", "img://7", "img://21"), d = seriesD, sel = setOf(2, 3), sheet = true))
    }

    @Test fun seerrSeason() = shot("61-staffel-blatt") {
        val eps = (1..7).map { at.romeserver.nativ.data.SeerrEpisode(it, listOf("Lang, lang ist's her", "Infiziert", "Ellie", "Bitte halt meine Hand", "Durchhalten", "Verwandte", "Zurückgelassen")[it - 1], "2025-04-${10 + it}",
            "Joel und Ellie müssen sich einer Entscheidung stellen, die alles verändert – und die Stadt ist nicht so sicher, wie sie scheint.", if (it < 4) "img://${20 + it}" else null, 52 + it, 8.1 + it / 10.0) }
        seerrPage(at.romeserver.nativ.feature.requests.SeerrUi(
            ref = at.romeserver.nativ.feature.requests.SeerrRef("serie", 2, "The Last of Us", "img://7", "img://21"), d = seriesD,
            season = at.romeserver.nativ.feature.requests.SeasonUi(2, "Staffel 2", "img://8", at.romeserver.nativ.data.SeerrSeasonInfo(2, "Staffel 2", "Fünf Jahre später: Joel und Ellie haben sich in Jackson ein neues Leben aufgebaut.", "img://8", eps)),
        ))
    }

    @Test fun seerrCollection() = shot("62-sammlung") {
        at.romeserver.nativ.feature.requests.SeerrCollectionContent(
            "Dune – Die Sammlung", "img://6", "img://22",
            at.romeserver.nativ.feature.requests.CollUi(at.romeserver.nativ.data.SeerrCollection(9, "Dune – Die Sammlung", "Die Saga um Paul Atreides und den Wüstenplaneten Arrakis.", "img://6", "img://22",
                listOf(si(1, "Dune", y = "2021", st = "verfuegbar"), si(2, "Dune: Part Two", y = "2024", st = "verfuegbar"), si(3, "Dune: Part Three", y = "2026")))),
            onRequestAll = {}, onItem = {}, onBack = {},
        )
    }

    private val dl = at.romeserver.nativ.data.RsDownloads(
        tempo = 48_300_000, pausiert = false, frei = 3_400_000_000_000,
        eintraege = listOf(
            at.romeserver.nativ.data.DlEntry("a", "sab", "Sinners", "2025", "film", "img://5", zustand = "laedt", prozent = 62.0, groesse = 18_400_000_000, rest = 7_000_000_000, eta = 380),
            at.romeserver.nativ.data.DlEntry("b", "sab", "The Last of Us", "S02E03 · Der lange Weg", "serie", "img://7", zustand = "wartet", prozent = 0.0, groesse = 4_100_000_000, rest = 4_100_000_000),
            at.romeserver.nativ.data.DlEntry("c", "sab", "Andor", "Staffel 2 · 3 Folgen", "serie", "img://11", zustand = "entpackt", prozent = 100.0, groesse = 9_800_000_000),
            at.romeserver.nativ.data.DlEntry("d", "arr", "Weapons", "2025", "film", "img://9", zustand = "haengt", prozent = 100.0, groesse = 12_000_000_000, meldung = "Keine passende Datei im Download gefunden"),
        ),
        verlauf = listOf(at.romeserver.nativ.data.DlEntry("h1", "sab", "Severance", "S02E10", "serie", "img://13", zustand = "fertig", wann = System.currentTimeMillis() - 3 * 3600_000L)),
        darf = at.romeserver.nativ.data.DlDarf(true, true, true),
    )

    @Test fun downloads() = shot("48-downloads") {
        at.romeserver.nativ.feature.requests.DownloadsContent(
            at.romeserver.nativ.feature.requests.DownloadsState(me = rsMe, d = dl, histOpen = true),
            {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
        )
    }

    @Test fun downloadsAdd() = shot("49-downloads-nzb") {
        at.romeserver.nativ.feature.requests.DownloadsContent(
            at.romeserver.nativ.feature.requests.DownloadsState(me = rsMe, d = dl.copy(eintraege = emptyList(), verlauf = emptyList(), tempo = 0), addOpen = true, kat = "filme",
                uploads = listOf(at.romeserver.nativ.feature.requests.Upload(1, "Sinners.2025.2160p.nzb", "ok"), at.romeserver.nativ.feature.requests.Upload(2, "kaputt.nzb", "fehler", "Das ist keine NZB-Datei"))),
            {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
        )
    }

    @Test fun rights() = shot("50-rechte") {
        val std = at.romeserver.nativ.data.RsRechte("eigene", false, false, false, false)
        at.romeserver.nativ.feature.requests.RightsContent(
            at.romeserver.nativ.feature.requests.RightsState(at.romeserver.nativ.data.RsRights(std, listOf(
                at.romeserver.nativ.data.RsPerson("1", "Romeo", admin = true, rechte = at.romeserver.nativ.data.RsRechte("alle", true, true, true, true)),
                at.romeserver.nativ.data.RsPerson("2", "Anna", eigen = true, rechte = at.romeserver.nativ.data.RsRechte("alle", false, true, true, false),
                    anfragen = at.romeserver.nativ.data.RsAnfrageRechte(da = true, anfragen = true, auto = true)),
                at.romeserver.nativ.data.RsPerson("3", "Max", rechte = std, anfragen = at.romeserver.nativ.data.RsAnfrageRechte()),
            ), seerr = true)),
            {}, { _, _ -> }, back = {}, startOpen = "2",
        )
    }

    @Test fun calendar() = shot("51-kalender") {
        val t = java.time.LocalDate.of(2026, 12, 14)
        at.romeserver.nativ.feature.requests.CalendarContent(
            at.romeserver.nativ.feature.requests.CalendarState(listOf(
                at.romeserver.nativ.data.CalEntry("e1", Kind.EPISODE, "Severance", "S3:E1 · Hallo, Ms. Cobel", "img://24", t),
                at.romeserver.nativ.data.CalEntry("e2", Kind.EPISODE, "The Bear", "S4:E5", "img://23", t.plusDays(1)),
                at.romeserver.nativ.data.CalEntry("r1", Kind.OTHER, "Dune: Part Three", "Angefragter Film", "img://20", t.plusDays(4), tmdb = 9, art = "film", status = "demnaechst"),
                at.romeserver.nativ.data.CalEntry("e3", Kind.EPISODE, "Andor", "S2:E9 · Welcome to the Rebellion", "img://22", t.plusDays(4)),
                at.romeserver.nativ.data.CalEntry("nr1", Kind.OTHER, "Avatar: Fire and Ash", "Kinostart", "img://21", t.plusDays(5), tmdb = 11, art = "film"),
            ), loading = false),
            {}, {}, {}, today = t,
        )
    }

    @Composable private fun searchPage(st: at.romeserver.nativ.feature.search.SearchState) {
        at.romeserver.nativ.feature.search.SearchContent(st, focus = false, onQuery = {}, onFilter = {}, onRecent = {}, onForget = {}, onBrowse = {}, onRow = {}, onAdd = {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.SUCHE, true, {}) }
    }

    @Test fun searchRecent() = shot("52-suche") {
        val g = listOf("Action", "Komödie", "Drama", "Krimi", "Science-Fiction", "Animation", "Thriller", "Dokumentation")
        val cols = at.romeserver.nativ.data.genreColors(g)
        searchPage(at.romeserver.nativ.feature.search.SearchState(
            recent = listOf("dune", "severance", "christopher nolan"),
            browse = g.mapIndexed { i, n -> at.romeserver.nativ.feature.search.Browse("g$i", n, cols[i]) },
        ))
    }

    @Test fun searchResultsBelow() = shot("64-suche-treffer-unten", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 200f), center.copy(y = top + 300f), 500) }
    }) { searchResultsPage() }

    @Test fun searchResults() = shot("53-suche-treffer") { searchResultsPage() }

    @Composable private fun searchResultsPage() {
        fun lib(n: Int, t: String, y: String, st: Double? = 8.0, rt: Int? = null, seen: Boolean = false, ov: String? = "Kurz, worum es geht – zwei Zeilen Beschreibung aus der Bibliothek, damit man den Titel erkennt.") =
            at.romeserver.nativ.feature.search.SRow("l$n", at.romeserver.nativ.data.HitKind.MOVIE, t, y, st, rt, seen, ov, "img://$n", backdrop = if (n == 3) "img://20" else null, id = "i$n")
        searchPage(at.romeserver.nativ.feature.search.SearchState(
            query = "dune", topKey = "l3",
            chips = listOf("all" to "Alle", "m" to "Filme", "s" to "Serien", "p" to "Personen", "e" to "Folgen"),
            sections = listOf(
                at.romeserver.nativ.feature.search.SSection("m", "Filme", "Film", listOf(
                    lib(3, "Dune", "2021", 8.0, 83, seen = true), lib(4, "Dune: Part Two", "2024", 8.5, 92),
                    at.romeserver.nativ.feature.search.SRow("q1", at.romeserver.nativ.data.HitKind.MOVIE, "Dune: Part Three", "2026", null, null, false, "Der dritte Teil der Saga um Paul Atreides.", "img://9", seerr = si(1, "Dune: Part Three")),
                    lib(5, "Dune", "1984", 6.3, 36),
                ), 6),
                at.romeserver.nativ.feature.search.SSection("s", "Serien", "Serie", listOf(
                    at.romeserver.nativ.feature.search.SRow("q2", at.romeserver.nativ.data.HitKind.SERIES, "Dune: Prophecy", "2024", 7.1, null, false, "Zehntausend Jahre vor Paul Atreides: zwei Harkonnen-Schwestern gründen den Orden der Bene Gesserit.", "img://10", seerr = si(9, "Dune: Prophecy", "serie", st = "wartet")),
                ), 1),
                at.romeserver.nativ.feature.search.SSection("p", "Personen", "Person", listOf(
                    at.romeserver.nativ.feature.search.SRow("p1", at.romeserver.nativ.data.HitKind.PERSON, "Denis Villeneuve", null, image = "img://21", id = "p1"),
                    at.romeserver.nativ.feature.search.SRow("p2", at.romeserver.nativ.data.HitKind.PERSON, "Zendaya", null, image = "img://22", id = "p2"),
                    at.romeserver.nativ.feature.search.SRow("p3", at.romeserver.nativ.data.HitKind.PERSON, "Timothée Chalamet", null, image = null, id = "p3"),
                ), 3),
            ),
        ))
    }

    @Test fun person() = shot("54-person") {
        at.romeserver.nativ.feature.person.PersonContent(
            "Denis Villeneuve", "img://21",
            at.romeserver.nativ.feature.person.PersonState(at.romeserver.nativ.data.PersonInfo(
                "Denis Villeneuve", "img://21",
                "Denis Villeneuve ist ein kanadischer Filmregisseur und Drehbuchautor. Er wurde mit Filmen wie Incendies, Prisoners, Arrival und Dune international bekannt.",
                "3. Oktober 1967", null, "Bécancour, Québec, Kanada", (3..8).map { card(it, "Titel $it", "${2010 + it}") },
            ), loading = false, films = seerrRow.filter { it.art == "film" }, series = seerrRow.filter { it.art == "serie" }),
            onCard = {}, onSeerr = {}, back = {},
        )
    }

    /** langes Drücken auf eine Karte von „Weiter ansehen“: Menü; darunter der Hinweis mit „Rückgängig“ */
    @Test fun cardMenu() = shot("55-karte-menue") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)))
        at.romeserver.nativ.design.CardMenuSheet(
            at.romeserver.nativ.design.CardMenu("Severance", "S2:E4 · Woe's Hollow", "img://24", listOf(
                at.romeserver.nativ.design.MenuAction("Zur Serie", androidx.compose.material.icons.Icons.Rounded.Tv) {},
                at.romeserver.nativ.design.MenuAction("Aus „Weiter ansehen“ entfernen", androidx.compose.material.icons.Icons.Rounded.RemoveCircleOutline, danger = true) {},
            )),
        ) {}
    }

    @Test fun toast() = shot("56-hinweis-rueckgaengig") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            at.romeserver.nativ.design.ToastBar(at.romeserver.nativ.design.Toast("Aus „Weiter ansehen“ entfernt", "Rückgängig") {}, Modifier.padding(bottom = 104.dp, start = 12.dp, end = 12.dp)) {}
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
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

    // Zufall: am Anfang der Folge kurz, welche gezogen wurde
    @Test
    @Config(qualifiers = "w915dp-h412dp-xxhdpi")
    fun playerShuffle() = shot("87-player-zufall") {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
            coil3.compose.AsyncImage(model = "img://22", contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            at.romeserver.nativ.player.ShuffleCard(
                at.romeserver.nativ.player.EpisodeEntry("e7", "s2", "Staffel 2", "S2:E7", "Die Wahl", "img://12", "44 Min.", null, false,
                    overview = "Mark muss sich entscheiden, wem er noch trauen kann. Im Büro verschwindet eine Akte, und Helly stellt Fragen, die keiner beantworten will."),
            ) {}
        }
    }

    @Test fun home() = shot("01-start") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }

    @Test fun homeTailscale() = shot("70-start-tailscale") {
        androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalViaTailscale provides true) {
            HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        }
    }

    @Test fun connPill() = shot("71-verbindung-meldung") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF16171A))) {
            at.romeserver.nativ.ui.ConnectionPill("Tailscale", 2, Modifier.align(Alignment.TopCenter))
        }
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

    @Test fun settingsQuick() = shot("72-einstellungen-quickconnect") {
        SettingsContent(
            LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "quick",
            quickUsers = listOf(
                at.romeserver.nativ.feature.settings.QuickUser("u1", "Anna", null, true),
                at.romeserver.nativ.feature.settings.QuickUser("u2", "Max", null, false),
                at.romeserver.nativ.feature.settings.QuickUser("u3", "Oma", null, false),
            ),
            quickBusy = "u2",
        )
    }

    @Test fun homeEdit() = shot("73-startseite-anpassen") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)))
        at.romeserver.nativ.feature.home.HomeEditSheet(listOf("resume", "nextup", "library", "watchlist", "latm", "lats"), {}, {})
    }

    private fun dl(id: String, kind: String, t: String, st: String, q: String, s: Int? = null, e: Int? = null, series: String? = null, played: Boolean = false, pos: Long = 0) =
        at.romeserver.nativ.data.OfflineEntry(
            id = id, owner = "x", kind = kind, title = t, series = series, season = s, episode = e, quality = q, label = mapOf("mittel" to "H.264 · 720p · 4 Mbit/s", "hoch" to "H.264 · 1080p · 8 Mbit/s", "klein" to "HEVC · 720p · 2 Mbit/s").getOrDefault(q, ""), file = "/x",
            state = st, note = if (id == "5") "Wartet auf WLAN" else null, bytes = if (st == "laedt") 420_000_000 else 1_900_000_000, total = if (st == "laedt") 1_100_000_000 else 1_900_000_000,
            runMs = 6_000_000, played = played, posMs = pos,
        )

    @Test fun deviceDownloads() = shot("74-downloads") {
        at.romeserver.nativ.feature.offline.DownloadsContent(
            listOf(
                dl("1", "film", "Dune: Part Two", "fertig", "mittel", pos = 2_400_000),
                dl("2", "film", "Interstellar", "laedt", "hoch").copy(speed = "12× Echtzeit · noch 4 Min. · QSV"),
                dl("3", "folge", "Hallo, Ms. Cobel", "fertig", "klein", 2, 1, "Severance", played = true),
                dl("4", "folge", "Goodbye, Mrs. Selvig", "fehler", "klein", 2, 2, "Severance"),
                dl("5", "folge", "Das magische Xylophon", "laedt", "original", 1, 1, "Bluey"),
                dl("6", "folge", "Who Is Alive?", "fertig", "mittel", 2, 7, "Severance", pos = 1_200_000),
            ),
            5_200_000_000, 38_000_000_000, true, {}, {}, {}, {}, {},
        )
    }

    @Test fun downloadSheet() = shot("75-herunterladen") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)))
        at.romeserver.nativ.feature.offline.DownloadSheet(
            at.romeserver.nativ.data.OfflineOffer("Dune: Part Two", 9_960_000, 64_000_000_000, 1, listOf("1"), "hevc", 3840, 2160, 48_000_000, "DOVIWithHDR10"),
            null, 38_000_000_000, true, { _, _ -> }, {}, {},
        )
    }

    // kleine Quelle (Sopranos-Folge, 1,2 GB, 720p): alle drei Stufen rücken unter das Original
    @Test fun downloadSheetOwn() = shot("76-herunterladen-kleine-quelle") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)))
        at.romeserver.nativ.feature.offline.DownloadSheet(
            at.romeserver.nativ.data.OfflineOffer("Mit dem Rücken zur Wand", 3_561_000, 1_200_000_000, 1, listOf("1"), "h264", 1280, 720, 2_600_000, ""),
            null, 38_000_000_000, true, { _, _ -> }, {}, {}, startPick = "s2",
        )
    }

    @Test fun downloadSettings() = shot("77-download-einstellungen") {
        at.romeserver.nativ.feature.offline.DownloadSettingsContent(
            at.romeserver.nativ.data.OfflineLadder.DEFAULT, at.romeserver.nativ.feature.offline.LadderFrom.ADMIN, hasServer = true, admin = true,
            wifiOnly = true, msg = null, {}, {}, {}, {}, {}, {}, startOpen = 1,
        )
    }

    // Server-Check, wie er bei QSV mit zwei fehlenden Haken aussieht (lange Seite, damit die Karte im Bild ist)
    @Config(qualifiers = "w412dp-h1800dp-xxhdpi")
    @Test fun downloadServerCheck() = shot("78-server-check") {
        val o = org.json.JSONObject().put("HardwareAccelerationType", "qsv").put("EnableHardwareEncoding", true)
            .put("HardwareDecodingCodecs", org.json.JSONArray(listOf("h264", "hevc"))).put("EnableDecodingColorDepth10Hevc", false)
            .put("EnableTonemapping", true).put("EnableVppTonemapping", false).put("AllowHevcEncoding", true).put("EncoderPreset", "veryfast")
        at.romeserver.nativ.feature.offline.DownloadSettingsContent(
            at.romeserver.nativ.data.OfflineLadder.DEFAULT, at.romeserver.nativ.feature.offline.LadderFrom.STANDARD, hasServer = false, admin = true,
            wifiOnly = true, msg = null, {}, {}, {}, {}, {}, {},
            hints = at.romeserver.nativ.data.ServerCheck.hints(o),
        )
    }

    @Test fun loginQuick() = shot("69-anmelden-quickconnect") {
        LoginContent(LoginState(server = "192.168.1.5:8096", quickCode = "482913"), {}, {}, {}, {})
    }

    @Test fun loginError() = shot("06-anmelden-fehler") {
        LoginContent(LoginState(server = "192.168.1.5", user = "benutzer", password = "x", error = "Server nicht gefunden.\nhttp://192.168.1.5:8096: keine Antwort (Zeitüberschreitung)\nhttp://192.168.1.5: Verbindung abgelehnt / nicht erreichbar\nhttps://192.168.1.5: kein HTTPS"), {}, {}, {}, {})
    }
}
