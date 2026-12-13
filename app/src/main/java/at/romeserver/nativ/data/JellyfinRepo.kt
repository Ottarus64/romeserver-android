package at.romeserver.nativ.data

import android.content.Context
import at.romeserver.nativ.BuildConfig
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import org.jellyfin.sdk.model.api.request.GetSeasonsRequest
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.api.AuthenticateUserByName
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

/** Alles, was die App vom Jellyfin-Server holt. Gibt nur eigene, schlanke Modelle nach außen. */
class JellyfinRepo(context: Context) {
    private val jellyfin = createJellyfin {
        this.context = context.applicationContext
        clientInfo = ClientInfo(name = "Romeserver", version = BuildConfig.VERSION_NAME)
    }

    private var cached: Pair<Session, ApiClient>? = null

    /** für den Player (braucht den ganzen Client: Medienquellen, Adressen, Meldungen an den Server) */
    fun client(s: Session): ApiClient = api(s)

    private fun api(s: Session): ApiClient {
        cached?.let { (cs, c) -> if (cs == s) return c }
        return jellyfin.createApi(baseUrl = s.server, accessToken = s.token).also { cached = s to it }
    }

    /**
     * Aus einer Eingabe wie „192.168.1.5:8096“, „server.tail1234.ts.net“ oder einer kopierten Adresse mit „/web/…“ den
     * erreichbaren Server finden. Alle Möglichkeiten werden gleichzeitig gefragt (direkt über /System/Info/Public, wie die
     * bisherige App); die erste, die als Jellyfin antwortet, gewinnt. Klappt keine, steht für jede da, woran es lag.
     */
    suspend fun findServer(input: String): ServerProbe = withContext(Dispatchers.IO) {
        val cands = candidates(input)
        if (cands.isEmpty()) return@withContext ServerProbe(null, listOf("Bitte eine Adresse eingeben"))
        val results = coroutineScope { cands.map { url -> async { url to probe(url) } }.map { it.await() } }
        val ok = results.firstOrNull { it.second == null }?.first
        ServerProbe(ok, results.mapNotNull { (u, err) -> err?.let { "$u: $it" } })
    }

