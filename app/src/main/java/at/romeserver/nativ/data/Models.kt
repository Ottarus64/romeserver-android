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
)

enum class Kind { MOVIE, SERIES, EPISODE, OTHER }

@Immutable
data class PersonCard(val id: String, val name: String, val role: String?, val imageUrl: String?)

@Immutable
data class SeasonRef(val id: String, val name: String)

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
)

data class Session(
    val server: String,
    val token: String,
    val userId: String,
    val userName: String,
)
