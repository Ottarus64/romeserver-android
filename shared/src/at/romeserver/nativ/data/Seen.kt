package at.romeserver.nativ.data

import kotlinx.serialization.Serializable
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Gesehen-Stand einer Folge, so wie Jellyfin ihn speichert – genug, um ihn exakt wiederherzustellen */
@Serializable
data class SeenSnap(val id: String, val played: Boolean, val pos: Long = 0, val count: Int = 0, val last: String? = null, val season: Int? = null) {
    /** nie angefasst: kein Haken, keine Stelle, kein Datum */
    val untouched get() = !played && pos == 0L && last == null
    val lastEpoch: Long? get() = last?.let { runCatching { LocalDateTime.parse(it).toEpochSecond(ZoneOffset.UTC) * 1000 }.getOrNull() }
}

/** gesicherter Stand vor einem Massen-Markieren (Serie/Staffel), mit Zeit und Beschreibung */
@Serializable
data class SeenBackup(val at: Long, val what: String, val eps: List<SeenSnap>)

object SeenRepair {
    /**
     * Folgen, die offenbar auf einmal als gesehen markiert wurden: Jellyfin gibt beim Markieren einer ganzen Serie allen
     * bisher ungesehenen Folgen dieselbe Uhrzeit (bereits gesehene behalten ihr altes Datum). Die größte Gruppe gesehener
     * Folgen innerhalb von [windowMs] – mindestens [min] Stück, so viele schaut niemand in zwei Minuten.
     */
    fun burst(eps: List<SeenSnap>, windowMs: Long = 120_000, min: Int = 5): List<SeenSnap> {
        val dated = eps.filter { it.played }.mapNotNull { e -> e.lastEpoch?.let { e to it } }.sortedBy { it.second }
        var best = emptyList<SeenSnap>()
        var i = 0
        for (j in dated.indices) {
            while (dated[j].second - dated[i].second > windowMs) i++
            if (j - i + 1 > best.size) best = dated.subList(i, j + 1).map { it.first }
        }
        return if (best.size >= min) best else emptyList()
    }

    /** was sich gegenüber der Sicherung geändert hat (nur diese Folgen werden zurückgesetzt) */
    fun changed(before: List<SeenSnap>, now: List<SeenSnap>): List<SeenSnap> {
        val cur = now.associateBy { it.id }
        return before.filter { b -> cur[b.id]?.let { n -> n.played != b.played || n.pos != b.pos || (n.last != b.last && !b.untouched) || (b.untouched && !n.untouched) } == true }
    }
}
