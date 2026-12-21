package at.romeserver.nativ.feature.offline

import at.romeserver.nativ.design.sheetBox
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.OfflineEntry
import at.romeserver.nativ.data.OfflineOffer
import at.romeserver.nativ.data.OfflineSpec
import at.romeserver.nativ.data.offlinePresets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlin.math.roundToInt
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.ui.Route
import java.io.File

/** Was heruntergeladen werden soll: ein Film/eine Folge (id) oder eine ganze Staffel (id = Serie, seasonId) */
@Immutable
data class DownloadAsk(val id: String, val seasonId: String? = null)

/** Downloads des Kontos und „Herunterladen“-Blatt öffnen – Root stellt es bereit (Detail- und Folgenseiten lesen es) */
@Immutable
data class OfflineUi(val mine: List<OfflineEntry> = emptyList(), val ask: (DownloadAsk) -> Unit = {})

val LocalOffline = compositionLocalOf { OfflineUi() }

/** „1,2 GB“ / „640 MB“ */
fun bytesDe(b: Long): String = when {
    b >= 1_000_000_000L -> String.format(java.util.Locale.GERMAN, "%.1f GB", b / 1e9)
    b >= 1_000_000L -> "${(b / 1e6).toInt()} MB"
    b > 0 -> "${(b / 1e3).toInt()} kB"
    else -> "–"
}

/** Knopf „Herunterladen“: Pfeil, beim Laden ein Ring mit dem Fortschritt, fertig ein Haken (in der Akzentfarbe) */
@Composable
fun DownloadButton(e: OfflineEntry?, size: Dp = 48.dp, onClick: () -> Unit) {
    val c = Rs.colors
    val done = e?.done == true
    Box(
        Modifier.size(size).clip(CircleShape).background(if (done) c.accent.copy(alpha = 0.22f) else c.button).rsPressable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (e != null && e.state == "laedt") {
            val p by animateFloatAsState(e.progress, tween(400), label = "dl")
            val col = c.accentText
            val track = c.text.copy(alpha = 0.15f)
            Canvas(Modifier.size(size * 0.58f)) {
                val w = 2.5.dp.toPx()
                drawArc(track, 0f, 360f, false, style = Stroke(w))
                drawArc(col, -90f, 360f * p.coerceAtLeast(0.03f), false, style = Stroke(w, cap = StrokeCap.Round), size = Size(this.size.width, this.size.height))
            }
            Icon(Icons.Rounded.Download, "Lädt", tint = c.text, modifier = Modifier.size(size * 0.28f))
        } else Icon(
            when { done -> Icons.Rounded.DownloadDone; e?.state == "fehler" -> Icons.Rounded.ErrorOutline; else -> Icons.Rounded.Download },
            if (done) "Auf dem ${at.romeserver.nativ.platform.AppInfo.device}" else "Herunterladen", tint = if (done) c.accentText else c.text, modifier = Modifier.size(size * 0.48f),
        )
    }
}

/** „HEVC · 4K · HDR10“ – was das Original ist */
fun originalLabel(o: OfflineOffer): String = listOfNotNull(
    when (o.srcCodec.lowercase()) { "hevc", "h265" -> "HEVC"; "h264", "avc" -> "H.264"; "av1" -> "AV1"; "vp9" -> "VP9"; "" -> null; else -> o.srcCodec.uppercase() },
    when { o.srcHeight >= 1600 || o.srcWidth >= 3000 -> "4K"; o.srcHeight >= 900 || o.srcWidth >= 1800 -> "1080p"; o.srcHeight >= 600 || o.srcWidth >= 1200 -> "720p"; o.srcHeight > 0 -> "${o.srcHeight}p"; else -> null },
    o.srcRange.takeIf { it.isNotBlank() }?.let { if (it.startsWith("DOVI")) "Dolby Vision" else it },
).joinToString(" · ")

/**
 * Blatt „Herunterladen“ (zustandslos bis auf die Auswahl): Original und genau drei Stufen (wie eingestellt – Einstellungen →
 * Downloads; Standard Hoch/Mittel 1080p, Sparsam 720p), jeweils mit Größe. Erst „Herunterladen“ startet. Liegt der Titel schon auf dem Gerät: was und wie groß,
 * und Löschen. offer = null → lädt noch.
 */
