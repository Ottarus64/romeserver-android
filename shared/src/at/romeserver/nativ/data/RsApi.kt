package at.romeserver.nativ.data

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import androidx.compose.runtime.Immutable
import at.romeserver.nativ.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/*
 * Romeserver-Vermittler (rs-api): verbindet die App mit Seerr (Anfragen), SABnzbd, Sonarr und Radarr (Downloads).
 * Die API-Schlüssel der Dienste liegen nur dort (Docker-Container auf dem Server) – nie in der App. Angemeldet wird mit dem
 * Jellyfin-Token; was jemand darf, entscheidet der Vermittler (Rechteliste des Admins, Seerr-Rechte der Person).
 * Antworten sind auf Deutsch benannt (wie im Vermittler) – die Datenklassen hier übernehmen die Namen 1:1.
 */

@Serializable data class RsRechte(val downloads: String = "aus", val links: Boolean = false, val nzb: Boolean = false, val steuern: Boolean = false, val suchen: Boolean = false, val entfernen: Boolean = false,
    /** Angaben und Bilder von Titeln bearbeiten */
    val metadaten: Boolean = false,
)
@Serializable data class RsDienste(val sab: Boolean = false, val sonarr: Boolean = false, val radarr: Boolean = false, val seerr: Boolean = false)
@Immutable @Serializable
data class RsMe(
    val id: String = "", val name: String = "", val admin: Boolean = false, val rechte: RsRechte = RsRechte(), val v: Int = 0,
    val dienste: RsDienste = RsDienste(), val kategorien: List<String> = emptyList(),
    /** Intro-Ordner eingebunden und Admin (ab Schnittstelle 11) */
    val intros: Boolean = false,
)

/** Titel von Seerr (Karte): art „film“/„serie“, status leer = nicht angefragt */
@Immutable @Serializable
data class SeerrItem(
    val art: String = "film", val tmdb: Int = 0, val titel: String = "", val jahr: String? = null, val poster: String? = null, val hinter: String? = null,
    val status: String = "", val jf: String? = null, val bewertung: Double? = null, val stimmen: Int = 0, val beliebt: Double = 0.0,
    val genres: List<Int> = emptyList(), val text: String = "", val original: String? = null,
    /** Erscheinungstag „2027-03-14“ (Kinostart/Serienstart) – ab rs-api 0.12.1 */
    val datum: String? = null,
    /** Originalsprache („en“, „ja“ …) – ab rs-api 0.13.1 */
    val sprache: String? = null,
)
@Serializable data class SeerrPerson(val id: Int = 0, val name: String = "", val bild: String? = null)
@Serializable data class SeerrList(
    val ergebnisse: List<SeerrItem> = emptyList(), val personen: List<SeerrPerson> = emptyList(), val seiten: Int = 0, val seite: Int = 1,
    val sortierbar: Boolean = false, val aus: Boolean = false,
)
@Immutable @Serializable data class SeerrGenre(val id: Int = 0, val name: String = "", val bild: String? = null)
@Serializable data class SeerrGenres(val film: List<SeerrGenre> = emptyList(), val serie: List<SeerrGenre> = emptyList())
@Immutable @Serializable data class SeerrLogo(val id: Int = 0, val name: String = "", val logo: String? = null)
@Serializable data class SeerrSender(val sender: List<SeerrLogo> = emptyList(), val studios: List<SeerrLogo> = emptyList())

@Serializable data class RsVon(val name: String = "", val jf: String? = null)
@Immutable @Serializable
data class RsRequest(
    val id: Int = 0, val art: String = "film", val titel: String = "", val jahr: String? = null, val poster: String? = null, val hinter: String? = null,
    val eigen: Boolean = false, val status: String = "", val statusText: String = "", val erscheint: Long? = null, val staffeln: List<Int>? = null,
    val von: RsVon = RsVon(), val wann: Long? = null, val jfId: String? = null, val tmdb: Int? = null, val link: String? = null,
    /** Ladestand 0–100 (100 = wird gerade eingelesen); fehlt bei einem Vermittler ohne laden.js */
    val prozent: Int? = null,
)
@Serializable data class RsZahl(val alle: Int? = null, val wartet: Int? = null, val verarbeitung: Int? = null, val verfuegbar: Int? = null)
@Serializable data class RsRequests(
    val eintraege: List<RsRequest> = emptyList(), val seiten: Int = 0, val gesamt: Int = 0, val alle: Boolean = false, val entscheiden: Boolean = false,
    val verknuepft: Boolean = true, val zahl: RsZahl? = null, val aus: Boolean = false,
)

