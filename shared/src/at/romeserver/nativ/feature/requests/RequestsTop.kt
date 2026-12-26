package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.SeerrItem
import kotlinx.serialization.Serializable

/**
 * Das große Bild der Anfragen-Seite. Die fünf Titel werden immer im Voraus gewählt – beim Verlassen des Bereichs und kurz
 * nach dem Start der App – und samt Bildern bereitgelegt. Beim Öffnen steht alles sofort da und ändert sich nicht mehr,
 * solange man hinsieht (vorher wurde erst beim Antippen gewürfelt, und das Bild kam sichtbar hinterher).
 */
internal class RequestsTop(private val graph: AppGraph) {
    @Serializable class Top(val user: String, val t: Long, val items: List<SeerrItem>, val whys: Map<String, String>)

    @Volatile private var top: Top? = null
    @Volatile private var read = false
    private val user get() = graph.sessions.session.value?.userId.orEmpty()
    val items: List<SeerrItem> get() = top?.items.orEmpty()

    /** was oben steht; gewählt wird nur, wenn noch nichts bereitliegt */
    @Synchronized fun of(st: RequestsState): Top? {
        if (!read) {
            read = true
            top = runCatching { graph.prefs.getString(KEY, null)?.let { graph.rs.json.decodeFromString(Top.serializer(), it) } }.getOrNull()?.takeIf { it.user == user }
                ?.let { t -> Top(t.user, t.t, t.items.filter { open(it, st) }, t.whys) }
        }
        // gewählt wird erst, wenn die Trends da sind (sonst gewönne, was zufällig zuerst geladen war)
        if (items.size < 3 && st.rankFilme != null) pick(st, emptyList())
        return top
    }

    /** niemand sieht hin: Angefragtes auffüllen; liegt die Auswahl schon länger zurück, ganz neu. true = es hat sich etwas geändert */
    @Synchronized fun renew(st: RequestsState, after: Long = 10 * 60_000L): Boolean {
        val old = top
        val stay = old?.items.orEmpty().filter { open(it, st) }
        val stale = old == null || System.currentTimeMillis() - old.t > after
        if (!stale && stay.size >= 5) return false
        return pick(st, if (stale) emptyList() else stay)
    }

    /** Bilder und Farbstimmung bereitlegen */
    suspend fun warm() = graph.seerrWarm.hero(items)

    /** noch nicht da und nicht angefragt (der Stand in den Listen kann älter sein als die Anfrage) */
    private fun open(x: SeerrItem, st: RequestsState) = x.status.isEmpty() && x.jf == null && st.req?.eintraege?.none { it.tmdb == x.tmdb && it.art == x.art } != false

