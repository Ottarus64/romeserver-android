package at.romeserver.nativ.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import timber.log.Timber
import java.io.File

/**
 * Wie ein Download aussehen soll. codec „orig“ = die Datei selbst; „auto“ = der Server wandelt um, und zwar in HEVC, wenn
 * er darf (Dashboard → Wiedergabe → „HEVC-Kodierung erlauben“ – bei gleicher Datenrate das bessere Bild), sonst in H.264.
 * Ob er darf, kann die App als Nicht-Admin nicht sehen – darum keine Wahl, sondern der Server nimmt das Beste, das er kann.
 * maxW 0 = Auflösung wie das Original. Bitraten in bit/s.
 */
@Immutable @Serializable
data class OfflineSpec(val codec: String = "orig", val maxW: Int = 0, val videoBps: Int = 0, val audioBps: Int = 192_000, val channels: Int = 2) {
    val original get() = codec == "orig"

    /** geschätzte Größe bei dieser Laufzeit (Original: unbekannt → 0) */
    fun estimate(runMs: Long): Long = if (original) 0 else (videoBps.toLong() + audioBps) * runMs / 8_000

    fun label(): String = if (original) "Original" else listOfNotNull(
        when (codec) { "hevc" -> "HEVC"; "h264" -> "H.264"; else -> null },
        when (maxW) { 0 -> "Auflösung wie Original"; 1920 -> "1080p"; 1280 -> "720p"; 3840 -> "4K"; else -> "${maxW}px" },
        mbit(videoBps),
        if (channels > 2) "5.1" else null,
    ).joinToString(" · ")

    companion object {
        val ORIGINAL = OfflineSpec()
        fun mbit(bps: Int) = (if (bps % 1_000_000 == 0) "${bps / 1_000_000}" else String.format(java.util.Locale.GERMAN, "%.1f", bps / 1e6)) + " Mbit/s"
    }
}

/**
 * Stufen wie bei Neptune (Hoch 1080p/8 Mbit, Mittel 720p/4 Mbit) – aber an die Quelle angepasst: nie mehr Datenrate als
 * das Original hat (sonst wäre „Hoch“ größer als die Datei selbst), und weg, wenn sie nicht mindestens ein Viertel Platz sparen.
 */
@Immutable
data class OfflinePreset(val key: String, val name: String, val spec: OfflineSpec)

fun offlinePresets(o: OfflineOffer): List<OfflinePreset> {
    // immer genau drei Stufen, die kleinste in 720p; jede höchstens ein Teil der Datenrate des Originals (sonst wäre eine
    // Stufe größer als die Datei selbst) – bei einer kleinen Quelle rücken alle drei entsprechend nach unten
    val src = o.srcVideoBps.takeIf { it > 0 } ?: Int.MAX_VALUE
    fun bps(want: Int, share: Double) = (minOf(want.toLong(), (src * share).toLong()).toInt() / 250_000 * 250_000).coerceAtLeast(750_000)
    fun w(target: Int) = if (o.srcWidth in 1..target) 0 else target
    return listOf(
        OfflinePreset("hoch", "Hoch", OfflineSpec("auto", w(1920), bps(8_000_000, 0.8), 384_000, 6)),
        OfflinePreset("mittel", "Mittel", OfflineSpec("auto", w(1280), bps(4_000_000, 0.55), 192_000, 2)),
        OfflinePreset("sparsam", "Sparsam", OfflineSpec("auto", w(1280), bps(2_000_000, 0.3), 128_000, 2)),
    )
}

@Immutable @Serializable
data class OfflineSub(val index: Int, val lang: String, val title: String, val file: String)

/**
 * Ein Download. state: „laedt“, „fertig“, „fehler“. owner: Konto (Server|Benutzer) – Fortschritt gehört dem Konto.
 * posMs/played/dirty: offline gesehen, beim nächsten Verbinden an den Server melden.
 */
