package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.data.Seed
import at.romeserver.nativ.data.TasteItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

/**
 * „Für dich“ (ohne KI-Dienst): Ausgangstitel sind vor allem die Titel, die man unter „Was gefällt dir?“ selbst ausgewählt
 * hat, dazu – schwächer – was man zuletzt geschaut hat (die Watch-History ist nicht immer die eigene). Zu jedem holt Seerr
 * die TMDB-Empfehlungen. Gewertet wird:
 *  - Passung: Gewicht des Ausgangstitels × Platz in dessen Liste; passt etwas zu mehreren, zählt das deutlich mehr,
 *  - Bekanntheit: Stimmen (logarithmisch) – Obskures fällt weg oder rutscht nach hinten,
 *  - Qualität: Bewertung; Neueres leicht bevorzugt.
 * Damit nicht ein Ausgangstitel alles bestimmt, wird beim Auswählen abwechselnd gestreut. Pro Person gemerkt, 6 Stunden.
 */
object ForYou {
    /** „Weil du „X“ gesehen hast“: Empfehlungen zu einem der stärksten Ausgangstitel */
    @Serializable data class Because(val titel: String, val art: String, val items: List<SeerrItem>)
    /** „Top bewertet: Genre“ – bestbewertet im Lieblingsgenre */
    @Serializable data class TopGenre(val id: Int, val name: String, val list: String, val items: List<SeerrItem>)
    @Serializable data class Result(val items: List<SeerrItem> = emptyList(), val why: String? = null, val weil: List<Because> = emptyList(), val gen: TopGenre? = null, val wegen: Map<String, String> = emptyMap())
    @Serializable private data class Stored(val user: String, val t: Long, val items: List<SeerrItem>, val why: String?, val weil: List<Because> = emptyList(), val gen: TopGenre? = null, val wegen: Map<String, String> = emptyMap())
    @Serializable private data class Picks(val user: String, val items: List<TasteItem>)

    private const val KEY = "rs-foryou3"
    private const val PICKS = "rs-geschmack"
    // öfter frisch: nach 90 Minuten neu (und gleich nach einem fertig geschauten Titel, siehe Anfragen)
    private const val TTL = 90 * 60_000L

    private fun read(graph: AppGraph): Stored? = runCatching {
        graph.prefs.getString(KEY, null)?.let { graph.rs.json.decodeFromString(Stored.serializer(), it) }
    }.getOrNull()?.takeIf { it.user == graph.sessions.session.value?.userId }

    /** zuletzt berechnet (sofort da) */
    fun cached(graph: AppGraph): Result? = read(graph)?.let { Result(it.items, it.why, it.weil, it.gen, it.wegen) }

    /** „Was gefällt dir?“ – selbst ausgewählte Titel dieser Person */
    fun picks(graph: AppGraph): List<TasteItem> = runCatching {
        graph.prefs.getString(PICKS, null)?.let { graph.rs.json.decodeFromString(Picks.serializer(), it) }
    }.getOrNull()?.takeIf { it.user == graph.sessions.session.value?.userId }?.items.orEmpty()

    fun savePicks(graph: AppGraph, items: List<TasteItem>) {
        val u = graph.sessions.session.value?.userId ?: return
        graph.prefs.edit().putString(PICKS, graph.rs.json.encodeToString(Picks.serializer(), Picks(u, items))).apply()
    }

    /** sehr Bekanntes = 1, unter 300 Stimmen fällt es weg; dazwischen logarithmisch */
    internal fun fame(votes: Int): Double = ((kotlin.math.log10(votes.coerceAtLeast(1).toDouble()) - 2.3) / 1.6).coerceIn(0.0, 1.0)

    /** taugt als Empfehlung: nicht schon da/angefragt, Poster, gut bewertet, bekannt genug (Altes muss sehr bekannt sein) */
    internal fun fine(x: SeerrItem, own: Set<String>, year: Int): Boolean {
        val k = x.art + x.tmdb
        if (k in own || x.status.isNotEmpty() || x.jf != null || x.poster == null) return false
        val y = x.jahr?.take(4)?.toIntOrNull() ?: year
        val minVotes = when { y < 1975 -> 4000; y < 1995 -> 1500; else -> 300 }
        return (x.bewertung ?: 0.0) >= 6.4 && x.stimmen >= minVotes
    }

