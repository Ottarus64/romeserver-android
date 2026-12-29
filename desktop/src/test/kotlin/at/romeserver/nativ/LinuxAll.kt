package at.romeserver.nativ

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
import org.junit.Test

/** alle übrigen Bildschirme wie am Handy, hier in 16:9 (Namen mit „m“) */
class LinuxAll : DesktopShots() {
    @Test fun detailMoodBlue() = shot("m14-detail-stimmung-blau", moodOf(0x1E3A5A, 0x2E5A84, 0x0E1620, 0x6A8AA8)) {
        DetailContent(DetailState(detail = movie.copy(backdropUrl = "img://5"), similar = sections[2].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun detailMoodGold() = shot("m15-detail-stimmung-gold", moodOf(0xC8961E, 0x8A5A10, 0x1A1208, 0xE8C860)) {
        DetailContent(DetailState(detail = series.copy(backdropUrl = "img://4"), season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun profileSwitch() = shot("m68-profilwechsel") {
        Box(Modifier.fillMaxSize()) { at.romeserver.nativ.ui.SwitchCurtainFrame("Romeo", null, "Anna", null, 1f, 0.85f, 0.6f, 0f) }
    }

    /** Abschnitte der Einstellungen auf Spalten: der Reihe nach, die höchste Spalte so niedrig wie möglich */
    @Test fun columns() {
        fun split(h: List<Int>, n: Int) = at.romeserver.nativ.design.splitEven(h, n).toList()
        org.junit.Assert.assertEquals(listOf(0, 2, 3), split(listOf(100, 100, 200), 2))
        org.junit.Assert.assertEquals(listOf(0, 1, 4), split(listOf(500, 100, 100, 100), 2))
        org.junit.Assert.assertEquals(listOf(0, 1, 2, 3), split(listOf(10, 10, 10), 3))
        org.junit.Assert.assertEquals(listOf(0, 3), split(listOf(10, 10, 10), 1))
    }

    @Test fun settingsUsers() = shot("m67-einstellungen-konto") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "konto", onRights = {})
    }

    @Test fun settingsPlay() = shot("m65-einstellungen-wiedergabe") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "wiedergabe")
    }

    @Test fun settingsLang() = shot("m66-einstellungen-sprache") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "sprache",
            lang = at.romeserver.nativ.player.LangMemory.Prefs(listOf(at.romeserver.nativ.player.LangMemory.Rule("eng", "eng"), at.romeserver.nativ.player.LangMemory.Rule("deu", "none"), at.romeserver.nativ.player.LangMemory.Rule("jpn", "deu")), true, 12))
    }

    @Test fun settingsTerrakotta() = shot("m17-einstellungen-terrakotta", RsColors.of(Palette.accent("Terrakotta"), Palette.ground("schwarz"))) {
        SettingsContent(LookPrefs(accent = "Terrakotta", ground = "schwarz", mood = MoodMode.UEBERALL), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "aussehen")
    }

    @Test fun settingsLookAll() = shot("m17b-einstellungen-aussehen-ganz", h = 2300) {
        SettingsContent(LookPrefs(spotFrom = listOf("liked", "fresh")), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "aussehen")
    }

    /** fertig geschaut: „Neu starten“ statt „Fortsetzen“ */
    @Test fun detailFinished() = shot("m87-detail-neu-starten") {
        DetailContent(DetailState(detail = movie.copy(played = true, progress = null, remainMin = null)), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    /** Startseite: „Bald da“ (lädt), „Demnächst“ (erscheint erst) */
    @Test fun soonRows() = shot("m88-bald-da-demnaechst", h = 860) {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 20.dp)) {
            at.romeserver.nativ.feature.home.LoadingShelf(soonHome.loading) {}
            at.romeserver.nativ.feature.home.ComingShelf(soonHome.coming, calDay, {}) {}
        }
    }

