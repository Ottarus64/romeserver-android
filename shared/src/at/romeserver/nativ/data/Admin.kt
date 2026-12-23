package at.romeserver.nativ.data

import androidx.compose.runtime.Immutable
import at.romeserver.nativ.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.activityLogApi
import org.jellyfin.sdk.api.client.extensions.devicesApi
import org.jellyfin.sdk.api.client.extensions.environmentApi
import org.jellyfin.sdk.api.client.extensions.itemLookupApi
import org.jellyfin.sdk.api.client.extensions.itemRefreshApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.libraryStructureApi
import org.jellyfin.sdk.api.client.extensions.scheduledTasksApi
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionTypeOptions
import org.jellyfin.sdk.model.api.CreateUserByName
import org.jellyfin.sdk.model.api.MediaPathDto
import org.jellyfin.sdk.model.api.MessageCommand
import org.jellyfin.sdk.model.api.MetadataRefreshMode
import org.jellyfin.sdk.model.api.MovieInfo
import org.jellyfin.sdk.model.api.MovieInfoRemoteSearchQuery
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.RemoteSearchResult
import org.jellyfin.sdk.model.api.SeriesInfo
import org.jellyfin.sdk.model.api.SeriesInfoRemoteSearchQuery
import org.jellyfin.sdk.model.api.TaskState
import org.jellyfin.sdk.model.api.TaskTriggerInfo
import org.jellyfin.sdk.model.api.TaskTriggerInfoType
import org.jellyfin.sdk.model.api.UpdateUserPassword
import org.jellyfin.sdk.model.api.UserDto
import org.jellyfin.sdk.model.api.UserPolicy
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

// ---------------------------------------------------------------------------------------------------------------------
// Schlanke Modelle für die Verwaltungsseiten (nur, was die Seiten zeigen – die Fotos in ScreensTest bauen sie von Hand)

@Immutable data class SrvInfo(
    val name: String, val version: String, val os: String = "",
    val pendingRestart: Boolean = false, val updateAvailable: Boolean = false, val canRestart: Boolean = true,
)

/** eine laufende Wiedergabe (oder nur verbunden, wenn title == null) */
@Immutable data class NowPlaying(
    val session: String, val user: String, val userImage: String?, val device: String, val client: String,
    val title: String?, val sub: String?, val image: String?, val posMs: Long, val durMs: Long, val paused: Boolean,
    /** „Direkt“, „Umverpackt“, „Umwandlung“ */
    val method: String?, val methodDetail: String?, val transcoding: Boolean, val away: Boolean, val canStop: Boolean,
)

@Immutable data class ActivityUi(val id: Long, val name: String, val text: String?, val at: Long, val level: Int, val userImage: String?)

/** Platte: Pfad, belegt und frei in Byte */
@Immutable data class DiskUi(val label: String, val path: String, val used: Long, val free: Long)

@Immutable data class Counts(val movies: Int, val series: Int, val episodes: Int)

@Immutable data class AdminOverview(
    val info: SrvInfo? = null, val playing: List<NowPlaying> = emptyList(), val connected: Int = 0,
    val activity: List<ActivityUi> = emptyList(), val disks: List<DiskUi> = emptyList(), val counts: Counts? = null,
    val users: Int? = null, val libraries: Int? = null, val tasksRunning: List<TaskUi> = emptyList(), val devices: Int? = null,
    val plugins: Int? = null, val intros: Boolean = false,
)

@Immutable data class AdminUserCard(
    val id: String, val name: String, val image: String?, val admin: Boolean, val disabled: Boolean, val hidden: Boolean,
    val hasPassword: Boolean, val lastActive: Long?, val me: Boolean,
)

/** was die Benutzerseite einstellen lässt (der Rest der Jellyfin-Regeln bleibt unberührt) */
@Immutable data class UserRights(
    val admin: Boolean = false, val disabled: Boolean = false, val hidden: Boolean = false, val remote: Boolean = true,
    val allLibraries: Boolean = true, val libraries: Set<String> = emptySet(),
    val download: Boolean = true, val transcodeVideo: Boolean = true, val transcodeAudio: Boolean = true, val remux: Boolean = true,
    val delete: Boolean = false, val remoteBitrate: Int = 0, val maxSessions: Int = 0, val liveTv: Boolean = true,
    val manageCollections: Boolean = false, val manageSubtitles: Boolean = false,
)