    /** null = Jellyfin antwortet; sonst der Grund in Worten */
    private fun probe(base: String): String? = try {
        val c = URL("$base/System/Info/Public").openConnection() as HttpURLConnection
        c.connectTimeout = 5_000
        c.readTimeout = 5_000
        c.setRequestProperty("Accept", "application/json")
        try {
            val code = c.responseCode
            if (code != 200) {
                "Antwort $code (kein Jellyfin unter dieser Adresse?)"
            } else {
                val id = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optString("Id")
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

    /** Startseite: Spotlight und Reihen parallel laden; eine fehlende Reihe hält die anderen nicht auf */
    suspend fun home(s: Session): HomeData = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        coroutineScope {
            val spot = async { runCatching { spotlight(api, uid) }.getOrDefault(emptyList()) }
            val resume = async { runCatching { api.itemsApi.getResumeItems(userId = uid, limit = 16).content.items.orEmpty() }.getOrDefault(emptyList()) }
            val next = async { runCatching { api.tvShowsApi.getNextUp(userId = uid, limit = 16).content.items.orEmpty() }.getOrDefault(emptyList()) }
            val liked = async {
                runCatching {
                    api.itemsApi.getItems(
                        GetItemsRequest(
                            userId = uid, recursive = true, limit = 20, filters = listOf(ItemFilter.LIKES),
                            includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                            sortBy = listOf(ItemSortBy.DATE_CREATED), sortOrder = listOf(SortOrder.DESCENDING),
                        ),
                    ).content.items.orEmpty()
                }.getOrDefault(emptyList())
            }
            val movies = async {
                runCatching { api.userLibraryApi.getLatestMedia(userId = uid, limit = 20, includeItemTypes = listOf(BaseItemKind.MOVIE)).content }
                    .getOrDefault(emptyList())
            }
            val series = async {
                runCatching { api.userLibraryApi.getLatestMedia(userId = uid, limit = 20, includeItemTypes = listOf(BaseItemKind.SERIES)).content }
                    .getOrDefault(emptyList())
            }
            HomeData(
                spotlight = spot.await(),
                sections = listOf(
                    HomeSection("resume", "Weiterschauen", wide = true, cards = resume.await().map { wideCard(api, it) }),
                    HomeSection("next", "Nächste Folgen", wide = true, cards = next.await().map { wideCard(api, it) }),
                    HomeSection("liked", "Merkliste", wide = false, cards = liked.await().map { posterCard(api, it) }),
                    HomeSection("movies", "Kürzlich hinzugefügte Filme", wide = false, cards = movies.await().map { posterCard(api, it) }),
                    HomeSection("series", "Kürzlich hinzugefügte Serien", wide = false, cards = series.await().map { posterCard(api, it) }),
                ).filter { it.cards.isNotEmpty() },
            )
        }
    }

    /**
     * Spotlight: gut bewertete, noch nicht gesehene Filme und Serien mit großem Bild, zufällig gemischt; mit Logo bevorzugt
     * (wie im Web). Jedes Öffnen bringt eine neue Auswahl.
     */
    private suspend fun spotlight(api: ApiClient, uid: UUID): List<SpotItem> {
        val its = api.itemsApi.getItems(
            GetItemsRequest(
                userId = uid, recursive = true, limit = 24, isPlayed = false, minCommunityRating = 6.5,
                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                imageTypes = listOf(ImageType.BACKDROP), sortBy = listOf(ItemSortBy.RANDOM),
                fields = listOf(ItemFields.GENRES, ItemFields.CHILD_COUNT),
                enableImageTypes = listOf(ImageType.BACKDROP, ImageType.LOGO, ImageType.PRIMARY), imageTypeLimit = 1,
            ),
        ).content.items.orEmpty()
        val withLogo = its.filter { it.imageTags?.containsKey(ImageType.LOGO) == true }
        val rest = its.filter { it.imageTags?.containsKey(ImageType.LOGO) != true }
        return (withLogo + rest).take(7).map { i ->
            SpotItem(
                id = i.id.toString(),
                title = i.name.orEmpty(),
                backdropUrl = i.backdropImageTags?.firstOrNull()?.let { img(api, i.id, ImageType.BACKDROP, it, 1280) },
                logoUrl = i.imageTags?.get(ImageType.LOGO)?.let { img(api, i.id, ImageType.LOGO, it, 640) },
                meta = meta(i),
                genres = i.genres?.take(3)?.joinToString(" • ")?.ifEmpty { null },
            )
        }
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

    private fun runtime(ticks: Long?): String? {
        val min = ((ticks ?: return null) / 600_000_000L).toInt()
        if (min <= 0) return null
        return if (min >= 60) "${min / 60}h ${min % 60}m" else "${min}m"
    }

    /** Detailseite: Eintrag, bei Serien Staffeln (+ Staffel der nächsten Folge), Besetzung, ähnliche Titel */
    suspend fun detail(s: Session, id: String): Detail = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        val iid = UUID.fromString(id)
        val i = api.userLibraryApi.getItem(itemId = iid, userId = uid).content
        val kind = kindOf(i)
        coroutineScope {
            val seasons = async {
                if (kind != Kind.SERIES) emptyList() else runCatching {
                    api.tvShowsApi.getSeasons(GetSeasonsRequest(seriesId = iid, userId = uid)).content.items.orEmpty()
                }.getOrDefault(emptyList())
            }
            val next = async {
                if (kind != Kind.SERIES) null else runCatching {
                    api.tvShowsApi.getNextUp(GetNextUpRequest(userId = uid, seriesId = iid, limit = 1)).content.items.orEmpty().firstOrNull()
                }.getOrNull()
            }
            val ss = seasons.await()
            val nx = next.await()
            val start = nx?.seasonId?.let { sid -> ss.indexOfFirst { it.id == sid } }?.takeIf { it >= 0 } ?: 0
            // Bild: eigenes, sonst das der Serie (Folgen)
            val bdId = if (i.backdropImageTags.isNullOrEmpty()) i.parentBackdropItemId else i.id
            val bdTag = i.backdropImageTags?.firstOrNull() ?: i.parentBackdropImageTags?.firstOrNull()
            val logo = i.imageTags?.get(ImageType.LOGO)?.let { img(api, i.id, ImageType.LOGO, it, 640) }
                ?: run { val lid = i.parentLogoItemId; val lt = i.parentLogoImageTag; if (lid != null && lt != null) img(api, lid, ImageType.LOGO, lt, 640) else null }
            val poster = if (kind == Kind.EPISODE) {
                val sid = i.seriesId; val st = i.seriesPrimaryImageTag
                if (sid != null && st != null) img(api, sid, ImageType.PRIMARY, st, 400) else null
            } else {
                i.imageTags?.get(ImageType.PRIMARY)?.let { img(api, i.id, ImageType.PRIMARY, it, 400) }
            }
            Detail(
                id = id,
                kind = kind,
                title = i.name.orEmpty(),
                backdropUrl = if (bdId != null && bdTag != null) img(api, bdId, ImageType.BACKDROP, bdTag, 1280) else null,
                logoUrl = logo,
                posterUrl = poster,
                meta = meta(i, withRuntime = kind != Kind.SERIES),
                tagline = i.taglines?.firstOrNull()?.ifBlank { null },
                overview = i.overview?.ifBlank { null },
                genres = i.genres?.take(4)?.joinToString(" • ")?.ifEmpty { null },
                progress = i.userData?.playedPercentage?.let { (it / 100.0).toFloat() }?.takeIf { it > 0f },
                played = i.userData?.played == true,
                liked = i.userData?.likes == true,
                people = i.people.orEmpty()
                    .filter { it.type == PersonKind.ACTOR || it.type == PersonKind.GUEST_STAR || it.type == PersonKind.DIRECTOR }
                    .sortedBy { if (it.type == PersonKind.DIRECTOR) 1 else 0 }
                    .take(24)
                    .map { p ->
                        PersonCard(
                            id = p.id.toString(),
                            name = p.name.orEmpty(),
                            role = if (p.type == PersonKind.DIRECTOR) "Regie" else p.role?.ifBlank { null },
                            imageUrl = p.primaryImageTag?.let { img(api, p.id, ImageType.PRIMARY, it, 240) },
                        )
                    },
                seasons = ss.map { SeasonRef(it.id.toString(), it.name.orEmpty()) },
                startSeason = start,
                seriesId = i.seriesId?.toString(),
                episodeLabel = if (kind == Kind.EPISODE) {
                    val sn = i.parentIndexNumber; val en = i.indexNumber
                    listOfNotNull(i.seriesName, if (sn != null && en != null) "S$sn:E$en" else null).joinToString(" · ")
                } else null,
                trailerUrl = i.remoteTrailers?.firstOrNull { !it.url.isNullOrBlank() }?.url,
            )
        }
    }

    @Volatile private var userImg: Pair<String, String?>? = null

    /** Profilbild des angemeldeten Benutzers (für den Knopf oben rechts); einmal je Sitzung geholt */
    suspend fun userImage(s: Session): String? = withContext(Dispatchers.IO) {
        userImg?.let { (uid, url) -> if (uid == s.userId) return@withContext url }
        val api = api(s)
        val tag = runCatching { api.userApi.getCurrentUser().content.primaryImageTag }.getOrNull()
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
        ).content.items.orEmpty().map { e ->
            val n = e.indexNumber
            EpisodeCard(
                id = e.id.toString(),
                title = e.name.orEmpty(),
                label = if (n != null) "Folge $n" else "",
                overview = e.overview?.ifBlank { null },
                imageUrl = e.imageTags?.get(ImageType.PRIMARY)?.let { img(api, e.id, ImageType.PRIMARY, it, 480) },
                runtime = runtime(e.runTimeTicks),
                progress = e.userData?.playedPercentage?.let { (it / 100.0).toFloat() }?.takeIf { it > 0f },
                played = e.userData?.played == true,
            )
        }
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

    suspend fun setPlayed(s: Session, id: String, on: Boolean) = withContext(Dispatchers.IO) {
        val api = api(s)
        val iid = UUID.fromString(id)
        val uid = UUID.fromString(s.userId)
        if (on) api.playStateApi.markPlayedItem(itemId = iid, userId = uid) else api.playStateApi.markUnplayedItem(itemId = iid, userId = uid)
        Unit
    }

    suspend fun setLiked(s: Session, id: String, on: Boolean) = withContext(Dispatchers.IO) {
        val api = api(s)
        val iid = UUID.fromString(id)
        val uid = UUID.fromString(s.userId)
        if (on) api.userLibraryApi.updateUserItemRating(itemId = iid, userId = uid, likes = true) else api.userLibraryApi.deleteUserItemRating(itemId = iid, userId = uid)
        Unit
    }

    private fun img(api: ApiClient, id: UUID, type: ImageType, tag: String, w: Int): String =
        api.imageApi.getItemImageUrl(itemId = id, imageType = type, tag = tag, maxWidth = w, quality = 90)

    private fun wideImage(api: ApiClient, i: BaseItemDto): String? {
        val w = 640
        if (i.type != BaseItemKind.EPISODE) {
            i.imageTags?.get(ImageType.THUMB)?.let { return img(api, i.id, ImageType.THUMB, it, w) }
            i.backdropImageTags?.firstOrNull()?.let { return img(api, i.id, ImageType.BACKDROP, it, w) }
        }
        val pt = i.parentThumbItemId
        val ptt = i.parentThumbImageTag
        if (pt != null && ptt != null) return img(api, pt, ImageType.THUMB, ptt, w)
        val pb = i.parentBackdropItemId
        val pbt = i.parentBackdropImageTags?.firstOrNull()
        if (pb != null && pbt != null) return img(api, pb, ImageType.BACKDROP, pbt, w)
        i.imageTags?.get(ImageType.PRIMARY)?.let { return img(api, i.id, ImageType.PRIMARY, it, w) }
        return null
    }

    private fun wideCard(api: ApiClient, i: BaseItemDto): MediaCard {
        val ep = i.type == BaseItemKind.EPISODE
        val sub = if (ep) {
            val s = i.parentIndexNumber
            val e = i.indexNumber
            listOfNotNull(if (s != null && e != null) "S$s:E$e" else null, i.name).joinToString(" · ")
        } else {
            i.productionYear?.toString()
        }
        return MediaCard(
            id = i.id.toString(),
            title = (if (ep) i.seriesName else i.name) ?: "",
            subtitle = sub,
            imageUrl = wideImage(api, i),
            progress = i.userData?.playedPercentage?.let { (it / 100.0).toFloat() },
            kind = kindOf(i),
        )
    }

    private fun posterCard(api: ApiClient, i: BaseItemDto) = MediaCard(
        id = i.id.toString(),
        title = i.name ?: "",
        subtitle = i.productionYear?.toString(),
        imageUrl = i.imageTags?.get(ImageType.PRIMARY)?.let { img(api, i.id, ImageType.PRIMARY, it, 360) },
        played = i.userData?.played == true,
        kind = kindOf(i),
    )

    private fun kindOf(i: BaseItemDto) = when (i.type) {
        BaseItemKind.MOVIE -> Kind.MOVIE
        BaseItemKind.SERIES -> Kind.SERIES
        BaseItemKind.EPISODE -> Kind.EPISODE
        else -> Kind.OTHER
    }

    companion object {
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

data class ServerProbe(val url: String?, val errors: List<String>)

data class HomeData(val spotlight: List<SpotItem>, val sections: List<HomeSection>)
