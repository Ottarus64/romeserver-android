package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

/**
 * „Für dich“ (wie in der bisherigen App, ohne KI-Dienst): Zu den Titeln, die man zuletzt geschaut oder gemerkt hat, holt
 * Seerr die TMDB-Empfehlungen. Punkte = Gewicht des Ausgangstitels × Platz in der Liste; was zu mehreren passt, sammelt
 * mehr. Weg fällt, was schon da oder angefragt ist und was schwach bewertet ist. Pro Person gemerkt, alle 6 Stunden neu.
 */
object ForYou {
    /** „Weil du „X“ gesehen hast“: Empfehlungen zu einem der stärksten Ausgangstitel */
    @Serializable data class Because(val titel: String, val art: String, val items: List<SeerrItem>)
    /** „Top bewertet: Genre“ – bestbewertet im Lieblingsgenre (aus dem, was man zuletzt geschaut hat) */
    @Serializable data class TopGenre(val id: Int, val name: String, val list: String, val items: List<SeerrItem>)
    /** wegen: je Empfehlung (art+tmdb) der Titel, von dem sie am meisten kommt – steht klein unter der Karte („wie Severance“) */
    @Serializable data class Result(val items: List<SeerrItem> = emptyList(), val why: String? = null, val weil: List<Because> = emptyList(), val gen: TopGenre? = null, val wegen: Map<String, String> = emptyMap())
    @Serializable private data class Stored(val user: String, val t: Long, val items: List<SeerrItem>, val why: String?, val weil: List<Because> = emptyList(), val gen: TopGenre? = null, val wegen: Map<String, String> = emptyMap())

    private const val KEY = "rs-foryou"
    private const val TTL = 6 * 3600_000L

    private fun read(graph: AppGraph): Stored? = runCatching {
        graph.prefs.getString(KEY, null)?.let { graph.rs.json.decodeFromString(Stored.serializer(), it) }
    }.getOrNull()?.takeIf { it.user == graph.sessions.session.value?.userId }

    /** zuletzt berechnet (sofort da) */
    fun cached(graph: AppGraph): Result? = read(graph)?.let { Result(it.items, it.why, it.weil, it.gen, it.wegen) }

    /** neu berechnen, wenn älter als 6 Stunden; null = nichts Neues */
    suspend fun compute(graph: AppGraph, force: Boolean = false): Result? {
        val old = read(graph)
        // ältere Ergebnisse ohne Begründung je Karte einmal neu rechnen
        if (!force && old != null && System.currentTimeMillis() - old.t < TTL && (old.wegen.isNotEmpty() || old.items.isEmpty())) return null
        val s = graph.sessions.session.value ?: return null
        val seeds = runCatching { graph.repo.forYouSeeds(s) }.getOrDefault(emptyList()).take(6)
        if (seeds.isEmpty()) return null
        val lists = coroutineScope {
            seeds.map { sd -> async { sd to runCatching { graph.rs.get<SeerrList>("/seerr/aehnlich/${sd.art}/${sd.tmdb}?typ=empfehlung") }.getOrNull()?.ergebnisse.orEmpty() } }.awaitAll()
        }
        val own = seeds.map { it.art + it.tmdb }.toSet()
        val score = HashMap<String, Double>()
        val item = HashMap<String, SeerrItem>()
        val because = HashMap<String, HashMap<String, Double>>()
        for ((sd, l) in lists) {
            l.forEachIndexed { rank, x ->
                val k = x.art + x.tmdb
                if (k in own || x.status.isNotEmpty() || x.jf != null || x.poster == null) return@forEachIndexed
                val b = x.bewertung ?: 0.0
                if (b < 6.0 || x.stimmen < 50) return@forEachIndexed
                val p = sd.weight * (20 - rank.coerceAtMost(19)) / 20.0
                score[k] = (score[k] ?: 0.0) + p
                item[k] = x
                because.getOrPut(k) { HashMap() }.merge(sd.title, p, Double::plus)
            }
        }
        val top = score.entries.sortedByDescending { it.value }.take(20).map { item.getValue(it.key) }
        if (top.isEmpty()) return null
        // Begründung: kommt das meiste von einem Titel, wird er genannt
        val by = HashMap<String, Double>()
        top.forEach { x -> because[x.art + x.tmdb]?.forEach { (t, p) -> by.merge(t, p, Double::plus) } }
        val wegen = top.mapNotNull { x -> because[x.art + x.tmdb]?.maxByOrNull { it.value }?.let { (x.art + x.tmdb) to it.key } }.toMap()
        val sum = by.values.sum()
        val lead = by.maxByOrNull { it.value }
        val why = if (lead != null && sum > 0 && lead.value / sum > 0.5) "Weil du „${lead.key}“ gesehen hast" else "Aus dem, was du schaust"
        // gut passend, schon geprüft: schwach bewertet, schon da oder angefragt fällt weg
        fun fine(x: SeerrItem) = x.art + x.tmdb !in own && x.status.isEmpty() && x.jf == null && x.poster != null && (x.bewertung ?: 0.0) >= 6.0 && x.stimmen >= 50
        // zwei Reihen zu den stärksten Ausgangstiteln (Abwechslung: was oben schon vorne steht, nicht noch einmal vorne)
        val shown = top.take(8).map { it.art + it.tmdb }.toSet()
        val weil = lists.sortedByDescending { it.first.weight }.mapNotNull { (sd, l) ->
            val f = l.filter(::fine)
            val sorted = f.filter { it.art + it.tmdb !in shown } + f.filter { it.art + it.tmdb in shown }
            if (sorted.size >= 4) Because(sd.title, sd.art, sorted.take(20)) else null
        }.take(2)
        // Lieblingsgenre: das häufigste unter den Empfehlungen → dort das Bestbewertete
        val gid = top.flatMap { it.genres.take(2) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val gen = gid?.let { id ->
            val tv = id in setOf(10759, 10762, 10763, 10764, 10765, 10766, 10767, 10768)
            val list = (if (tv) "gs-" else "gf-") + id
            val l = runCatching { graph.rs.get<SeerrList>("/seerr/entdecken?liste=$list&sort=bewertung") }.getOrNull()?.ergebnisse.orEmpty().filter { fine(it) && it.stimmen >= 500 }
            val name = at.romeserver.nativ.data.TMDB_GENRES[id]
            if (l.size >= 4 && name != null) TopGenre(id, name, list, l.take(20)) else null
        }
        runCatching {
            graph.prefs.edit().putString(KEY, graph.rs.json.encodeToString(Stored.serializer(), Stored(s.userId, System.currentTimeMillis(), top, why, weil, gen, wegen))).apply()
        }
        return Result(top, why, weil, gen, wegen)
    }

}

/**
 * Sieht ein Inhaltstext englisch aus? (TMDB fällt ohne deutsche Fassung aufs Englische zurück) – dann zeigt die
 * Empfehlung der Woche lieber nur die Begründung statt eines englischen Absatzes.
 */
fun looksEnglish(t: String): Boolean {
    val w = t.lowercase().split(Regex("[^a-zäöüß]+")).filter { it.isNotEmpty() }
    if (w.size < 6) return false
    val en = w.count { it in EN_WORDS }
    val de = w.count { it in DE_WORDS }
    return en >= 3 && en > de * 2
}
private val EN_WORDS = setOf("the", "and", "of", "to", "a", "is", "in", "his", "her", "their", "with", "who", "as", "from", "they", "on", "when", "an", "that")
private val DE_WORDS = setOf("der", "die", "das", "und", "ist", "ein", "eine", "sich", "mit", "von", "den", "dem", "zu", "nicht", "auf", "als", "seine", "ihre")
