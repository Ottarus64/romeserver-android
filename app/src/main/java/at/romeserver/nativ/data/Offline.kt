package at.romeserver.nativ.data

import android.content.Context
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
data class OfflineSpec(
    val codec: String = "orig", val maxW: Int = 0, val videoBps: Int = 0, val audioBps: Int = 192_000, val channels: Int = 2,
    val audioCodec: String = "aac",
) {
    val original get() = codec == "orig"
    /** Bild unverändert übernehmen (nur Ton/Behälter neu): kostet den Server fast nichts und geht so schnell wie das Netz */
    val copy get() = codec.startsWith("copy")

    /** geschätzte Größe bei dieser Laufzeit (Original: unbekannt → 0) */
    fun estimate(runMs: Long): Long = if (original) 0 else (videoBps.toLong() + audioBps) * runMs / 8_000

    fun label(): String = if (original) "Original" else if (copy) listOfNotNull(
        "Bild unverändert", mbit(videoBps),
    ).joinToString(" · ") else listOfNotNull(
        when (maxW) { 0 -> "Auflösung wie Original"; 1920 -> "1080p"; 1280 -> "720p"; 3840 -> "4K"; else -> "${maxW}px" },
        when (codec) { "hevc" -> "HEVC"; "h264" -> "H.264"; "av1" -> "AV1"; else -> null },
        mbit(videoBps),
        if (channels > 2) "5.1" else null,
    ).joinToString(" · ")

    companion object {
        val ORIGINAL = OfflineSpec()
        fun mbit(bps: Int) = (if (bps % 1_000_000 == 0) "${bps / 1_000_000}" else String.format(java.util.Locale.GERMAN, "%.1f", bps / 1e6)) + " Mbit/s"
    }
}

/**
 * Eine Download-Stufe, wie man sie einstellt (Einstellungen → Downloads): Höchstbreite (3840/1920/1280), Bild-Datenrate,
 * Bild-Codec („auto“ = HEVC, wenn der Server darf, sonst H.264), Ton-Codec, -Datenrate und -Kanäle.
 */
@Immutable @Serializable
data class OfflineStep(
    val name: String, val maxW: Int, val videoBps: Int, val videoCodec: String = "auto",
    val audioCodec: String = "aac", val audioBps: Int = 192_000, val channels: Int = 2,
)

/** Die drei Stufen (immer drei) und ob Untertitel mitgeladen werden. Kommt vom Admin (für alle) oder ist die eigene. */
@Immutable @Serializable
data class OfflineLadder(val steps: List<OfflineStep>, val subs: Boolean = true) {
    companion object {
        /** wie bei Neptune, aber 720p nur ganz unten: Hoch 1080p/8 Mbit, Mittel 1080p/4 Mbit, Sparsam 720p/2 Mbit */
        val DEFAULT = OfflineLadder(listOf(
            OfflineStep("Hoch", 1920, 8_000_000, audioBps = 384_000, channels = 6),
            OfflineStep("Mittel", 1920, 4_000_000, audioBps = 192_000, channels = 2),
            OfflineStep("Sparsam", 1280, 2_000_000, audioBps = 128_000, channels = 2),
        ))
    }
}

@Immutable
data class OfflinePreset(val key: String, val name: String, val spec: OfflineSpec)

/**
 * Die Stufen für einen Titel: nie mehr Datenrate als 90 % des Originals (sonst wäre eine Stufe größer als die Datei
 * selbst), nie höher aufgelöst als das Original – bei einer kleinen Quelle rücken sie entsprechend nach unten.
 */
/**
 * Zeile unter einem umgewandelten Download: wie viel schneller als Echtzeit, wie lange noch, womit.
 * Faktor aus dem Fortschritt (Anteil × Laufzeit ÷ vergangene Zeit) – Bilder/s allein sagen ohne Bildrate der Quelle wenig.
 */
