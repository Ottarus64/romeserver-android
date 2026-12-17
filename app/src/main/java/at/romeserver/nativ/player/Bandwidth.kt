package at.romeserver.nativ.player

import android.os.SystemClock
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.Connection
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Qualität „Automatisch“ unterwegs: misst, wie viel über Tailscale wirklich durchgeht (Jellyfins Messpunkt
 * /Playback/BitrateTest, wie es auch Jellyfin selbst macht), und begrenzt die Datenrate auf drei Viertel davon. Ohne das
 * spielt der Server eine 40-Mbit-Datei direkt – über eine 15-Mbit-Leitung stockt das ständig; mit der Grenze rechnet er
 * passend um und es läuft flüssig. Zu Hause gibt es keine Grenze.
 *
 * Gemessen wird gleich nach dem Wechsel auf Tailscale im Hintergrund (dann steht der Wert beim Abspielen schon bereit)
 * und gilt 10 Minuten.
 */
class Bandwidth(private val graph: AppGraph) {
    private data class Result(val base: String, val at: Long, val bps: Long)

    @Volatile private var last: Result? = null
    private val lock = Mutex()

    init {
        graph.scope.launch {
            graph.conn.state.collectLatest { s ->
                if (s is Connection.State.Online && s.kind == Connection.Kind.TAILSCALE && fresh(s.base) == null) {
                    delay(1_500)
                    measure(s.base)
                }
            }
        }
    }

    /** stockt es trotzdem: Leitung als knapper annehmen (je Aufruf gut die Hälfte) */
    fun lower() {
        val r = last ?: return
        last = r.copy(bps = (r.bps * 11 / 20).coerceAtLeast(2_000_000L))
    }

    private fun fresh(base: String): Long? = last?.takeIf { it.base == base && SystemClock.elapsedRealtime() - it.at < 10 * 60_000L }?.bps

    /** zuletzt gemessene Leitung in bit/s (nur unterwegs) */
    fun measured(): Long? = (graph.conn.state.value as? Connection.State.Online)?.takeIf { it.kind == Connection.Kind.TAILSCALE }?.let { fresh(it.base) }

    /**
     * Grenze für „Automatisch“: zu Hause null (keine), unterwegs ¾ der gemessenen Leitung (mind. 1,5 Mbit/s; über 100 Mbit/s keine).
     * Fehlt der Wert noch, wird kurz gemessen (höchstens 2,5 s).
     */
    suspend fun autoCap(): Int? {
        val s = graph.conn.state.value as? Connection.State.Online ?: return null
        if (s.kind != Connection.Kind.TAILSCALE) return null
        // Messung klappt nicht (Server antwortet zu langsam …): lieber vorsichtig 8 Mbit/s als ungebremst das Original
        val bps = fresh(s.base) ?: withTimeoutOrNull(2_500) { measure(s.base) } ?: return 8_000_000
        if (bps > 100_000_000L) return null
        return (bps * 3 / 4).coerceIn(1_500_000L, Int.MAX_VALUE.toLong()).toInt()
    }

    private suspend fun measure(base: String): Long? = lock.withLock {
        fresh(base)?.let { return@withLock it }
        val session = graph.sessions.session.value ?: return@withLock null
        // erst klein (0,5 MB); ist die Leitung schnell, noch einmal größer – kurze Messungen unterschätzen schnelle Leitungen
        var bps = graph.repo.bitrateTest(session, 500_000) ?: return@withLock null
        if (bps > 8_000_000L) graph.repo.bitrateTest(session, 2_500_000)?.let { bps = it }
        last = Result(base, SystemClock.elapsedRealtime(), bps)
        bps
    }
}
