package at.romeserver.nativ.note

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.RomeserverApp
import at.romeserver.nativ.data.NewsRules
import at.romeserver.nativ.widget.Widget
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sieht regelmäßig nach, was neu ist, und frischt das Widget auf. Ohne Umweg über Google: Der Server steht daheim und kann
 * dem Handy nichts zuschicken, also fragt die App. Android bündelt solche Aufgaben und verschiebt sie, wenn das Handy ruht.
 */
class CheckJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(p: JobParameters): Boolean {
        val graph = (application as RomeserverApp).graph
        work = graph.scope.launch {
            withTimeoutOrNull(90_000) {
                if (graph.sessions.session.value != null) {
                    graph.conn.checkNow()
                    // App gerade offen: nichts melden, was man ohnehin vor sich hat (beim nächsten Mal wieder)
                    val quiet = MainVisible.on || NewsRules.quiet(java.time.LocalTime.now().hour)
                    if (!quiet && graph.news.on.value.any && Notes.allowed(this@CheckJob)) runCatching { Notes.check(this@CheckJob, graph) }.onFailure { timber.log.Timber.w(it, "Nachsehen") }
                    runCatching { Widget.refresh(this@CheckJob, graph) }
                }
            }
            jobFinished(p, false)
        }
        return true
    }

    override fun onStopJob(p: JobParameters): Boolean { work?.cancel(); return false }

    companion object {
        private const val ID = 4101
        private const val EVERY = 30 * 60_000L

        /** ein- oder ausschalten, je nachdem, ob es etwas zu tun gibt */
        fun plan(ctx: Context, graph: AppGraph) {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            val need = graph.sessions.session.value != null && ((graph.news.on.value.any && Notes.allowed(ctx)) || Widget.placed(ctx))
            if (!need) { js.cancel(ID); return }
            // läuft schon: nicht neu ansetzen, sonst begänne die halbe Stunde bei jedem Öffnen von vorn
            if (js.getPendingJob(ID)?.intervalMillis == EVERY) return
            runCatching {
                js.schedule(JobInfo.Builder(ID, ComponentName(ctx, CheckJob::class.java)).setPeriodic(EVERY).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
            }.onFailure { timber.log.Timber.w(it, "Nachsehen planen") }
        }
    }
}

/** ist die App gerade zu sehen? (setzt MainActivity) */
object MainVisible { @Volatile var on = false }