@Immutable @Serializable
data class OfflineEntry(
    val id: String, val owner: String, val kind: String,
    val title: String, val series: String? = null, val seriesId: String? = null, val season: Int? = null, val episode: Int? = null, val year: Int? = null,
    val quality: String, val file: String, val spec: OfflineSpec? = null, val label: String = "", val dm: Long = -1, val state: String = "laedt",
    val bytes: Long = 0, val total: Long = 0, val estimate: Long = 0, val added: Long = 0, val runMs: Long = 0,
    val poster: String? = null, val subs: List<OfflineSub> = emptyList(),
    val posMs: Long = 0, val played: Boolean = false, val dirty: Boolean = false,
    /** warum es gerade steht („Wartet auf WLAN“ …) bzw. woran es scheiterte */
    val note: String? = null,
) {
    val done get() = state == "fertig"
    /** wie geladen: „Original“, „H.264 · 720p · 4 Mbit/s“ (ältere Einträge: frühere Stufennamen) */
    val shown get() = label.ifBlank { mapOf("original" to "Original", "hoch" to "Hoch", "mittel" to "Mittel", "klein" to "Klein")[quality] ?: quality }
    val progress: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else if (estimate > 0) (bytes.toFloat() / estimate).coerceIn(0f, 0.97f) else 0f
}

/** Angaben für das Blatt „Herunterladen“: wie lang, wie groß im Original, wie viele Folgen */
@Immutable
data class OfflineOffer(
    val title: String, val runMs: Long, val originalBytes: Long, val count: Int, val ids: List<String>,
    /** Original (erste Datei): Codec, Breite/Höhe, Bild-Datenrate, HDR-Art – für Stufen, Grenzen und die Zeile „Original“ */
    val srcCodec: String = "", val srcWidth: Int = 0, val srcHeight: Int = 0, val srcVideoBps: Int = 0, val srcRange: String = "",
)

/** Eintrag und Medienquelle zum Abspielen ohne Server (eigene Datei je Download) */
@Serializable
private data class OfflineMeta(val item: BaseItemDto, val source: MediaSourceInfo)

/**
 * Downloads aufs Gerät, auch in kleinerer Qualität: Original über /Items/{id}/Download, sonst wandelt der Server beim
 * Laden um (/Videos/{id}/stream.mkv mit H.264, AAC Stereo, Höchstbreite und Datenrate). Geladen wird über den
 * Download-Dienst von Android – läuft weiter, wenn die App zu ist, zeigt Fortschritt in der Benachrichtigung und macht bei
 * Netzabbruch selbst weiter. Text-Untertitel kommen als eigene Dateien daneben (bei umgewandelten Dateien die einzige
 * Möglichkeit; bei Originalen nur die, die neben der Datei liegen). Offline gesehen wird hier gemerkt und beim nächsten
 * Verbinden an den Server gemeldet.
 */
