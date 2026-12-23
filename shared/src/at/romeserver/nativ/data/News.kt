package at.romeserver.nativ.data

import androidx.compose.runtime.Immutable
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.feature.requests.dateDe
import at.romeserver.nativ.feature.requests.seasonsText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/*
 * Was eine Benachrichtigung wert ist – bewusst nur drei Dinge:
 *  1. etwas selbst Angefragtes ist da
 *  2. neue Folge einer Serie, bei der man auf dem neuesten Stand war (wer noch drei Staffeln vor sich hat, braucht keine)
 *  3. für Verwalter: jemand hat etwas angefragt, das auf Freigabe wartet
 * Hier steht nur, WAS neu ist; anzeigen tut es die Plattform (Android: note/Notes.kt). Beim ersten Mal gilt alles als bekannt.
 */

enum class NewsKind { DA, FOLGE, ANTRAG }

/** open/play: Ziel beim Antippen bzw. Abspielen (siehe [Links]) */
data class News(
    val key: String, val kind: NewsKind, val title: String, val text: String?, val image: String? = null, val wide: String? = null,
    val open: String, val play: String? = null, val requestId: Int? = null,
)

/** Folge aus „Als Nächstes“ mit dem, was für eine Meldung nötig ist */
data class NextEpisode(
    val id: String, val seriesId: String, val series: String, val season: Int?, val number: Int?, val title: String?, val added: Long, val still: String?, val wide: String?,
)

@Serializable data class NewsState(
    /** eigene Anfragen: Nummer → zuletzt gesehener Stand („da“ = gemeldet oder in der App gesehen); null = noch nie gelesen */
    val eigen: Map<Int, String>? = null,
    /** wartende Anfragen anderer, die schon gemeldet sind */
    val wartet: Set<Int>? = null,
    /** Serien, bei denen zuletzt eine Folge offen war */
    val serien: Set<String>? = null,
    val t: Long = 0,
)

@Immutable data class NewsPrefs(val da: Boolean = true, val folge: Boolean = true, val antrag: Boolean = true) { val any get() = da || folge || antrag }

object NewsRules {
    private const val DAY = 86_400_000L
    private val OPEN = setOf("wartet", "genehmigt", "demnaechst", "laedt", "fehler")

    /**
     * Welche eigenen Anfragen sind angekommen? „teilweise“ zählt nur, wenn vorher gar nichts da war: Fragt man Staffel 3 an und
     * Staffel 1 liegt schon in der Bibliothek, meldet Seerr sofort „teilweise“ – das wäre keine Neuigkeit.
     */
    fun arrived(old: NewsState, own: List<RsRequest>): List<RsRequest> {
        val known = old.eigen ?: return emptyList()
        val max = known.keys.maxOrNull() ?: 0
        return own.filter { r ->
            val was = known[r.id]
            when (r.status) {
                "verfuegbar" -> if (was == null) r.id > max else was != "verfuegbar" && was != "da"
                "teilweise" -> was in OPEN
                else -> false
            }
        }
    }

    fun remember(old: NewsState, own: List<RsRequest>, told: List<RsRequest>): Map<Int, String> {
        val now = own.associate { r -> r.id to if (old.eigen?.get(r.id) == "da" || told.any { it.id == r.id }) "da" else r.status }
        return (old.eigen.orEmpty() + now).entries.sortedByDescending { it.key }.take(300).associate { it.key to it.value }
    }

    /** neu ist eine Folge, wenn die Serie vorher „fertig geschaut“ war und die Folge erst kürzlich dazukam */
    fun fresh(old: NewsState, next: List<NextEpisode>): List<NextEpisode> {
        val open = old.serien ?: return emptyList()
        return next.filter { it.seriesId !in open && it.added > old.t - 3 * DAY }
    }

    /** gerade selbst weitergeschaut? Dann ist die Folge „als Nächstes“ dran, aber nicht neu dazugekommen */
    fun watchedInto(e: NextEpisode, lastPlayed: Long?, since: Long): Boolean = lastPlayed != null && lastPlayed > since && lastPlayed >= e.added

    /** nachts bleibt es still; gemeldet wird dann am Morgen */
    fun quiet(hour: Int): Boolean = hour >= 23 || hour < 8
}

/** Ziele für Antippen (Benachrichtigung, Widget): „film/<id>“, „folge/<id>“, „play/<id>“, „anfragen“, „seerr/film/<tmdb>“ */
object Links {
    fun route(path: String): at.romeserver.nativ.ui.Route? {
        val p = path.trim('/').split('/')
        val id = p.getOrNull(1)?.takeIf { it.matches(Regex("[0-9a-fA-F-]{1,40}")) || p[0] == "seerr" }
        return when (p[0]) {
            "film" -> id?.let { at.romeserver.nativ.ui.Route.Detail(it) }
            "folge" -> id?.let { at.romeserver.nativ.ui.Route.Episode(it) }
            "play" -> id?.let { at.romeserver.nativ.ui.Route.Player(it) }
            "anfragen" -> at.romeserver.nativ.ui.Route.MyRequests
            "seerr" -> p.getOrNull(2)?.toIntOrNull()?.let { at.romeserver.nativ.ui.Route.Seerr(if (id == "serie") "serie" else "film", it) }
            else -> null
        }
    }
}

class NewsRepo(private val graph: AppGraph) {
    private val _on = MutableStateFlow(NewsPrefs(graph.prefs.getBoolean("p-n-da", true), graph.prefs.getBoolean("p-n-folge", true), graph.prefs.getBoolean("p-n-antrag", true)))
    val on: StateFlow<NewsPrefs> = _on

