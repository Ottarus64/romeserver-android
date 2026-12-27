package at.romeserver.nativ.data

import at.romeserver.nativ.AppGraph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** „Was gefällt dir?“ – gehört zum Konto: einmal ausgewählt, gilt es am Handy und am Rechner. Die jüngere Auswahl zählt. */
class TasteStore(private val graph: AppGraph) {
    @Serializable internal data class Saved(val user: String = "", val items: List<TasteItem> = emptyList(), /** 0 = von vor dem Abgleich */ val t: Long = 0)

    private var saved = read()
    private val _list = MutableStateFlow(saved.items)
    val list: StateFlow<List<TasteItem>> = _list

    private fun read(): Saved {
        val u = graph.sessions.session.value?.userId.orEmpty()
        return runCatching { graph.prefs.getString(KEY, null)?.let { graph.rs.json.decodeFromString(Saved.serializer(), it) } }.getOrNull()?.takeIf { it.user == u } ?: Saved(u)
    }

    @Synchronized private fun keep(n: Saved) {
        saved = n; _list.value = n.items
        graph.prefs.edit().putString(KEY, graph.rs.json.encodeToString(Saved.serializer(), n)).apply()
    }

    fun save(items: List<TasteItem>) {
        val s = graph.sessions.session.value ?: return
        val n = Saved(s.userId, items, System.currentTimeMillis())
        keep(n)
        graph.scope.launch { send(s, n) }
    }

    private suspend fun send(s: Session, n: Saved) = runCatching { graph.accountStore.write(s, ACC, graph.rs.json.encodeToString(Saved.serializer(), n)) }

    /** anderer Benutzer: nichts von vorher zeigen */
    @Synchronized fun reset() { saved = read(); _list.value = saved.items }

    /** aus dem Konto holen; false = nicht erreichbar, es ist also offen, ob es schon eine Auswahl gibt */
    suspend fun pull(): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val s = graph.sessions.session.value ?: return@withContext false
        runCatching {
            val far = graph.accountStore.read(s, ACC)?.let { raw -> runCatching { graph.rs.json.decodeFromString(Saved.serializer(), raw) }.getOrNull() }
            if (graph.sessions.session.value?.userId != s.userId) return@withContext false
            val here = saved
            val n = merge(here, far)
            if (n != here) keep(n)
            if (n.items.isNotEmpty() && n != far) send(s, n)
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; at.romeserver.nativ.platform.Timber.w("Geschmack aus dem Konto: %s", it.toString()) }.isSuccess
    }

    companion object {
        private const val KEY = "rs-geschmack"
        private const val ACC = "geschmack"
        /** so viele Titel braucht es, damit die Empfehlungen etwas taugen */
        const val MIN = 3

        internal fun merge(here: Saved, far: Saved?): Saved = when {
            far == null -> here
            // Auswahl von vor dem Abgleich: nicht gegen die des anderen Geräts ausspielen, beide gelten
            here.t == 0L && here.items.isNotEmpty() -> far.copy(user = here.user, items = (far.items + here.items).distinctBy { it.art + it.tmdb })
            far.t > here.t -> far.copy(user = here.user)
            else -> here
        }
    }
}