// ---- Titel (Seerr) ----
@Serializable data class SeerrSeason(val nr: Int = 0, val name: String = "", val folgen: Int = 0, val jahr: String? = null, val poster: String? = null, val st: String = "", val st4k: String = "")
@Serializable data class SeerrCast(val id: Int = 0, val name: String = "", val rolle: String = "", val bild: String? = null)
@Serializable data class SeerrRt(val kritik: Int? = null, val publikum: Int? = null, val frisch: Boolean = true, val url: String? = null)
@Serializable data class SeerrImdb(val wert: Double? = null, val url: String? = null)
@Serializable data class SeerrRatings(val tmdb: Double? = null, val tmdbAnz: Int = 0, val rt: SeerrRt? = null, val imdb: SeerrImdb? = null)
@Serializable data class SeerrNext(val datum: String? = null, val s: Int? = null, val e: Int? = null)
@Serializable data class SeerrProvider(val name: String = "", val logo: String? = null)
@Serializable data class SeerrArr(val dienst: String = "", val link: String? = null, val suchen: Boolean = false, val entfernen: Boolean = false, val vorhanden: Boolean = false, val ueberwacht: Boolean = false, val fehlend: Int? = null, val gefunden: Boolean = true)
@Serializable data class SeerrTitleReq(
    val id: Int = 0, val status: String = "", val von: String = "", val eigen: Boolean = false, val wann: Long? = null, val vierk: Boolean = false,
    val staffeln: List<Int> = emptyList(), val darfLoeschen: Boolean = false, val darfEntscheiden: Boolean = false,
)
@Serializable data class SeerrDarf(val anfragen: Boolean = false, val vierk: Boolean = false, val verwalten: Boolean = false, val erweitert: Boolean = false, val melden: Boolean = false, val admin: Boolean = false)
@Serializable data class SeerrQuota(val limit: Int = 0, val rest: Int = 0, val tage: Int? = null)
@Immutable @Serializable
data class SeerrTitle(
    val art: String = "film", val tmdb: Int = 0, val titel: String = "", val original: String = "", val jahr: String? = null, val laufzeit: Int? = null,
    val genres: List<String> = emptyList(), val text: String = "", val poster: String? = null, val hinter: String? = null, val hinterGross: String? = null,
    val tagline: String = "", val fsk: String? = null, val bewertung: Double? = null, val bewertungen: SeerrRatings = SeerrRatings(),
    val status: String = "", val status4k: String = "", val jf: String? = null, val medienId: Int? = null, val laeuft: Boolean? = null,
    val staffeln: List<SeerrSeason>? = null, val besetzung: List<SeerrCast> = emptyList(), val regie: List<String> = emptyList(), val regiePersonen: List<SeerrCast> = emptyList(),
    val studio: List<String> = emptyList(), val erschienen: String? = null, val kino: String? = null, val digital: String? = null,
    val naechste: SeerrNext? = null, val zustand: String? = null, val folgen: Int? = null, val anbieter: List<SeerrProvider> = emptyList(),
    val trailer: String? = null, val arr: SeerrArr? = null, val anfragen: List<SeerrTitleReq> = emptyList(), val verknuepft: Boolean = false,
    val darf: SeerrDarf = SeerrDarf(), val auto: Boolean = false, val auto4k: Boolean = false, val kontingent: SeerrQuota? = null,
    val imdb: String? = null, val tvdb: Int? = null, val sammlung: SeerrCollRef? = null, val seerr: String? = null, val probleme: Int? = null,
    /** Schlagworte (TMDB, Englisch) – daran erkennt „Für dich“ Themen */
    val schlagworte: List<SeerrNamed> = emptyList(),
)
@Serializable data class SeerrCollRef(val id: Int = 0, val name: String = "", val poster: String? = null, val hinter: String? = null)