    fun set(p: NewsPrefs) {
        _on.value = p
        graph.prefs.edit().putBoolean("p-n-da", p.da).putBoolean("p-n-folge", p.folge).putBoolean("p-n-antrag", p.antrag).apply()
        graph.platform.notesChanged()
    }

    private fun key(s: Session) = "news@${s.server}|${s.userId}"
    private fun read(s: Session): NewsState = graph.prefs.getString(key(s), null)?.let { runCatching { graph.rs.json.decodeFromString(NewsState.serializer(), it) }.getOrNull() } ?: NewsState()
    private fun write(s: Session, n: NewsState) = graph.prefs.edit().putString(key(s), graph.rs.json.encodeToString(NewsState.serializer(), n)).apply()

    /** in der App schon gesehen („Neu da“) – dann nicht noch einmal melden */
    fun seen(ids: Collection<Int>) = synchronized(this) {
        val s = graph.sessions.session.value ?: return@synchronized
        val st = read(s)
        val e = st.eigen ?: return@synchronized
        if (ids.any { e[it] != "da" }) write(s, st.copy(eigen = e + ids.associateWith { "da" }))
    }

    /** neue Meldungen und die Nummern der Anfragen, die noch warten (die übrigen verschwinden von selbst); null = Server nicht erreicht */
    suspend fun check(): Pair<List<News>, Set<Int>?>? {
        val s = graph.sessions.session.value ?: return null
        val old = read(s)
        val p = _on.value
        val out = ArrayList<News>()
        var next = old

        // Folgen direkt von Jellyfin – das geht auch ohne den Vermittler
        val eps = runCatching { graph.repo.nextEpisodes(s) }.getOrNull()
        if (eps != null) {
            val hid = graph.hide.state.value.nextup.keys
            for (e in NewsRules.fresh(old, eps)) {
                if (!p.folge || e.id in hid) continue
                val last = runCatching { graph.repo.lastPlayed(s, e.seriesId) }.getOrNull()
                if (NewsRules.watchedInto(e, last, old.t)) continue
                out += episode(e)
            }
            next = next.copy(serien = eps.map { it.seriesId }.toSet())
        }

        val first = runCatching { graph.rs.get<RsRequests>("/anfragen?filter=alle&seite=1") }.getOrNull()
        var waiting: Set<Int>? = null
        if (first != null && first.verknuepft) {
            // Verwalter sehen die Anfragen aller; die eigenen stehen dann auch weiter hinten
            val more = if (first.alle && first.seiten > 1) (2..minOf(3, first.seiten)).flatMap { n -> runCatching { graph.rs.get<RsRequests>("/anfragen?filter=alle&seite=$n") }.getOrNull()?.eintraege.orEmpty() } else emptyList()
            val own = (first.eintraege + more).filter { it.eigen }
            val told = NewsRules.arrived(old, own)
            val ack = graph.prefs.getStringSet("anf-da", emptySet()).orEmpty()
            if (p.da) told.filter { it.id.toString() !in ack }.forEach { out += arrived(it) }
            next = next.copy(eigen = NewsRules.remember(old, own, told))
        }
        if (first?.entscheiden == true) runCatching { graph.rs.get<RsRequests>("/anfragen?filter=wartet&seite=1") }.getOrNull()?.let { w ->
            val ids = w.eintraege.map { it.id }.toSet()
            waiting = ids
            if (p.antrag && old.wartet != null) w.eintraege.filter { !it.eigen && it.id !in old.wartet }.forEach { out += wish(it) }
            next = next.copy(wartet = ids)
        }
        if (eps == null && first == null) return null
        // Zeitpunkt nur weiterstellen, wenn die Folgen wirklich gelesen wurden – sonst ginge eine verloren
        synchronized(this) { write(s, next.copy(t = if (eps != null || old.t == 0L) System.currentTimeMillis() else old.t)) }
        return out to waiting
    }

    companion object {
        fun episode(e: NextEpisode) = News(
            key = "folge-${e.seriesId}", kind = NewsKind.FOLGE, title = e.series,
            text = listOfNotNull(if (e.season != null && e.number != null) "S${e.season}:E${e.number}" else null, e.title?.takeIf { it.isNotBlank() && !it.matches(Regex("(?i)(folge|episode) \\d+")) })
                .joinToString(" · ").ifEmpty { null },
            image = e.still, wide = e.wide, open = "folge/${e.id}", play = "play/${e.id}",
        )

        fun arrived(r: RsRequest): News {
            val was = r.staffeln?.takeIf { r.art == "serie" && it.isNotEmpty() }?.let { seasonsText(it) }
            return News(
                key = "da-${r.id}", kind = NewsKind.DA, title = "${r.titel} ist da",
                text = when {
                    r.status == "teilweise" -> "Die ersten Folgen kannst du schon schauen"
                    else -> listOfNotNull(was, r.wann?.let { "Angefragt am ${dateDe(it)}" }).joinToString(" · ").ifEmpty { null }
                },
                image = r.poster, wide = r.hinter,
                open = r.jfId?.let { "film/$it" } ?: r.tmdb?.let { "seerr/${r.art}/$it" } ?: "anfragen",
            )
        }

        fun wish(r: RsRequest) = News(
            key = "antrag-${r.id}", kind = NewsKind.ANTRAG, title = "${r.von.name.ifBlank { "Jemand" }} möchte ${r.titel}",
            text = listOfNotNull(if (r.art == "serie") r.staffeln?.takeIf { it.isNotEmpty() }?.let { seasonsText(it) } ?: "Serie" else "Film", r.jahr).joinToString(" · "),
            image = r.poster, wide = r.hinter, open = r.tmdb?.let { "seerr/${r.art}/$it" } ?: "anfragen", requestId = r.id,
        )
    }
}
