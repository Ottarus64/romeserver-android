package at.romeserver.nativ.note

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import at.romeserver.nativ.RomeserverApp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** „Genehmigen“ direkt aus der Benachrichtigung */
class NoteReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val id = i.getIntExtra("id", 0)
        if (i.action != "genehmigen" || id <= 0) return
        val app = ctx.applicationContext as RomeserverApp
        val done = goAsync()
        app.graph.scope.launch {
            // Android lässt einem Empfänger rund zehn Sekunden
            val ok = withTimeoutOrNull(8_500) {
                val g = app.graph
                if (g.sessions.session.value?.userId != i.getStringExtra("u")) return@withTimeoutOrNull false
                runCatching { g.rs.raw("POST", "/anfragen/$id/genehmigen") }.recoverCatching { g.conn.checkNow(); g.rs.raw("POST", "/anfragen/$id/genehmigen") }.isSuccess.also { if (it) g.rs.dirty() }
            } == true
            Notes.answered(app, id, i.getStringExtra("titel").orEmpty(), ok)
            done.finish()
        }
    }
}
