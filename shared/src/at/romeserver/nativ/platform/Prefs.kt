package at.romeserver.nativ.platform

/**
 * Einstellungs-Speicher mit denselben Aufrufen wie Androids SharedPreferences – so bleibt der gemeinsame Code gleich.
 * Android: die echten SharedPreferences; Linux: eine JSON-Datei je Name unter ~/.config/romeserver.
 */
interface Prefs {
    fun getString(key: String, def: String?): String?
    fun getBoolean(key: String, def: Boolean): Boolean
    fun getInt(key: String, def: Int): Int
    fun getLong(key: String, def: Long): Long
    fun getFloat(key: String, def: Float): Float
    fun getStringSet(key: String, def: Set<String>?): Set<String>?
    fun contains(key: String): Boolean
    val all: Map<String, *>
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putStringSet(key: String, value: Set<String>?): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun apply()
        fun commit(): Boolean
    }
}

/** wie androidx.core.content.edit { … } */
inline fun Prefs.edit(commit: Boolean = false, action: Prefs.Editor.() -> Unit) {
    val e = edit()
    e.action()
    if (commit) e.commit() else e.apply()
}
