// Übernommen aus der bisherigen Romeserver-App (jellyfin-android, GPL-2.0-or-later).
package at.romeserver.nativ.player

sealed class PlayerException(cause: Throwable?) : Exception(cause) {
    class InvalidPlayOptions(cause: Throwable? = null) : PlayerException(cause)
    class NetworkFailure(cause: Throwable? = null) : PlayerException(cause)
    class UnsupportedContent(cause: Throwable? = null) : PlayerException(cause)
}
