package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.SeerrCollection
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrTitle
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable

/**
 * Was nur die eigene Bibliothek weiß:
 *  - neue Staffeln von Serien, die man schaut (neuer als die letzte vorhandene, schon erschienen, noch nicht angefragt),
 *  - Lücken in Filmreihen, von denen man Teile hat (erschienen, weder da noch angefragt).
 * Pro Person gemerkt, alle 12 Stunden neu – die Abfragen an Seerr sind nicht billig.
 */
object LibraryGaps {
    @Serializable data class NewSeason(val item: SeerrItem, val from: Int, val to: Int)
    @Serializable data class Missing(val item: SeerrItem, val reihe: String)
    @Serializable data class Result(val seasons: List<NewSeason> = emptyList(), val films: List<Missing> = emptyList())
    @Serializable private data class Stored(val user: String, val t: Long, val r: Result)

    private const val KEY = "rs-luecken"
    private const val TTL = 12 * 3600_000L

    private fun read(graph: AppGraph): Stored? = runCatching {
        graph.prefs.getString(KEY, null)?.let { graph.rs.json.decodeFromString(Stored.serializer(), it) }
    }.getOrNull()?.takeIf { it.user == graph.sessions.session.value?.userId }

    fun cached(graph: AppGraph): Result? = read(graph)?.r

    /** „Staffel 4“ bzw. „Staffel 4–5“ */
    fun label(n: NewSeason) = if (n.from == n.to) "Staffel ${n.from}" else "Staffel ${n.from}–${n.to}"

    /** Reihenname ohne Anhängsel („Dune – Filmreihe“ → „Dune“) */
    fun shortName(n: String) = n.replace(Regex("\\s*[-–]?\\s*(Filmreihe|Reihe|Collection|Sammlung)\\s*$", RegexOption.IGNORE_CASE), "").trim().ifEmpty { n }

    suspend fun compute(graph: AppGraph, force: Boolean = false): Result? {
        val old = read(graph)
        if (!force && old != null && System.currentTimeMillis() - old.t < TTL) return null
        val s = graph.sessions.session.value ?: return null
        val year = java.time.LocalDate.now().year
        val gate = Semaphore(4)
        val r = coroutineScope {
            val seasons = async {
                val shows = runCatching { graph.repo.watchedShows(s) }.getOrDefault(emptyList())
                shows.map { (tmdb, _) ->
                    async {
                        gate.withPermit {
                            val t = runCatching { graph.rs.get<SeerrTitle>("/seerr/titel/serie/$tmdb") }.getOrNull() ?: return@withPermit null
                            val st = t.staffeln.orEmpty().filter { it.nr > 0 }
                            val have = st.filter { it.st == "verfuegbar" || it.st == "teilweise" }.maxOfOrNull { it.nr } ?: return@withPermit null
                            // nur, was nach der letzten vorhandenen Staffel kommt, schon erschienen ist und keiner angefragt hat
                            val miss = st.filter { it.nr > have && it.st.isEmpty() && it.folgen > 0 && (it.jahr?.toIntOrNull() ?: 9999) <= year }
                            if (miss.isEmpty()) null
                            else NewSeason(
                                SeerrItem(art = "serie", tmdb = tmdb, titel = t.titel, jahr = miss.last().jahr, poster = miss.last().poster ?: t.poster, hinter = t.hinter,
                                    bewertung = t.bewertung, stimmen = 100, genres = emptyList(), text = t.text.take(300)),
                                miss.first().nr, miss.last().nr,
                            )
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            val films = async {
                val cols = runCatching { graph.repo.movieCollections(s) }.getOrDefault(emptyList()).take(20)
                cols.map { (id, _) ->
                    async {
                        gate.withPermit {
                            val c = runCatching { graph.rs.get<SeerrCollection>("/seerr/sammlung/$id") }.getOrNull() ?: return@withPermit emptyList()
                            c.teile.filter { it.jf == null && it.status.isEmpty() && it.poster != null && (it.jahr?.toIntOrNull() ?: 9999) <= year }
                                .map { Missing(it, shortName(c.name)) }
                        }
                    }
                }.awaitAll().flatten().distinctBy { it.item.tmdb }.sortedByDescending { it.item.beliebt }.take(20)
            }
            Result(seasons.await(), films.await())
        }
        runCatching { graph.prefs.edit().putString(KEY, graph.rs.json.encodeToString(Stored.serializer(), Stored(s.userId, System.currentTimeMillis(), r))).apply() }
        return r
    }
}
