package at.romeserver.nativ.data

import at.romeserver.nativ.platform.Platform
import at.romeserver.nativ.platform.Prefs
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.UUID
import javax.net.ssl.SSLException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import at.romeserver.nativ.feature.requests.TasteProfile
import at.romeserver.nativ.feature.requests.Watched
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import kotlinx.coroutines.awaitAll
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.quickConnectApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.genresApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.personsApi
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.DayOfWeek
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import org.jellyfin.sdk.model.api.request.GetSeasonsRequest
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.api.AuthenticateUserByName
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

/** Alles, was die App vom Jellyfin-Server holt. Gibt nur eigene, schlanke Modelle nach außen. */
class JellyfinRepo(private val platform: Platform, private val conn: Connection? = null) {
    private val jellyfin = platform.jellyfin {
        clientInfo = ClientInfo(name = "Romeserver", version = platform.appVersion)
        // gemeinsamer Pool mit allen anderen Clients: nach einem Netzwechsel werden tote Verbindungen auf einen Schlag verworfen
        conn?.let { c -> org.jellyfin.sdk.api.okhttp.OkHttpFactory(c.http().build()).let { f -> apiClientFactory = f; socketConnectionFactory = f } }
    }

    private var cached: Pair<Session, ApiClient>? = null

    /** für den Player (braucht den ganzen Client: Medienquellen, Adressen, Meldungen an den Server) */
    fun client(s: Session): ApiClient = api(s)

    // Ein Client je Sitzung; die Adresse folgt dem gültigen Weg (Heimnetz/Tailscale) – auch der Player hält diesen Client
    // und spricht nach einem Wechsel so ohne Weiteres über den neuen Weg
    private fun api(s: Session): ApiClient {
        val base = conn?.current() ?: s.server
        cached?.let { (cs, c) -> if (cs == s) { if (c.baseUrl != base) c.update(baseUrl = base); return c } }
        return jellyfin.createApi(baseUrl = base, accessToken = s.token).also { cached = s to it }
    }

    /**
     * Aus einer Eingabe wie „192.168.1.5:8096“, „server.tail1234.ts.net“ oder einer kopierten Adresse mit „/web/…“ den
     * erreichbaren Server finden. Alle Möglichkeiten werden gleichzeitig gefragt (direkt über /System/Info/Public, wie die
     * bisherige App); die erste, die als Jellyfin antwortet, gewinnt. Klappt keine, steht für jede da, woran es lag.
     */
    suspend fun findServer(input: String): ServerProbe = withContext(Dispatchers.IO) {
        val cands = Addr.candidates(input)
        if (cands.isEmpty()) return@withContext ServerProbe(null, listOf("Bitte eine Adresse eingeben"))
        val names = java.util.concurrent.ConcurrentHashMap<String, String>()
        val results = coroutineScope { cands.map { url -> async { url to probe(url, names) } }.map { it.await() } }
        val ok = results.firstOrNull { it.second == null }?.first
        ServerProbe(ok, results.mapNotNull { (u, err) -> err?.let { "$u: $it" } }, ok?.let { names[it] })
    }

    /** null = Jellyfin antwortet; sonst der Grund in Worten */
    private fun probe(base: String, names: MutableMap<String, String>): String? = try {
        val c = URL("$base/System/Info/Public").openConnection() as HttpURLConnection
        c.connectTimeout = 5_000
        c.readTimeout = 5_000
        c.setRequestProperty("Accept", "application/json")
        try {
            val code = c.responseCode
            if (code != 200) {
                "Antwort $code (kein Jellyfin unter dieser Adresse?)"
            } else {
                val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val id = o.optString("Id")
                o.optString("ServerName").ifBlank { null }?.let { names[base] = it }
                if (id.isEmpty()) "antwortet, ist aber kein Jellyfin" else null
            }
        } finally {
            c.disconnect()
        }
    } catch (e: Exception) {
        reason(e)
    }

