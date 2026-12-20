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
 * Damit nicht ein Ausgangstitel alles bestimmt, wird beim Auswählen abwechselnd gestreut. Damit nicht immer dasselbe
 * dasteht, merkt sich die App, was zuletzt oben stand, und schiebt es bei der nächsten Berechnung nach hinten (klingt
 * nach ein paar Runden wieder ab); dazu ein kleiner Zufall. Neu gerechnet alle 4 Stunden und nach dem Schauen.
 */
object ForYou {
    /** „Weil du „X“ gesehen hast“: Empfehlungen zu einem der stärksten Ausgangstitel */
    @Serializable data class Because(val titel: String, val art: String, val items: List<SeerrItem>)
    /** „Top bewertet: Genre“ – bestbewertet im Lieblingsgenre */
    @Serializable data class TopGenre(val id: Int, val name: String, val list: String, val items: List<SeerrItem>)
    @Serializable data class Result(val items: List<SeerrItem> = emptyList(), val why: String? = null, val weil: List<Because> = emptyList(), val gen: TopGenre? = null, val wegen: Map<String, String> = emptyMap())
    @Serializable private data class Stored(val user: String, val t: Long, val items: List<SeerrItem>, val why: String?, val weil: List<Because> = emptyList(), val gen: TopGenre? = null, val wegen: Map<String, String> = emptyMap())
    @Serializable private data class Picks(val user: String, val items: List<TasteItem>)
    /** was zuletzt oben stand (Schlüssel → wie oft, klingt ab) und welches Genre/welche „Weil du“-Titel es waren */
    @Serializable private data class Shown(val user: String, val seen: Map<String, Double> = emptyMap(), val gen: Int? = null, val weil: List<String> = emptyList())

