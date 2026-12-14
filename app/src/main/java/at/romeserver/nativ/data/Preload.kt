package at.romeserver.nativ.data

import at.romeserver.nativ.AppGraph
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Detailseiten vorbereiten, bevor sie erscheinen (wie die bisherige App beim Seitenwechsel): beim Antippen werden die
 * Angaben, Hintergrund, Logo, Poster (bei Folgen das Standbild) und die Farbstimmung geholt; erst dann gleitet die Seite
 * herein – fertig, ohne leeren Zwischenstand und ohne nachspringende Bilder. Dauert es länger (langsame Leitung),
 * wechselt die Seite nach kurzer Zeit trotzdem und füllt sich dort.
 *
 * Gemerkt wird eine Minute (zurück und wieder hinein: sofort da).
 */
class Preload(private val graph: AppGraph) {
    private class Entry(val at: Long, val job: Deferred<Detail?>)

    private val map = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Entry>?) = size > 24
    }

    private fun fresh(e: Entry?) = e != null && System.currentTimeMillis() - e.at < 60_000

    /**
     * Vorbereitung starten (oder die laufende/fertige nehmen). hints: Bilder, deren Adresse die Karte schon kennt
     * (Hintergrund, Logo, Poster) – die laden sofort mit, gleichzeitig mit den Angaben, statt erst danach.
     */
    fun start(id: String, hints: List<String?> = emptyList()): Deferred<Detail?> = synchronized(map) {
        map[id]?.takeIf { fresh(it) && !(it.job.isCompleted && done(it.job) == null) }?.job
            ?: run {
                val early = hints.filterNotNull().distinct().associateWith { image(it) }
                graph.scope.async { prepare(id, early) }.also { map[id] = Entry(System.currentTimeMillis(), it) }
            }
    }

    private fun image(u: String): Deferred<Unit> = graph.scope.async {
        runCatching { coil3.SingletonImageLoader.get(graph.app).execute(coil3.request.ImageRequest.Builder(graph.app).data(u).build()) }
        Unit
    }

    /** schon fertig vorbereitet? (dann zeigt die Seite sich gleich vollständig) */
    fun ready(id: String): Detail? = synchronized(map) { map[id]?.takeIf { fresh(it) && it.job.isCompleted }?.job?.let { done(it) } }

    suspend fun detail(id: String): Detail? = start(id).await()

    /** nach Gesehen/Merkliste/Abspielen: beim nächsten Öffnen frisch holen */
    fun forget(id: String) = synchronized(map) { map.remove(id); Unit }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun done(j: Deferred<Detail?>): Detail? = runCatching { j.getCompleted() }.getOrNull()

    private suspend fun prepare(id: String, early: Map<String, Deferred<Unit>>): Detail? {
        val s = graph.sessions.session.value ?: return null
        val d = runCatching { graph.repo.detail(s, id, graph.lang) }.getOrNull() ?: return null
        // Bilder (vom Server schon passend verkleinert, voll dekodiert → danach sofort aus dem Speicher); was die Karte
        // schon angestoßen hat, wird nicht doppelt geladen. Farbstimmung gleich mit (bei Folgen die der Serie).
        val jobs = listOfNotNull(d.backdropUrl, d.logoUrl, d.posterUrl, d.ep?.still).distinct().map { u -> early[u] ?: image(u) }
        val mood = if (graph.look.look.value.mood != MoodMode.AUS) graph.scope.async {
            runCatching { graph.look.moodOf(d.ep?.seriesId?.ifEmpty { null } ?: d.id, d.backdropUrl, d.posterUrl) }
            Unit
        } else null
        withTimeoutOrNull(1_500) { (jobs + listOfNotNull(mood)).awaitAll() }
        return d
    }
}
