package at.romeserver.nativ.data

import androidx.compose.runtime.Immutable

/** Was eine Karte zum Zeichnen braucht – unabhängig vom Jellyfin-SDK (so lassen sich Bildschirme auch ohne Server testen) */
@Immutable
data class MediaCard(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val imageUrl: String? = null,
    val progress: Float? = null,
    val played: Boolean = false,
    val kind: Kind = Kind.OTHER,
    /** Serie: Zahl der ungesehenen Folgen (Kennzeichen oben rechts) */
    val unplayed: Int? = null,
    /** kleiner Abspielknopf unten rechts (Querformat-Karten) */
    val playable: Boolean = false,
    /** Hintergrund in genau der Adresse der Detailseite – lädt schon beim Antippen, statt das Poster aufzublasen */
    val backdropUrl: String? = null,
    /** Logo in der Adresse der Detailseite (lädt beim Antippen mit) */
    val logoUrl: String? = null,
    /** Wiedergabestelle (Ticks) – „Weiter ansehen“: ausgeblendet bleibt nur, solange nicht weitergeschaut wurde */
    val pk: Long? = null,
    /** Folge: ihre Serie (Menü „Zur Serie“) */
    val seriesId: String? = null,
    /** Genres auf Deutsch – nur im Raster der Bibliothek gefüllt (Filter) */
    val genres: List<String> = emptyList(),
)

/** Kartenform einer Reihe (wie im Web: Bibliothek, Querformat, Poster, Rangliste) */
enum class CardStyle { WIDE, POSTER, LIBRARY, RANK }

@Immutable
data class HomeSection(
    val key: String,
    val title: String,
    val style: CardStyle,
    val cards: List<MediaCard>,
    /** kleine graue Angabe neben dem Titel („IMDb Top 250“, „Drama · Krimi“) */
    val caption: String? = null,
    /** „Alle ›“ rechts (Ziel: merkliste …) */
    val more: String? = null,
)

/** Eine Angabe in der Infozeile (Bewertung, Kritiker, Jahr, Freigabe …) */
@Immutable
sealed interface Meta {
    data class Stars(val value: Float) : Meta
    data class Critics(val percent: Int) : Meta
    data class Text(val text: String) : Meta
    data class Badge(val text: String) : Meta
}

@Immutable
data class SpotItem(
    val id: String,
    val title: String,
    val backdropUrl: String?,
    val logoUrl: String?,
    val meta: List<Meta>,
    val genres: String?,
    /** Inhalt (nur das breite Startbild am Rechner zeigt ihn) */
    val overview: String? = null,
    /** aus welcher Quelle es kommt (siehe [LookPrefs.SPOT]) */
    val from: String? = null,
    /** was „Abspielen“ startet, wenn es nicht der Titel selbst ist (angefangene Folge einer Serie) */
    val play: String? = null,
    /** Wiedergabestelle (Ticks) – für „aus Weiter ansehen entfernt“ */
    val pk: Long? = null,
)

enum class Kind { MOVIE, SERIES, EPISODE, OTHER }

@Immutable
data class PersonCard(val id: String, val name: String, val role: String?, val imageUrl: String?)

@Immutable
data class SeasonRef(
    val id: String,
    val name: String,
    val posterUrl: String? = null,
    /** offene Folgen (Zahl oben rechts im Cover); 0 + played = Haken */
    val unplayed: Int? = null,
    val played: Boolean = false,
    val year: Int? = null,
    val rating: Float? = null,
    val count: Int? = null,
    val overview: String? = null,
    /** IMDb-Seite der Staffel (Folgenliste der Serie) */
    val imdbUrl: String? = null,
    val number: Int? = null,
)

/** Externer Link (IMDb, TMDB, TVDB …) als ruhiger runder Knopf */
@Immutable
data class ExtLink(val name: String, val url: String)

/** Ton- oder Untertitelspur zur Auswahl auf der Folgenseite (index = Index im Medium, -1 = aus) */
@Immutable
data class TrackChoice(val index: Int, val label: String)

/** Was nur eine Folge hat: Serie/Staffel (Brotkrumen), Kennung, Datum, Technik, Spuren */
@Immutable
data class EpisodeInfo(
    val seriesId: String,
    val seriesName: String,
    val seasonId: String?,
    val seasonName: String?,
    val code: String,
    /** Standbild der Folge (sonst Thumb/Hintergrund der Serie) */
    val still: String?,
    /** Dauer als Uhr („53:12“) unten rechts im Bild */
    val clock: String?,
    val date: String?,
    val minutes: Int?,
    val rating: Float?,
    val quality: String?,
    /** schon gesehen (ms) – für „bis 21:43“ */
    val positionMs: Long,
    val runtimeMs: Long,
    val tech: List<String>,
    val audio: List<TrackChoice>,
    val subs: List<TrackChoice>,
    val audioDefault: Int?,
    val subDefault: Int,
)

@Immutable
data class EpisodeCard(
    val id: String,
    val title: String,
    val label: String,
    val overview: String?,
    val imageUrl: String?,
    val runtime: String?,
    val progress: Float?,
    val played: Boolean,
    val rating: Float? = null,
    val index: Int? = null,
    val season: Int? = null,
    val minutes: Int? = null,
    val seasonId: String? = null,
)