fun transcodeLine(t: TranscodeNow, elapsedMs: Long, runMs: Long): String {
    val pct = t.pct?.takeIf { it > 0.5 }
    val factor = when {
        pct != null && runMs > 0 && elapsedMs > 0 -> pct / 100 * runMs / elapsedMs
        (t.fps ?: 0f) > 0 -> (t.fps ?: 0f) / 24.0
        else -> null
    }
    val left = pct?.let { ((elapsedMs * (100 - it) / it) / 60_000.0) }
    return listOfNotNull(
        if (t.direct) "Bild wird übernommen" else factor?.let { "${if (it >= 10) it.toInt().toString() else "%.1f".format(java.util.Locale.GERMAN, it)}× Echtzeit" },
        left?.let { if (it < 1) "gleich fertig" else "noch ${kotlin.math.ceil(it).toInt()} Min." },
        when (t.hw) { null -> null; "none" -> "ohne Hardware"; else -> t.hw.uppercase() },
    ).joinToString(" · ")
}

fun offlinePresets(o: OfflineOffer, ladder: OfflineLadder = OfflineLadder.DEFAULT): List<OfflinePreset> {
    val src = o.srcVideoBps.takeIf { it > 0 }?.let { (it * 0.9).toLong() } ?: Long.MAX_VALUE
    val srcCodec = o.srcCodec.lowercase()
    val copyable = srcCodec in setOf("h264", "hevc", "av1") && o.srcVideoBps > 0
    return ladder.steps.take(3).mapIndexed { i, st ->
        // Original passt schon in die Stufe (Datenrate, Auflösung, Codec): Bild nicht neu rechnen, nur übernehmen – das
        // spart dem Server die ganze Arbeit. Nur die oberste Stufe, die tieferen sollen ja wirklich kleiner werden
        if (i == 0 && copyable && st.videoBps >= o.srcVideoBps && (o.srcWidth == 0 || o.srcWidth <= st.maxW) && (st.videoCodec == "auto" || st.videoCodec == srcCodec)) {
            return@mapIndexed OfflinePreset("s$i", st.name, OfflineSpec("copy:$srcCodec", 0, o.srcVideoBps, st.audioBps, st.channels, st.audioCodec))
        }
        // je tiefer die Stufe, desto deutlicher unter dem Original (sonst wären bei kleinen Dateien alle drei gleich)
        val share = listOf(1.0, 0.6, 0.35).getOrElse(i) { 0.35 }
        val bps = (minOf(st.videoBps.toLong(), (src * share).toLong()).toInt() / 250_000 * 250_000).coerceAtLeast(750_000)
        OfflinePreset("s$i", st.name, OfflineSpec(st.videoCodec, if (o.srcWidth in 1..st.maxW) 0 else st.maxW, bps, st.audioBps, st.channels, st.audioCodec))
    }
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
    /** Pfad am Server (ohne Adresse) – geladen wird über den gerade gültigen Weg (Heimnetz/Tailscale) */
    val path: String = "",
    /** umgewandelt: wie schnell der Server gerade rechnet und womit („12× Echtzeit · noch 3 Min. · QSV“) */
    val speed: String? = null,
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
    private val prefs = app.getSharedPreferences("rs-offline", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    private val _all = MutableStateFlow(read())
    /** alle Downloads auf dem Gerät (jedes Konto) */
    val all: StateFlow<List<OfflineEntry>> = _all

    // ---- Stufen (Einstellungen → Downloads) ----

    private val _ladderMine = MutableStateFlow(runCatching { json.decodeFromString<OfflineLadder>(prefs.getString("stufen", null)!!) }.getOrNull())
    /** eigene Stufen (null = keine eigenen) */
    val ladderMine: StateFlow<OfflineLadder?> = _ladderMine
    private val _ladderServer = MutableStateFlow(runCatching { json.decodeFromString<OfflineLadder>(prefs.getString("stufen-server", null)!!) }.getOrNull())
    /** vom Admin für alle vorgegeben (über den Vermittler; zuletzt bekannt) */
    val ladderServer: StateFlow<OfflineLadder?> = _ladderServer

    /** was gilt: eigene, sonst die des Admins, sonst die eingebauten */
    fun ladder(): OfflineLadder = _ladderMine.value ?: _ladderServer.value ?: OfflineLadder.DEFAULT

    fun setMine(l: OfflineLadder?) {
        _ladderMine.value = l
        prefs.edit().apply { if (l == null) remove("stufen") else putString("stufen", json.encodeToString(l)) }.apply()
    }

    /** Vorgabe des Admins holen (Vermittler ab Schnittstelle 9) */
    suspend fun pullServer() {
        runCatching {
            val raw = graph.rs.raw("GET", "/offline-stufen")
            val o = json.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonObject
            val st = o?.get("stufen")
            val l = if (st == null || st is kotlinx.serialization.json.JsonNull) null else json.decodeFromJsonElement(OfflineLadder.serializer(), st)
            _ladderServer.value = l
            prefs.edit().apply { if (l == null) remove("stufen-server") else putString("stufen-server", json.encodeToString(l)) }.apply()
        }.onFailure { Timber.d(it, "Download-Stufen vom Vermittler") }
    }

    /** Admin: Stufen für alle festlegen (null = Vorgabe entfernen) */
    suspend fun pushServer(l: OfflineLadder?): Boolean = runCatching {
        val body = if (l == null) "{\"stufen\":null}" else "{\"stufen\":" + json.encodeToString(l) + "}"
        graph.rs.raw("PUT", "/offline-stufen", body)
        _ladderServer.value = l
        prefs.edit().apply { if (l == null) remove("stufen-server") else putString("stufen-server", json.encodeToString(l)) }.apply()
        true
    }.onFailure { Timber.w(it, "Download-Stufen für alle") }.getOrDefault(false)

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
        val subsWanted = ladder().subs
        val audio = pickAudio(item, src)
        val ext = if (q.original) src.path?.substringAfterLast('.', "mkv")?.takeIf { it.length in 2..4 } ?: "mkv" else "mkv"
        val path = if (q.original) "/Items/$iid/Download" else buildString {
            append("/Videos/$iid/stream.mkv?static=false&mediaSourceId=${src.id}&container=mkv")
            // „auto“: HEVC, wenn der Server darf, sonst H.264 (er nimmt den ersten, den er kodieren kann)
            // Ton übernehmen, wenn er schon passt (spart Rechenzeit)
            append("&audioCodec=${q.audioCodec}&audioChannels=${q.channels}&audioBitRate=${q.audioBps}&allowAudioStreamCopy=true")
            if (q.copy) append("&videoCodec=${q.codec.substringAfter(':')}&allowVideoStreamCopy=true")
            else {
                append("&videoCodec=${if (q.codec == "auto") "hevc,h264" else q.codec}&videoBitRate=${q.videoBps}&allowVideoStreamCopy=false")
                if (q.maxW > 0) append("&maxWidth=${q.maxW}")
                append("&h264-profile=high&h264-level=41&hevc-profile=main&hevc-level=150")
            }
            append("&subtitleMethod=Drop")
            audio?.let { append("&audioStreamIndex=${it.index}") }
            append("&deviceId=${graph.repo.deviceId(s)}&playSessionId=rs-offline-$iid")
        }
        val outDir = app.getExternalFilesDir("Offline") ?: File(app.filesDir, "Offline").apply { mkdirs() }
        val fname = "$iid-${if (q.original) "original" else "${q.codec.replace(':', '-')}-${q.maxW}-${q.videoBps / 1000}"}.$ext"
        File(outDir, fname).delete()
        val run = (item.runTimeTicks ?: 0L) / 10_000L
        val est = if (q.original) src.size ?: 0L else q.estimate(run)
        val title = item.name.orEmpty()
        // Untertitel (Text) als eigene Dateien; beim Original nur die, die neben der Datei liegen (eingebettete sind drin)
        val subDir = File(dir, "sub").apply { mkdirs() }
        val subs = src.mediaStreams.orEmpty().filter { st ->
            subsWanted && st.type == MediaStreamType.SUBTITLE && st.isTextSubtitleStream && (!q.original || st.isExternal)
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
            year = item.productionYear, quality = if (q.original) "original" else "eigen", spec = q, label = name, file = File(outDir, fname).path, path = path, estimate = est, added = System.currentTimeMillis(),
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
        v?.let { out += if (q.copy) it.copy(index = 0) else it.copy(index = 0, codec = if (q.codec == "h264") "h264" else "hevc", width = null, height = null, bitRate = q.videoBps) }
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

    // ---- Laden (eigener Downloader) ----
    //
    // Nicht mehr über den Download-Dienst von Android: der holte die Datei über eine feste Adresse – unterwegs (Tailscale)
    // kam er an die Heimadresse nicht heran und stand für immer bei 0. Jetzt lädt die App selbst, über den gerade gültigen
    // Weg (Wechsel Heimnetz ↔ Tailscale mitten im Download inklusive), setzt nach Abbrüchen an derselben Stelle fort
    // (Original; umgewandelte Dateien beginnen neu) und läuft als Vordergrund-Dienst weiter, wenn die App zu ist.

    private val http by lazy {
        okhttp3.OkHttpClient.Builder()
            .addInterceptor(graph.conn.rewrite)
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            // umgewandelte Dateien: der Server rechnet erst, bevor Daten kommen
            .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    private var runner: Job? = null

    /** Warteschlange anstoßen: Dienst starten (hält die App am Leben) – geht das nicht (App im Hintergrund), gleich hier */
    fun watch() {
        if (_all.value.none { it.state == "laedt" }) return
        val started = runCatching {
            androidx.core.content.ContextCompat.startForegroundService(app, android.content.Intent(app, OfflineService::class.java))
        }.isSuccess
        if (!started) runQueue()
    }

    /** vom Dienst (oder direkt): alle wartenden nacheinander laden; fertig, wenn nichts mehr wartet */
    fun runQueue(onProgress: (OfflineEntry?) -> Unit = {}): Job {
        runner?.takeIf { it.isActive }?.let { return it }
        return scope.launch {
            while (isActive) {
                val e = _all.value.filter { it.state == "laedt" && it.path.isNotEmpty() }.minByOrNull { it.added } ?: break
                if (wifiOnly && !onWifi()) {
                    _all.value.filter { it.state == "laedt" }.forEach { x -> update(x.id, x.owner) { it.copy(note = "Wartet auf WLAN") } }
                    Timber.i("Downloads warten auf WLAN")
                    break
                }
                onProgress(e)
                fetch(e)
            }
            onProgress(null)
        }.also { runner = it }
    }

    /** im WLAN (oder Ethernet)? – auch hinter Tailscale (VPN), dann zählt das Netz darunter */
    private fun onWifi(): Boolean {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        @Suppress("DEPRECATION")
        return cm.allNetworks.any { n ->
            val c = cm.getNetworkCapabilities(n) ?: return@any false
            c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))
        }
    }

    private suspend fun fetch(e0: OfflineEntry) {
        val s = graph.sessions.accounts.value.firstOrNull { owner(it) == e0.owner }
        if (s == null) { update(e0.id, e0.owner) { it.copy(state = "fehler", note = "Konto nicht mehr angemeldet") }; return }
        val f = File(e0.file).apply { parentFile?.mkdirs() }
        val resumable = e0.spec?.original != false
        // umgewandelt: nebenher beim Server nachsehen, wie schnell er rechnet und ob mit Hardware (steht in der Zeile)
        val watchJob = if (resumable) null else scope.launch {
            val t0 = System.currentTimeMillis()
            var logged = 0L
            delay(4_000)
            while (isActive) {
                graph.repo.transcodeInfo(s)?.let { t ->
                    val now = System.currentTimeMillis()
                    val sp = transcodeLine(t, now - t0, e0.runMs)
                    // nicht jede Zeile ins Protokoll – alle 30 s reicht zum Nachsehen
                    if (now - logged > 30_000) { logged = now; Timber.i("Download %s: %s (%.0f %%, %s Bilder/s, %s)", e0.title, sp, t.pct ?: -1.0, t.fps, t.hw ?: "?") }
                    update(e0.id, e0.owner) { cur ->
                        // Fortschritt des Servers macht die Größe genau: bisher geladen ÷ Anteil fertig
                        val pct = t.pct ?: 0.0
                        val est = if (pct in 3.0..99.0 && cur.bytes > 0) (cur.bytes / (pct / 100)).toLong() else cur.estimate
                        cur.copy(speed = sp, estimate = est)
                    }
                }
                delay(4_000)
            }
        }
        try { fetchLoop(e0, s, f, resumable) } finally { watchJob?.cancel() }
    }

    private suspend fun fetchLoop(e0: OfflineEntry, s: Session, f: File, resumable: Boolean) {
        var tries = 0
        while (true) {
            val e = _all.value.firstOrNull { it.id == e0.id && it.owner == e0.owner && it.state == "laedt" } ?: return   // gelöscht/abgebrochen
            val have = if (resumable && f.exists()) f.length() else 0L
            val base = graph.conn.current() ?: s.server
            val req = okhttp3.Request.Builder().url(base + e.path).header("Authorization", graph.repo.authHeader(s))
                .apply { if (have > 0) header("Range", "bytes=$have-") }.build()
            try {
                update(e.id, e.owner) { it.copy(note = if (tries == 0 && have == 0L) "Startet …" else null) }
                http.newCall(req).execute().use { r ->
                    if (r.code == 416 && have > 0) return@use      // schon ganz da
                    if (!r.isSuccessful) {
                        val note = when (r.code) {
                            401, 403 -> "Keine Berechtigung zum Herunterladen (Jellyfin: „Herunterladen erlauben“)"
                            404 -> "Am Server nicht gefunden"
                            else -> null
                        }
                        if (note != null) { update(e.id, e.owner) { it.copy(state = "fehler", note = note) }; Timber.w("Download %s: HTTP %d", e.title, r.code); return }
                        throw java.io.IOException("HTTP ${r.code}")
                    }
                    val body = r.body ?: throw java.io.IOException("leer")
                    val append = r.code == 206 && have > 0
                    val len = body.contentLength()
                    val total = if (len > 0) (if (append) have + len else len) else 0L
                    Timber.i("Download %s: %s ab %d (%s)", e.title, if (append) "weiter" else "neu", have, if (total > 0) "$total B" else "Länge offen")
                    java.io.FileOutputStream(f, append).use { out ->
                        val buf = ByteArray(256 * 1024)
                        val inp = body.byteStream()
                        var got = if (append) have else 0L
                        var last = 0L
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            got += n
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - last > 500) {
                                last = now
                                // abgebrochen (gelöscht)? dann aufhören
                                if (_all.value.none { it.id == e.id && it.owner == e.owner && it.state == "laedt" }) return
                                val g = got
                                update(e.id, e.owner) { it.copy(bytes = g, total = total, note = null) }
                            }
                        }
                    }
                }
                val len = f.length()
                update(e.id, e.owner) { it.copy(state = "fertig", bytes = len, total = len, note = null, speed = null) }
                Timber.i("Download fertig: %s (%d B)", e.title, len)
                return
            } catch (x: java.io.IOException) {
                tries++
                Timber.w(x, "Download %s unterbrochen (%d.)", e.title, tries)
                if (tries >= 8) { update(e.id, e.owner) { it.copy(state = "fehler", note = "Verbindung zum Server abgebrochen") }; return }
                update(e.id, e.owner) { it.copy(note = "Verbindung unterbrochen – versucht es erneut") }
                graph.conn.refreshAsync(force = true)
                delay(minOf(30_000L, 2_000L * tries * tries))
                if (wifiOnly && !onWifi()) { update(e.id, e.owner) { it.copy(note = "Wartet auf WLAN") }; return }
            }
        }
    }

    /** beim Start: Downloads aus dem alten Weg (Download-Dienst von Android) neu anstoßen */
    fun migrate() {
        _all.value.filter { it.state == "laedt" && (it.dm >= 0 || it.path.isEmpty()) }.forEach { e ->
            runCatching { if (e.dm >= 0) app.getSystemService(android.app.DownloadManager::class.java)?.remove(e.dm) }
            update(e.id, e.owner) { it.copy(state = "fehler", dm = -1, note = "Bitte neu starten (antippen)") }
        }
    }

    // ---- Löschen ----

    fun delete(e: OfflineEntry) {
        runCatching { if (e.dm >= 0) app.getSystemService(android.app.DownloadManager::class.java)?.remove(e.dm) }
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