// Staffel, Person, Sammlung
@Immutable @Serializable
data class SeerrEpisode(val nr: Int = 0, val name: String = "", val datum: String? = null, val text: String = "", val bild: String? = null, val laenge: Int? = null, val wert: Double? = null)
@Serializable data class SeerrSeasonInfo(val nr: Int = 0, val name: String = "", val text: String = "", val poster: String? = null, val folgen: List<SeerrEpisode> = emptyList())
@Immutable @Serializable
data class SeerrRole(
    val art: String = "film", val tmdb: Int = 0, val titel: String = "", val jahr: String? = null, val poster: String? = null, val hinter: String? = null,
    val status: String = "", val jf: String? = null, val bewertung: Double? = null, val stimmen: Int = 0, val beliebt: Double = 0.0, val rolle: String = "",
    val datum: String? = null, val genres: List<Int> = emptyList(), val jobs: List<String> = emptyList(), val sprache: String? = null, val original: String? = null,
) { fun item() = SeerrItem(art, tmdb, titel, jahr, poster, hinter, status, jf, bewertung, stimmen, beliebt, original = original, sprache = sprache) }
@Serializable
data class SeerrPersonInfo(
    val id: Int = 0, val name: String = "", val bio: String = "", val bild: String? = null, val geboren: String? = null, val gestorben: String? = null,
    val ort: String? = null, val bereich: String? = null, val imdb: String? = null, val rollen: List<SeerrRole> = emptyList(),
    /** vollständig und mit Aufgaben (rs-api mit personen.js); leer = ältere rs-api, dann gilt „rollen“ */
    val werke: List<SeerrRole> = emptyList(),
)
@Serializable data class SeerrCollection(val id: Int = 0, val name: String = "", val text: String = "", val poster: String? = null, val hinter: String? = null, val teile: List<SeerrItem> = emptyList())

// Erweiterte Anfrage
@Serializable data class SeerrNamed(val id: Int = 0, val name: String = "")
@Serializable data class SeerrFolder(val pfad: String = "", val frei: Long? = null)
@Serializable data class SeerrServer(
    val id: Int = 0, val name: String = "", val standard: Boolean = false, val profil: Int? = null, val ordner: String? = null, val sprache: Int? = null,
    val tags: List<SeerrNamed> = emptyList(), val standardTags: List<Int> = emptyList(), val profile: List<SeerrNamed> = emptyList(),
    val ordnerListe: List<SeerrFolder> = emptyList(), val sprachen: List<SeerrNamed>? = null,
)
@Serializable data class SeerrOptions(val server: List<SeerrServer> = emptyList(), val personen: List<SeerrNamed>? = null)
@Serializable data class RsOk(val ok: Boolean = false, val id: Int? = null, val status: String? = null, val ids: List<String> = emptyList())

// ---- Downloads ----
@Immutable @Serializable
data class DlEntry(
    val id: String = "", val quelle: String = "sab", val titel: String = "", val unter: String = "", val art: String = "datei", val poster: String? = null,
    val tmdb: Int? = null, val link: String? = null, val datei: String = "", val zustand: String = "wartet", val prozent: Double = 0.0,
    val groesse: Long = 0, val rest: Long = 0, val eta: Long? = null, val kat: String = "", val eigen: Boolean = false, val meldung: String? = null,
    val wann: Long? = null,
)
@Serializable data class DlDarf(val steuern: Boolean = false, val alleSteuern: Boolean = false, val nzb: Boolean = false)
@Immutable @Serializable
data class RsDownloads(
    val zeit: Long = 0, val fehler: List<String> = emptyList(), val tempo: Long = 0, val pausiert: Boolean = false, val frei: Long? = null,
    val eintraege: List<DlEntry> = emptyList(), val verlauf: List<DlEntry> = emptyList(), val darf: DlDarf = DlDarf(),
)

