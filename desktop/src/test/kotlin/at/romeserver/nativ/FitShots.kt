package at.romeserver.nativ

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import at.romeserver.nativ.design.LocalLayout
import at.romeserver.nativ.design.RsLayout
import at.romeserver.nativ.feature.detail.DetailContent
import at.romeserver.nativ.feature.detail.DetailState
import org.junit.Test
import at.romeserver.nativ.feature.library.LibraryContent
import at.romeserver.nativ.feature.library.LibraryState

/** Detailseiten am Handy (Maße wie ein großes Pixel, 450 × 1002 dp): die Beschreibung schließt unten mit „Mehr anzeigen“ ab */
class FitShots : DesktopShots() {
    private fun phone(name: String, c: @Composable () -> Unit) = shot(name, w = 900, h = 2004, scale = 2f) { CompositionLocalProvider(LocalLayout provides RsLayout.Phone) { c() } }
    private fun d(name: String, d: at.romeserver.nativ.data.Detail) = phone(name) { DetailContent(DetailState(detail = d, season = 0, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {}) }
    private val text = (movie.overview.orEmpty() + " ").repeat(3)

    @Test fun ohne() = d("p01-ohne-alles", movie.copy(tagline = null, overview = text, progress = null))
    @Test fun balken() = d("p02-mit-balken", movie.copy(tagline = null, overview = text))
    @Test fun alles() = d("p03-balken-und-spruch", movie.copy(overview = text))
    @Test fun lang() = d("p04-langer-spruch", movie.copy(tagline = "Die Zeit läuft ab, und niemand weiß, in welche Richtung sie diesmal läuft", overview = text))
    @Test fun kurz() = d("p05-kurzer-text", movie.copy(tagline = null, overview = "Ein kurzer Text."))
    @Test fun serie() = d("p06-serie", series.copy(overview = text))

    @Test fun sammlungKlein() = shot("p07-sammlung", w = 900, h = 3600, scale = 2f) { CompositionLocalProvider(LocalLayout provides RsLayout.Phone) { DetailContent(sammlungState, "", null, {}, {}, {}, {}, {}, {}, {}) } }
    @Test fun sammlungBreit() = shot("p08-sammlung-breit", w = 1920, h = 1500) { DetailContent(sammlungState, "", null, {}, {}, {}, {}, {}, {}, {}) }
    @Test fun bibliothek() = phone("p09-bibliothek") { at.romeserver.nativ.feature.library.LibraryContent("Filme", at.romeserver.nativ.feature.library.LibraryState(items = sammlung.members!!.map { it.copy(genres = listOf("Science-Fiction", "Abenteuer")) }, loading = false), {}, {}, {}) }

    private val lib = (3..40).map { card(it, listOf("Matrix", "Dark", "Tenet", "Severance", "Dune", "Arrival")[it % 6], "${1990 + it}", played = it % 4 == 0).copy(genres = listOf("Drama", "Action", "Science-Fiction", "Krimi", "Thriller").drop(it % 4).take(2)) }
    @Test fun bibliothekGenre() = shot("p09b-bibliothek-genre", w = 900, h = 2004, scale = 2f, click = androidx.compose.ui.geometry.Offset(300f, 180f)) {
        CompositionLocalProvider(LocalLayout provides RsLayout.Phone) { LibraryContent("Filme", LibraryState(items = lib, loading = false), {}, {}, {}) }
    }

    private val genres = listOf("Drama", "Thriller", "Action", "Abenteuer", "Krimi", "Science-Fiction", "Komödie", "Animation", "Familie", "Horror", "Fantasy", "Mystery")
    private val browse = at.romeserver.nativ.data.genreColors(genres).mapIndexed { i, c -> at.romeserver.nativ.feature.search.Browse("g$i", genres[i], c, if (i == 4) null else "img://${i + 5}") }
    private val stoebern = at.romeserver.nativ.feature.search.SearchState(recent = listOf("kaisermühlen", "club"), browse = browse)
    @Test fun sucheKlein() = phone("p20-suche") { searchPage(stoebern) }
    @Test fun sucheBreit() = shot("p21-suche-breit") { withRail(at.romeserver.nativ.ui.Tab.SUCHE) { at.romeserver.nativ.feature.search.SearchContent(stoebern, false, {}, {}, {}, {}, {}, {}, {}) } }

    @Test fun trefferLaptop() = shot("p22-treffer-laptop", w = 1366, h = 768) { searchResultsPage() }
    @Test fun sucheLaptop() = shot("p23-suche-laptop", w = 1366, h = 768) { withRail(at.romeserver.nativ.ui.Tab.SUCHE) { at.romeserver.nativ.feature.search.SearchContent(stoebern, false, {}, {}, {}, {}, {}, {}, {}) } }
    @Composable private fun treffer(st: at.romeserver.nativ.feature.search.SearchState) = withRail(at.romeserver.nativ.ui.Tab.SUCHE) { at.romeserver.nativ.feature.search.SearchContent(st, false, {}, {}, {}, {}, {}, {}, {}) }
    private val viele = searchHits.copy(filter = "m", topKey = null, sections = listOf(searchHits.sections.first().let { s -> s.copy(rows = (0..13).map { i -> s.rows[i % 4].copy(key = "v$i", image = "img://${i + 3}") }) }))
    @Test fun trefferBreit() = shot("p25-treffer-breit") { treffer(searchHits) }
    @Test fun trefferEineArt() = shot("p26-treffer-eine-art") { treffer(viele) }
    @Test fun trefferEineArtKlein() = phone("p27-treffer-eine-art-handy") { searchPage(viele) }
    @Test fun sucheWartet() = shot("p28-suche-wartet") { treffer(at.romeserver.nativ.feature.search.SearchState(query = "xyz", waiting = true, busy = true)) }
    @Test fun sucheNichts() = phone("p29-suche-nichts") { searchPage(at.romeserver.nativ.feature.search.SearchState(query = "xyz", none = true)) }
    private fun breit(name: String, d: at.romeserver.nativ.data.Detail, w: Int = 1920, h: Int = 1080) = shot(name, w = w, h = h) { withRail(at.romeserver.nativ.ui.Tab.START) { DetailContent(DetailState(detail = d, season = 0, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {}) } }
    @Test fun kopfKurz() = breit("p60-kopf-kurz", series.copy(overview = "Ein kurzer Text.", tagline = null, airTime = null))
    @Test fun kopfNormal() = breit("p61-kopf-normal", series)
    @Test fun kopfLang() = breit("p62-kopf-lang", series.copy(overview = text, tagline = "Bitte versuche, jeden Augenblick gleich zu genießen"))
    @Test fun kopfLaptop() = breit("p63-kopf-laptop", series.copy(overview = text), 1366, 768)
    @Test fun bibliothekBreit() = shot("p65-bibliothek-breit") { withRail(at.romeserver.nativ.ui.Tab.START) { LibraryContent("Filme", LibraryState(items = lib, loading = false), {}, {}, {}) } }
    @Test fun menueRund() = shot("p66-menue", w = 1366, h = 768) {
        withRail(at.romeserver.nativ.ui.Tab.START) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(200.dp)) { at.romeserver.nativ.feature.detail.ShuffleMenu(true, true, {}, {}) } }
    }
    private val unterwegs = at.romeserver.nativ.feature.requests.SeerrUi(ref = filmUi.ref!!.copy(titel = "Dune: Part Two"))
    @Test fun seerrWartet() = shot("p70-seerr-wartet") { withRail(at.romeserver.nativ.ui.Tab.ANFRAGEN) { seerrPage(unterwegs) } }
    @Test fun seerrWartetKlein() = phone("p71-seerr-wartet") { seerrPage(unterwegs) }
    @Test fun seerrFertig() = shot("p72-seerr") { withRail(at.romeserver.nativ.ui.Tab.ANFRAGEN) { seerrPage(filmUi) } }
    @Test fun logos() = shot("p73-logos", w = 1366, h = 300, scale = 2f) {
        at.romeserver.nativ.feature.detail.LinkChips(listOf("Seerr", "IMDb", "TMDB", "TVDB", "Trakt").map { at.romeserver.nativ.data.ExtLink(it, "") }, {}, androidx.compose.ui.Modifier.padding(30.dp))
    }
    @Test fun neuBreit() = shot("p80-was-ist-neu") { at.romeserver.nativ.update.WhatsNewContent(true) {} }
    @Test fun neuKlein() = shot("p82-was-ist-neu-kleines-fenster", w = 1024, h = 576) { at.romeserver.nativ.update.WhatsNewContent(true) {} }
    /** kleines Fenster (Viertel eines 1440p-Bildschirms) */
    @Test fun fensterKlein() = shot("p50-fenster-klein", w = 1024, h = 576) { withRail(at.romeserver.nativ.ui.Tab.START) { at.romeserver.nativ.feature.home.HomeContent(at.romeserver.nativ.feature.home.HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {}) } }
    @Test fun trefferKleinesFenster() = shot("p51-treffer-kleines-fenster", w = 1024, h = 576) { treffer(searchHits) }
    /** schmales Handy, längste Beschriftungen */
    @Test fun bibliothekSchmal() = shot("p09c-bibliothek-schmal", w = 720, h = 1400, scale = 2f) {
        CompositionLocalProvider(LocalLayout provides RsLayout.Phone) { LibraryContent("Filme", LibraryState(items = lib, loading = false, sort = "bewertung"), {}, {}, {}) }
    }
    @Test fun kalenderLaptop() = shot("p24-kalender-laptop", w = 1366, h = 768) {
        val t = java.time.LocalDate.of(2026, 12, 14)
        at.romeserver.nativ.feature.requests.CalendarContent(at.romeserver.nativ.feature.requests.CalendarState((0..9).map { at.romeserver.nativ.data.CalEntry("e$it", at.romeserver.nativ.data.Kind.EPISODE, "Severance", "S3:E$it", "img://$it", t.plusDays((it / 3).toLong())) }, loading = false), {}, {}, {}, today = t)
    }

