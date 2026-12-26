package at.romeserver.nativ.player

import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType

/*
 * Jellyfin reiht Spuren aus eigenen Dateien (Untertitel neben dem Film) VOR die eingebauten. Kommt eine dazu, rutschen
 * alle Nummern weiter: „Spur 1“ ist dann eine andere. Fest bleibt nur der Platz in der Videodatei selbst.
 */

/** Platz einer eingebauten Spur in der Videodatei (FFmpegs Zählung); null = Spur aus einer eigenen Datei */
fun List<MediaStream>.fileIndex(index: Int): Int? {
    val s = firstOrNull { it.index == index } ?: return null
    return if (s.isExternal) null else index - count { it.isExternal && it.index < index }
}

/** Nummer derselben Spur in einer neuen Liste desselben Titels (null = gibt es dort nicht mehr) */
fun List<MediaStream>.sameIn(index: Int, now: List<MediaStream>): Int? {
    val s = firstOrNull { it.index == index } ?: return null
    if (s.isExternal) return now.firstOrNull { it.isExternal && it.type == s.type && it.mark() == s.mark() }?.index
    val at = fileIndex(index)
    return now.firstOrNull { !it.isExternal && it.type == s.type && now.fileIndex(it.index) == at }?.index
}

/** der Untertitel, den es in [this] gibt und in [before] noch nicht gab */
fun List<MediaStream>.newSubtitle(before: List<MediaStream>): MediaStream? {
    val known = before.filter { it.isExternal && it.type == MediaStreamType.SUBTITLE }.map { it.mark() }.toMutableList()
    return filter { it.isExternal && it.type == MediaStreamType.SUBTITLE }.firstOrNull { !known.remove(it.mark()) }
}

private fun MediaStream.mark(): String = path?.ifBlank { null } ?: listOf(language, title, codec, isForced, isHearingImpaired).joinToString("|")
