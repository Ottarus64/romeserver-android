package at.romeserver.nativ.data

import at.romeserver.nativ.AppGraph
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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

    /** Vorbereitung starten (oder die laufende/fertige nehmen) */
    fun start(id: String): Deferred<Detail?> = synchronized(map) {
        map[id]?.takeIf { fresh(it) && !(it.job.isCompleted && done(it.job) == null) }?.job
            ?: graph.scope.async { prepare(id) }.also { map[id] = Entry(System.currentTimeMillis(), it) }
    }

    /** schon fertig vorbereitet? (dann zeigt die Seite sich gleich vollständig) */
    fun ready(id: String): Detail? = synchronized(map) { map[id]?.takeIf { fresh(it) && it.job.isCompleted }?.job?.let { done(it) } }

    suspend fun detail(id: String): Detail? = start(id).await()

    /** nach Gesehen/Merkliste/Abspielen: beim nächsten Öffnen frisch holen */
    fun forget(id: String) = synchronized(map) { map.remove(id); Unit }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun done(j: Deferred<Detail?>): Detail? = runCatching { j.getCompleted() }.getOrNull()

    private suspend fun prepare(id: String): Detail? {
        val s = graph.sessions.session.value ?: return null
        val d = runCatching { graph.repo.detail(s, id, graph.lang) }.getOrNull() ?: return null
        val loader = coil3.SingletonImageLoader.get(graph.app)
        // Bilder in voller (vom Server schon passend verkleinerter) Größe: liegen danach im Speicher und erscheinen sofort
        val images = listOfNotNull(d.backdropUrl, d.logoUrl, d.posterUrl, d.ep?.still).distinct()
        withTimeoutOrNull(1_600) {
            coroutineScope {
                images.forEach { u -> launch { runCatching { loader.execute(coil3.request.ImageRequest.Builder(graph.app).data(u).build()) } } }
                // Farbstimmung gleich mit (bei Folgen die der Serie) – die Seite erscheint schon in ihren Farben
                if (graph.look.look.value.mood != MoodMode.AUS) launch {
                    runCatching { graph.look.moodOf(d.ep?.seriesId?.ifEmpty { null } ?: d.id, d.backdropUrl, d.posterUrl) }
                }
            }
        }
        return d
    }
}
