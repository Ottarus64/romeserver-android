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
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.time.LocalDate

/** die Angaben eines Titels, so wie man sie tippt (Zahlen und Datum als Text, geprüft wird in [MetaRepo.problem]) */
@Immutable data class MetaEdit(
    val title: String = "", val year: String = "",
    /** TT.MM.JJJJ */
    val date: String = "",
    val overview: String = "", val genres: List<String> = emptyList(), val fsk: String = "", val score: String = "",
    /** Serie: „Continuing“, „Ended“, „Unreleased“ */
    val status: String = "",
    val season: String = "", val episode: String = "",
    /** Felder, die Jellyfin beim Aktualisieren nicht überschreibt (Namen wie am Server: Name, Overview, Genres …) */
    val locked: Set<String> = emptySet(),
)

/** ein Bild, wie es jetzt am Server liegt */
@Immutable data class MetaImage(val type: String, val url: String?, val w: Int = 0, val h: Int = 0)

@Immutable data class MetaItem(val id: String, val kind: String, val edit: MetaEdit, val images: List<MetaImage>,
    /** Genres der Bibliothek, zum Auswählen */
    val genres: List<String> = emptyList(),
)

/** ein Vorschlag aus dem Netz (TMDB, TheTVDB, Fanart …) */
@Immutable data class ImageOffer(val url: String, val preview: String, val w: Int, val h: Int, val lang: String?, val source: String)

/** ein Titel wurde bearbeitet; [tags] = Bildart → Kennung des jetzigen Bildes */
data class MetaChange(val id: String, val tags: Map<String, String>) {
    /** Bildadresse auf den neuen Stand bringen: die Kennung darin ist der Schlüssel im Bildspeicher, mit der alten bliebe das alte Bild stehen */
    fun url(u: String?): String? {
        val m = u?.let { IMAGE.find(it) } ?: return u
        val tag = tags[m.groupValues[2]] ?: return u
        return if (m.groupValues[1].replace("-", "").equals(id.replace("-", ""), true)) u.replace(TAG, "$1$tag") else u
    }

    fun card(c: MediaCard) = c.copy(imageUrl = url(c.imageUrl), backdropUrl = url(c.backdropUrl), logoUrl = url(c.logoUrl))

    private companion object {
        val IMAGE = Regex("/Items/([0-9a-fA-F-]+)/Images/(\\w+)")
        val TAG = Regex("([?&]tag=)[^&]*")
    }
}

