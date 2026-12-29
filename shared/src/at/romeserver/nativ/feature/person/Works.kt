package at.romeserver.nativ.feature.person

import androidx.compose.runtime.Immutable
import at.romeserver.nativ.data.PersonInfo
import at.romeserver.nativ.data.PersonWork
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrPersonInfo
import at.romeserver.nativ.data.SeerrRole
import at.romeserver.nativ.data.TMDB_GENRES
import at.romeserver.nativ.data.genreDe
import at.romeserver.nativ.data.MediaCard

/*
 * Filmografie: was eine Person gemacht hat, Bibliothek und Seerr zu einer Liste zusammengelegt. Ein Titel steht einmal da, auch
 * wenn jemand Regie führt und mitspielt. (Ohne Oberfläche, damit es sich prüfen lässt.)
 */

/** Aufgabe bei einem Titel; Reihenfolge = Reihenfolge der Filter */
enum class Job(val label: String) {
    REGIE("Regie"), SCHAUSPIEL("Schauspiel"), DREHBUCH("Drehbuch"), IDEE("Idee"), PRODUKTION("Produktion"), MUSIK("Musik"), KAMERA("Kamera"), SCHNITT("Schnitt"),
    ANDERES("Weiteres"),
    /** als sie selbst: Talkshows, Preisverleihungen, Dokus – sonst begräbt das bei Bekannten die Filme */
    AUFTRITT("Auftritte"),
}

@Immutable
data class Work(
    val series: Boolean,
    val title: String,
    /** Erscheinungstag oder nur das Jahr (ISO, sortierbar); null = angekündigt */
    val date: String?,
    val jobs: Set<Job>,
    /** gespielte Figur */
    val role: String?,
    val genres: Set<String>,
    /** in der Bibliothek */
    val card: MediaCard?,
    /** aus Seerr (zum Anfragen) */
    val item: SeerrItem?,
    val votes: Int = 0,
) {
    val key get() = card?.id ?: ("s" + item?.art + item?.tmdb)
    /** ohne Datum: angekündigt, also ganz neu – in der Bibliothek fehlt nur die Angabe, dann ans alte Ende */
    val order get() = date ?: if (card != null) "0000" else "9999"
    val year get() = date?.take(4)?.toIntOrNull()
    /** „als Cobb“, „Regie · Drehbuch“ */
    val note: String get() = buildList {
        jobs.filter { it != Job.SCHAUSPIEL && it != Job.AUFTRITT && it != Job.ANDERES }.sorted().take(2).forEach { add(it.label) }
        if (role != null) add("als $role") else if (isEmpty()) jobs.minOrNull()?.takeIf { it != Job.ANDERES }?.let { add(if (it == Job.AUFTRITT) "Auftritt" else it.label) }
    }.joinToString(" · ")
}

enum class WorkSort(val label: String) { NEU("Neueste zuerst"), ALT("Älteste zuerst"), BEKANNT("Bekannteste zuerst") }

@Immutable
data class WorkFilter(val series: Boolean? = null, val job: Job? = null, val mine: Boolean = false, val genre: String? = null, val sort: WorkSort = WorkSort.NEU)

object Works {
    private val SELF = Regex("""(?i)^(self|himself|herself|themselves|themself|er selbst|sie selbst)\b.*""")
    /** Gespräch, Nachrichten, Reality */
    private val TALK = setOf(10767, 10763, 10764)

    fun job(name: String): Job? = when (name) {
        "" -> null
        "Actor", "Voice" -> Job.SCHAUSPIEL
        "Director", "Co-Director", "Series Director" -> Job.REGIE
        "Writer", "Screenplay", "Story", "Teleplay", "Co-Writer", "Novel", "Author", "Book", "Characters", "Original Story", "Original Film Writer", "Comic Book", "Short Story" -> Job.DREHBUCH
        "Creator", "Idea" -> Job.IDEE
        "Original Music Composer", "Music", "Composer", "Songs", "Main Title Theme Composer", "Theme Song Performance" -> Job.MUSIK
        "Director of Photography", "Cinematography" -> Job.KAMERA
        "Editor", "Co-Editor" -> Job.SCHNITT
        else -> if (name.endsWith("Producer")) Job.PRODUKTION else null
    }

    private fun SeerrRole.work(): Work {
        val names = role(rolle)
        val self = names != null && SELF.matches(names) || (names != null || "Actor" in jobs) && genres.any { it in TALK }
        val set = buildSet {
            if (jobs.isNotEmpty()) jobs.forEach { j -> add(if (j == "Actor") (if (self) Job.AUFTRITT else Job.SCHAUSPIEL) else job(j) ?: Job.ANDERES) }
            // ältere rs-api: nur ein Feld, darin die Figur oder die Aufgabe
            else add(job(rolle) ?: if (self) Job.AUFTRITT else Job.SCHAUSPIEL)
        }
        return Work(
            art == "serie", titel, (datum ?: jahr)?.ifBlank { null }, set, names.takeIf { (Job.SCHAUSPIEL in set) },
            genres.mapNotNull { g -> TMDB_GENRES[g]?.let(::genreDe) }.toSet(), null, item(), stimmen,
        )
    }

