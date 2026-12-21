package at.romeserver.desktop

import at.romeserver.nativ.platform.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Einstellungen als JSON-Datei (eine je Name) – verhält sich wie Androids SharedPreferences: Lesen aus dem Speicher,
 * apply() schreibt im Hintergrund, commit() sofort. Geschrieben wird über eine Zwischendatei, damit ein Absturz
 * mitten im Schreiben nie eine halbe Datei hinterlässt.
 */
class FilePrefs(private val file: File) : Prefs {
    private val lock = Any()
    private val map: MutableMap<String, Any?> = load()
    @Volatile private var dirty = false

    private fun load(): MutableMap<String, Any?> = runCatching {
        val o = JSONObject(file.readText())
        val m = HashMap<String, Any?>()
        for (k in o.keys()) {
            val v = o.get(k)
            m[k] = if (v is JSONArray) (0 until v.length()).map { v.getString(it) }.toSet() else v
        }
        m
    }.getOrElse { HashMap() }

    override fun getString(key: String, def: String?): String? = synchronized(lock) { map[key] as? String ?: def }
    override fun getBoolean(key: String, def: Boolean): Boolean = synchronized(lock) { map[key] as? Boolean ?: def }
    override fun getInt(key: String, def: Int): Int = synchronized(lock) { (map[key] as? Number)?.toInt() ?: def }
    override fun getLong(key: String, def: Long): Long = synchronized(lock) { (map[key] as? Number)?.toLong() ?: def }
    override fun getFloat(key: String, def: Float): Float = synchronized(lock) { (map[key] as? Number)?.toFloat() ?: def }
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, def: Set<String>?): Set<String>? = synchronized(lock) { map[key] as? Set<String> ?: def }
    override fun contains(key: String): Boolean = synchronized(lock) { map.containsKey(key) }
    override val all: Map<String, *> get() = synchronized(lock) { HashMap(map) }
    override fun edit(): Prefs.Editor = Ed()

    private inner class Ed : Prefs.Editor {
        private val puts = LinkedHashMap<String, Any?>()
        private val removes = HashSet<String>()
        private var clear = false
        override fun putString(key: String, value: String?) = apply { if (value == null) remove(key) else { removes -= key; puts[key] = value } }
        override fun putBoolean(key: String, value: Boolean) = apply { removes -= key; puts[key] = value }
        override fun putInt(key: String, value: Int) = apply { removes -= key; puts[key] = value }
        override fun putLong(key: String, value: Long) = apply { removes -= key; puts[key] = value }
        override fun putFloat(key: String, value: Float) = apply { removes -= key; puts[key] = value }
        override fun putStringSet(key: String, value: Set<String>?) = apply { if (value == null) remove(key) else { removes -= key; puts[key] = value.toSet() } }
        override fun remove(key: String) = apply { puts -= key; removes += key }
        override fun clear() = apply { clear = true }

        private fun merge() = synchronized(lock) {
            if (clear) map.clear()
            removes.forEach { map.remove(it) }
            map.putAll(puts)
            dirty = true
        }

        override fun apply() { merge(); writer.execute { flush() } }
        override fun commit(): Boolean { merge(); return flush() }
    }

    /** auf die Platte – nur, wenn sich seit dem letzten Mal etwas geändert hat */
    fun flush(): Boolean {
        val text = synchronized(lock) {
            if (!dirty) return true
            dirty = false
            JSONObject().also { o -> map.forEach { (k, v) -> o.put(k, if (v is Set<*>) JSONArray(v) else v) } }.toString()
        }
        return runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".neu")
            tmp.writeText(text)
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            true
        }.getOrElse { synchronized(lock) { dirty = true }; false }
    }

    companion object {
        /** ein Schreib-Faden für alle Dateien: Reihenfolge bleibt erhalten, die Oberfläche wartet nie */
        private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "prefs").apply { isDaemon = true } }

        /** vor dem Beenden: ausstehendes Schreiben abwarten */
        fun drain() {
            runCatching { writer.submit {}.get(2, TimeUnit.SECONDS) }
        }
    }
}
