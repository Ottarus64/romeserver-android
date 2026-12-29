package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.TMDB_GENRES
import at.romeserver.nativ.data.genreDe
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlinx.serialization.Serializable

/*
 * Geschmack und Auswahl für „Für dich“ – reine Rechnung ohne Netz, damit sie sich prüfen lässt (TasteProfileTest).
 * Es zählt der ganze Verlauf, nicht die letzten paar Titel: ein einzelner Film darf nie bestimmen, was empfohlen wird.
 */

/** ein geschauter (oder ausgewählter) Titel samt dem, was ihn ausmacht; [reihe] = TMDB-Filmreihe */
data class Watched(
    val art: String, val tmdb: Int, val title: String, val genres: List<String> = emptyList(), val tags: List<String> = emptyList(),
    val regie: List<String> = emptyList(), val weight: Double = 1.0, val reihe: Int? = null,
) { val key get() = art + tmdb }

/** was über einen Vorschlag bekannt ist, sobald seine Angaben geladen sind (liegt länger im Zwischenspeicher) */
@Serializable data class Facts(
    val tags: List<String> = emptyList(), val tagIds: List<Int> = emptyList(), val regie: List<String> = emptyList(), val regieIds: List<Int> = emptyList(),
    val reihe: Int? = null, val genres: List<Int> = emptyList(), val t: Long = 0,
)

/** „Nicht interessiert“: der Titel verschwindet, Ähnliches kommt seltener */
@Serializable data class Nope(
    val art: String, val tmdb: Int, val title: String, val year: String? = null, val poster: String? = null,
    val genres: List<Int> = emptyList(), val tags: List<String> = emptyList(), val t: Long = 0,
) { val key get() = art + tmdb }

/** Vorschlag mit allem, was gerechnet wurde */
class Pick(val x: SeerrItem, val score: Double, val themes: Set<String>, val facts: Facts?, val why: String?) { val key get() = x.art + x.tmdb }

/** Genres auf einen Nenner: Serien heißen bei TMDB anders („Sci-Fi & Fantasy“) als Filme */
internal fun plainGenres(names: List<String>): Set<String> = names.flatMap { n ->
    when (val d = genreDe(n)) {
        "Sci-Fi & Fantasy" -> listOf("Science-Fiction", "Fantasy")
        "Action & Abenteuer", "Action & Adventure" -> listOf("Action", "Abenteuer")
        "Krieg & Politik" -> listOf("Kriegsfilm")
        "Dokumentarfilm" -> listOf("Dokumentation")
        "Spannung" -> listOf("Thriller")
        "Biografie" -> listOf("Historie")
        else -> listOf(d)
    }
}.toSet()

internal fun SeerrItem.plain(): Set<String> = plainGenres(genres.mapNotNull { TMDB_GENRES[it] })

