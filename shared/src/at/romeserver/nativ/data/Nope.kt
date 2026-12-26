package at.romeserver.nativ.data

import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.feature.requests.ForYou
import at.romeserver.nativ.feature.requests.Nope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/**
 * „Nicht interessiert“: diese Titel empfiehlt die App nicht mehr, Ähnliches seltener (siehe Chooser.damp). Gemerkt im Konto,
 * damit es auf allen Geräten gilt. Zurückgenommene bleiben mit Zeitpunkt vermerkt, sonst brächte ein anderes Gerät sie wieder.
 */
class NopeStore(private val graph: AppGraph) {
    @Serializable private data class Saved(val user: String = "", val l: List<Nope> = emptyList(), val weg: Map<String, Long> = emptyMap())

    private var saved = read()
    private val _list = MutableStateFlow(saved.l)
    val list: StateFlow<List<Nope>> = _list

    private fun read(): Saved = runCatching { graph.prefs.getString(KEY, null)?.let { graph.rs.json.decodeFromString(Saved.serializer(), it) } }.getOrNull()
        ?.takeIf { it.user == graph.sessions.session.value?.userId } ?: Saved(graph.sessions.session.value?.userId.orEmpty())

    fun add(x: SeerrItem) {
        val now = System.currentTimeMillis()
        val n = Nope(x.art, x.tmdb, x.titel, x.jahr, x.poster, x.genres, t = now)
        change { s -> s.copy(l = (listOf(n) + s.l.filter { it.key != n.key }).take(MAX), weg = s.weg - n.key) }
        // die Schlagworte sagen, was daran nicht gefällt – nachtragen, sobald sie da sind
        graph.scope.launch {
            val f = runCatching { ForYou.facts(graph, x.art, x.tmdb) }.getOrNull()
            if (f != null) change { s -> s.copy(l = s.l.map { if (it.key == n.key) it.copy(tags = f.tags, genres = it.genres.ifEmpty { f.genres }) else it }) }
        }
    }

    fun remove(key: String) = change { s -> s.copy(l = s.l.filter { it.key != key }, weg = (s.weg + (key to System.currentTimeMillis())).entries.sortedByDescending { it.value }.take(MAX).associate { it.key to it.value }) }

    @Synchronized private fun change(send: Boolean = true, f: (Saved) -> Saved) {
        val n = f(saved)
        if (n == saved) return
        saved = n; _list.value = n.l
        graph.prefs.edit().putString(KEY, graph.rs.json.encodeToString(Saved.serializer(), n)).apply()
        if (!send) return
        val s = graph.sessions.session.value ?: return
        graph.scope.launch { runCatching { graph.accountStore.write(s, ACC, graph.rs.json.encodeToString(Saved.serializer(), saved)) } }
    }

    /** anderer Benutzer: nichts von vorher zeigen */
    @Synchronized fun reset() { saved = read(); _list.value = saved.l }

    /** aus dem Konto holen: je Titel gilt die jüngere Entscheidung */
    fun pull() {
        val s = graph.sessions.session.value ?: return
        graph.scope.launch {
            runCatching {
                val c = graph.accountStore.read(s, ACC)?.let { graph.rs.json.decodeFromString(Saved.serializer(), it) } ?: return@launch
                if (graph.sessions.session.value?.userId != s.userId) return@launch
                change(send = false) { h -> merge(h.l, h.weg, c.l, c.weg).let { (l, w) -> h.copy(user = s.userId, l = l, weg = w) } }
            }
        }
    }

    companion object {
        private const val KEY = "rs-nicht"
        private const val ACC = "nicht"
        private const val MAX = 200

        internal fun merge(a: List<Nope>, aw: Map<String, Long>, b: List<Nope>, bw: Map<String, Long>): Pair<List<Nope>, Map<String, Long>> {
            val weg = (aw.keys + bw.keys).associateWith { maxOf(aw[it] ?: 0, bw[it] ?: 0) }
            val l = (a + b).groupBy { it.key }.values.map { g -> g.maxWith(compareBy({ it.t }, { it.tags.size })) }.filter { it.t > (weg[it.key] ?: 0) }.sortedByDescending { it.t }.take(MAX)
            val on = l.map { it.key }.toSet()
            return l to weg.filterKeys { it !in on }
        }
    }
}
