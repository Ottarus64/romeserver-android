package at.romeserver.nativ.data

import androidx.compose.runtime.Immutable
import at.romeserver.nativ.AppGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import org.jellyfin.sdk.api.client.extensions.packageApi
import org.jellyfin.sdk.api.client.extensions.pluginsApi
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.model.api.MessageCommand
import org.jellyfin.sdk.model.api.PluginStatus
import java.io.InputStream
import java.time.LocalDate
import java.time.ZoneOffset

// ---------------------------------------------------------------------------------------------------------------------
// Verwaltung, zweiter Teil: Plugins, Intro-Videos (Plugin „Local Intros“), Server-Einstellungen, Sicherungen

/** state: „an“, „aus“, „neustart“ (gilt nach dem Neustart), „weg“ (wird beim Neustart entfernt), „fehler“ */
@Immutable data class PluginUi(
    val id: String, val name: String, val version: String, val text: String?, val state: String, val canRemove: Boolean,
    /** neuere Version im Katalog */
    val update: String? = null,
)

@Immutable data class CatalogUi(val id: String, val name: String, val text: String?, val category: String, val version: String, val source: String?)

/** art: genre · studio · tag · zeit (dann from/to) */
@Immutable data class IntroRule(val art: String, val value: String = "", val from: LocalDate? = null, val to: LocalDate? = null)

@Immutable data class IntroUi(
    val id: String, val name: String,
    /** läuft vor allem, wofür keine Regel gilt (bei mehreren entscheidet der Zufall) */
    val standard: Boolean, val rules: List<IntroRule> = emptyList(), val file: String? = null, val size: Long? = null,
)

/** was der Vermittler mit dem Intro-Ordner kann; hint = warum Hochladen (noch) nicht geht */
@Immutable data class IntroStore(val ready: Boolean, val free: Long? = null, val max: Long = 0, val hint: String? = null)

@Immutable data class IntrosUi(val plugin: String, val path: String, val videos: List<IntroUi>, val store: IntroStore, val genres: List<String> = emptyList())

@Immutable data class BackupUi(val at: Long?, val version: String, val path: String, val parts: String)

@Serializable data class RsIntroFile(val name: String = "", val groesse: Long = 0, val wann: Long = 0)
@Serializable data class RsIntros(val dateien: List<RsIntroFile> = emptyList(), val frei: Long? = null, val schreiben: Boolean = true, val max: Long = 0)

/** Hochladen läuft weiter, auch wenn man die Seite verlässt */
@Immutable data class IntroUpload(val name: String, val sent: Long = 0, val total: Long = 0, val done: Boolean = false, val err: String? = null) {
    val running get() = !done && err == null
}

class ServerRepo(private val graph: AppGraph) {
    private val admin get() = graph.admin
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private suspend fun raw(method: String, path: String, body: String? = null, slow: Boolean = false): String {
        val s = graph.sessions.session.value ?: throw AdminException("Nicht angemeldet")
        return graph.repo.raw(s, method, path, body, slow)
    }

    // ---- Plugins ------------------------------------------------------------------------------------------------------

    suspend fun plugins(): List<PluginUi> = admin.call {
        // dieselbe Kennung kann doppelt vorkommen (alte und neue Version bis zum Neustart) – die neueste zeigen
        admin.api().pluginsApi.getPlugins().content.filter { it.status != PluginStatus.SUPERSEDED && it.status != PluginStatus.SUPERCEDED }
            .groupBy { it.id }.values.map { l -> l.maxWith { a, b -> compareVersions(a.version, b.version) } }
            .map { p ->
                PluginUi(
                    p.id.toString(), p.name, p.version, p.description.ifBlank { null },
                    when (p.status) {
                        PluginStatus.ACTIVE -> "an"; PluginStatus.DISABLED -> "aus"; PluginStatus.RESTART -> "neustart"; PluginStatus.DELETED -> "weg"
                        else -> "fehler"
                    },
                    p.canUninstall,
                )
            }.sortedBy { it.name.lowercase() }
    }

