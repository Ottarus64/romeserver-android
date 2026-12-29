package at.romeserver.nativ.data

import at.romeserver.nativ.AppGraph
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

/** IMDb-Wertung eines Titels; [w] = null: bei IMDb (noch) keine. [n] Stimmen, [t] wann geholt */
@Serializable data class Score(val w: Double? = null, val n: Int = 0, val t: Long = 0)

/**
 * IMDb-Wertungen für alles aus Seerr – damit auf der Karte dieselbe Zahl steht wie auf der Seite des Titels. Sie kommen gesammelt
 * vom Vermittler (Zusatz imdb.js). Ohne ihn kennt nur Seerr die von Filmen, und zwar je Titelseite: dann werden sie dort
 * mitgenommen, wo es sich lohnt ([fill] mit deep). Gemerkt auf dem Gerät, beim nächsten Mal stehen sie sofort da.
 */
class Scores(private val graph: AppGraph) {
    private val file = File(graph.platform.cacheDir, "rs-imdb.json")
    private val _map = MutableStateFlow(runCatching { graph.rs.json.decodeFromString<Map<String, Score>>(file.readText()) }.getOrDefault(emptyMap()))
    val map: StateFlow<Map<String, Score>> = _map
    /** bis dahin nicht mehr fragen: der Vermittler hat den Zusatz nicht */
    @Volatile private var without = 0L
    private val gate = Semaphore(4)

    private fun old(k: String, now: Long) = _map.value[k]?.let { now - it.t > (if (it.w == null) DAY else 4 * DAY) } ?: true

    /** nachfragen, was fehlt oder alt ist; kehrt spätestens nach [wait] zurück, der Rest kommt still nach */
    suspend fun fill(l: List<SeerrItem>, wait: Long = 2_500, deep: Boolean = false) {
        val now = System.currentTimeMillis()
        val ask = l.distinctBy { it.key }.filter { old(it.key, now) }
        if (ask.isEmpty()) return
        val job = graph.scope.launch {
            if (now > without) ask.chunked(60).map { part -> async { runCatching { batch(part) } } }.awaitAll()
            if (deep && now < without) ask.filter { it.art == "film" }.map { x -> async { gate.withPermit { runCatching { graph.rs.kept<SeerrTitle>(graph.seerrWarm.path(x.art, x.tmdb), 14 * DAY) } }.onSuccess(::learn) } }.awaitAll()
            save()
        }
        withTimeoutOrNull(wait) { job.join() }
    }

    private suspend fun batch(l: List<SeerrItem>) {
        try {
            val r = graph.rs.json.decodeFromString<Answer>(graph.rs.raw("GET", "/seerr/imdb?ids=" + l.joinToString(",") { it.art + "-" + it.tmdb }))
            val t = System.currentTimeMillis()
            put(r.werte.mapKeys { it.key.replace("-", "") }.mapValues { (_, v) -> Score(v.getOrNull(0), v.getOrNull(1)?.toInt() ?: 0, t) })
        } catch (e: RsError) { if (e.status == 404) without = System.currentTimeMillis() + 3600_000L; throw e }
    }

    /** Titelseite geladen: ihre IMDb-Wertung mitnehmen, wenn der Vermittler keine eigenen hat */
    fun learn(d: SeerrTitle) {
        val w = d.bewertungen.imdb?.wert ?: return
        val k = d.art + d.tmdb
        if (_map.value[k]?.w == null) put(mapOf(k to Score(w, 0, System.currentTimeMillis())))
    }

    /** Wertungen der Folgen einer Staffel; leer, wenn es keine gibt */
    suspend fun episodes(tmdb: Int, season: Int): Map<Int, Double> = if (System.currentTimeMillis() < without) emptyMap() else
        runCatching { graph.rs.kept<Episodes>("/seerr/imdb/folgen/$tmdb/$season", DAY).werte.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap() }.getOrDefault(emptyMap())

    @Synchronized private fun put(m: Map<String, Score>) { if (m.isNotEmpty()) _map.value = _map.value + m }

    @Synchronized private fun save() {
        val m = _map.value.let { if (it.size <= MOST) it else it.entries.sortedByDescending { e -> e.value.t }.take(MOST).associate { e -> e.key to e.value } }
        runCatching { val tmp = File(file.path + ".neu"); tmp.writeText(graph.rs.json.encodeToString(m)); tmp.renameTo(file) }
    }

    @Serializable private data class Answer(val werte: Map<String, List<Double>> = emptyMap())
    @Serializable data class Episodes(val werte: Map<String, Double> = emptyMap())
    private companion object { const val DAY = 86_400_000L; const val MOST = 4000 }
}

/** Kennung wie in Listen und Merkern („film603“) */
val SeerrItem.key get() = art + tmdb
