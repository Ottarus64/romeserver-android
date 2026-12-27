package at.romeserver.nativ.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.CalEntry
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.RsDownloads
import at.romeserver.nativ.data.RsRequest
import at.romeserver.nativ.data.RsRequests
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.feature.requests.PosterMark
import at.romeserver.nativ.feature.requests.RequestsViewModel
import at.romeserver.nativ.feature.requests.Shelf
import at.romeserver.nativ.feature.requests.WayItem
import at.romeserver.nativ.feature.requests.WayPart
import at.romeserver.nativ.feature.requests.seasonsText
import at.romeserver.nativ.feature.requests.seesDownloads
import at.romeserver.nativ.feature.requests.way
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

/*
 * Zwei Reihen, zwei Fragen: „Bald da“ – was lädt gerade? (nur für Leute, die Downloads sehen dürfen). „Demnächst“ – was gibt es noch
 * gar nicht? (eigene Anfragen vor dem Erscheinen und neue Folgen von Serien aus der Bibliothek, für alle).
 */

/** ein Titel, der erst erscheint; [tag] = Tag seit 1970, fehlt bei Angefragtem ohne Termin */
@Immutable @Serializable
data class Coming(
    val key: String, val title: String, val sub: String, val poster: String? = null, val tag: Long? = null,
    /** Folge: Serie in Jellyfin; Anfrage: TMDB */
    val seriesId: String? = null, val art: String = "serie", val tmdb: Int? = null, val hinter: String? = null, val status: String = "",
)

/** so weit voraus zeigt die Startseite neue Folgen – alles Weitere steht im Kalender */
private const val AHEAD_DAYS = 45L

/** Anfragen vor dem Erscheinen (nur eigene) und je Serie die nächste Folge, nach Datum; ohne Termin zuletzt */
internal fun comingOf(requests: List<RsRequest>, all: Boolean, episodes: List<CalEntry>, today: LocalDate): List<Coming> {
    val rq = requests.filter { (it.eigen || !all) && it.status == "demnaechst" }.distinctBy { it.art + (it.tmdb ?: "x${it.id}") }.mapNotNull { r ->
        val d = r.erscheint?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        // Termin vorbei, aber noch nicht gefunden: das ist nicht mehr „demnächst“
        if (d != null && d.isBefore(today)) return@mapNotNull null
        Coming("r${r.art}${r.tmdb ?: r.id}", r.titel, r.staffeln?.takeIf { it.isNotEmpty() }?.let(::seasonsText) ?: if (r.art == "serie") "Neue Serie" else "Film", r.poster, d?.toEpochDay(),
            art = r.art, tmdb = r.tmdb, hinter = r.hinter, status = r.status)
    }
    val ep = episodes.filter { it.kind == Kind.EPISODE && it.seriesId != null && !it.date.isBefore(today) && !it.date.isAfter(today.plusDays(AHEAD_DAYS)) }
        .groupBy { it.seriesId }.values.map { l ->
            val first = l.minWith(compareBy({ it.date }, { it.sub }))
            // eine ganze Staffel am selben Tag ist ein Ereignis, nicht zehn
            val same = l.count { it.date == first.date }
            Coming("e${first.seriesId}", first.title, first.sub.substringBefore(" · ").ifBlank { "Neue Folge" } + if (same > 1) " und ${same - 1} weitere" else "", first.poster ?: first.imageUrl, first.date.toEpochDay(), seriesId = first.seriesId)
        }
    // neue Staffel angefragt und die Folge steht schon mit Termin da: ein Eintrag genügt
    val known = ep.mapNotNull { it.seriesId?.replace("-", "") }.toSet()
    val double = requests.filter { it.jfId?.replace("-", "") in known }.map { "r${it.art}${it.tmdb ?: it.id}" }.toSet()
    return (rq.filter { it.key !in double } + ep).sortedWith(compareBy({ it.tag ?: Long.MAX_VALUE }, { it.title })).take(24)
}

private val DAY = DateTimeFormatter.ofPattern("EEE, d. MMM", Locale.GERMAN)

/** „Heute“, „Morgen“, „Fr., 3. Jan.“ */
internal fun comingDay(tag: Long?, today: LocalDate): String = when (tag) {
    null -> "Bald"
    today.toEpochDay() -> "Heute"
    today.toEpochDay() + 1 -> "Morgen"
    else -> LocalDate.ofEpochDay(tag).format(DAY)
}

@Immutable data class HomeSoon(val loading: List<WayItem> = emptyList(), val coming: List<Coming> = emptyList())

private const val COMING_KEY = "rs-demnaechst"
@Serializable private data class ComingSaved(val user: String, val t: Long, val l: List<Coming>)

private fun saved(graph: AppGraph): ComingSaved? = runCatching { graph.prefs.getString(COMING_KEY, null)?.let { graph.rs.json.decodeFromString(ComingSaved.serializer(), it) } }
    .getOrNull()?.takeIf { it.user == graph.sessions.session.value?.userId }

