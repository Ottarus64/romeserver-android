package at.romeserver.nativ.data

import at.romeserver.nativ.platform.Platform
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Startseite vom letzten Mal: steht beim Öffnen sofort da, statt auf den Server zu warten; erneuert wird still dahinter.
 * Eine Datei je Konto im Zwischenspeicher. Ist sie unlesbar oder veraltet, lädt die Seite einfach wie beim ersten Mal.
 */
class HomeCache(platform: Platform) {
    private val dir = File(platform.cacheDir, "rs-start")
    private fun file(s: Session) = File(dir, s.userId.filter { it.isLetterOrDigit() } + "-" + Integer.toHexString(s.server.hashCode()) + ".json")

    fun read(s: Session): HomeData? = runCatching {
        val f = file(s)
        if (!f.exists()) return null
        decode(f.readText())
    }.getOrNull()?.takeIf { it.sections.isNotEmpty() }

    fun write(s: Session, d: HomeData) {
        runCatching {
            dir.mkdirs()
            val f = file(s); val tmp = File(dir, f.name + ".neu")
            tmp.writeText(encode(d)); tmp.renameTo(f)
        }
    }

    companion object {
        private const val VERSION = 1

        /**
         * Frisches in das Gezeigte einsetzen, ohne dass etwas sichtbar springt: Reihen mit Zufall behalten ihre Karten bis zum
         * nächsten Start, ebenso das Spotlight – alles andere (Weiter ansehen, Neues …) wird ersetzt. Mit [from] (Quellen des
         * Spotlights) kommt auch dort das Angefangene auf den neuen Stand.
         */
        fun merge(shown: HomeData, fresh: HomeData, from: List<String> = emptyList()): HomeData {
            val old = shown.sections.associateBy { it.key }
            return HomeData(
                spotlight = if (shown.spotlight.isEmpty()) fresh.spotlight else Spots.weave(shown.spotlight, fresh.spotlight.filter { it.from == "resume" }, from),
                sections = fresh.sections.map { n -> if (n.key in RANDOM) old[n.key] ?: n else n },
            )
        }
        private val RANDOM = setOf("random", "genres")

        fun encode(d: HomeData): String = JSONObject().put("v", VERSION)
            .put("spot", JSONArray().apply { d.spotlight.forEach { put(spot(it)) } })
            .put("rows", JSONArray().apply { d.sections.forEach { put(row(it)) } }).toString()

        fun decode(raw: String): HomeData? {
            val o = JSONObject(raw)
            if (o.optInt("v") != VERSION) return null
            return HomeData(
                spotlight = o.getJSONArray("spot").objects().map { i ->
                    SpotItem(i.getString("id"), i.getString("t"), i.str("b"), i.str("l"), i.getJSONArray("m").objects().mapNotNull(::meta), i.str("g"), i.str("o"), i.str("f"), i.str("pl"), if (i.has("pk")) i.getLong("pk") else null)
                },
                sections = o.getJSONArray("rows").objects().map { r ->
                    HomeSection(r.getString("k"), r.getString("t"), CardStyle.valueOf(r.getString("s")), r.getJSONArray("c").objects().map(::card), r.str("cap"), r.str("more"))
                },
            )
        }

        private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
        private fun JSONObject.str(k: String): String? = if (isNull(k)) null else getString(k)

        private fun spot(i: SpotItem) = JSONObject().put("id", i.id).put("t", i.title).putOpt("b", i.backdropUrl).putOpt("l", i.logoUrl)
            .putOpt("g", i.genres).putOpt("o", i.overview).putOpt("f", i.from).putOpt("pl", i.play).putOpt("pk", i.pk)
            .put("m", JSONArray().apply {
                i.meta.forEach { m ->
                    put(when (m) {
                        is Meta.Stars -> JSONObject().put("a", "s").put("v", m.value.toDouble())
                        is Meta.Critics -> JSONObject().put("a", "c").put("v", m.percent)
                        is Meta.Text -> JSONObject().put("a", "t").put("v", m.text)
                        is Meta.Badge -> JSONObject().put("a", "b").put("v", m.text)
                    })
                }
            })

        private fun meta(o: JSONObject): Meta? = when (o.getString("a")) {
            "s" -> Meta.Stars(o.getDouble("v").toFloat())
            "c" -> Meta.Critics(o.getInt("v"))
            "t" -> Meta.Text(o.getString("v"))
            "b" -> Meta.Badge(o.getString("v"))
            else -> null
        }

        private fun row(s: HomeSection) = JSONObject().put("k", s.key).put("t", s.title).put("s", s.style.name).putOpt("cap", s.caption).putOpt("more", s.more)
            .put("c", JSONArray().apply { s.cards.forEach { put(card(it)) } })

        private fun card(c: MediaCard) = JSONObject().put("id", c.id).put("t", c.title).putOpt("s", c.subtitle).putOpt("i", c.imageUrl)
            .putOpt("p", c.progress?.toDouble()).put("d", c.played).put("k", c.kind.name).putOpt("u", c.unplayed).put("pl", c.playable)
            .putOpt("b", c.backdropUrl).putOpt("l", c.logoUrl).putOpt("pk", c.pk).putOpt("si", c.seriesId)

        private fun card(o: JSONObject) = MediaCard(
            id = o.getString("id"), title = o.getString("t"), subtitle = o.str("s"), imageUrl = o.str("i"),
            progress = if (o.has("p")) o.getDouble("p").toFloat() else null, played = o.getBoolean("d"), kind = Kind.valueOf(o.getString("k")),
            unplayed = if (o.has("u")) o.getInt("u") else null, playable = o.getBoolean("pl"), backdropUrl = o.str("b"), logoUrl = o.str("l"),
            pk = if (o.has("pk")) o.getLong("pk") else null, seriesId = o.str("si"),
        )
    }
}