    private fun pick(st: RequestsState, keep: List<SeerrItem>): Boolean {
        // Empfehlungen – nicht nur aus dem, was man geschaut hat: persönlich (Platz in „Für dich“), gerade angesagt
        // (Platz in der Rangliste) und gut bewertet zählen zusammen; wer in beidem vorkommt, bekommt einen Bonus. Dazu nur
        // Titel mit Bild und Text, die noch nicht da oder angefragt sind. Bei jedem Besuch andere (siehe choose).
        val now = java.time.LocalDate.now()
        fun ok(x: SeerrItem) = x.hinter != null && x.poster != null && x.text.isNotBlank() && open(x, st)
        val year = now.year
        // wie frisch: dieses/letztes Jahr voll, bis 6 Jahre halb, älter nichts
        fun fresh(x: SeerrItem) = x.jahr?.take(4)?.toIntOrNull()?.let { y -> when { y >= year - 2 -> 1.0; y >= year - 6 -> 0.5; else -> 0.0 } } ?: 0.0
        val personal = st.fy?.items.orEmpty().take(20).withIndex().associate { (i, x) -> x.art + x.tmdb to i }
        val trend = (st.rankFilme.orEmpty().withIndex() + st.rankSerien.orEmpty().withIndex()).associate { (i, x) -> x.art + x.tmdb to i }
        // Kandidaten: vor allem „Für dich“ (eigene Vorlieben, beste zuerst); Trends nur, wenn sie auch persönlich passen –
        // oder als Ersatz, solange es noch nichts Persönliches gibt. Uralt (älter als 25 Jahre) kommt nicht nach oben.
        fun recentEnough(x: SeerrItem) = (x.jahr?.take(4)?.toIntOrNull() ?: year) >= year - 25
        // ganz oben nur, was wirklich taugt: bekannt, gut bewertet (bereinigt um die Stimmen), kein Anime/Fernes, deutscher Text
        val mine = st.fy?.items.orEmpty().take(20).filter { ok(it) && recentEnough(it) && ForYou.heroWorthy(it) }
        val hot = (st.rankFilme.orEmpty() + st.rankSerien.orEmpty()).filter { ok(it) && ForYou.heroWorthy(it) }
        val pool = (if (mine.size >= 5) mine + hot.filter { x -> personal.containsKey(x.art + x.tmdb) } else mine + hot).distinctBy { it.art + it.tmdb }
        fun score(x: SeerrItem): Double {
            val k = x.art + x.tmdb
            val p = personal[k]?.let { 1.0 - it / 20.0 } ?: 0.0
            val t = trend[k]?.let { 1.0 - it / 10.0 } ?: 0.0
            val q = if (x.stimmen >= 100) (((x.bewertung ?: 0.0) - 6.0) / 3.0).coerceIn(0.0, 1.0) else 0.0
            // englischer Inhaltstext = keine deutsche Fassung bei TMDB → eher nicht ganz oben zeigen
            val de = if (looksEnglish(x.text)) -0.15 else 0.0
            return 0.6 * p + 0.12 * t + 0.1 * q + 0.18 * fresh(x) + de
        }
        fun why(x: SeerrItem): String {
            val k = x.art + x.tmdb
            val w = st.fy?.wegen?.get(k)
            return when {
                k in personal && k in trend && w != null -> "Gerade angesagt – und passt zu „$w“"
                k in personal && w != null -> "Weil du „$w“ geschaut hast"
                k in trend -> "Diese Woche überall gefragt"
                else -> "Hervorragend bewertet"
            }
        }
        if (pool.isEmpty()) return false
        val l = choose(pool, keep, ::score)
        val kept = top?.whys.orEmpty()
        top = Top(user, if (keep.isEmpty()) System.currentTimeMillis() else top?.t ?: 0, l, l.associate { x -> x.spotId() to (kept[x.spotId()]?.takeIf { x in keep } ?: why(x)) })
        graph.prefs.edit().putString(KEY, graph.rs.json.encodeToString(Top.serializer(), top!!)).apply()
        return true
    }

    /**
     * Fünf für oben: [keep] bleibt, der Rest wird aufgefüllt. Was zuletzt oben stand, zählt deutlich weniger (je länger her,
     * desto mehr wieder), dazu etwas Zufall.
     */
    private fun choose(pool: List<SeerrItem>, keep: List<SeerrItem>, score: (SeerrItem) -> Double): List<SeerrItem> {
        fun key(x: SeerrItem) = x.art + x.tmdb
        val before = graph.prefs.getString("anf-oben", null)?.split(',').orEmpty()
        val rnd = kotlin.random.Random(System.nanoTime())
        val left = pool.filter { x -> keep.none { key(it) == key(x) } }.associateWith { x ->
            val i = before.indexOf(key(x))
            (0.3 + score(x).coerceAtLeast(0.0)) * (if (i < 0) 1.0 else 0.2 + 0.6 * i / 20.0) * (0.8 + 0.4 * rnd.nextDouble())
        }.toMutableMap()
        val out = ArrayList(keep)
        while (out.size < 5 && left.isNotEmpty()) {
            // Filme und Serien mischen: dreimal dieselbe Art hintereinander nur, wenn es nichts anderes gibt
            val same = out.takeLast(2).map { it.art }.distinct().singleOrNull()?.takeIf { out.size >= 2 }
            val x = left.maxBy { (k, v) -> if (k.art == same) v * 0.4 else v }.key
            left.remove(x); out += x
        }
        graph.prefs.edit().putString("anf-oben", (out.map(::key) + before).distinct().take(20).joinToString(",")).apply()
        return out
    }

    private companion object { const val KEY = "anf-top" }
}