private fun loadingOf(d: RsDownloads?): List<WayItem> = way(emptyList(), emptyList(), d, manage = false, steer = false).filter { it.part == WayPart.LOAD }.take(20)

/** hält beide Reihen aktuell, solange die Startseite zu sehen ist; [onArrived]: ein Download ist fertig, die Bibliothek hat Neues */
@Composable
fun rememberHomeSoon(graph: AppGraph, onArrived: () -> Unit): HomeSoon {
    val me by graph.rs.me.collectAsStateWithLifecycle()
    val allowed = me.seesDownloads()
    // der letzte Stand der Downloads zählt nur frisch – sonst stünde nach dem Start kurz da, was längst fertig ist
    var loading by remember { mutableStateOf(loadingOf(graph.rs.peek<RsDownloads>("/downloads")?.takeIf { it.second < 10 * 60_000L }?.first)) }
    val old = remember { saved(graph) }
    var coming by remember { mutableStateOf(old?.l.orEmpty().filter { it.tag == null || it.tag >= LocalDate.now().toEpochDay() }) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, allowed) {
        if (!allowed) { if (me != null) loading = emptyList(); return@LaunchedEffect }
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val r = runCatching { graph.rs.get<RsDownloads>("/downloads") }.onSuccess {
                    val n = loadingOf(it)
                    val gone = loading.any { o -> n.none { x -> x.key == o.key } }
                    loading = n
                    if (gone) onArrived()
                }
                // Vermittler gerade nicht da (Server startet, Netz wechselt): bald noch einmal statt erst in einer Minute
                delay(if (loading.isEmpty() && r.isSuccess) 60_000L else 15_000L)
            }
        }
    }
    LaunchedEffect(owner) {
        var last = 0L
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (System.currentTimeMillis() - last > 20 * 60_000L) {
                    comingNow(graph)?.let { coming = it; last = System.currentTimeMillis() }
                }
                delay(60_000L)
            }
        }
    }
    return HomeSoon(if (allowed) loading else emptyList(), coming)
}

/** null = gerade nicht zu erfahren (dann bleibt stehen, was da ist) */
private suspend fun comingNow(graph: AppGraph): List<Coming>? = coroutineScope {
    val s = graph.sessions.session.value ?: return@coroutineScope null
    val eps = async { runCatching { graph.repo.upcoming(s) }.getOrNull() }
    val rq = async {
        if (graph.rs.me.value?.dienste?.seerr == false) return@async RsRequests()
        runCatching {
            // Verwalter bekommen alle Anfragen, 20 je Seite: weiterblättern, damit die eigenen nicht dahinter verschwinden
            val a = graph.rs.get<RsRequests>("/anfragen?filter=demnaechst&seite=1")
            if (!a.alle) a else a.copy(eintraege = a.eintraege + (2..a.seiten.coerceAtMost(5)).flatMap { p -> graph.rs.get<RsRequests>("/anfragen?filter=demnaechst&seite=$p").eintraege })
        }.getOrNull()
    }
    val e = eps.await(); val r = rq.await()
    if (e == null && r == null) return@coroutineScope null
    val n = comingOf(r?.eintraege.orEmpty(), r?.alle == true, e.orEmpty(), LocalDate.now())
    // fehlt eine der beiden Quellen, ihren letzten Stand behalten
    val before = saved(graph)?.l.orEmpty()
    val l = (n + before.filter { o -> (e == null && o.seriesId != null || r == null && o.seriesId == null) }).distinctBy { it.key }.sortedBy { it.tag ?: Long.MAX_VALUE }
    if (graph.sessions.session.value?.userId != s.userId) return@coroutineScope null
    graph.prefs.edit().putString(COMING_KEY, graph.rs.json.encodeToString(ComingSaved.serializer(), ComingSaved(s.userId, System.currentTimeMillis(), l))).apply()
    l
}

/** auf dem Poster ist wenig Platz: ein, zwei Wörter statt des ganzen Satzes; lädt es ganz normal, genügt der Balken */
internal fun loadMark(w: WayItem): String? = when {
    w.text.startsWith("Pausiert") -> "Pausiert"
    w.text.startsWith("Es klemmt") -> "Hängt gerade"
    (w.progress ?: 0f) >= 1f -> "Gleich da"
    w.text.contains('%') -> null
    else -> "Wartet"
}

@Composable
internal fun LoadingShelf(l: List<WayItem>, onOpen: (WayItem) -> Unit) = Shelf("Bald da", l, key = { it.key }, caption = "wird geladen") { w ->
    PosterMark(w.title, w.sub, w.poster, 142.dp * Rs.layout.cards, status = "laedt", mark = loadMark(w), progress = w.progress?.takeIf { it < 1f }) { onOpen(w) }
}

@Composable
internal fun ComingShelf(l: List<Coming>, today: LocalDate, onAll: () -> Unit, onOpen: (Coming) -> Unit) = Shelf("Demnächst", l, key = { it.key }, onAll = onAll) { x ->
    PosterMark(x.title, x.sub, x.poster, 142.dp * Rs.layout.cards, status = "demnaechst", mark = comingDay(x.tag, today)) { onOpen(x) }
}