/** Themen, von denen höchstens zwei in einer Auswahl stehen – erkannt an den Schlagworten (TMDB, Englisch) und Genres */
internal object Themes {
    private val words: List<Pair<String, Regex>> = listOf(
        "Krieg" to "world war|\\bwar\\b|wartime|soldier|\\bnazi|holocaust|military|vietnam|d-day|atomic bomb|nuclear weapon|manhattan project|\\bcold war|navy|battlefield|army",
        "Superhelden" to "superhero|super power|supervillain|marvel|dc comics|dc universe|based on comic|masked vigilante",
        "Weltraum" to "\\bspace\\b|spacecraft|spaceship|space travel|astronaut|outer space|space opera|\\bmars\\b|space station",
        "Außerirdische" to "\\balien|extraterrestrial|first contact|ufo",
        "Zeitreisen" to "time travel|time loop|time machine|time paradox|alternate timeline",
        "Künstliche Intelligenz" to "artificial intelligence|android\\b|\\brobot|cyborg|virtual reality|simulated reality",
        "Nach dem Untergang" to "post-apocalyptic|dystopia|apocalypse|end of the world|pandemic",
        "Zombies" to "zombie|undead",
        "Vampire" to "vampire|werewolf",
        "Geister" to "haunted|ghost|possession|exorcism|demon|occult|supernatural horror",
        "Serienmörder" to "serial killer|psychopath|slasher",
        "Mafia" to "mafia|mobster|gangster|organized crime|crime family|crime boss|yakuza",
        "Drogen" to "drug cartel|drug dealer|drug lord|drug trafficking|narco|cartel",
        "Raubzug" to "\\bheist|bank robbery|robbery|con artist|thief",
        "Agenten" to "\\bspy\\b|espionage|secret agent|\\bcia\\b|\\bmi6\\b|undercover agent",
        "Ermittler" to "detective|murder investigation|police investigation|whodunit|murder mystery|investigator",
        "Vor Gericht" to "courtroom|lawyer|\\btrial\\b|legal drama",
        "Im Krankenhaus" to "hospital|doctor|surgeon|medical drama",
        "Im Gefängnis" to "prison",
        "Auftragskiller" to "hitman|assassin|contract killer",
        "Rache" to "\\brevenge|vengeance",
        "Boxen und Sport" to "\\bsport|boxing|boxer|football|basketball|baseball|racing|formula 1",
        "Musiker" to "musician|\\bband\\b|\\bsinger|rock star|music business",
        "Zauberei" to "\\bmagic\\b|wizard|witch|sorcer",
        "Drachen und Schwerter" to "dragon|sword and sorcery|medieval|\\bknight|sword fight|high fantasy",
        "Königshäuser" to "royal family|\\bqueen\\b|\\bking\\b|monarchy|royalty|\\bcourt intrigue",
        "Haie und Monster" to "\\bshark|giant monster|kaiju|dinosaur|creature feature",
        "Erwachsenwerden" to "coming of age|high school|teenager",
        "Liebe" to "love triangle|falling in love|romantic comedy|\\bromcom",
        "Wilder Westen" to "\\bwestern\\b|cowboy|gunslinger|outlaw",
    ).map { it.first to Regex(it.second) }

    /** Themen eines Titels; Kriegs- und Westernfilme zählen schon am Genre, damit auch ohne Schlagworte nichts durchrutscht */
    fun of(tags: List<String>, genres: Set<String>): Set<String> = buildSet {
        if ("Kriegsfilm" in genres) add("Krieg")
        if ("Western" in genres) add("Wilder Westen")
        if ("Historie" in genres) add("Geschichte")
        tags.forEach { t -> words.forEach { (n, r) -> if (n !in this && r.containsMatchIn(t)) add(n) } }
    }

    /** sagt nichts über den Geschmack (Machart, Vorlage, Abspann) */
    private val EMPTY = Regex("based on|aftercredit|duringcredit|woman director|sequel|prequel|remake|reboot|spin off|spinoff|anime|cartoon|miniseries|\\b(new york|los angeles|london|paris|california|usa|england)\\b|1[89]\\d0s|20\\d0s|one day|\\d{4}|imax|3d|black and white|live action|lgbt|\\bgay\\b|sitcom|ensemble cast|suspense|dramatic|intense|amused|hilarious|excited|admiring|complex|bold|serious|tense|thoughtful")
    fun telling(tag: String) = tag.length > 2 && !EMPTY.containsMatchIn(tag)
}

/**
 * Was jemand mag, aus allem Geschauten. [library]: Genres der ganzen Bibliothek – ein Genre zählt erst, wenn es öfter
 * geschaut wird, als es ohnehin herumliegt (sonst wäre jeder ein Drama-Fan).
 */
class TasteProfile(val seen: List<Watched>, library: List<Set<String>> = emptyList()) {
    private val total = seen.sumOf { it.weight }.coerceAtLeast(0.001)
    val genre: Map<String, Double>
    val tag: Map<String, Double>
    /** Regie → Titel, die man davon kennt (nur ab zweien) */
    val regie: Map<String, List<Watched>>
    /** Thema → Titel, die man davon kennt */
    val theme: Map<String, List<Watched>>
    private val regieMax: Double
    private val reihen = seen.mapNotNull { it.reihe }.toHashSet()