    private val anmeldung = at.romeserver.nativ.feature.login.LoginState(server = "http://192.168.1.5:8096", url = "http://192.168.1.5:8096", serverName = "Wohnzimmer", user = "romeo", password = "geheimgeheim")
    @Test fun anmelden() = phone("p30-anmelden") { at.romeserver.nativ.feature.login.LoginContent(anmeldung, {}, {}, {}, {}) }
    @Test fun anmeldenLeer() = phone("p31-anmelden-leer") { at.romeserver.nativ.feature.login.LoginContent(at.romeserver.nativ.feature.login.LoginState(), {}, {}, {}, {}) }
    @Test fun anmeldenBreit() = shot("p32-anmelden-breit") { at.romeserver.nativ.feature.login.LoginContent(anmeldung, {}, {}, {}, {}) }
    @Test fun anmeldenServerBreit() = shot("p32a-anmelden-server-breit") { at.romeserver.nativ.feature.login.LoginContent(at.romeserver.nativ.feature.login.LoginState(server = "192.168.1.5:8096"), {}, {}, {}, {}) }
    @Test fun anmeldenFehler() = shot("p33-anmelden-fehler") { at.romeserver.nativ.feature.login.LoginContent(anmeldung.copy(error = "Benutzername oder Passwort stimmt nicht."), {}, {}, {}, {}) }