// ---- Rechte (Admin) ----
/** Anfrage-Rechte einer Person – liegen in Seerr (da = hat dort ein Konto; seerrAdmin = dort Admin, nicht änderbar) */
@Serializable data class RsAnfrageRechte(
    val da: Boolean = false, val seerrAdmin: Boolean = false,
    val anfragen: Boolean = false, val vierk: Boolean = false, val auto: Boolean = false, val verwalten: Boolean = false,
)
@Serializable data class RsPerson(
    val id: String = "", val name: String = "", val admin: Boolean = false, val bild: String? = null, val eigen: Boolean = false,
    val rechte: RsRechte = RsRechte(), val anfragen: RsAnfrageRechte? = null,
)
/** seerr: null = Vermittler kennt Anfrage-Rechte noch nicht (vor Schnittstelle 8), false = kein Seerr eingerichtet */
@Serializable data class RsRights(val standard: RsRechte = RsRechte(), val personen: List<RsPerson> = emptyList(), val seerr: Boolean? = null,
    /** was dieser Vermittler zusätzlich kann, z. B. „metadaten“ (dann ist auch der Jellyfin-Schlüssel eingetragen) */
    val kann: List<String> = emptyList(),
)

/** Fehler des Vermittlers (status 0 = nicht erreichbar) – message ist schon für Menschen formuliert */
class RsError(val status: Int, message: String) : IOException(message)

