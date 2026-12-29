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
    HomeSection("resume", "Weiter ansehen", CardStyle.WIDE, listOf(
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
    meta = listOf(Meta.Text("2026"), Meta.Text("2 h 54 min"), Meta.Stars(8.7f), Meta.Critics(97)),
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
        seriesId = "x1", seriesName = "Severance", seasonId = "se2", seasonName = "Staffel 2", code = "S2:E2", still = "img://24", clock = "49:12",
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
    id = "r1", title = "Arrival", kind = Kind.MOVIE, year = 2016, rating = 7.9f, extent = "1 h 56 min", official = "12",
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
    at.romeserver.nativ.data.RsRequest(1, "film", "Sinners", "2025", "img://5", "img://20", eigen = true, status = "laedt", prozent = 42, von = at.romeserver.nativ.data.RsVon("Romeo"), wann = System.currentTimeMillis() - 2 * 86400_000L, tmdb = 1),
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

internal val logos = at.romeserver.nativ.data.SeerrSender(
    listOf("Netflix", "HBO", "Apple TV+", "Prime Video", "Disney+", "AMC").mapIndexed { i, n -> at.romeserver.nativ.data.SeerrLogo(i, n, "img://logo-$n") },
    listOf("Pixar", "A24", "Marvel Studios", "Universal", "Warner Bros.", "Sony Pictures", "Paramount").mapIndexed { i, n -> at.romeserver.nativ.data.SeerrLogo(i, n, "img://logo-$n") },
)

internal val reqState = at.romeserver.nativ.feature.requests.RequestsState(
    me = rsMe, req = at.romeserver.nativ.data.RsRequests(reqs, 1, 4, alle = true, entscheiden = true, zahl = at.romeserver.nativ.data.RsZahl(4, 1, 2, 1)),
    trending = seerrRow.map { it.copy(status = "") } + seerrRow.map { it.copy(tmdb = it.tmdb + 70) },
    genres = at.romeserver.nativ.data.SeerrGenres(
        listOf(at.romeserver.nativ.data.SeerrGenre(28, "Action", "img://20"), at.romeserver.nativ.data.SeerrGenre(35, "Komödie", "img://21"), at.romeserver.nativ.data.SeerrGenre(18, "Drama", "img://22"),
            at.romeserver.nativ.data.SeerrGenre(80, "Krimi", "img://23"), at.romeserver.nativ.data.SeerrGenre(14, "Fantasy", "img://24"), at.romeserver.nativ.data.SeerrGenre(27, "Horror", "img://25")),
        listOf(at.romeserver.nativ.data.SeerrGenre(18, "Drama", "img://23"), at.romeserver.nativ.data.SeerrGenre(10765, "Sci-Fi & Fantasy", "img://20")),
    ),
    fy = at.romeserver.nativ.feature.requests.ForYou.Result(
        listOf("Heat", "Severance", "Prisoners", "Alien", "Dark", "Her", "Drive", "Blade Runner", "Slow Horses", "Zodiac", "Arrival", "Memento").mapIndexed { i, t ->
            si(600 + i, t, if (t in setOf("Severance", "Dark", "Slow Horses")) "serie" else "film", y = "${2024 - i * 2}").copy(genres = listOf(listOf(80, 18), listOf(10765), listOf(53), listOf(878, 27))[i % 4]) },
        at.romeserver.nativ.feature.requests.ForYou.Shelf("Regie: Denis Villeneuve", "Vier Filme hast du schon gesehen",
            listOf("Sicario", "Enemy", "Incendies", "Polytechnique", "Maelström").mapIndexed { i, t -> si(700 + i, t, y = "${2015 - i}").copy(genres = listOf(listOf(53, 80), listOf(18))[i % 2]) }, "regie"),
        mapOf("film1600" to "Regie: Michael Mann, wie bei „Collateral“"),
    ),
    activeDownloads = 2, best = (3..6).map { "img://$it" },
    sender = logos,
    rankFilme = (1..10).map { si(it + 200, listOf("Dune: Part Three", "Sinners", "Weapons", "Nosferatu", "Conclave", "Anora", "Flow", "Wicked", "Gladiator II", "The Brutalist")[it - 1], st = if (it == 3) "wartet" else "").copy(genres = listOf(listOf(27, 18), listOf(53), listOf(878, 12))[it % 3]) },
    rankSerien = listOf("Pluribus II", "Andor", "The Pitt", "Task", "Adolescence", "Paradise", "Silo").mapIndexed { i, t -> si(230 + i, t, "serie", y = "2025").copy(genres = listOf(listOf(18), listOf(10765, 18))[i % 2]) },
    pick = si(301, "Pluribus", "serie", y = "2025", r = 8.1).copy(genres = listOf(18, 10765), text = "Die unglücklichste Frau der Welt soll die Welt vor dem Glück retten. Eine Serie vom Schöpfer von „Breaking Bad“ – leise, seltsam und sehr komisch."),
    pickWhy = "Passt zu „Severance“ und „Better Call Saul“",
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
    st, onItem = {}, onRequest = {}, onWay = {}, onCalendar = {}, onRetry = {},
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

internal val seerrEps = (1..7).map { at.romeserver.nativ.data.SeerrEpisode(it, listOf("Lang, lang ist's her", "Infiziert", "Ellie", "Bitte halt meine Hand", "Durchhalten", "Verwandte", "Zurückgelassen")[it - 1], "2025-04-${10 + it}",
    "Joel und Ellie müssen sich einer Entscheidung stellen, die alles verändert – und die Stadt ist nicht so sicher, wie sie scheint.", if (it < 5) "img://${20 + it}" else null, null, 8.1 + it / 10.0) }
internal val seriesUi = at.romeserver.nativ.feature.requests.SeerrUi(
    ref = at.romeserver.nativ.feature.requests.SeerrRef("serie", 2, "The Last of Us", "img://7", "img://21"), d = seriesD, sel = setOf(2, 3),
    seasons = mapOf(2 to at.romeserver.nativ.data.SeerrSeasonInfo(2, "Staffel 2", "Fünf Jahre später: Joel und Ellie haben sich in Jackson ein neues Leben aufgebaut.", "img://8", seerrEps)), similar = seerrRow,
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

@Composable internal fun searchResultsPage() = searchPage(searchHits)

internal val searchHits by lazy {
    fun lib(n: Int, t: String, y: String, st: Double? = 8.0, rt: Int? = null, seen: Boolean = false) =
        at.romeserver.nativ.feature.search.SRow("l$n", at.romeserver.nativ.data.HitKind.MOVIE, t, y, st, rt, seen, "img://$n", backdrop = if (n == 3) "img://20" else null, id = "i$n")
    at.romeserver.nativ.feature.search.SearchState(
        query = "dune", topKey = "l3",
        chips = listOf("all" to "Alle", "m" to "Filme", "s" to "Serien", "p" to "Personen", "e" to "Folgen"),
        sections = listOf(
            at.romeserver.nativ.feature.search.SSection("m", "Filme", "Film", listOf(
                lib(3, "Dune", "2021", 8.0, 83, seen = true), lib(4, "Dune: Part Two", "2024", 8.5, 92),
                at.romeserver.nativ.feature.search.SRow("q1", at.romeserver.nativ.data.HitKind.MOVIE, "Dune: Part Three", "2026", null, null, false, "img://9", seerr = si(1, "Dune: Part Three")),
                lib(5, "Dune", "1984", 6.3, 36),
            ), 6),
            at.romeserver.nativ.feature.search.SSection("s", "Serien", "Serie", listOf(
                at.romeserver.nativ.feature.search.SRow("q2", at.romeserver.nativ.data.HitKind.SERIES, "Dune: Prophecy", "2024", 7.1, null, false, "img://10", seerr = si(9, "Dune: Prophecy", "serie", st = "wartet")),
            ), 1),
            at.romeserver.nativ.feature.search.SSection("p", "Personen", "Person", listOf(
                at.romeserver.nativ.feature.search.SRow("p1", at.romeserver.nativ.data.HitKind.PERSON, "Denis Villeneuve", null, image = "img://21", id = "p1"),
                at.romeserver.nativ.feature.search.SRow("p2", at.romeserver.nativ.data.HitKind.PERSON, "Zendaya", null, image = "img://22", id = "p2"),
                at.romeserver.nativ.feature.search.SRow("p3", at.romeserver.nativ.data.HitKind.PERSON, "Timothée Chalamet", null, image = null, id = "p3"),
            ), 3),
        ),
    )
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

// ---- Verwaltung (Admin) ---------------------------------------------------------------------------------------------
private val adminNow = System.currentTimeMillis()
private const val MIN = 60_000L

internal val adminOverview = at.romeserver.nativ.data.AdminOverview(
    plugins = 6, intros = true,
    info = at.romeserver.nativ.data.SrvInfo("Romeserver", "10.11.5", "Linux", pendingRestart = true),
    playing = listOf(
        at.romeserver.nativ.data.NowPlaying(
            "s1", "Anna", "img://30", "Wohnzimmer-TV", "Jellyfin Android TV 0.18", "Severance", "S2:E4 · Woe's Hollow", "img://4",
            23 * MIN + 12_000, 46 * MIN, false, "Direkt", null, false, false, true,
        ),
        at.romeserver.nativ.data.NowPlaying(
            "s2", "Max", null, "Pixel 9", "Romeserver 2.0.80", "Dune: Part Two", "2024", "img://5",
            71 * MIN, 166 * MIN, true, "Umwandlung", "H264 · 8,2 Mbit/s · Hardware QSV · wegen Bild", true, true, true,
        ),
    ),
    connected = 5,
    activity = listOf(
        at.romeserver.nativ.data.ActivityUi(1, "Anna spielt Severance – Woe's Hollow auf Wohnzimmer-TV", null, adminNow - 3 * MIN, 0, "img://30"),
        at.romeserver.nativ.data.ActivityUi(2, "Max hat sich angemeldet", "Pixel 9 · Romeserver", adminNow - 25 * MIN, 0, null),
        at.romeserver.nativ.data.ActivityUi(3, "Anmeldung fehlgeschlagen: gast", "Falsches Passwort von 84.115.3.20", adminNow - 130 * MIN, 1, null),
        at.romeserver.nativ.data.ActivityUi(4, "Dune: Part Two wurde hinzugefügt", "Filme", adminNow - 300 * MIN, 0, null),
        at.romeserver.nativ.data.ActivityUi(5, "Trickplay-Bilder erstellen ist fehlgeschlagen", "ffmpeg mit Code 1 beendet", adminNow - 26 * 60 * MIN, 2, null),
    ),
    disks = listOf(
        at.romeserver.nativ.data.DiskUi("Filme, Serien, Dokus", "/mnt/medien", 9_100_000_000_000, 2_900_000_000_000),
        at.romeserver.nativ.data.DiskUi("Server", "/var/lib/jellyfin", 41_000_000_000, 190_000_000_000),
    ),
    counts = at.romeserver.nativ.data.Counts(1284, 96, 4211), users = 6, libraries = 4,
    tasksRunning = listOf(at.romeserver.nativ.data.TaskUi("t1", "Medienbibliothek scannen", "Library", null, true, false, 42f, null, null, null, plan = "std:12")),
    devices = 11,
)

internal val adminUsers = listOf(
    at.romeserver.nativ.data.AdminUserCard("u1", "Romeo", "img://31", admin = true, disabled = false, hidden = false, hasPassword = true, lastActive = adminNow, me = true),
    at.romeserver.nativ.data.AdminUserCard("u2", "Anna", "img://30", false, false, false, true, adminNow - 3 * MIN, false),
    at.romeserver.nativ.data.AdminUserCard("u3", "Max", null, false, false, false, true, adminNow - 25 * MIN, false),
    at.romeserver.nativ.data.AdminUserCard("u4", "Mama", null, false, false, true, false, adminNow - 2 * 24 * 60 * MIN, false),
    at.romeserver.nativ.data.AdminUserCard("u5", "Kinder", "img://12", false, false, false, true, adminNow - 6 * 24 * 60 * MIN, false),
    at.romeserver.nativ.data.AdminUserCard("u6", "gast", null, false, true, true, true, null, false),
)

internal val adminLibChoices = listOf(
    at.romeserver.nativ.data.LibChoice("l1", "Filme"), at.romeserver.nativ.data.LibChoice("l2", "Serien"),
    at.romeserver.nativ.data.LibChoice("l3", "Dokus"), at.romeserver.nativ.data.LibChoice("l4", "Kinder"),
)

internal val adminUser = at.romeserver.nativ.feature.admin.UserState(
    "Max", null, true, adminNow - 25 * MIN, false,
    at.romeserver.nativ.data.UserRights(allLibraries = false, libraries = setOf("l1", "l2", "l3"), remoteBitrate = 8_000_000, maxSessions = 2, transcodeAudio = true),
    adminLibChoices,
)

internal val adminLibs = listOf(
    at.romeserver.nativ.data.LibUi("l1", "Filme", "movies", listOf("/mnt/medien/Filme", "/mnt/usb/Filme-4K"), 42f),
    at.romeserver.nativ.data.LibUi("l2", "Serien", "tvshows", listOf("/mnt/medien/Serien"), null),
    at.romeserver.nativ.data.LibUi("l3", "Dokus", "mixed", listOf("/mnt/medien/Dokus"), null),
    at.romeserver.nativ.data.LibUi("l4", "Kinder", "movies", listOf("/mnt/medien/Kinder"), null),
)

internal val adminFolders = at.romeserver.nativ.data.FolderListing(
    "/mnt/medien", "/mnt",
    listOf("Dokus", "Filme", "Hörbücher", "Kinder", "Konzerte", "Musik", "Serien").map { at.romeserver.nativ.data.FolderEntry(it, "/mnt/medien/$it") },
)

internal val adminTasks = listOf(
    at.romeserver.nativ.data.TaskUi("t1", "Medienbibliothek scannen", "Library", "Neue Dateien suchen", true, false, 42f, null, null, null, plan = "std:12"),
    at.romeserver.nativ.data.TaskUi("t2", "Trickplay-Bilder erstellen", "Library", null, false, false, null, adminNow - 26 * 60 * MIN, false, "ffmpeg mit Code 1 beendet", plan = "tag:3:00"),
    at.romeserver.nativ.data.TaskUi("t3", "Kapitelbilder extrahieren", "Library", null, false, false, null, adminNow - 5 * 60 * MIN, true, null, plan = "tag:2:00"),
    at.romeserver.nativ.data.TaskUi("t4", "Personen aktualisieren", "Library", null, false, false, null, adminNow - 3 * 24 * 60 * MIN, true, null, plan = "std:24"),
    at.romeserver.nativ.data.TaskUi("t5", "Protokolle aufräumen", "Maintenance", null, false, false, null, adminNow - 20 * 60 * MIN, true, null, plan = "std:24"),
    at.romeserver.nativ.data.TaskUi("t6", "Umwandlungs-Reste löschen", "Maintenance", null, false, false, null, adminNow - 20 * 60 * MIN, true, null, plan = "start"),
    at.romeserver.nativ.data.TaskUi("t7", "Datenbank optimieren", "Maintenance", null, false, false, null, null, null, null),
    at.romeserver.nativ.data.TaskUi("t8", "Plugins aktualisieren", "Application", null, false, false, null, adminNow - 8 * 60 * MIN, true, null, plan = "mehr"),
)

internal val adminActivity = adminOverview.activity + listOf(
    at.romeserver.nativ.data.ActivityUi(6, "Anna hat Severance – Hello, Ms. Cobel fertig gesehen", null, adminNow - 27 * 60 * MIN, 0, "img://30"),
    at.romeserver.nativ.data.ActivityUi(7, "Server wurde neu gestartet", null, adminNow - 29 * 60 * MIN, 0, null),
    at.romeserver.nativ.data.ActivityUi(8, "Kinder hat sich angemeldet", "Wohnzimmer-TV", adminNow - 30 * 60 * MIN, 0, "img://12"),
)

internal val adminLogFiles = listOf(
    at.romeserver.nativ.data.LogFileUi("log_20261221.log", 2_480_000, adminNow - 2 * MIN),
    at.romeserver.nativ.data.LogFileUi("log_20261220.log", 6_120_000, adminNow - 24 * 60 * MIN),
    at.romeserver.nativ.data.LogFileUi("log_20261219.log", 5_870_000, adminNow - 48 * 60 * MIN),
    at.romeserver.nativ.data.LogFileUi("FFmpeg.Transcode-2026-12-21_20-41-07_5f2c.log", 412_000, adminNow - 40 * MIN),
)

internal val adminLogText = """
[2026-12-21 20:12:03.114 +01:00] [INF] [41] Jellyfin.Api.Helpers.MediaInfoHelper: User policy for Max. EnablePlaybackRemuxing: True EnableVideoPlaybackTranscoding: True EnableAudioPlaybackTranscoding: True
[2026-12-21 20:12:03.402 +01:00] [INF] [41] MediaBrowser.MediaEncoding.Transcoding.TranscodeManager: /usr/lib/jellyfin-ffmpeg/ffmpeg -analyzeduration 200M -init_hw_device vaapi=va:/dev/dri/renderD128 -hwaccel qsv -i file:"/mnt/medien/Filme/Dune Part Two (2024)/Dune.Part.Two.2024.2160p.mkv"
[2026-12-21 20:14:55.871 +01:00] [WRN] [12] Emby.Server.Implementations.Library.LibraryManager: Kein Bild für "Woe's Hollow" gefunden
[2026-12-21 20:15:25.123 +01:00] [ERR] [33] Jellyfin.Server.Implementations.Trickplay.TrickplayManager: Trickplay für "Severance" fehlgeschlagen
System.Exception: ffmpeg mit Code 1 beendet
   at MediaBrowser.MediaEncoding.Encoder.MediaEncoder.ExtractVideoImagesOnIntervalAccelerated(...)
[2026-12-21 20:16:01.004 +01:00] [INF] [7] Emby.Server.Implementations.ScheduledTasks.TaskManager: Medienbibliothek scannen Completed after 0 minute(s) and 36 seconds
[2026-12-21 20:16:09.553 +01:00] [INF] [55] Emby.Server.Implementations.Session.SessionManager: Playback stopped reported by app "Romeserver" 2.0.80 playing "Dune: Part Two". Stopped at "4260000" ms
""".trimIndent()

internal val adminDevices = listOf(
    at.romeserver.nativ.data.DeviceUi("d1", "Rechner von Romeo", "Romeserver 2.1.2", "Romeo", adminNow, true),
    at.romeserver.nativ.data.DeviceUi("d2", "Wohnzimmer-TV", "Jellyfin Android TV 0.18.11", "Anna", adminNow - 3 * MIN, false),
    at.romeserver.nativ.data.DeviceUi("d3", "Pixel 9", "Romeserver 2.0.80", "Max, Anna", adminNow - 25 * MIN, false),
    at.romeserver.nativ.data.DeviceUi("d4", "Firefox", "Jellyfin Web 10.11.5", "Romeo", adminNow - 4 * 24 * 60 * MIN, false),
    at.romeserver.nativ.data.DeviceUi("d5", "iPad von Mama", "Swiftfin 1.3", "Mama", adminNow - 9 * 24 * 60 * MIN, false),
)

internal val adminHits = listOf(
    at.romeserver.nativ.data.RemoteHit("h1", "Dune: Part Two", 2024, "img://5", "Paul Atreides vereint sich mit Chani und den Fremen, während er Rache an den Verschwörern sucht, die seine Familie zerstört haben.", "TheMovieDb"),
    at.romeserver.nativ.data.RemoteHit("h2", "Dune", 2021, "img://6", "Der junge Paul Atreides muss auf den gefährlichsten Planeten des Universums reisen.", "TheMovieDb"),
    at.romeserver.nativ.data.RemoteHit("h3", "Dune", 1984, "img://7", "Im Jahr 10191 ist das Gewürz Melange die wertvollste Substanz des Universums.", "TheMovieDb"),
)

/** alle Verwaltungsseiten – für die Fotos am Handy und am Rechner */
internal val adminScreens: List<Pair<String, @Composable () -> Unit>> = listOf(
    "verwaltung" to @Composable { at.romeserver.nativ.feature.admin.AdminHomeContent(at.romeserver.nativ.feature.admin.AdminHomeState(adminOverview), {}) },
    "verwaltung-unten" to @Composable {
        val st = androidx.compose.foundation.lazy.rememberLazyListState()
        androidx.compose.runtime.LaunchedEffect(Unit) { st.scrollToItem(7) }
        at.romeserver.nativ.feature.admin.AdminHomeContent(at.romeserver.nativ.feature.admin.AdminHomeState(adminOverview.copy(playing = emptyList(), info = adminOverview.info?.copy(pendingRestart = false))), {}, listState = st)
    },
    "benutzer" to @Composable { at.romeserver.nativ.feature.admin.AdminUsersContent(at.romeserver.nativ.feature.admin.UsersState(adminUsers), {}) },
    "benutzer-neu" to @Composable { at.romeserver.nativ.feature.admin.AdminUsersContent(at.romeserver.nativ.feature.admin.UsersState(adminUsers), {}, startCreate = true) },
    "person" to @Composable { at.romeserver.nativ.feature.admin.AdminUserContent(adminUser, {}) },
    "bibliotheken" to @Composable { at.romeserver.nativ.feature.admin.AdminLibrariesContent(at.romeserver.nativ.feature.admin.LibsState(adminLibs), {}) },
    "bibliothek-ordner" to @Composable { at.romeserver.nativ.feature.admin.AdminLibrariesContent(at.romeserver.nativ.feature.admin.LibsState(adminLibs, folders = adminFolders), {}, startPicker = true) },
    "bibliothek-neu" to @Composable { at.romeserver.nativ.feature.admin.AdminLibrariesContent(at.romeserver.nativ.feature.admin.LibsState(adminLibs), {}, startCreate = true) },
    "aufgaben" to @Composable { at.romeserver.nativ.feature.admin.AdminTasksContent(at.romeserver.nativ.feature.admin.TasksState(adminTasks), {}) },
    "protokolle" to @Composable { at.romeserver.nativ.feature.admin.AdminLogsContent(at.romeserver.nativ.feature.admin.LogsState(adminActivity, more = false), "aktivitaet", {}, {}) },
    "protokoll-dateien" to @Composable { at.romeserver.nativ.feature.admin.AdminLogsContent(at.romeserver.nativ.feature.admin.LogsState(files = adminLogFiles), "dateien", {}, {}) },
    "protokoll-datei" to @Composable { at.romeserver.nativ.feature.admin.AdminLogFileContent("log_20261221.log", at.romeserver.nativ.feature.admin.LogFileState(at.romeserver.nativ.feature.admin.parseLog(adminLogText)), {}) },
    "geraete" to @Composable { at.romeserver.nativ.feature.admin.AdminDevicesContent(at.romeserver.nativ.feature.admin.DevicesState(adminDevices), {}) },
    "neu-zuordnen" to @Composable {
        Box(Modifier.fillMaxSize()) {
            DetailContent(DetailState(detail = movie), "", null, {}, {}, {}, {}, {}, {}, {})
            at.romeserver.nativ.feature.admin.IdentifyContent(at.romeserver.nativ.feature.admin.IdentifyState(adminHits), "Dune Part Two", "2024", false)
        }
    },
    "intros" to @Composable { at.romeserver.nativ.feature.admin.AdminIntrosContent(at.romeserver.nativ.feature.admin.IntrosState(adminIntros), at.romeserver.nativ.data.IntroUpload("Romeserver Halloween.mp4", 48_000_000, 112_000_000), {}) },
    "intros-regel" to @Composable { at.romeserver.nativ.feature.admin.AdminIntrosContent(at.romeserver.nativ.feature.admin.IntrosState(adminIntros), null, {}, startRule = true) },
    "intros-ohne-ordner" to @Composable {
        at.romeserver.nativ.feature.admin.AdminIntrosContent(at.romeserver.nativ.feature.admin.IntrosState(adminIntros.copy(videos = adminIntros.videos.take(1).map { it.copy(file = null, size = null) },
            store = at.romeserver.nativ.data.IntroStore(false, hint = "Der Intro-Ordner ist im Vermittler noch nicht freigegeben (INTROS_DIR)."))), null, {})
    },
    "plugins" to @Composable { at.romeserver.nativ.feature.admin.AdminPluginsContent(adminPlugins, {}) },
    "plugins-katalog" to @Composable { at.romeserver.nativ.feature.admin.AdminPluginsContent(adminPlugins, {}, startCatalog = true) },
    "server" to @Composable { at.romeserver.nativ.feature.admin.AdminServerContent(adminServerSet, {}) },
    "sicherungen" to @Composable { at.romeserver.nativ.feature.admin.AdminBackupsContent(at.romeserver.nativ.feature.admin.BackupsState(listOf(
        at.romeserver.nativ.data.BackupUi(adminNow - 3 * 24 * 60 * MIN, "10.11.5", "/config/data/backups/a.zip", "Datenbank"), at.romeserver.nativ.data.BackupUi(adminNow - 31L * 24 * 60 * MIN, "10.11.4", "/config/data/backups/b.zip", "Datenbank, Bilder und Angaben, Untertitel"))), {}) },
    "angaben-film" to @Composable { at.romeserver.nativ.feature.admin.MetaEditContent(metaFilm.copy(edit = metaFilm.edit.copy(score = "8,4")), "", {}) },
    "angaben-folge" to @Composable { at.romeserver.nativ.feature.admin.MetaEditContent(metaFolge, "", {}) },
    "angaben-bild" to @Composable { at.romeserver.nativ.feature.admin.MetaEditContent(metaFolge.copy(pick = at.romeserver.nativ.feature.admin.PickState("Primary", metaOffers, busy = "u2")), "", {}) },
    "angaben-poster" to @Composable { at.romeserver.nativ.feature.admin.MetaEditContent(metaFilm.copy(pick = at.romeserver.nativ.feature.admin.PickState("Backdrop", metaOffers)), "", {}) },
    "angaben-serie" to @Composable { at.romeserver.nativ.feature.admin.MetaEditContent(metaFilm.copy(item = metaFilm.item!!.copy(kind = "Series"), edit = metaFilm.edit.copy(title = "Severance", overview = "", status = "Continuing")), "", {}) },
)

private val metaEdit = at.romeserver.nativ.data.MetaEdit(
    "Dune: Part Two", "2024", "27.02.2024", "Paul Atreides verbündet sich mit den Fremen, um sich an denen zu rächen, die seine Familie zerstört haben. Dabei muss er sich zwischen der Liebe seines Lebens und dem Schicksal des Universums entscheiden.",
    listOf("Science-Fiction", "Abenteuer", "Drama"), "FSK-12", "8,2", locked = setOf("Overview"),
)
internal val metaFilm = at.romeserver.nativ.feature.admin.MetaState(
    at.romeserver.nativ.data.MetaItem("m", "Movie", metaEdit, listOf(at.romeserver.nativ.data.MetaImage("Primary", "img://3", 2000, 3000), at.romeserver.nativ.data.MetaImage("Thumb", "img://21", 1000, 562), at.romeserver.nativ.data.MetaImage("Backdrop", "img://4", 1280, 720), at.romeserver.nativ.data.MetaImage("Logo", null)), listOf("Action", "Drama", "Komödie", "Thriller")), metaEdit,
)
private val epEdit = metaEdit.copy(title = "Goodbye, Mrs. Selvig", season = "2", episode = "2", genres = emptyList(), year = "2025", date = "24.01.2025", overview = "Die Innies planen ihren nächsten Schritt, während draußen jemand Verdacht schöpft.")
internal val metaFolge = at.romeserver.nativ.feature.admin.MetaState(at.romeserver.nativ.data.MetaItem("e", "Episode", epEdit, listOf(at.romeserver.nativ.data.MetaImage("Primary", "img://5", 400, 225))), epEdit)
internal val metaOffers = listOf(3840 to 2160, 1920 to 1080, 1920 to 1080, 1280 to 720, 1920 to 1080, 640 to 360, 400 to 225, 400 to 225).mapIndexed { i, (w, h) ->
    at.romeserver.nativ.data.ImageOffer("u$i", "img://${i + 3}", w, h, if (i == 1) "de" else if (i == 3) "en" else null, if (i > 4) "TheTVDB" else "TheMovieDb")
}

internal val adminIntros = at.romeserver.nativ.data.IntrosUi("p", "/intros", listOf(
    at.romeserver.nativ.data.IntroUi("i1", "Romeserver Intro", true, file = "Romeserver Intro.mp4", size = 64_000_000),
    at.romeserver.nativ.data.IntroUi("i2", "Weihnachten", false, listOf(at.romeserver.nativ.data.IntroRule("zeit", from = java.time.LocalDate.of(2026, 12, 1), to = java.time.LocalDate.of(2027, 1, 6))), "Weihnachten.mp4", 88_000_000),
    at.romeserver.nativ.data.IntroUi("i3", "Marvel Fanfare", false, listOf(at.romeserver.nativ.data.IntroRule("studio", "Marvel Studios"), at.romeserver.nativ.data.IntroRule("genre", "Action")), "Marvel Fanfare.mkv", 41_000_000),
), at.romeserver.nativ.data.IntroStore(true, 190_000_000_000, 2_147_483_648), listOf("Abenteuer", "Action", "Animation", "Dokumentarfilm", "Drama", "Familie", "Fantasy", "Horror", "Komödie", "Krimi", "Science-Fiction", "Thriller"))

internal val adminPlugins = at.romeserver.nativ.feature.admin.PluginsState(listOf(
    at.romeserver.nativ.data.PluginUi("a", "Intro Skipper", "1.10.8", "Erkennt Intros und Abspänne", "an", true, "1.10.11"),
    at.romeserver.nativ.data.PluginUi("b", "Local Intros", "4.0.0.0", "Intros vor dem Film", "an", true),
    at.romeserver.nativ.data.PluginUi("c", "Open Subtitles", "24.0.0.0", "Untertitel von opensubtitles.com", "an", true),
    at.romeserver.nativ.data.PluginUi("d", "Playback Reporting", "17.0.0.0", "Statistik der Wiedergaben", "neustart", true),
    at.romeserver.nativ.data.PluginUi("e", "TMDb", "10.11.5.0", "Angaben und Bilder von TMDB", "an", false),
    at.romeserver.nativ.data.PluginUi("f", "Trakt", "27.0.0.0", "Gesehenes mit Trakt abgleichen", "aus", true),
), listOf(
    at.romeserver.nativ.data.CatalogUi("g", "Fanart", "Zusätzliche Bilder von fanart.tv für Filme, Serien und Musik.", "Metadata", "13.0.0.0", "Jellyfin Stable"),
    at.romeserver.nativ.data.CatalogUi("h", "Reports", "Listen der Bibliothek als Tabelle ausgeben.", "General", "17.0.0.0", "Jellyfin Stable"),
    at.romeserver.nativ.data.CatalogUi("i", "TMDb Box Sets", "Legt Sammlungen für Filmreihen automatisch an.", "General", "12.0.0.0", "Jellyfin Stable"),
), intros = "b")

private fun jo(s: String) = kotlinx.serialization.json.Json.parseToJsonElement(s) as kotlinx.serialization.json.JsonObject
internal val adminServerSet = at.romeserver.nativ.feature.admin.ServerSetState(
    jo("""{"ServerName":"Romeserver","QuickConnectAvailable":true,"RemoteClientBitrateLimit":0,"MinResumePct":5,"MaxResumePct":90,"ActivityLogRetentionDays":30,"LogFileRetentionDays":3}"""),
    jo("""{"HardwareAccelerationType":"qsv","EnableHardwareEncoding":true,"AllowHevcEncoding":true,"EnableTonemapping":true,"EnableThrottling":false,"EnableSegmentDeletion":true}"""),
)

internal val rndIdle = at.romeserver.nativ.feature.random.RandomUi(
    prefs = at.romeserver.nativ.data.RandomPrefs(src = "lib", type = "Movie", decade = "2010"), count = 38,
    genres = listOf("Abenteuer", "Action", "Animation", "Dokumentarfilm", "Drama", "Komödie", "Krimi", "Science-Fiction"),
    strip = listOf("img://3", "img://4", "img://6", "img://7", "img://8"),
)

/** Sammlung der Bibliothek: vier Filme da, zwei fehlen (einer davon schon angefragt) */
internal val sammlung = movie.copy(
    id = "bs1", kind = Kind.OTHER, title = "Dune Filmreihe", tagline = null, progress = null, remainMin = null, media = null, liked = false, people = emptyList(), genres = null,
    meta = listOf(Meta.Text("4 Filme")), overview = "Die Saga um Paul Atreides und den Wüstenplaneten Arrakis.", seen = 1, total = 4, setId = 9, memberTmdb = setOf(1001, 1002, 1003, 1004),
    members = listOf("Der Wüstenplanet" to "1984", "Dune" to "2021", "Dune: Part Two" to "2024", "Children of Dune" to "2003").mapIndexed { i, (t, y) ->
        MediaCard("bm$i", t, y, "img://${i + 3}", kind = Kind.MOVIE, played = i == 0)
    },
)
internal val sammlungState = DetailState(detail = sammlung, reihe = at.romeserver.nativ.data.SeerrCollection(9, "Dune Filmreihe",
    teile = listOf(si(1, "Der Wüstenplanet", st = "verfuegbar", y = "1984"), si(2, "Dune", y = "2021"), si(5, "Dune: Part Three", y = "2026"), si(6, "Dune Messiah", st = "angefragt", y = "2027"))))

internal val bestState = at.romeserver.nativ.feature.requests.BestState(
    films = listOf("Der Pate", "Die Verurteilten", "Schindlers Liste", "Pulp Fiction", "Fight Club", "Matrix", "Sieben", "Psycho", "Memento", "Prestige", "Léon", "WALL·E").mapIndexed { i, t -> si(800 + i, t, y = "${1972 + i * 3}", r = 8.7 - i * 0.05) }, series = emptyList())
internal val browseGenres = at.romeserver.nativ.data.SeerrGenres(listOf("Action", "Abenteuer", "Animation", "Komödie", "Krimi", "Dokumentarfilm", "Drama", "Familie", "Fantasy", "Historie", "Horror", "Musik", "Mystery", "Liebesfilm", "Science-Fiction", "Thriller", "Kriegsfilm", "Western")
    .mapIndexed { i, n -> at.romeserver.nativ.data.SeerrGenre(i + 1, n, "img://${20 + i % 6}") })
internal val reqMany = reqState.copy(picks = listOfNotNull(reqState.pick) + seerrRow.filter { it.hinter != null || it.poster != null }.take(4).map { it.copy(status = "", hinter = it.hinter ?: it.poster) })
/** schon in der Bibliothek: der Knopf führt dorthin und sagt das auch */
internal val filmHere = filmUi.copy(d = filmUi.d!!.copy(status = "verfuegbar", jf = "x", darf = at.romeserver.nativ.data.SeerrDarf()))

/** Kalender: eigene Folgen, eine Anfrage und Neuerscheinungen */
internal val calDay: java.time.LocalDate = java.time.LocalDate.of(2026, 12, 14)
internal val calEntries: List<at.romeserver.nativ.data.CalEntry> = run {
    val t = calDay
    fun neu(i: Int, n: String, d: Long, art: String = "film") = si(900 + i, n, art, y = "2027").let {
        at.romeserver.nativ.data.CalEntry("nr$art${it.tmdb}", Kind.OTHER, n, if (art == "film") "Kinostart" else "Serienstart", it.hinter, t.plusDays(d), tmdb = it.tmdb, art = art, poster = it.poster, item = it, top = i < 4)
    }
    listOf(
        at.romeserver.nativ.data.CalEntry("e1", Kind.EPISODE, "Severance", "S3:E1 · Hallo, Ms. Cobel", "img://24", t),
        at.romeserver.nativ.data.CalEntry("e2", Kind.EPISODE, "The Bear", "S4:E5", "img://23", t.plusDays(1)),
        at.romeserver.nativ.data.CalEntry("r1", Kind.OTHER, "Dune: Part Three", "Angefragter Film", "img://20", t.plusDays(4), tmdb = 9, art = "film", status = "demnaechst", item = si(9, "Dune: Part Three", st = "demnaechst")),
        at.romeserver.nativ.data.CalEntry("e3", Kind.EPISODE, "Andor", "S2:E9 · Welcome to the Rebellion", "img://22", t.plusDays(4)),
    ) + listOf("Avatar: Fire and Ash", "Die Odyssee", "Toy Story 5", "The Batman II", "Supergirl", "Shrek 5", "Mandalorian", "Project Hail Mary", "Scream 7", "Digger", "Clayface", "Michael").mapIndexed { i, n -> neu(i, n, 5L + i * 6) } +
        listOf("Blade Runner 2099", "Lanterns", "Harry Potter", "Spider-Noir").mapIndexed { i, n -> neu(20 + i, n, 12L + i * 9, "serie") }
}

private val wayDl = dl.copy(eintraege = dl.eintraege.map { e -> e.copy(tmdb = when (e.titel) { "Sinners" -> 1; "The Last of Us" -> 2; "Andor" -> 40; else -> 41 }, link = "http://x") } +
    dl.eintraege[1].copy(id = "b2", tmdb = 2, unter = "S02E04 · Tag Eins"))
internal val wayD = at.romeserver.nativ.feature.requests.DownloadsState(me = rsMe, d = wayDl)
internal val wayR = at.romeserver.nativ.feature.requests.WayRequests(
    open = listOf(reqs[0].copy(tmdb = 1), reqs[2].copy(titel = "Conclave", tmdb = 50), reqs[1].copy(titel = "Dune: Part Three", art = "film", staffeln = null, poster = "img://4", tmdb = 51), reqs[0].copy(id = 9, titel = "Anora", status = "genehmigt", poster = "img://12", tmdb = 52)),
    done = listOf(reqs[3].copy(titel = "Slow Horses", tmdb = 53), reqs[3].copy(id = 12, art = "film", titel = "Nosferatu", staffeln = null, poster = "img://8", tmdb = 54)), page = 1, manage = true, loaded = true, doneOpen = true,
)

/** Startseite: was lädt und was erst erscheint */
internal val soonHome = at.romeserver.nativ.feature.home.HomeSoon(
    at.romeserver.nativ.feature.requests.way(emptyList(), emptyList(), wayDl, manage = false, steer = false).filter { it.part == at.romeserver.nativ.feature.requests.WayPart.LOAD },
    listOf(
        at.romeserver.nativ.feature.home.Coming("e1", "Severance", "S3:E1", "img://24", calDay.toEpochDay(), seriesId = "s1"),
        at.romeserver.nativ.feature.home.Coming("e2", "The Bear", "S4:E5 und 3 weitere", "img://23", calDay.toEpochDay() + 1, seriesId = "s2"),
        at.romeserver.nativ.feature.home.Coming("r1", "Dune: Part Three", "Film", "img://20", calDay.toEpochDay() + 4, art = "film", tmdb = 9, status = "demnaechst"),
        at.romeserver.nativ.feature.home.Coming("e3", "Andor", "S2:E9", "img://22", calDay.toEpochDay() + 18, seriesId = "s3"),
        at.romeserver.nativ.feature.home.Coming("r2", "Blade Runner 2099", "Neue Serie", "img://21", null, tmdb = 10, status = "demnaechst"),
    ),
)