@Immutable data class LibChoice(val id: String, val name: String)

@Immutable data class LibUi(
    val id: String, val name: String, val type: String, val paths: List<String>,
    /** 0…100 während des Einlesens, sonst null */
    val progress: Float?,
)

@Immutable data class TaskUi(
    val id: String, val name: String, val category: String, val description: String?,
    val running: Boolean, val cancelling: Boolean, val progress: Float?,
    val lastEnd: Long?, val lastOk: Boolean?, val lastError: String?,
    /** fester Schlüssel der Aufgabe (RefreshLibrary …) – der Name hängt von der Sprache des Servers ab */
    val key: String = "",
    /** wann sie von selbst läuft: "" nie · "start" · "tag:3:00" · "std:12" · "mehr" (mehrere, nur im Dashboard) */
    val plan: String = "",
)

@Immutable data class DeviceUi(val id: String, val name: String, val app: String, val user: String?, val last: Long?, val mine: Boolean)

@Immutable data class LogFileUi(val name: String, val size: Long, val modified: Long)

@Immutable data class FolderEntry(val name: String, val path: String)

@Immutable data class FolderListing(val path: String?, val parent: String?, val entries: List<FolderEntry>)

@Immutable data class RemoteHit(val key: String, val name: String, val year: Int?, val image: String?, val overview: String?, val provider: String?)

/** Jellyfin führt ein Gerät für jeden angemeldeten Benutzer einzeln (gleiche Nummer) – hier eine Zeile mit allen Namen */
internal fun mergeDevices(l: List<DeviceUi>): List<DeviceUi> = l.groupBy { it.id }.values.map { same ->
    val n = same.sortedByDescending { it.last ?: 0L }
    n.first().copy(user = n.mapNotNull { it.user?.ifBlank { null } }.distinct().joinToString(", ").ifEmpty { null }, mine = same.any { it.mine })
}.sortedByDescending { it.last ?: 0L }

/** Fehler in Worten (statt „HTTP 403“) */
class AdminException(msg: String) : Exception(msg)

/**
 * Server verwalten (nur Admins): Benutzer, laufende Wiedergaben, Bibliotheken, geplante Aufgaben, Protokolle, Geräte.
 * Spricht direkt mit Jellyfin – dafür braucht es kein rs-api.
 */
class AdminRepo(private val graph: AppGraph) {
    private fun session(): Session = graph.sessions.session.value ?: throw AdminException("Nicht angemeldet")
    internal fun api() = graph.repo.client(session())
    private fun base() = api().baseUrl.orEmpty().trimEnd('/')

