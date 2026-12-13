// Übernommen aus der bisherigen Romeserver-App (jellyfin-android, GPL-2.0-or-later), für die native App angepasst.
package at.romeserver.nativ.player.source

data class ExternalSubtitleStream(
    val index: Int,
    val deliveryUrl: String,
    val mimeType: String,
    val displayTitle: String,
    val language: String,
) {
    companion object {
        const val ID_PREFIX = "external:"
    }
}