    @Test fun zufall() = phone("p40-zufall") { at.romeserver.nativ.feature.random.RandomContent(rndIdle, {}, {}, {}, {}, {}) }
    @Test fun zufallTreffer() = phone("p41-zufall-treffer") { at.romeserver.nativ.feature.random.RandomContent(rndIdle.copy(pick = rndPick, strip = listOf("img://3", "img://4", rndPick.posterUrl, "img://7", "img://8")), {}, {}, {}, {}, {}) }

    @Test fun filmDa() = phone("p42-anfragen-film-da") { seerrPage(filmHere) }
    @Test fun anfragen() = phone("p43-anfragen") { at.romeserver.nativ.feature.requests.RequestsContent(reqMany, {}, {}, {}, {}, {}, {}) }

    /** alle zwölf Stimmungen: Knopf, Schrift, Nebenknopf */
    @Test fun stimmungen() = shot("p10-stimmungen", w = 900, h = 1500, scale = 2f) {
        val base = at.romeserver.nativ.design.Rs.colors
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier) {
            tones().forEach { m ->
                CompositionLocalProvider(at.romeserver.nativ.design.LocalRsColors provides base.withMood(m)) {
                    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp), modifier = androidx.compose.ui.Modifier.padding(8.dp)) {
                        at.romeserver.nativ.design.PlayButton("Fortsetzen", Icons.Rounded.PlayArrow) {}
                        at.romeserver.nativ.design.CircleButton(Icons.Rounded.Check, "") {}
                        at.romeserver.nativ.design.RsText("Mehr anzeigen", at.romeserver.nativ.design.Rs.type.button, at.romeserver.nativ.design.Rs.colors.accentText)
                    }
                }
            }
        }
    }

    @Test fun stimmungLesbar() = tones().forEach { m ->
        val k = { a: Color, b: Color -> (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f) }
        org.junit.Assert.assertTrue("Knopf ${k(m.on, m.fill)}", k(m.on, m.fill) >= 4.4f)
    }

    /** einfarbige Bilder rund um den Farbkreis durch die echte Erkennung */
    private fun tones() = (0 until 360 step 15).mapNotNull { h ->
        val c = java.awt.Color.getHSBColor(h / 360f, 0.75f, 0.8f)
        at.romeserver.nativ.design.Mood.of(List(64) { at.romeserver.nativ.design.Mood.Px(c.red, c.green, c.blue, 1.0) })
    }.distinctBy { it.fill }
}
