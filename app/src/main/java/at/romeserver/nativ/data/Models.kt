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
)

@Immutable
data class HomeSection(
    val key: String,
    val title: String,
    val wide: Boolean,
    val cards: List<MediaCard>,
)

data class Session(
    val server: String,
    val token: String,
    val userId: String,
    val userName: String,
)
