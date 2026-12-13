// Übernommen aus der bisherigen Romeserver-App (RsLangConductor, jellyfin-android, GPL-2.0-or-later), für die native App angepasst.
package at.romeserver.nativ.player

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType

/**
 * Sprache je Serie merken: wechselt man in einer Folge Ton oder Untertitel, starten die nächsten Folgen dieser Serie genauso
 * (solange es die Sprache dort gibt). Sonst gilt die Vorgabe des Servers (deine Jellyfin-Spracheinstellungen).
 */
class LangMemory(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("rs-lang", Context.MODE_PRIVATE)
    private val learned = LinkedHashMap<String, Pair<String, String>>(64, 0.75f, true)

    init {
        runCatching {
            Json.parseToJsonElement(prefs.getString("learned", "{}") ?: "{}").jsonObject.forEach { (k, v) ->
                val a = v.jsonObject["a"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                learned[k] = a to (v.jsonObject["s"]?.jsonPrimitive?.contentOrNull ?: SUB_NONE)
            }
        }
    }

    data class Pick(val audio: Int?, val sub: Int)

    /** von Hand gewählt → für die Serie merken */
    fun learn(item: BaseItemDto?, audio: MediaStream?, sub: MediaStream?) {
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
    }

    /** Gelerntes für diese Serie auf die vorhandenen Spuren anwenden – null, wenn nichts gemerkt ist oder die Sprache fehlt */
    fun pick(seriesId: String?, streams: List<MediaStream>): Pick? {
        val (lang, subWish) = synchronized(learned) { learned[key(seriesId) ?: return null] } ?: return null
        val audios = streams.filter { it.type == MediaStreamType.AUDIO }
        val subs = streams.filter { it.type == MediaStreamType.SUBTITLE }
        val audio = audios.filter { norm(it.language) == lang }.maxByOrNull { t ->
            val title = listOfNotNull(t.title, t.displayTitle).joinToString(" ")
            (if (COMMENTARY.containsMatchIn(title)) 0 else 1000) + (if (t.isDefault) 100 else 0) + (t.channels ?: 0)
        } ?: return null
        val sub = when (subWish) {
            SUB_NONE -> null
            SUB_FORCED -> subs.filter { it.isForced && norm(it.language) == lang }.maxByOrNull(::subScore)
                ?: subs.filter { it.isForced && norm(it.language) == null }.maxByOrNull(::subScore)
            else -> subs.filter { norm(it.language) == subWish && !it.isForced }.maxByOrNull(::subScore)
                ?: subs.filter { norm(it.language) == subWish }.maxByOrNull(::subScore)
        }
        return Pick(audio.index, sub?.index ?: -1)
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