class RsApi(private val graph: AppGraph) {
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; isLenient = true }
    // gemeinsamer Pool: nach einem Netzwechsel keine toten Verbindungen zum Vermittler
    private val http = OkHttpClient.Builder().connectionPool(graph.conn.pool)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()
    private val prefs = graph.platform.prefs("rs-api")

    private val _me = MutableStateFlow<RsMe?>(runCatching { prefs.getString("me", null)?.let { json.decodeFromString<RsMe>(it) } }.getOrNull())
    /** wer man beim Vermittler ist und was man darf (zuletzt bekannt, sofort da) */
    val me: StateFlow<RsMe?> = _me
    /** Vermittler zuletzt nicht erreichbar */
    val down = MutableStateFlow(false)

    /**
     * Adresse: eingetragen (Einstellungen) oder automatisch – derselbe Rechner wie Jellyfin auf dem gerade gültigen Weg
     * (Heimnetz/Tailscale), Port 8099 (wie in der bisherigen App).
     */
    fun base(): String? {
        prefs.getString(urlKey(), null)?.trim()?.trimEnd('/')?.takeIf { it.startsWith("http") }?.let { return it }
        val jf = graph.conn.current() ?: graph.sessions.session.value?.server ?: return null
        val u = runCatching { java.net.URI(jf) }.getOrNull() ?: return null
        val host = u.host ?: return null
        val h = if (host.contains(':')) "[$host]" else host
        return "${u.scheme ?: "http"}://$h:8099"
    }

    var override: String
        get() = prefs.getString(urlKey(), "") ?: ""
        set(v) { prefs.edit().putString(urlKey(), v.trim()).apply() }

    /**
     * Eingetragene Adresse gilt je Server (zweiter Server → eigener Vermittler). Die bisherige gemeinsame Eintragung gehört
     * dem ersten Server, der danach fragt.
     */
    private fun urlKey(): String {
        val srv = graph.sessions.session.value?.server?.trimEnd('/') ?: return "url"
        val k = "url@$srv"
        if (!prefs.contains(k) && prefs.contains("url") && !prefs.getBoolean("url-vergeben", false)) {
            prefs.edit().putString(k, prefs.getString("url", "")).putBoolean("url-vergeben", true).apply()
        }
        return k
    }

    private fun auth(): String = "MediaBrowser Token=\"${graph.sessions.session.value?.token.orEmpty()}\""

    /** roh: Antwort als Text; wirft RsError mit verständlicher Meldung */
    suspend fun raw(method: String, path: String, body: String? = null, bytes: ByteArray? = null, mime: String = "application/json"): String = withContext(Dispatchers.IO) {
        val b = base() ?: throw RsError(0, "Kein Server")
        val rb = when {
            bytes != null -> bytes.toRequestBody(mime.toMediaType())
            body != null -> body.toRequestBody("application/json".toMediaType())
            method == "POST" || method == "PUT" -> ByteArray(0).toRequestBody(null)
            else -> null
        }
        val req = Request.Builder().url(b + path).header("Authorization", auth()).method(method, rb).build()
        val resp = try { http.newCall(req).execute() } catch (e: IOException) {
            down.value = true
            throw RsError(0, "Der Romeserver-Vermittler ist gerade nicht erreichbar")
        }
        down.value = false
        resp.use { r ->
            val t = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val msg = runCatching { json.parseToJsonElement(t).let { (it as? kotlinx.serialization.json.JsonObject)?.get("fehler")?.toString()?.trim('"') } }.getOrNull()
                throw RsError(r.code, msg ?: "Fehler ${r.code}")
            }
            t
        }
    }

    /** große Datei Stück für Stück schicken (nie ganz im Speicher); [onSent] meldet die Bytes; abbrechbar */
    suspend fun upload(path: String, size: Long, open: () -> java.io.InputStream, onSent: (Long) -> Unit) {
        val b = base() ?: throw RsError(0, "Kein Server")
        val body = object : okhttp3.RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = if (size > 0) size else -1L
            override fun isOneShot() = true
            override fun writeTo(sink: okio.BufferedSink) {
                open().use { src ->
                    val buf = ByteArray(128 * 1024); var n = 0L
                    while (true) { val k = src.read(buf); if (k < 0) break; sink.write(buf, 0, k); n += k; onSent(n) }
                }
            }
        }
        val big = http.newBuilder().writeTimeout(90, TimeUnit.SECONDS).readTimeout(5, TimeUnit.MINUTES).build()
        val call = big.newCall(Request.Builder().url(b + path).header("Authorization", auth()).post(body).build())
        kotlinx.coroutines.coroutineScope {
            val watch = launch { try { kotlinx.coroutines.awaitCancellation() } finally { call.cancel() } }
            try {
                withContext(Dispatchers.IO) {
                    val resp = try { call.execute() } catch (e: IOException) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        throw RsError(0, "Hochladen abgebrochen – Verbindung zum Server verloren")
                    }
                    resp.use { r ->
                        val t = r.body?.string().orEmpty()
                        if (!r.isSuccessful) throw RsError(r.code, runCatching { (json.parseToJsonElement(t) as kotlinx.serialization.json.JsonObject)["fehler"]?.toString()?.trim('"') }.getOrNull() ?: "Fehler ${r.code}")
                    }
                }
            } finally { watch.cancel() }
        }
    }

    suspend inline fun <reified T> get(path: String): T = json.decodeFromString(raw("GET", path).also { remember(path, it) })
    suspend inline fun <reified T> send(method: String, path: String, body: Any? = null): T =
        json.decodeFromString(raw(method, path, body?.let { encode(it) }).ifBlank { "{}" })

    /** Körper als JSON (Map/List/Grundwerte – ohne eigene Klassen) */
    fun encode(v: Any?): String = when (v) {
        null -> "null"
        is String -> kotlinx.serialization.json.JsonPrimitive(v).toString()
        is Number, is Boolean -> v.toString()
        is Map<*, *> -> v.entries.joinToString(",", "{", "}") { (k, x) -> kotlinx.serialization.json.JsonPrimitive(k.toString()).toString() + ":" + encode(x) }
        is Iterable<*> -> v.joinToString(",", "[", "]") { encode(it) }
        is RsRechte -> json.encodeToString(RsRechte.serializer(), v)
        else -> kotlinx.serialization.json.JsonPrimitive(v.toString()).toString()
    }

    // ---- Zwischenspeicher: zuletzt Gesehenes sofort zeigen (auch nach dem Neustart), still erneuern ----
    private val mem = HashMap<String, Pair<Long, String>>()
    private val disk = graph.platform.prefs("rs-api-cache")
    private val keep = Regex("^/(anfragen\\?filter=alle&seite=1|seerr/entdecken\\?liste=(trending|trending&seite=2|kino|tvbald|filme|serien|(filme|serien)&sort=bewertung(&seite=[234])?)|seerr/genres|seerr/sender|downloads)$")

    // Titelseiten, Ähnliches, Sammlungen, Personen: als kleine Dateien (zu groß für die Einstellungen) – einmal Besuchtes
    // steht so auch nach dem Neustart sofort da und wird still erneuert
    private val pages = java.io.File(graph.platform.cacheDir, "rs-seiten")
    private val pageKeep = Regex("^/seerr/(titel|aehnlich|sammlung|person)/.+")
    private var writes = 0
    private fun pageFile(path: String) = java.io.File(pages, path.trim('/').replace(Regex("[^A-Za-z0-9]"), "_"))

    fun remember(path: String, raw: String) {
        if (pageKeep.matches(path)) graph.scope.launch(Dispatchers.IO) {
            runCatching {
                pages.mkdirs()
                val f = pageFile(path); val tmp = java.io.File(pages, f.name + ".neu"); tmp.writeText(raw); tmp.renameTo(f)
                if (writes++ % 40 == 0) pages.listFiles()?.sortedByDescending { it.lastModified() }?.drop(500)?.forEach { it.delete() }
            }
        }
        synchronized(mem) { mem[path] = System.currentTimeMillis() to raw }
        if (keep.matches(path)) disk.edit().putString(path, raw).putLong("$path@t", System.currentTimeMillis()).apply()
    }

    /** gemerkte Antwort (und wie alt sie ist) – null, wenn es keine gibt */
    inline fun <reified T> peek(path: String): Pair<T, Long>? {
        val (t, s) = peekRaw(path) ?: return null
        return runCatching { json.decodeFromString<T>(s) }.getOrNull()?.let { it to (System.currentTimeMillis() - t) }
    }

    /** ändert sich kaum (Empfehlungslisten, Personen): Gemerktes nehmen, solange es jünger als [age] ist */
    suspend inline fun <reified T> kept(path: String, age: Long): T = peek<T>(path)?.takeIf { it.second < age }?.first ?: get(path)

    fun peekRaw(path: String): Pair<Long, String>? =
        synchronized(mem) { mem[path] } ?: disk.getString(path, null)?.let { disk.getLong("$path@t", 0L) to it }
            ?: if (pageKeep.matches(path)) runCatching { pageFile(path).takeIf { it.exists() }?.let { it.lastModified() to it.readText() } }.getOrNull() else null

    /** nach einer Anfrage/Aktion: Listen mit Stand frisch holen */
    fun dirty() { synchronized(mem) { mem.keys.removeAll { it.startsWith("/anfragen") || it.startsWith("/seerr/titel") } }; runCatching { pages.listFiles()?.filter { it.name.startsWith("seerr_titel") }?.forEach { it.delete() } } }

    suspend fun refreshMe(): RsMe? = runCatching { get<RsMe>("/me") }.onSuccess { m ->
        _me.value = m
        prefs.edit().putString("me", json.encodeToString(RsMe.serializer(), m)).apply()
    }.getOrNull()

    /** abgemeldet / anderes Konto: nichts von vorher zeigen */
    fun reset() {
        _me.value = null
        prefs.edit().remove("me").apply()
        synchronized(mem) { mem.clear() }
        disk.edit().clear().apply()
        runCatching { pages.deleteRecursively() }
    }
}