@Composable
fun DownloadSheet(
    offer: OfflineOffer?, current: OfflineEntry?, free: Long, wifiOnly: Boolean,
    onStart: (OfflineSpec, String) -> Unit, onDelete: () -> Unit, onAll: () -> Unit,
    startPick: String = "s1", ladder: at.romeserver.nativ.data.OfflineLadder = at.romeserver.nativ.data.OfflineLadder.DEFAULT,
) {
    val c = Rs.colors
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val shape = at.romeserver.nativ.design.sheetShape()
    val presets = remember(offer, ladder) { offer?.let { offlinePresets(it, ladder) }.orEmpty() }
    var pick by remember(offer) { mutableStateOf(startPick) }
    val runMs = offer?.runMs ?: 0L
    val chosen: Pair<OfflineSpec, String>? = if (pick == "original") OfflineSpec.ORIGINAL to "Original"
        else presets.firstOrNull { it.key == pick }?.let { it.spec to "${it.name} · ${it.spec.label()}" }
    // Bild kopiert: nie größer anzeigen als das Original (der Ton wird höchstens kleiner)
    fun size(sp: OfflineSpec): Long = if (sp.copy && (offer?.originalBytes ?: 0) > 0) minOf(sp.estimate(runMs), offer!!.originalBytes * 97 / 100) else sp.estimate(runMs)
    val est = chosen?.first?.let { if (it.original) offer?.originalBytes ?: 0 else size(it) } ?: 0
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.sheetBox(640.dp).fillMaxWidth().heightIn(max = at.romeserver.nativ.platform.screenDp().height - top - 30.dp - if (at.romeserver.nativ.design.Rs.layout.wide) 60.dp else 0.dp)
                .shadow(24.dp, shape).clip(shape).background(c.bg).border(1.dp, Color.White.copy(alpha = 0.06f), shape).rsPressable {}
                .padding(bottom = bottom + 12.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.26f)))
            }
            RsText("Herunterladen", Rs.type.sectionTitle.copy(fontSize = 22.sp, lineHeight = 27.sp), c.text, Modifier.padding(horizontal = 22.dp))
            RsText(
                offer?.let { o -> listOfNotNull(o.title, if (o.count > 1) "${o.count} Folgen" else null, durationDe(o.runMs)).joinToString(" · ") } ?: " ",
                Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(start = 22.dp, end = 22.dp, top = 2.dp, bottom = 10.dp), maxLines = 1,
            )
            if (current?.done == true) {
                Row(
                    Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.accent.copy(alpha = 0.14f)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.DownloadDone, null, tint = c.accentText, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        RsText("Auf dem ${at.romeserver.nativ.platform.AppInfo.device}", Rs.type.button.copy(fontSize = 16.sp), c.text)
                        RsText("${current.shown} · ${bytesDe(current.total)}", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, maxLines = 1)
                    }
                    Box(Modifier.size(42.dp).clip(CircleShape).rsPressable(onDelete), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Delete, "Vom ${at.romeserver.nativ.platform.AppInfo.device} löschen", tint = c.textDim, modifier = Modifier.size(22.dp))
                    }
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Option("Original", offer?.let(::originalLabel)?.ifBlank { null } ?: "Die Datei, wie sie auf dem Server liegt",
                    offer?.originalBytes?.takeIf { it > 0 }?.let(::bytesDe) ?: " ", pick == "original") { pick = "original" }
                presets.forEach { p ->
                    Option(p.name, p.spec.label(), "≈ " + bytesDe(size(p.spec)), pick == p.key) { pick = p.key }
                }
                if (offer == null) repeat(3) { Option(" ", " ", " ", false) {} }
            }
            RsText(
                "Frei auf dem ${at.romeserver.nativ.platform.AppInfo.device}: ${bytesDe(free)}" + if (wifiOnly && !at.romeserver.nativ.platform.AppInfo.desktop) " · lädt nur im WLAN" else "",
                Rs.type.cardSub.copy(fontSize = 13.sp), if (est > free) c.danger else c.textDim, Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 10.dp),
            )
            val same = current != null && current.state != "fehler" && chosen != null && (current.spec ?: OfflineSpec.ORIGINAL) == chosen.first
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RsButton("Alle", Modifier.width(96.dp), primary = false, onClick = onAll)
                RsButton(
                    when { same -> if (current?.done == true) "Schon geladen" else "Lädt schon"; est > 0 -> "Herunterladen · ≈ ${bytesDe(est)}"; else -> "Herunterladen" },
                    Modifier.weight(1f), enabled = offer != null && chosen != null && !same && est <= free,
                ) { chosen?.let { (sp, name) -> onStart(sp, name) } }
            }
        }
    }
}