    /** installierte mit Hinweis auf neuere Versionen, dazu der Katalog der übrigen */
    suspend fun catalog(have: List<PluginUi>): Pair<List<PluginUi>, List<CatalogUi>> = admin.call {
        val all = admin.api().packageApi.getPackages().content
        fun key(id: String) = id.replace("-", "").lowercase()
        val byId = all.associateBy { key(it.guid.toString()) }
        val mine = have.map { p ->
            val best = byId[key(p.id)]?.versions?.maxWithOrNull { a, b -> compareVersions(a.version, b.version) }?.version
            p.copy(update = best?.takeIf { compareVersions(it, p.version) > 0 && p.state != "weg" })
        }
        val ids = have.map { key(it.id) }.toSet()
        mine to all.filter { key(it.guid.toString()) !in ids && it.versions.isNotEmpty() }.map { p ->
            val v = p.versions.maxWith { a, b -> compareVersions(a.version, b.version) }
            CatalogUi(p.guid.toString(), p.name, (p.overview.ifBlank { p.description }).ifBlank { null }, p.category, v.version, v.repositoryName.ifBlank { null })
        }.distinctBy { it.id }.sortedBy { it.name.lowercase() }
    }

    suspend fun install(id: String, name: String, version: String) = admin.call {
        admin.api().packageApi.installPackage(name, AdminRepo.uuid(id.replace("-", "")), version, null); Unit
    }

    suspend fun setPlugin(p: PluginUi, on: Boolean) = admin.call {
        val id = AdminRepo.uuid(p.id.replace("-", ""))
        if (on) admin.api().pluginsApi.enablePlugin(id, p.version) else admin.api().pluginsApi.disablePlugin(id, p.version)
        Unit
    }

    suspend fun removePlugin(p: PluginUi) = admin.call { admin.api().pluginsApi.uninstallPluginByVersion(AdminRepo.uuid(p.id.replace("-", "")), p.version); Unit }

    // ---- Intro-Videos (Plugin „Local Intros“) ---------------------------------------------------------------------------

    /** Kennung des Plugins, wenn es da ist und läuft */
    fun introPlugin(l: List<PluginUi>): PluginUi? = l.firstOrNull { it.id.replace("-", "").equals(INTROS, true) } ?: l.firstOrNull { it.name.equals("Local Intros", true) }

    private suspend fun config(plugin: String): JsonObject = json.parseToJsonElement(raw("GET", "/Plugins/$plugin/Configuration")) as? JsonObject ?: throw AdminException("Das Plugin liefert keine Einstellungen")

    suspend fun intros(): IntrosUi = admin.call {
        val p = introPlugin(plugins()) ?: throw AdminException("Das Plugin „Local Intros“ ist nicht installiert")
        coroutineScope {
            val files = async { store() }
            val genres = async { graph.sessions.session.value?.let { s -> runCatching { graph.repo.randomGenres(s, "lib") }.getOrNull() }.orEmpty() }
            val cfg = config(p.id)
            val (st, l) = files.await()
            parseIntros(p.id, cfg, l, st, genres.await())
        }
    }

    private suspend fun store(): Pair<IntroStore, List<RsIntroFile>> {
        val me = graph.rs.me.value
        if (me == null) return IntroStore(false, hint = "Der Romeserver-Vermittler ist nicht erreichbar.") to emptyList()
        if (me.v < 11) return IntroStore(false, hint = "Dafür braucht es den Vermittler ab 0.14.0 (rs-api.js aktualisieren).") to emptyList()
        if (!me.intros) return IntroStore(false, hint = "Der Intro-Ordner ist im Vermittler noch nicht freigegeben (INTROS_DIR).") to emptyList()
        return try {
            val r = graph.rs.get<RsIntros>("/intros")
            IntroStore(r.schreiben, r.frei, r.max, if (r.schreiben) null else "Der Vermittler darf im Intro-Ordner nicht schreiben (Freigabe ist nur lesend).") to r.dateien
        } catch (e: CancellationException) { throw e } catch (e: Exception) { IntroStore(false, hint = e.message) to emptyList() }
    }