/** Stand einer Anfrage/eines Titels → Text (wie in der bisherigen App) */
fun seerrStatusText(s: String): String? = when (s) {
    "verfuegbar" -> "Verfügbar"
    "teilweise" -> "Teilweise da"
    "laedt" -> "Wird geladen"
    "wartet" -> "Angefragt"
    "demnaechst" -> "Demnächst"
    "genehmigt" -> "Genehmigt"
    "abgelehnt", "geloescht" -> "Abgelehnt"
    "fehler" -> "Fehlgeschlagen"
    "gesperrt" -> "Gesperrt"
    else -> null
}

/** Zustand eines Downloads → Text */
fun dlStateText(z: String): String = when (z) {
    "laedt" -> "Lädt"
    "wartet" -> "Wartet"
    "pausiert" -> "Pausiert"
    "prueft" -> "Wird geprüft"
    "entpackt" -> "Wird entpackt"
    "importiert" -> "Wird übernommen"
    "haengt" -> "Braucht Hilfe"
    "fehler" -> "Fehlgeschlagen"
    "fertig" -> "Fertig"
    else -> "Wartet"
}

/**
 * Seerr-Titel vorladen: schon beim Aufsetzen des Fingers auf eine Karte (bzw. wenn ein Titel im Startbild steht) – bis zum
 * Loslassen ist die Antwort meist da, und die Seite erscheint fertig (Knöpfe, Text) statt in Stufen. Jede Anfrage läuft
 * höchstens einmal; was frisch im Speicher liegt, wird nicht neu geholt.
 */
