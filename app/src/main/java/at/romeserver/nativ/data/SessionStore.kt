package at.romeserver.nativ.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Angemeldete Sitzung (Server, Token, Benutzer) – liegt nur im privaten Speicher der App */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("rs-session", Context.MODE_PRIVATE)

    private val _session = MutableStateFlow(read())
    val session: StateFlow<Session?> = _session

    private fun read(): Session? {
        val server = prefs.getString("server", null) ?: return null
        val token = prefs.getString("token", null) ?: return null
        val uid = prefs.getString("userId", null) ?: return null
        return Session(server, token, uid, prefs.getString("userName", "") ?: "")
    }

    fun save(s: Session) {
        prefs.edit {
            putString("server", s.server)
            putString("token", s.token)
            putString("userId", s.userId)
            putString("userName", s.userName)
        }
        _session.value = s
    }

    fun clear() {
        prefs.edit { remove("token"); remove("userId"); remove("userName") }
        _session.value = null
    }

    /** zuletzt benutzte Server-Adresse (für das Anmeldeformular) */
    val lastServer: String? get() = prefs.getString("server", null)
}
