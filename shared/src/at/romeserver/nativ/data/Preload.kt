package at.romeserver.nativ.data

import at.romeserver.nativ.AppGraph
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Detailseiten vorbereiten, bevor sie erscheinen (wie die bisherige App beim Seitenwechsel): beim Antippen werden die
 * Angaben, Hintergrund, Logo, Poster (bei Folgen das Standbild) und die Farbstimmung geholt; erst dann gleitet die Seite
 * herein – fertig, ohne leeren Zwischenstand und ohne nachspringende Bilder. Dauert es länger (langsame Leitung),
 * wechselt die Seite nach kurzer Zeit trotzdem und füllt sich dort.
 *
 * Zusätzlich werden die Karten, die man gerade sieht, leise im Hintergrund vorbereitet (Angaben, Bilder auf die Platte,
 * Farbstimmung) – beim Antippen müssen die Bilder dann nur noch aus dem Speicher geholt werden, die Seite ist fast sofort da.
 *
 * Gemerkt wird zwei Minuten (zurück und wieder hinein: sofort da).
 */
class Preload(private val graph: AppGraph) {
    /** warm: leise vorbereitet (Bilder nur auf der Platte) – vor dem Zeigen noch kurz in den Speicher holen */
    private class Entry(val at: Long, val job: Deferred<Detail?>, val warm: Boolean = false)

    private val map = object : LinkedHashMap<String, Entry>(32, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Entry>?) = size > 48
    }

    // höchstens zwei leise Vorbereitungen gleichzeitig – ein Tippen (start) hat immer Vorrang und wartet nie darauf
    private val quiet = Semaphore(2)

    private fun fresh(e: Entry?) = e != null && System.currentTimeMillis() - e.at < 120_000

    private fun failed(e: Entry) = e.job.isCompleted && done(e.job) == null

    /**
     * Vorbereitung starten (oder die laufende/fertige nehmen). hints: Bilder, deren Adresse die Karte schon kennt
     * (Hintergrund, Logo, Poster) – die laden sofort mit, gleichzeitig mit den Angaben, statt erst danach.
     */
    fun start(id: String, hints: List<String?> = emptyList()): Deferred<Detail?> = synchronized(map) {
        val e = map[id]?.takeIf { fresh(it) && !failed(it) }
        if (e != null && !e.warm) return e.job
        // leise schon fertig → nur noch die Bilder in den Speicher (von der Platte, sehr schnell); noch unterwegs → abbrechen
        // und normal (ohne Warteschlange) holen
        val prior = e?.job?.takeIf { it.isCompleted }?.let { done(it) }
        if (e != null && prior == null) e.job.cancel()
        val early = hints.filterNotNull().distinct().associateWith { image(it, memory = true) }
        // Farbstimmung gleich aus Hintergrund und Poster der Karte (hints: Hintergrund, Logo, Poster) – nicht erst nach den Angaben
        if (hints.size >= 3 && hints[0] != null) graph.look.prime(id, hints[0], hints[2])
        graph.scope.async { prepare(id, early, memory = true, prior = prior) }.also { map[id] = Entry(System.currentTimeMillis(), it) }
    }

    /** leise im Hintergrund vorbereiten (sichtbare Karten); schon vorhanden → nichts */
    fun warm(id: String, hints: List<String?> = emptyList()) = synchronized(map) {
        if (map[id]?.let { fresh(it) && !failed(it) } == true) return@synchronized
        if (graph.sessions.session.value == null) return@synchronized
        val job = graph.scope.async {
            quiet.withPermit {
                val early = hints.filterNotNull().distinct().associateWith { image(it, memory = false) }
                prepare(id, early, memory = false, prior = null)
            }
        }
        map[id] = Entry(System.currentTimeMillis(), job, warm = true)
    }

    /** memory=false: nur laden und auf der Platte ablegen (klein dekodiert), ohne den Bildspeicher zu verdrängen */
    private fun image(u: String, memory: Boolean): Deferred<Unit> = graph.scope.async {
        runCatching {
            val b = coil3.request.ImageRequest.Builder(graph.platform.coil).data(u)
            if (!memory) b.memoryCachePolicy(coil3.request.CachePolicy.DISABLED).size(64, 64)
            coil3.SingletonImageLoader.get(graph.platform.coil).execute(b.build())
        }
        Unit
    }

    /** schon fertig vorbereitet? (dann zeigt die Seite sich gleich vollständig) */
    fun ready(id: String): Detail? = synchronized(map) { map[id]?.takeIf { fresh(it) && !it.warm && it.job.isCompleted }?.job?.let { done(it) } }

    suspend fun detail(id: String): Detail? = start(id).await()

    /** nach Gesehen/Merkliste/Abspielen: beim nächsten Öffnen frisch holen */
    fun forget(id: String) = synchronized(map) { map.remove(id); Unit }

    /** nach dem Abspielen: Fortschritt/Gesehen überall veraltet */
    fun clear() = synchronized(map) { map.clear() }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun done(j: Deferred<Detail?>): Detail? = runCatching { j.getCompleted() }.getOrNull()

    private suspend fun prepare(id: String, early: Map<String, Deferred<Unit>>, memory: Boolean, prior: Detail?): Detail? {
        val s = graph.sessions.session.value ?: return null
        val d = prior ?: runCatching { graph.repo.detail(s, id, graph.lang) }.getOrNull() ?: return null
        // Bilder (vom Server schon passend verkleinert, voll dekodiert → danach sofort aus dem Speicher); was die Karte
        // schon angestoßen hat, wird nicht doppelt geladen. Farbstimmung gleich mit (bei Folgen die der Serie).
        val jobs = listOfNotNull(d.backdropUrl, d.logoUrl, d.posterUrl, d.ep?.still).distinct().map { u -> early[u] ?: image(u, memory) }
        val mood = if (graph.look.look.value.mood != MoodMode.AUS) graph.scope.async {
            runCatching { graph.look.moodOf(d.ep?.seriesId?.ifEmpty { null } ?: d.id, d.backdropUrl, d.posterUrl) }
            Unit
        } else null
        withTimeoutOrNull(if (memory) 1_500 else 8_000) { (jobs + listOfNotNull(mood)).awaitAll() }
        return d
    }
}
