package at.romeserver.nativ.data

import kotlinx.serialization.Serializable

/** Ein Titel im Widget „Weiter ansehen“: großes Bild der Serie/des Films, Logo, „S2:E4 · noch 23 min“ */
@Serializable
data class ContinueItem(
    val id: String, val title: String, val line: String, val progress: Float? = null, val episode: Boolean = false,
    /** Titelbild ohne Schrift (für die große Fläche) und Bild der Folge (für die kleinen Karten) */
    val art: String? = null, val still: String? = null, val logo: String? = null,
    /** gehört die Farbe zu dieser Serie/diesem Film? (gemerkt unter dieser Id) */
    val moodId: String = id,
) {
    val open: String get() = if (episode) "folge/$id" else "film/$id"
    val play: String get() = "play/$id"
}