    /** Netz- und Rechtefehler verständlich machen; alles läuft auf IO */
    internal suspend fun <T> call(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: InvalidStatusException) {
            throw AdminException(when (e.status) { 401, 403 -> "Nur Admins dürfen das."; 404 -> "Gibt es am Server nicht (Jellyfin zu alt?)"; else -> "Server-Antwort ${e.status}" })
        } catch (e: AdminException) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AdminException(e.message?.take(120) ?: "Server nicht erreichbar")
        }
    }

    // ---- Überblick ---------------------------------------------------------------------------------------------------

    suspend fun overview(): AdminOverview = call {
        coroutineScope {
            val info = async { runCatching { info() }.getOrNull() }
            val play = async { runCatching { sessionsRaw() }.getOrNull() }
            val act = async { runCatching { activity(0, 6) }.getOrNull() }
            val counts = async { runCatching { api().libraryApi.getItemCounts().content.let { Counts(it.movieCount ?: 0, it.seriesCount ?: 0, it.episodeCount ?: 0) } }.getOrNull() }
            val disks = async { runCatching { disks() }.getOrNull() }
            val tasks = async { runCatching { tasksRaw() }.getOrNull() }
            val users = async { runCatching { api().userApi.getUsers().content.size }.getOrNull() }
            val libs = async { runCatching { api().libraryStructureApi.getVirtualFolders().content.size }.getOrNull() }
            val devs = async { runCatching { api().devicesApi.getDevices().content.items.distinctBy { it.id }.size }.getOrNull() }
            val plugs = async { runCatching { graph.server.plugins() }.getOrNull() }
            val p = play.await()
            if (info.await() == null && p == null) throw AdminException("Server nicht erreichbar")
            AdminOverview(
                info = info.await(), playing = p?.first.orEmpty(), connected = p?.second ?: 0,
                activity = act.await().orEmpty(), disks = disks.await().orEmpty(), counts = counts.await(),
                users = users.await(), libraries = libs.await(), tasksRunning = tasks.await().orEmpty().filter { it.running }, devices = devs.await(),
                plugins = plugs.await()?.size, intros = plugs.await()?.let { graph.server.introPlugin(it) } != null,
            )
        }
    }

    private suspend fun info(): SrvInfo = api().systemApi.getSystemInfo().content.let {
        SrvInfo(it.serverName.orEmpty(), it.version.orEmpty(), it.operatingSystemDisplayName ?: it.operatingSystem.orEmpty(), it.hasPendingRestart, it.hasUpdateAvailable, it.canSelfRestart)
    }

    /** laufende Wiedergaben und wie viele Geräte gerade verbunden sind (letzte Viertelstunde) */
    suspend fun sessions(): Pair<List<NowPlaying>, Int> = call { sessionsRaw() }

    private suspend fun sessionsRaw(): Pair<List<NowPlaying>, Int> {
        val b = base()
        val mine = graph.repo.deviceId(session())
        val all = api().sessionApi.getSessions(activeWithinSeconds = 960).content
        val playing = all.filter { it.nowPlayingItem != null }.map { s ->
            val it = s.nowPlayingItem!!
            val ps = s.playState
            val t = s.transcodingInfo
            val (method, detail) = when (ps?.playMethod) {
                PlayMethod.TRANSCODE -> "Umwandlung" to listOfNotNull(
                    if (t?.isVideoDirect == true) "Bild direkt" else t?.videoCodec?.uppercase(),
                    t?.bitrate?.let { br -> mbit(br.toLong()) },
                    t?.hardwareAccelerationType?.serialName?.takeIf { it != "none" }?.uppercase()?.let { "Hardware $it" },
                    reasons(t?.transcodeReasons?.map { it.serialName }.orEmpty()),
                ).joinToString(" · ").ifEmpty { null }
                PlayMethod.DIRECT_STREAM -> "Umverpackt" to (t?.container?.let { "in $it" })
                PlayMethod.DIRECT_PLAY -> "Direkt" to null
                else -> null to null
            }
            val episode = it.type == BaseItemKind.EPISODE
            val title = if (episode) it.seriesName ?: it.name else it.name
            val sub = if (episode) listOfNotNull(
                it.parentIndexNumber?.let { s -> it.indexNumber?.let { e -> "S$s:E$e" } }, it.name,
            ).joinToString(" · ") else it.productionYear?.toString()
            NowPlaying(
                session = s.id.orEmpty(), user = s.userName.orEmpty(),
                userImage = s.userPrimaryImageTag?.let { tag -> "$b/Users/${s.userId}/Images/Primary?maxWidth=96&quality=90&tag=$tag" },
                device = s.deviceName.orEmpty(), client = listOfNotNull(s.client, s.applicationVersion).joinToString(" "),
                title = title, sub = sub, image = itemImage(b, it), posMs = (ps?.positionTicks ?: 0L) / 10_000, durMs = (it.runTimeTicks ?: 0L) / 10_000,
                paused = ps?.isPaused == true, method = method, methodDetail = detail, transcoding = ps?.playMethod == PlayMethod.TRANSCODE,
                away = s.remoteEndPoint?.let { ip -> !local(ip) } == true, canStop = s.supportsRemoteControl && s.deviceId != mine,
            )
        }
        return playing to all.count { it.isActive }
    }

    private fun itemImage(b: String, it: BaseItemDto): String? {
        // Folgen: das Bild der Serie (eine Folge hat selten ein schönes Breitbild)
        val bd = it.parentBackdropImageTags?.firstOrNull()?.let { t -> it.parentBackdropItemId?.let { pid -> "$b/Items/$pid/Images/Backdrop?maxWidth=360&tag=$t" } }
        return bd ?: it.backdropImageTags?.firstOrNull()?.let { t -> "$b/Items/${it.id}/Images/Backdrop?maxWidth=360&tag=$t" }
            ?: it.imageTags?.get(org.jellyfin.sdk.model.api.ImageType.PRIMARY)?.let { t -> "$b/Items/${it.id}/Images/Primary?maxWidth=360&tag=$t" }
    }

    private fun mbit(bps: Long) = if (bps >= 1_000_000) String.format(java.util.Locale.GERMANY, "%.1f Mbit/s", bps / 1_000_000.0) else "${bps / 1000} kbit/s"

    /** warum umgewandelt wird – kurz, wie es im Dashboard stünde */
    private fun reasons(r: List<String>): String? = r.mapNotNull {
        when {
            it.contains("Subtitle") -> "Untertitel"
            it.contains("AudioCodec") || it.contains("AudioChannels") || it.contains("AudioProfile") || it.contains("AudioSampleRate") -> "Ton"
            it.contains("VideoCodec") || it.contains("VideoProfile") || it.contains("VideoLevel") || it.contains("VideoRange") || it.contains("VideoBitDepth") || it.contains("Resolution") || it.contains("Framerate") -> "Bild"
            it.contains("Bitrate") -> "Datenrate"
            it.contains("Container") -> "Container"
            else -> null
        }
    }.distinct().takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "wegen ")

    /** Heimnetz, Tailscale oder dieselbe Maschine – „unterwegs“ ist alles andere */
    private fun local(ip: String): Boolean {
        val a = ip.substringBefore('%').removePrefix("::ffff:")
        val p = a.split('.').mapNotNull { it.toIntOrNull() }
        return when {
            a == "::1" || a.startsWith("fe80") || a.startsWith("fd") || a.startsWith("fc") -> true
            p.size != 4 -> false
            p[0] == 10 || p[0] == 127 -> true
            p[0] == 192 && p[1] == 168 -> true
            p[0] == 172 && p[1] in 16..31 -> true
            p[0] == 100 && p[1] in 64..127 -> true
            else -> false
        }
    }

    suspend fun stop(sessionId: String) = call { api().sessionApi.sendPlaystateCommand(sessionId, PlaystateCommand.STOP); Unit }

    suspend fun message(sessionId: String, text: String) = call {
        api().sessionApi.sendMessageCommand(sessionId, MessageCommand(header = "Romeserver", text = text, timeoutMs = 10_000)); Unit
    }

    suspend fun restart() = call { api().systemApi.restartApplication(); Unit }

    suspend fun scanAll() = call { api().libraryApi.refreshLibrary(); Unit }

    private suspend fun disks(): List<DiskUi> {
        val st = api().systemApi.getSystemStorage().content
        // je Platte einmal (mehrere Bibliotheken liegen oft auf derselben); die Bibliotheksnamen als Beschriftung
        val seen = LinkedHashMap<String, DiskUi>()
        st.libraries.forEach { lib ->
            lib.folders.forEach { f ->
                val key = f.deviceId ?: f.path
                val prev = seen[key]
                seen[key] = if (prev == null) DiskUi(lib.name, f.path, f.usedSpace, f.freeSpace)
                else if (lib.name in prev.label.split(", ")) prev else prev.copy(label = prev.label + ", " + lib.name)
            }
        }
        val prog = st.programDataFolder
        if (seen.values.none { it.path == prog.path } && (prog.deviceId == null || prog.deviceId !in seen.keys)) seen["server"] = DiskUi("Server", prog.path, prog.usedSpace, prog.freeSpace)
        return seen.values.toList()
    }

    // ---- Aktivität ---------------------------------------------------------------------------------------------------

    suspend fun activity(start: Int, limit: Int): List<ActivityUi> = call {
        val b = base()
        api().activityLogApi.getLogEntries(startIndex = start, limit = limit).content.items.map { e ->
            ActivityUi(
                e.id, e.name, e.shortOverview ?: e.overview, e.date.toInstant(ZoneOffset.UTC).toEpochMilli(),
                when (e.severity.serialName) { "Error", "Critical" -> 2; "Warning" -> 1; else -> 0 },
                e.userPrimaryImageTag?.let { t -> "$b/Users/${e.userId}/Images/Primary?maxWidth=96&quality=90&tag=$t" },
            )
        }
    }

    // ---- Benutzer ----------------------------------------------------------------------------------------------------

    suspend fun users(): List<AdminUserCard> = call {
        val b = base()
        val me = session().userId.replace("-", "").lowercase()
        api().userApi.getUsers().content.map { u ->
            val p = u.policy
            AdminUserCard(
                u.id.toString(), u.name.orEmpty(), u.primaryImageTag?.let { t -> "$b/Users/${u.id}/Images/Primary?maxWidth=160&quality=90&tag=$t" },
                p?.isAdministrator == true, p?.isDisabled == true, p?.isHidden == true, u.hasPassword,
                u.lastActivityDate?.toInstant(ZoneOffset.UTC)?.toEpochMilli(), u.id.toString().replace("-", "") == me,
            )
        }.sortedWith(compareByDescending<AdminUserCard> { it.me }.thenBy { it.disabled }.thenBy { it.name.lowercase() })
    }

    suspend fun user(id: String): UserDto = call { api().userApi.getUserById(UUID.fromString(id)).content }

    suspend fun libraryChoices(): List<LibChoice> = call {
        api().libraryStructureApi.getVirtualFolders().content.mapNotNull { f -> f.itemId?.let { LibChoice(it.replace("-", "").lowercase(), f.name.orEmpty()) } }
    }

    suspend fun createUser(name: String, password: String): String = call {
        api().userApi.createUserByName(CreateUserByName(name = name.trim(), password = password.ifEmpty { null })).content.id.toString()
    }

    /** leeres Passwort = keins mehr (Anmeldung nur mit Namen) */
    suspend fun setPassword(id: String, pw: String) = call {
        api().userApi.updateUserPassword(UUID.fromString(id), if (pw.isEmpty()) UpdateUserPassword(resetPassword = true) else UpdateUserPassword(newPw = pw, resetPassword = false))
        Unit
    }

    suspend fun rename(u: UserDto, name: String) = call { api().userApi.updateUser(u.id, u.copy(name = name.trim())); Unit }

    suspend fun savePolicy(id: String, p: UserPolicy) = call { api().userApi.updateUserPolicy(UUID.fromString(id), p); Unit }

    suspend fun deleteUser(id: String) = call { api().userApi.deleteUser(UUID.fromString(id)); Unit }

    // ---- Bibliotheken ------------------------------------------------------------------------------------------------

    suspend fun libraries(): List<LibUi> = call {
        api().libraryStructureApi.getVirtualFolders().content.map { f ->
            LibUi(
                f.itemId.orEmpty(), f.name.orEmpty(), f.collectionType?.serialName.orEmpty(), f.locations.orEmpty(),
                f.refreshProgress?.toFloat()?.takeIf { f.refreshStatus?.lowercase() == "active" || (it > 0f && it < 100f) },
            )
        }.sortedBy { it.name.lowercase() }
    }

    /** einlesen: neue und geänderte Dateien; full = alle Angaben und Bilder neu holen (dauert lange) */
    suspend fun refresh(itemId: String, full: Boolean) = call {
        val mode = if (full) MetadataRefreshMode.FULL_REFRESH else MetadataRefreshMode.DEFAULT
        api().itemRefreshApi.refreshItem(UUID.fromString(itemId), metadataRefreshMode = mode, imageRefreshMode = mode, replaceAllMetadata = full, replaceAllImages = full)
        Unit
    }

    /** fehlende Angaben und Bilder ergänzen (einzelner Titel; nichts Vorhandenes wird überschrieben) */
    suspend fun refreshItem(itemId: String, replace: Boolean) = call {
        api().itemRefreshApi.refreshItem(
            UUID.fromString(itemId), metadataRefreshMode = MetadataRefreshMode.FULL_REFRESH, imageRefreshMode = MetadataRefreshMode.FULL_REFRESH,
            replaceAllMetadata = replace, replaceAllImages = replace,
        )
        Unit
    }

    suspend fun addLibrary(name: String, type: String, paths: List<String>) = call {
        api().libraryStructureApi.addVirtualFolder(
            name = name.trim(), collectionType = CollectionTypeOptions.entries.firstOrNull { it.serialName == type },
            paths = paths, refreshLibrary = true,
        )
        Unit
    }

    suspend fun addPath(library: String, path: String) = call { api().libraryStructureApi.addMediaPath(refreshLibrary = true, data = MediaPathDto(name = library, path = path)); Unit }

    suspend fun removePath(library: String, path: String) = call { api().libraryStructureApi.removeMediaPath(name = library, path = path, refreshLibrary = true); Unit }

    suspend fun renameLibrary(name: String, to: String) = call { api().libraryStructureApi.renameVirtualFolder(name = name, newName = to.trim(), refreshLibrary = false); Unit }

    suspend fun removeLibrary(name: String) = call { api().libraryStructureApi.removeVirtualFolder(name = name, refreshLibrary = true); Unit }

    /** Ordner am Server: ohne Pfad die Laufwerke bzw. Wurzel */
    suspend fun folders(path: String?): FolderListing = call {
        val env = api().environmentApi
        if (path == null) {
            val drives = env.getDrives().content.map { FolderEntry(it.name.ifEmpty { it.path }, it.path) }
            FolderListing(null, null, drives.ifEmpty { listOf(FolderEntry("/", "/")) })
        } else {
            val entries = env.getDirectoryContents(path, includeFiles = false, includeDirectories = true).content
                .filter { !it.name.startsWith('.') }
                .map { FolderEntry(it.name, it.path) }.sortedBy { it.name.lowercase() }
            val parent = runCatching { env.getParentPath(path).content }.getOrNull()?.takeIf { it.isNotBlank() && it != path }
            FolderListing(path, parent, entries)
        }
    }

    // ---- Aufgaben ----------------------------------------------------------------------------------------------------

    suspend fun tasks(): List<TaskUi> = call { tasksRaw() }

    private suspend fun tasksRaw(): List<TaskUi> = api().scheduledTasksApi.getTasks(isHidden = false).content.map { t ->
        val r = t.lastExecutionResult
        TaskUi(
            t.id.orEmpty(), t.name.orEmpty(), t.category.orEmpty(), t.description,
            running = t.state == TaskState.RUNNING || t.state == TaskState.CANCELLING, cancelling = t.state == TaskState.CANCELLING,
            progress = t.currentProgressPercentage?.toFloat(),
            lastEnd = r?.endTimeUtc?.toInstant(ZoneOffset.UTC)?.toEpochMilli(),
            lastOk = r?.status?.serialName?.let { it == "Completed" }, lastError = r?.errorMessage, key = t.key.orEmpty(), plan = planOf(t.triggers.orEmpty()),
        )
    }

    suspend fun setPlan(id: String, plan: String) = call { api().scheduledTasksApi.updateTask(id, triggersOf(plan)); Unit }

    suspend fun startTask(id: String) = call { api().scheduledTasksApi.startTask(id); Unit }
    suspend fun stopTask(id: String) = call { api().scheduledTasksApi.stopTask(id); Unit }

    // ---- Protokolle und Geräte ---------------------------------------------------------------------------------------

    suspend fun logFiles(): List<LogFileUi> = call {
        api().systemApi.getServerLogs().content.map { LogFileUi(it.name, it.size, it.dateModified.toInstant(ZoneOffset.UTC).toEpochMilli()) }.sortedByDescending { it.modified }
    }

    /** Inhalt einer Protokolldatei – nur das Ende (die Dateien werden groß; interessant ist das Neueste) */
    suspend fun logText(name: String, maxChars: Int = 400_000): String = call {
        val t = api().systemApi.getLogFile(name).content
        if (t.length <= maxChars) t else t.substring(t.indexOf('\n', t.length - maxChars).coerceAtLeast(t.length - maxChars) + 1)
    }

    suspend fun devices(): List<DeviceUi> = call {
        val mine = graph.repo.deviceId(session())
        api().devicesApi.getDevices().content.items.map { d ->
            DeviceUi(
                d.id.orEmpty(), d.customName?.takeIf { it.isNotBlank() } ?: d.name.orEmpty(), listOfNotNull(d.appName, d.appVersion).joinToString(" "),
                d.lastUserName, d.dateLastActivity?.toInstant(ZoneOffset.UTC)?.toEpochMilli(), d.id == mine,
            )
        }.let(::mergeDevices)
    }

    suspend fun deleteDevice(id: String) = call { api().devicesApi.deleteDevice(id); Unit }

    // ---- Titel richtig zuordnen („Identifizieren“) ------------------------------------------------------------------

    private val hits = java.util.concurrent.ConcurrentHashMap<String, RemoteSearchResult>()

    suspend fun identifySearch(itemId: String, series: Boolean, name: String, year: Int?): List<RemoteHit> = call {
        val id = UUID.fromString(itemId)
        val res = if (series) api().itemLookupApi.getSeriesRemoteSearchResults(SeriesInfoRemoteSearchQuery(
            searchInfo = SeriesInfo(name = name, year = year, originalTitle = null, path = null, metadataLanguage = null, metadataCountryCode = null,
                providerIds = null, indexNumber = null, parentIndexNumber = null, premiereDate = null, isAutomated = false),
            itemId = id, includeDisabledProviders = false,
        )).content
        else api().itemLookupApi.getMovieRemoteSearchResults(MovieInfoRemoteSearchQuery(
            searchInfo = MovieInfo(name = name, year = year, originalTitle = null, path = null, metadataLanguage = null, metadataCountryCode = null,
                providerIds = null, indexNumber = null, parentIndexNumber = null, premiereDate = null, isAutomated = false),
            itemId = id, includeDisabledProviders = false,
        )).content
        res.mapIndexed { i, r ->
            val key = "$itemId:$i:${r.providerIds?.entries?.joinToString { "${it.key}=${it.value}" }}"
            hits[key] = r
            RemoteHit(key, r.name.orEmpty(), r.productionYear, r.imageUrl, r.overview, r.searchProviderName)
        }
    }

    /** gewählten Treffer übernehmen: Angaben und Bilder ganz ersetzen */
    suspend fun identifyApply(itemId: String, key: String) = call {
        val r = hits[key] ?: throw AdminException("Treffer nicht mehr da – bitte neu suchen")
        api().itemLookupApi.applySearchCriteria(UUID.fromString(itemId), replaceAllImages = true, data = r)
        Unit
    }

    companion object {
        /** Bibliotheksarten, wie Jellyfin sie kennt, mit deutschem Namen */
        val TYPES = listOf("movies" to "Filme", "tvshows" to "Serien", "music" to "Musik", "musicvideos" to "Musikvideos", "homevideos" to "Heimvideos", "books" to "Bücher", "boxsets" to "Sammlungen", "mixed" to "Gemischt")
        fun typeName(t: String) = TYPES.firstOrNull { it.first == t }?.second ?: if (t.isEmpty()) "Gemischt" else t

        /** Jellyfin-Regeln → was die Seite zeigt */
        fun rights(p: UserPolicy?): UserRights = if (p == null) UserRights() else UserRights(
            admin = p.isAdministrator, disabled = p.isDisabled, hidden = p.isHidden, remote = p.enableRemoteAccess,
            allLibraries = p.enableAllFolders, libraries = p.enabledFolders.orEmpty().map { it.toString().replace("-", "") }.toSet(),
            download = p.enableContentDownloading, transcodeVideo = p.enableVideoPlaybackTranscoding, transcodeAudio = p.enableAudioPlaybackTranscoding,
            remux = p.enablePlaybackRemuxing, delete = p.enableContentDeletion, remoteBitrate = p.remoteClientBitrateLimit ?: 0,
            maxSessions = p.maxActiveSessions, liveTv = p.enableLiveTvAccess, manageCollections = p.enableCollectionManagement,
            manageSubtitles = p.enableSubtitleManagement,
        )

        /** zurück in die Jellyfin-Regeln – alles andere bleibt, wie es war */
        fun apply(p: UserPolicy, r: UserRights): UserPolicy = p.copy(
            isAdministrator = r.admin, isDisabled = r.disabled, isHidden = r.hidden, enableRemoteAccess = r.remote,
            enableAllFolders = r.allLibraries, enabledFolders = r.libraries.mapNotNull { id -> runCatching { uuid(id) }.getOrNull() },
            enableContentDownloading = r.download, enableVideoPlaybackTranscoding = r.transcodeVideo, enableAudioPlaybackTranscoding = r.transcodeAudio,
            enablePlaybackRemuxing = r.remux, enableContentDeletion = r.delete, remoteClientBitrateLimit = r.remoteBitrate,
            maxActiveSessions = r.maxSessions, enableLiveTvAccess = r.liveTv, enableCollectionManagement = r.manageCollections,
            enableSubtitleManagement = r.manageSubtitles,
        )

        /** Jellyfin schreibt Ids mal mit, mal ohne Bindestriche */
        fun uuid(id: String): UUID = if (id.contains('-')) UUID.fromString(id) else UUID.fromString(id.replace(Regex("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})"), "$1-$2-$3-$4-$5"))

        private const val HOUR = 36_000_000_000L

        internal fun planOf(l: List<TaskTriggerInfo>): String {
            val t = l.singleOrNull() ?: return if (l.isEmpty()) "" else "mehr"
            return when (t.type) {
                TaskTriggerInfoType.STARTUP_TRIGGER -> "start"
                TaskTriggerInfoType.DAILY_TRIGGER -> ((t.timeOfDayTicks ?: 0) / (HOUR / 60)).let { m -> "tag:${m / 60}:" + "${m % 60}".padStart(2, '0') }
                TaskTriggerInfoType.INTERVAL_TRIGGER -> (t.intervalTicks ?: 0).let { i -> if (i >= HOUR && i % HOUR == 0L) "std:${i / HOUR}" else "mehr" }
                else -> "mehr"
            }
        }

        internal fun triggersOf(plan: String): List<TaskTriggerInfo> = when {
            plan == "start" -> listOf(TaskTriggerInfo(type = TaskTriggerInfoType.STARTUP_TRIGGER))
            plan.startsWith("tag:") -> plan.split(':').let { (_, h, m) -> listOf(TaskTriggerInfo(type = TaskTriggerInfoType.DAILY_TRIGGER, timeOfDayTicks = h.toLong() * HOUR + m.toLong() * (HOUR / 60))) }
            plan.startsWith("std:") -> listOf(TaskTriggerInfo(type = TaskTriggerInfoType.INTERVAL_TRIGGER, intervalTicks = plan.substringAfter(':').toLong() * HOUR))
            else -> emptyList()
        }

        fun planText(plan: String): String = when {
            plan.isEmpty() -> "Nur von Hand"
            plan == "start" -> "Beim Serverstart"
            plan.startsWith("tag:") -> "Täglich um ${plan.substringAfter(':')}"
            plan.startsWith("std:") -> plan.substringAfter(':').let { if (it == "1") "Jede Stunde" else "Alle $it Stunden" }
            else -> "Eigener Zeitplan"
        }

        fun epoch(d: LocalDateTime?): Long? = d?.toInstant(ZoneOffset.UTC)?.toEpochMilli()
    }
}