    /** Einstellungen immer frisch holen, nur das Nötige ändern, alles andere unberührt zurückschreiben */
    private suspend fun edit(plugin: String, f: (MutableMap<String, JsonElement>) -> Unit) = admin.call {
        val m = config(plugin).toMutableMap()
        if (m.keys.none { it in setOf("DefaultLocalVideos", "DetectedLocalVideos", "Local") }) throw AdminException("Unbekannte Fassung des Plugins – bitte im Dashboard ändern")
        f(m)
        raw("POST", "/Plugins/$plugin/Configuration", JsonObject(m).toString()); Unit
    }

    suspend fun introStandard(plugin: String, id: String, on: Boolean) = edit(plugin) { m -> setStandard(m, id, on) }
    suspend fun introAddRule(plugin: String, id: String, r: IntroRule) = edit(plugin) { m -> addRule(m, id, r) }
    suspend fun introRemoveRule(plugin: String, id: String, r: IntroRule) = edit(plugin) { m -> removeRule(m, id, r) }

    /** Ordner neu einlesen (das Plugin merkt sich neue Dateien und vergisst gelöschte) */
    suspend fun introRescan() = admin.call { raw("POST", "/LocalIntros/LoadIntros", "", slow = true); Unit }

    suspend fun introDelete(plugin: String, v: IntroUi) {
        val f = v.file ?: throw AdminException("Datei nicht gefunden")
        admin.call { graph.rs.raw("DELETE", "/intros?name=" + java.net.URLEncoder.encode(f, "UTF-8")); Unit }
        // das Plugin räumt seine Liste beim Einlesen nicht selbst auf – ein toter Eintrag verhinderte sonst jedes Intro
        edit(plugin) { m -> forget(m, v.id) }
        runCatching { introRescan() }
    }

    private val _upload = MutableStateFlow<IntroUpload?>(null)
    val upload: StateFlow<IntroUpload?> = _upload
    private var job: kotlinx.coroutines.Job? = null

    fun uploadIntro(name: String, size: Long, open: () -> InputStream) {
        if (_upload.value?.running == true) return
        val clean = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trimStart('.').ifEmpty { "Intro.mp4" }
        _upload.value = IntroUpload(clean, 0, size)
        job = graph.scope.launch {
            var last = 0L
            try {
                graph.rs.upload("/intros?name=" + java.net.URLEncoder.encode(clean, "UTF-8"), size, open) { n ->
                    // höchstens zehnmal je Sekunde melden
                    val now = System.currentTimeMillis()
                    if (now - last > 100 || n == size) { last = now; _upload.value = _upload.value?.copy(sent = n) }
                }
                introRescan()
                _upload.value = _upload.value?.copy(done = true)
            } catch (e: CancellationException) { _upload.value = null; throw e } catch (e: Exception) {
                _upload.value = _upload.value?.copy(err = e.message ?: "Hochladen nicht möglich")
            }
        }
    }

    fun cancelUpload() { job?.cancel(); _upload.value = null }
    fun clearUpload() { if (_upload.value?.running != true) _upload.value = null }

    // ---- Server-Einstellungen --------------------------------------------------------------------------------------------

    /** general = Allgemeines, encoding = Umwandeln */
    suspend fun settings(): Pair<JsonObject, JsonObject> = admin.call {
        coroutineScope {
            val g = async { json.parseToJsonElement(raw("GET", GENERAL)) as JsonObject }
            val e = async { json.parseToJsonElement(raw("GET", ENCODING)) as JsonObject }
            g.await() to e.await()
        }
    }