private fun durationDe(ms: Long): String? {
    if (ms <= 0) return null
    val m = (ms / 60_000).toInt()
    return if (m >= 60) "${m / 60} h ${m % 60} Min." else "$m Min."
}

/** eine Wahl: Name, was es ist, Größe – ausgewählt mit Akzent-Rand */
@Composable
private fun Option(name: String, sub: String, size: String, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    val bc by androidx.compose.animation.animateColorAsState(if (on) c.accent else Color.Transparent, tween(180), label = "rand")
    Row(
        Modifier.padding(horizontal = 14.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (on) c.accent.copy(alpha = 0.10f) else c.surface).border(1.5.dp, bc, RoundedCornerShape(16.dp))
            .rsPressable(onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (on) c.accent else c.textDim.copy(alpha = 0.5f), CircleShape), contentAlignment = Alignment.Center) {
            if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(c.accent))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            RsText(name, Rs.type.body.copy(fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold), c.text)
            RsText(sub, Rs.type.cardSub.copy(fontSize = 13.5.sp), c.textDim, maxLines = 1)
        }
        RsText(size, Rs.type.button.copy(fontSize = 15.sp), if (on) c.accentText else c.textDim)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Seite „Downloads“

@Composable
fun DownloadsRoute(graph: AppGraph, open: (Route) -> Unit, back: () -> Unit) {
    LaunchedEffect(Unit) { graph.offline.pullServer() }
    val all by graph.offline.all.collectAsStateWithLifecycle()
    val session by graph.sessions.session.collectAsStateWithLifecycle()
    val mine = remember(all, session) { graph.offline.mine(all) }
    var wifi by remember { mutableStateOf(graph.offline.wifiOnly) }
    LaunchedEffect(Unit) { graph.offline.watch(); graph.offline.sync() }
    DownloadsContent(
        mine, graph.offline.usedBytes(mine), graph.offline.freeBytes(), wifi,
        onWifi = { wifi = !wifi; graph.offline.wifiOnly = wifi },
        onPlay = { e -> open(Route.Player(e.id)) },
        onDelete = graph.offline::delete,
        onRetry = graph.offline::retry,
        back = back,
        onSettings = { open(Route.OfflineSettings) },
    )
}

/**
 * Downloads (zustandslos): oben Platz und „nur im WLAN“, dann was gerade lädt (mit Grund, wenn es steht), dann Filme und je
 * Serie eine Karte mit ihren Folgen. Antippen spielt ab.
 */
@Composable
fun DownloadsContent(
    list: List<OfflineEntry>, used: Long, free: Long, wifiOnly: Boolean,
    onWifi: () -> Unit, onPlay: (OfflineEntry) -> Unit, onDelete: (OfflineEntry) -> Unit, onRetry: (OfflineEntry) -> Unit, back: () -> Unit,
    onSettings: () -> Unit = {},
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val busy = list.filter { !it.done }.sortedBy { it.added }
    val films = list.filter { it.done && it.kind == "film" }.sortedByDescending { it.added }
    val shows = list.filter { it.done && it.kind == "folge" }.groupBy { it.series.orEmpty() }.toSortedMap()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 32.dp, start = at.romeserver.nativ.design.readSide(), end = at.romeserver.nativ.design.readSide())) {
        item(key = "kopf") {
            at.romeserver.nativ.feature.requests.PageHead("Downloads", "Auf diesem ${at.romeserver.nativ.platform.AppInfo.device} · auch ohne Netz", back, Modifier.padding(start = 15.dp, end = 15.dp, bottom = 16.dp)) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(c.surface).rsPressable(onSettings), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Tune, "Download-Einstellungen", tint = c.text, modifier = Modifier.size(21.dp))
                }
            }
        }
        item(key = "platz") { StorageCard(list.count { it.done }, used, free, wifiOnly, onWifi) }
        if (list.isEmpty()) item(key = "leer") {
            Column(Modifier.fillMaxWidth().padding(top = 56.dp, start = 40.dp, end = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(84.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Download, null, tint = c.accentText, modifier = Modifier.size(38.dp))
                }
                RsText("Noch nichts heruntergeladen", Rs.type.button.copy(fontSize = 18.sp), c.text, Modifier.padding(top = 16.dp))
                RsText(
                    "Auf der Seite eines Films oder einer Folge auf den Pfeil tippen.",
                    Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 6.dp), maxLines = 3, align = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        if (busy.isNotEmpty()) {
            item(key = "h:b") { Label(if (busy.any { it.state == "laedt" }) "Wird geladen" else "Nicht fertig") }
            item(key = "b") { Group { busy.forEachIndexed { i, e -> if (i > 0) Line(); BusyRow(e, onDelete, onRetry) } } }
        }
        if (films.isNotEmpty()) {
            item(key = "h:f") { Label("Filme") }
            item(key = "f") { Group { films.forEachIndexed { i, e -> if (i > 0) Line(); DoneRow(e, e.title, e.year?.toString(), true, onPlay, onDelete) } } }
        }
        shows.forEach { (name, eps) ->
            item(key = "h:s:$name") {
                val size = eps.sumOf { it.total }
                Label(name.ifBlank { "Serien" }, "${eps.size} ${if (eps.size == 1) "Folge" else "Folgen"} · ${bytesDe(size)}")
            }
            item(key = "s:$name") {
                Group {
                    eps.sortedWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 })).forEachIndexed { i, e ->
                        if (i > 0) Line()
                        DoneRow(e, e.title, if (e.season != null && e.episode != null) "S${e.season}:E${e.episode}" else null, i == 0, onPlay, onDelete)
                    }
                }
            }
        }
    }
}

