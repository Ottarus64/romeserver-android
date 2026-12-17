package at.romeserver.nativ.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Angemeldete Konten (Server, Token, Benutzer) – liegen nur im privaten Speicher der App. Mehrere Benutzer sind möglich
 * (z. B. für die Familie): einer ist der aktuelle, zu den anderen wechselt man in den Einstellungen ohne neue Anmeldung.
 */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("rs-session", Context.MODE_PRIVATE)

    private val _accounts = MutableStateFlow(readAll())
    val accounts: StateFlow<List<Session>> = _accounts

    private val _session = MutableStateFlow(readCurrent())
    val session: StateFlow<Session?> = _session

    /** „Benutzer hinzufügen“: die Anmeldung liegt über der App, ohne den aktuellen abzumelden */
    private val _adding = MutableStateFlow(false)
    val adding: StateFlow<Boolean> = _adding

    private fun key(s: Session) = Companion.key(s)

    private fun readAll(): List<Session> {
        prefs.getString("accounts", null)?.let { raw ->
            return runCatching {
                val a = JSONArray(raw)
                (0 until a.length()).map { i ->
                    val o = a.getJSONObject(i)
                    Session(o.getString("server"), o.getString("token"), o.getString("userId"), o.optString("userName"))
                }
            }.getOrDefault(emptyList())
        }
        // ältere Version: ein einzelnes Konto → in die Liste übernehmen
        val server = prefs.getString("server", null) ?: return emptyList()
        val token = prefs.getString("token", null) ?: return emptyList()
        val uid = prefs.getString("userId", null) ?: return emptyList()
        return listOf(Session(server, token, uid, prefs.getString("userName", "") ?: ""))
    }

    private fun readCurrent(): Session? {
        val all = _accounts.value
        val cur = prefs.getString("current", null)
        return all.firstOrNull { key(it) == cur } ?: all.firstOrNull()
    }

    private fun persist(all: List<Session>, cur: Session?) {
        prefs.edit {
            putString("accounts", encode(all))
            if (cur != null) { putString("current", key(cur)); putString("server", cur.server) } else remove("current")
            remove("token"); remove("userId"); remove("userName")
        }
        _accounts.value = all
        _session.value = cur
    }

    /** angemeldet (neu oder erneut): in die Liste und gleich der aktuelle */
    fun save(s: Session) {
        val all = _accounts.value.filterNot { key(it) == key(s) } + s
        _adding.value = false
        persist(all, s)
    }

    /** Konto merken, ohne zu wechseln (Admin meldet sich als jemand anderes an – gewechselt wird danach mit Vorhang) */
    fun add(s: Session) {
        persist(_accounts.value.filterNot { key(it) == key(s) } + s, _session.value)
    }

    /** zu einem anderen gemerkten Konto wechseln */
    fun switch(s: Session) {
        val hit = _accounts.value.firstOrNull { key(it) == key(s) } ?: return
        persist(_accounts.value, hit)
    }

    /** aktuelles Konto abmelden: gibt es weitere, geht es mit dem nächsten weiter, sonst zur Anmeldung */
    fun clear() {
        val cur = _session.value ?: return
        val rest = _accounts.value.filterNot { key(it) == key(cur) }
        persist(rest, rest.firstOrNull())
    }

    /** Namen nachtragen (aus der alten App übernommene Konten kennen nur Server, Benutzer-Id und Token) */
    fun rename(s: Session, name: String) {
        val all = _accounts.value.map { if (key(it) == key(s)) it.copy(userName = name) else it }
        persist(all, all.firstOrNull { key(it) == _session.value?.let(::key) })
    }

    fun startAdding() { _adding.value = true }
    fun cancelAdding() { _adding.value = false }

    /** zuletzt benutzte Server-Adresse (für das Anmeldeformular) */
    val lastServer: String? get() = _session.value?.server ?: prefs.getString("server", null)

    /** gleiches Konto? (Server + Benutzer) */
    fun same(a: Session?, b: Session?) = a != null && b != null && key(a) == key(b)

    companion object {
        private fun key(s: Session) = s.server.trimEnd('/') + "|" + s.userId

        private fun encode(all: List<Session>): String {
            val a = JSONArray()
            all.forEach { s -> a.put(JSONObject().put("server", s.server).put("token", s.token).put("userId", s.userId).put("userName", s.userName)) }
            return a.toString()
        }

        /** Konten vor dem ersten Lesen hinterlegen (Übernahme aus der alten App, siehe [Legacy]) – nur, wenn noch keine da sind */
        fun seed(context: Context, all: List<Session>, cur: Session) {
            val p = context.getSharedPreferences("rs-session", Context.MODE_PRIVATE)
            if (p.getString("accounts", null) != null || p.getString("token", null) != null) return
            p.edit(commit = true) { putString("accounts", encode(all)); putString("current", key(cur)); putString("server", cur.server) }
        }
    }
}

/**
 * Profilbild eines Kontos direkt über seine Adresse (Jellyfin gibt Benutzerbilder ohne Anmeldung heraus) – so hat jedes
 * gemerkte Konto sein Bild, nicht nur das gerade angemeldete. Ohne Bild antwortet der Server mit 404: dann bleibt die
 * Initiale stehen.
 */
fun Session.avatarUrl(w: Int = 240): String = server.trimEnd('/') + "/Users/" + userId + "/Images/Primary?maxWidth=$w&quality=90"
