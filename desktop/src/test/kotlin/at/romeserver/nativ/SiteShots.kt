package at.romeserver.nativ

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import at.romeserver.nativ.data.*
import at.romeserver.nativ.design.*
import at.romeserver.nativ.feature.detail.*
import at.romeserver.nativ.feature.home.*
import at.romeserver.nativ.ui.*
import coil3.*
import coil3.test.FakeImageLoaderEngine
import org.junit.Before
import org.junit.Test

/** Bilder für die Website: echte Bildschirme, eigene Motive, erfundene Titel */
class SiteShots : DesktopShots() {
    private fun f(i: Int) = java.io.File("src/test/resources/kunst/$i.jpg").absolutePath
    @Before fun kunst() {
        fun pic(n: String): Image {
            val i = org.jetbrains.skia.Image.makeFromEncoded(javaClass.getResourceAsStream("/kunst/$n.jpg")!!.readBytes())
            return org.jetbrains.skia.Bitmap.makeFromImage(i).also { it.setImmutable() }.asImage()
        }
        val e = FakeImageLoaderEngine.Builder().apply {
            (0 until 40).forEach { intercept("img://$it", pic("$it")) }
            (0 until 40).forEach { intercept("file://" + f(it), pic("$it")) }
            (1..5).forEach { intercept("img://h$it", pic("h$it")) }
        }.build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(PlatformContext.INSTANCE).components { add(e) }.build())
    }

    private val warm = RsColors.of(Palette.accent("Terrakotta"), Palette.ground("grau"))
    private fun c(i: Int, t: String, sub: String?, p: Float? = null, n: Int? = null, seen: Boolean = false) = card(i, t, sub, p, seen, n, p != null)
    private fun spots(hero: String) = listOf(
        SpotItem("s1", "Hinter den Hügeln", hero, null, listOf(Meta.Stars(8.4f), Meta.Text("2025"), Meta.Text("2 h 6 min"), Meta.Badge("12")), "Abenteuer • Drama",
            overview = "Drei Geschwister folgen der Karte ihres Großvaters über die Berge. Was sie dort suchen, weiß keiner von ihnen so genau. Was sie finden, erst recht nicht."),
        SpotItem("s2", "Ringe", "img://h3", null, emptyList(), null), SpotItem("s3", "Nordlicht", "img://h4", null, emptyList(), null),
    )
    private val rows = listOf(
        HomeSection("resume", "Weiter ansehen", CardStyle.WIDE, listOf(
            c(6, "Nordlicht", "S1:E4 · Die lange Nacht", 0.35f), c(3, "Stadt ohne Schlaf", "S2:E1 · Schichtwechsel", 0.7f), c(8, "Mondsand", "2024", 0.2f), c(12, "Glutring", "S1:E7 · Signal", 0.5f), c(23, "Ebbe", "2023", 0.6f), c(28, "Weit oben", "2025", 0.3f))),
        HomeSection("latm", "Kürzlich hinzugefügte Filme", CardStyle.POSTER, listOf(
            c(1, "Der heiße Weg", "2025"), c(9, "Rosa Meer", "2026"), c(5, "Ringe", "2025"), c(25, "Funkenwald", "2024", seen = true), c(17, "Hochhaus 9", "2026"), c(20, "Polarkreis", "2023"), c(14, "Abendrot", "2025"), c(34, "Grünes Licht", "2024"), c(19, "Kalter Riese", "2026"))),
        HomeSection("lats", "Kürzlich hinzugefügte Serien", CardStyle.POSTER, listOf(c(38, "Lichter der Stadt", "2024 – heute", n = 3), c(4, "Tannengrund", "2022 – heute", n = 8), c(13, "Nordlicht", "2025"))),
    )
    private val libs = HomeSection("library", "Meine Medien", CardStyle.LIBRARY, listOf(c(0, "Filme", null), c(10, "Serien", null), c(16, "Dokus", null)))
    private fun phone(n: String, page: @Composable () -> Unit) = shot(n, warm, 824, 1784, 2f) { CompositionLocalProvider(LocalLayout provides RsLayout.Phone) { page() } }

    @Test fun pc() = shot("web-pc", warm, 2560, 1440, 1.35f) { withRail { HomeContent(HomeState(spotlight = spots("img://h1"), sections = rows, loading = false), "Romeo", {}, {}, {}, {}) } }
    @Test fun handy() = phone("web-handy") {
        HomeContent(HomeState(spotlight = spots("img://28"), sections = listOf(rows[0], libs) + rows.drop(1), loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }
    @Test fun film() = phone("web-film") {
        DetailContent(DetailState(detail = movie.copy(title = "Rosa Meer", backdropUrl = "img://37", posterUrl = "img://9", tagline = "Die Flut kommt immer zurück.",
            meta = listOf(Meta.Text("2026"), Meta.Text("1 h 52 min"), Meta.Stars(8.1f)), genres = "Drama • Mystery", remainMin = 64, people = emptyList(),
            overview = "Jeden Sommer färbt sich die Bucht für eine Nacht. Diesmal bleibt sie so, und mit ihr kehrt jemand zurück, den im Dorf keiner mehr erwartet hat."), similar = rows[1].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun zufall() = phone("web-zufall") {
        HomeContent(HomeState(spotlight = spots("img://28"), sections = listOf(rows[0], libs) + rows.drop(1), loading = false), "Romeo", {}, {}, {}, {})
        at.romeserver.nativ.feature.random.RandomContent(rndIdle.copy(pick = rndPick.copy(title = "Zwölf Briefe", year = 2016, posterUrl = "img://24", backdropUrl = "img://24", overview = "Zwölf Briefe kommen am selben Tag in zwölf Dörfern an, alle in derselben Handschrift. Eine Postbotin will wissen, wer sie geschrieben hat."), strip = listOf("img://3", "img://4", "img://24", "img://7", "img://8")), {}, {}, {}, {}, {})
    }
    @Test fun serie() = shot("web-serie-breit", warm, 2560, 1440, 1.35f) { withRail { DetailContent(DetailState(detail = series.copy(backdropUrl = "img://h4", posterUrl = "img://6",
        overview = "Auf einer Forschungsstation fällt im Winter der Strom aus. Das Licht am Himmel bleibt, und es bewegt sich."), season = 1, episodes = mapOf("se2" to listOf(
        eps[0].copy(title = "Stromausfall", overview = "Um 16 Uhr wird es dunkel, um 17 Uhr auch drinnen."), eps[1].copy(title = "Funkstille", overview = "Der letzte Spruch aus dem Tal klingt anders als sonst."), eps[2].copy(title = "Die lange Nacht"))), similar = rows[1].cards), "", null, {}, {}, {}, {}, {}, {}, {}) } }

    @Test fun unterwegs() = phone("web-downloads") {
        at.romeserver.nativ.feature.offline.DownloadsContent(listOf(
            dl("1", "film", "Rosa Meer", "fertig", "mittel", pos = 2_400_000).copy(poster = f(9)),
            dl("2", "film", "Mondsand", "laedt", "hoch").copy(poster = f(8)),
            dl("3", "folge", "Stromausfall", "fertig", "klein", 1, 1, "Nordlicht", played = true).copy(poster = f(6)),
            dl("4", "folge", "Funkstille", "fertig", "klein", 1, 2, "Nordlicht", pos = 1_200_000).copy(poster = f(13)),
            dl("6", "folge", "Die lange Nacht", "fertig", "klein", 1, 3, "Nordlicht").copy(poster = f(20)),
        ), 5_200_000_000, 38_000_000_000, true, {}, {}, {}, {}, {})
    }

    private val alle = listOf("Hinter den Hügeln", "Der heiße Weg", "Letzte Fähre", "Stadt ohne Schlaf", "Rosa Wald", "Ringe", "Polarkreis", "Glutberg", "Mondsand", "Rosa Meer", "Lichter der Stadt", "Goldwald", "Roter Riese", "Eisfeuer", "Abendrot", "Violette Dünen", "Ebbe", "Hochhaus 9", "Tannengrund", "Kalter Riese", "Winterlicht", "Wüstenlied", "Zweiter Sommer", "Bucht", "Zwölf Briefe", "Funkenwald", "Saturn", "Nordlicht")
        .mapIndexed { i, t -> c(i, t, "${2026 - i % 9}", seen = i % 5 == 2) }
    @Test fun bibliothek() = shot("web-bibliothek-breit", warm, 2560, 1440, 1.35f) { withRail { at.romeserver.nativ.feature.library.LibraryContent("Filme", at.romeserver.nativ.feature.library.LibraryState(items = alle, loading = false), {}, {}, {}) } }
    @Test fun merkliste() = phone("web-bibliothek") { at.romeserver.nativ.feature.library.LibraryContent("Filme", at.romeserver.nativ.feature.library.LibraryState(items = alle, loading = false), {}, {}, {}) }
    @Test fun suche() = phone("web-suche") {
        val g = listOf("Drama", "Thriller", "Action", "Abenteuer", "Krimi", "Science-Fiction", "Komödie", "Animation", "Familie", "Horror", "Fantasy", "Mystery")
        searchPage(at.romeserver.nativ.feature.search.SearchState(recent = listOf("nordlicht", "wüste"), browse = at.romeserver.nativ.data.genreColors(g).mapIndexed { i, x -> at.romeserver.nativ.feature.search.Browse("g$i", g[i], x, "img://${i * 3 % 28}") }))
    }
    @Test fun folgen() = phone("web-serie") { DetailContent(DetailState(detail = series.copy(backdropUrl = "img://20", posterUrl = "img://6",
        overview = "Auf einer Forschungsstation fällt im Winter der Strom aus. Das Licht am Himmel bleibt, und es bewegt sich."), season = 1, episodes = mapOf("se2" to listOf(
        eps[0].copy(title = "Stromausfall"), eps[1].copy(title = "Funkstille"), eps[2].copy(title = "Die lange Nacht"))), similar = rows[1].cards), "", null, {}, {}, {}, {}, {}, {}, {}) }
}