/** Platz: groß, was belegt ist; Balken belegt/frei; darunter „Nur im WLAN“ */
@Composable
private fun StorageCard(count: Int, used: Long, free: Long, wifiOnly: Boolean, onWifi: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.padding(horizontal = 15.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface)) {
        Row(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(c.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.DownloadDone, null, tint = c.accentText, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                RsText(if (used > 0) bytesDe(used) else "0 MB", Rs.type.sectionTitle.copy(fontSize = 22.sp, lineHeight = 26.sp), c.text)
                RsText(
                    (if (count == 1) "1 Titel" else "$count Titel") + " auf dem ${at.romeserver.nativ.platform.AppInfo.device} · ${bytesDe(free)} frei",
                    Rs.type.cardSub.copy(fontSize = 13.5.sp), c.textDim, maxLines = 1,
                )
            }
        }
        val share = if (used + free > 0) used.toFloat() / (used + free) else 0f
        Box(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.button)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0.012f, 1f)).background(c.accentFill))
        }
        // am Rechner gibt es kein mobiles Datenvolumen – dort kein Schalter, nur ein ruhiger Abschluss
        if (at.romeserver.nativ.platform.AppInfo.desktop) { Spacer(Modifier.height(14.dp)); return@Column }
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(1.dp).background(c.border))
        Row(Modifier.fillMaxWidth().rsPressable(onWifi).padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RsText("Nur im WLAN laden", Rs.type.body.copy(fontSize = 16.sp), c.text)
                RsText("Schont das mobile Datenvolumen", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
            }
            MiniSwitch(wifiOnly)
        }
    }
}

@Composable
private fun Label(t: String, sub: String? = null) = Row(Modifier.padding(start = 17.dp, end = 15.dp, top = 26.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
    RsText(t, Rs.type.sectionTitle.copy(fontSize = 19.sp), Rs.colors.text, Modifier.weight(1f, fill = false), maxLines = 1)
    sub?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp), Rs.colors.textDim, Modifier.padding(start = 10.dp, bottom = 2.dp), maxLines = 1) }
}

@Composable
private fun Group(content: @Composable () -> Unit) =
    Column(Modifier.padding(horizontal = 15.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Rs.colors.surface).animateContentSize(tween(220))) { content() }

@Composable
private fun Line() = Box(Modifier.padding(start = 92.dp).fillMaxWidth().height(1.dp).background(Rs.colors.border))