    private const val KEY = "rs-foryou5"
    private const val PICKS = "rs-geschmack"
    private const val SHOWN = "rs-fy-zuletzt"
    // alle 4 Stunden neu (und nach dem Schauen, siehe Anfragen) – jedes Mal mit anderen Titeln vorn
    private const val TTL = 4 * 3600_000L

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
        // fremdsprachig (nicht Europa/USA) nur, wenn es wirklich viele kennen; Anime nur sehr Bekanntes (Ghibli o. Ä.)
        val minFar = if (isAnime(x)) 5000 else if (farAway(x)) 1500 else 0
        if (x.genres.any { it in JUNK }) return false
        return (x.bewertung ?: 0.0) >= 6.4 && x.stimmen >= maxOf(minVotes, minFar) && adj(x) >= 6.55
    }

    /** Kinder, Nachrichten, Reality, Seifenoper, Talk – gehört nicht in Empfehlungen */
    internal val JUNK = setOf(10762, 10763, 10764, 10766, 10767)

    /**
     * Bewertung, bereinigt um die Zahl der Stimmen (wie bei IMDb): mit wenigen Stimmen zählt sie nur wenig, der Rest
     * kommt aus einem Mittelwert von 6,3. So kommt ein neuer Titel mit 7,5 aus 200 Stimmen nicht mehr vor echte Klassiker.
     */
    internal fun adj(x: SeerrItem): Double {
        val v = x.stimmen.toDouble(); val m = 1500.0
        return (v * (x.bewertung ?: 0.0) + m * 6.3) / (v + m)
    }

    /** gut genug für ganz oben („Top Empfehlung“): bekannt, gut, nah, mit deutschem Text, kein Anime */
    internal fun heroWorthy(x: SeerrItem): Boolean =
        !farAway(x) && !isAnime(x) && x.genres.none { it in JUNK } && x.stimmen >= 500 && adj(x) >= 6.9 && x.text.isNotBlank() && !looksEnglish(x.text)

    /** Sprachen, die hier üblich sind (Originalsprache) – alles andere gilt als „fern“ */
    private val NEAR = setOf("en", "de", "fr", "es", "it", "nl", "sv", "da", "no", "nb", "fi", "is", "pt", "pl", "cs", "ga")
    private val NON_LATIN = Regex("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsHangul}\\p{IsCyrillic}\\p{IsThai}\\p{IsArabic}\\p{IsDevanagari}]")

    /** fern: Originalsprache nicht aus Europa/USA (ab rs-api 0.13.1 bekannt, sonst an der Schrift des Titels erkannt) */
    internal fun farAway(x: SeerrItem): Boolean = x.sprache?.let { it !in NEAR } ?: (NON_LATIN.containsMatchIn(x.titel) || NON_LATIN.containsMatchIn(x.original.orEmpty()))

    /** Anime: japanischer Zeichentrick */
    internal fun isAnime(x: SeerrItem): Boolean = 16 in x.genres && (x.sprache == "ja" || (x.sprache == null && farAway(x)))

    /** neu berechnen, wenn älter als 6 Stunden (oder [force], z. B. nach „Was gefällt dir?“); null = nichts Neues */
    suspend fun compute(graph: AppGraph, force: Boolean = false): Result? {
        val old = read(graph)
        if (!force && old != null && System.currentTimeMillis() - old.t < TTL) return null
        val s = graph.sessions.session.value ?: return null
        val year = java.time.LocalDate.now().year
        // Ausgangstitel: die eigene Auswahl („Was gefällt dir?“) bestimmt; bei vielen wechselt bei jeder Berechnung, welche
        // 14 zum Zug kommen (sonst wären es immer dieselben). Die History zählt nur ein Viertel, sobald man drei oder mehr
        // ausgewählt hat (sie ist nicht immer die eigene) – vorher trägt sie allein.
        val picked = picks(graph)
        val history = runCatching { graph.repo.forYouSeeds(s) }.getOrDefault(emptyList())
        val hMax = history.maxOfOrNull { it.weight }?.takeIf { it > 0 } ?: 1.0
        val hw = if (picked.size >= 3) 0.25 else 1.0
        val rnd = kotlin.random.Random(System.currentTimeMillis() / 60_000L)
        val prev = runCatching { graph.prefs.getString(SHOWN, null)?.let { graph.rs.json.decodeFromString(Shown.serializer(), it) } }.getOrNull()?.takeIf { it.user == s.userId }
        val pickSeeds = picked.shuffled(rnd).take(14).map { Seed(it.art, it.tmdb, it.title, 1.0) }
        val seeds = (pickSeeds + history.take(if (picked.size >= 3) 4 else 8).map { it.copy(weight = hw * it.weight / hMax) })
            .distinctBy { it.art + it.tmdb }.take(18)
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
        val pickKeys = pickSeeds.map { it.title }.toSet()
        rel.forEach { (k, v) ->
            // mit eigener Auswahl zählt für den Geschmack nur, was von ihr kommt
            val w = if (pickKeys.isEmpty()) v else from[k].orEmpty().filterKeys { it in pickKeys }.values.sum()
            if (w > 0) item.getValue(k).genres.take(3).forEach { g -> gw.merge(g, w, Double::plus) }
        }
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
        // streuen: nach jeder Wahl zählt, was vom selben Ausgangstitel kommt, etwas weniger; was zuletzt oben stand, rutscht
        // nach hinten (0,6 je Mal, klingt ab), und ein kleiner Zufall (±15 %) sorgt für Bewegung
        val lead = from.mapValues { (_, m) -> m.maxBy { it.value }.key }
        val seen = prev?.seen.orEmpty()
        val left = rel.keys.associateWith { k -> score(k) * Math.pow(0.6, seen[k] ?: 0.0) * (0.85 + 0.3 * rnd.nextDouble()) }.toMutableMap()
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
        // welche Ausgangstitel: die eigenen zuerst, aber nicht dieselben wie beim letzten Mal, und durchgemischt
        val lastWeil = prev?.weil.orEmpty().toSet()
        val weil = lists.sortedByDescending { (sd, _) -> sd.weight * (if (sd.title in lastWeil) 0.3 else 1.0) * (0.7 + 0.6 * rnd.nextDouble()) }.mapNotNull { (sd, l) ->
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
        // Genre: eines der vier, die einem am meisten liegen – jedes Mal ein anderes als zuletzt (gewichteter Zufall)
        val genres = gw.entries.filter { it.key !in JUNK && at.romeserver.nativ.data.TMDB_GENRES[it.key] != null }.sortedByDescending { it.value }.take(4)
            .filter { it.key != prev?.gen }.ifEmpty { gw.entries.sortedByDescending { it.value }.take(1) }
        val gid = genres.takeIf { it.isNotEmpty() }?.let { l ->
            var r = rnd.nextDouble() * l.sumOf { it.value }
            l.firstOrNull { r -= it.value; r <= 0 }?.key ?: l.first().key
        }
        val gen = gid?.let { id ->
            val tv = id in setOf(10759, 10762, 10763, 10764, 10765, 10766, 10767, 10768)
            val list = (if (tv) "gs-" else "gf-") + id
            val l = runCatching { graph.rs.get<SeerrList>("/seerr/entdecken?liste=$list&sort=bewertung") }.getOrNull()?.ergebnisse.orEmpty().filter { fine(it, own, year) && it.stimmen >= 800 }
            val name = at.romeserver.nativ.data.TMDB_GENRES[id]
            if (l.size >= 4 && name != null) TopGenre(id, name, list, l.take(20)) else null
        }
        runCatching {
            // gemerkt: was jetzt oben steht (ältere Einträge klingen ab), welches Genre, welche „Weil du“-Titel
            val now = seen.mapValues { it.value * 0.5 }.filterValues { it > 0.1 }.toMutableMap()
            top.take(12).forEach { x -> now.merge(x.art + x.tmdb, 1.0, Double::plus) }
            graph.prefs.edit()
                .putString(KEY, graph.rs.json.encodeToString(Stored.serializer(), Stored(s.userId, System.currentTimeMillis(), top, null, weil, gen, wegen)))
                .putString(SHOWN, graph.rs.json.encodeToString(Shown.serializer(), Shown(s.userId, now, gen?.id, weil.map { it.titel })))
                .apply()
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
