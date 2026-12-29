package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.data.TasteItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable

/**
 * „Für dich“ (ohne KI-Dienst). Ausgangspunkt ist der ganze Verlauf samt eigener Auswahl („Was gefällt dir?“):
 *  1. gut zwanzig Titel quer durch den Verlauf, zu jedem die Empfehlungsliste von TMDB – ein einzelner Titel bestimmt nie,
 *  2. gewertet werden Nähe, Genres, Schlagworte, Regie und Qualität (siehe [Chooser]); „Nicht interessiert“ drückt Ähnliches,
 *  3. ausgewählt wird bunt: höchstens zwei Titel zum selben Thema.
 * Einen Tag lang bleibt die Auswahl im Kern gleich (nur Gesehenes und Angefragtes geht), am nächsten rückt sanft Neues nach.
 */
object ForYou {
    /** eine wechselnde Reihe mit einem klaren Grund: Regie, Thema oder „Ähnlich wie …“ */
    @Serializable data class Shelf(val title: String, val caption: String? = null, val items: List<SeerrItem>, val art: String = "")
    /** [wegen]: Grund je Titel als fertiger Satz */
    @Serializable data class Result(val items: List<SeerrItem> = emptyList(), val reihe: Shelf? = null, val wegen: Map<String, String> = emptyMap())
    @Serializable private data class Stored(val user: String, val t: Long, val r: Result)
    /** was zuletzt oben stand (Schlüssel → wie oft, klingt ab) und welche Reihen es waren */
    @Serializable private data class Shown(val user: String, val seen: Map<String, Double> = emptyMap(), val reihen: List<String> = emptyList(), /** Tag, an dem es gemerkt wurde, und was davor galt */ val day: Long = 0,
        val before: Map<String, Double> = emptyMap(), val reihenBefore: List<String> = emptyList())

    private const val KEY = "rs-foryou7"
    private const val SHOWN = "rs-fy-zuletzt3"
    // alle 6 Stunden neu (und nach dem Schauen, siehe Anfragen) – am selben Tag mit demselben Würfel, also kaum anders
    private const val TTL = 6 * 3600_000L
    private const val DAY = 86_400_000L

    private fun read(graph: AppGraph): Stored? = runCatching {
        graph.prefs.getString(KEY, null)?.let { graph.rs.json.decodeFromString(Stored.serializer(), it) }
    }.getOrNull()?.takeIf { it.user == graph.sessions.session.value?.userId }

    /** zuletzt berechnet (sofort da) */
    fun cached(graph: AppGraph): Result? = read(graph)?.r

    /** sehr Bekanntes = 1, unter 400 Stimmen fällt es weg (siehe fine); dazwischen logarithmisch */
    internal fun fame(votes: Int): Double = ((kotlin.math.log10(votes.coerceAtLeast(1).toDouble()) - 2.3) / 1.6).coerceIn(0.0, 1.0)

    /** taugt als Empfehlung: nicht schon da/angefragt, Poster, gut bewertet, bekannt genug (Altes muss sehr bekannt sein) */
    internal fun fine(x: SeerrItem, own: Set<String>, year: Int): Boolean {
        val k = x.art + x.tmdb
        if (k in own || x.status.isNotEmpty() || x.jf != null || x.poster == null) return false
        val y = x.jahr?.take(4)?.toIntOrNull() ?: year
        val minVotes = when { y < 1975 -> 4000; y < 1995 -> 1500; else -> 400 }
        if (!familiar(x) || x.genres.any { it in JUNK }) return false
        return (x.bewertung ?: 0.0) >= 6.6 && x.stimmen >= minVotes && adj(x) >= 6.7
    }

    /**
     * Gehört in eine Liste, die von selbst entsteht (Empfehlungen, Angesagtes, Genres, Ähnliches). Nie mit einer Schrift im Titel, die
     * hier niemand liest; aus Fernost und Co. nur, was wirklich alle kennen („Parasite“, „Squid Game“, Ghibli). Die Suche siebt nicht.
     */
    internal fun familiar(x: SeerrItem): Boolean = !strange(x.titel) && (!farAway(x) || x.stimmen >= 5000)

