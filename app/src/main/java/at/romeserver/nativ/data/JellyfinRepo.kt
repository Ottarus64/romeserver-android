package at.romeserver.nativ.data

import android.content.Context
import at.romeserver.nativ.BuildConfig
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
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

    private fun api(s: Session): ApiClient {
        cached?.let { (cs, c) -> if (cs == s) return c }
        return jellyfin.createApi(baseUrl = s.server, accessToken = s.token).also { cached = s to it }
    }

    /** Aus einer Eingabe wie „romeserver.at“ oder „192.168.1.5“ die erreichbare Server-Adresse finden */
    suspend fun findServer(input: String): String? = withContext(Dispatchers.IO) {
        candidates(input).firstNotNullOfOrNull { url ->
            val api = jellyfin.createApi(baseUrl = url)
            val ok = withTimeoutOrNull(6_000) { runCatching { api.systemApi.getPublicSystemInfo() }.getOrNull() }
            if (ok != null) url else null
        }
    }

    suspend fun login(server: String, user: String, password: String): Session = withContext(Dispatchers.IO) {
        val api = jellyfin.createApi(baseUrl = server)
        val res = api.userApi.authenticateUserByName(AuthenticateUserByName(username = user, pw = password)).content
        val token = res.accessToken ?: error("Keine Anmeldung erhalten")
        val u = res.user ?: error("Kein Benutzer erhalten")
        Session(server = server, token = token, userId = u.id.toString(), userName = u.name ?: user)
    }

    /** Startseite: die Reihen parallel laden; eine fehlende Reihe hält die anderen nicht auf */
    suspend fun home(s: Session): List<HomeSection> = withContext(Dispatchers.IO) {
        val api = api(s)
        val uid = UUID.fromString(s.userId)
        coroutineScope {
            val resume = async { runCatching { api.itemsApi.getResumeItems(userId = uid, limit = 16).content.items.orEmpty() }.getOrDefault(emptyList()) }
            val next = async { runCatching { api.tvShowsApi.getNextUp(userId = uid, limit = 16).content.items.orEmpty() }.getOrDefault(emptyList()) }
            val movies = async {
                runCatching { api.userLibraryApi.getLatestMedia(userId = uid, limit = 20, includeItemTypes = listOf(BaseItemKind.MOVIE)).content }
                    .getOrDefault(emptyList())
            }
            val series = async {
                runCatching { api.userLibraryApi.getLatestMedia(userId = uid, limit = 20, includeItemTypes = listOf(BaseItemKind.SERIES)).content }
                    .getOrDefault(emptyList())
            }
            listOf(
                HomeSection("resume", "Weiterschauen", wide = true, cards = resume.await().map { wideCard(api, it) }),
                HomeSection("next", "Nächste Folgen", wide = true, cards = next.await().map { wideCard(api, it) }),
                HomeSection("movies", "Kürzlich hinzugefügte Filme", wide = false, cards = movies.await().map { posterCard(api, it) }),
                HomeSection("series", "Kürzlich hinzugefügte Serien", wide = false, cards = series.await().map { posterCard(api, it) }),
            ).filter { it.cards.isNotEmpty() }
        }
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
        )
    }

    private fun posterCard(api: ApiClient, i: BaseItemDto) = MediaCard(
        id = i.id.toString(),
        title = i.name ?: "",
        subtitle = i.productionYear?.toString(),
        imageUrl = i.imageTags?.get(ImageType.PRIMARY)?.let { img(api, i.id, ImageType.PRIMARY, it, 360) },
    )

    companion object {
        fun candidates(input: String): List<String> {
            val t = input.trim().trimEnd('/')
            if (t.isEmpty()) return emptyList()
            if (t.startsWith("http://") || t.startsWith("https://")) return listOf(t)
            val hasPort = Regex(":\\d+$").containsMatchIn(t)
            return buildList {
                add("https://$t")
                if (!hasPort) add("http://$t:8096")
                add("http://$t")
            }.distinct()
        }
    }
}