@Immutable
data class Detail(
    val id: String,
    val kind: Kind,
    val title: String,
    val backdropUrl: String?,
    val logoUrl: String?,
    val posterUrl: String?,
    val meta: List<Meta>,
    val tagline: String?,
    val overview: String?,
    val genres: String?,
    val progress: Float?,
    val played: Boolean,
    val liked: Boolean,
    val people: List<PersonCard>,
    val seasons: List<SeasonRef> = emptyList(),
    /** Staffel, die zuerst gezeigt wird (die mit der nächsten Folge) */
    val startSeason: Int = 0,
    val seriesId: String? = null,
    /** Folge: „S1:E2“ und Serienname über dem Titel */
    val episodeLabel: String? = null,
    val trailerUrl: String? = null,
    /** „Lief sonntags um 21:00“ */
    val airTime: String? = null,
    val links: List<ExtLink> = emptyList(),
    val ep: EpisodeInfo? = null,
    /** Medieninfo (Filme, Folgen): auf einen Blick, ohne erst abzuspielen */
    val media: MediaInfo? = null,
    /** Serie: gesehene und alle Folgen (ohne Specials) – Text unter der Leiste */
    val seen: Int? = null,
    val total: Int? = null,
    /** Sammlung (Filmreihe): was darin liegt, nach Erscheinen – sonst null */
    val members: List<MediaCard>? = null,
    /** TMDB-Nummern dazu (so erkennt die Seite, welche Teile noch fehlen) und die Nummer der Reihe selbst */
    val memberTmdb: Set<Int> = emptySet(),
    val setId: Int? = null,
    /** Serie: womit es weitergeht („S27:E3“); Film/Folge/nächste Folge: restliche Minuten, wenn angefangen */
    val nextLabel: String? = null,
    val remainMin: Int? = null,
    /** Kennungen (tmdb, tvdb, imdb) – für Radarr/Sonarr */
    val ids: Map<String, String> = emptyMap(),
) {
    /** fertig geschaut und nicht wieder angefangen (Sammlung: alle Teile) */
    val finished: Boolean get() = members?.takeIf { it.isNotEmpty() }?.all { it.played && it.progress == null } ?: (played && progress == null)
    /** Aufschrift des großen Knopfs */
    val playLabel: String get() = when { finished -> "Neu starten"; progress != null || members?.any { it.progress != null } == true -> "Fortsetzen"; else -> "Abspielen" }
}

/**
 * Medieninfo als ruhige graue Kacheln, je Kachel eine Angabe: 4K · Dolby Vision · HEVC 10 Bit · DTS-HD MA 5.1 ·
 * Sprachen · Untertitel · Bitrate · Größe. (Art, Wert) – die Art erlaubt der Folgenseite, Sprachen/Untertitel auszulassen.
 */
@Immutable
data class MediaInfo(val tiles: List<Pair<String, String>>) {
    companion object {
        const val LANG = "lang"
        const val SUBS = "subs"
        const val GROUP = "group"
    }
}

data class Session(
    val server: String,
    val token: String,
    val userId: String,
    val userName: String,
)

/**
 * Zufall: was in Frage kommt (gemerkt). src: „wl“ Merkliste · „lib“ ganze Bibliothek; type: „all“ · „Movie“ · „Series“;
 * decade: „“ alle · „2020“ … · „old“ (vor 1990); minRating 0 = alle.
 */
@Immutable
data class RandomPrefs(
    val src: String = "lib",
    val type: String = "all",
    val genre: String = "",
    val decade: String = "",
    val minRating: Int = 0,
    val unplayed: Boolean = true,
)

/** Treffer des Würfels: genug für Walze, Angaben und die Knöpfe Abspielen/Details */
@Immutable
data class RandomItem(
    val id: String,
    val title: String,
    val kind: Kind,
    val year: Int?,
    val rating: Float?,
    /** „2 Staffeln“ bzw. „2 Std 14 Min“ */
    val extent: String?,
    val official: String?,
    val genres: List<String>,
    val overview: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val logoUrl: String?,
)

/** Titel aus der Bibliothek zum Auswählen „Was gefällt dir?“ (art „film“/„serie“, TMDB-Nummer, Poster) */
@kotlinx.serialization.Serializable
data class TasteItem(val art: String, val tmdb: Int, val title: String, val year: Int? = null, val poster: String? = null)

/** Eintrag im Kalender: Folge aus der Bibliothek (kind EPISODE) oder angefragter Titel (kind OTHER, tmdb gesetzt) */
@Immutable
data class CalEntry(
    val id: String,
    val kind: Kind,
    val title: String,
    val sub: String,
    val imageUrl: String?,
    val date: java.time.LocalDate,
    val seriesId: String? = null,
    val tmdb: Int? = null,
    val art: String? = null,
    val poster: String? = null,
    val status: String = "",
    /** Neuerscheinung oder Anfrage: der Titel dahinter, fürs Poster */
    val item: SeerrItem? = null,
    /** gehört zu den größten Neuerscheinungen */
    val top: Boolean = false,
)

@Immutable
data class PersonWork(
    val card: MediaCard, val series: Boolean, val tmdb: Int? = null, val date: String? = null,
    /** Aufgaben in den Worten von TMDB/Jellyfin („Director“, „Actor“ …) */
    val jobs: List<String> = emptyList(), val role: String? = null, val genres: Set<String> = emptySet(),
)

data class PersonInfo(
    val name: String = "",
    val imageUrl: String? = null,
    val overview: String? = null,
    val born: String? = null,
    val died: String? = null,
    val place: String? = null,
    val works: List<PersonWork> = emptyList(),
    /** TMDB-Nummer der Person (für Seerr: was es von ihr sonst noch gibt) */
    val tmdb: Int? = null,
)