/**
 * Angaben und Bilder eines Titels bearbeiten. Admins reden direkt mit Jellyfin; wer nur das Recht dazu hat, über den
 * Vermittler (Jellyfin lässt sonst niemanden, der Vermittler prüft das Recht und nimmt nur diese Felder an). Jellyfin übernimmt beim Speichern den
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

    private suspend fun admin() = graph.repo.isAdmin(session())
    private suspend fun jf(method: String, path: String, body: String? = null) = graph.repo.raw(session(), method, path, body)
    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")

    suspend fun load(id: String): MetaItem = graph.admin.call {
        coroutineScope {
            val o = async { fetch(id) }
            val imgs = async { images(id) }
            // nur eine Hilfe beim Aussuchen: ohne geht es auch
            val all = async { runCatching { genreNames(Json.parseToJsonElement(jf("GET", "/Genres?userId=${session().userId}&includeItemTypes=Movie,Series&sortBy=SortName"))) }.getOrDefault(emptyList()) }
            val j = o.await()
            val kind = j.text("Type")
            MetaItem(id, kind, read(j), filled(imgs.await(), kind), all.await())
        }
    }

    private suspend fun images(id: String): List<MetaImage> =
        images(Json.parseToJsonElement(if (admin()) jf("GET", "/Items/$id/Images") else graph.rs.raw("GET", "/meta/$id/bilder")), graph.admin.api().baseUrl.orEmpty().trimEnd('/'), id)

    suspend fun reloadImages(id: String, kind: String): List<MetaImage> = graph.admin.call { filled(images(id), kind) }

    /** Geändertes wird gleich gegen das nächste Aktualisieren geschützt */
    suspend fun save(id: String, old: MetaEdit, new: MetaEdit): Unit = graph.admin.call {
        val now = fetch(id)
        val body = apply(now, old, new)
        if (admin()) jf("POST", "/Items/$id", body.toString())
        // der Vermittler holt den Titel selbst frisch: nur schicken, was sich ändert
        else graph.rs.raw("PUT", "/meta/$id", JsonObject(body.filter { (k, v) -> now[k] != v }).toString())
        changed(id)
    }

    private suspend fun suggest(id: String, type: String) =
        if (admin()) jf("GET", "/Items/$id/RemoteImages?type=$type&limit=120&includeAllLanguages=true") else graph.rs.raw("GET", "/meta/$id/vorschlaege?typ=$type")

    /** allen offenen Listen sagen, dass sich etwas geändert hat – mit den neuen Kennungen der Bilder */
    private suspend fun changed(id: String) {
        graph.preload.forget(id)
        val tags = runCatching {
            val o = fetch(id)
            val t = (o["ImageTags"] as? JsonObject).orEmpty().mapValues { (it.value as? JsonPrimitive)?.contentOrNull.orEmpty() }
            t + listOfNotNull(((o["BackdropImageTags"] as? JsonArray)?.firstOrNull() as? JsonPrimitive)?.contentOrNull?.let { "Backdrop" to it })
        }.getOrDefault(emptyMap())
        graph.metaChanged.emit(MetaChange(id, tags))
    }

    suspend fun offers(id: String, type: String, still: Boolean): List<ImageOffer> = graph.admin.call {
        val t = suggest(id, type)
        val own = offers(Json.parseToJsonElement(t), type, still)
        // eigene Vorschaubilder kennt kaum eine Quelle: Hintergründe haben dasselbe Format und passen genauso
        val more = if (type != "Thumb") emptyList() else runCatching { offers(Json.parseToJsonElement(suggest(id, "Backdrop")), "Backdrop", still) }.getOrDefault(emptyList())
        order((own + more).distinctBy { it.url }, still)
    }

    suspend fun useImage(id: String, type: String, url: String): Unit = graph.admin.call {
        if (admin()) {
            // Hintergründe sammelt Jellyfin: der neue käme ganz hinten dran und wäre nie zu sehen – deshalb nach vorne tauschen
            val before = if (type == "Backdrop") (Json.parseToJsonElement(jf("GET", "/Items/$id/Images")) as? JsonArray).orEmpty().count { (it as? JsonObject)?.text("ImageType") == "Backdrop" } else 0
            jf("POST", "/Items/$id/RemoteImages/Download?type=$type&imageUrl=${enc(url)}")
            if (before > 0) jf("POST", "/Items/$id/Images/Backdrop/$before/Index?newIndex=0")
        } else graph.rs.raw("POST", "/meta/$id/bild", graph.rs.encode(mapOf("typ" to type, "url" to url)))
        changed(id)
    }

    suspend fun removeImage(id: String, type: String): Unit = graph.admin.call {
        if (admin()) jf("DELETE", "/Items/$id/Images/$type" + if (type == "Backdrop") "/0" else "") else graph.rs.raw("DELETE", "/meta/$id/bild?typ=$type")
        changed(id)
    }

    companion object {
        /** welche Bilder ein Titel hat (Folgen nur ihr Standbild) */
        fun slots(kind: String) = when (kind) { "Episode" -> listOf("Primary"); "Season" -> listOf("Primary", "Backdrop"); else -> listOf("Primary", "Thumb", "Backdrop", "Logo") }

        private fun filled(have: List<MetaImage>, kind: String) = slots(kind).map { t -> have.firstOrNull { it.type == t } ?: MetaImage(t, null) }

        fun genreNames(j: JsonElement): List<String> = ((j as? JsonObject)?.get("Items") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.text("Name")?.ifBlank { null } }

        fun images(j: JsonElement, base: String, id: String): List<MetaImage> = (j as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .filter { (it.prim("ImageIndex")?.intOrNull ?: 0) == 0 }
            .map { o -> val t = o.text("ImageType"); MetaImage(t, "$base/Items/$id/Images/$t?maxWidth=900&quality=90&tag=${o.text("ImageTag")}", o.prim("Width")?.intOrNull ?: 0, o.prim("Height")?.intOrNull ?: 0) }

        fun offers(j: JsonElement, type: String, still: Boolean): List<ImageOffer> = ((j as? JsonObject)?.get("Images") as? JsonArray).orEmpty().mapNotNull { x ->
            val o = x as? JsonObject ?: return@mapNotNull null
            val u = o.text("Url").ifBlank { return@mapNotNull null }
            ImageOffer(u, o.text("ThumbnailUrl").ifBlank { preview(u, type, still) }, o.prim("Width")?.intOrNull ?: 0, o.prim("Height")?.intOrNull ?: 0, o.text("Language").ifBlank { null }, o.text("ProviderName"))
        }

        private fun JsonObject.prim(k: String) = this[k] as? JsonPrimitive
        private fun JsonObject.text(k: String) = prim(k)?.contentOrNull.orEmpty()
        private fun JsonObject.list(k: String) = (this[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

        fun read(j: JsonObject): MetaEdit {
            return MetaEdit(
                title = j.text("Name"),
                year = j.prim("ProductionYear")?.intOrNull?.toString().orEmpty(),
                date = j.text("PremiereDate").take(10).let { d -> runCatching { LocalDate.parse(d) }.getOrNull() }?.let(::german).orEmpty(),
                overview = j.text("Overview"), genres = j.list("Genres"),
                fsk = j.text("OfficialRating"), score = j.prim("CommunityRating")?.contentOrNull?.toDoubleOrNull()?.let { "%.1f".format(java.util.Locale.GERMANY, it).removeSuffix(",0") }.orEmpty(),
                status = j.text("Status"),
                season = j.prim("ParentIndexNumber")?.intOrNull?.toString().orEmpty(), episode = j.prim("IndexNumber")?.intOrNull?.toString().orEmpty(),
                locked = j.list("LockedFields").toSet(),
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
        fun apply(j: JsonObject, old: MetaEdit, new: MetaEdit): JsonObject {
            val m = j.toMutableMap()
            val changed = LinkedHashSet<String>()
            fun <T> on(get: (MetaEdit) -> T, lock: String? = null, put: (T) -> Unit) { val v = get(new); if (v != get(old)) { put(v); lock?.let { changed += it } } }
            fun str(s: String): JsonElement = s.trim().let { if (it.isEmpty()) JsonNull else JsonPrimitive(it) }
            fun arr(l: List<String>) = JsonArray(l.map { JsonPrimitive(it) })
            on({ it.title }, "Name") { m["Name"] = str(it) }
            on({ it.year }) { m["ProductionYear"] = it.trim().toIntOrNull()?.let { n -> JsonPrimitive(n) } ?: JsonNull }
            on({ it.date }) { m["PremiereDate"] = dateOf(it)?.let { d -> JsonPrimitive("${d}T00:00:00.0000000Z") } ?: JsonNull }
            on({ it.overview }, "Overview") { m["Overview"] = str(it) }
            on({ it.genres }, "Genres") { m["Genres"] = arr(it) }
            on({ it.fsk }, "OfficialRating") { m["OfficialRating"] = str(it) }
            on({ it.score }) { m["CommunityRating"] = scoreOf(it)?.let { n -> JsonPrimitive(n) } ?: JsonNull }
            on({ it.status }) { m["Status"] = str(it) }
            on({ it.season }) { m["ParentIndexNumber"] = it.trim().toIntOrNull()?.let { n -> JsonPrimitive(n) } ?: JsonNull }
            on({ it.episode }) { m["IndexNumber"] = it.trim().toIntOrNull()?.let { n -> JsonPrimitive(n) } ?: JsonNull }
            // diese setzt der Server ohne Rückfrage voraus: fehlt eines, bricht er ab oder leert es
            if (m["ProviderIds"] !is JsonObject) m["ProviderIds"] = JsonObject(emptyMap())
            listOf("Genres", "Tags").forEach { k -> if (m[k] !is JsonArray) m[k] = JsonArray(emptyList()) }
            // frisch vom Server gelesene Sperren behalten, nur die hier umgeschalteten ändern
            val locks = (j.list("LockedFields").toSet() + (new.locked - old.locked) - (old.locked - new.locked)) + changed
            m["LockedFields"] = arr(locks.toList())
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