class OfflineStore(private val app: Context, private val graph: at.romeserver.nativ.AppGraph) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
    private val dir = File(app.filesDir, "offline").apply { mkdirs() }
    private val list = File(dir, "liste.json")
    private val dm = app.getSystemService(DownloadManager::class.java)
    private val prefs = app.getSharedPreferences("rs-offline", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    private val _all = MutableStateFlow(read())
    /** alle Downloads auf dem Gerät (jedes Konto) */
    val all: StateFlow<List<OfflineEntry>> = _all

    /** nur über WLAN laden (Standard) */
    var wifiOnly: Boolean
        get() = prefs.getBoolean("wlan", true)
        set(v) { prefs.edit().putBoolean("wlan", v).apply() }

    private fun read(): List<OfflineEntry> = runCatching { json.decodeFromString<List<OfflineEntry>>(list.readText()) }.getOrDefault(emptyList())

    @Synchronized private fun write(l: List<OfflineEntry>) {
        _all.value = l
        runCatching { File(dir, "liste.tmp").apply { writeText(json.encodeToString(l)) }.renameTo(list) }
    }

    @Synchronized private fun update(id: String, owner: String, f: (OfflineEntry) -> OfflineEntry) =
        write(_all.value.map { if (it.id == id && it.owner == owner) f(it) else it })

    private fun owner(s: Session) = s.server.trimEnd('/') + "|" + s.userId
    private fun owner() = graph.sessions.session.value?.let(::owner)

    /** Downloads des angemeldeten Kontos */
    fun mine(l: List<OfflineEntry> = _all.value) = owner()?.let { o -> l.filter { it.owner == o } }.orEmpty()

    /** fertig geladen und noch da → abspielbar ohne Server */
    fun playable(id: String): OfflineEntry? = mine().firstOrNull { it.id == id && it.done && File(it.file).exists() }

    fun entry(id: String): OfflineEntry? = mine().firstOrNull { it.id == id }

    // ---- Anbieten ----

    /** Was es zu laden gäbe: ein Film/eine Folge, oder bei einer Staffel alle ihre Folgen */
    suspend fun offer(s: Session, id: String, seasonId: String? = null): OfflineOffer? = withContext(Dispatchers.IO) {
        runCatching {
            val items = if (seasonId != null) graph.repo.seasonEpisodesFull(s, id, seasonId) else listOfNotNull(graph.repo.itemFull(s, id))
            if (items.isEmpty()) return@runCatching null
            val first = items.first()
            val title = if (seasonId != null) "${first.seriesName.orEmpty()} · ${first.seasonName ?: "Staffel"}" else first.name.orEmpty()
            val src = first.mediaSources?.firstOrNull()
            val v = src?.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO }
            OfflineOffer(
                title = title,
                runMs = items.sumOf { (it.runTimeTicks ?: 0L) / 10_000L },
                originalBytes = items.sumOf { it.mediaSources?.firstOrNull()?.size ?: 0L },
                count = items.size,
                ids = items.map { it.id.toString() },
                srcCodec = v?.codec.orEmpty(), srcWidth = v?.width ?: 0, srcHeight = v?.height ?: 0,
                srcVideoBps = v?.bitRate ?: ((src?.bitrate ?: 0) - 640_000).coerceAtLeast(0),
                srcRange = v?.videoRangeType?.serialName?.takeIf { it != "SDR" && it != "Unknown" }.orEmpty(),
            )
        }.onFailure { Timber.w(it, "Download anbieten") }.getOrNull()
    }

    // ---- Laden ----

    /** Laden beginnen (für jeden Eintrag der Liste) – bereits vorhandene in anderer Qualität werden ersetzt */
    fun start(s: Session, ids: List<String>, q: OfflineSpec, name: String = q.label()) {
        if (!q.original) lastCustom = q
        scope.launch {
            ids.forEach { id -> runCatching { startOne(s, id, q, name) }.onFailure { Timber.w(it, "Download %s", id) } }
            watch()
        }
    }

    /** zuletzt gewählte eigene Einstellung (wird beim nächsten Mal vorgeschlagen) */
    var lastCustom: OfflineSpec
        get() = runCatching { json.decodeFromString<OfflineSpec>(prefs.getString("eigen", null)!!).copy(codec = "auto") }.getOrDefault(OfflineSpec("auto", 1280, 3_000_000, 192_000, 2))
        set(v) { prefs.edit().putString("eigen", json.encodeToString(v)).apply() }

    private suspend fun startOne(s: Session, id: String, q: OfflineSpec, name: String) {
        val o = owner(s)
        _all.value.firstOrNull { it.id == id && it.owner == o }?.let { old ->
            if (old.spec == q && old.state != "fehler") return
            delete(old)
        }
        val item = graph.repo.itemFull(s, id) ?: return
        val src = item.mediaSources?.firstOrNull() ?: return
        val base = graph.conn.current() ?: s.server
        val iid = item.id.toString().replace("-", "")
        val audio = pickAudio(item, src)
        val ext = if (q.original) src.path?.substringAfterLast('.', "mkv")?.takeIf { it.length in 2..4 } ?: "mkv" else "mkv"
        val url = if (q.original) "$base/Items/$iid/Download" else buildString {
            append("$base/Videos/$iid/stream.mkv?static=false&mediaSourceId=${src.id}&container=mkv")
            // HEVC, wenn der Server darf, sonst H.264 (er nimmt den ersten, den er kodieren kann)
            append("&videoCodec=${if (q.codec == "auto") "hevc,h264" else q.codec}&audioCodec=aac&audioChannels=${q.channels}&audioBitRate=${q.audioBps}")
            append("&videoBitRate=${q.videoBps}&allowVideoStreamCopy=false&allowAudioStreamCopy=false")
            if (q.maxW > 0) append("&maxWidth=${q.maxW}")
            append("&h264-profile=high&h264-level=41&hevc-profile=main&hevc-level=150")
            append("&subtitleMethod=Drop")
            audio?.let { append("&audioStreamIndex=${it.index}") }
            append("&deviceId=${graph.repo.deviceId(s)}&playSessionId=rs-offline-$iid")
        }
        val outDir = app.getExternalFilesDir("Offline") ?: File(app.filesDir, "Offline").apply { mkdirs() }
        val fname = "$iid-${if (q.original) "original" else "${q.codec}-${q.maxW}-${q.videoBps / 1000}"}.$ext"
        File(outDir, fname).delete()
        val run = (item.runTimeTicks ?: 0L) / 10_000L
        val est = if (q.original) src.size ?: 0L else q.estimate(run)
        val title = item.name.orEmpty()
        val req = DownloadManager.Request(Uri.parse(url))
            .addRequestHeader("Authorization", graph.repo.authHeader(s))
            .setTitle(if (item.seriesName != null) "${item.seriesName} · $title" else title)
            .setDescription("Romeserver · $name")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            // „nur WLAN“ über die Netzart – nicht über „getaktet“: viele WLANs (Hotspot, manche Router) gelten als getaktet,
            // dann wartete der Download dort für immer
            .apply { if (wifiOnly) setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI) }
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(app, "Offline", fname)
        val dmId = dm.enqueue(req)
        // Untertitel (Text) als eigene Dateien; beim Original nur die, die neben der Datei liegen (eingebettete sind drin)
        val subDir = File(dir, "sub").apply { mkdirs() }
        val subs = src.mediaStreams.orEmpty().filter { st ->
            st.type == MediaStreamType.SUBTITLE && st.isTextSubtitleStream && (!q.original || st.isExternal)
        }.mapNotNull { st ->
            val f = File(subDir, "$iid-${st.index}.srt")
            val ok = graph.repo.fetchTo(s, "$base/Videos/$iid/${src.id}/Subtitles/${st.index}/Stream.srt", f)
            if (ok) OfflineSub(st.index, st.language ?: "und", st.displayTitle ?: st.language ?: "Untertitel", f.path) else null
        }
        // Bild für die Liste (offline gibt es keinen Server)
        val poster = (item.seriesId?.takeIf { item.seriesPrimaryImageTag != null }?.let { sid -> "$base/Items/$sid/Images/Primary?maxWidth=300&tag=${item.seriesPrimaryImageTag}" }
            ?: item.imageTags?.get(org.jellyfin.sdk.model.api.ImageType.PRIMARY)?.let { t -> "$base/Items/$iid/Images/Primary?maxWidth=300&tag=$t" })
            ?.let { u -> File(File(dir, "bild").apply { mkdirs() }, "$iid.jpg").takeIf { f -> graph.repo.fetchTo(s, u, f) }?.path }
        // Medienquelle so, wie die Datei wirklich ist: umgewandelt nur Bild, eine Tonspur und die Untertitel daneben
        val local = localSource(src, q, audio, subs)
        File(dir, "$iid.json").writeText(json.encodeToString(OfflineMeta(item, local)))
        val e = OfflineEntry(
            id = item.id.toString(), owner = owner(s), kind = if (item.type == org.jellyfin.sdk.model.api.BaseItemKind.EPISODE) "folge" else "film",
            title = title, series = item.seriesName, seriesId = item.seriesId?.toString(), season = item.parentIndexNumber, episode = item.indexNumber,
            year = item.productionYear, quality = if (q.original) "original" else "eigen", spec = q, label = name, file = File(outDir, fname).path, dm = dmId, estimate = est, added = System.currentTimeMillis(),
            runMs = run, poster = poster, subs = subs, posMs = (item.userData?.playbackPositionTicks ?: 0L) / 10_000L, played = item.userData?.played == true,
        )
        synchronized(this) { write(_all.value.filterNot { it.id == e.id && it.owner == e.owner } + e) }
    }

    /** Tonspur für umgewandelte Downloads: gemerkte/gewünschte Sprache, sonst die des Servers */
    private fun pickAudio(item: BaseItemDto, src: MediaSourceInfo): MediaStream? {
        val streams = src.mediaStreams.orEmpty()
        val pick = runCatching { graph.lang.pick(item.seriesId?.toString(), streams) }.getOrNull()
        return pick?.audio?.let { i -> streams.getOrNull(i) }?.takeIf { it.type == MediaStreamType.AUDIO }
            ?: streams.firstOrNull { it.type == MediaStreamType.AUDIO && it.index == src.defaultAudioStreamIndex }
            ?: streams.firstOrNull { it.type == MediaStreamType.AUDIO }
    }

    private fun localSource(src: MediaSourceInfo, q: OfflineSpec, audio: MediaStream?, subs: List<OfflineSub>): MediaSourceInfo {
        val streams = src.mediaStreams.orEmpty()
        val ext = subs.associateBy { it.index }
        if (q.original) {
            return src.copy(mediaStreams = streams.map { st -> ext[st.index]?.let { st.copy(deliveryMethod = SubtitleDeliveryMethod.EXTERNAL, deliveryUrl = it.file) } ?: st })
        }
        val v = streams.firstOrNull { it.type == MediaStreamType.VIDEO }
        val out = ArrayList<MediaStream>()
        // welcher Codec es wird, entscheidet der Server (HEVC/H.264) – der Player liest ihn aus der Datei
        v?.let { out += it.copy(index = 0, codec = if (q.codec == "h264") "h264" else "hevc", width = null, height = null, bitRate = q.videoBps) }
        audio?.let { out += it.copy(index = out.size, codec = "aac", channels = minOf(it.channels ?: 2, q.channels), isExternal = false) }
        subs.forEach { sb ->
            streams.firstOrNull { it.index == sb.index }?.let { st ->
                out += st.copy(index = out.size, codec = "srt", isExternal = true, deliveryMethod = SubtitleDeliveryMethod.EXTERNAL, deliveryUrl = sb.file)
            }
        }
        return src.copy(mediaStreams = out, container = "mkv", size = null, bitrate = q.videoBps + q.audioBps,
            defaultAudioStreamIndex = if (audio != null) 1 else null, defaultSubtitleStreamIndex = null)
    }

    /** Eintrag und Quelle zum Abspielen */
    fun meta(e: OfflineEntry): Pair<BaseItemDto, MediaSourceInfo>? = runCatching {
        json.decodeFromString<OfflineMeta>(File(dir, e.id.replace("-", "") + ".json").readText()).let { it.item to it.source }
    }.onFailure { Timber.w(it, "Download-Angaben fehlen") }.getOrNull()

    // ---- Beobachten ----

    private var watcher: Job? = null

    /** Stand der laufenden Downloads beim Download-Dienst abfragen (solange welche laufen) */
    fun watch() {
        if (watcher?.isActive == true) return
        watcher = scope.launch {
            while (isActive) {
                val running = _all.value.filter { it.state == "laedt" }
                if (running.isEmpty()) break
                running.forEach { e -> poll(e) }
                delay(1_000)
            }
        }
    }

    private fun poll(e: OfflineEntry) {
        val c = runCatching { dm.query(DownloadManager.Query().setFilterById(e.dm)) }.getOrNull()
        if (c == null || !c.moveToFirst()) { c?.close(); if (!File(e.file).exists()) update(e.id, e.owner) { it.copy(state = "fehler") }; return }
        c.use {
            val st = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val got = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val tot = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).coerceAtLeast(0)
            when (st) {
                DownloadManager.STATUS_SUCCESSFUL -> update(e.id, e.owner) { x -> x.copy(state = "fertig", bytes = File(x.file).length(), total = File(x.file).length()) }
                DownloadManager.STATUS_FAILED -> {
                    val why = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    Timber.w("Download %s gescheitert (%d)", e.title, why)
                    val note = when (why) {
                        401, 403 -> "Keine Berechtigung zum Herunterladen"
                        404 -> "Am Server nicht gefunden"
                        in 500..599 -> "Server-Fehler ($why)"
                        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Zu wenig Speicher"
                        DownloadManager.ERROR_CANNOT_RESUME, DownloadManager.ERROR_HTTP_DATA_ERROR -> "Verbindung abgebrochen"
                        else -> null
                    }
                    update(e.id, e.owner) { x -> x.copy(state = "fehler", note = note) }
                }
                else -> {
                    // steht er? sagen, warum
                    val note = if (st == DownloadManager.STATUS_PAUSED) when (it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))) {
                        DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Wartet auf WLAN"
                        DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Wartet auf Netz"
                        DownloadManager.PAUSED_WAITING_TO_RETRY -> "Versucht es gleich erneut"
                        else -> "Pausiert"
                    } else if (st == DownloadManager.STATUS_PENDING) "In der Warteschlange" else null
                    if (got != e.bytes || tot != e.total || note != e.note) update(e.id, e.owner) { x -> x.copy(bytes = got, total = tot, note = note) }
                }
            }
        }
    }

    // ---- Löschen ----

    fun delete(e: OfflineEntry) {
        runCatching { if (e.dm >= 0) dm.remove(e.dm) }
        File(e.file).delete()
        e.subs.forEach { File(it.file).delete() }
        // Bild und Angaben nur weg, wenn kein anderes Konto denselben Titel hat
        if (_all.value.none { it.id == e.id && it.owner != e.owner }) {
            e.poster?.let { File(it).delete() }
            File(dir, e.id.replace("-", "") + ".json").delete()
        }
        synchronized(this) { write(_all.value.filterNot { it.id == e.id && it.owner == e.owner }) }
    }

    /** gescheitert → mit derselben Qualität neu */
    fun retry(e: OfflineEntry) {
        val s = graph.sessions.session.value ?: return
        val q = e.spec ?: OfflineSpec.ORIGINAL
        delete(e)
        start(s, listOf(e.id), q, e.label.ifBlank { q.label() })
    }

    // ---- Gesehen (offline) ----

    /** Stelle beim Abspielen merken; dirty → beim nächsten Verbinden melden */
    fun position(id: String, ms: Long, played: Boolean, sent: Boolean) {
        val o = owner() ?: return
        update(id, o) { it.copy(posMs = if (played) 0 else ms, played = it.played || played, dirty = !sent) }
    }

    /** offline Gesehenes nachtragen (beim Start und nach jedem Wiederverbinden) */
    fun sync() {
        val s = graph.sessions.session.value ?: return
        val o = owner(s)
        val todo = _all.value.filter { it.owner == o && it.dirty }
        if (todo.isEmpty()) return
        scope.launch {
            todo.forEach { e ->
                val ok = graph.repo.reportOffline(s, e.id, e.posMs, e.played)
                if (ok) update(e.id, e.owner) { it.copy(dirty = false) }
            }
        }
    }

    /** belegter Platz (fertige und laufende) und frei auf dem Gerät */
    fun usedBytes(l: List<OfflineEntry>) = l.sumOf { if (it.done) it.total else it.bytes }
    fun freeBytes(): Long = (app.getExternalFilesDir("Offline") ?: app.filesDir).usableSpace
}