    /** einen Wert ändern: frisch holen, ersetzen, ganz zurückschreiben (Jellyfin nimmt nur die ganze Einstellung an) */
    suspend fun set(path: String, key: String, value: JsonPrimitive): JsonObject = admin.call {
        val o = json.parseToJsonElement(raw("GET", path)) as JsonObject
        if (key !in o) throw AdminException("Diese Einstellung kennt dein Jellyfin nicht")
        val n = JsonObject(o + (key to value))
        raw("POST", path, n.toString())
        n
    }

    // ---- Sicherungen -----------------------------------------------------------------------------------------------------

    suspend fun backups(): List<BackupUi> = admin.call {
        (json.parseToJsonElement(raw("GET", "/Backup")) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { b ->
            val o = b["Options"] as? JsonObject
            fun has(k: String) = (o?.get(k) as? JsonPrimitive)?.booleanOrNull == true
            BackupUi(
                b.text("DateCreated")?.let { d -> runCatching { java.time.OffsetDateTime.parse(d).toInstant().toEpochMilli() }.getOrNull() ?: runCatching { java.time.LocalDateTime.parse(d).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull() },
                b.text("ServerVersion").orEmpty(), b.text("Path").orEmpty(),
                listOfNotNull(if (has("Database")) "Datenbank" else null, if (has("Metadata")) "Bilder und Angaben" else null, if (has("Subtitles")) "Untertitel" else null, if (has("Trickplay")) "Vorschaubilder" else null).joinToString(", "),
            )
        }.sortedByDescending { it.at ?: 0 }
    }

    /** Datenbank (Benutzer, Gesehen-Stände, Einstellungen); mit Bildern und Angaben dauert es länger und braucht Platz */
    suspend fun backup(full: Boolean) = admin.call {
        raw("POST", "/Backup/Create", """{"Metadata":$full,"Trickplay":false,"Subtitles":$full,"Database":true}""", slow = true); Unit
    }

    // ---- Nachricht an alle ------------------------------------------------------------------------------------------------

    /** an jedes verbundene Gerät, das Nachrichten anzeigen kann; gibt zurück, wie viele es waren */
    suspend fun messageAll(text: String): Int = admin.call {
        val l = admin.api().sessionApi.getSessions(activeWithinSeconds = 960).content.filter { it.isActive && it.supportsRemoteControl && it.id != null }
        l.count { s -> runCatching { admin.api().sessionApi.sendMessageCommand(s.id!!, MessageCommand(header = "Romeserver", text = text, timeoutMs = 12_000)) }.isSuccess }
    }

    companion object {
        const val INTROS = "07d8679501f24d22b174cdc6056c3e7c"
        const val GENERAL = "/System/Configuration"
        const val ENCODING = "/System/Configuration/encoding"

        private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
        private fun key(id: String?) = id.orEmpty().replace("-", "").lowercase()
        private fun MutableMap<String, JsonElement>.list(k: String): List<JsonElement> = (this[k] as? JsonArray).orEmpty()

        /** Regel-Listen des Plugins: Name der Liste und des Feldes darin */
        private val LISTS = mapOf("genre" to ("GenreIntros" to "GenreName"), "studio" to ("StudioIntros" to "StudioName"), "tag" to ("TagIntros" to "TagName"), "zeit" to ("CurrentDateIntros" to ""))

        /** so benennt das Plugin ein Video nach seiner Datei */
        internal fun titleOf(file: String): String = file.substringBeforeLast('.')
            .replace("jellyfin", "", true).replace("pre-roll", "", true).replace('_', ' ').replace('-', ' ').trim()

        private fun ruleOf(art: String, o: JsonObject): IntroRule =
            if (art == "zeit") IntroRule(art, from = date(o.text("DateStart")), to = date(o.text("DateEnd"))) else IntroRule(art, o.text(LISTS.getValue(art).second).orEmpty())

        private fun date(s: String?): LocalDate? = s?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        internal fun parseIntros(plugin: String, cfg: JsonObject, files: List<RsIntroFile>, store: IntroStore, genres: List<String> = emptyList()): IntrosUi {
            val m = cfg.toMutableMap()
            val std = m.list("DefaultLocalVideos").map { key((it as? JsonPrimitive)?.contentOrNull) }.toSet()
            val rules = HashMap<String, MutableList<IntroRule>>()
            LISTS.forEach { (art, n) -> m.list(n.first).forEach { e -> (e as? JsonObject)?.let { o -> rules.getOrPut(key(o.text("IntroId"))) { mutableListOf() } += ruleOf(art, o) } } }
            val byTitle = files.groupBy { titleOf(it.name).lowercase() }
            val videos = m.list("DetectedLocalVideos").mapNotNull { it as? JsonObject }.map { v ->
                val id = v.text("ItemId").orEmpty(); val name = v.text("Name").orEmpty()
                // nur eindeutig zuordnen – sonst löschte man womöglich die falsche Datei
                val f = byTitle[name.lowercase()]?.singleOrNull()
                IntroUi(id, name.ifBlank { "Ohne Namen" }, key(id) in std, rules[key(id)].orEmpty(), f?.name, f?.groesse)
            }.distinctBy { key(it.id) }.sortedBy { it.name.lowercase() }
            return IntrosUi(plugin, cfg.text("Local").orEmpty(), videos, store, genres)
        }

        internal fun setStandard(m: MutableMap<String, JsonElement>, id: String, on: Boolean) {
            val rest = m.list("DefaultLocalVideos").filter { key((it as? JsonPrimitive)?.contentOrNull) != key(id) }
            m["DefaultLocalVideos"] = JsonArray(if (on) rest + JsonPrimitive(id) else rest)
        }

        internal fun addRule(m: MutableMap<String, JsonElement>, id: String, r: IntroRule) {
            removeRule(m, id, r)
            val (list, field) = LISTS.getValue(r.art)
            val o = buildMap<String, JsonElement> {
                put("IntroId", JsonPrimitive(id))
                if (r.art == "zeit") { put("DateStart", JsonPrimitive("${r.from}T00:00:00")); put("DateEnd", JsonPrimitive("${r.to}T00:00:00")) } else put(field, JsonPrimitive(r.value))
                // ein Zeitraum (Weihnachten …) geht vor Genre, Studio und Stichwort
                put("Precedence", JsonPrimitive(if (r.art == "zeit") 2 else 1)); put("Prevalence", JsonPrimitive(1))
            }
            m[list] = JsonArray(m.list(list) + JsonObject(o))
        }

        internal fun removeRule(m: MutableMap<String, JsonElement>, id: String, r: IntroRule) {
            val list = LISTS.getValue(r.art).first
            m[list] = JsonArray(m.list(list).filterNot { e -> (e as? JsonObject)?.let { key(it.text("IntroId")) == key(id) && ruleOf(r.art, it) == r } == true })
        }

        internal fun forget(m: MutableMap<String, JsonElement>, id: String) {
            setStandard(m, id, false)
            LISTS.values.forEach { (l, _) -> m[l] = JsonArray(m.list(l).filterNot { key((it as? JsonObject)?.text("IntroId")) == key(id) }) }
            m["DetectedLocalVideos"] = JsonArray(m.list("DetectedLocalVideos").filterNot { key((it as? JsonObject)?.text("ItemId")) == key(id) })
        }

        /** 10.2 < 10.11 – Zahl für Zahl */
        fun compareVersions(a: String, b: String): Int {
            val x = a.split('.', '-').map { it.toIntOrNull() ?: 0 }; val y = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(x.size, y.size)) { val c = (x.getOrNull(i) ?: 0).compareTo(y.getOrNull(i) ?: 0); if (c != 0) return c }
            return 0
        }

        fun JsonObject.flag(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull == true
        fun JsonObject.num(k: String): Int = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
        fun JsonObject.str(k: String): String = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    }
}