class SeerrWarm(private val graph: AppGraph) {
    private val run = object : LinkedHashMap<String, kotlinx.coroutines.Deferred<SeerrTitle?>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, kotlinx.coroutines.Deferred<SeerrTitle?>>?) = size > 30
    }

    fun path(art: String, tmdb: Int) = "/seerr/titel/${if (art == "serie") "serie" else "film"}/$tmdb"

    /** leise im Hintergrund: was auf der Seite oben steht, liegt beim Antippen schon bereit (nur Angaben, keine Bilder) */
    suspend fun ahead(l: List<SeerrItem>) = kotlinx.coroutines.coroutineScope {
        val gate = kotlinx.coroutines.sync.Semaphore(2)
        l.distinctBy { it.art + it.tmdb }.forEach { x ->
            val p = path(x.art, x.tmdb)
            if (graph.rs.peekRaw(p)?.let { System.currentTimeMillis() - it.first < 6 * 3600_000L } != true)
                launch { gate.acquire(); try { runCatching { graph.rs.get<SeerrTitle>(p) } } finally { gate.release() } }
        }
    }

    fun start(art: String, tmdb: Int, hinter: String? = null, poster: String? = null): kotlinx.coroutines.Deferred<SeerrTitle?> {
        val p = path(art, tmdb)
        // Farbstimmung gleich mit (dieselben Bilder wie auf der Seite)
        graph.look.prime("sq:$art:$tmdb", hinter, poster)
        graph.rs.peek<SeerrTitle>(p)?.takeIf { it.second < FRESH }?.let { return kotlinx.coroutines.CompletableDeferred(it.first) }
        synchronized(run) {
            run[p]?.takeIf { it.isActive }?.let { return it }
            val d = graph.scope.async { runCatching { graph.rs.get<SeerrTitle>(p) }.getOrNull() }
            run[p] = d
            return d
        }
    }

    /**
     * Alles für die Seite auf einmal: Angaben, große Bilder, Besetzung und „Ähnliches“. Fertig, sobald man sie zeigen kann
     * (Angaben und Kopfbild) – der Rest liegt weiter unten und lädt derweil still weiter.
     */
    fun page(art: String, tmdb: Int, hinter: String? = null, poster: String? = null): kotlinx.coroutines.Deferred<Unit> {
        val key = "$art$tmdb"
        synchronized(pages) {
            pages[key]?.takeIf { System.currentTimeMillis() - it.first < FRESH }?.let { return it.second }
            val early = listOfNotNull(big(hinter), sharp(poster)).map { image(it) }
            alike(art, tmdb)
            val job = graph.scope.async {
                val d = start(art, tmdb, hinter, poster).await()
                val hero = big(d?.hinterGross ?: d?.hinter)?.takeIf { it != big(hinter) }?.let { image(it) }
                (d?.regiePersonen.orEmpty() + d?.besetzung.orEmpty()).distinctBy { it.id }.take(10).forEach { c -> c.bild?.let { image(it) } }
                kotlinx.coroutines.withTimeoutOrNull(1_200) { (early + listOfNotNull(hero)).forEach { it.await() } }
                Unit
            }
            pages[key] = System.currentTimeMillis() to job
            return job
        }
    }

    /** Empfehlungen und Ähnliches zusammen (ändert sich kaum: höchstens einmal am Tag neu) */
    fun alike(art: String, tmdb: Int): kotlinx.coroutines.Deferred<Pair<SeerrList?, SeerrList?>> {
        val base = "/seerr/aehnlich/${if (art == "serie") "serie" else "film"}/$tmdb?typ="
        val e = graph.rs.peek<SeerrList>(base + "empfehlung"); val a = graph.rs.peek<SeerrList>(base + "aehnlich")
        if (e != null && a != null && maxOf(e.second, a.second) < 24 * 3600_000L) return kotlinx.coroutines.CompletableDeferred(e.first to a.first)
        synchronized(lists) {
            lists[base]?.takeIf { it.isActive }?.let { return it }
            return graph.scope.async {
                val ne = async { runCatching { graph.rs.get<SeerrList>(base + "empfehlung") }.getOrNull() }
                val na = async { runCatching { graph.rs.get<SeerrList>(base + "aehnlich") }.getOrNull() }
                (ne.await() ?: e?.first) to (na.await() ?: a?.first)
            }.also { lists[base] = it }
        }
    }

    /** Sammlung: Angaben, bevor die Seite aufgeht */
    fun collection(id: Int): kotlinx.coroutines.Deferred<SeerrCollection?> {
        val p = "/seerr/sammlung/$id"
        graph.rs.peek<SeerrCollection>(p)?.takeIf { it.second < FRESH }?.let { return kotlinx.coroutines.CompletableDeferred(it.first) }
        return graph.scope.async { runCatching { graph.rs.get<SeerrCollection>(p) }.getOrNull() }
    }

    /**
     * Startbild der Anfragen: genau die Größe, die es zeigt (sonst lädt es beim Öffnen doch noch einmal). Die ersten zwei
     * entpackt im Speicher, die übrigen nur auf dem Gerät – fünf so große Bilder wären am Handy zu viel.
     */
    suspend fun hero(l: List<SeerrItem>) = kotlinx.coroutines.coroutineScope {
        l.forEachIndexed { i, x ->
            graph.look.prime("sq:${x.art}:${x.tmdb}", x.hinter, x.poster)
            val u = at.romeserver.nativ.design.heroUrl(x.hinter)?.let { if (graph.platform.isDesktop) at.romeserver.nativ.design.sharpUrl(it) else it } ?: return@forEachIndexed
            image(u, keep = i < 2).await()
        }
    }

    private fun sharp(u: String?) = if (graph.platform.isDesktop) at.romeserver.nativ.design.sharpUrl(u) else u
    private fun big(u: String?) = if (graph.platform.isDesktop) at.romeserver.nativ.design.sharpUrl(at.romeserver.nativ.design.heroUrl(u)) else u

    private fun image(u: String, keep: Boolean = true) = graph.scope.async {
        runCatching {
            val r = coil3.request.ImageRequest.Builder(graph.platform.coil).data(u)
            // nur aufs Gerät holen: winzig entpacken und nicht im Speicher behalten
            if (!keep) r.size(32).memoryCachePolicy(coil3.request.CachePolicy.DISABLED)
            coil3.SingletonImageLoader.get(graph.platform.coil).execute(r.build())
        }
        Unit
    }

    private val pages = object : LinkedHashMap<String, Pair<Long, kotlinx.coroutines.Deferred<Unit>>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, kotlinx.coroutines.Deferred<Unit>>>?) = size > 30
    }
    private val lists = object : LinkedHashMap<String, kotlinx.coroutines.Deferred<Pair<SeerrList?, SeerrList?>>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, kotlinx.coroutines.Deferred<Pair<SeerrList?, SeerrList?>>>?) = size > 30
    }

    companion object {
        /** so lange gilt eine Antwort als frisch und wird nicht gleich noch einmal geholt */
        const val FRESH = 60_000L
    }
}
