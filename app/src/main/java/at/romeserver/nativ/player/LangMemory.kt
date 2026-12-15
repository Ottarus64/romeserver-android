// Übernommen aus der bisherigen Romeserver-App (RsLangConductor, jellyfin-android, GPL-2.0-or-later), für die native App angepasst.
package at.romeserver.nativ.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType

/**
 * Sprach-Dirigent (wie in der bisherigen App): wählt beim Start Tonspur und Untertitel selbst.
 *  1. Gelerntes je Serie: wechselt man in einer Folge Ton oder Untertitel, starten die nächsten Folgen dieser Serie genauso
 *     (solange es die Sprache dort gibt) – abschaltbar.
 *  2. Sonst die eigenen Regeln von oben nach unten (Einstellungen → Sprache & Untertitel), z. B. „Englisch + Untertitel
 *     Englisch“, dann „Deutsch, ohne Untertitel“: die erste Regel, deren Tonsprache der Titel hat, gewinnt.
 *  3. Passt nichts: die Vorgabe des Servers (deine Jellyfin-Spracheinstellungen).
 */
class LangMemory(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("rs-lang", Context.MODE_PRIVATE)
    private val learned = LinkedHashMap<String, Pair<String, String>>(64, 0.75f, true)

    /** eine Regel: Tonsprache und Untertitel (Sprache, „none“ = aus, „forced“ = nur erzwungene) */
    data class Rule(val audio: String, val sub: String)

    /** für die Einstellungen */
    data class Prefs(val rules: List<Rule> = emptyList(), val learn: Boolean = true, val learned: Int = 0)

    private val _prefs = MutableStateFlow(Prefs())
    val state: StateFlow<Prefs> = _prefs

    init {
        runCatching {
            val rules = Json.parseToJsonElement(prefs.getString("rules", "[]") ?: "[]").jsonArray.mapNotNull { e ->
                val o = e.jsonObject
                val a = norm(o["a"]?.jsonPrimitive?.contentOrNull) ?: return@mapNotNull null
                Rule(a, o["s"]?.jsonPrimitive?.contentOrNull ?: SUB_NONE)
            }
            _prefs.value = Prefs(rules.take(8), prefs.getBoolean("learn", true))
        }
        runCatching {
            Json.parseToJsonElement(prefs.getString("learned", "{}") ?: "{}").jsonObject.forEach { (k, v) ->
                val a = v.jsonObject["a"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                learned[k] = a to (v.jsonObject["s"]?.jsonPrimitive?.contentOrNull ?: SUB_NONE)
            }
        }
    }

    init { _prefs.value = _prefs.value.copy(learned = learned.size) }

    data class Pick(val audio: Int?, val sub: Int)

    fun setRules(r: List<Rule>) {
        val list = r.take(8)
        prefs.edit().putString("rules", buildJsonArray { list.forEach { x -> add(buildJsonObject { put("a", x.audio); put("s", x.sub) }) } }.toString()).apply()
        _prefs.value = _prefs.value.copy(rules = list)
    }

    fun setLearn(on: Boolean) {
        prefs.edit().putBoolean("learn", on).apply()
        _prefs.value = _prefs.value.copy(learn = on)
    }

    /** Gelerntes vergessen (alle Serien) */
    fun forget() {
        synchronized(learned) { learned.clear() }
        prefs.edit().putString("learned", "{}").apply()
        _prefs.value = _prefs.value.copy(learned = 0)
    }

    /** von Hand gewählt → für die Serie merken */
    fun learn(item: BaseItemDto?, audio: MediaStream?, sub: MediaStream?) {
        if (!_prefs.value.learn) return
        val series = key(item?.seriesId?.toString()) ?: return
        val a = norm(audio?.language) ?: return
        val s = when {
            sub == null -> SUB_NONE
            sub.isForced -> SUB_FORCED
            else -> norm(sub.language) ?: return
        }
        synchronized(learned) {
            learned[series] = a to s
            while (learned.size > 400) learned.remove(learned.keys.first())
        }
        val json = synchronized(learned) {
            buildJsonObject { learned.forEach { (k, v) -> put(k, buildJsonObject { put("a", v.first); put("s", v.second) }) } }.toString()
        }
        prefs.edit().putString("learned", json).apply()
        _prefs.value = _prefs.value.copy(learned = synchronized(learned) { learned.size })
    }

    /** Wahl für einen Titel: erst das für die Serie Gelernte, dann die Regeln – null, wenn nichts passt (Vorgabe des Servers) */
    fun pick(seriesId: String?, streams: List<MediaStream>): Pick? {
        val audios = streams.filter { it.type == MediaStreamType.AUDIO }
        if (audios.isEmpty()) return null
        val subs = streams.filter { it.type == MediaStreamType.SUBTITLE }
        val p = _prefs.value
        val wishes = ArrayList<Rule>()
        if (p.learn) key(seriesId)?.let { k -> synchronized(learned) { learned[k] }?.let { (a, s) -> wishes += Rule(a, s) } }
        wishes += p.rules
        for (w in wishes) {
            val audio = audios.filter { norm(it.language) == w.audio }.maxByOrNull { t ->
                val title = listOfNotNull(t.title, t.displayTitle).joinToString(" ")
                (if (COMMENTARY.containsMatchIn(title)) 0 else 1000) + (if (t.isDefault) 100 else 0) + (t.channels ?: 0)
            } ?: continue
            val sub = when (w.sub) {
                SUB_NONE -> null
                SUB_FORCED -> subs.filter { it.isForced && norm(it.language) == w.audio }.maxByOrNull(::subScore)
                    ?: subs.filter { it.isForced && norm(it.language) == null }.maxByOrNull(::subScore)
                else -> subs.filter { norm(it.language) == w.sub && !it.isForced }.maxByOrNull(::subScore)
                    ?: subs.filter { norm(it.language) == w.sub }.maxByOrNull(::subScore)
            }
            return Pick(audio.index, sub?.index ?: -1)
        }
        return null
    }

    private fun subScore(t: MediaStream): Int {
        val title = listOfNotNull(t.title, t.displayTitle).joinToString(" ")
        return (if (t.isTextSubtitleStream) 4 else 0) + (if (t.isDefault) 2 else 0) + (if (SDH.containsMatchIn(title)) 0 else 1)
    }

    private fun key(id: String?): String? = id?.replace("-", "")?.lowercase()?.takeIf { it.isNotBlank() }

    companion object {
        const val SUB_NONE = "none"
        const val SUB_FORCED = "forced"
        private val COMMENTARY = Regex("(?i)comment|kommentar")

        /** Sprachen zur Auswahl in den Regeln (die gängigen zuerst) */
        val LANGS = listOf(
            "deu" to "Deutsch", "eng" to "Englisch", "jpn" to "Japanisch", "fra" to "Französisch", "spa" to "Spanisch", "ita" to "Italienisch",
            "kor" to "Koreanisch", "zho" to "Chinesisch", "nld" to "Niederländisch", "por" to "Portugiesisch", "rus" to "Russisch",
            "pol" to "Polnisch", "tur" to "Türkisch", "swe" to "Schwedisch", "dan" to "Dänisch", "nor" to "Norwegisch",
        )

        fun langName(code: String) = LANGS.firstOrNull { it.first == code }?.second ?: code.uppercase()

        fun subName(s: String) = when (s) { SUB_NONE -> "ohne Untertitel"; SUB_FORCED -> "nur erzwungene Untertitel"; else -> "Untertitel " + langName(s) }
        private val SDH = Regex("(?i)\\bSDH\\b|\\bCC\\b|hörgeschädigt|hearing")

        /** Sprachkürzel vereinheitlichen (de/deu/ger → deu, en/eng → eng …) */
        fun norm(code: String?): String? {
            val c = code?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "und" && it != "unk" && it != "mis" } ?: return null
            return ALIAS[c] ?: c
        }

        private val ALIAS = mapOf(
            "de" to "deu", "ger" to "deu", "gsw" to "deu", "en" to "eng", "fr" to "fra", "fre" to "fra", "es" to "spa", "it" to "ita",
            "ja" to "jpn", "ko" to "kor", "zh" to "zho", "chi" to "zho", "cmn" to "zho", "yue" to "zho", "nl" to "nld", "dut" to "nld",
            "pt" to "por", "ru" to "rus", "pl" to "pol", "tr" to "tur", "sv" to "swe", "da" to "dan", "no" to "nor", "nb" to "nor",
            "nob" to "nor", "nn" to "nor", "nno" to "nor", "fi" to "fin", "cs" to "ces", "cze" to "ces", "hu" to "hun", "ar" to "ara",
            "hi" to "hin", "el" to "ell", "gre" to "ell", "he" to "heb", "uk" to "ukr", "ro" to "ron", "rum" to "ron", "hr" to "hrv",
            "sr" to "srp", "sk" to "slk", "slo" to "slk", "sl" to "slv", "bg" to "bul", "th" to "tha", "vi" to "vie", "id" to "ind",
        )
    }
}