    @Test fun detailSeriesList() = shot("m20-detail-serie-liste") {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps), view = EpView.LISTE), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun seasonSheet() = shot("m22-staffelwahl") {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {}, seasonSheet = true)
    }

    @Test fun episodePage() = shot("m23-folge", moodOf(0x1E3A5A, 0x2E5A84, 0x0E1620, 0x6A8AA8)) {
        overSeries { EpisodeContent(EpisodeState(detail = episode, all = eps), "", "img://24", {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
    }

    @Test fun episodeLong() = shot("m24-folge-lang") {
        val long = episode.copy(overview = episode.overview + " " + episode.overview + " " + episode.overview)
        overSeries { EpisodeContent(EpisodeState(detail = long, all = eps), "", "img://24", {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
    }

    @Test fun episodeLoading() = shot("m25-folge-laedt") {
        overSeries { EpisodeContent(EpisodeState(), "Goodbye, Mrs. Selvig", "img://24", {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
    }

    @Test fun settingsConnection() = shot("m28-einstellungen-verbindung") {
        SettingsContent(
            LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "verbindung",
            conn = ConnUi(
                status = "Über Tailscale · 84 ms", kind = 2, local = "192.168.68.50:8096", tailscale = "romeserver.tail4f2a.ts.net:8096",
                testLocal = false to "keine Antwort", testTailscale = true to "erreichbar · 84 ms · Romeserver",
            ),
        )
    }

    @Test fun connectionPill() = shot("m29-hinweis-tailscale") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize()) { ConnectionPill("Tailscale", 2, Modifier.align(Alignment.TopCenter)) }
    }

    @Test fun homeOfflineMitReihen() = shot("m79-start-offline-mit-downloads") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false, offline = true, twoWays = true, downloads = 3), "Romeo", {}, {}, {}, {})
    }

    @Test fun seenRepair() = shot("m80-staffel-gesehen-zufall") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(Rs.colors.bg).padding(top = 40.dp)) {
            val two = listOf(
                at.romeserver.nativ.data.SeasonRef("s1", "Staffel 1", played = true, unplayed = 0, year = 1997, count = 13),
                at.romeserver.nativ.data.SeasonRef("s2", "Staffel 2", unplayed = 18, year = 1998, count = 18),
            )
            at.romeserver.nativ.feature.detail.PhoneSeasons(two, 0, null, EpView.REIHE, {}, {}, {}, {}, {}, false, {})
            Box(Modifier.padding(top = 24.dp))
            at.romeserver.nativ.feature.detail.PhoneSeasons(two, 1, null, EpView.REIHE, {}, {}, {}, {}, {}, true, {})
        }
    }

    @Test fun connectionPills() = shot("m29b-hinweise-alle") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(Rs.colors.bg), horizontalAlignment = Alignment.CenterHorizontally) {
            ConnectionPill("Heimnetz", 1)
            ConnectionPill("Tailscale", 2)
            ConnectionPill("Server nicht erreichbar", 3)
            ConnectionPill("Kein Netz", 3)
        }
    }

    @Test fun splash() = shot("m30-startbild") {
        at.romeserver.nativ.design.SplashFrame(ring = 1f, tri = 1f, word = 1f, glow = 1f)
    }

    @Test fun splashNoWord() = shot("m32-startbild-vor-schrift") {
        at.romeserver.nativ.design.SplashFrame(ring = 1f, tri = 1f, word = 0f, glow = 1f)
    }

    @Test fun splashBuilding() = shot("m31-startbild-aufbau") {
        at.romeserver.nativ.design.SplashFrame(ring = 0.8f, tri = 0.35f, word = 0.2f, glow = 0.5f)
    }

    @Test fun offline() = shot("m32-offline") {
        HomeContent(HomeState(loading = false, error = "keine Antwort", offline = true, twoWays = true), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }

    @Test fun offlineWithContent() = shot("m33-offline-mit-inhalt") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false, offline = true), "Romeo", {}, {}, {}, {})
    }

    @Test fun updateAvailable() = shot("m35-update-verfuegbar", content = settingsWith(at.romeserver.nativ.update.UpdateState.Available(rel)))

    @Test fun updateLoading() = shot("m36-update-laedt", content = settingsWith(at.romeserver.nativ.update.UpdateState.Downloading(rel, 0.42f)))

    @Test fun detailLoading() = shot("m09-detail-laedt") {
        DetailContent(DetailState(), "Tenet", "img://4", {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun merkliste() = shot("m10-merkliste") {
        val cards = (3..14).map { card(it, listOf("Matrix", "Dark", "Tenet", "Severance", "Dune", "Arrival")[it % 6], "${1990 + it}") }
        MerklisteContent(MerklisteState(items = cards, loading = false), {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.MERKLISTE, true, {}) }
    }

    @Test fun randomFilter() = shot("m40-zufall-auswahl") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
        at.romeserver.nativ.feature.random.RandomContent(rndIdle, {}, {}, {}, {}, {})
    }

    @Test fun randomResult() = shot("m41-zufall-treffer") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
        at.romeserver.nativ.feature.random.RandomContent(rndIdle.copy(pick = rndPick, strip = listOf("img://3", "img://4", rndPick.posterUrl, "img://7", "img://8"), roll = 0), {}, {}, {}, {}, {})
    }

    @Test fun randomNone() = shot("m41b-zufall-nichts") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
        at.romeserver.nativ.feature.random.RandomContent(rndIdle.copy(count = 0, strip = emptyList()), {}, {}, {}, {}, {})
    }

    /** ganze Seite am Handy von oben bis Stöbern */
    @Test fun anfragenGanz() = shot("p44-anfragen-ganz", w = 450, h = 4600, scale = 1f) {
        androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalLayout provides at.romeserver.nativ.design.RsLayout.Phone) { at.romeserver.nativ.feature.requests.RequestsContent(reqWide, {}, {}, {}, {}, {}, {}) }
    }

    /** Studios am Handy */
    @Test fun stoebern() = shot("p45-stoebern", w = 900, h = 2004, scale = 2f) {
        val l = (1..7).map { at.romeserver.nativ.data.SeerrLogo(it, "Studio $it", null) }
        androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalLayout provides at.romeserver.nativ.design.RsLayout.Phone) {
            at.romeserver.nativ.feature.requests.LogosContent("Studios", l, {}, {})
        }
    }

    private val reqWide get() = reqState.copy(
        picks = listOf(reqState.pick!!) + seerrRow.map { it.copy(status = "") }.take(4), whys = mapOf("serie:1301" to "Passt zu „Severance“ und „Better Call Saul“"),
    )

    @Test fun requests() = shot("m42-anfragen", w = 2560, h = 1440, scale = 1.25f) {
        withRail(Tab.ANFRAGEN) { requestsPage(reqWide) }
    }

    /** die ganze Seite auf einen Blick (sehr hohes Fenster) */
    @Test fun requestsLong() = shot("m42b-anfragen-ganz", h = 3300) {
        withRail(Tab.ANFRAGEN) { requestsPage(reqWide) }
    }

    @Test fun requestsUltra() = shot("m42d-anfragen-21zu9", w = 3440, h = 3000, scale = 1.25f) { withRail(Tab.ANFRAGEN) { requestsPage(reqWide) } }

    /** neues Konto: noch nichts geschaut, nichts angefragt */
    @Test fun requestsNew() = shot("m42e-anfragen-neu", h = 1900) {
        withRail(Tab.ANFRAGEN) { requestsPage(reqWide.copy(fy = null, fyDone = true, gaps = null, arrived = emptyList(), req = reqState.req!!.copy(eintraege = emptyList(), alle = false))) }
    }

    @Test fun requestsLaptop() = shot("m42c-anfragen-laptop", w = 1366, h = 768) {
        withRail(Tab.ANFRAGEN) { requestsPage(reqWide) }
    }

    @Test fun randomBig() = shot("m41c-zufall-1440p", w = 2560, h = 1440, scale = 1.25f) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
        at.romeserver.nativ.feature.random.RandomContent(rndIdle.copy(pick = rndPick, strip = listOf("img://3", "img://4", rndPick.posterUrl, "img://7", "img://8"), roll = 0), {}, {}, {}, {}, {})
    }

    @Test fun randomLaptop() = shot("m41d-zufall-laptop", w = 1366, h = 768) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)))
        at.romeserver.nativ.feature.random.RandomContent(rndIdle, {}, {}, {}, {}, {})
    }

    @Test fun updatePrompt() = shot("m86-update-hinweis") {
        at.romeserver.nativ.update.UpdatePromptContent(
            at.romeserver.nativ.update.UpdateState.Available(at.romeserver.nativ.update.Release("n-2.0.73", "", 31_000_000, "", listOf("Player: Zeitleiste ohne Lücken", "Nächste Folge: 30 Sekunden Zeit", "Hinweis bei neuen Versionen"))),
            {}, {}, {},
        )
    }

    @Test fun taste() = shot("m84-was-gefaellt-dir") {
        at.romeserver.nativ.feature.requests.TasteContent(
            at.romeserver.nativ.feature.requests.TasteState(items = tasteItems, picked = listOf(tasteItems[1], tasteItems[4], tasteItems[8])), {}, {}, {},
        )
    }

    /** Pflicht beim ersten Öffnen: kein Zurück, erst mit drei Titeln geht es weiter */
    @Test fun tasteGate() = shot("m84b-was-gefaellt-dir-pflicht") {
        at.romeserver.nativ.feature.requests.TasteContent(at.romeserver.nativ.feature.requests.TasteState(items = tasteItems, picked = listOf(tasteItems[1])), {}, {}, null)
    }

    // „Nicht interessiert“ lässt sich hier zurücknehmen
    @Test fun tasteNope() = shot("m85-geschmack-zurueckholen") {
        at.romeserver.nativ.feature.requests.TasteContent(
            at.romeserver.nativ.feature.requests.TasteState(items = tasteItems, nope = (1..4).map { at.romeserver.nativ.feature.requests.Nope("film", it, "Titel $it", poster = "img://${it + 4}") }), {}, {}, {},
        )
    }

    // Stöbern auf eigenen Seiten
    @Test fun best() = shot("m83-bestbewertet") { at.romeserver.nativ.feature.requests.BestContent(bestState, {}, {}, {}) }
    @Test fun browseGenres() = shot("m83b-genres") { at.romeserver.nativ.feature.requests.GenresContent(browseGenres, { _, _ -> }, {}) }

    @Test fun requestsDown() = shot("m43-anfragen-nicht-erreichbar") {
        requestsPage(at.romeserver.nativ.feature.requests.RequestsState(down = true))
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.ANFRAGEN, true, {}) }
    }

    @Test fun seerrList() = shot("m44-anfragen-liste") {
        at.romeserver.nativ.feature.requests.SeerrListContent(
            "Action", at.romeserver.nativ.feature.requests.SeerrListState(items = seerrRow + seerrRow.map { it.copy(tmdb = it.tmdb + 50) }, page = 1, pages = 3, loading = false, sortable = true), {}, {}, {}, {},
        )
    }

    @Test fun studioList() = shot("m63-studio") {
        at.romeserver.nativ.feature.requests.SeerrListContent(
            "A24", at.romeserver.nativ.feature.requests.SeerrListState(items = seerrRow + seerrRow.map { it.copy(tmdb = it.tmdb + 50) }, page = 1, pages = 3, loading = false, sortable = true),
            {}, {}, {}, {}, logo = "img://25",
        )
    }

    @Test fun way() = shot("m45-meine-anfragen", h = 1500) { at.romeserver.nativ.feature.requests.WayContent(wayD, wayR, {}) }

    /** ohne Rechte auf Downloads, eigene Anfragen */
    @Test fun wayPlain() = shot("m45b-meine-anfragen-einfach") {
        at.romeserver.nativ.feature.requests.WayContent(at.romeserver.nativ.feature.requests.DownloadsState(me = rsMe.copy(admin = false, rechte = at.romeserver.nativ.data.RsRechte("aus"))), wayR.copy(manage = false, doneOpen = false), {})
    }

    @Test fun wayEmpty() = shot("m45c-meine-anfragen-nichts") { at.romeserver.nativ.feature.requests.WayContent(wayD.copy(d = dl.copy(eintraege = emptyList(), verlauf = emptyList(), tempo = 0)), at.romeserver.nativ.feature.requests.WayRequests(loaded = true), {}) }

    @Test fun seerrFilmPage() = shot("m46-anfragen-film") { seerrPage(filmUi) }

    @Test fun seerrRequestSheet() = shot("m59-anfrage-blatt") { seerrPage(filmUi.copy(sheet = true)) }

    @Test fun seerrSeriesRequest() = shot("m60-anfrage-blatt-serie") {
        seerrPage(at.romeserver.nativ.feature.requests.SeerrUi(ref = at.romeserver.nativ.feature.requests.SeerrRef("serie", 2, "The Last of Us", "img://7", "img://21"), d = seriesD, sel = setOf(2, 3), sheet = true))
    }

    @Test fun seerrSeason() = shot("m61-staffel-blatt") {
        seerrPage(at.romeserver.nativ.feature.requests.SeerrUi(
            ref = at.romeserver.nativ.feature.requests.SeerrRef("serie", 2, "The Last of Us", "img://7", "img://21"), d = seriesD,
            season = at.romeserver.nativ.feature.requests.SeasonUi(2, "Staffel 2", "img://8", at.romeserver.nativ.data.SeerrSeasonInfo(2, "Staffel 2", "Fünf Jahre später: Joel und Ellie haben sich in Jackson ein neues Leben aufgebaut.", "img://8", seerrEps)),
        ))
    }

    /** Staffeln der Seerr-Seite: Auswahl, Stand, Folgen mit Wertung */
    /** Staffeln und Folgen am Handy: zum Wischen und als Liste */
    private fun phoneSeries(v: EpView) = DetailState(
        detail = series.copy(seasons = series.seasons + at.romeserver.nativ.data.SeasonRef("se3", "Staffel 3", unplayed = 8, count = 8)), season = 1, view = v, similar = sections[2].cards,
        episodes = mapOf("se2" to eps + eps[2].copy(id = "e4", title = "Woe’s Hollow", label = "Folge 4", index = 4, rating = 9.1f, overview = "Ein Ausflug in die Kälte bringt das Team an seine Grenzen, und einer von ihnen ahnt längst, warum.")),
    )
    @Test fun phoneEpisodes() = shot("04b-serie-handy", w = 824, h = 3300, scale = 2f) { DetailContent(phoneSeries(EpView.REIHE), "", null, {}, {}, {}, {}, {}, {}, {}) }
    /** „Wie bisher“: Staffelposter und die alten Folgenkarten */
    @Test fun phoneEpisodesOld() = shot("04d-serie-handy-bisher", w = 824, h = 3300, scale = 2f) { DetailContent(phoneSeries(EpView.REIHE).copy(oldEpisodes = true), "", null, {}, {}, {}, {}, {}, {}, {}) }
    @Test fun phoneEpisodesList() = shot("04c-serie-handy-liste", w = 824, h = 3700, scale = 2f) { DetailContent(phoneSeries(EpView.LISTE), "", null, {}, {}, {}, {}, {}, {}, {}) }
    @Test fun seerrSeasons() = shot("m61b-staffeln", h = 620) {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(top = 40.dp)) { at.romeserver.nativ.feature.requests.SeasonsPart(seriesUi, seriesD.staffeln!!, {}, {}) }
    }
    @Test fun seerrSeasonsPhone() = shot("61b-staffeln-handy", w = 824, h = 3300, scale = 2f) { seerrPage(seriesUi) }
    @Test fun requestsPhone() = shot("57b-anfragen-handy", w = 824, h = 5000, scale = 2f) {
        androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.feature.requests.LocalScores provides mapOf("film201" to at.romeserver.nativ.data.Score(7.9, 100_000))) { requestsPage(reqMany) }
    }
    /** Menü einer Einstellung und die Suche darin */
    @Test fun settingsMenu() = shot("65b-einstellung-menue", w = 640, h = 560, scale = 2f) {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.background(at.romeserver.nativ.design.Rs.colors.surface2)) {
            at.romeserver.nativ.design.ValueChoices(at.romeserver.nativ.data.MoodMode.entries.map { at.romeserver.nativ.design.Opt(it, it.label, it.hint) }, at.romeserver.nativ.data.MoodMode.ADAPTIV, null) {}
        }
    }
    @Test fun settingsFind() = shot("m65c-einstellung-suche") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, onAdmin = {}, startFind = "untertitel")
    }
    @Test fun settingsPhone() = shot("65d-einstellungen-handy", w = 824, h = 2600, scale = 2f) {
        androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.feature.settings.LocalFoldsOpen provides true) {
            SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "aussehen", onWidget = {})
        }
    }
    @Test fun settingsPlayPhone() = shot("65e-einstellungen-handy-wiedergabe", w = 824, h = 1900, scale = 2f) {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "wiedergabe")
    }

    @Test fun seerrCollection() = shot("m62-sammlung") {
        at.romeserver.nativ.feature.requests.SeerrCollectionContent(
            "Dune – Die Sammlung", "img://6", "img://22",
            at.romeserver.nativ.feature.requests.CollUi(at.romeserver.nativ.data.SeerrCollection(9, "Dune – Die Sammlung", "Die Saga um Paul Atreides und den Wüstenplaneten Arrakis.", "img://6", "img://22",
                listOf(si(1, "Dune", y = "2021", st = "verfuegbar"), si(2, "Dune: Part Two", y = "2024", st = "verfuegbar"), si(3, "Dune: Part Three", y = "2026")))),
            onRequestAll = {}, onItem = {}, onBack = {},
        )
    }

    @Test fun wayMenu() = shot("m48-meine-anfragen-menue") {
        at.romeserver.nativ.feature.requests.WayContent(wayD, wayR, {})
        at.romeserver.nativ.design.CardMenuSheet(at.romeserver.nativ.feature.requests.wayMenu(at.romeserver.nativ.feature.requests.way(wayR.open, wayR.done, wayD.d, true, true).first { it.title == "Sinners" }, true, true, {}, {}, { _, _ -> }, { _, _ -> }, {})) {}
    }

    @Test fun wayAdd() = shot("m49-meine-anfragen-nzb") {
        val st = at.romeserver.nativ.feature.requests.DownloadsState(me = rsMe, d = dl.copy(eintraege = emptyList(), verlauf = emptyList(), tempo = 0), addOpen = true, kat = "filme",
            uploads = listOf(at.romeserver.nativ.feature.requests.Upload(1, "Sinners.2025.2160p.nzb", "ok"), at.romeserver.nativ.feature.requests.Upload(2, "kaputt.nzb", "fehler", "Das ist keine NZB-Datei")))
        at.romeserver.nativ.feature.requests.WayContent(st, at.romeserver.nativ.feature.requests.WayRequests(loaded = true), {}, add = { at.romeserver.nativ.feature.requests.AddPanel(st, listOf("filme", "serien"), {}, {}, {}, {}, {}) })
    }

    @Test fun rights() = shot("m50-rechte") {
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

    @Test fun calendar() = shot("m51-kalender") { withRail { at.romeserver.nativ.feature.requests.CalendarContent(at.romeserver.nativ.feature.requests.CalendarState(calEntries, loading = false), {}, {}, {}, today = calDay) } }
    @Test fun calendarMonth() = shot("m51c-kalender-monat") { at.romeserver.nativ.feature.requests.CalendarContent(at.romeserver.nativ.feature.requests.CalendarState(calEntries, loading = false), {}, {}, {}, today = calDay, startMonth = true) }
    @Test fun calendarCinema() = shot("m51b-kalender-kino") { at.romeserver.nativ.feature.requests.CalendarContent(at.romeserver.nativ.feature.requests.CalendarState(calEntries, loading = false, filter = "kino"), {}, {}, {}, today = calDay) }

    @Test fun searchRecent() = shot("m52-suche") {
        val g = listOf("Action", "Komödie", "Drama", "Krimi", "Science-Fiction", "Animation", "Thriller", "Dokumentation")
        val cols = at.romeserver.nativ.data.genreColors(g)
        searchPage(at.romeserver.nativ.feature.search.SearchState(
            recent = listOf("dune", "severance", "christopher nolan"),
            browse = g.mapIndexed { i, n -> at.romeserver.nativ.feature.search.Browse("g$i", n, cols[i], "img://${20 + i}") },
        ))
    }

    @Test fun searchResults() = shot("m53-suche-treffer") { searchResultsPage() }

    @Test fun person() = shot("m54-person") {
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

    @Test fun cardMenu() = shot("m55-karte-menue") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)))
        at.romeserver.nativ.design.CardMenuSheet(
            at.romeserver.nativ.design.CardMenu("Severance", "S2:E4 · Woe's Hollow", "img://24", listOf(
                at.romeserver.nativ.design.MenuAction("Zur Serie", androidx.compose.material.icons.Icons.Rounded.Tv) {},
                at.romeserver.nativ.design.MenuAction("Aus „Weiter ansehen“ entfernen", androidx.compose.material.icons.Icons.Rounded.RemoveCircleOutline, danger = true) {},
            )),
        ) {}
    }

    @Test fun toast() = shot("m56-hinweis-rueckgaengig") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            at.romeserver.nativ.design.ToastBar(at.romeserver.nativ.design.Toast("Aus „Weiter ansehen“ entfernt", "Rückgängig") {}, Modifier.padding(bottom = 104.dp, start = 12.dp, end = 12.dp)) {}
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }

    @Test fun homeTailscale() = shot("m70-start-tailscale") {
        androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalViaTailscale provides true) {
            HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        }
    }

    @Test fun connPill() = shot("m71-verbindung-meldung") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF16171A))) {
            at.romeserver.nativ.ui.ConnectionPill("Tailscale", 2, Modifier.align(Alignment.TopCenter))
        }
    }

    @Test fun homeLoading() = shot("m02-start-laedt") {
        HomeContent(HomeState(loading = true), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
    }

    @Test fun homeError() = shot("m03-start-fehler") {
        HomeContent(HomeState(loading = false, error = "timeout"), "Romeo", {}, {}, {}, {})
    }

    @Test fun barMerkliste() = shot("m04-leiste-merkliste") {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.MERKLISTE, true, {}) }
    }

    @Test fun settingsQuick() = shot("m72-einstellungen-quickconnect") {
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

    @Test fun homeEdit() = shot("m73-startseite-anpassen") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)))
        at.romeserver.nativ.feature.home.HomeEditSheet(listOf("resume", "nextup", "library", "watchlist", "latm", "lats"), {}, {})
    }

    /** Downloads als Bereich der Einstellungen: rechts neben der Liste */
    @Test fun downloadsPane() = shot("m74b-downloads-einstellungen") {
        withRail(settings = true) {
            SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "downloads", onAdmin = {}, devicePane = { downloads(null) })
        }
    }

    @Test fun deviceDownloads() = shot("m74-downloads") { downloads({}) }
    @Test fun deviceDownloadsOpen() = shot("m74c-downloads-folgen") { withRail(settings = true) { downloads({}, setOf("s:Severance")) } }

    @Composable private fun downloads(back: (() -> Unit)?, open: Set<String> = emptySet()) {
        at.romeserver.nativ.feature.offline.DownloadsContent(
            listOf(
                dl("1", "film", "Dune: Part Two", "fertig", "mittel", pos = 2_400_000),
                dl("2", "film", "Interstellar", "laedt", "hoch").copy(speed = "12× Echtzeit · noch 4 min · QSV"),
                dl("3", "folge", "Hallo, Ms. Cobel", "fertig", "klein", 2, 1, "Severance", played = true),
                dl("4", "folge", "Goodbye, Mrs. Selvig", "fehler", "klein", 2, 2, "Severance"),
                dl("5", "folge", "Das magische Xylophon", "laedt", "original", 1, 1, "Bluey"),
                dl("6", "folge", "Who Is Alive?", "fertig", "mittel", 2, 7, "Severance", pos = 1_200_000),
            ),
            5_200_000_000, 38_000_000_000, true, {}, {}, {}, {}, back, startOpen = open,
        )
    }

    @Test fun downloadSheet() = shot("m75-herunterladen") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)))
        at.romeserver.nativ.feature.offline.DownloadSheet(
            at.romeserver.nativ.data.OfflineOffer("Dune: Part Two", 9_960_000, 64_000_000_000, 1, listOf("1"), "hevc", 3840, 2160, 48_000_000, "DOVIWithHDR10"),
            null, 38_000_000_000, true, { _, _ -> }, {}, {},
        )
    }

    @Test fun downloadSheetOwn() = shot("m76-herunterladen-kleine-quelle") {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)))
        at.romeserver.nativ.feature.offline.DownloadSheet(
            at.romeserver.nativ.data.OfflineOffer("Mit dem Rücken zur Wand", 3_561_000, 1_200_000_000, 1, listOf("1"), "h264", 1280, 720, 2_600_000, ""),
            null, 38_000_000_000, true, { _, _ -> }, {}, {}, startPick = "s2",
        )
    }

    @Test fun downloadSettings() = shot("m77-download-einstellungen") {
        at.romeserver.nativ.feature.offline.DownloadSettingsContent(
            at.romeserver.nativ.data.OfflineLadder.DEFAULT, at.romeserver.nativ.feature.offline.LadderFrom.ADMIN, hasServer = true, admin = true,
            wifiOnly = true, msg = null, {}, {}, {}, {}, {}, {}, startOpen = 1,
        )
    }

    @Test fun downloadServerCheck() = shot("m78-server-check") {
        val o = org.json.JSONObject().put("HardwareAccelerationType", "qsv").put("EnableHardwareEncoding", true)
            .put("HardwareDecodingCodecs", org.json.JSONArray(listOf("h264", "hevc"))).put("EnableDecodingColorDepth10Hevc", false)
            .put("EnableTonemapping", true).put("EnableVppTonemapping", false).put("AllowHevcEncoding", true).put("EncoderPreset", "veryfast")
        at.romeserver.nativ.feature.offline.DownloadSettingsContent(
            at.romeserver.nativ.data.OfflineLadder.DEFAULT, at.romeserver.nativ.feature.offline.LadderFrom.STANDARD, hasServer = false, admin = true,
            wifiOnly = true, msg = null, {}, {}, {}, {}, {}, {},
            hints = at.romeserver.nativ.data.ServerCheck.hints(o),
        )
    }

    @Test fun loginKonto() = shot("m69a-anmelden-konto") {
        LoginContent(LoginState(server = "192.168.1.5:8096", url = "http://192.168.1.5:8096", serverName = "Wohnzimmer", user = "benutzer"), {}, {}, {}, {})
    }

    @Test fun loginQuick() = shot("m69-anmelden-quickconnect") {
        LoginContent(LoginState(server = "192.168.1.5:8096", url = "http://192.168.1.5:8096", quickCode = "482913"), {}, {}, {}, {})
    }

    @Test fun loginError() = shot("m06-anmelden-fehler") {
        LoginContent(LoginState(server = "192.168.1.5", user = "benutzer", password = "x", error = "Server nicht gefunden.\nhttp://192.168.1.5:8096: keine Antwort (Zeitüberschreitung)\nhttp://192.168.1.5: Verbindung abgelehnt / nicht erreichbar\nhttps://192.168.1.5: kein HTTPS"), {}, {}, {}, {})
    }
}
