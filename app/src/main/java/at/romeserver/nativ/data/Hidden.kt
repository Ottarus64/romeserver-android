package at.romeserver.nativ.data

import at.romeserver.nativ.AppGraph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jellyfin.sdk.api.client.extensions.displayPreferencesApi
import java.util.UUID

/*
 * „Aus Weiter ansehen / Als Nächstes entfernen“ (wie in der bisherigen App): Nichts wird gelöscht und keine Wiedergabestelle
 * zurückgesetzt – der Eintrag ist nur auf der Startseite ausgeblendet. Gemerkt im Konto (Jellyfin-Anzeigeeinstellungen
 * „romeserver“, Feld „hide“ – dieselbe Stelle wie die bisherige App, also auf allen Geräten gleich). Schaut man einen Titel
 * aus „Weiter ansehen“ weiter (Stelle um mehr als 30 s verschoben), ist er von selbst wieder da.
 */

@Serializable data class HiddenEntry(val t: Long = 0, val pk: Long? = null)
@Serializable data class HiddenSet(val resume: Map<String, HiddenEntry> = emptyMap(), val nextup: Map<String, HiddenEntry> = emptyMap())

class HideStore(private val graph: AppGraph) {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<HiddenSet> = _state

    private fun read(): HiddenSet = runCatching {
        graph.prefs.getString("rs-hx-hide", null)?.let { graph.rs.json.decodeFromString(HiddenSet.serializer(), it) }
    }.getOrNull() ?: HiddenSet()

    /** ausgeblendet? (Weiter ansehen: nur, solange nicht weitergeschaut wurde) */
    fun hidden(set: HiddenSet, key: String, card: MediaCard): Boolean {
        val e = (if (key == "resume") set.resume else if (key == "nextup") set.nextup else return false)[card.id] ?: return false
        if (key == "resume" && e.pk != null && card.pk != null && kotlin.math.abs(card.pk - e.pk) > 300_000_000L) return false
        return true
    }

    fun hide(key: String, card: MediaCard) = change { s ->
        val e = HiddenEntry(System.currentTimeMillis(), card.pk)
        if (key == "resume") s.copy(resume = s.resume + (card.id to e)) else s.copy(nextup = s.nextup + (card.id to e))
    }

    fun unhide(key: String, id: String) = change { s -> if (key == "resume") s.copy(resume = s.resume - id) else s.copy(nextup = s.nextup - id) }

    private fun change(f: (HiddenSet) -> HiddenSet) {
        val n = prune(f(_state.value))
        _state.value = n
        val raw = graph.rs.json.encodeToString(HiddenSet.serializer(), n)
        graph.prefs.edit().putString("rs-hx-hide", raw).apply()
        push(raw)
    }

    /** höchstens 300 je Reihe, nichts älter als 400 Tage */
    private fun prune(s: HiddenSet): HiddenSet {
        val lim = System.currentTimeMillis() - 400L * 86_400_000L
        fun p(m: Map<String, HiddenEntry>) = m.filterValues { it.t >= lim }.entries.sortedByDescending { it.value.t }.take(300).associate { it.key to it.value }
        return HiddenSet(p(s.resume), p(s.nextup))
    }

    private fun push(raw: String) {
        val s = graph.sessions.session.value ?: return
        graph.scope.launch {
            runCatching {
                val api = graph.repo.client(s)
                val uid = UUID.fromString(s.userId)
                val p = api.displayPreferencesApi.getDisplayPreferences("romeserver", uid, "emby").content
                api.displayPreferencesApi.updateDisplayPreferences("romeserver", uid, "emby", p.copy(customPrefs = p.customPrefs.orEmpty() + ("hide" to raw)))
            }
        }
    }

    /** anderer Benutzer: Gemerktes des bisherigen vergessen (danach holt pull() das des neuen) */
    fun reset() {
        graph.prefs.edit().remove("rs-hx-hide").apply()
        _state.value = HiddenSet()
    }

    /** aus dem Konto holen (anderes Gerät hat etwas entfernt oder zurückgeholt – das Konto gilt) */
    fun pull() {
        val s = graph.sessions.session.value ?: return
        graph.scope.launch {
            runCatching {
                val p = graph.repo.client(s).displayPreferencesApi.getDisplayPreferences("romeserver", UUID.fromString(s.userId), "emby").content
                val raw = p.customPrefs?.get("hide") ?: return@runCatching
                val n = graph.rs.json.decodeFromString(HiddenSet.serializer(), raw)
                if (n != _state.value) {
                    _state.value = n
                    graph.prefs.edit().putString("rs-hx-hide", raw).apply()
                }
            }
        }
    }
}