    init {
        val per = seen.map { it to plainGenres(it.genres) }
        val sum = HashMap<String, Double>(); val n = HashMap<String, Int>()
        per.forEach { (w, g) -> g.forEach { sum.merge(it, w.weight, Double::plus); n.merge(it, 1, Int::plus) } }
        val lib = HashMap<String, Int>().apply { library.forEach { l -> l.forEach { merge(it, 1, Int::plus) } } }
        val most = sum.values.maxOrNull() ?: 1.0
        genre = sum.mapValues { (g, w) ->
            val share = w / total
            val base = if (library.isEmpty()) share else (lib[g] ?: 0).toDouble() / library.size
            // wenige Titel sagen wenig: erst ab etwa zehn zählt die Vorliebe voll
            val sure = n.getValue(g) / (n.getValue(g) + 5.0)
            val lift = (ln((share + 0.03) / (base + 0.03)) / ln(2.0)).coerceIn(-1.0, 1.0) * sure
            (0.6 * w / most + 0.4 * (lift + 1) / 2 * sure).coerceIn(0.0, 1.0)
        }
        val ts = HashMap<String, Double>(); val tn = HashMap<String, Int>()
        seen.forEach { w -> w.tags.map { it.lowercase() }.distinct().filter(Themes::telling).forEach { ts.merge(it, w.weight, Double::plus); tn.merge(it, 1, Int::plus) } }
        // ein Schlagwort zählt erst, wenn es in zwei verschiedenen Titeln vorkommt; Allerweltsworte verlieren an Gewicht
        val raw = ts.filterKeys { tn.getValue(it) >= 2 }.mapValues { (t, w) -> w.pow(0.7) * ln(1 + seen.size / tn.getValue(t).toDouble()) }
        val tm = raw.values.maxOrNull() ?: 1.0
        tag = raw.mapValues { it.value / tm }
        regie = seen.filter { it.art == "film" }.flatMap { w -> w.regie.map { it to w } }.groupBy({ it.first }, { it.second }).filterValues { it.size >= 2 }
        regieMax = regie.values.maxOfOrNull { l -> l.sumOf { it.weight } } ?: 1.0
        theme = per.flatMap { (w, g) -> Themes.of(w.tags.map { it.lowercase() }, g).map { it to w } }.groupBy({ it.first }, { it.second })
    }

    fun genreFit(g: Set<String>): Double = if (g.isEmpty()) 0.3 else g.map { genre[it] ?: 0.0 }.sortedDescending().take(3).average()

    /** mehrere passende Schlagworte verstärken sich, laufen aber gegen 1 */
    fun tagFit(tags: List<String>): Double = 1 - tags.map { it.lowercase() }.distinct().fold(1.0) { a, t -> a * (1 - 0.45 * (tag[t] ?: 0.0)) }

    fun regieFit(names: List<String>): Double = names.maxOfOrNull { n -> regie[n]?.let { l -> 0.5 + 0.5 * l.sumOf { it.weight } / regieMax } ?: 0.0 } ?: 0.0

    /** kennt man schon einen Teil dieser Filmreihe? */
    fun knows(reihe: Int?): Boolean = reihe != null && reihe in reihen

