package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.ReqSpot
import at.romeserver.nativ.data.SeerrItem
import kotlinx.serialization.Serializable

/**
 * Das große Bild der Anfragen-Seite. Die fünf Titel werden immer im Voraus gewählt – beim Verlassen des Bereichs und kurz
 * nach dem Start der App – und samt Bildern bereitgelegt. Beim Öffnen steht alles sofort da und ändert sich nicht mehr,
 * solange man hinsieht (vorher wurde erst beim Antippen gewürfelt, und das Bild kam sichtbar hinterher).
 * Was darin steht, bestimmt die Einstellung [ReqSpot].
 */
internal class RequestsTop(private val graph: AppGraph) {
    @Serializable class Top(val user: String, val t: Long, val items: List<SeerrItem>, val whys: Map<String, String>, val mode: String = "")

    @Volatile private var top: Top? = null
    @Volatile private var read = false
    private val user get() = graph.sessions.session.value?.userId.orEmpty()
    private val mode get() = graph.look.look.value.reqSpot
    val items: List<SeerrItem> get() = top?.items.orEmpty()

    /** was oben steht; gewählt wird nur, wenn noch nichts bereitliegt */
    @Synchronized fun of(st: RequestsState): Top? {
        if (!read) {
            read = true
            top = runCatching { graph.prefs.getString(KEY, null)?.let { graph.rs.json.decodeFromString(Top.serializer(), it) } }.getOrNull()?.takeIf { it.user == user && it.mode == mode.name }
                ?.let { t -> Top(t.user, t.t, t.items.filter { open(it, st) }, t.whys, t.mode) }
        }
        // gewählt wird erst, wenn die Trends da sind (sonst gewönne, was zufällig zuerst geladen war)
        if (items.size < 3 && st.rankFilme != null) pick(st, emptyList())
        return top
    }

    /** niemand sieht hin: Angefragtes auffüllen; liegt die Auswahl schon länger zurück oder gilt eine andere Einstellung, ganz neu. true = es hat sich etwas geändert */
    @Synchronized fun renew(st: RequestsState, after: Long = 10 * 60_000L): Boolean {
        val old = top
        val stay = old?.items.orEmpty().filter { open(it, st) }
        val stale = old == null || old.mode != mode.name || System.currentTimeMillis() - old.t > after
        if (!stale && stay.size >= 5) return false
        return pick(st, if (stale) emptyList() else stay)
    }

    /** Bilder und Farbstimmung bereitlegen */
    suspend fun warm() = graph.seerrWarm.hero(items)

    /** noch nicht da, nicht angefragt und nicht abgewählt (der Stand in den Listen kann älter sein als die Anfrage) */
    private fun open(x: SeerrItem, st: RequestsState) = x.status.isEmpty() && x.jf == null && st.req?.eintraege?.none { it.tmdb == x.tmdb && it.art == x.art } != false &&
        graph.nope.list.value.none { it.key == x.art + x.tmdb }

    private fun pick(st: RequestsState, keep: List<SeerrItem>): Boolean {
        val year = java.time.LocalDate.now().year
        fun key(x: SeerrItem) = x.art + x.tmdb
        fun ok(x: SeerrItem) = x.hinter != null && x.poster != null && x.text.isNotBlank() && open(x, st)
        val before = graph.prefs.getString("anf-oben", null)?.split(',').orEmpty()
        val rnd = kotlin.random.Random(System.nanoTime())
        // was zuletzt oben stand, zählt deutlich weniger (je länger her, desto mehr wieder), dazu etwas Zufall
        fun List<Pair<SeerrItem, Double>>.mixed() = map { (x, v) ->
            val i = before.indexOf(key(x))
            x to v * (if (i < 0) 1.0 else 0.2 + 0.6 * i / 20.0) * (0.8 + 0.4 * rnd.nextDouble())
        }.sortedByDescending { it.second }.map { it.first }

        // für dich: Platz in „Für dich“; ganz oben nur Bekanntes und gut Bewertetes, nichts Uraltes
        val mine = st.fy?.items.orEmpty().take(24).filter { ok(it) && ForYou.heroWorthy(it) && (it.jahr?.take(4)?.toIntOrNull() ?: year) >= year - 25 }
            .mapIndexed { i, x -> x to 1.0 - i / 40.0 }.mixed()
        // neu und beliebt: Reihenfolge der Woche, streng gesiebt (siehe ForYou.hot)
        val week = st.hot.filter { ok(it) && ForYou.hot(it) }
        val hot = week.mapIndexed { i, x -> x to 1.0 - i / 30.0 }.mixed()
        val (items, whys) = (arrange(mode, mine, hot, week, keep).takeIf { it.size >= 3 }
            // zu wenig übrig: mit dem jeweils anderen auffüllen, statt ein halb leeres Bild zu zeigen
            ?: (arrange(mode, mine, hot, week, keep) + mine + hot).distinctBy(::key).take(5)).let { l ->
            val kept = top?.whys.orEmpty()
            val hotKeys = week.map(::key).toSet()
            l to l.associate { x -> x.spotId() to (kept[x.spotId()]?.takeIf { x in keep } ?: st.fy?.wegen?.get(key(x))?.takeIf { x in mine } ?: if (key(x) in hotKeys) "Diese Woche sehr gefragt" else "Hervorragend bewertet") }
        }
        if (items.isEmpty()) return false
        top = Top(user, if (keep.isEmpty()) System.currentTimeMillis() else top?.t ?: 0, items, whys, mode.name)
        graph.prefs.edit().putString(KEY, graph.rs.json.encodeToString(Top.serializer(), top!!)).putString("anf-oben", (items.map(::key) + before).distinct().take(20).joinToString(",")).apply()
        return true
    }

    internal companion object {
        private const val KEY = "anf-top"

        /**
         * Fünf für oben. [mine]/[hot] sind schon durchgemischt, [week] ist die echte Reihenfolge der Woche. [keep] bleibt stehen, der
         * Rest wird aufgefüllt.
         */
        internal fun arrange(mode: ReqSpot, mine: List<SeerrItem>, hot: List<SeerrItem>, week: List<SeerrItem>, keep: List<SeerrItem> = emptyList()): List<SeerrItem> {
            val out = LinkedHashMap<String, SeerrItem>()
            keep.forEach { out[it.art + it.tmdb] = it }
            /** nächster aus [l]: dreimal dieselbe Art hintereinander nur, wenn es nichts anderes gibt */
            fun next(l: List<SeerrItem>) {
                if (out.size >= 5) return
                val same = out.values.toList().takeLast(2).takeIf { it.size == 2 }?.map { it.art }?.distinct()?.singleOrNull()
                val free = l.filter { it.art + it.tmdb !in out }
                (free.firstOrNull { it.art != same } ?: free.firstOrNull())?.let { out[it.art + it.tmdb] = it }
            }
            when (mode) {
                ReqSpot.PERSOENLICH -> repeat(5) { next(mine) }
                ReqSpot.BELIEBT -> repeat(5) { next(hot) }
                ReqSpot.MIX -> { repeat(5) { i -> next(if (i % 2 == 0) mine else hot) }; repeat(5) { next(mine) }; repeat(5) { next(hot) } }
                // die zwei Meistgefragten bleiben auch dann vorn, wenn sie schon letztes Mal da waren
                ReqSpot.ERST -> { week.filter { it.art + it.tmdb !in out }.take((2 - keep.size).coerceAtLeast(0)).forEach { out[it.art + it.tmdb] = it }; repeat(5) { next(mine) }; repeat(5) { next(hot) } }
            }
            return out.values.take(5)
        }
    }
}
