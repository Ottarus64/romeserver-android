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

// Erfundene Daten für die Bildschirmfotos – gemeinsam für Android (ScreensTest) und Linux (DesktopShots)

internal val palette = listOf(0xFF5B6B7A, 0xFF8A5A44, 0xFF3F5D4A, 0xFF6A4F7A, 0xFF7A6A3F, 0xFF44627A, 0xFF7A4450, 0xFF4F6F6F).map { it.toInt() }

/** wie in der bisherigen App eingestellt: Stahlblau auf Grau */
internal val stahl = RsColors.of(Palette.accent("Stahlblau"), Palette.ground("grau"))

internal fun card(i: Int, title: String, sub: String?, progress: Float? = null, played: Boolean = false, unplayed: Int? = null, playable: Boolean = false) =
    MediaCard(id = "c$i", title = title, subtitle = sub, imageUrl = "img://$i", progress = progress, played = played, unplayed = unplayed, playable = playable)

internal val sections = listOf(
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

internal val spot = listOf(
    SpotItem("s1", "Dune: Part Two", "img://12", null, listOf(Meta.Stars(8.2f), Meta.Critics(92), Meta.Text("2024"), Meta.Badge("12")), "Science-Fiction • Abenteuer"),
    SpotItem("s2", "Severance", "img://13", null, listOf(Meta.Stars(8.7f), Meta.Text("2 Staffeln"), Meta.Badge("16")), "Drama • Mystery"),
    SpotItem("s3", "Tenet", "img://14", null, emptyList(), null),
)

internal val movie = Detail(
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

internal val series = movie.copy(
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

internal val eps = listOf(
    EpisodeCard("e1", "Hallo, Frau Cobel", "Folge 1", "Mark kehrt zur Arbeit zurück und findet sein Team verändert vor.", "img://23", "56m", null, true, rating = 8.4f, index = 1, minutes = 56, seasonId = "se2"),
    EpisodeCard("e2", "Goodbye, Mrs. Selvig", "Folge 2", "Die Innies planen ihren nächsten Schritt, während draußen jemand Verdacht schöpft.", "img://24", "49m", 0.6f, false, rating = 8.1f, index = 2, minutes = 49, seasonId = "se2"),
    EpisodeCard("e3", "Who Is Alive?", "Folge 3", null, "img://25", "51m", null, false, index = 3, minutes = 51, seasonId = "se2"),
)

internal val episode = movie.copy(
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

/** Farbstimmung aus erfundenen Bildpunkten: kühles Blau (wie Attack on Titan) und warmes Gold (wie Kill Bill) */
internal fun moodOf(vararg rgb: Int): RsColors {
    val px = rgb.flatMap { c -> List(60) { k -> Mood.Px((c shr 16 and 255) + k % 7 - 3, (c shr 8 and 255) + k % 5 - 2, (c and 255) + k % 3 - 1, 1.0) } }
    return stahl.withMood(Mood.of(px))
}

internal val accts = listOf(
    at.romeserver.nativ.feature.settings.AccountUi("Romeo", "192.168.68.50:8096", true, "a"),
    at.romeserver.nativ.feature.settings.AccountUi("Anna", "192.168.68.50:8096", false, "b"),
)

internal fun settingsWith(update: at.romeserver.nativ.update.UpdateState = at.romeserver.nativ.update.UpdateState.Idle) = @Composable {
    SettingsContent(
        LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = "app",
        play = at.romeserver.nativ.data.PlaySettings(skipIntro = at.romeserver.nativ.data.SkipMode.AUTO, subBg = 35), update = update,
    )
}

internal val rel = at.romeserver.nativ.update.Release(
    "0.1.21", "x", 11_400_000, "2026-12-14", listOf("Startbild, Offline-Seite und kleinere App", "Folgenseite schlicht, Medieninfo", "Qualität unterwegs automatisch"),
)

internal val rndPick = at.romeserver.nativ.data.RandomItem(
    id = "r1", title = "Arrival", kind = Kind.MOVIE, year = 2016, rating = 7.9f, extent = "1 Std 56 Min", official = "12",
    genres = listOf("Science-Fiction", "Drama", "Mystery"),
    overview = "Als weltweit zwölf rätselhafte Raumschiffe landen, soll die Sprachwissenschaftlerin Louise Banks herausfinden, " +
        "ob die Besucher in friedlicher Absicht gekommen sind – und stößt dabei auf eine Sprache, die alles verändert.",
    posterUrl = "img://5", backdropUrl = "img://20", logoUrl = null,
)

// ---- Anfragen, Downloads, Kalender, Suche, Person ----
internal fun si(n: Int, t: String, art: String = "film", st: String = "", y: String = "2024", r: Double = 7.4) =
    at.romeserver.nativ.data.SeerrItem(art = art, tmdb = 1000 + n, titel = t, jahr = y, poster = "img://${n % 14 + 3}", hinter = "img://${n % 6 + 20}", status = st, bewertung = r, stimmen = 900)

internal val seerrRow = listOf(si(1, "Dune: Part Three"), si(2, "The Bear", "serie", "verfuegbar"), si(3, "Sinners", st = "wartet"), si(4, "Andor", "serie"), si(5, "Weapons", st = "laedt"), si(6, "Severance", "serie"))

internal val reqs = listOf(
    at.romeserver.nativ.data.RsRequest(1, "film", "Sinners", "2025", "img://5", "img://20", eigen = true, status = "laedt", von = at.romeserver.nativ.data.RsVon("Romeo"), wann = System.currentTimeMillis() - 2 * 86400_000L, tmdb = 1),
    at.romeserver.nativ.data.RsRequest(2, "serie", "The Last of Us", "2023", "img://7", "img://21", eigen = true, status = "demnaechst", erscheint = System.currentTimeMillis() + 9 * 86400_000L, staffeln = listOf(2), von = at.romeserver.nativ.data.RsVon("Romeo"), wann = System.currentTimeMillis() - 5 * 3600_000L, tmdb = 2),
    at.romeserver.nativ.data.RsRequest(3, "film", "Weapons", "2025", "img://9", "img://22", eigen = false, status = "wartet", von = at.romeserver.nativ.data.RsVon("Anna"), wann = System.currentTimeMillis() - 40 * 60_000L, tmdb = 3),
    at.romeserver.nativ.data.RsRequest(4, "serie", "Andor", "2022", "img://11", "img://23", eigen = true, status = "verfuegbar", staffeln = listOf(1, 2), von = at.romeserver.nativ.data.RsVon("Romeo"), wann = System.currentTimeMillis() - 12 * 86400_000L, tmdb = 4),
)

internal val rsMe = at.romeserver.nativ.data.RsMe(id = "u", name = "Romeo", admin = true, rechte = at.romeserver.nativ.data.RsRechte("alle", true, true, true, true), v = 7,
    dienste = at.romeserver.nativ.data.RsDienste(true, true, true, true), kategorien = listOf("filme", "serien"))

internal val reihen = listOf(
    at.romeserver.nativ.feature.requests.LibraryGaps.Reihe(10, "Dune", "img://4", "img://20", listOf(si(511, "Dune").copy(jf = "a"), si(512, "Dune: Part Two").copy(jf = "b"), si(513, "Dune: Part Three"))),
    at.romeserver.nativ.feature.requests.LibraryGaps.Reihe(11, "John Wick", "img://6", "img://21", listOf(si(521, "John Wick").copy(jf = "a"), si(522, "Kapitel 2").copy(jf = "b"), si(523, "Kapitel 3"), si(524, "Kapitel 4", st = "angefragt"), si(525, "Ballerina"), si(526, "Kapitel 5"), si(527, "Kapitel 6"))),
)

internal val tasteItems = (0 until 15).map { at.romeserver.nativ.data.TasteItem(if (it % 3 == 2) "serie" else "film", 700 + it, listOf("Dune", "Arrival", "Severance", "Heat", "Alien", "Andor", "Sicario", "Prisoners", "The Bear", "Drive", "Her", "Dark", "Blade Runner", "Zodiac", "Fargo")[it], 2015, "img://${it % 14 + 3}") }

internal val reqState = at.romeserver.nativ.feature.requests.RequestsState(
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

@Composable internal fun requestsPage(st: at.romeserver.nativ.feature.requests.RequestsState) = at.romeserver.nativ.feature.requests.RequestsContent(
    st, onItem = {}, onRequest = {}, onList = { _, _ -> }, onAllRequests = {}, onDownloads = {}, onCalendar = {}, onRetry = {},
)

internal val seerrFilm = at.romeserver.nativ.data.SeerrTitle(
    art = "film", tmdb = 1, titel = "Sinners", jahr = "2025", laufzeit = 137, genres = listOf("Horror", "Thriller", "Drama"),
    text = "Zwei Zwillingsbrüder kehren in ihre Heimatstadt zurück, um neu anzufangen – und stellen fest, dass ein noch größeres Übel auf sie wartet.",
    poster = "img://5", hinter = "img://20", tagline = "Tanz mit dem Teufel", fsk = "FSK 16", bewertung = 7.6,
    bewertungen = at.romeserver.nativ.data.SeerrRatings(7.6, 1800, at.romeserver.nativ.data.SeerrRt(97, 96), at.romeserver.nativ.data.SeerrImdb(7.7)),
    besetzung = listOf(at.romeserver.nativ.data.SeerrCast(1, "Michael B. Jordan", "Smoke", "img://21"), at.romeserver.nativ.data.SeerrCast(2, "Hailee Steinfeld", "Mary", null)),
    regie = listOf("Ryan Coogler"), studio = listOf("Warner Bros."), erschienen = "2025-04-16", digital = "2025-06-03", zustand = "Erschienen",
    verknuepft = true, darf = at.romeserver.nativ.data.SeerrDarf(anfragen = true, vierk = true, verwalten = true, erweitert = true, melden = false, admin = true),
    kontingent = at.romeserver.nativ.data.SeerrQuota(10, 7, 7), trailer = "x",
)

@Composable internal fun seerrPage(ui: at.romeserver.nativ.feature.requests.SeerrUi) {
    at.romeserver.nativ.feature.requests.SeerrPageContent(
        ui, onBack = {}, avatarUrl = null, userInitial = "R", onRequest = {}, onLibrary = {}, onLink = {}, onMenu = {}, onManage = { _, _ -> },
        onSeason = {}, onPerson = {}, onCollection = {}, onItem = {},
    )
    at.romeserver.nativ.feature.requests.SeerrOverlays(ui, {}, {}, {}, {}, {}, {}, {}, {})
}

internal val filmUi = at.romeserver.nativ.feature.requests.SeerrUi(
    ref = at.romeserver.nativ.feature.requests.SeerrRef("film", 1, "Sinners", "img://5", "img://20"),
    d = seerrFilm.copy(sammlung = at.romeserver.nativ.data.SeerrCollRef(9, "Sinners – Die Sammlung", "img://6", "img://22")), similar = seerrRow, alike = seerrRow.reversed(),
)

internal val seriesD = seerrFilm.copy(
    art = "serie", titel = "The Last of Us", jahr = "2023", laufzeit = 55, status = "teilweise", jf = "abc",
    staffeln = listOf(
        at.romeserver.nativ.data.SeerrSeason(1, "Staffel 1", 9, "2023", "img://7", st = "verfuegbar"),
        at.romeserver.nativ.data.SeerrSeason(2, "Staffel 2", 7, "2025", "img://8"),
        at.romeserver.nativ.data.SeerrSeason(3, "Staffel 3", 0, null, null),
    ),
)

internal val dl = at.romeserver.nativ.data.RsDownloads(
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

@Composable internal fun searchPage(st: at.romeserver.nativ.feature.search.SearchState) {
    at.romeserver.nativ.feature.search.SearchContent(st, focus = false, onQuery = {}, onFilter = {}, onRecent = {}, onForget = {}, onBrowse = {}, onRow = {}, onAdd = {})
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.SUCHE, true, {}) }
}

@Composable internal fun searchResultsPage() {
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

internal fun dl(id: String, kind: String, t: String, st: String, q: String, s: Int? = null, e: Int? = null, series: String? = null, played: Boolean = false, pos: Long = 0) =
    at.romeserver.nativ.data.OfflineEntry(
        id = id, owner = "x", kind = kind, title = t, series = series, season = s, episode = e, quality = q, label = mapOf("mittel" to "H.264 · 720p · 4 Mbit/s", "hoch" to "H.264 · 1080p · 8 Mbit/s", "klein" to "HEVC · 720p · 2 Mbit/s").getOrDefault(q, ""), file = "/x",
        state = st, note = if (id == "5") "Wartet auf WLAN" else null, bytes = if (st == "laedt") 420_000_000 else 1_900_000_000, total = if (st == "laedt") 1_100_000_000 else 1_900_000_000,
        runMs = 6_000_000, played = played, posMs = pos,
    )

/** Folge als Blatt über der Serienseite (wie in der App: Grund abgedunkelt) */
@Composable
internal fun overSeries(content: @Composable () -> Unit) {
    DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {})
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)))
    content()
}