    /**
     * Ausgangstitel quer durch den Verlauf: das Gewicht zählt, aber jede Wahl macht Verwandtes (gleiches erstes Genre, gleiche
     * Filmreihe, gleiches Thema) unwahrscheinlicher. [rnd] sorgt dafür, dass nicht jedes Mal dieselben drankommen.
     */
    fun seeds(n: Int, rnd: kotlin.random.Random): List<Watched> {
        // der Zufall hängt am Titel, nicht an seiner Stelle im Verlauf: ein neu gesehener Film würfelt nicht alle anderen um
        val salt = rnd.nextInt()
        val left = seen.associateWith { it.weight.pow(0.6) * (0.6 + 0.8 * kotlin.random.Random(it.key.hashCode() * 31L + salt).nextDouble()) }.toMutableMap()
        val used = HashMap<String, Int>()
        fun marks(w: Watched) = buildList {
            plainGenres(w.genres).take(2).forEach { add("g$it" to 0.86) }
            Themes.of(w.tags.map { it.lowercase() }, plainGenres(w.genres)).forEach { add("t$it" to 0.6) }
            w.reihe?.let { add("r$it" to 0.15) }
        }
        val out = ArrayList<Watched>()
        while (out.size < n && left.isNotEmpty()) {
            val w = left.maxBy { (w, v) -> marks(w).fold(v) { a, (k, f) -> a * f.pow(used[k] ?: 0) } }.key
            left.remove(w); out += w
            marks(w).forEach { used.merge(it.first, 1, Int::plus) }
        }
        return out
    }

    companion object {
        /** Gewicht nach Alter: Neues zählt mehr, Altes bleibt aber immer dabei */
        fun recent(days: Double): Double = 0.6 + 0.4 * exp(-days.coerceAtLeast(0.0) / 365)

        /** gedeckelt: niemand darf mehr als das Doppelte des Üblichen wiegen */
        fun level(l: List<Watched>): List<Watched> {
            if (l.size < 3) return l
            val mid = l.map { it.weight }.sorted()[l.size / 2]
            return l.map { if (it.weight > mid * 2.5) it.copy(weight = mid * 2.5) else it }
        }
    }
}

/** Auswahl: Passung aus vielen Listen, Geschmack, Themen – und Grenzen, damit die Reihe bunt bleibt */
internal object Chooser {
    /** Ergebnis je Titel: wie stark er sich aus den Ausgangstiteln ergibt und welche es waren (stärkster zuerst) */
    class Near(val sim: Double, val from: List<Watched>)

    /**
     * Nähe: jede Liste gibt höchstens die Hälfte des Restes dazu. Steht etwas nur bei einem einzigen Titel, kommt es nie über
     * 0,5 – erst mehrere verschiedene Titel zusammen tragen etwas nach oben.
     */
    fun near(lists: List<Pair<Watched, List<SeerrItem>>>): Map<String, Near> {
        val top = lists.maxOfOrNull { it.first.weight } ?: 1.0
        val hits = HashMap<String, MutableList<Pair<Watched, Double>>>()
        lists.forEach { (w, l) -> l.forEachIndexed { i, x -> hits.getOrPut(x.art + x.tmdb) { ArrayList() } += w to (1 - i.coerceAtMost(19) / 26.0) * (0.65 + 0.35 * w.weight / top) } }
        return hits.mapValues { (_, h) -> Near(1 - h.fold(1.0) { a, (_, p) -> a * (1 - 0.5 * p) }, h.sortedByDescending { it.second }.map { it.first }) }
    }

    /** wie sehr „Nicht interessiert“ einen Titel drückt: 1 = gar nicht */
    fun damp(x: SeerrItem, tags: List<String>, nope: List<Nope>): Double {
        val g = x.plain()
        val mine = Themes.of(tags, g)
        val low = tags.toHashSet()
        var f = 1.0
        nope.forEach { n ->
            val ng = plainGenres(n.genres.mapNotNull { TMDB_GENRES[it] })
            val same = Themes.of(n.tags, ng).count { it in mine }
            val words = n.tags.count { it in low && Themes.telling(it) }
            // gleiches Genre allein heißt nichts – erst Thema oder mehrere Schlagworte machen zwei Titel ähnlich
            if (same > 0) f *= 0.72
            if (words >= 2) f *= 0.8
            if (ng.isNotEmpty() && ng == g) f *= 0.93
        }
        return f.coerceAtLeast(0.15)
    }

