package at.romeserver.nativ

import android.graphics.Bitmap
import at.romeserver.nativ.player.endShrink
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.requiredSize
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


    @Before
    fun images() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val engine = FakeImageLoaderEngine.Builder().apply {
            (0 until 40).forEach { i -> intercept("img://$i", fakeImage(palette[i % palette.size], palette[(i + 3) % palette.size]).asImage()) }
            (logos.sender + logos.studios).forEach { intercept(it.logo!!, fakeLogo(it.name).asImage()) }
        }.default(fakeImage(0xFF333333.toInt(), 0xFF222222.toInt()).asImage()).build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ctx).components { add(engine) }.build())
    }

    /** Schriftzug wie die weißen Logos von Studios und Sendern */
    private fun fakeLogo(text: String): Bitmap {
        val p = Paint().apply { textSize = 60f; isFakeBoldText = true; color = 0xFFE6E6E6.toInt(); isAntiAlias = true }
        return Bitmap.createBitmap(p.measureText(text).toInt() + 8, 76, Bitmap.Config.ARGB_8888).also { Canvas(it).drawText(text, 4f, 58f, p) }
    }

    /** Platzhalter-Bild mit sanftem Verlauf (sieht auf dem Foto eher nach Poster aus als eine flache Fläche) */
    private fun fakeImage(a: Int, b: Int): Bitmap {
        val bmp = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888)
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 400f, 600f, a, b, Shader.TileMode.CLAMP) }
        Canvas(bmp).drawRect(0f, 0f, 400f, 600f, p)
        return bmp
    }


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








    @Test fun detailMovie() = shot("07-detail-film") {
        DetailContent(DetailState(detail = movie, similar = sections[1].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun detailSeries() = shot("08-detail-serie") {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {})
    }


    @Test fun detailMoodBlue() = shot("14-detail-stimmung-blau", moodOf(0x1E3A5A, 0x2E5A84, 0x0E1620, 0x6A8AA8)) {
        DetailContent(DetailState(detail = movie.copy(backdropUrl = "img://5"), similar = sections[2].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun detailMoodGold() = shot("15-detail-stimmung-gold", moodOf(0xC8961E, 0x8A5A10, 0x1A1208, 0xE8C860)) {
        DetailContent(DetailState(detail = series.copy(backdropUrl = "img://4"), season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {})
    }


    @Test fun settings() = shot("16-einstellungen") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, onAdmin = {},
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
        val cards = (3..17).map { card(it, listOf("Matrix", "Dark", "Tenet", "Severance", "Dune", "Arrival")[it % 6], "${1990 + it}", played = it % 4 == 0).copy(genres = listOf("Drama", "Action", "Krimi").take(1 + it % 3)) }
        LibraryContent("Filme", LibraryState(items = cards, loading = false), {}, {}, {})
    }

    // weiter unten: Poster-, Serien- und Bestenliste
    @Test fun homeLower() = shot("19-start-unten", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 200f), center.copy(y = top + 100f), 400) }
    }) {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {}, soon = soonHome, today = calDay)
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

    // offline mit Reihen von vorhin: sie bleiben stehen, oben „Offline“ mit dem Weg zu den Downloads
    @Test fun homeOfflineMitReihen() = shot("79-start-offline-mit-downloads") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false, offline = true, twoWays = true, downloads = 3), "Romeo", {}, {}, {}, {})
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


    @Test fun randomFilter() = shot("40-zufall-auswahl") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
        at.romeserver.nativ.feature.random.RandomContent(rndIdle, {}, {}, {}, {}, {})
    }

    @Test fun randomResult() = shot("41-zufall-treffer") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
        at.romeserver.nativ.feature.random.RandomContent(rndIdle.copy(pick = rndPick, strip = listOf("img://3", "img://4", rndPick.posterUrl, "img://7", "img://8"), roll = 0), {}, {}, {}, {}, {})
    }

    @Test fun seerrFilmHere() = shot("46b-anfragen-film-da") { seerrPage(filmHere) }

    /** Widget in echten Größen (dp) auf einem Startbildschirm-Grund; die Ecken schneidet Compose nach, wie sonst der Launcher */
    private fun widget(name: String, w: Int, h: Int, make: (android.content.Context) -> android.widget.RemoteViews) = shot(name) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color(0xFF5B7A94), androidx.compose.ui.graphics.Color(0xFFB59A86)))), contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.ui.viewinterop.AndroidView(
                { ctx -> android.widget.FrameLayout(ctx).apply { addView(make(ctx).apply(ctx, this)) } },
                Modifier.requiredSize(w.dp, h.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)),
            )
        }
    }

    private fun wBmp(a: Int, b: Int) = Bitmap.createScaledBitmap(fakeImage(a, b), 960, 540, true)
    /** erfundenes Logo: breiter Schriftzug mit leerem Rand */
    private fun wLogo(): Bitmap = Bitmap.createBitmap(640, 260, Bitmap.Config.ARGB_8888).also { b ->
        Canvas(b).drawText("SEVERANCE", 40f, 160f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 92f; isFakeBoldText = true; letterSpacing = 0.08f })
    }
    private fun wTitles(logo: Boolean = true, progress: Boolean = true): List<at.romeserver.nativ.widget.WidgetTitle> {
        val a = at.romeserver.nativ.design.Palette.accent("Smaragd"); val g = at.romeserver.nativ.design.Palette.oklch(0.32, 0.045, 160.0)
        fun t(i: Int, title: String, line: String, p: Float?, c1: Int, c2: Int) = at.romeserver.nativ.widget.WidgetTitle(
            at.romeserver.nativ.data.ContinueItem("$i", title, line, p, true), wBmp(c1, c2), wBmp(c1, c2), if (logo && i == 0) wLogo() else null, a.fill, a.on, a.text, g)
        return listOf(t(0, "Severance", "S2:E4 · noch 23 min", if (progress) 0.56f else null, 0xFF6FB7A8.toInt(), 0xFF2F5E57.toInt()),
            t(1, "Dune: Part Two", "noch 1 h 4 min", 0.4f, 0xFFD9A066.toInt(), 0xFF7A4B3A.toInt()), t(2, "The Bear", "S4:E5 · 34 min", null, 0xFF7E92C8.toInt(), 0xFF39456E.toInt()))
    }
    @Test fun widgetWide() = widget("110-widget-breit", 364, 190) { at.romeserver.nativ.widget.WidgetViews.wide(it, wTitles(), "u") }
    @Test fun widgetWideNoLogo() = widget("111-widget-breit-ohne-logo", 364, 170) { at.romeserver.nativ.widget.WidgetViews.wide(it, wTitles(logo = false, progress = false), "u") }
    @Test fun widgetLarge() = widget("112-widget-gross", 364, 396) { at.romeserver.nativ.widget.WidgetViews.large(it, wTitles(), "u") }
    @Test fun widgetLargeLow() = widget("113-widget-gross-niedrig", 330, 290) { at.romeserver.nativ.widget.WidgetViews.large(it, wTitles(), "u") }
    @Test fun widgetSmall() = widget("114-widget-klein", 170, 180) { at.romeserver.nativ.widget.WidgetViews.small(it, wTitles(), "u") }
    @Test fun widgetBar() = widget("115-widget-zeile", 364, 84) { at.romeserver.nativ.widget.WidgetViews.bar(it, wTitles(), "u") }
    @Test fun widgetEmpty() = widget("116-widget-leer", 364, 190) { at.romeserver.nativ.widget.WidgetViews.empty(it, "Gerade nichts angefangen") }
    @Test fun widgetPreview() = widget("117-widget-vorschau", 364, 190) { android.widget.RemoteViews(it.packageName, R.layout.widget_preview) }

    @Composable private fun settingsNotes(ok: Boolean) = SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "app",
        notes = at.romeserver.nativ.feature.settings.NotesUi(at.romeserver.nativ.data.NewsPrefs(), ok, true))
    @Test fun settingsNotes() = shot("118-benachrichtigungen") { settingsNotes(true) }
    @Test fun settingsNotesOff() = shot("119-benachrichtigungen-aus") { settingsNotes(false) }

    @Test fun randomNone() = shot("41b-zufall-nichts") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
        at.romeserver.nativ.feature.random.RandomContent(rndIdle.copy(count = 0, strip = emptyList()), {}, {}, {}, {}, {})
    }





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

    // Übersicht der Neuerungen, einmal nach dem Update
    @Test fun whatsNew() = shot("87-was-ist-neu") { at.romeserver.nativ.update.WhatsNewContent(false) {} }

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

    // Pflicht beim ersten Öffnen: kein Zurück, erst mit drei Titeln geht es weiter
    @Test fun tasteGate() = shot("84b-was-gefaellt-dir-pflicht") {
        at.romeserver.nativ.feature.requests.TasteContent(at.romeserver.nativ.feature.requests.TasteState(items = tasteItems, picked = listOf(tasteItems[1])), {}, {}, null)
    }

    // Startseite: was lädt und was erst erscheint
    @Test fun soonRows() = shot("19b-bald-da-demnaechst") {
        androidx.compose.foundation.layout.Column(Modifier.padding(top = 60.dp)) {
            at.romeserver.nativ.feature.home.LoadingShelf(soonHome.loading) {}
            at.romeserver.nativ.feature.home.ComingShelf(soonHome.coming, calDay, {}) {}
        }
    }

    // „Nicht interessiert“ lässt sich hier zurücknehmen
    @Test fun tasteNope() = shot("85-geschmack-zurueckholen") {
        at.romeserver.nativ.feature.requests.TasteContent(
            at.romeserver.nativ.feature.requests.TasteState(items = tasteItems, nope = (1..4).map { at.romeserver.nativ.feature.requests.Nope("film", it, "Titel $it", poster = "img://${it + 4}") }), {}, {}, {},
        )
    }

    // Stöbern auf eigenen Seiten
    @Test fun best() = shot("83-bestbewertet") { at.romeserver.nativ.feature.requests.BestContent(bestState, {}, {}, {}) }
    @Test fun browseGenres() = shot("83b-genres") { at.romeserver.nativ.feature.requests.GenresContent(browseGenres, { _, _ -> }, {}) }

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

    @Test fun way() = shot("45-meine-anfragen") { at.romeserver.nativ.feature.requests.WayContent(wayD, wayR, {}) }

    /** ohne Rechte auf Downloads, eigene Anfragen */
    @Test fun wayPlain() = shot("45b-meine-anfragen-einfach") {
        at.romeserver.nativ.feature.requests.WayContent(at.romeserver.nativ.feature.requests.DownloadsState(me = rsMe.copy(admin = false, rechte = at.romeserver.nativ.data.RsRechte("aus"))), wayR.copy(manage = false, doneOpen = false), {})
    }

    @Test fun wayEmpty() = shot("45c-meine-anfragen-nichts") { at.romeserver.nativ.feature.requests.WayContent(wayD.copy(d = dl.copy(eintraege = emptyList(), verlauf = emptyList(), tempo = 0)), at.romeserver.nativ.feature.requests.WayRequests(loaded = true), {}) }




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

    @Test fun libraryCollection() = shot("62b-sammlung-bibliothek") {
        DetailContent(sammlungState, "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun libraryCollectionLower() = shot("62c-sammlung-fehlt", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 150f), center.copy(y = top + 150f), 500) }
    }) {
        DetailContent(sammlungState, "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun seerrCollection() = shot("62-sammlung") {
        at.romeserver.nativ.feature.requests.SeerrCollectionContent(
            "Dune – Die Sammlung", "img://6", "img://22",
            at.romeserver.nativ.feature.requests.CollUi(at.romeserver.nativ.data.SeerrCollection(9, "Dune – Die Sammlung", "Die Saga um Paul Atreides und den Wüstenplaneten Arrakis.", "img://6", "img://22",
                listOf(si(1, "Dune", y = "2021", st = "verfuegbar"), si(2, "Dune: Part Two", y = "2024", st = "verfuegbar"), si(3, "Dune: Part Three", y = "2026")))),
            onRequestAll = {}, onItem = {}, onBack = {},
        )
    }


    @Test fun wayMenu() = shot("48-meine-anfragen-menue") {
        at.romeserver.nativ.feature.requests.WayContent(wayD, wayR, {})
        at.romeserver.nativ.design.CardMenuSheet(at.romeserver.nativ.feature.requests.wayMenu(at.romeserver.nativ.feature.requests.way(wayR.open, wayR.done, wayD.d, true, true).first { it.title == "Sinners" }, true, true, {}, {}, { _, _ -> }, { _, _ -> }, {})) {}
    }

    @Test fun wayAdd() = shot("49-meine-anfragen-nzb") {
        val st = at.romeserver.nativ.feature.requests.DownloadsState(me = rsMe, d = dl.copy(eintraege = emptyList(), verlauf = emptyList(), tempo = 0), addOpen = true, kat = "filme",
            uploads = listOf(at.romeserver.nativ.feature.requests.Upload(1, "Sinners.2025.2160p.nzb", "ok"), at.romeserver.nativ.feature.requests.Upload(2, "kaputt.nzb", "fehler", "Das ist keine NZB-Datei")))
        at.romeserver.nativ.feature.requests.WayContent(st, at.romeserver.nativ.feature.requests.WayRequests(loaded = true), {}, add = { at.romeserver.nativ.feature.requests.AddPanel(st, listOf("filme", "serien"), {}, {}, {}, {}, {}) })
    }

    @Test fun rights() = shot("50-rechte") {
        val std = at.romeserver.nativ.data.RsRechte("eigene", false, false, false, false)
        at.romeserver.nativ.feature.requests.RightsContent(
            at.romeserver.nativ.feature.requests.RightsState(at.romeserver.nativ.data.RsRights(std, listOf(
                at.romeserver.nativ.data.RsPerson("1", "Romeo", admin = true, rechte = at.romeserver.nativ.data.RsRechte("alle", true, true, true, true)),
                at.romeserver.nativ.data.RsPerson("2", "Anna", eigen = true, rechte = at.romeserver.nativ.data.RsRechte("alle", false, true, true, false, metadaten = true),
                    anfragen = at.romeserver.nativ.data.RsAnfrageRechte(da = true, anfragen = true, auto = true)),
                at.romeserver.nativ.data.RsPerson("3", "Max", rechte = std, anfragen = at.romeserver.nativ.data.RsAnfrageRechte()),
            ), seerr = true, kann = listOf("metadaten"))),
            {}, { _, _ -> }, back = {}, startOpen = "2",
        )
    }

    @Test fun calendar() = shot("51-kalender") { at.romeserver.nativ.feature.requests.CalendarContent(at.romeserver.nativ.feature.requests.CalendarState(calEntries, loading = false), {}, {}, {}, today = calDay) }
    @Test fun calendarMonth() = shot("51c-kalender-monat") { at.romeserver.nativ.feature.requests.CalendarContent(at.romeserver.nativ.feature.requests.CalendarState(calEntries, loading = false), {}, {}, {}, today = calDay, startMonth = true) }
    @Test fun calendarCinema() = shot("51b-kalender-kino") { at.romeserver.nativ.feature.requests.CalendarContent(at.romeserver.nativ.feature.requests.CalendarState(calEntries, loading = false, filter = "kino"), {}, {}, {}, today = calDay) }


    @Test fun searchRecent() = shot("52-suche") {
        val g = listOf("Action", "Komödie", "Drama", "Krimi", "Science-Fiction", "Animation", "Thriller", "Dokumentation")
        val cols = at.romeserver.nativ.data.genreColors(g)
        searchPage(at.romeserver.nativ.feature.search.SearchState(
            recent = listOf("dune", "severance", "christopher nolan"),
            browse = g.mapIndexed { i, n -> at.romeserver.nativ.feature.search.Browse("g$i", n, cols[i], "img://${20 + i}") },
        ))
    }

    @Test fun searchResultsBelow() = shot("64-suche-treffer-unten", act = {
        rule.onRoot().performTouchInput { swipe(center.copy(y = bottom - 200f), center.copy(y = top + 300f), 500) }
    }) { searchResultsPage() }

    @Test fun searchResults() = shot("53-suche-treffer") { searchResultsPage() }


    @Test fun person() = shot("54-person") {
        at.romeserver.nativ.feature.person.PersonContent(
            "Denis Villeneuve", "img://21",
            at.romeserver.nativ.feature.person.PersonState(at.romeserver.nativ.data.PersonInfo(
                "Denis Villeneuve", "img://21",
                "Denis Villeneuve ist ein kanadischer Filmregisseur und Drehbuchautor. Er wurde mit Filmen wie Incendies, Prisoners, Arrival und Dune international bekannt.",
                "3. Oktober 1967", null, "Bécancour, Québec, Kanada", (3..8).map { at.romeserver.nativ.data.PersonWork(card(it, "Titel $it", null), false, 900 + it * 2, "${2010 + it}", listOf("Director")) },
            ), loading = false, works = emptyList()).let { s -> s.copy(works = at.romeserver.nativ.feature.person.Works.merge(s.info, at.romeserver.nativ.data.SeerrPersonInfo(werke = (0 until 30).map { n -> val d = n % 3 != 2
                at.romeserver.nativ.data.SeerrRole(if (n % 6 == 4) "serie" else "film", 900 + n, seerrRow[n % seerrRow.size].titel, "${2027 - n / 2}", seerrRow[n % seerrRow.size].poster, null, if (n == 7) "angefragt" else "",
                    rolle = if (d) "" else "Cobb", datum = if (n == 0) null else "${2027 - n / 2}-0${1 + n % 9}-10", genres = listOf(listOf(878, 18, 53)[n % 3]), jobs = if (d) listOf("Director", "Screenplay") else listOf("Actor")) }))) },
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

    @Test fun settingsWidget() = shot("120-einstellungen-widget", act = { rule.onRoot().performTouchInput { swipe(bottomCenter.copy(y = height * 0.9f), topCenter.copy(y = height * 0.1f), 400) } }) {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "aussehen", onWidget = {})
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-xxhdpi")
    fun playerShuffleControls() = shot("87b-player-zufall-knoepfe") {
        Box(Modifier.fillMaxSize()) {
            coil3.compose.AsyncImage(model = "img://22", contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            at.romeserver.nativ.player.Controls(
                at.romeserver.nativ.player.ControlsUi("South Park", "S13:E8 · Tote Promis", isPlaying = true, buffering = false, audioCount = 2, subtitleCount = 3, hasNext = true, shuffle = true, hasPrevious = true, hasEpisodes = true),
                pos = 2_000, buf = 90_000, dur = 1_336_000, scrub = null, onScrub = {}, onScrubEnd = {},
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
                    listOf("Hallo, Frau Cobel", "Goodbye, Mrs. Selvig", "Who Is Alive?", "Woe's Hollow", "Trojan's Horse")[n % 5], "img://${n + 3}", "${45 + n} min",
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

    private val endNext = at.romeserver.nativ.player.EndNext("e7", "Woe’s Hollow", "Severance · S2:E4 · 50 min", "Mark und Helly folgen einer Spur durch die leeren Gänge, während oben jemand anfängt, die richtigen Fragen zu stellen.", "img://24")
    /** wie im Player: Grund, kleines Bild, Inhalt */
    @androidx.compose.runtime.Composable private fun ende(next: at.romeserver.nativ.player.EndNext?, shuffle: Boolean = false, done: Boolean = false) = Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
        val a = 16f / 9f
        at.romeserver.nativ.player.EndGround(next?.image ?: "img://7") { 1f }
        Box(Modifier.fillMaxSize().endShrink({ 1f }, a, false)) {
            coil3.compose.AsyncImage(model = "img://22", contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        at.romeserver.nativ.player.EndContent(next, shuffle, if (next == null) null else 7.4f, (3..9).map { card(it, listOf("Arrival", "Sicario", "Blade Runner 2049", "Prisoners", "Tenet", "Dune", "Dark")[it - 3], "${2012 + it}") }, a,
            onPlay = {}, onOther = if (shuffle) ({}) else null, onCredits = if (done) null else ({}), onIdea = {}) {}
    }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun endNextEpisode() = shot("88-ende-folge") { ende(endNext) }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun endShuffle() = shot("88b-ende-zufall") { ende(endNext.copy(image = "img://9"), shuffle = true) }
    @Test @Config(qualifiers = "w915dp-h412dp-xxhdpi") fun endMovie() = shot("88c-ende-film") { ende(null, done = true) }

    // Zufall: einmal beim Start, welche Folge gezogen wurde
    @Test
    @Config(qualifiers = "w915dp-h412dp-xxhdpi")
    fun playerShuffle() = shot("87-player-zufall") {
        Box(Modifier.fillMaxSize()) {
            coil3.compose.AsyncImage(model = "img://22", contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            at.romeserver.nativ.player.ShuffleIntro(endNext, 0.6f, onOther = {}) {}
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


    @Test fun deviceDownloads() = shot("74-downloads") { downloads(emptySet()) }
    @Test fun deviceDownloadsOpen() = shot("74b-downloads-folgen") { downloads(setOf("s:Severance")) }

    @androidx.compose.runtime.Composable private fun downloads(open: Set<String>) {
        at.romeserver.nativ.feature.offline.DownloadsContent(
            listOf(
                dl("1", "film", "Dune: Part Two", "fertig", "mittel", pos = 2_400_000),
                dl("2", "film", "Interstellar", "laedt", "hoch").copy(speed = "12× Echtzeit · noch 4 min · QSV"),
                dl("3", "folge", "Hallo, Ms. Cobel", "fertig", "klein", 2, 1, "Severance", played = true),
                dl("4", "folge", "Goodbye, Mrs. Selvig", "fehler", "klein", 2, 2, "Severance"),
                dl("5", "folge", "Das magische Xylophon", "laedt", "original", 1, 1, "Bluey"),
                dl("6", "folge", "Who Is Alive?", "fertig", "mittel", 2, 7, "Severance", pos = 1_200_000),
            ),
            5_200_000_000, 38_000_000_000, true, {}, {}, {}, {}, {}, startOpen = open,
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

    @Test fun loginKonto() = shot("69a-anmelden-konto") {
        LoginContent(LoginState(server = "192.168.1.5:8096", url = "http://192.168.1.5:8096", serverName = "Wohnzimmer", user = "benutzer"), {}, {}, {}, {})
    }

    @Test fun loginQuick() = shot("69-anmelden-quickconnect") {
        LoginContent(LoginState(server = "192.168.1.5:8096", url = "http://192.168.1.5:8096", quickCode = "482913"), {}, {}, {}, {})
    }

    @Test fun loginError() = shot("06-anmelden-fehler") {
        LoginContent(LoginState(server = "192.168.1.5", user = "benutzer", password = "x", error = "Server nicht gefunden.\nhttp://192.168.1.5:8096: keine Antwort (Zeitüberschreitung)\nhttp://192.168.1.5: Verbindung abgelehnt / nicht erreichbar\nhttps://192.168.1.5: kein HTTPS"), {}, {}, {}, {})
    }

    // ---- Verwaltung (Admin) ----
    @Test fun admin() = adminShot(0)
    @Test fun adminBottom() = adminShot(1)
    @Test fun adminUsers() = adminShot(2)
    @Test fun adminUserNew() = adminShot(3)
    @Test fun adminUser() = adminShot(4)
    @Test fun adminLibs() = adminShot(5)
    @Test fun adminLibFolder() = adminShot(6)
    @Test fun adminLibNew() = adminShot(7)
    @Test fun adminTasks() = adminShot(8)
    @Test fun adminLogs() = adminShot(9)
    @Test fun adminLogFiles() = adminShot(10)
    @Test fun adminLogFile() = adminShot(11)
    @Test fun adminDevices() = adminShot(12)
    @Test fun adminIdentify() = adminShot(13)
    @Test fun adminIntros() = adminShot(14)
    @Test fun adminIntrosRule() = adminShot(15)
    @Test fun adminIntrosNoDir() = adminShot(16)
    @Test fun adminPlugins() = adminShot(17)
    @Test fun adminPluginsCat() = adminShot(18)
    @Test fun adminServer() = adminShot(19)
    @Test fun adminBackups() = adminShot(20)
    @Test fun metaFilm() = adminShot(21)
    @Test fun metaFolge() = adminShot(22)
    @Test fun metaBild() = adminShot(23)
    @Test fun metaPoster() = adminShot(24)
    @Test fun metaSerie() = adminShot(25)
    private fun adminShot(i: Int) = adminScreens[i].let { (n, c) -> shot("${88 + i}-$n") { c() } }
}
