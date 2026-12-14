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
    @Serializable private data class Stored(val user: String, val t: Long, val items: List<SeerrItem>, val why: String?)

    private const val KEY = "rs-foryou"
    private const val TTL = 6 * 3600_000L

    private fun read(graph: AppGraph): Stored? = runCatching {
        graph.prefs.getString(KEY, null)?.let { graph.rs.json.decodeFromString(Stored.serializer(), it) }
    }.getOrNull()?.takeIf { it.user == graph.sessions.session.value?.userId }

    /** zuletzt berechnet (sofort da) */
    fun cached(graph: AppGraph): Pair<List<SeerrItem>, String?>? = read(graph)?.let { it.items to it.why }

    /** neu berechnen, wenn älter als 6 Stunden; null = nichts Neues */
    suspend fun compute(graph: AppGraph, force: Boolean = false): Pair<List<SeerrItem>, String?>? {
        val old = read(graph)
        if (!force && old != null && System.currentTimeMillis() - old.t < TTL) return null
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
        val sum = by.values.sum()
        val lead = by.maxByOrNull { it.value }
        val why = if (lead != null && sum > 0 && lead.value / sum > 0.5) "Weil du „${lead.key}“ gesehen hast" else "Aus dem, was du schaust"
        runCatching {
            graph.prefs.edit().putString(KEY, graph.rs.json.encodeToString(Stored.serializer(), Stored(s.userId, System.currentTimeMillis(), top, why))).apply()
        }
        return top to why
    }

}