    /** Dämpfung für alles, was in den letzten Tagen schon oben stand: spürbar, aber nie so viel, dass Schwaches vor Gutem landet */
    internal fun tired(seen: Double): Double = Math.pow(0.88, seen)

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
    internal fun farAway(x: SeerrItem): Boolean = strange(x.titel) || x.sprache?.let { it !in NEAR } ?: (NON_LATIN.containsMatchIn(x.titel) || NON_LATIN.containsMatchIn(x.original.orEmpty()))

    /** Schrift, die hier niemand liest – kommt auch bei englischer Originalsprache vor, wenn TMDB keine Übersetzung hat */
    internal fun strange(t: String) = NON_LATIN.containsMatchIn(t)

    /** Anime: japanischer Zeichentrick */
    internal fun isAnime(x: SeerrItem): Boolean = 16 in x.genres && (x.sprache == "ja" || (x.sprache == null && farAway(x)))

    /**
     * neu UND beliebt UND gut – für das große Bild, wenn dort Angesagtes stehen soll. In den Trends steht viel, was nur gerade
     * laut ist: verlangt werden genug Stimmen mit guter Bewertung (frisch Erschienenes darf weniger Stimmen haben, muss dann
     * aber klar besser sein), deutscher Text, und weder Shows, Konzerte noch Dokus.
     */
    internal fun hot(x: SeerrItem, today: java.time.LocalDate = java.time.LocalDate.now()): Boolean {
        if (farAway(x) || isAnime(x) || x.genres.isEmpty() || x.genres.any { it in JUNK || it in LOUD }) return false
        if (x.poster == null || x.hinter == null || x.text.isBlank() || looksEnglish(x.text)) return false
        val out = x.datum?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() }
        val y = out?.year ?: x.jahr?.take(4)?.toIntOrNull() ?: return false
        if (out != null && out > today) return false
        // Filme aus den letzten anderthalb Jahren, Serien dürfen etwas länger laufen
        val months = out?.let { java.time.temporal.ChronoUnit.MONTHS.between(it, today) } ?: ((today.year - y) * 12L)
        if (months > if (x.art == "serie") 40 else 18) return false
        val r = x.bewertung ?: 0.0
        return (x.stimmen >= 500 && r >= 6.8 && adj(x) >= 6.45) || (x.stimmen >= 150 && r >= 7.3 && months <= 6)
    }

    /** Doku, Musik (Konzertfilme), TV-Film */
    private val LOUD = setOf(99, 10402, 10770)

    /** „Titelseite“ auf das Nötige eingedampft: Schlagworte, Regie, Filmreihe – einmal geholt, vier Wochen gemerkt */
    private class FactBook(private val graph: AppGraph) {
        private val file = java.io.File(graph.platform.cacheDir, "rs-titelwissen.json")
        val map: java.util.concurrent.ConcurrentHashMap<String, Facts> = java.util.concurrent.ConcurrentHashMap(runCatching { graph.rs.json.decodeFromString<Map<String, Facts>>(file.readText()) }.getOrDefault(emptyMap()))
        private val gate = kotlinx.coroutines.sync.Semaphore(4)

        suspend fun of(art: String, tmdb: Int): Facts? {
            val k = art + tmdb; val now = System.currentTimeMillis()
            map[k]?.takeIf { now - it.t < 28 * DAY }?.let { return it }
            return gate.withPermit {
                val p = graph.seerrWarm.path(art, tmdb)
                runCatching { graph.rs.kept<at.romeserver.nativ.data.SeerrTitle>(p, 14 * DAY) }.getOrNull()?.let { d ->
                    Facts(d.schlagworte.map { it.name.lowercase() }, d.schlagworte.map { it.id }, d.regiePersonen.map { it.name }.ifEmpty { d.regie },
                        d.regiePersonen.map { it.id }, d.sammlung?.id, d.genres.mapNotNull { n -> GENRE_ID[at.romeserver.nativ.data.genreDe(n)] }, now).also { map[k] = it }
                } ?: map[k]
            }
        }
        suspend fun all(l: List<SeerrItem>) = coroutineScope { l.map { async { of(it.art, it.tmdb) } }.awaitAll() }
        fun save() = runCatching {
            val keep = map.entries.sortedByDescending { it.value.t }.take(1200).associate { it.key to it.value }
            val tmp = java.io.File(file.path + ".neu"); tmp.writeText(graph.rs.json.encodeToString<Map<String, Facts>>(keep)); tmp.renameTo(file)
        }
    }
    private val GENRE_ID by lazy { at.romeserver.nativ.data.TMDB_GENRES.entries.associate { at.romeserver.nativ.data.genreDe(it.value) to it.key } }

    /** Schlagworte eines Titels (für „Nicht interessiert“) */
    suspend fun facts(graph: AppGraph, art: String, tmdb: Int): Facts? = FactBook(graph).let { b -> b.of(art, tmdb).also { b.save() } }

    private val busy = kotlinx.coroutines.sync.Mutex()

    /** neu berechnen, wenn älter als [TTL] (oder [force], z. B. nach „Was gefällt dir?“); null = nichts Neues */
    suspend fun compute(graph: AppGraph, force: Boolean = false): Result? = busy.withLock {
        val old = read(graph)
        if (!force && old != null && System.currentTimeMillis() - old.t < TTL) return null
        val s = graph.sessions.session.value ?: return null
        val rs = graph.rs
        val year = java.time.LocalDate.now().year
        // ein Würfel je Tag und Person: wer die Seite dreimal öffnet, sieht dreimal dasselbe
        val today = java.time.LocalDate.now().toEpochDay()
        val rnd = kotlin.random.Random(today * 31 + s.userId.hashCode())
        val prev = runCatching { graph.prefs.getString(SHOWN, null)?.let { rs.json.decodeFromString(Shown.serializer(), it) } }.getOrNull()?.takeIf { it.user == s.userId }
        val nope = graph.nope.list.value

        // 1 · Verlauf und eigene Auswahl
        val hist = runCatching { graph.repo.tasteHistory(s) }.getOrNull()
        val liked = graph.taste.list.value
        val likedKeys = liked.map { it.art + it.tmdb }.toSet()
        val seen = TasteProfile.level(
            hist?.seen.orEmpty().filter { it.key !in likedKeys } +
                liked.map { t -> (hist?.all?.get(t.art + t.tmdb) ?: Watched(t.art, t.tmdb, t.title)).let { it.copy(weight = it.weight + 2.0) } },
        )
        if (seen.isEmpty()) return null
        val me = TasteProfile(seen, hist?.all?.values.orEmpty().map { plainGenres(it.genres) })
        val seeds = me.seeds(22, rnd)

        // 2 · Vorschläge: Empfehlungslisten der Ausgangstitel, dazu Bestenlisten und Trends (die zählen nur, wenn sie zum Geschmack passen)
        val gate = kotlinx.coroutines.sync.Semaphore(6)
        val lists = coroutineScope {
            seeds.map { w -> async { gate.withPermit { w to runCatching { rs.kept<SeerrList>("/seerr/aehnlich/${w.art}/${w.tmdb}?typ=empfehlung", 3 * DAY) }.getOrNull()?.ergebnisse.orEmpty() } } }.awaitAll()
        }
        val near = Chooser.near(lists)
        val own = seen.map { it.key }.toHashSet().apply { hist?.all?.keys?.let(::addAll); nope.forEach { add(it.key) } }
        val more = listOf("trending", "trending&seite=2", "filme&sort=bewertung", "filme&sort=bewertung&seite=2", "serien&sort=bewertung", "serien&sort=bewertung&seite=2")
            .flatMap { runCatching { rs.kept<SeerrList>("/seerr/entdecken?liste=$it", 2 * DAY) }.getOrNull()?.ergebnisse.orEmpty().map { x -> if (it.startsWith("serien")) x.copy(art = "serie") else x } }
        val pool = (lists.flatMap { it.second } + more).filter { fine(it, own, year) }.distinctBy { it.art + it.tmdb }
        if (pool.isEmpty()) return null

        // 3 · Vorauswahl nach dem, was ohne weitere Abfrage bekannt ist; nur für diese die Schlagworte holen
        val book = FactBook(graph)
        // was heute gemerkt wurde, dämpft erst ab morgen
        val rows = prev?.let { if (it.day == today) it.reihenBefore else it.reihen }.orEmpty()
        val far = prev?.let { if (it.day == today) it.before else it.seen }.orEmpty()
        fun rate(x: SeerrItem, f: Facts?): Double =
            Chooser.score(x, near[x.art + x.tmdb], f, me, year) * Chooser.damp(x, f?.tags.orEmpty(), nope) * tired(far[x.art + x.tmdb] ?: 0.0)
        val first = pool.sortedByDescending { rate(it, book.map[it.art + it.tmdb]) }.take(56)
        book.all(first)
        val rated = first.mapNotNull { x ->
            val f = book.map[x.art + x.tmdb]
            // Fortsetzungen nur, wenn man die Reihe schon kennt
            if (f != null && f.reihe != null && f.tags.any { it == "sequel" } && !me.knows(f.reihe)) return@mapNotNull null
            Pick(x, rate(x, f) * (0.94 + 0.12 * kotlin.random.Random((x.art + x.tmdb).hashCode() * 31L + today).nextDouble()), Themes.of(f?.tags.orEmpty(), x.plain()), f, Chooser.why(x, near[x.art + x.tmdb], f, me))
        }
        val top = Chooser.choose(rated, 28)
        if (top.isEmpty()) return null

        // 4 · die wechselnde Reihe
        val used = top.take(12).map { it.key }.toHashSet() + own
        val reihe = runCatching { shelf(graph, me, seeds, lists, book, used, nope, rows, year, rnd) }.getOrNull()
        val r = Result(top.map { it.x }, reihe, top.mapNotNull { p -> p.why?.let { p.key to it } }.toMap())
        book.save()
        runCatching {
            // gemerkt: was jetzt oben steht (ältere Einträge klingen ab) und welche Reihen zuletzt dran waren
            val now = far.mapValues { it.value * 0.5 }.filterValues { it > 0.1 }.toMutableMap()
            top.take(12).forEach { p -> now.merge(p.key, 1.0, Double::plus) }
            graph.prefs.edit()
                .putString(KEY, rs.json.encodeToString(Stored.serializer(), Stored(s.userId, System.currentTimeMillis(), r)))
                .putString(SHOWN, rs.json.encodeToString(Shown.serializer(), Shown(s.userId, now, (listOfNotNull(reihe?.title) + rows).distinct().take(6), today, far, rows)))
                .apply()
        }
        r
    }

    /** Regie, Thema oder „Ähnlich wie …“ – was zuletzt dran war, setzt aus */
    private suspend fun shelf(
        graph: AppGraph, me: TasteProfile, seeds: List<Watched>, lists: List<Pair<Watched, List<SeerrItem>>>, book: FactBook,
        used: Set<String>, nope: List<Nope>, before: List<String>, year: Int, rnd: kotlin.random.Random,
    ): Shelf? {
        fun ok(x: SeerrItem) = familiar(x) && x.art + x.tmdb !in used && x.status.isEmpty() && x.jf == null && x.hinter != null && x.poster != null && x.stimmen >= 300 && (x.bewertung ?: 0.0) >= 6.3 &&
            x.genres.none { it in JUNK } && (x.jahr?.take(4)?.toIntOrNull() ?: 0) <= year
        /** Rollen einer Person kommen ohne Genres – aus den Angaben nachtragen */
        suspend fun full(l: List<SeerrItem>) = l.also { book.all(it) }.map { x -> if (x.genres.isEmpty()) x.copy(genres = book.map[x.art + x.tmdb]?.genres.orEmpty()) else x }
            .filter { Chooser.damp(it, book.map[it.art + it.tmdb]?.tags.orEmpty(), nope) > 0.6 }
        suspend fun regie(): Shelf? {
            me.regie.entries.filter { "Regie: ${it.key}" !in before }.sortedByDescending { (_, l) -> l.sumOf { it.weight } * (0.7 + 0.6 * rnd.nextDouble()) }.take(4).forEach { (name, l) ->
                // die Nummer der Person steht bei einem ihrer Filme
                val id = l.sortedByDescending { it.weight }.take(2).firstNotNullOfOrNull { w -> book.of("film", w.tmdb)?.let { f -> f.regie.indexOf(name).takeIf { it >= 0 }?.let(f.regieIds::getOrNull) } } ?: return@forEach
                val p = runCatching { graph.rs.kept<at.romeserver.nativ.data.SeerrPersonInfo>("/seerr/person/$id", 7 * DAY) }.getOrNull() ?: return@forEach
                val films = full(p.rollen.filter { it.art == "film" && it.rolle.equals("Director", true) }.map { it.item() }.filter(::ok).sortedByDescending { adj(it) }.take(8))
                if (films.size >= 3) return Shelf("Regie: $name", "${number(l.size)} Filme hast du schon gesehen", films, "regie")
            }
            return null
        }
        suspend fun thema(): Shelf? {
            me.theme.entries.filter { (n, l) -> l.size >= 4 && n != "Geschichte" && "Thema: $n" !in before && nope.none { x -> n in Themes.of(x.tags, plainGenres(x.genres.mapNotNull { at.romeserver.nativ.data.TMDB_GENRES[it] })) } }
                .sortedByDescending { (_, l) -> l.sumOf { it.weight } * (0.6 + 0.8 * rnd.nextDouble()) }.take(3).forEach { (name, l) ->
                    val fit = lists.flatMap { it.second }.distinctBy { it.art + it.tmdb }.filter(::ok).filter { x -> name in Themes.of(book.map[x.art + x.tmdb]?.tags.orEmpty(), x.plain()) }.sortedByDescending { me.genreFit(it.plain()) * adj(it) }.take(10)
                    if (fit.size >= 4) return Shelf("Thema: $name", "${number(l.size)} Titel dazu hast du gesehen", fit, "thema")
                }
            return null
        }
        fun wie(): Shelf? = lists.filter { (w, _) -> w in seeds.take(10) && "Ähnlich wie „${w.title}“" !in before }.firstNotNullOfOrNull { (w, l) ->
            l.filter { ok(it) && fine(it, used, year) }.sortedByDescending { x -> (1 - l.indexOf(x) / 26.0) + me.genreFit(x.plain()) }.take(10).takeIf { it.size >= 4 }?.let { Shelf("Ähnlich wie „${w.title}“", null, it, "wie") }
        }
        // reihum: Regie, Thema, Ähnliches – je nachdem, was zuletzt stand
        val last = before.firstOrNull().orEmpty()
        val order = when { last.startsWith("Regie") -> listOf(1, 2, 0); last.startsWith("Thema") -> listOf(2, 0, 1); else -> listOf(0, 1, 2) }
        for (k in order) (when (k) { 0 -> regie(); 1 -> thema(); else -> wie() })?.let { return it }
        return null
    }

    internal fun number(n: Int) = listOf("Kein", "Ein", "Zwei", "Drei", "Vier", "Fünf", "Sechs", "Sieben", "Acht", "Neun", "Zehn", "Elf", "Zwölf").getOrNull(n) ?: "$n"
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