    private fun reason(e: Throwable): String = when (e) {
        is UnknownHostException -> "Name nicht gefunden"
        is SocketTimeoutException -> "keine Antwort (Zeitüberschreitung)"
        is ConnectException -> "Verbindung abgelehnt / nicht erreichbar"
        is SSLException -> "kein HTTPS"
        else -> e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: "")
    }

    /** Anzeigename des Kontos (für übernommene Konten, die nur Id und Token mitbringen) */
    suspend fun userName(s: Session): String? = withContext(Dispatchers.IO) {
        runCatching { jellyfin.createApi(baseUrl = s.server, accessToken = s.token).userApi.getCurrentUser().content.name }.getOrNull()
    }

    // ---- Quick Connect: anmelden ohne Passwort – Code hier zeigen, in einer angemeldeten App bestätigen (und umgekehrt) ----

    /** Code anfordern: (secret, code) */
    suspend fun quickStart(server: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val api = jellyfin.createApi(baseUrl = server)
        val on = try { api.quickConnectApi.getQuickConnectEnabled().content } catch (e: Exception) { throw LoginException("Quick Connect: " + reason(e.cause ?: e)) }
        if (!on) throw LoginException("Quick Connect ist auf diesem Server ausgeschaltet. Melde dich mit Benutzername und Passwort an.")
        val r = try { api.quickConnectApi.initiateQuickConnect().content } catch (e: Exception) { throw LoginException("Quick Connect: " + reason(e.cause ?: e)) }
        r.secret to r.code
    }

    /** Bietet der Server Quick Connect an? Im Zweifel ja – beim Anfordern des Codes steht dann, woran es liegt */
    suspend fun quickEnabled(server: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { jellyfin.createApi(baseUrl = server).quickConnectApi.getQuickConnectEnabled().content }.getOrDefault(true)
    }

    /** schon bestätigt? */
    suspend fun quickDone(server: String, secret: String): Boolean = withContext(Dispatchers.IO) {
        jellyfin.createApi(baseUrl = server).quickConnectApi.getQuickConnectState(secret).content.authenticated
    }

    suspend fun quickLogin(server: String, secret: String): Session = withContext(Dispatchers.IO) {
        val res = try {
            jellyfin.createApi(baseUrl = server).userApi.authenticateWithQuickConnect(org.jellyfin.sdk.model.api.QuickConnectDto(secret)).content
        } catch (e: Exception) { throw LoginException("Anmeldung fehlgeschlagen: " + reason(e.cause ?: e)) }
        val token = res.accessToken ?: throw LoginException("Keine Anmeldung erhalten")
        val u = res.user ?: throw LoginException("Kein Benutzer erhalten")
        Session(server = server, token = token, userId = u.id.toString(), userName = u.name.orEmpty())
    }

    /** ein anderes Gerät (Fernseher …) mit dem eigenen Konto anmelden: dessen Code bestätigen */
    suspend fun quickAuthorize(s: Session, code: String): Boolean = withContext(Dispatchers.IO) {
        try {
            api(s).quickConnectApi.authorizeQuickConnect(code.trim(), UUID.fromString(s.userId)).content
        } catch (e: InvalidStatusException) {
            if (e.status == 404) false else throw LoginException(if (e.status == 401 || e.status == 403) "Quick Connect ist auf dem Server ausgeschaltet." else "Server-Antwort ${e.status}")
        }
    }

    // ---- Downloads (OfflineStore) ----

    /** Eintrag mit Medienquellen (Größe, Spuren) */
    suspend fun itemFull(s: Session, id: String): BaseItemDto? = withContext(Dispatchers.IO) {
        runCatching { api(s).userLibraryApi.getItem(itemId = UUID.fromString(id), userId = UUID.fromString(s.userId)).content }.getOrNull()
    }

    /** alle Folgen einer Staffel mit Medienquellen */
    suspend fun seasonEpisodesFull(s: Session, seriesId: String, seasonId: String): List<BaseItemDto> = withContext(Dispatchers.IO) {
        runCatching {
            api(s).tvShowsApi.getEpisodes(
                org.jellyfin.sdk.model.api.request.GetEpisodesRequest(
                    seriesId = UUID.fromString(seriesId), seasonId = UUID.fromString(seasonId), userId = UUID.fromString(s.userId),
                    fields = listOf(ItemFields.MEDIA_SOURCES),
                ),
            ).content.items.orEmpty()
        }.getOrDefault(emptyList())
    }

    fun deviceId(s: Session): String = api(s).deviceInfo.id

    /** Anmeldung für Anfragen außerhalb des SDK (Download-Dienst von Android, Bilder, Untertitel) */
    fun authHeader(s: Session): String {
        val a = api(s)
        fun q(v: String) = v.replace("\"", "'")
        return "MediaBrowser Client=\"${q(a.clientInfo.name)}\", Device=\"${q(a.deviceInfo.name)}\", DeviceId=\"${q(a.deviceInfo.id)}\", " +
            "Version=\"${q(a.clientInfo.version)}\", Token=\"${s.token}\""
    }

    // über den gerade gültigen Weg (Heimnetz/Tailscale) – sonst hing es nach einem Wechsel an der alten Adresse
    private val plain by lazy {
        (conn?.http() ?: okhttp3.OkHttpClient.Builder())
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS).callTimeout(60, java.util.concurrent.TimeUnit.SECONDS).build()
    }

    /** kleine Datei laden (Untertitel, Bild) */
    suspend fun fetchTo(s: Session, url: String, out: java.io.File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            plain.newCall(okhttp3.Request.Builder().url(url).header("Authorization", authHeader(s)).build()).execute().use { r ->
                if (!r.isSuccessful) return@use false
                val b = r.body ?: return@use false
                out.outputStream().use { o -> b.byteStream().copyTo(o) }
                true
            }
        }.getOrDefault(false)
    }

    /** laufende Umwandlung dieses Geräts: Bilder pro Sekunde und ob mit Hardware (für die Download-Zeile) */
    suspend fun transcodeInfo(s: Session): TranscodeNow? = withContext(Dispatchers.IO) {
        runCatching {
            val t = api(s).sessionApi.getSessions(deviceId = deviceId(s)).content.firstNotNullOfOrNull { it.transcodingInfo } ?: return@runCatching null
            // Jellyfin meldet Nicht-Admins immer „none“ – die Beschleunigung ist dann schlicht unbekannt, nicht „aus“
            val hw = if (isAdmin(s)) (t.hardwareAccelerationType?.serialName ?: "none") else null
            TranscodeNow(t.completionPercentage, t.framerate, hw, t.isVideoDirect)
        }.getOrNull()
    }

    private val adminCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    /** Admin am Server? (je Konto einmal gefragt) */
    suspend fun isAdmin(s: Session): Boolean = adminOrNull(s) ?: false

    /** wie [isAdmin], aber null = gerade nicht zu erfahren (keine Antwort) – das ist kein „nein“ */
    suspend fun adminOrNull(s: Session): Boolean? = adminCache["${s.server}|${s.userId}"] ?: withContext(Dispatchers.IO) {
        runCatching { api(s).userApi.getCurrentUser().content.policy?.isAdministrator == true }.getOrNull()
            ?.also { if (it) adminCache["${s.server}|${s.userId}"] = true }
    }

    /** Transkodier-Einstellungen des Servers (nur Admins) – roh, damit beim Zurückschreiben nichts verloren geht */
    /** Aufruf ohne SDK: Einstellungen, deren Felder nicht alle bekannt sind, müssen unverändert hin und zurück */
    suspend fun raw(s: Session, method: String, path: String, body: String? = null, slow: Boolean = false): String = withContext(Dispatchers.IO) {
        val base = (conn?.current() ?: s.server).trimEnd('/')
        val http = if (slow) plain.newBuilder().readTimeout(30, java.util.concurrent.TimeUnit.MINUTES).callTimeout(0, java.util.concurrent.TimeUnit.SECONDS).build() else plain
        val rb = if (method == "GET") null else body.orEmpty().toRequestBody("application/json".toMediaType())
        http.newCall(okhttp3.Request.Builder().url(base + path).header("Authorization", authHeader(s)).method(method, rb).build()).execute().use { r ->
            if (!r.isSuccessful) throw AdminException(when (r.code) { 401, 403 -> "Nur Admins dürfen das."; 404 -> "Gibt es am Server nicht (Jellyfin zu alt?)"; else -> "Server-Antwort ${r.code}" })
            r.body?.string().orEmpty()
        }
    }

    suspend fun encodingConfig(s: Session): org.json.JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val base = conn?.current() ?: s.server
            plain.newCall(okhttp3.Request.Builder().url("$base/System/Configuration/encoding").header("Authorization", authHeader(s)).build()).execute().use { r ->
                if (!r.isSuccessful) null else org.json.JSONObject(r.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    suspend fun saveEncodingConfig(s: Session, o: org.json.JSONObject): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val base = conn?.current() ?: s.server
            val body = o.toString().toRequestBody("application/json".toMediaType())
            plain.newCall(okhttp3.Request.Builder().url("$base/System/Configuration/encoding").header("Authorization", authHeader(s)).post(body).build()).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    /** offline Gesehenes melden: Stelle bzw. gesehen */
    suspend fun reportOffline(s: Session, id: String, posMs: Long, played: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val iid = UUID.fromString(id)
            if (played) api(s).playStateApi.markPlayedItem(itemId = iid, userId = UUID.fromString(s.userId))
            else api(s).playStateApi.reportPlaybackStopped(org.jellyfin.sdk.model.api.PlaybackStopInfo(itemId = iid, positionTicks = posMs * 10_000L, failed = false))
            true
        }.getOrDefault(false)
    }

    /** Benutzer des Servers (für Admins: „Als Benutzer anmelden“) – (id, Name, Bild) */
    suspend fun users(s: Session): List<Triple<String, String, String?>> = withContext(Dispatchers.IO) {
        val api = api(s)
        api.userApi.getUsers().content
            .filter { it.policy?.isDisabled != true && it.id.toString() != s.userId }
            .map { u -> Triple(u.id.toString(), u.name.orEmpty(), u.primaryImageTag?.let { t -> "${api.baseUrl}/Users/${u.id}/Images/Primary?maxWidth=160&quality=90&tag=$t" }) }
            .sortedBy { it.second.lowercase() }
    }

    /**
     * Admin meldet sich als jemand anderes an, ohne dessen Passwort: die App fordert selbst einen Quick-Connect-Code an und
     * bestätigt ihn gleich mit dem Admin-Konto für diese Person (das darf Jellyfin nur Admins).
     */
    suspend fun loginAs(admin: Session, userId: String): Session = withContext(Dispatchers.IO) {
        val base = conn?.current() ?: admin.server
        val (secret, code) = quickStart(base)
        val ok = try { api(admin).quickConnectApi.authorizeQuickConnect(code, UUID.fromString(userId)).content } catch (e: InvalidStatusException) {
            throw LoginException(if (e.status == 403) "Nur Admins dürfen das." else "Server-Antwort ${e.status}")
        }
        if (!ok) throw LoginException("Quick Connect hat nicht geklappt")
        quickLogin(base, secret).copy(server = admin.server)
    }

    suspend fun login(server: String, user: String, password: String): Session = withContext(Dispatchers.IO) {
        val api = jellyfin.createApi(baseUrl = server)
        val res = try {
            api.userApi.authenticateUserByName(AuthenticateUserByName(username = user, pw = password)).content
        } catch (e: InvalidStatusException) {
            throw LoginException(if (e.status == 401) "Benutzername oder Passwort stimmt nicht." else "Server-Antwort ${e.status}")
        } catch (e: Exception) {
            throw LoginException("Anmeldung fehlgeschlagen: " + reason(e.cause ?: e))
        }
        val token = res.accessToken ?: throw LoginException("Keine Anmeldung erhalten")
        val u = res.user ?: throw LoginException("Kein Benutzer erhalten")
        Session(server = server, token = token, userId = u.id.toString(), userName = u.name ?: user)
    }

    /** Reihen auf Start (Schlüssel wie im Web) – welche zu sehen sind: Einstellungen → Startseite */
    companion object Rows {
        val ALL = listOf(
            "library" to "Bibliothek", "resume" to "Weiter ansehen", "nextup" to "Als Nächstes", "watchlist" to "Merkliste",
            "latm" to "Kürzlich hinzugefügte Filme", "lats" to "Kürzlich hinzugefügte Serien", "imdb" to "Von Kritikern empfohlen",
            "genres" to "Deine Genres", "random" to "Zufällig für heute",
        )
        val DEFAULT = ALL.map { it.first }

        /**
         * Kapitel, dessen Bild zur Stelle passt: das zuletzt begonnene mit Bild, aber nie der Filmanfang (dort steht meist
         * nur ein Studio-Zeichen) – dann das erste danach. null = der Server hat keine Kapitelbilder.
         */
        fun frameAt(chapters: List<Pair<Long, String?>>, pos: Long): Int? {
            val ok = chapters.indices.filter { chapters[it].second != null && chapters[it].first > 0 }
            return ok.lastOrNull { chapters[it].first <= pos } ?: ok.firstOrNull()
        }

        /** erste richtige Folge (Specials stehen in Staffel 0 davor) */
        fun firstEpisode(l: List<BaseItemDto>): BaseItemDto? = l.firstOrNull { (it.parentIndexNumber ?: 1) > 0 } ?: l.firstOrNull()
    }

    /** Startseite: Spotlight und alle Reihen gleichzeitig laden; eine fehlende Reihe hält die anderen nicht auf */
    suspend fun home(s: Session, rows: List<String>, prefs: Prefs, withSpotlight: Boolean = true, spotFrom: List<String> = LookPrefs.SPOT, hidden: (MediaCard) -> Boolean = { false }, onPart: ((HomeData) -> Unit)? = null): HomeData = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        val fields = listOf(ItemFields.PRIMARY_IMAGE_ASPECT_RATIO, ItemFields.CHILD_COUNT)
        fun items(req: GetItemsRequest) = suspend { api.itemsApi.getItems(req).content.items.orEmpty() }
        val base = GetItemsRequest(
            userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES), fields = fields,
            enableImageTypes = listOf(ImageType.PRIMARY, ImageType.BACKDROP, ImageType.THUMB, ImageType.LOGO), imageTypeLimit = 1, enableTotalRecordCount = false,
        )
        // scheitern alle Reihen mit einem Fehler, ist der Server nicht erreichbar → als Fehler melden (sonst stünde eine leere,
        // „geladene“ Startseite da, die sich nach dem Wiederverbinden nie neu lädt)
        val fails = java.util.concurrent.atomic.AtomicInteger(0)
        var firstErr: Throwable? = null
        coroutineScope {
            val spot = async { if (!withSpotlight) emptyList() else runCatching { spotlight(api, uid, prefs, spotFrom, hidden) }.getOrDefault(emptyList()) }
            val jobs = rows.associateWith { k ->
                async {
                    runCatching {
                        when (k) {
                            "library" -> HomeSection(k, "Bibliothek", CardStyle.LIBRARY, api.userViewsApi.getUserViews(userId = uid).content.items.orEmpty().map { v ->
                                MediaCard(id = v.id.toString(), title = v.name.orEmpty(),
                                    imageUrl = v.imageTags?.get(ImageType.PRIMARY)?.let { t -> img(api, v.id, ImageType.PRIMARY, t, 640) }, kind = Kind.OTHER)
                            })
                            "resume" -> HomeSection(k, "Weiter ansehen", CardStyle.WIDE,
                                api.itemsApi.getResumeItems(userId = uid, limit = 24, fields = listOf(ItemFields.CHAPTERS), mediaTypes = listOf(org.jellyfin.sdk.model.api.MediaType.VIDEO)).content.items.orEmpty().map { wideCard(api, it, own = true) })
                            "nextup" -> HomeSection(k, "Als Nächstes", CardStyle.WIDE,
                                api.tvShowsApi.getNextUp(GetNextUpRequest(userId = uid, limit = 24, enableResumable = false, enableRewatching = false)).content.items.orEmpty().map { wideCard(api, it, own = true) })
                            "watchlist" -> HomeSection(k, "Merkliste", CardStyle.POSTER,
                                items(base.copy(filters = listOf(ItemFilter.LIKES), sortBy = listOf(ItemSortBy.DATE_CREATED), sortOrder = listOf(SortOrder.DESCENDING), limit = 40))().map { posterCard(api, it) },
                                more = "merkliste")
                            "latm" -> HomeSection(k, "Kürzlich hinzugefügte Filme", CardStyle.POSTER,
                                items(base.copy(includeItemTypes = listOf(BaseItemKind.MOVIE), sortBy = listOf(ItemSortBy.DATE_CREATED), sortOrder = listOf(SortOrder.DESCENDING), limit = 24))().map { posterCard(api, it) })
                            "lats" -> HomeSection(k, "Kürzlich hinzugefügte Serien", CardStyle.POSTER,
                                items(base.copy(includeItemTypes = listOf(BaseItemKind.SERIES), sortBy = listOf(ItemSortBy.DATE_LAST_CONTENT_ADDED), sortOrder = listOf(SortOrder.DESCENDING), limit = 24))().map { posterCard(api, it) })
                            "random" -> HomeSection(k, "Zufällig für heute", CardStyle.POSTER,
                                items(base.copy(filters = listOf(ItemFilter.IS_UNPLAYED), sortBy = listOf(ItemSortBy.RANDOM), limit = 20))().map { posterCard(api, it) })
                            "genres" -> {
                                val gs = pickGenres(api, uid, prefs)
                                if (gs.isEmpty()) null else HomeSection(k, "Deine Genres", CardStyle.POSTER,
                                    items(base.copy(genres = gs, filters = listOf(ItemFilter.IS_UNPLAYED), sortBy = listOf(ItemSortBy.RANDOM), limit = 20))().map { posterCard(api, it) },
                                    caption = gs.joinToString(" · "))
                            }
                            "imdb" -> {
                                val its = imdbTop(api, uid, prefs)
                                if (its.isEmpty()) null else HomeSection(k, "Von Kritikern empfohlen", CardStyle.RANK, its.map { i ->
                                    posterCard(api, i).let { c -> c.copy(subtitle = listOfNotNull(c.subtitle, i.communityRating?.let { "★ " + String.format(java.util.Locale.US, "%.1f", it) }).joinToString(" · ")) }
                                }, caption = "IMDb Top 250")
                            }
                            else -> null
                        }
                    }.onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) { fails.incrementAndGet(); if (firstErr == null) firstErr = e } }.getOrNull()
                }
            }
            // von oben nach unten zeigen, was schon da ist – die langsamste Reihe hält nicht die ganze Seite auf
            if (onPart != null) {
                val top = spot.await(); val done = ArrayList<HomeSection>()
                rows.forEach { k -> jobs[k]?.await()?.takeIf { it.cards.isNotEmpty() }?.let { done += it; onPart(HomeData(top, done.toList())) } }
            }
            val out = HomeData(
                spotlight = spot.await(),
                sections = rows.mapNotNull { jobs[it]?.await() }.filter { it.cards.isNotEmpty() },
            )
            if (rows.isNotEmpty() && fails.get() >= rows.size && out.spotlight.isEmpty()) throw firstErr ?: java.io.IOException("Server nicht erreichbar")
            out
        }
    }

    /** „Weiter ansehen“ allein (für den laufenden Abgleich mit anderen Geräten) */
    suspend fun resumeCards(s: Session): List<MediaCard> = withContext(Dispatchers.IO) {
        val api = api(s)
        api.itemsApi.getResumeItems(userId = UUID.fromString(s.userId), limit = 24, fields = listOf(ItemFields.CHAPTERS), mediaTypes = listOf(org.jellyfin.sdk.model.api.MediaType.VIDEO)).content.items.orEmpty().map { wideCard(api, it, own = true) }
    }

    /** dasselbe fürs Spotlight: Filme und Folgen in der Reihenfolge von „Weiter ansehen“, je Serie nur die letzte Folge */
    suspend fun resumeSpots(s: Session, hidden: (MediaCard) -> Boolean): List<SpotItem> = withContext(Dispatchers.IO) { resumeSpots(api(s), UUID.fromString(s.userId), hidden) }

    private suspend fun resumeSpots(api: ApiClient, uid: UUID, hidden: (MediaCard) -> Boolean): List<SpotItem> =
        api.itemsApi.getResumeItems(userId = uid, limit = 16, fields = listOf(ItemFields.GENRES, ItemFields.OVERVIEW), mediaTypes = listOf(org.jellyfin.sdk.model.api.MediaType.VIDEO)).content.items.orEmpty()
            .filter { !hidden(wideCard(api, it)) }.map { i ->
                val ep = i.type == BaseItemKind.EPISODE && i.seriesId != null
                val left = ((i.runTimeTicks ?: 0L) - (i.userData?.playbackPositionTicks ?: 0L)) / 600_000_000L
                val rest = left.takeIf { it > 0 }?.let { Meta.Text("noch " + dauer(it.toInt())) }
                val sn = i.parentIndexNumber; val en = i.indexNumber
                val logoId = if (ep) i.parentLogoItemId else i.id
                val logoTag = if (ep) i.parentLogoImageTag else i.imageTags?.get(ImageType.LOGO)
                SpotItem(
                    id = (if (ep) i.seriesId!! else i.id).toString(),
                    title = (if (ep) i.seriesName else i.name).orEmpty(),
                    backdropUrl = backdrop(api, i),
                    logoUrl = if (logoId != null && logoTag != null) img(api, logoId, ImageType.LOGO, logoTag, 640) else null,
                    meta = if (ep) listOfNotNull(if (sn != null && en != null) Meta.Text("S$sn:E$en") else null, rest) else spotMeta(i) + listOfNotNull(rest),
                    genres = if (ep) i.name?.ifBlank { null } else i.genres?.take(3)?.joinToString(" • ")?.ifEmpty { null },
                    overview = i.overview?.takeIf { it.isNotBlank() },
                    from = "resume", play = i.id.toString(), pk = i.userData?.playbackPositionTicks,
                )
            }.distinctBy { it.id }

    /** Spotlight: [from] sind die gewählten Quellen, die wichtigste zuerst (Verteilung siehe [Spots]). Was gezeigt wurde, ruht einen Tag. */
    private suspend fun spotlight(api: ApiClient, uid: UUID, prefs: Prefs, from: List<String>, hidden: (MediaCard) -> Boolean): List<SpotItem> = coroutineScope {
        val req = GetItemsRequest(
            userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES), imageTypes = listOf(ImageType.BACKDROP), isPlayed = false,
            fields = listOf(ItemFields.GENRES, ItemFields.CHILD_COUNT, ItemFields.OVERVIEW), enableImageTypes = listOf(ImageType.BACKDROP, ImageType.LOGO, ImageType.PRIMARY), imageTypeLimit = 1,
            enableTotalRecordCount = false,
        )
        val pools = from.associateWith { k ->
            async {
                runCatching {
                    if (k == "resume") resumeSpots(api, uid, hidden)
                    else api.itemsApi.getItems(when (k) {
                        "fresh" -> req.copy(sortBy = listOf(ItemSortBy.DATE_CREATED), sortOrder = listOf(SortOrder.DESCENDING), limit = 12)
                        "liked" -> req.copy(filters = listOf(ItemFilter.LIKES), sortBy = listOf(ItemSortBy.RANDOM), limit = 12)
                        else -> req.copy(minCommunityRating = 7.0, sortBy = listOf(ItemSortBy.RANDOM), limit = 30)
                    }).content.items.orEmpty().map { i ->
                        SpotItem(
                            id = i.id.toString(),
                            title = i.name.orEmpty(),
                            backdropUrl = i.backdropImageTags?.firstOrNull()?.let { img(api, i.id, ImageType.BACKDROP, it, 1280) },
                            logoUrl = i.imageTags?.get(ImageType.LOGO)?.let { img(api, i.id, ImageType.LOGO, it, 640) },
                            meta = spotMeta(i),
                            genres = i.genres?.take(3)?.joinToString(" • ")?.ifEmpty { null },
                            overview = i.overview?.takeIf { it.isNotBlank() },
                            from = k,
                        )
                    }
                }.getOrDefault(emptyList())
            }
        }.mapValues { it.value.await() }
        val now = System.currentTimeMillis()
        val hist = runCatching { org.json.JSONObject(prefs.getString("rs-spot-hist@$uid", "{}") ?: "{}") }.getOrDefault(org.json.JSONObject())
        val picked = Spots.pick(from, pools) { now - hist.optLong(it, 0L) > 24 * 3600_000L }
        picked.forEach { hist.put(it.id, now) }
        // Gemerktes ausdünnen (nur die letzten Tage)
        val keys = hist.keys().asSequence().toList()
        keys.forEach { k -> if (now - hist.optLong(k) > 7 * 24 * 3600_000L) hist.remove(k) }
        prefs.edit().putString("rs-spot-hist@$uid", hist.toString()).apply()
        picked
    }

    /** Spotlight-Angaben in der Reihenfolge des Web: ★ · Kritiker · Jahr (Filme) · Freigabe · Staffeln bzw. Jahr (Serien) */
    private fun spotMeta(i: BaseItemDto): List<Meta> = buildList {
        val series = i.type == BaseItemKind.SERIES
        i.communityRating?.let { if (it > 0f) add(Meta.Stars(it)) }
        if (!series) i.criticRating?.let { if (it > 0f) add(Meta.Critics(it.toInt())) }
        if (!series) i.productionYear?.let { add(Meta.Text(it.toString())) }
        i.officialRating?.let { if (it.isNotBlank()) add(Meta.Badge(it)) }
        if (series) {
            val n = i.childCount
            if (n != null && n > 0) add(Meta.Text(if (n == 1) "1 Staffel" else "$n Staffeln"))
            else i.productionYear?.let { add(Meta.Text((if (i.status == "Continuing") "seit " else "") + it)) }
        }
    }

    /** „Deine Genres“: zwei der Genres, die man zuletzt am meisten geschaut hat, nach Gewicht ausgelost – nicht die vom letzten Mal */
    private suspend fun pickGenres(api: ApiClient, uid: UUID, prefs: Prefs): List<String> = coroutineScope {
        val key = "rs-genw@$uid"
        val now = System.currentTimeMillis()
        val cached = prefs.getString(key, null)?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
        val weights: List<Pair<String, Double>> = if (cached != null && now - cached.optLong("t") < 6 * 3600_000L) {
            val a = cached.getJSONArray("l"); (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("g") to o.getDouble("w") } }
        } else {
            val movies = async {
                api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.MOVIE), filters = listOf(ItemFilter.IS_PLAYED),
                    sortBy = listOf(ItemSortBy.DATE_PLAYED), sortOrder = listOf(SortOrder.DESCENDING), limit = 120, fields = listOf(ItemFields.GENRES), enableImages = false, enableTotalRecordCount = false)).content.items.orEmpty()
            }
            val shows = async {
                val eps = api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.EPISODE), filters = listOf(ItemFilter.IS_PLAYED),
                    sortBy = listOf(ItemSortBy.DATE_PLAYED), sortOrder = listOf(SortOrder.DESCENDING), limit = 300, enableImages = false, enableTotalRecordCount = false)).content.items.orEmpty()
                val ids = eps.mapNotNull { it.seriesId }.distinct().take(60)
                if (ids.isEmpty()) emptyList() else api.itemsApi.getItems(GetItemsRequest(userId = uid, ids = ids, fields = listOf(ItemFields.GENRES), enableImages = false)).content.items.orEmpty()
            }
            val n = HashMap<String, Double>()
            (movies.await() + shows.await()).forEachIndexed { idx, it -> it.genres.orEmpty().forEach { g -> n[g] = (n[g] ?: 0.0) + 1 + (if (idx < 20) 0.5 else 0.0) } }
            val l = n.entries.sortedByDescending { it.value }.take(10).map { it.key to it.value }
            val arr = org.json.JSONArray(); l.forEach { (g, w) -> arr.put(org.json.JSONObject().put("g", g).put("w", w)) }
            prefs.edit().putString(key, org.json.JSONObject().put("t", now).put("l", arr).toString()).apply()
            l
        }
        if (weights.isEmpty()) return@coroutineScope emptyList()
        val last = prefs.getString("rs-genlast@$uid", "")!!.split('|').filter { it.isNotBlank() }
        var pool = weights.filter { it.first !in last }.toMutableList()
        if (pool.size < 2) pool = weights.toMutableList()
        val out = ArrayList<String>()
        repeat(2) {
            if (pool.isEmpty()) return@repeat
            var r = Math.random() * pool.sumOf { kotlin.math.sqrt(it.second) }
            var j = 0
            while (j < pool.size - 1) { r -= kotlin.math.sqrt(pool[j].second); if (r <= 0) break; j++ }
            out += pool.removeAt(j).first
        }
        prefs.edit().putString("rs-genlast@$uid", out.joinToString("|")).apply()
        out
    }

    /**
     * „Von Kritikern empfohlen“: zehn Filme aus der IMDb Top 250, die es hier gibt und die man noch nicht gesehen hat – jeden Tag eine
     * andere Auswahl, gereiht nach Bewertung. Die Liste selbst kommt (wie im Web) aus top250_min.json und wird eine Woche gemerkt.
     */
    private suspend fun imdbTop(api: ApiClient, uid: UUID, prefs: Prefs): List<BaseItemDto> {
        val now = System.currentTimeMillis()
        var ids: List<String> = prefs.getString("rs-imdb250", null)?.let { s ->
            runCatching { org.json.JSONObject(s).takeIf { now - it.optLong("t") < 7 * 24 * 3600_000L }?.getJSONArray("ids") }.getOrNull()
                ?.let { a -> (0 until a.length()).map { a.getString(it) } }
        } ?: emptyList()
        if (ids.isEmpty()) {
            ids = runCatching {
                val c = URL("https://raw.githubusercontent.com/theapache64/top250/master/top250_min.json").openConnection() as HttpURLConnection
                c.connectTimeout = 8_000; c.readTimeout = 8_000
                val txt = c.inputStream.bufferedReader().use { it.readText() }
                Regex("tt\\d+").findAll(txt).map { it.value }.distinct().toList()
            }.getOrDefault(emptyList())
            if (ids.isNotEmpty()) prefs.edit().putString("rs-imdb250", org.json.JSONObject().put("t", now).put("ids", org.json.JSONArray(ids)).toString()).apply()
        }
        if (ids.isEmpty()) return emptyList()
        val rank = ids.withIndex().associate { it.value to it.index }
        val all = api.itemsApi.getItems(
            GetItemsRequest(userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.MOVIE), fields = listOf(ItemFields.PROVIDER_IDS),
                enableImages = false, enableTotalRecordCount = false),
        ).content.items.orEmpty().mapNotNull { i ->
            val imdb = i.providerIds?.entries?.firstOrNull { it.key.equals("Imdb", true) }?.value
            rank[imdb]?.let { i.id to it }
        }.sortedBy { it.second }.map { it.first }
        if (all.isEmpty()) return emptyList()
        val full = api.itemsApi.getItems(
            GetItemsRequest(userId = uid, ids = all.take(250), fields = listOf(ItemFields.PRIMARY_IMAGE_ASPECT_RATIO), enableImageTypes = listOf(ImageType.PRIMARY), imageTypeLimit = 1),
        ).content.items.orEmpty()
        val day = java.time.LocalDate.now().toString() + uid
        val rnd = java.util.Random(day.hashCode().toLong())
        val unseen = full.filter { it.userData?.played != true }.shuffled(rnd)
        var pick = unseen.take(10)
        if (pick.size < 10) pick = pick + full.filter { it.userData?.played == true }.shuffled(rnd).take(10 - pick.size)
        return pick.sortedWith(compareByDescending<BaseItemDto> { it.communityRating ?: 0f }.thenByDescending { it.criticRating ?: 0f })
    }

    /** Infozeile wie im Web: Bewertung · Kritiker · Jahr · Freigabe bzw. Staffeln */
    private fun meta(i: BaseItemDto, withRuntime: Boolean = false): List<Meta> = buildList {
        val series = i.type == BaseItemKind.SERIES
        if (!series && i.type != BaseItemKind.EPISODE) i.productionYear?.let { add(Meta.Text(it.toString())) }
        if (series) {
            val n = i.childCount
            if (n != null && n > 0) add(Meta.Text(if (n == 1) "1 Staffel" else "$n Staffeln"))
            else i.productionYear?.let { add(Meta.Text((if (i.status == "Continuing") "seit " else "") + it)) }
        }
        if (withRuntime) runtime(i.runTimeTicks)?.let { add(Meta.Text(it)) }
        i.communityRating?.let { if (it > 0f) add(Meta.Stars(it)) }
        if (!series) i.criticRating?.let { if (it > 0f) add(Meta.Critics(it.toInt())) }
        i.officialRating?.let { if (it.isNotBlank()) add(Meta.Badge(it)) }
    }

    /** Infozeile der Detailseite wie bisher: Filme Jahr · Laufzeit · ★ · Tomate; Serien „2013 - 2023“ · ★ (ohne Freigabe) */
    private fun detailMeta(i: BaseItemDto): List<Meta> = buildList {
        when (i.type) {
            BaseItemKind.SERIES -> i.productionYear?.let { y ->
                val end = i.endDate?.year
                add(Meta.Text(when { i.status == "Continuing" -> "$y - heute"; end != null && end != y -> "$y - $end"; else -> "$y" }))
            }
            BaseItemKind.EPISODE -> runtime(i.runTimeTicks)?.let { add(Meta.Text(it)) }
            else -> { i.productionYear?.let { add(Meta.Text(it.toString())) }; runtime(i.runTimeTicks)?.let { add(Meta.Text(it)) } }
        }
        i.communityRating?.let { if (it > 0f) add(Meta.Stars(it)) }
        if (i.type != BaseItemKind.SERIES) i.criticRating?.let { if (it > 0f) add(Meta.Critics(it.toInt())) }
    }

    private fun runtime(ticks: Long?): String? {
        val min = ((ticks ?: return null) / 600_000_000L).toInt()
        if (min <= 0) return null
        return dauer(min)
    }

    /** Detailseite: Eintrag, bei Serien Staffeln (+ Staffel der nächsten Folge), Besetzung, ähnliche Titel */
    suspend fun detail(s: Session, id: String, lang: at.romeserver.nativ.player.LangMemory? = null): Detail = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        val iid = UUID.fromString(id)
        coroutineScope {
            // Staffeln und „Als Nächstes“ gleich mit anfragen (gleichzeitig mit dem Eintrag – spart bei Serien eine ganze
            // Runde zum Server); ist es keine Serie, werden die Antworten einfach verworfen
            val seasons = async {
                runCatching {
                    api.tvShowsApi.getSeasons(GetSeasonsRequest(seriesId = iid, userId = uid, fields = listOf(ItemFields.OVERVIEW, ItemFields.CHILD_COUNT))).content.items.orEmpty()
                }.getOrDefault(emptyList())
            }
            val next = async {
                runCatching {
                    api.tvShowsApi.getNextUp(GetNextUpRequest(userId = uid, seriesId = iid, limit = 1)).content.items.orEmpty().firstOrNull()
                }.getOrNull()
            }
            val i = api.userLibraryApi.getItem(itemId = iid, userId = uid).content
            val kind = kindOf(i)
            val ss = if (kind == Kind.SERIES) seasons.await() else { seasons.cancel(); emptyList() }
            val nx = if (kind == Kind.SERIES) next.await() else { next.cancel(); null }
            // Sammlung: gleich mit dem, was darin liegt – die Seite steht dann beim ersten Bild vollständig
            val parts = if (i.type == BaseItemKind.BOX_SET) runCatching {
                api.itemsApi.getItems(GetItemsRequest(
                    userId = uid, parentId = iid, fields = listOf(ItemFields.PROVIDER_IDS), sortBy = listOf(ItemSortBy.PREMIERE_DATE, ItemSortBy.PRODUCTION_YEAR, ItemSortBy.SORT_NAME),
                    sortOrder = listOf(SortOrder.ASCENDING), enableTotalRecordCount = false,
                )).content.items.orEmpty()
            }.getOrDefault(emptyList()) else null
            val start = nx?.seasonId?.let { sid -> ss.indexOfFirst { it.id == sid } }?.takeIf { it >= 0 }
                // „Als Nächstes“ leer (z. B. Staffelende gesehen, davor noch etwas offen): erste offene Staffel, nicht die Specials davor
                ?: ss.indexOfFirst { (it.indexNumber ?: 1) > 0 && (it.userData?.unplayedItemCount ?: 0) > 0 }.takeIf { it >= 0 }
                ?: ss.indexOfFirst { (it.indexNumber ?: 1) > 0 }.coerceAtLeast(0)
            // Bild: eigenes, sonst das der Serie (Folgen)
            val bdId = if (i.backdropImageTags.isNullOrEmpty()) i.parentBackdropItemId else i.id
            val bdTag = i.backdropImageTags?.firstOrNull() ?: i.parentBackdropImageTags?.firstOrNull()
            val logo = i.imageTags?.get(ImageType.LOGO)?.let { img(api, i.id, ImageType.LOGO, it, 640) }
                ?: run { val lid = i.parentLogoItemId; val lt = i.parentLogoImageTag; if (lid != null && lt != null) img(api, lid, ImageType.LOGO, lt, 640) else null }
            val poster = if (kind == Kind.EPISODE) {
                val sid = i.seriesId; val st = i.seriesPrimaryImageTag
                if (sid != null && st != null) img(api, sid, ImageType.PRIMARY, st, 420) else null
            } else {
                // gleiche Breite wie die Karten (420) → dieselbe Adresse, das Poster liegt schon im Speicher
                i.imageTags?.get(ImageType.PRIMARY)?.let { img(api, i.id, ImageType.PRIMARY, it, 420) }
            }
            Detail(
                id = id,
                kind = kind,
                title = i.name.orEmpty(),
                backdropUrl = if (bdId != null && bdTag != null) img(api, bdId, ImageType.BACKDROP, bdTag, 1280) else null,
                logoUrl = logo,
                posterUrl = poster,
                meta = parts?.takeIf { it.isNotEmpty() }?.let { l -> listOf(Meta.Text(countText(l))) }.orEmpty() + detailMeta(i),
                members = parts?.map { posterCard(api, it) },
                memberTmdb = parts.orEmpty().mapNotNull { pid(it, "Tmdb") }.toSet(),
                // eigene Nummer der Sammlung; sonst die Reihe, zu der alle Filme darin gehören (eine selbst gemischte Sammlung hat keine)
                setId = parts?.let { l -> pid(i, "Tmdb") ?: l.filter { it.type == BaseItemKind.MOVIE }.takeIf { it.size > 1 }?.map { pid(it, "TmdbCollection") }?.distinct()?.singleOrNull() },
                tagline = i.taglines?.firstOrNull()?.ifBlank { null },
                overview = i.overview?.ifBlank { null },
                genres = i.genres?.take(4)?.joinToString(" • ")?.ifEmpty { null },
                // fertig geschaut und nicht wieder angefangen: keine Stelle mehr – der Knopf heißt dann „Neu starten“
                progress = i.userData?.playedPercentage?.let { (it / 100.0).toFloat() }?.takeIf { it > 0f && !(i.userData?.played == true && (kind == Kind.SERIES || (i.userData?.playbackPositionTicks ?: 0L) == 0L)) },
                played = i.userData?.played == true,
                liked = i.userData?.likes == true,
                // Regie (Serien: Erfinder) vorne – vorher stand sie hinten und fiel bei großer Besetzung oft weg
                people = i.people.orEmpty()
                    .filter { it.type == PersonKind.ACTOR || it.type == PersonKind.GUEST_STAR || it.type == PersonKind.DIRECTOR || it.type == PersonKind.CREATOR }
                    .sortedBy { when (it.type) { PersonKind.DIRECTOR -> 0; PersonKind.CREATOR -> 1; else -> 2 } }
                    .distinctBy { it.id }
                    .take(24)
                    .map { p ->
                        PersonCard(
                            id = p.id.toString(),
                            name = p.name.orEmpty(),
                            role = when (p.type) { PersonKind.DIRECTOR -> "Regie"; PersonKind.CREATOR -> "Idee"; else -> p.role?.ifBlank { null } },
                            imageUrl = p.primaryImageTag?.let { img(api, p.id, ImageType.PRIMARY, it, 240) },
                        )
                    },
                seasons = ss.map { se ->
                    val imdb = i.providerIds?.entries?.firstOrNull { it.key.equals("Imdb", true) }?.value
                    SeasonRef(
                        id = se.id.toString(),
                        name = se.name.orEmpty(),
                        posterUrl = se.imageTags?.get(ImageType.PRIMARY)?.let { img(api, se.id, ImageType.PRIMARY, it, 300) }
                            ?: i.imageTags?.get(ImageType.PRIMARY)?.let { img(api, i.id, ImageType.PRIMARY, it, 300) },
                        unplayed = se.userData?.unplayedItemCount,
                        played = se.userData?.played == true,
                        year = se.productionYear ?: se.premiereDate?.year,
                        rating = se.communityRating?.takeIf { it > 0f },
                        count = se.childCount?.takeIf { it > 0 },
                        overview = se.overview?.ifBlank { null },
                        imdbUrl = imdb?.let { m -> "https://www.imdb.com/title/$m/episodes/" + (se.indexNumber?.let { n -> "?season=$n" } ?: "") },
                        number = se.indexNumber,
                    )
                },
                startSeason = start,
                // Serie: Folgen zählen (ohne Specials); dazu womit es weitergeht und – wenn angefangen – wie viel noch fehlt
                seen = parts?.takeIf { it.isNotEmpty() }?.count { it.userData?.played == true } ?: ss.filter { (it.indexNumber ?: 1) > 0 }.let { l ->
                    val all = l.sumOf { it.childCount ?: 0 }
                    if (all > 0) all - l.sumOf { it.userData?.unplayedItemCount ?: (it.childCount ?: 0) } else null
                }?.coerceAtLeast(0),
                total = parts?.size?.takeIf { it > 0 } ?: ss.filter { (it.indexNumber ?: 1) > 0 }.sumOf { it.childCount ?: 0 }.takeIf { it > 0 },
                nextLabel = nx?.let { e -> val sn = e.parentIndexNumber; val en = e.indexNumber; if (sn != null && en != null) "S$sn:E$en" else e.name },
                remainMin = (if (kind == Kind.SERIES) nx else i)?.let { x ->
                    val pos = x.userData?.playbackPositionTicks ?: 0L
                    val run = x.runTimeTicks ?: 0L
                    if (pos > 0 && run > pos) ((run - pos) / 600_000_000L).toInt().coerceAtLeast(1) else null
                },
                seriesId = i.seriesId?.toString(),
                ids = i.providerIds.orEmpty().mapNotNull { (k, v) -> val key = k.lowercase(); if (key in setOf("tmdb", "tvdb", "imdb") && !v.isNullOrBlank()) key to v else null }.toMap(),
                episodeLabel = if (kind == Kind.EPISODE) {
                    val sn = i.parentIndexNumber; val en = i.indexNumber
                    listOfNotNull(i.seriesName, if (sn != null && en != null) "S$sn:E$en" else null).joinToString(" · ")
                } else null,
                trailerUrl = i.remoteTrailers?.firstOrNull { !it.url.isNullOrBlank() }?.url,
                airTime = if (kind == Kind.SERIES) airTime(i) else null,
                // „Seerr“ vorne: öffnet die Anfrageseite in der App (Staffeln nachfragen, Probleme melden …); die Seite zeigt ihn nur mit Seerr
                links = listOfNotNull(
                    i.providerIds?.entries?.firstOrNull { it.key.equals("Tmdb", true) }?.value?.toIntOrNull()
                        ?.takeIf { kind == Kind.MOVIE || kind == Kind.SERIES }
                        ?.let { ExtLink("Seerr", "seerr:" + (if (kind == Kind.SERIES) "serie" else "film") + ":" + it) },
                ) + i.externalUrls.orEmpty().mapNotNull { u ->
                    val url = u.url ?: return@mapNotNull null
                    val name = when (u.name?.lowercase()) {
                        "imdb" -> "IMDb"; "themoviedb", "tmdb" -> "TMDB"; "thetvdb", "tvdb" -> "TVDB"; "trakt" -> "Trakt"; "tvmaze" -> "TVmaze"
                        else -> u.name ?: return@mapNotNull null
                    }
                    ExtLink(name, url)
                }.distinctBy { it.name },
                ep = if (kind == Kind.EPISODE) episodeInfo(api, i, lang) else null,
                media = if (kind == Kind.MOVIE || kind == Kind.EPISODE) mediaInfo(i) else null,
            )
        }
    }

    /** Leitung messen: so viele Bytes vom Server holen und die Zeit stoppen → bit/s (null bei Fehler) */
    suspend fun bitrateTest(s: Session, bytes: Int): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val t0 = at.romeserver.nativ.platform.Clock.elapsed()
            val got = api(s).mediaInfoApi.getBitrateTestBytes(bytes).content.size
            val ms = (at.romeserver.nativ.platform.Clock.elapsed() - t0).coerceAtLeast(1)
            got.toLong() * 8_000L / ms
        }.getOrNull()
    }

    /**
     * Zufall: ein paar zufällige Treffer nach Auswahl – der Server mischt und filtert, es kommen also nur echte Treffer
     * (wie in der bisherigen App).
     */
    suspend fun randomItems(s: Session, p: RandomPrefs): Pair<List<RandomItem>, Int> = withContext(Dispatchers.IO) {
        val api = api(s)
        val years = when (p.decade) {
            "" -> null
            "old" -> (1900..1989).toList()
            else -> p.decade.toIntOrNull()?.let { (it..it + 9).toList() }
        }
        val filters = buildList { if (p.src == "wl") add(ItemFilter.LIKES); if (p.unplayed) add(ItemFilter.IS_UNPLAYED) }
        api.itemsApi.getItems(
            GetItemsRequest(
                userId = UUID.fromString(s.userId), recursive = true,
                includeItemTypes = when (p.type) { "Movie" -> listOf(BaseItemKind.MOVIE); "Series" -> listOf(BaseItemKind.SERIES); else -> listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES) },
                sortBy = listOf(ItemSortBy.RANDOM), limit = 12,
                filters = filters.ifEmpty { null },
                genres = p.genre.ifEmpty { null }?.let { listOf(it) },
                minCommunityRating = p.minRating.takeIf { it > 0 }?.toDouble(),
                years = years,
                fields = listOf(ItemFields.OVERVIEW, ItemFields.GENRES, ItemFields.CHILD_COUNT),
                enableImageTypes = listOf(ImageType.PRIMARY, ImageType.BACKDROP, ImageType.LOGO), imageTypeLimit = 1, enableTotalRecordCount = true,
            ),
        ).content.let { r -> r.items.orEmpty().map { i ->
            val mins = i.runTimeTicks?.let { (it / 600_000_000L).toInt() }?.takeIf { it > 0 }
            RandomItem(
                id = i.id.toString(), title = i.name.orEmpty(), kind = kindOf(i),
                year = i.productionYear, rating = i.communityRating?.takeIf { it > 0f },
                extent = if (i.type == BaseItemKind.SERIES) i.childCount?.takeIf { it > 0 }?.let { if (it == 1) "1 Staffel" else "$it Staffeln" } ?: "Serie"
                    else mins?.let { dauer(it) },
                official = i.officialRating?.ifBlank { null },
                genres = i.genres.orEmpty().take(3),
                overview = i.overview?.replace(Regex("\\s+"), " ")?.trim()?.ifEmpty { null },
                posterUrl = i.imageTags?.get(ImageType.PRIMARY)?.let { img(api, i.id, ImageType.PRIMARY, it, 420) },
                backdropUrl = i.backdropImageTags?.firstOrNull()?.let { img(api, i.id, ImageType.BACKDROP, it, 1280) },
                logoUrl = i.imageTags?.get(ImageType.LOGO)?.let { img(api, i.id, ImageType.LOGO, it, 640) },
            )
        } to (r.totalRecordCount ?: 0) }
    }

    /** Genres zur Auswahl: Merkliste → die dort vorkommen (häufigste zuerst) · Bibliothek → alle (alphabetisch) */
    suspend fun randomGenres(s: Session, src: String): List<String> = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        if (src == "wl") {
            val its = api.itemsApi.getItems(
                GetItemsRequest(userId = uid, recursive = true, filters = listOf(ItemFilter.LIKES), fields = listOf(ItemFields.GENRES), enableImages = false, limit = 1000),
            ).content.items.orEmpty()
            its.flatMap { it.genres.orEmpty() }.groupingBy { it }.eachCount().entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() }).map { it.key }
        } else {
            api.genresApi.getGenres(
                org.jellyfin.sdk.model.api.request.GetGenresRequest(
                    userId = uid, includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES), sortBy = listOf(ItemSortBy.SORT_NAME), enableImages = false,
                ),
            ).content.items.orEmpty().mapNotNull { it.name?.ifBlank { null } }
        }
    }

    /**
     * Ausgangstitel für „Für dich“ (Anfragen): zuletzt geschaute Filme, Serien mit zuletzt gesehenen Folgen und die
     * Merkliste – jeweils mit TMDB-Nummer und Gewicht (kürzlich Gesehenes zählt mehr).
     */
    /** Serien, die man gerade schaut (mind. zwei gesehene Folgen, zuletzt geschaute zuerst): TMDB-Nummer und Name */
    suspend fun watchedShows(s: Session, max: Int = 24): List<Pair<Int, String>> = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        val eps = api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.EPISODE), filters = listOf(ItemFilter.IS_PLAYED),
            sortBy = listOf(ItemSortBy.DATE_PLAYED), sortOrder = listOf(SortOrder.DESCENDING), limit = 400, enableImages = false)).content.items.orEmpty()
        val sids = eps.groupingBy { it.seriesId }.eachCount().filter { it.key != null && it.value >= 2 }.keys.filterNotNull()
        val order = eps.mapNotNull { it.seriesId }.distinct().filter { it in sids }.take(max)
        if (order.isEmpty()) return@withContext emptyList()
        api.itemsApi.getItems(GetItemsRequest(userId = uid, ids = order, fields = listOf(ItemFields.PROVIDER_IDS), enableImages = false)).content.items.orEmpty()
            .sortedBy { order.indexOf(it.id) }
            .mapNotNull { i -> i.providerIds?.entries?.firstOrNull { it.key.equals("Tmdb", true) }?.value?.toIntOrNull()?.let { it to i.name.orEmpty() } }
    }

    /** Filmreihen in der Bibliothek (TMDB-Sammlung → wie viele Teile man hat), die größten zuerst */
    suspend fun movieCollections(s: Session): List<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        val api = api(s)
        api.itemsApi.getItems(GetItemsRequest(userId = UUID.fromString(s.userId), recursive = true, includeItemTypes = listOf(BaseItemKind.MOVIE), fields = listOf(ItemFields.PROVIDER_IDS),
            enableImages = false, enableUserData = false)).content.items.orEmpty()
            .mapNotNull { i -> i.providerIds?.entries?.firstOrNull { it.key.equals("TmdbCollection", true) }?.value?.toIntOrNull() }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    /**
     * Auswahl für „Was gefällt dir?“: die bestbewerteten Filme und Serien der Bibliothek (nur mit TMDB-Nummer und Poster),
     * zwei Filme auf eine Serie gemischt – Bekanntes zuerst, damit man schnell ein paar findet.
     */
    suspend fun tasteCandidates(s: Session): List<TasteItem> = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        suspend fun get(kind: BaseItemKind, n: Int) = runCatching {
            api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, includeItemTypes = listOf(kind), sortBy = listOf(ItemSortBy.COMMUNITY_RATING, ItemSortBy.SORT_NAME),
                sortOrder = listOf(SortOrder.DESCENDING), limit = n, fields = listOf(ItemFields.PROVIDER_IDS), enableUserData = false)).content.items.orEmpty()
        }.getOrDefault(emptyList()).mapNotNull { i ->
            val t = i.providerIds?.entries?.firstOrNull { it.key.equals("Tmdb", true) }?.value?.toIntOrNull() ?: return@mapNotNull null
            val p = i.imageTags?.get(ImageType.PRIMARY)?.let { img(api, i.id, ImageType.PRIMARY, it, 300) } ?: return@mapNotNull null
            TasteItem(if (kind == BaseItemKind.SERIES) "serie" else "film", t, i.name.orEmpty(), i.productionYear, p)
        }
        val (m, sr) = coroutineScope { val a = async { get(BaseItemKind.MOVIE, 140) }; val b = async { get(BaseItemKind.SERIES, 70) }; a.await() to b.await() }
        buildList {
            var i = 0; var j = 0
            while (i < m.size || j < sr.size) {
                repeat(2) { if (i < m.size) add(m[i++]) }
                if (j < sr.size) add(sr[j++])
            }
        }.distinctBy { it.art + it.tmdb }
    }

    /** Verlauf für „Für dich“: alles Geschaute mit Genres, Schlagworten und Regie, dazu die Genres der ganzen Bibliothek */
    class TasteHistory(val seen: List<Watched>, val all: Map<String, Watched>)

    /**
     * Der ganze Verlauf, nicht nur die letzten Titel. Filme zählen, wenn sie zu Ende geschaut sind; Serien nach dem Anteil, den
     * man gesehen hat (unter drei Folgen gar nicht); Merkliste und mehrfach Geschautes etwas mehr, lange Vergangenes etwas weniger.
     */
    suspend fun tasteHistory(s: Session): TasteHistory = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        val now = java.time.LocalDateTime.now()
        fun id(i: BaseItemDto, k: String) = i.providerIds?.entries?.firstOrNull { it.key.equals(k, true) }?.value?.toIntOrNull()
        fun days(t: java.time.LocalDateTime?) = t?.let { java.time.Duration.between(it, now).toDays().toDouble() } ?: 700.0
        fun row(i: BaseItemDto, art: String, w: Double, regie: List<String> = emptyList()) = id(i, "Tmdb")?.let {
            Watched(art, it, i.name.orEmpty(), i.genres.orEmpty(), i.tags.orEmpty().map { t -> t.lowercase() }, regie, w, id(i, "TmdbCollection"))
        }
        fun extra(i: BaseItemDto) = (if (i.userData?.isFavorite == true || i.userData?.likes == true) 1.0 else 0.0) + (if ((i.userData?.playCount ?: 0) > 1) 0.3 else 0.0)
        coroutineScope {
            val films = async {
                api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.MOVIE), sortBy = listOf(ItemSortBy.DATE_PLAYED), sortOrder = listOf(SortOrder.DESCENDING),
                    limit = 4000, fields = listOf(ItemFields.PROVIDER_IDS, ItemFields.GENRES, ItemFields.TAGS), enableImages = false, enableTotalRecordCount = false)).content.items.orEmpty()
            }
            // Regie kommt nur mit der ganzen Besetzung – deshalb nur für die zuletzt geschauten
            val regie = async {
                runCatching {
                    api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.MOVIE), filters = listOf(ItemFilter.IS_PLAYED), sortBy = listOf(ItemSortBy.DATE_PLAYED),
                        sortOrder = listOf(SortOrder.DESCENDING), limit = 160, fields = listOf(ItemFields.PEOPLE), enableImages = false, enableTotalRecordCount = false)).content.items.orEmpty()
                        .associate { i -> i.id to i.people.orEmpty().filter { it.type == PersonKind.DIRECTOR }.mapNotNull { it.name } }
                }.getOrDefault(emptyMap())
            }
            val shows = async {
                api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.SERIES), limit = 2000,
                    fields = listOf(ItemFields.PROVIDER_IDS, ItemFields.GENRES, ItemFields.TAGS, ItemFields.RECURSIVE_ITEM_COUNT), enableImages = false, enableTotalRecordCount = false)).content.items.orEmpty()
            }
            val eps = async {
                runCatching {
                    api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.EPISODE), filters = listOf(ItemFilter.IS_PLAYED), sortBy = listOf(ItemSortBy.DATE_PLAYED),
                        sortOrder = listOf(SortOrder.DESCENDING), limit = 600, enableImages = false, enableTotalRecordCount = false)).content.items.orEmpty()
                }.getOrDefault(emptyList())
            }
            val last = eps.await().groupBy { it.seriesId }.mapValues { (_, l) -> l.maxOf { it.userData?.lastPlayedDate ?: java.time.LocalDateTime.MIN }.takeIf { it != java.time.LocalDateTime.MIN } to l.size }
            val seen = ArrayList<Watched>(); val all = HashMap<String, Watched>()
            films.await().forEach { i ->
                val x = extra(i); val done = i.userData?.played == true
                val w = ((if (done) 1.0 else 0.0) + x) * TasteProfile.recent(if (done) days(i.userData?.lastPlayedDate) else 200.0)
                row(i, "film", w, regie.await()[i.id].orEmpty())?.let { r -> all[r.key] = r; if (w > 0) seen += r }
            }
            shows.await().forEach { i ->
                val total = i.recursiveItemCount ?: 0
                val n = maxOf(total - (i.userData?.unplayedItemCount ?: total), last[i.id]?.second ?: 0)
                // abgebrochen zählt wenig, dabeigeblieben voll (40 % oder zwanzig Folgen)
                val part = if (n < 3) 0.0 else maxOf(n / 20.0, if (total > 0) n / (total * 0.4) else 0.0).coerceIn(0.25, 1.0)
                val w = (part * 1.1 + extra(i)) * TasteProfile.recent(days(last[i.id]?.first))
                row(i, "serie", w)?.let { r -> all[r.key] = r; if (w > 0) seen += r }
            }
            TasteHistory(seen.distinctBy { it.key }, all)
        }
    }

    // ---- eigene Suche (data/SearchEngine.kt) ----

    private fun ixRow(i: BaseItemDto): IxRow? {
        val k = when (i.type) { BaseItemKind.MOVIE -> "m"; BaseItemKind.SERIES -> "s"; BaseItemKind.BOX_SET -> "c"; else -> return null }
        return IxRow(
            id = i.id.toString(), k = k, name = i.name.orEmpty(), orig = i.originalTitle?.takeIf { it != i.name }.orEmpty(), y = i.productionYear ?: 0,
            pt = i.imageTags?.get(ImageType.PRIMARY).orEmpty(), bt = i.backdropImageTags?.firstOrNull().orEmpty(), lt = i.imageTags?.get(ImageType.LOGO).orEmpty(),
            played = i.userData?.played == true, cont = i.status == "Continuing", end = i.endDate?.year ?: 0,
            unplayed = i.userData?.unplayedItemCount ?: 0, cr = i.communityRating?.toDouble() ?: 0.0, rt = i.criticRating?.toDouble() ?: 0.0,
        )
    }

    /** Verzeichnis der Bibliothek (Filme, Serien, Sammlungen) – ganz oder nur, was sich seit since geändert hat (auch gesehen/ungesehen) */
    suspend fun searchIndex(s: Session, since: java.time.LocalDateTime?): List<IxRow> = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        fun req(a: java.time.LocalDateTime?, b: java.time.LocalDateTime?) = GetItemsRequest(
            userId = uid, recursive = true, includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.BOX_SET),
            fields = listOf(ItemFields.ORIGINAL_TITLE), enableImageTypes = listOf(ImageType.PRIMARY, ImageType.BACKDROP, ImageType.LOGO), imageTypeLimit = 1,
            enableUserData = true, enableTotalRecordCount = false, sortBy = listOf(ItemSortBy.SORT_NAME), minDateLastSaved = a, minDateLastSavedForUser = b,
        )
        if (since == null) api.itemsApi.getItems(req(null, null)).content.items.orEmpty().mapNotNull(::ixRow)
        else coroutineScope {
            val a = async { api.itemsApi.getItems(req(since, null)).content.items.orEmpty() }
            val b = async { api.itemsApi.getItems(req(null, since)).content.items.orEmpty() }
            (a.await() + b.await()).mapNotNull(::ixRow)
        }
    }

    /** Server zu einem Begriff: Titel (Neues seit dem Verzeichnis), Folgen, Personen – gleichzeitig gefragt */
    suspend fun searchServer(s: Session, q: String): ServerHits = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        coroutineScope {
            val items = async {
                runCatching {
                    api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, searchTerm = q, includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.BOX_SET),
                        limit = 30, fields = listOf(ItemFields.ORIGINAL_TITLE), enableImageTypes = listOf(ImageType.PRIMARY, ImageType.BACKDROP, ImageType.LOGO),
                        imageTypeLimit = 1, enableTotalRecordCount = false)).content.items.orEmpty()
                }.getOrNull()
            }
            val eps = async {
                runCatching {
                    api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, searchTerm = q, includeItemTypes = listOf(BaseItemKind.EPISODE), limit = 24, isMissing = false,
                        enableImageTypes = listOf(ImageType.PRIMARY, ImageType.THUMB, ImageType.BACKDROP), imageTypeLimit = 1,
                        enableTotalRecordCount = false)).content.items.orEmpty().map { e ->
                        EpRow(e.id.toString(), e.name.orEmpty(), e.seriesName.orEmpty(), e.parentIndexNumber, e.indexNumber, wideImage(api, e, true), e.userData?.played == true)
                    }
                }.getOrNull()
            }
            val people = async {
                runCatching {
                    api.personsApi.getPersons(org.jellyfin.sdk.model.api.request.GetPersonsRequest(searchTerm = q, limit = 12, userId = uid)).content.items.orEmpty().map { p ->
                        PeRow(p.id.toString(), p.name.orEmpty(), p.imageTags?.get(ImageType.PRIMARY)?.let { img(api, p.id, ImageType.PRIMARY, it, 240) })
                    }
                }.getOrNull()
            }
            val it = items.await(); val e = eps.await(); val p = people.await()
            if (it == null && e == null && p == null) throw java.io.IOException("Server antwortet nicht")
            ServerHits(
                System.currentTimeMillis(), it.orEmpty().mapNotNull(::ixRow), e.orEmpty(), p.orEmpty(),
            )
        }
    }

    /** Bildadresse für einen Eintrag des Verzeichnisses (type: Primary, Backdrop, Logo) */
    fun imageUrl(s: Session, id: String, type: String, tag: String, w: Int): String? {
        if (tag.isEmpty()) return null
        val t = when (type) { "Backdrop" -> ImageType.BACKDROP; "Logo" -> ImageType.LOGO; else -> ImageType.PRIMARY }
        return runCatching { img(api(s), UUID.fromString(id), t, tag, w) }.getOrNull()
    }

    /** Stöbern: die größten Genres der Bibliothek (Comedy + Komödie → eine Kachel, öffnet das größere) */
    suspend fun browseGenres(s: Session): List<GenreTile> = withContext(Dispatchers.IO) {
        val r = api(s).genresApi.getGenres(org.jellyfin.sdk.model.api.request.GetGenresRequest(userId = UUID.fromString(s.userId),
            includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES), fields = listOf(ItemFields.ITEM_COUNTS), enableImages = false,
            sortBy = listOf(ItemSortBy.SORT_NAME))).content.items.orEmpty()
        data class G(var id: String, val name: String, var n: Int, var best: Int)
        val by = LinkedHashMap<String, G>()
        r.forEach { g ->
            val n = ((g.movieCount ?: 0) + (g.seriesCount ?: 0)).takeIf { it > 0 } ?: g.childCount ?: 0
            val lab = genreDe(g.name.orEmpty())
            if (lab.isEmpty()) return@forEach
            val x = by.getOrPut(lab.lowercase()) { G(g.id.toString(), lab, 0, -1) }
            x.n += n
            if (n > x.best) { x.best = n; x.id = g.id.toString() }
        }
        val prio = listOf("Action", "Komödie", "Drama", "Krimi", "Science-Fiction", "Animation", "Thriller", "Dokumentation", "Abenteuer", "Horror", "Familie", "Fantasy")
        by.values.sortedWith(compareByDescending<G> { it.n }.thenBy { prio.indexOf(it.name).let { i -> if (i < 0) 99 else i } })
            .filter { it.n == 0 || it.n >= 3 }.take(16).let { l ->
                // je Genre das Bild eines gut bewerteten Titels, keins doppelt; am liebsten einer, bei dem das Genre vorne steht
                val arts = runCatching {
                    api(s).itemsApi.getItems(GetItemsRequest(userId = UUID.fromString(s.userId), recursive = true, includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                        fields = listOf(ItemFields.GENRES), sortBy = listOf(ItemSortBy.COMMUNITY_RATING, ItemSortBy.SORT_NAME), sortOrder = listOf(SortOrder.DESCENDING), limit = 400,
                        enableImageTypes = listOf(ImageType.BACKDROP), imageTypeLimit = 1, enableUserData = false, enableTotalRecordCount = false)).content.items.orEmpty()
                }.getOrDefault(emptyList()).filter { !it.backdropImageTags.isNullOrEmpty() }.map { it to it.genres.orEmpty().map(::genreDe) }
                val used = HashSet<UUID>()
                l.map { g ->
                    val free = arts.filter { it.first.id !in used }
                    val a = (free.firstOrNull { it.second.firstOrNull() == g.name } ?: free.firstOrNull { g.name in it.second })?.first
                    a?.let { used += it.id }
                    GenreTile(g.id, g.name, a?.id?.toString().orEmpty(), a?.backdropImageTags?.firstOrNull().orEmpty())
                }
            }
    }

    /** Kalender: kommende Folgen der Serien in der Bibliothek (Jellyfin kennt sie aus den Metadaten) */
    suspend fun upcoming(s: Session): List<CalEntry> = withContext(Dispatchers.IO) {
        val api = api(s)
        val today = java.time.LocalDate.now()
        api.tvShowsApi.getUpcomingEpisodes(
            org.jellyfin.sdk.model.api.request.GetUpcomingEpisodesRequest(userId = UUID.fromString(s.userId), limit = 200, enableImageTypes = listOf(ImageType.PRIMARY, ImageType.THUMB, ImageType.BACKDROP), imageTypeLimit = 1),
        ).content.items.orEmpty().mapNotNull { i ->
            val d = i.premiereDate?.toLocalDate() ?: return@mapNotNull null
            if (d.isBefore(today)) return@mapNotNull null
            val sn = i.parentIndexNumber; val en = i.indexNumber
            CalEntry(
                id = i.id.toString(), kind = Kind.EPISODE, title = i.seriesName ?: i.name.orEmpty(),
                sub = listOfNotNull(if (sn != null && en != null) "S$sn:E$en" else null, i.name?.takeIf { it.isNotBlank() && !it.matches(Regex("(?i)(folge|episode) \\d+")) && !at.romeserver.nativ.feature.requests.ForYou.strange(it) }).joinToString(" · "),
                imageUrl = wideImage(api, i, false), date = d, seriesId = i.seriesId?.toString(),
                poster = i.seriesId?.let { sid -> i.seriesPrimaryImageTag?.let { img(api, sid, ImageType.PRIMARY, it, 300) } },
            )
        }
    }

    /** Person: Angaben und was es von ihr in der Bibliothek gibt */
    suspend fun person(s: Session, id: String): PersonInfo = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        val pid = UUID.fromString(id)
        coroutineScope {
            val p = async { runCatching { api.userLibraryApi.getItem(itemId = pid, userId = uid).content }.getOrNull() }
            val items = async {
                runCatching {
                    api.itemsApi.getItems(GetItemsRequest(userId = uid, recursive = true, personIds = listOf(pid), includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                        sortBy = listOf(ItemSortBy.PRODUCTION_YEAR, ItemSortBy.SORT_NAME), sortOrder = listOf(SortOrder.DESCENDING),
                        fields = listOf(ItemFields.PROVIDER_IDS, ItemFields.PEOPLE, ItemFields.GENRES),
                        enableImageTypes = listOf(ImageType.PRIMARY, ImageType.BACKDROP, ImageType.LOGO), imageTypeLimit = 1)).content.items.orEmpty().map { x ->
                        val me = x.people.orEmpty().filter { it.id == pid }
                        PersonWork(
                            posterCard(api, x), x.type == BaseItemKind.SERIES, pid(x, "Tmdb"),
                            x.premiereDate?.toLocalDate()?.toString() ?: x.productionYear?.toString(),
                            me.map { if (it.type == org.jellyfin.sdk.model.api.PersonKind.GUEST_STAR) "Actor" else it.type.serialName }.distinct(),
                            me.firstNotNullOfOrNull { it.role?.ifBlank { null } }, x.genres.orEmpty().map(::genreDe).toSet(),
                        )
                    }
                }.getOrDefault(emptyList())
            }
            val i = p.await()
            val fmt = java.time.format.DateTimeFormatter.ofPattern("d. MMMM yyyy", java.util.Locale.GERMAN)
            PersonInfo(
                name = i?.name.orEmpty(),
                imageUrl = i?.imageTags?.get(ImageType.PRIMARY)?.let { img(api, pid, ImageType.PRIMARY, it, 500) },
                overview = i?.overview?.ifBlank { null },
                born = i?.premiereDate?.toLocalDate()?.format(fmt),
                died = i?.endDate?.toLocalDate()?.format(fmt),
                place = i?.productionLocations?.firstOrNull(),
                works = items.await(),
                tmdb = i?.providerIds?.entries?.firstOrNull { it.key.equals("Tmdb", true) }?.value?.toIntOrNull(),
            )
        }
    }

    /** Person der Bibliothek zu einer TMDB-Nummer (über den Namen gesucht, an der TMDB-Nummer erkannt) */
    suspend fun findPerson(s: Session, name: String, tmdb: Int): String? = withContext(Dispatchers.IO) {
        runCatching {
            api(s).personsApi.getPersons(org.jellyfin.sdk.model.api.request.GetPersonsRequest(searchTerm = name, limit = 10, userId = UUID.fromString(s.userId), fields = listOf(ItemFields.PROVIDER_IDS)))
                .content.items.orEmpty().let { l ->
                    l.firstOrNull { p -> p.providerIds?.entries?.any { it.key.equals("Tmdb", true) && it.value == tmdb.toString() } == true }
                        ?: l.singleOrNull { it.name.equals(name, true) && it.providerIds.isNullOrEmpty() }
                }?.id?.toString()
        }.getOrNull()
    }

    /** Medieninfo aus der ersten Version (Medienquelle) des Titels */
    private fun mediaInfo(i: BaseItemDto): MediaInfo? {
        val sources = i.mediaSources.orEmpty()
        val src = sources.firstOrNull() ?: return null
        val all = src.mediaStreams ?: i.mediaStreams.orEmpty()
        val video = all.firstOrNull { it.type == MediaStreamType.VIDEO }
        val auds = all.filter { it.type == MediaStreamType.AUDIO }
        val subs = all.filter { it.type == MediaStreamType.SUBTITLE }
        val de = java.util.Locale.GERMAN
        fun f1(v: Double) = String.format(de, "%.1f", v)

        val res = video?.width?.let { w -> val h = video.height ?: 0; when { w >= 3800 || h >= 2100 -> "4K"; w >= 1900 || h >= 1060 -> "1080p"; w >= 1260 || h >= 700 -> "720p"; else -> "SD" } }
        val range = video?.videoRangeType?.name.orEmpty().let { r ->
            when {
                r.startsWith("DOVI") -> "Dolby Vision"
                r == "HDR10_PLUS" -> "HDR10+"
                r.startsWith("HDR10") -> "HDR10"
                r == "HLG" -> "HLG"
                else -> null
            }
        }
        fun vcodec(c: String?) = when (c?.lowercase()) { "hevc", "h265" -> "HEVC"; "h264", "avc" -> "H.264"; "av1" -> "AV1"; "vp9" -> "VP9"; "mpeg2video" -> "MPEG-2"; null -> null; else -> c.uppercase() }
        fun acodec(s: org.jellyfin.sdk.model.api.MediaStream): String {
            val p = s.profile.orEmpty()
            return when (s.codec?.lowercase()) {
                "eac3" -> "Dolby Digital+"; "ac3" -> "Dolby Digital"; "truehd" -> "Dolby TrueHD"
                "dts" -> when { p.contains("MA", true) -> "DTS-HD MA"; p.contains("HRA", true) || p.contains("HD", true) -> "DTS-HD"; p.contains("X", false) -> "DTS:X"; else -> "DTS" }
                "aac" -> "AAC"; "flac" -> "FLAC"; "opus" -> "Opus"; "mp3" -> "MP3"; "pcm_s16le", "pcm_s24le" -> "PCM"; "vorbis" -> "Vorbis"
                else -> s.codec?.uppercase() ?: "?"
            }
        }
        fun atmos(s: org.jellyfin.sdk.model.api.MediaStream) = s.profile.orEmpty().contains("Atmos", true) || s.displayTitle.orEmpty().contains("Atmos", true)
        fun ch(n: Int?) = when { n == null -> null; n >= 8 -> "7.1"; n >= 6 -> "5.1"; n == 2 -> "Stereo"; n == 1 -> "Mono"; else -> "$n Kanäle" }

        // „bester“ Ton = meiste Kanäle, Atmos bevorzugt – der steht für die Tonart
        val best = auds.maxByOrNull { (it.channels ?: 0) * 10 + if (atmos(it)) 5 else 0 }
        fun short(c: String?) = SHORT[c?.lowercase().orEmpty()] ?: c?.take(2)?.uppercase()?.takeIf { it.isNotBlank() && c.lowercase() != "und" } ?: "?"
        fun size(b: Long) = if (b >= 1_073_741_824L) "${f1(b / 1_073_741_824.0)} GB" else "${b / 1_048_576} MB"
        // Gesamtbitrate der Datei; fehlt sie, wenigstens die des Bildes
        val rate = (src.bitrate ?: video?.bitRate)?.takeIf { it > 0 }
        val tiles = buildList {
            res?.let { add("res" to it) }
            range?.let { add("hdr" to it) }
            video?.let { v -> vcodec(v.codec)?.let { add("video" to (it + (v.bitDepth?.takeIf { b -> b >= 10 }?.let { b -> " $b Bit" } ?: ""))) } }
            best?.let { a -> add("audio" to listOfNotNull(acodec(a) + (if (atmos(a)) " Atmos" else ""), ch(a.channels)).joinToString(" ")) }
            if (auds.isNotEmpty()) add(MediaInfo.LANG to auds.map { short(it.language) }.distinct().take(4).joinToString(" · "))
            if (subs.isNotEmpty()) add(MediaInfo.SUBS to "UT " + subs.filter { !it.isForced }.ifEmpty { subs }.map { short(it.language) }.distinct().take(4).joinToString(" · "))
            rate?.let { add("rate" to "${f1(it / 1e6)} Mbit/s") }
            src.size?.let { add("size" to size(it)) }
            releaseGroup(src.path ?: src.name)?.let { add(MediaInfo.GROUP to it) }
            if (sources.size > 1) add("versions" to "${sources.size} Versionen")
        }
        return MediaInfo(tiles)
    }

    /** „Lief sonntags um 21:00“ (beendet) bzw. „Läuft sonntags um 21:00“ – Sendetag und -zeit aus Jellyfin */
    private fun airTime(i: BaseItemDto): String? {
        val days = i.airDays.orEmpty()
        val t = i.airTime?.trim()?.ifEmpty { null }?.let { raw ->
            // „9:00 PM“ oder „21:00“ → 21:00
            runCatching {
                val m = Regex("""(\d{1,2}):(\d{2})\s*([AaPp][Mm])?""").find(raw)!!
                var h = m.groupValues[1].toInt()
                val ap = m.groupValues[3].lowercase()
                if (ap == "pm" && h < 12) h += 12
                if (ap == "am" && h == 12) h = 0
                "%02d:%s".format(h, m.groupValues[2])
            }.getOrNull()
        }
        if (days.isEmpty() && t == null) return null
        val names = mapOf(
            DayOfWeek.MONDAY to "montags", DayOfWeek.TUESDAY to "dienstags", DayOfWeek.WEDNESDAY to "mittwochs", DayOfWeek.THURSDAY to "donnerstags",
            DayOfWeek.FRIDAY to "freitags", DayOfWeek.SATURDAY to "samstags", DayOfWeek.SUNDAY to "sonntags",
        )
        val d = when (days.size) {
            0 -> null
            7 -> "täglich"
            else -> days.mapNotNull { names[it] }.let { if (it.size > 1) it.dropLast(1).joinToString(", ") + " und " + it.last() else it.first() }
        }
        val verb = if (i.status.equals("Ended", true)) "Lief" else "Läuft"
        return listOfNotNull(verb, d, t?.let { "um $it" }).joinToString(" ")
    }

    /** Folgenseite: Kennung, Datum, Technik in Kurzform (wie im Web: 1080p · HDR · HEVC · DD+ · 5.1 · Mbps · UT · Größe), Spuren */
    private fun episodeInfo(api: ApiClient, i: BaseItemDto, lang: at.romeserver.nativ.player.LangMemory?): EpisodeInfo {
        val src = i.mediaSources?.firstOrNull()
        val all = src?.mediaStreams ?: i.mediaStreams.orEmpty()
        val video = all.firstOrNull { it.type == MediaStreamType.VIDEO }
        val auds = all.filter { it.type == MediaStreamType.AUDIO }
        val subs = all.filter { it.type == MediaStreamType.SUBTITLE }
        val defA = src?.defaultAudioStreamIndex
        val audio = auds.firstOrNull { it.index == defA } ?: auds.firstOrNull { it.isDefault } ?: auds.firstOrNull()
        val q = video?.width?.let { w -> when { w >= 3800 -> "4K"; w >= 1900 -> "1080p"; w >= 1260 -> "720p"; else -> "SD" } }
        val tech = buildList {
            if (video != null) {
                q?.let { add(it) }
                val rt = video.videoRangeType?.name.orEmpty()
                if (rt.startsWith("DOVI")) add("Dolby Vision") else if (rt.startsWith("HDR") || rt == "HLG") add("HDR")
                video.codec?.let { add(it.uppercase().replace("H264", "H.264").replace("H265", "H.265")) }
            }
            if (audio != null) {
                val ac = audio.codec.orEmpty().lowercase()
                add(mapOf("eac3" to "DD+", "ac3" to "DD", "truehd" to "TrueHD", "dts" to "DTS", "aac" to "AAC", "flac" to "FLAC", "opus" to "Opus", "mp3" to "MP3")[ac] ?: ac.uppercase())
                audio.channels?.let { ch -> add(when { ch >= 8 -> "7.1"; ch >= 6 -> "5.1"; ch == 2 -> "Stereo"; ch == 1 -> "Mono"; else -> "$ch Kan." }) }
            }
            src?.bitrate?.let { add(String.format(java.util.Locale.GERMANY, "%.1f Mbit/s", it / 1e6)) }
            if (subs.isNotEmpty()) add("UT")
            src?.size?.let { b -> add(if (b >= 1_073_741_824L) String.format(java.util.Locale.GERMANY, "%.1f GB", b / 1_073_741_824.0) else "${b / 1_048_576} MB") }
        }.filter { it.isNotBlank() }
        // vorgewählt: was der Player nehmen würde (gemerkte Sprache der Serie, sonst Jellyfins Vorgabe)
        val pick = lang?.pick(i.seriesId?.toString(), all)
        val ticks = i.runTimeTicks ?: 0L
        val sn = i.parentIndexNumber; val en = i.indexNumber
        return EpisodeInfo(
            seriesId = i.seriesId?.toString().orEmpty(),
            seriesName = i.seriesName.orEmpty(),
            seasonId = i.seasonId?.toString(),
            seasonName = i.seasonName,
            code = if (sn != null && en != null) "S$sn:E$en" else "",
            still = episodeCard(api, i).imageUrl,
            clock = ticks.takeIf { it > 0 }?.let { t -> val sec = t / 10_000_000; val h = sec / 3600; val m = sec % 3600 / 60; if (h > 0) "%d:%02d:%02d".format(h, m, sec % 60) else "%d:%02d".format(m, sec % 60) },
            date = i.premiereDate?.let { "%02d.%02d.%d".format(it.dayOfMonth, it.monthValue, it.year) },
            minutes = (ticks / 600_000_000L).toInt().takeIf { it > 0 },
            rating = i.communityRating?.takeIf { it > 0f },
            quality = q,
            positionMs = (i.userData?.playbackPositionTicks ?: 0L) / 10_000L,
            runtimeMs = ticks / 10_000L,
            tech = tech,
            audio = auds.map { TrackChoice(it.index, it.displayTitle ?: it.language ?: "Spur ${it.index}") },
            subs = subs.map { TrackChoice(it.index, it.displayTitle ?: it.language ?: "Untertitel ${it.index}") },
            audioDefault = pick?.audio ?: audio?.index,
            subDefault = pick?.sub ?: (src?.defaultSubtitleStreamIndex ?: -1),
        )
    }

    // Alle Folgen einer Serie (für die Folgenseite: Staffelreihe und Wischen zur Nachbarfolge über Staffelgrenzen) –
    // kurz im Speicher, damit die nächste Folge sofort dasteht
    private val allEps = object : LinkedHashMap<String, Pair<Long, List<EpisodeCard>>>(8, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Pair<Long, List<EpisodeCard>>>?) = size > 6
    }

    fun cachedSeriesEpisodes(seriesId: String): List<EpisodeCard>? = synchronized(allEps) { allEps[seriesId]?.second }

    suspend fun seriesEpisodes(s: Session, seriesId: String, maxAgeMs: Long = 60_000): List<EpisodeCard> = withContext(Dispatchers.IO) {
        synchronized(allEps) { allEps[seriesId] }?.let { (t, l) -> if (System.currentTimeMillis() - t < maxAgeMs) return@withContext l }
        val api = api(s)
        val l = api.tvShowsApi.getEpisodes(
            GetEpisodesRequest(seriesId = UUID.fromString(seriesId), userId = UUID.fromString(s.userId), fields = listOf(ItemFields.OVERVIEW)),
        ).content.items.orEmpty().map { episodeCard(api, it) }
        synchronized(allEps) { allEps[seriesId] = System.currentTimeMillis() to l }
        l
    }

    @Volatile private var userImg: Pair<String, String?>? = null

    /** Profilbild des angemeldeten Benutzers (für den Knopf oben rechts); einmal je Sitzung geholt */
    /** Profilbild, soweit schon bekannt – Seiten zeigen es damit im ersten Bild, statt es nachzureichen */
    fun userImageNow(): String? = userImg?.second

    suspend fun userImage(s: Session): String? = withContext(Dispatchers.IO) {
        userImg?.let { (uid, url) -> if (uid == s.userId) return@withContext url }
        val api = api(s)
        // nur merken, wenn der Server geantwortet hat – sonst blieb nach einem Start ohne Verbindung (oder mitten im
        // Wechsel Heimnetz/Tailscale) das Profilbild für immer leer
        val tag = api.userApi.getCurrentUser().content.primaryImageTag
        val url = tag?.let { api.imageApi.getUserImageUrl(userId = UUID.fromString(s.userId), tag = it) }
        userImg = s.userId to url
        url
    }

    suspend fun similar(s: Session, id: String): List<MediaCard> = withContext(Dispatchers.IO) {
        val api = api(s)
        runCatching {
            api.libraryApi.getSimilarItems(GetSimilarItemsRequest(itemId = UUID.fromString(id), userId = UUID.fromString(s.userId), limit = 16))
                .content.items.orEmpty().map { posterCard(api, it) }
        }.getOrDefault(emptyList())
    }

    suspend fun episodes(s: Session, seriesId: String, seasonId: String): List<EpisodeCard> = withContext(Dispatchers.IO) {
        val api = api(s)
        api.tvShowsApi.getEpisodes(
            GetEpisodesRequest(
                seriesId = UUID.fromString(seriesId), userId = UUID.fromString(s.userId), seasonId = UUID.fromString(seasonId),
                fields = listOf(ItemFields.OVERVIEW),
            ),
        ).content.items.orEmpty().map { episodeCard(api, it) }
    }

    private fun episodeCard(api: ApiClient, e: BaseItemDto): EpisodeCard {
        val n = e.indexNumber
        // Standbild der Folge, sonst Thumb/Hintergrund der Serie (noch nicht erschienene Folgen)
        val image = e.imageTags?.get(ImageType.PRIMARY)?.let { img(api, e.id, ImageType.PRIMARY, it, 640) }
            ?: run { val tid = e.parentThumbItemId; val tt = e.parentThumbImageTag; if (tid != null && tt != null) img(api, tid, ImageType.THUMB, tt, 640) else null }
            ?: run { val bid = e.parentBackdropItemId; val bt = e.parentBackdropImageTags?.firstOrNull(); if (bid != null && bt != null) img(api, bid, ImageType.BACKDROP, bt, 640) else null }
        return EpisodeCard(
            id = e.id.toString(),
            title = e.name.orEmpty(),
            label = if (n != null) "Folge $n" else "",
            overview = e.overview?.ifBlank { null },
            imageUrl = image,
            runtime = runtime(e.runTimeTicks),
            progress = e.userData?.playedPercentage?.let { (it / 100.0).toFloat() }?.takeIf { it > 0f && e.userData?.played != true },
            played = e.userData?.played == true,
            rating = e.communityRating?.takeIf { it > 0f },
            index = n,
            season = e.parentIndexNumber,
            minutes = ((e.runTimeTicks ?: 0L) / 600_000_000L).toInt().takeIf { it > 0 },
            seasonId = e.seasonId?.toString(),
        )
    }

    /** Merkliste = Jellyfins „Gefällt mir“ (wie im Web – alles, was dort gemerkt ist, ist auch hier) */
    suspend fun merkliste(s: Session): List<MediaCard> = withContext(Dispatchers.IO) {
        val api = api(s)
        api.itemsApi.getItems(
            GetItemsRequest(
                userId = UUID.fromString(s.userId), recursive = true, limit = 1000, filters = listOf(ItemFilter.LIKES),
                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                sortBy = listOf(ItemSortBy.DATE_CREATED), sortOrder = listOf(SortOrder.DESCENDING),
            ),
        ).content.items.orEmpty().map { posterCard(api, it) }
    }

    /** Inhalt einer Bibliothek (Filme, Serien, Sammlungen …) als Poster, sortiert */
    suspend fun library(s: Session, parentId: String, sort: String): List<MediaCard> = withContext(Dispatchers.IO) {
        val api = api(s)
        val (by, order) = when (sort) {
            "neu" -> listOf(ItemSortBy.DATE_CREATED) to SortOrder.DESCENDING
            "bewertung" -> listOf(ItemSortBy.COMMUNITY_RATING, ItemSortBy.SORT_NAME) to SortOrder.DESCENDING
            "jahr" -> listOf(ItemSortBy.PRODUCTION_YEAR, ItemSortBy.SORT_NAME) to SortOrder.DESCENDING
            else -> listOf(ItemSortBy.SORT_NAME) to SortOrder.ASCENDING
        }
        api.itemsApi.getItems(
            GetItemsRequest(
                userId = UUID.fromString(s.userId), recursive = true,
                // „g:<id>“: alle Titel eines Genres (Stöbern in der Suche) statt einer Bibliothek
                parentId = if (parentId.startsWith("g:")) null else UUID.fromString(parentId),
                genreIds = if (parentId.startsWith("g:")) listOf(UUID.fromString(parentId.removePrefix("g:"))) else null,
                includeItemTypes = if (parentId.startsWith("g:")) listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES) else listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.BOX_SET),
                fields = listOf(ItemFields.GENRES), sortBy = by, sortOrder = listOf(order), limit = 2000,
                enableImageTypes = listOf(ImageType.PRIMARY), imageTypeLimit = 1, enableTotalRecordCount = false,
            ),
        ).content.items.orEmpty().map { i -> posterCard(api, i).copy(genres = i.genres.orEmpty().map(::genreDe).distinct()) }
    }

    /** zufällige Folge einer Serie (Zufallsknopf auf der Detailseite) */
    /** zufällige Folge (ohne Specials); unseen: nur Ungesehenes, falls es welches gibt (Einstellung „Zufällig nur Ungesehenes“) */
    suspend fun randomEpisode(s: Session, seriesId: String, unseen: Boolean = false): String? = withContext(Dispatchers.IO) {
        runCatching {
            val all = api(s).tvShowsApi.getEpisodes(GetEpisodesRequest(seriesId = UUID.fromString(seriesId), userId = UUID.fromString(s.userId), enableImages = false))
                .content.items.orEmpty().filter { (it.parentIndexNumber ?: 1) > 0 }
            val pool = if (unseen) all.filter { it.userData?.played != true }.ifEmpty { all } else all
            pool.randomOrNull()?.id?.toString()
        }.getOrNull()
    }

    suspend fun setPlayed(s: Session, id: String, on: Boolean) = withContext(Dispatchers.IO) {
        val api = api(s)
        val iid = UUID.fromString(id)
        val uid = UUID.fromString(s.userId)
        if (on) api.playStateApi.markPlayedItem(itemId = iid, userId = uid) else api.playStateApi.markUnplayedItem(itemId = iid, userId = uid)
        Unit
    }

    /** mehrere Folgen als gesehen (je einzeln – so bleiben die übrigen der Staffel unberührt), höchstens 6 gleichzeitig */
    suspend fun markPlayedMany(s: Session, ids: List<String>): Int = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        val gate = kotlinx.coroutines.sync.Semaphore(6)
        kotlinx.coroutines.coroutineScope {
            ids.map { id -> async { gate.acquire(); try { runCatching { api.playStateApi.markPlayedItem(itemId = UUID.fromString(id), userId = uid) }.isSuccess } finally { gate.release() } } }
                .awaitAll().count { it }
        }
    }

    /** Gesehen-Stand aller Folgen einer Serie (oder einer Staffel) – für Sicherung und Reparatur */
    suspend fun seenState(s: Session, seriesId: String, seasonId: String? = null): List<SeenSnap> = withContext(Dispatchers.IO) {
        api(s).tvShowsApi.getEpisodes(
            GetEpisodesRequest(
                seriesId = UUID.fromString(seriesId), userId = UUID.fromString(s.userId), seasonId = seasonId?.let { UUID.fromString(it) },
                enableImages = false, enableUserData = true,
            ),
        ).content.items.orEmpty().map { e ->
            val u = e.userData
            SeenSnap(e.id.toString(), u?.played == true, u?.playbackPositionTicks ?: 0, u?.playCount ?: 0, u?.lastPlayedDate?.toString(), e.parentIndexNumber)
        }
    }

    /**
     * Folgen auf einen gesicherten Stand zurücksetzen: ungesehen ganz zurück (auch Datum und Zähler weg), sonst Haken,
     * Stelle, Zähler und Datum genau wie vorher. Nur wenige gleichzeitig, damit der Server nicht stockt.
     */
    suspend fun restoreSeen(s: Session, eps: List<SeenSnap>): Int = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        val gate = kotlinx.coroutines.sync.Semaphore(6)
        kotlinx.coroutines.coroutineScope {
            eps.map { e ->
                async {
                    gate.acquire()
                    try {
                        runCatching {
                            val iid = UUID.fromString(e.id)
                            if (!e.played) api.playStateApi.markUnplayedItem(itemId = iid, userId = uid)
                            if (!e.untouched) api.itemsApi.updateItemUserData(
                                itemId = iid, userId = uid,
                                data = org.jellyfin.sdk.model.api.UpdateUserItemDataDto(
                                    played = e.played, playbackPositionTicks = e.pos, playCount = e.count,
                                    lastPlayedDate = e.last?.let { java.time.LocalDateTime.parse(it) },
                                ),
                            )
                        }.isSuccess
                    } finally { gate.release() }
                }
            }.awaitAll().count { it }
        }
    }

    suspend fun setLiked(s: Session, id: String, on: Boolean) = withContext(Dispatchers.IO) {
        val api = api(s)
        val iid = UUID.fromString(id)
        val uid = UUID.fromString(s.userId)
        if (on) api.userLibraryApi.updateUserItemRating(itemId = iid, userId = uid, likes = true) else api.userLibraryApi.deleteUserItemRating(itemId = iid, userId = uid)
        Unit
    }

    private fun img(api: ApiClient, id: UUID, type: ImageType, tag: String, w: Int): String =
        api.imageApi.getItemImageUrl(itemId = id, imageType = type, tag = tag, maxWidth = sharp(w), quality = 90)

    /** Rechner: Karten und Titelbilder sind dort viel größer als am Handy – entsprechend größere Bilder holen */
    private fun sharp(w: Int): Int = if (!platform.isDesktop) w else when { w >= 1280 -> 2560; w >= 640 -> 1080; w >= 420 -> 720; else -> w * 2 }

    private fun java.time.LocalDateTime.ms() = atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** „Als Nächstes“ mit dem Zeitpunkt, seit dem die Folge da ist (für „Neue Folge“) */
    suspend fun nextEpisodes(s: Session): List<NextEpisode> = withContext(Dispatchers.IO) {
        val api = api(s)
        api.tvShowsApi.getNextUp(GetNextUpRequest(userId = UUID.fromString(s.userId), limit = 200, fields = listOf(ItemFields.DATE_CREATED), enableResumable = false, enableRewatching = false))
            .content.items.orEmpty().mapNotNull { i ->
                NextEpisode(
                    i.id.toString(), i.seriesId?.toString() ?: return@mapNotNull null, i.seriesName ?: return@mapNotNull null, i.parentIndexNumber, i.indexNumber, i.name,
                    i.dateCreated?.ms() ?: 0L, wideImage(api, i, own = true), backdrop(api, i),
                )
            }
    }

    /** wann zuletzt eine Folge dieser Serie geschaut wurde */
    suspend fun lastPlayed(s: Session, seriesId: String): Long? = withContext(Dispatchers.IO) {
        api(s).itemsApi.getItems(GetItemsRequest(
            userId = UUID.fromString(s.userId), parentId = UUID.fromString(seriesId), recursive = true, includeItemTypes = listOf(BaseItemKind.EPISODE), filters = listOf(ItemFilter.IS_PLAYED),
            sortBy = listOf(ItemSortBy.DATE_PLAYED), sortOrder = listOf(SortOrder.DESCENDING), limit = 1, enableImages = false, enableTotalRecordCount = false,
        )).content.items.orEmpty().firstOrNull()?.userData?.lastPlayedDate?.ms()
    }

    private fun backdrop(api: ApiClient, i: BaseItemDto, w: Int = 1280): String? {
        i.backdropImageTags?.firstOrNull()?.let { return img(api, i.id, ImageType.BACKDROP, it, w) }
        val id = i.parentBackdropItemId ?: return null
        return i.parentBackdropImageTags?.firstOrNull()?.let { img(api, id, ImageType.BACKDROP, it, w) }
    }

    /** fürs Widget: Angefangenes, danach die nächsten Folgen; Ausgeblendetes fehlt wie auf der Startseite */
    suspend fun continueItems(s: Session, hidden: (String, MediaCard) -> Boolean): List<ContinueItem> = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        coroutineScope {
            val a = async { api.itemsApi.getResumeItems(userId = uid, limit = 8, fields = listOf(ItemFields.CHAPTERS), mediaTypes = listOf(org.jellyfin.sdk.model.api.MediaType.VIDEO)).content.items.orEmpty() }
            val b = async { runCatching { api.tvShowsApi.getNextUp(GetNextUpRequest(userId = uid, limit = 8, enableResumable = false, enableRewatching = false)).content.items.orEmpty() }.getOrDefault(emptyList()) }
            (a.await().filter { !hidden("resume", wideCard(api, it, own = true)) } + b.await().filter { !hidden("nextup", wideCard(api, it, own = true)) }).distinctBy { it.seriesId ?: it.id }.take(4).map { i ->
                val ep = i.type == BaseItemKind.EPISODE
                val all = ((i.runTimeTicks ?: 0L) / 600_000_000L).toInt()
                val at = ((i.userData?.playbackPositionTicks ?: 0L) / 600_000_000L).toInt()
                val time = if (all <= 0) null else if (at > 0) "noch " + dauer((all - at).coerceAtLeast(1)) else dauer(all)
                val sn = i.parentIndexNumber; val en = i.indexNumber
                val logoId = if (ep) i.parentLogoItemId else i.id
                val logoTag = if (ep) i.parentLogoImageTag else i.imageTags?.get(ImageType.LOGO)
                ContinueItem(
                    id = i.id.toString(), title = (if (ep) i.seriesName else i.name).orEmpty(),
                    line = listOfNotNull(if (ep && sn != null && en != null) "S$sn:E$en" else null, time ?: i.productionYear?.toString()).joinToString(" · "),
                    progress = i.userData?.playedPercentage?.let { (it / 100).toFloat() }?.takeIf { it > 0f && it < 1f }, episode = ep,
                    art = backdrop(api, i) ?: wideImage(api, i), still = wideImage(api, i, own = true),
                    logo = if (logoId != null && logoTag != null) img(api, logoId, ImageType.LOGO, logoTag, 640) else null,
                    moodId = (i.seriesId ?: i.id).toString(),
                )
            }
        }
    }

    /** Bild für Querformat-Karten wie im Web: bei Folgen (own) das eigene Thumb/Standbild, sonst Thumb → Hintergrund → Poster */
    private fun wideImage(api: ApiClient, i: BaseItemDto, own: Boolean = false): String? {
        val w = 640
        val ep = i.type == BaseItemKind.EPISODE
        // angefangener Film: ein Bild aus dem Film nahe der Stelle (wie das Standbild bei Folgen), sonst der Hintergrund ohne Schrift
        if (own && i.type == BaseItemKind.MOVIE && (i.userData?.playbackPositionTicks ?: 0L) > 0L) {
            frameAt(i.chapters.orEmpty().map { (it.startPositionTicks) to it.imageTag }, i.userData?.playbackPositionTicks ?: 0L)?.let { n ->
                return api.imageApi.getItemImageUrl(itemId = i.id, imageType = ImageType.CHAPTER, imageIndex = n, tag = i.chapters?.get(n)?.imageTag, maxWidth = sharp(w), quality = 90)
            }
            i.backdropImageTags?.firstOrNull()?.let { return img(api, i.id, ImageType.BACKDROP, it, w) }
        }
        if (ep && !own) { val pt = i.parentThumbItemId; val ptt = i.parentThumbImageTag; if (pt != null && ptt != null) return img(api, pt, ImageType.THUMB, ptt, w) }
        i.imageTags?.get(ImageType.THUMB)?.let { return img(api, i.id, ImageType.THUMB, it, w) }
        if (ep) i.imageTags?.get(ImageType.PRIMARY)?.let { return img(api, i.id, ImageType.PRIMARY, it, w) }
        i.backdropImageTags?.firstOrNull()?.let { return img(api, i.id, ImageType.BACKDROP, it, w) }
        val pb = i.parentBackdropItemId
        val pbt = i.parentBackdropImageTags?.firstOrNull()
        if (pb != null && pbt != null) return img(api, pb, ImageType.BACKDROP, pbt, w)
        i.imageTags?.get(ImageType.PRIMARY)?.let { return img(api, i.id, ImageType.PRIMARY, it, w) }
        return null
    }

    private fun wideCard(api: ApiClient, i: BaseItemDto, own: Boolean = false): MediaCard {
        val ep = i.type == BaseItemKind.EPISODE
        val sub = if (ep) {
            val s = i.parentIndexNumber
            val e = i.indexNumber
            listOfNotNull(if (s != null && e != null) "S$s:E$e" else null, i.name).joinToString(" · ")
        } else years(i)
        return MediaCard(
            id = i.id.toString(),
            title = (if (ep) i.seriesName else i.name) ?: "",
            subtitle = sub,
            imageUrl = wideImage(api, i, own),
            progress = i.userData?.playedPercentage?.let { (it / 100.0).toFloat() }?.takeIf { it > 0f && it < 1f },
            played = i.userData?.played == true,
            kind = kindOf(i),
            playable = true,
            pk = i.userData?.playbackPositionTicks,
            seriesId = if (ep) i.seriesId?.toString() else null,
        )
    }

    /** Jahr bzw. bei Serien „1997 – heute“ / „2017 – 2024“ (wie im Web) */
    private fun years(i: BaseItemDto): String? {
        val y = i.productionYear ?: return null
        if (i.type != BaseItemKind.SERIES) return y.toString()
        val end = i.endDate?.year
        return when {
            i.status == "Continuing" -> "$y – heute"
            end != null && end != y -> "$y – $end"
            else -> y.toString()
        }
    }

    private fun posterCard(api: ApiClient, i: BaseItemDto) = MediaCard(
        id = i.id.toString(),
        title = i.name ?: "",
        subtitle = years(i),
        imageUrl = i.imageTags?.get(ImageType.PRIMARY)?.let { img(api, i.id, ImageType.PRIMARY, it, 420) },
        played = i.userData?.played == true,
        kind = kindOf(i),
        unplayed = i.userData?.unplayedItemCount?.takeIf { i.type == BaseItemKind.SERIES && it > 0 },
        progress = i.userData?.playedPercentage?.let { (it / 100.0).toFloat() }?.takeIf { it > 0f && it < 1f },
        backdropUrl = i.backdropImageTags?.firstOrNull()?.let { img(api, i.id, ImageType.BACKDROP, it, 1280) },
        logoUrl = i.imageTags?.get(ImageType.LOGO)?.let { img(api, i.id, ImageType.LOGO, it, 640) },
    )

    private fun pid(i: BaseItemDto, key: String) = i.providerIds?.entries?.firstOrNull { it.key.equals(key, true) }?.value?.toIntOrNull()

    /** „3 Filme“, „2 Serien“, „5 Titel“ */
    private fun countText(l: List<BaseItemDto>): String {
        val n = l.size
        return when {
            l.all { it.type == BaseItemKind.MOVIE } -> if (n == 1) "1 Film" else "$n Filme"
            l.all { it.type == BaseItemKind.SERIES } -> if (n == 1) "1 Serie" else "$n Serien"
            else -> "$n Titel"
        }
    }

    private fun kindOf(i: BaseItemDto) = when (i.type) {
        BaseItemKind.MOVIE -> Kind.MOVIE
        BaseItemKind.SERIES -> Kind.SERIES
        BaseItemKind.EPISODE -> Kind.EPISODE
        else -> Kind.OTHER
    }

    private val SHORT = mapOf(
        "ger" to "DE", "deu" to "DE", "de" to "DE", "eng" to "EN", "en" to "EN", "jpn" to "JA", "ja" to "JA", "fre" to "FR", "fra" to "FR", "fr" to "FR",
        "spa" to "ES", "es" to "ES", "ita" to "IT", "it" to "IT", "kor" to "KO", "ko" to "KO", "chi" to "ZH", "zho" to "ZH", "zh" to "ZH",
        "rus" to "RU", "ru" to "RU", "por" to "PT", "pt" to "PT", "dut" to "NL", "nld" to "NL", "nl" to "NL", "tur" to "TR", "pol" to "PL",
        "swe" to "SV", "dan" to "DA", "nor" to "NO", "fin" to "FI", "hin" to "HI", "ara" to "AR", "cze" to "CS", "ces" to "CS", "hun" to "HU",
    )

    object Addr {
        /**
         * Mögliche Adressen zu einer Eingabe. Ohne „http(s)://“ zuerst http (Heimnetz, Tailscale – wie die bisherige App),
         * ohne Port zusätzlich der Jellyfin-Standardport 8096. Pfade wie „/web/#/home“ (aus dem Browser kopiert) fallen weg.
         */
        fun candidates(input: String): List<String> {
            var t = input.trim().substringBefore('#').trimEnd('/')
            t = t.replace(Regex("(?i)/web(/.*)?$"), "").trimEnd('/')
            if (t.isEmpty()) return emptyList()
            if (t.startsWith("http://", true) || t.startsWith("https://", true)) return listOf(t)
            val hasPort = Regex(":\\d+$").containsMatchIn(t)
            return buildList {
                if (!hasPort) add("http://$t:8096")
                add("http://$t")
                add("https://$t")
            }.distinct()
        }
    }
}