    /** Figur lesbar: ohne Zusätze, höchstens zwei */
    private fun role(raw: String): String? = raw.replace(Regex("""\s*\((voice|uncredited|archive footage|credit only)[^)]*\)""", RegexOption.IGNORE_CASE), "")
        .split(" / ").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(2).joinToString(" / ").ifEmpty { null }

    /** Bibliothek und Seerr zusammenlegen */
    fun merge(info: PersonInfo?, seerr: SeerrPersonInfo?): List<Work> {
        val roles = seerr?.let { p -> p.werke.ifEmpty { p.rollen } }.orEmpty()
        val mine = info?.works.orEmpty()
        val byTmdb = HashMap<String, PersonWork>(); val byId = HashMap<String, PersonWork>()
        mine.forEach { w -> w.tmdb?.let { byTmdb[(if (w.series) "serie:" else "film:") + it] = w }; byId[w.card.id.replace("-", "")] = w }
        val used = HashSet<String>()
        val out = ArrayList<Work>()
        for (r in roles.distinctBy { it.art + it.tmdb }) {
            val w = byTmdb[r.art + ":" + r.tmdb] ?: r.jf?.let { byId[it.replace("-", "")] }
            if (w == null) { out += r.work(); continue }
            if (!used.add(w.card.id)) continue
            out += r.work().let { x -> x.copy(title = w.card.title, card = w.card, genres = x.genres.ifEmpty { w.genres }, role = x.role ?: w.role) }
        }
        // was nur die Bibliothek kennt
        mine.filter { it.card.id !in used }.distinctBy { it.card.id }.forEach { w ->
            val set = w.jobs.map { job(it) ?: Job.ANDERES }.toSet().ifEmpty { setOf(Job.ANDERES) }
            out += Work(w.series, w.card.title, w.date, set, w.role.takeIf { Job.SCHAUSPIEL in set }, w.genres, w.card, null)
        }
        return out
    }

    fun show(all: List<Work>, f: WorkFilter): List<Work> {
        val l = all.filter { w ->
            (f.series == null || w.series == f.series) && (if (f.job == null) w.jobs.any { it != Job.AUFTRITT } else f.job in w.jobs) &&
                (!f.mine || w.card != null) && (f.genre == null || f.genre in w.genres)
        }
        return when (f.sort) {
            WorkSort.NEU -> l.sortedWith(compareByDescending<Work> { it.order }.thenByDescending { it.votes })
            WorkSort.ALT -> l.sortedWith(compareBy<Work> { it.order }.thenByDescending { it.votes })
            WorkSort.BEKANNT -> l.sortedByDescending { it.votes }
        }
    }

    /** Hauptaufgabe: was TMDB als Fach angibt, sonst das Häufigste */
    fun main(all: List<Work>, department: String?): Job? {
        val said = when (department) {
            "Acting" -> Job.SCHAUSPIEL; "Directing" -> Job.REGIE; "Writing" -> Job.DREHBUCH; "Creator" -> Job.IDEE; "Production" -> Job.PRODUKTION
            "Sound" -> Job.MUSIK; "Camera" -> Job.KAMERA; "Editing" -> Job.SCHNITT; else -> null
        }
        if (said != null && all.any { said in it.jobs }) return said
        return Job.entries.filter { it != Job.AUFTRITT && it != Job.ANDERES }.maxByOrNull { j -> all.count { j in it.jobs } }?.takeIf { j -> all.any { j in it.jobs } }
    }

    /**
     * „Bekannt für“: zuerst, was in der Bibliothek liegt (das Bekannteste vorne), Fehlendes füllt nur auf. Bei wenigen Titeln null –
     * dann stünde darunter dasselbe noch einmal.
     */
    fun known(all: List<Work>, main: Job?, max: Int = 10): List<Work> {
        val l = all.filter { w -> (if (main == null) w.jobs.any { it != Job.AUFTRITT } else main in w.jobs) && (w.card?.imageUrl != null || w.item?.poster != null) }.sortedByDescending { it.votes }
        if (l.size < 6) return emptyList()
        val (mine, other) = l.partition { it.card != null }
        return (mine.take(max) + other).take(max)
    }

    /** Überschrift in der Liste: Jahrzehnt; Angekündigtes für sich */
    fun decade(w: Work): String = w.year?.let { "${it / 10 * 10}er" } ?: if (w.card != null) "Ohne Jahr" else "Angekündigt"

    /** Aufgaben, nach denen sich zu filtern lohnt: ab zwei verschiedenen */
    fun jobs(all: List<Work>): List<Job> = Job.entries.filter { j -> all.any { j in it.jobs } }.takeIf { it.size > 1 }.orEmpty()

    fun genres(all: List<Work>): List<String> = all.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
}