    /** neu berechnen, wenn älter als 6 Stunden (oder [force], z. B. nach „Was gefällt dir?“); null = nichts Neues */
    suspend fun compute(graph: AppGraph, force: Boolean = false): Result? {
        val old = read(graph)
        if (!force && old != null && System.currentTimeMillis() - old.t < TTL) return null
        val s = graph.sessions.session.value ?: return null
        val year = java.time.LocalDate.now().year
        // Ausgangstitel: eigene Auswahl stark; die History zählt weniger, sobald man selbst ausgewählt hat
        val picked = picks(graph)
        val history = runCatching { graph.repo.forYouSeeds(s) }.getOrDefault(emptyList())
        val hw = if (picked.size >= 3) 0.45 else 1.0
        val seeds = (picked.takeLast(8).reversed().map { Seed(it.art, it.tmdb, it.title, 3.6) } + history.take(6).map { it.copy(weight = it.weight * hw) })
            .distinctBy { it.art + it.tmdb }.take(12)
        if (seeds.isEmpty()) return null
        val lists = coroutineScope {
            seeds.map { sd -> async { sd to runCatching { graph.rs.get<SeerrList>("/seerr/aehnlich/${sd.art}/${sd.tmdb}?typ=empfehlung") }.getOrNull()?.ergebnisse.orEmpty() } }.awaitAll()
        }
        val own = seeds.map { it.art + it.tmdb }.toSet()
        val rel = HashMap<String, Double>()
        val hits = HashMap<String, Int>()
        val item = HashMap<String, SeerrItem>()
        val from = HashMap<String, HashMap<String, Double>>()
        for ((sd, l) in lists) {
            l.forEachIndexed { rank, x ->
                if (!fine(x, own, year)) return@forEachIndexed
                val k = x.art + x.tmdb
                val p = sd.weight * (1.0 - rank.coerceAtMost(19) / 22.0)
                rel.merge(k, p, Double::plus)
                hits.merge(k, 1, Int::plus)
                item[k] = x
                from.getOrPut(k) { HashMap() }.merge(sd.title, p, Double::plus)
            }
        }
        // Geschmack: welche Genres in allem Empfohlenen stark vorkommen (gewichtet mit der Passung) – so zählt bei jedem
        // Titel auch, ob er zu dem passt, was einem insgesamt gefällt, nicht nur zu einem einzelnen Ausgangstitel
        val gw = HashMap<Int, Double>()
        rel.forEach { (k, v) -> item.getValue(k).genres.take(3).forEach { g -> gw.merge(g, v, Double::plus) } }
        val gmax = gw.values.maxOrNull() ?: 1.0
        fun taste(x: SeerrItem): Double = x.genres.take(3).map { (gw[it] ?: 0.0) / gmax }.sortedDescending().take(2).let { l -> if (l.isEmpty()) 0.0 else l.sum() / 2 }
        val relMax = rel.values.maxOrNull() ?: 1.0

        fun score(k: String): Double {
            val x = item.getValue(k)
            val support = 1.0 + 0.35 * ((hits[k] ?: 1) - 1).coerceAtMost(3)
            val q = (0.75 + ((x.bewertung ?: 6.4) - 6.4) / 6.0).coerceIn(0.75, 1.15)
            val y = x.jahr?.take(4)?.toIntOrNull() ?: 0
            val fresh = if (y >= year - 8) 1.1 else 1.0
            return rel.getValue(k) * support * (0.45 + 0.55 * fame(x.stimmen)) * q * fresh * (0.8 + 0.4 * taste(x))
        }
        // streuen: nach jeder Wahl zählt, was vom selben Ausgangstitel kommt, etwas weniger
        val lead = from.mapValues { (_, m) -> m.maxBy { it.value }.key }
        val left = rel.keys.associateWith(::score).toMutableMap()
        val used = HashMap<String, Int>()
        val top = buildList {
            while (size < 20 && left.isNotEmpty()) {
                val k = left.maxBy { (k, v) -> v * Math.pow(0.82, (used[lead[k]] ?: 0).toDouble()) }.key
                left.remove(k); add(item.getValue(k)); used.merge(lead[k] ?: "", 1, Int::plus)
            }
        }
        if (top.isEmpty()) return null
        val wegen = top.associate { x -> (x.art + x.tmdb) to (lead[x.art + x.tmdb] ?: "") }
        // „Weil du …“: zu den zwei stärksten Ausgangstiteln – aber nicht nur „ähnlich wie X“: gut die Hälfte zählt die
        // Nähe zu X, der Rest der eigene Geschmack (Genres, passt auch zu anderen Lieblingen) und wie bekannt es ist.
        // Was weder zu X noch zum Geschmack recht passt, fällt raus; was oben schon steht, rutscht nach hinten.
        val shown = top.take(10).map { it.art + it.tmdb }.toSet()
        val weil = lists.sortedByDescending { it.first.weight }.mapNotNull { (sd, l) ->
            val f = l.withIndex().filter { fine(it.value, own, year) }
                .map { (i, x) ->
                    val near = 1.0 - i / 22.0
                    val mine = ((rel[x.art + x.tmdb] ?: 0.0) / relMax).coerceIn(0.0, 1.0)
                    val v = 0.55 * near + 0.25 * taste(x) + 0.1 * mine + 0.1 * fame(x.stimmen) - if (x.art + x.tmdb in shown) 0.6 else 0.0
                    x to v
                }
                .filter { (x, v) -> v > 0.25 || taste(x) > 0.3 }
                .sortedByDescending { it.second }
                .map { it.first }
            if (f.size >= 6) Because(sd.title, sd.art, f.take(20)) else null
        }.take(2)
        // Lieblingsgenre: das häufigste unter den Empfehlungen → dort das Bestbewertete (nur Bekanntes)
        val gid = top.flatMap { it.genres.take(2) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val gen = gid?.let { id ->
            val tv = id in setOf(10759, 10762, 10763, 10764, 10765, 10766, 10767, 10768)
            val list = (if (tv) "gs-" else "gf-") + id
            val l = runCatching { graph.rs.get<SeerrList>("/seerr/entdecken?liste=$list&sort=bewertung") }.getOrNull()?.ergebnisse.orEmpty().filter { fine(it, own, year) && it.stimmen >= 800 }
            val name = at.romeserver.nativ.data.TMDB_GENRES[id]
            if (l.size >= 4 && name != null) TopGenre(id, name, list, l.take(20)) else null
        }
        runCatching {
            graph.prefs.edit().putString(KEY, graph.rs.json.encodeToString(Stored.serializer(), Stored(s.userId, System.currentTimeMillis(), top, null, weil, gen, wegen))).apply()
        }
        return Result(top, null, weil, gen, wegen)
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