class LoginException(message: String) : Exception(message)

data class ServerProbe(val url: String?, val errors: List<String>, val name: String? = null)

data class HomeData(val spotlight: List<SpotItem>, val sections: List<HomeSection>)

/** Kennzeichen eines Release-Namens (Auflösung, Quelle, Codec) – nur dann ist ein „-NAME“ am Ende eine Gruppe und kein „Ant-Man“ */
private val RELEASE_HINT = Regex("""(?i)\d{3,4}p|blu-?ray|web-?(dl|rip)?|hdtv|dvd|remux|uhd|hevc|avc|[xh]\.?26[45]""")
private val GROUP_END = Regex("""(?<=[^\s-])-([A-Za-z0-9][A-Za-z0-9_@]{1,23})(?:\[[^\]]*])?$""")
private val NOT_GROUP = Regex("""(?i)\d+p?|[xh]\.?26[45]|hevc|avc|av1|dl|web|webdl|webrip|hdr10?|dv|sdr|uhd|remux|bluray|aac|dts|ma|hd|atmos|truehd|ddp?\d?|eac3|ac3|flac|german|english|multi|proper|repack|extended|internal|sample""")

/** Releasegruppe aus dem Dateinamen: „…[HEVC]-W4K.mkv“ oder „Film.2001.1080p.BluRay.x264-SPARKS.mkv“ → W4K bzw. SPARKS */
internal fun releaseGroup(path: String?): String? {
    var f = path?.substringAfterLast('/')?.substringAfterLast('\\')?.trim() ?: return null
    if (Regex("""\.[A-Za-z0-9]{2,4}$""").containsMatchIn(f)) f = f.substringBeforeLast('.')
    val m = GROUP_END.find(f) ?: return null
    if (!RELEASE_HINT.containsMatchIn(f.substring(0, m.range.first))) return null
    return m.groupValues[1].takeUnless { NOT_GROUP.matches(it) }
}

/** laufende Umwandlung am Server: Fortschritt in %, Bilder/s, Beschleunigung (null = unbekannt, weil kein Admin), Bild nur übernommen */
data class TranscodeNow(val pct: Double?, val fps: Float?, val hw: String?, val direct: Boolean)