@Composable
private fun Poster(e: OfflineEntry, show: Boolean) {
    val c = Rs.colors
    Box(Modifier.width(62.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(if (show) c.surface2 else Color.Transparent), contentAlignment = Alignment.Center) {
        val img = e.poster?.takeIf { show && File(it).exists() }
        if (img != null) at.romeserver.nativ.design.RsImage("file://$img", Modifier.fillMaxSize())
        else if (show) Icon(Icons.Rounded.Movie, null, tint = c.textDim.copy(alpha = 0.5f), modifier = Modifier.size(24.dp))
    }
}

/** fertig: Bild (bei Folgen nur an der ersten), Titel, Stufe und Größe, gesehen bis …; rechts Abspielen */
@Composable
private fun DoneRow(e: OfflineEntry, title: String, tag: String?, poster: Boolean, onPlay: (OfflineEntry) -> Unit, onDelete: (OfflineEntry) -> Unit) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().rsPressable { onPlay(e) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Poster(e, poster || e.kind == "film")
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            tag?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold), c.accentText) }
            RsText(title, Rs.type.body.copy(fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp), c.text, maxLines = 2)
            RsText(listOfNotNull(e.shown, bytesDe(e.total), if (e.played) "gesehen" else null).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, maxLines = 1)
            if (e.posMs > 0 && e.runMs > 0 && !e.played) {
                Box(Modifier.padding(top = 7.dp).fillMaxWidth(0.7f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(c.button)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((e.posMs.toFloat() / e.runMs).coerceIn(0.02f, 1f)).background(c.accent))
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(36.dp).clip(CircleShape).rsPressable { onDelete(e) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Delete, "Löschen", tint = c.textDim.copy(alpha = 0.7f), modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(4.dp))
        Box(Modifier.size(42.dp).clip(CircleShape).background(c.accentFill), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, "Abspielen", tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

/** lädt oder gescheitert: Fortschritt mit Zahlen bzw. Grund; rechts Abbrechen/Erneut */
@Composable
private fun BusyRow(e: OfflineEntry, onDelete: (OfflineEntry) -> Unit, onRetry: (OfflineEntry) -> Unit) {
    val c = Rs.colors
    val failed = e.state == "fehler"
    Row(Modifier.fillMaxWidth().rsPressable { if (failed) onRetry(e) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Poster(e, true)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            val head = if (e.kind == "folge" && e.season != null && e.episode != null) "${e.series.orEmpty()} · S${e.season}:E${e.episode}" else null
            head?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold), c.accentText, maxLines = 1) }
            RsText(e.title, Rs.type.body.copy(fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp), c.text, maxLines = 2)
            if (failed) RsText(e.note ?: "Fehlgeschlagen · Tippen zum Wiederholen", Rs.type.cardSub.copy(fontSize = 13.sp), c.danger, maxLines = 1)
            else {
                val amount = when {
                    e.total > 0 -> "${(e.progress * 100).toInt()} % · ${bytesDe(e.bytes)} von ${bytesDe(e.total)}"
                    e.bytes > 0 -> "${bytesDe(e.bytes)} von ≈ ${bytesDe(e.estimate)}"
                    else -> "startet …"
                }
                RsText(e.note ?: amount, Rs.type.cardSub.copy(fontSize = 13.sp), if (e.note != null) c.textDim else c.accentText, maxLines = 1)
                val p by animateFloatAsState(e.progress, tween(400), label = "p")
                Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(c.button)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).clip(RoundedCornerShape(3.dp)).background(c.accentFill))
                }
                RsText(e.shown, Rs.type.cardSub.copy(fontSize = 12.5.sp), c.textDim, Modifier.padding(top = 4.dp), maxLines = 1)
                e.speed?.let { RsText("Server: $it", Rs.type.cardSub.copy(fontSize = 12.5.sp), if (it.contains("ohne Hardware")) c.danger else c.textDim, maxLines = 1) }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (failed) Box(Modifier.size(40.dp).clip(CircleShape).background(c.button).rsPressable { onRetry(e) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Refresh, "Erneut", tint = c.text, modifier = Modifier.size(21.dp))
        }
        Box(Modifier.size(40.dp).clip(CircleShape).rsPressable { onDelete(e) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Delete, if (failed) "Löschen" else "Abbrechen", tint = c.textDim, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun MiniSwitch(on: Boolean) {
    val c = Rs.colors
    val x by androidx.compose.animation.core.animateDpAsState(if (on) 23.dp else 2.dp, tween(180), label = "x")
    val bg by androidx.compose.animation.animateColorAsState(if (on) c.accentFill else c.button, tween(180), label = "t")
    Box(Modifier.width(52.dp).height(31.dp).clip(RoundedCornerShape(15.5.dp)).background(bg)) {
        Box(Modifier.padding(start = x, top = 2.dp).size(27.dp).clip(CircleShape).background(Color.White))
    }
}
