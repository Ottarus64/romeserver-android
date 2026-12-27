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
    private val dir = java.io.File("src/test/resources/kunst")
    private fun f(n: String) = java.io.File(dir, "p-$n.jpg").absolutePath
    @Before fun kunst() {
        val e = FakeImageLoaderEngine.Builder().apply {
            dir.listFiles()!!.forEach { x ->
                val b = org.jetbrains.skia.Bitmap.makeFromImage(org.jetbrains.skia.Image.makeFromEncoded(x.readBytes())).also { it.setImmutable() }.asImage()
                intercept("img://" + x.nameWithoutExtension, b); intercept("file://" + x.absolutePath, b)
            }
        }.build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(PlatformContext.INSTANCE).components { add(e) }.build())
    }

    private val warm = RsColors.of(Palette.accent("Terrakotta"), Palette.ground("grau"))
    private val blau = RsColors.of(Palette.accent("Stahlblau"), Palette.ground("grau"))
    private fun c(k: String, t: String, sub: String?, p: Float? = null, n: Int? = null, seen: Boolean = false, wide: Boolean = false) =
        card(1, t, sub, p, seen, n, p != null).copy(id = k + wide, imageUrl = if (wide || p != null) "img://w-$k" else "img://p-$k")
    private val spots = listOf(
        SpotItem("s1", "Roter Horizont", "img://w-canyon", "img://l-canyon", listOf(Meta.Stars(8.4f), Meta.Text("2025"), Meta.Text("2 h 6 min"), Meta.Badge("12")), "Abenteuer • Drama",
            overview = "Zwei Schwestern folgen dem Fluss, den ihr Vater nie zu Ende gefahren ist. Elf Tage, ein Boot, kein Netz."),
        SpotItem("s2", "Tiefsee", "img://w-tiefsee", null, emptyList(), null), SpotItem("s3", "Nordwand", "img://w-nordwand", null, emptyList(), null),
    )
    private val weiter = HomeSection("resume", "Weiter ansehen", CardStyle.WIDE, listOf(
        c("orbit", "Orbit", "S1:E3 · Nachtseite", 0.4f), c("tiefsee", "Tiefsee", "2026", 0.55f), c("tunnel", "Portal", "S2:E1 · Eintritt", 0.2f), c("nordwand", "Nordwand", "2024", 0.7f), c("weites", "Weites Land", "S1:E6 · Regen", 0.35f), c("steg", "Der Steg", "2023", 0.6f)))
    private val filme = HomeSection("latm", "Kürzlich hinzugefügte Filme", CardStyle.POSTER, listOf(
        c("nordwand", "Nordwand", "2024"), c("schlucht", "Schlucht", "2026"), c("nebel", "Am Rand der Zeit", "2025"), c("dahlie", "Dahlie", "2025"), c("steg", "Der Steg", "2023", seen = true), c("mond", "Vollmond", "2026"), c("dickicht", "Dickicht", "2024"), c("wasser", "Stilles Wasser", "2025"), c("mare", "Mare Nubium", "2022"), c("fassade", "Fassaden", "2026")))
    private val serien = HomeSection("lats", "Kürzlich hinzugefügte Serien", CardStyle.POSTER, listOf(c("orbit", "Orbit", "2025 – heute", n = 5), c("tunnel", "Portal", "2023 – heute", n = 8), c("weites", "Weites Land", "2026"), c("signal", "Signal", "2024")))
    private val libs = HomeSection("library", "Meine Medien", CardStyle.LIBRARY, listOf(c("schlucht", "Filme", null, wide = true), c("tunnel", "Serien", null, wide = true), c("staub", "Dokus", null, wide = true)))
    private fun phone(n: String, k: RsColors = warm, page: @Composable () -> Unit) = shot(n, k, 1236, 2676, 3f) { CompositionLocalProvider(LocalLayout provides RsLayout.Phone) { page() } }
    private val home = HomeState(spotlight = spots, sections = listOf(weiter, filme, serien), loading = false)

    @Test fun pc() = shot("web-pc", warm, 2560, 1440, 1.35f) { withRail { HomeContent(home, "Romeo", {}, {}, {}, {}) } }
    @Test fun handy() = phone("web-handy") {
        HomeContent(home.copy(sections = listOf(weiter, libs, filme, serien)), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }
    @Test fun film() = phone("web-film", blau) {
        DetailContent(DetailState(detail = movie.copy(title = "Tiefsee", backdropUrl = "img://w-tiefsee", posterUrl = "img://p-tiefsee", logoUrl = "img://l-tiefsee", tagline = "Unten ist es nicht dunkel.",
            meta = listOf(Meta.Text("2026"), Meta.Text("1 h 38 min"), Meta.Stars(8.6f)), genres = "Dokumentarfilm", remainMin = 44, people = emptyList(),
            overview = "Vier Wochen in einem Boot, das kaum größer ist als ein Kleinwagen. Eine Biologin sucht in tausend Metern Tiefe nach dem, was dort leuchtet."), similar = filme.cards), "", null, {}, {}, {}, {}, {}, {}, {}, userInitial = "R")
    }
    @Test fun zufall() = phone("web-zufall") {
        HomeContent(home, "Romeo", {}, {}, {}, {})
        at.romeserver.nativ.feature.random.RandomContent(rndIdle.copy(count = 214, pick = rndPick.copy(title = "Am Rand der Zeit", year = 2016, posterUrl = "img://p-nebel", backdropUrl = "img://w-nebel",
            overview = "Eine Sonde meldet sich nach vierzig Jahren zurück. Nur ist sie nie so weit geflogen."), strip = listOf("img://p-dahlie", "img://p-schlucht", "img://p-nebel", "img://p-steg", "img://p-tunnel")), {}, {}, {}, {}, {})
    }
    @Test fun unterwegs() = phone("web-downloads") {
        at.romeserver.nativ.feature.offline.DownloadsContent(listOf(
            dl("1", "film", "Tiefsee", "fertig", "mittel", pos = 2_400_000).copy(poster = f("tiefsee")), dl("2", "film", "Schlucht", "laedt", "hoch").copy(poster = f("schlucht")),
            dl("3", "folge", "Start", "fertig", "klein", 1, 1, "Orbit", played = true).copy(poster = f("orbit")), dl("4", "folge", "Schwerelos", "fertig", "klein", 1, 2, "Orbit", pos = 1_200_000).copy(poster = f("orbit")),
            dl("6", "folge", "Nachtseite", "fertig", "klein", 1, 3, "Orbit").copy(poster = f("orbit")),
        ), 5_200_000_000, 38_000_000_000, true, {}, {}, {}, {}, {})
    }
    private val alle = listOf("nebel" to "Am Rand der Zeit", "brandung" to "Brandung", "dahlie" to "Dahlie", "tal" to "Das letzte Tal", "grat" to "Der Grat", "steg" to "Der Steg", "dickicht" to "Dickicht", "duene" to "Dünen", "turm" to "Eckhaus", "fassade" to "Fassaden", "finsternis" to "Finsternis", "kometen" to "Kometen",
        "laterne" to "Laterne", "mare" to "Mare Nubium", "nordwand" to "Nordwand", "tunnel" to "Portal", "muster" to "Prisma", "canyon" to "Roter Horizont", "schlucht" to "Schlucht", "signal" to "Signal", "spuren" to "Spuren", "staub" to "Sternenstaub", "wasser" to "Stilles Wasser", "tiefsee" to "Tiefsee", "mond" to "Vollmond")
        .mapIndexed { i, (k, t) -> c(k, t, "${2026 - i * 7 % 11}", seen = i % 6 == 3) }
    @Test fun bibliothek() = shot("web-filme", warm, 2560, 1440, 1.35f) { withRail { at.romeserver.nativ.feature.library.LibraryContent("Filme", at.romeserver.nativ.feature.library.LibraryState(items = alle, loading = false), {}, {}, {}) } }
}
