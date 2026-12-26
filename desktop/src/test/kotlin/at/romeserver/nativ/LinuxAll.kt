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
        fun split(h: List<Int>, n: Int) = at.romeserver.nativ.feature.settings.splitEven(h, n).toList()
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

    /** „Bald da“ mit Ladestand: lädt, fertig (wird eingelesen), genehmigt */
    @Test fun soonPercent() = shot("m88-bald-da-prozent", h = 520) {
        at.romeserver.nativ.feature.requests.Shelf("Bald da", listOf(reqs[0], reqs[1].copy(status = "laedt", prozent = 100), reqs[2].copy(status = "genehmigt")), key = { it.id }, caption = "angefragt") { r ->
            at.romeserver.nativ.feature.requests.SoonCard(r, 180.dp) {}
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

    @Test fun homeOfflineMitReihen() = shot("m79-start-offline-statt-reihen") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false, offline = true, offlineView = true, twoWays = true, downloads = 3), "Romeo", {}, {}, {}, {})
    }

    @Test fun seenRepair() = shot("m80-staffel-gesehen-zufall") {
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

    /** ganze Seite am Handy (reqWide: mit Tafel, Rangliste und Stöbern) */
    @Test fun anfragenGanz() = shot("p44-anfragen-ganz", w = 450, h = 7750, scale = 1f) {
        androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalLayout provides at.romeserver.nativ.design.RsLayout.Phone) { at.romeserver.nativ.feature.requests.RequestsContent(reqWide, {}, {}, {}, { _, _ -> }, {}, {}, {}, {}) }
    }

    /** Stöbern am Handy: erst vier Zeilen, nach einem Tipp auf „Alle zeigen“ der Rest */
    @Test fun stoebern() = listOf(false, true).forEach { tap ->
        val logos = (1..5).map { at.romeserver.nativ.data.SeerrLogo(it, "Sender $it", null) }
        shot("p45-stoebern${if (tap) "-alle" else ""}", w = 900, h = 1700, scale = 2f, click = if (tap) androidx.compose.ui.geometry.Offset(450f, 1236f) else null) {
            androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalLayout provides at.romeserver.nativ.design.RsLayout.Phone) {
                Box(Modifier.fillMaxSize().background(Rs.colors.bg)) { at.romeserver.nativ.feature.requests.Browse(reqWide.copy(sender = at.romeserver.nativ.data.SeerrSender(logos, logos))) { _, _ -> } }
            }
        }
    }

    private val reqWide get() = reqState.copy(
        picks = listOf(reqState.pick!!) + seerrRow.map { it.copy(status = "") }.take(4),
        fy = reqState.fy!!.copy(
            items = (1..9).map { si(it + 600, listOf("Heat", "Sicario", "Prisoners", "Alien", "Drive", "Her", "Dark", "Blade Runner", "Zodiac")[it - 1]) },
            weil = listOf("Dune", "The Bear").mapIndexed { k, t ->
                at.romeserver.nativ.feature.requests.ForYou.Because(t, "film", (1..8).map { si(it + 700 + k * 20, listOf("Foundation", "Arrival", "Interstellar", "Ad Astra", "Moon", "Sunshine", "Gravity", "Solaris")[it - 1]).copy(genres = listOf(18, 878), text = "Ein Mathematiker sagt den Untergang des Imperiums voraus und sammelt eine kleine Gruppe um sich, die das Wissen der Menschheit retten soll.") })
            },
        ),
        whys = mapOf("serie:1301" to "Gerade angesagt – und passt zu „Severance“"),
        genres = reqState.genres!!.copy(film = listOf("Action", "Abenteuer", "Animation", "Komödie", "Krimi", "Dokumentarfilm", "Drama", "Familie", "Fantasy", "Historie", "Horror").mapIndexed { i, n -> at.romeserver.nativ.data.SeerrGenre(i + 1, n, "img://${20 + i % 6}") }),
    )

    @Test fun requests() = shot("m42-anfragen", w = 2560, h = 1440, scale = 1.25f) {
        withRail(Tab.ANFRAGEN) { requestsPage(reqWide) }
    }

    /** die ganze Seite auf einen Blick (sehr hohes Fenster) */
    @Test fun requestsLong() = shot("m42b-anfragen-ganz", h = 5200) {
        withRail(Tab.ANFRAGEN) { requestsPage(reqWide) }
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

    @Test fun seriesGaps() = shot("m85-filmreihen-luecken") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(vertical = 16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
            at.romeserver.nativ.feature.requests.TastePrompt(listOf("img://3", "img://5", "img://7"), {})
            reihen.forEach { r -> androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 15.dp)) { at.romeserver.nativ.feature.requests.SeriesGapCard(r, 300.dp) {} } }
        }
    }

    @Test fun requestJourney() = shot("m83-anfrage-weg") {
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

    @Test fun myRequests() = shot("m45-anfragen-alle") {
        at.romeserver.nativ.feature.requests.MyRequestsContent(
            at.romeserver.nativ.feature.requests.MyRequestsState(items = reqs, page = 1, pages = 1, loading = false,
                res = at.romeserver.nativ.data.RsRequests(reqs, 1, 4, alle = true, entscheiden = true, zahl = at.romeserver.nativ.data.RsZahl(4, 1, 2, 1))),
            {}, {}, {}, { _, _ -> }, {},
        )
    }

    @Test fun seerrFilmPage() = shot("m46-anfragen-film") { seerrPage(filmUi) }

    @Test fun seerrRequestSheet() = shot("m59-anfrage-blatt") { seerrPage(filmUi.copy(sheet = true)) }

    @Test fun seerrSeriesRequest() = shot("m60-anfrage-blatt-serie") {
        seerrPage(at.romeserver.nativ.feature.requests.SeerrUi(ref = at.romeserver.nativ.feature.requests.SeerrRef("serie", 2, "The Last of Us", "img://7", "img://21"), d = seriesD, sel = setOf(2, 3), sheet = true))
    }

    @Test fun seerrSeason() = shot("m61-staffel-blatt") {
        val eps = (1..7).map { at.romeserver.nativ.data.SeerrEpisode(it, listOf("Lang, lang ist's her", "Infiziert", "Ellie", "Bitte halt meine Hand", "Durchhalten", "Verwandte", "Zurückgelassen")[it - 1], "2025-04-${10 + it}",
            "Joel und Ellie müssen sich einer Entscheidung stellen, die alles verändert – und die Stadt ist nicht so sicher, wie sie scheint.", if (it < 4) "img://${20 + it}" else null, 52 + it, 8.1 + it / 10.0) }
        seerrPage(at.romeserver.nativ.feature.requests.SeerrUi(
            ref = at.romeserver.nativ.feature.requests.SeerrRef("serie", 2, "The Last of Us", "img://7", "img://21"), d = seriesD,
            season = at.romeserver.nativ.feature.requests.SeasonUi(2, "Staffel 2", "img://8", at.romeserver.nativ.data.SeerrSeasonInfo(2, "Staffel 2", "Fünf Jahre später: Joel und Ellie haben sich in Jackson ein neues Leben aufgebaut.", "img://8", eps)),
        ))
    }

    @Test fun seerrCollection() = shot("m62-sammlung") {
        at.romeserver.nativ.feature.requests.SeerrCollectionContent(
            "Dune – Die Sammlung", "img://6", "img://22",
            at.romeserver.nativ.feature.requests.CollUi(at.romeserver.nativ.data.SeerrCollection(9, "Dune – Die Sammlung", "Die Saga um Paul Atreides und den Wüstenplaneten Arrakis.", "img://6", "img://22",
                listOf(si(1, "Dune", y = "2021", st = "verfuegbar"), si(2, "Dune: Part Two", y = "2024", st = "verfuegbar"), si(3, "Dune: Part Three", y = "2026")))),
            onRequestAll = {}, onItem = {}, onBack = {},
        )
    }

    @Test fun downloads() = shot("m48-downloads") {
        at.romeserver.nativ.feature.requests.DownloadsContent(
            at.romeserver.nativ.feature.requests.DownloadsState(me = rsMe, d = dl, histOpen = true),
            {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
        )
    }

    @Test fun downloadsAdd() = shot("m49-downloads-nzb") {
        at.romeserver.nativ.feature.requests.DownloadsContent(
            at.romeserver.nativ.feature.requests.DownloadsState(me = rsMe, d = dl.copy(eintraege = emptyList(), verlauf = emptyList(), tempo = 0), addOpen = true, kat = "filme",
                uploads = listOf(at.romeserver.nativ.feature.requests.Upload(1, "Sinners.2025.2160p.nzb", "ok"), at.romeserver.nativ.feature.requests.Upload(2, "kaputt.nzb", "fehler", "Das ist keine NZB-Datei"))),
            {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
        )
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

    @Test fun calendar() = shot("m51-kalender") {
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
                "3. Oktober 1967", null, "Bécancour, Québec, Kanada", (3..8).map { card(it, "Titel $it", "${2010 + it}") },
            ), loading = false, films = seerrRow.filter { it.art == "film" }, series = seerrRow.filter { it.art == "serie" }),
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

    @Test fun deviceDownloads() = shot("m74-downloads") { downloads {} }

    @Composable private fun downloads(back: (() -> Unit)?) {
        at.romeserver.nativ.feature.offline.DownloadsContent(
            listOf(
                dl("1", "film", "Dune: Part Two", "fertig", "mittel", pos = 2_400_000),
                dl("2", "film", "Interstellar", "laedt", "hoch").copy(speed = "12× Echtzeit · noch 4 min · QSV"),
                dl("3", "folge", "Hallo, Ms. Cobel", "fertig", "klein", 2, 1, "Severance", played = true),
                dl("4", "folge", "Goodbye, Mrs. Selvig", "fehler", "klein", 2, 2, "Severance"),
                dl("5", "folge", "Das magische Xylophon", "laedt", "original", 1, 1, "Bluey"),
                dl("6", "folge", "Who Is Alive?", "fertig", "mittel", 2, 7, "Severance", pos = 1_200_000),
            ),
            5_200_000_000, 38_000_000_000, true, {}, {}, {}, {}, back,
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

    @Test fun loginQuick() = shot("m69-anmelden-quickconnect") {
        LoginContent(LoginState(server = "192.168.1.5:8096", quickCode = "482913"), {}, {}, {}, {})
    }

    @Test fun loginError() = shot("m06-anmelden-fehler") {
        LoginContent(LoginState(server = "192.168.1.5", user = "benutzer", password = "x", error = "Server nicht gefunden.\nhttp://192.168.1.5:8096: keine Antwort (Zeitüberschreitung)\nhttp://192.168.1.5: Verbindung abgelehnt / nicht erreichbar\nhttps://192.168.1.5: kein HTTPS"), {}, {}, {}, {})
    }
}
