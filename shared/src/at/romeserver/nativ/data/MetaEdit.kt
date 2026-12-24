package at.romeserver.nativ.data

import androidx.compose.runtime.Immutable
import at.romeserver.nativ.AppGraph
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.remoteImageApi
import org.jellyfin.sdk.model.api.ImageType
import java.time.LocalDate
import java.util.UUID

/** die Angaben eines Titels, so wie man sie tippt (Zahlen und Datum als Text, geprüft wird in [MetaRepo.problem]) */
@Immutable data class MetaEdit(
    val title: String = "", val original: String = "", val sort: String = "",
    val year: String = "",
    /** TT.MM.JJJJ */
    val date: String = "",
    val overview: String = "", val tagline: String = "",
    val genres: List<String> = emptyList(), val tags: List<String> = emptyList(), val studios: List<String> = emptyList(),
    val fsk: String = "", val score: String = "",
    /** Serie: „Continuing“, „Ended“, „Unreleased“ */
    val status: String = "",
    val season: String = "", val episode: String = "",
    val imdb: String = "", val tmdb: String = "", val tvdb: String = "",
    /** Felder, die Jellyfin beim Aktualisieren nicht überschreibt (Namen wie am Server: Name, Overview, Genres …) */
    val locked: Set<String> = emptySet(),
    /** der ganze Titel ist gesperrt */
    val lockAll: Boolean = false,
)

/** ein Bild, wie es jetzt am Server liegt */
@Immutable data class MetaImage(val type: String, val url: String?, val w: Int = 0, val h: Int = 0)

@Immutable data class MetaItem(val id: String, val kind: String, val sortHint: String, val edit: MetaEdit, val images: List<MetaImage>)

/** ein Vorschlag aus dem Netz (TMDB, TheTVDB, Fanart …) */
@Immutable data class ImageOffer(val url: String, val preview: String, val w: Int, val h: Int, val lang: String?, val source: String)

/**
 * Angaben und Bilder eines Titels bearbeiten (nur Admins, das verlangt Jellyfin). Jellyfin übernimmt beim Speichern den
 * GANZEN Titel und leert, was fehlt. Deshalb: frisch holen, nur Geändertes einsetzen und alles andere unverändert
 * zurückschicken – als rohes JSON, damit auch Felder überleben, die die App nicht kennt.
 */
class MetaRepo(private val graph: AppGraph) {
    private fun session() = graph.sessions.session.value ?: throw AdminException("Nicht angemeldet")

    private suspend fun fetch(id: String): JsonObject {
        val s = session()
        val o = Json.parseToJsonElement(graph.repo.raw(s, "GET", "/Items/$id?userId=${s.userId}")) as? JsonObject
        // zurückgeschickt wird, was hier ankommt: eine halbe Antwort (ohne Kennung oder Titel) würde den Titel leeren
        return o?.takeIf { "Id" in it && "Name" in it } ?: throw AdminException("Der Server liefert keine Angaben")
    }

    suspend fun load(id: String): MetaItem = graph.admin.call {
        coroutineScope {
            val o = async { fetch(id) }
            val imgs = async { images(id) }
            val j = o.await()
            val kind = j.text("Type")
            val have = imgs.await()
            MetaItem(id, kind, j.text("SortName"), read(j), slots(kind).map { t -> have.firstOrNull { it.type == t } ?: MetaImage(t, null) })
        }
    }

    suspend fun images(id: String): List<MetaImage> {
        val base = graph.admin.api().baseUrl.orEmpty().trimEnd('/')
        return graph.admin.api().imageApi.getItemImageInfos(UUID.fromString(id)).content.filter { (it.imageIndex ?: 0) == 0 }.map {
            MetaImage(it.imageType.serialName, "$base/Items/$id/Images/${it.imageType.serialName}?maxWidth=900&quality=90&tag=${it.imageTag}", it.width ?: 0, it.height ?: 0)
        }
    }

    suspend fun reloadImages(id: String, kind: String): List<MetaImage> = graph.admin.call { images(id).let { l -> slots(kind).map { t -> l.firstOrNull { it.type == t } ?: MetaImage(t, null) } } }

    /** [protect]: Geändertes gleich gegen das nächste Aktualisieren schützen */
    suspend fun save(id: String, old: MetaEdit, new: MetaEdit, protect: Boolean): Unit = graph.admin.call {
        val body = apply(fetch(id), old, new, protect)
        graph.repo.raw(session(), "POST", "/Items/$id", body.toString())
        graph.preload.forget(id)
    }