    fun score(x: SeerrItem, near: Near?, f: Facts?, p: TasteProfile, year: Int): Double {
        val fit = 0.46 * (near?.sim ?: 0.0) + 0.24 * p.genreFit(x.plain()) + 0.20 * p.tagFit(f?.tags.orEmpty()) + 0.10 * p.regieFit(f?.regie.orEmpty())
        val q = 0.6 + 0.4 * ((ForYou.adj(x) - 6.7) / 1.5).coerceIn(0.0, 1.0)
        val y = x.jahr?.take(4)?.toIntOrNull() ?: 0
        return fit * q * (0.75 + 0.25 * ForYou.fame(x.stimmen)) * (if (y >= year - 10) 1.06 else 1.0)
    }

    /** warum: Regie, sonst die Titel, von denen es kommt, sonst das Thema */
    fun why(x: SeerrItem, near: Near?, f: Facts?, p: TasteProfile): String? {
        if (x.art == "film") f?.regie?.firstOrNull { it in p.regie }?.let { r -> return "Regie: $r, wie bei „${p.regie.getValue(r).maxBy { it.weight }.title}“" }
        val from = near?.from.orEmpty().map { it.title }.distinct()
        if (from.size >= 2) return "Passt zu „${from[0]}“ und „${from[1]}“"
        if (from.size == 1) return "Passt zu „${from[0]}“"
        val t = Themes.of(f?.tags.orEmpty(), x.plain()).maxByOrNull { p.theme[it]?.size ?: 0 }?.takeIf { (p.theme[it]?.size ?: 0) >= 3 }
        return t?.let { "Thema: $it" }
    }

    /** Titel ohne Zusatz („Dune: Part Two“ → „dune“) – erkennt Reihen auch ohne geladene Angaben */
    fun stem(t: String): String = t.lowercase().substringBefore(':').substringBefore(" – ").substringBefore(" - ").replace(Regex("\\s+(\\d+|[ivx]+|teil.*|part.*|kapitel.*)$"), "").trim()

    const val PER = 20
    /**
     * Bunt gemischt: je [PER] Titel höchstens zwei zum selben Thema, zwei derselben Regie, einer je Filmreihe, sechs mit demselben
     * Hauptgenre, und weder Filme noch Serien über 70 %. Reicht es dann nicht, fallen Genre- und Artgrenze – die Themen nie.
     */
    fun choose(all: List<Pick>, n: Int = PER): List<Pick> {
        val out = ArrayList<Pick>()
        val left = all.sortedByDescending { it.score }.toMutableList()
        fun fits(p: Pick, strict: Boolean): Boolean {
            // gezählt wird im laufenden Abschnitt von zwanzig
            val now = out.drop(out.size / PER * PER)
            if (p.themes.any { t -> now.count { t in it.themes } >= 2 }) return false
            p.facts?.regie?.firstOrNull()?.let { r -> if (p.x.art == "film" && now.count { it.facts?.regie?.firstOrNull() == r } >= 2) return false }
            p.facts?.reihe?.let { r -> if (out.any { it.facts?.reihe == r }) return false }
            stem(p.x.titel).let { s -> if (s.length > 2 && out.any { stem(it.x.titel) == s }) return false }
            if (!strict) return true
            p.x.genres.firstOrNull()?.let { g -> if (now.count { it.x.genres.firstOrNull() == g } >= 6) return false }
            return now.count { it.x.art == p.x.art } < PER * 7 / 10
        }
        while (out.size < n && left.isNotEmpty()) {
            // nicht dreimal hintereinander dasselbe Hauptgenre
            val g = out.takeLast(2).mapNotNull { it.x.genres.firstOrNull() }.takeIf { it.size == 2 }?.distinct()?.singleOrNull()
            val p = left.firstOrNull { fits(it, true) && it.x.genres.firstOrNull() != g } ?: left.firstOrNull { fits(it, true) } ?: left.firstOrNull { fits(it, false) } ?: break
            left.remove(p); out += p
        }
        return out
    }
}