    suspend fun offers(id: String, type: String, still: Boolean): List<ImageOffer> = graph.admin.call {
        val r = graph.admin.api().remoteImageApi.getRemoteImages(UUID.fromString(id), type = imageType(type), limit = 80, includeAllLanguages = true).content
        order(r.images.orEmpty().mapNotNull { x ->
            val u = x.url ?: return@mapNotNull null
            ImageOffer(u, x.thumbnailUrl ?: preview(u, type, still), x.width ?: 0, x.height ?: 0, x.language?.ifBlank { null }, x.providerName.orEmpty())
        }, still)
    }

    suspend fun useImage(id: String, type: String, url: String): Unit = graph.admin.call {
        val a = graph.admin.api()
        val uid = UUID.fromString(id)
        // Hintergründe sammelt Jellyfin: der neue käme ganz hinten dran und wäre nie zu sehen – deshalb nach vorne tauschen
        val before = if (type == "Backdrop") a.imageApi.getItemImageInfos(uid).content.count { it.imageType == ImageType.BACKDROP } else 0
        a.remoteImageApi.downloadRemoteImage(uid, imageType(type), url)
        if (before > 0) a.imageApi.updateItemImageIndex(uid, ImageType.BACKDROP, before, 0)
        graph.preload.forget(id)
    }

    suspend fun removeImage(id: String, type: String): Unit = graph.admin.call {
        graph.admin.api().imageApi.deleteItemImage(UUID.fromString(id), imageType(type), if (type == "Backdrop") 0 else null)
        graph.preload.forget(id)
    }

    private fun imageType(t: String) = ImageType.entries.first { it.serialName == t }

    companion object {
        /** welche Bilder ein Titel hat (Folgen nur ihr Standbild) */
        fun slots(kind: String) = when (kind) { "Episode" -> listOf("Primary"); "Season" -> listOf("Primary", "Backdrop"); else -> listOf("Primary", "Backdrop", "Logo") }

        private fun JsonObject.prim(k: String) = this[k] as? JsonPrimitive
        private fun JsonObject.text(k: String) = prim(k)?.contentOrNull.orEmpty()
        private fun JsonObject.list(k: String) = (this[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

        fun read(j: JsonObject): MetaEdit {
            val ids = (j["ProviderIds"] as? JsonObject).orEmpty().mapKeys { it.key.lowercase() }
            fun pid(k: String) = (ids[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            return MetaEdit(
                title = j.text("Name"), original = j.text("OriginalTitle"), sort = j.text("ForcedSortName"),
                year = j.prim("ProductionYear")?.intOrNull?.toString().orEmpty(),
                date = j.text("PremiereDate").take(10).let { d -> runCatching { LocalDate.parse(d) }.getOrNull() }?.let(::german).orEmpty(),
                overview = j.text("Overview"), tagline = j.list("Taglines").firstOrNull().orEmpty(),
                genres = j.list("Genres"), tags = j.list("Tags"),
                studios = (j["Studios"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.text("Name")?.ifBlank { null } },
                fsk = j.text("OfficialRating"), score = j.prim("CommunityRating")?.contentOrNull?.toDoubleOrNull()?.let { "%.1f".format(java.util.Locale.GERMANY, it).removeSuffix(",0") }.orEmpty(),
                status = j.text("Status"),
                season = j.prim("ParentIndexNumber")?.intOrNull?.toString().orEmpty(), episode = j.prim("IndexNumber")?.intOrNull?.toString().orEmpty(),
                imdb = pid("imdb"), tmdb = pid("tmdb"), tvdb = pid("tvdb"),
                locked = j.list("LockedFields").toSet(), lockAll = j.prim("LockData")?.booleanOrNull == true,
            )
        }

        /** was am Eingetippten nicht stimmt (null = alles gut) */
        fun problem(e: MetaEdit): String? = when {
            e.title.isBlank() -> "Der Titel darf nicht leer sein"
            e.year.isNotBlank() && e.year.trim().toIntOrNull()?.let { it in 1850..2200 } != true -> "Das Jahr stimmt nicht"
            e.date.isNotBlank() && dateOf(e.date) == null -> "Datum bitte als TT.MM.JJJJ"
            e.score.isNotBlank() && scoreOf(e.score) == null -> "Die Bewertung geht von 0 bis 10"
            listOf(e.season, e.episode).any { it.isNotBlank() && it.trim().toIntOrNull()?.let { n -> n >= 0 } != true } -> "Staffel und Folge sind Zahlen"
            else -> null
        }

        fun german(d: LocalDate) = "%02d.%02d.%04d".format(d.dayOfMonth, d.monthValue, d.year)
        fun dateOf(s: String): LocalDate? = s.trim().split('.').takeIf { it.size == 3 }?.let { (d, m, y) -> runCatching { LocalDate.of(y.trim().toInt().also { require(it in 1850..2200) }, m.trim().toInt(), d.trim().toInt()) }.getOrNull() }
        fun scoreOf(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..10.0 }

        /** nur Geändertes einsetzen; alles andere geht zurück, wie es kam */
        fun apply(j: JsonObject, old: MetaEdit, new: MetaEdit, protect: Boolean): JsonObject {
            val m = j.toMutableMap()
            val changed = LinkedHashSet<String>()
            fun <T> on(get: (MetaEdit) -> T, lock: String? = null, put: (T) -> Unit) { val v = get(new); if (v != get(old)) { put(v); lock?.let { changed += it } } }
            fun str(s: String): JsonElement = s.trim().let { if (it.isEmpty()) JsonNull else JsonPrimitive(it) }
            fun arr(l: List<String>) = JsonArray(l.map { JsonPrimitive(it) })
            on({ it.title }, "Name") { m["Name"] = str(it) }
            on({ it.original }) { m["OriginalTitle"] = str(it) }
            on({ it.sort }) { m["ForcedSortName"] = str(it) }
            on({ it.year }) { m["ProductionYear"] = it.trim().toIntOrNull()?.let { n -> JsonPrimitive(n) } ?: JsonNull }
            on({ it.date }) { m["PremiereDate"] = dateOf(it)?.let { d -> JsonPrimitive("${d}T00:00:00.0000000Z") } ?: JsonNull }
            on({ it.overview }, "Overview") { m["Overview"] = str(it) }
            on({ it.tagline }) { m["Taglines"] = arr(listOf(it.trim()).filter { t -> t.isNotEmpty() }) }
            on({ it.genres }, "Genres") { m["Genres"] = arr(it) }
            on({ it.tags }, "Tags") { m["Tags"] = arr(it) }
            on({ it.studios }, "Studios") { m["Studios"] = JsonArray(it.map { n -> JsonObject(mapOf("Name" to JsonPrimitive(n))) }) }
            on({ it.fsk }, "OfficialRating") { m["OfficialRating"] = str(it) }
            on({ it.score }) { m["CommunityRating"] = scoreOf(it)?.let { n -> JsonPrimitive(n) } ?: JsonNull }
            on({ it.status }) { m["Status"] = str(it) }
            on({ it.season }) { m["ParentIndexNumber"] = it.trim().toIntOrNull()?.let { n -> JsonPrimitive(n) } ?: JsonNull }
            on({ it.episode }) { m["IndexNumber"] = it.trim().toIntOrNull()?.let { n -> JsonPrimitive(n) } ?: JsonNull }
            val ids = (j["ProviderIds"] as? JsonObject).orEmpty().toMutableMap()
            fun pid(k: String, v: String) { val key = ids.keys.firstOrNull { it.equals(k, true) } ?: k; if (v.isBlank()) ids.remove(key) else ids[key] = JsonPrimitive(v.trim()) }
            on({ it.imdb }) { pid("Imdb", it) }
            on({ it.tmdb }) { pid("Tmdb", it) }
            on({ it.tvdb }) { pid("Tvdb", it) }
            // diese vier setzt der Server ohne Rückfrage voraus: fehlt eines, bricht er ab oder leert es
            m["ProviderIds"] = JsonObject(ids)
            listOf("Genres", "Tags").forEach { k -> if (m[k] !is JsonArray) m[k] = JsonArray(emptyList()) }
            // frisch vom Server gelesene Sperren behalten, nur die hier umgeschalteten ändern
            val locks = (j.list("LockedFields").toSet() + (new.locked - old.locked) - (old.locked - new.locked)) + if (protect) changed else emptySet()
            m["LockedFields"] = arr(locks.toList())
            m["LockData"] = JsonPrimitive(if (new.lockAll != old.lockAll) new.lockAll else j.prim("LockData")?.booleanOrNull == true)
            return JsonObject(m)
        }

        /** Vorschau: von TMDB nicht das riesige Original laden */
        fun preview(url: String, type: String, still: Boolean): String =
            if ("image.tmdb.org" in url) url.replace("/original/", if (type == "Primary" && !still) "/w342/" else "/w500/") else url

        /** Standbilder: das schärfste zuerst. Sonst deutsch, dann ohne Text, dann englisch – darin wie von der Quelle gereiht */
        fun order(l: List<ImageOffer>, still: Boolean): List<ImageOffer> = l.distinctBy { it.url }.let { u ->
            if (still) u.sortedByDescending { it.w } else u.sortedBy { when (it.lang) { "de" -> 0; null -> 1; "en" -> 2; else -> 3 } }
        }
    }
}
