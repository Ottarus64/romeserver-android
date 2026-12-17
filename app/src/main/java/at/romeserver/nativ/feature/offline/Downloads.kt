package at.romeserver.nativ.feature.offline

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
import androidx.compose.ui.platform.LocalConfiguration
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
            if (done) "Auf dem Gerät" else "Herunterladen", tint = if (done) c.accentText else c.text, modifier = Modifier.size(size * 0.48f),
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
 * Blatt „Herunterladen“ (zustandslos bis auf die Auswahl): Original, die an die Quelle angepassten Stufen und eine eigene
 * Einstellung (Codec, Auflösung, Bild-Datenrate, Ton) – jeweils mit Größe. Erst „Herunterladen“ startet. Liegt der Titel
 * schon auf dem Gerät: was und wie groß, und Löschen. offer = null → lädt noch.
 */
@Composable
fun DownloadSheet(
    offer: OfflineOffer?, current: OfflineEntry?, free: Long, wifiOnly: Boolean, custom: OfflineSpec,
    onStart: (OfflineSpec, String) -> Unit, onDelete: () -> Unit, onAll: () -> Unit,
    startPick: String = "mittel",
) {
    val c = Rs.colors
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val presets = remember(offer) { offer?.let(::offlinePresets).orEmpty() }
    var pick by remember(offer) { mutableStateOf(if (startPick == "eigen" || startPick == "original" || presets.any { it.key == startPick }) startPick else presets.lastOrNull()?.key ?: "eigen") }
    var own by remember(offer) {
        // eigene Einstellung nie über dem Original
        val cap = offer?.srcVideoBps?.takeIf { it > 0 }?.let { (it * 0.9).toInt() } ?: Int.MAX_VALUE
        mutableStateOf(custom.copy(videoBps = minOf(custom.videoBps, cap).coerceAtLeast(1_000_000)))
    }
    val runMs = offer?.runMs ?: 0L
    val chosen: Pair<OfflineSpec, String>? = when (pick) {
        "original" -> OfflineSpec.ORIGINAL to "Original"
        "eigen" -> own to own.label()
        else -> presets.firstOrNull { it.key == pick }?.let { it.spec to "${it.name} · ${it.spec.label()}" }
    }
    val est = chosen?.first?.let { if (it.original) offer?.originalBytes ?: 0 else it.estimate(runMs) } ?: 0
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp - top - 30.dp)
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
                        RsText("Auf dem Gerät", Rs.type.button.copy(fontSize = 16.sp), c.text)
                        RsText("${current.shown} · ${bytesDe(current.total)}", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, maxLines = 1)
                    }
                    Box(Modifier.size(42.dp).clip(CircleShape).rsPressable(onDelete), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Delete, "Vom Gerät löschen", tint = c.textDim, modifier = Modifier.size(22.dp))
                    }
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).animateContentSize(tween(220))) {
                Option("Original", offer?.let(::originalLabel)?.ifBlank { null } ?: "Die Datei, wie sie auf dem Server liegt",
                    offer?.originalBytes?.takeIf { it > 0 }?.let(::bytesDe) ?: " ", pick == "original") { pick = "original" }
                presets.forEach { p ->
                    Option(p.name, p.spec.label(), "≈ " + bytesDe(p.spec.estimate(runMs)), pick == p.key) { pick = p.key }
                }
                Option("Eigene Einstellung", own.label(), if (offer != null) "≈ " + bytesDe(own.estimate(runMs)) else " ", pick == "eigen") { pick = "eigen" }
                if (pick == "eigen" && offer != null) OwnControls(offer, own) { own = it }
            }
            RsText(
                "Frei auf dem Gerät: ${bytesDe(free)}" + if (wifiOnly) " · lädt nur im WLAN" else "",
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

/** Eigene Einstellung: Codec, Auflösung (nie über dem Original), Bild-Datenrate (Regler, nie über dem Original), Ton */
@Composable
private fun OwnControls(o: OfflineOffer, sp: OfflineSpec, onChange: (OfflineSpec) -> Unit) {
    val c = Rs.colors
    val maxMbit = (if (o.srcVideoBps > 0) (o.srcVideoBps * 0.9 / 1e6).toFloat() else 20f).coerceIn(1.5f, 25f)
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 4.dp)) {
        Small("Codec")
        Chips(listOf("h264" to "H.264 · läuft überall", "hevc" to "HEVC · kleiner"), sp.codec) { onChange(sp.copy(codec = it)) }
        if (sp.codec == "hevc") RsText("Braucht am Server „HEVC-Kodierung erlauben“ (Dashboard → Wiedergabe).", Rs.type.cardSub.copy(fontSize = 12.5.sp), c.textDim, Modifier.padding(top = 4.dp), maxLines = 2)
        Small("Auflösung")
        val res = listOf(0 to "Wie Original", 1920 to "1080p", 1280 to "720p").filter { (w, _) -> w == 0 || o.srcWidth == 0 || w < o.srcWidth }
        Chips(res.map { it.first.toString() to it.second }, sp.maxW.toString()) { onChange(sp.copy(maxW = it.toInt())) }
        Row(verticalAlignment = Alignment.Bottom) {
            Small("Bild-Datenrate", Modifier.weight(1f))
            RsText(OfflineSpec.mbit(sp.videoBps), Rs.type.button.copy(fontSize = 15.sp), c.accentText, Modifier.padding(bottom = 6.dp))
        }
        androidx.compose.material.Slider(
            value = (sp.videoBps / 1e6f).coerceIn(1f, maxMbit),
            onValueChange = { v -> onChange(sp.copy(videoBps = ((v * 2).roundToInt() * 500_000).coerceAtLeast(1_000_000))) },
            valueRange = 1f..maxMbit,
            colors = androidx.compose.material.SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accentFill, inactiveTrackColor = c.button),
        )
        Small("Ton")
        Chips(listOf("2" to "Stereo · 192 kbit/s", "6" to "5.1 · 384 kbit/s"), sp.channels.toString()) {
            onChange(if (it == "6") sp.copy(channels = 6, audioBps = 384_000) else sp.copy(channels = 2, audioBps = 192_000))
        }
    }
}

@Composable
private fun Small(t: String, modifier: Modifier = Modifier) =
    RsText(t, Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), Rs.colors.textDim, modifier.padding(top = 12.dp, bottom = 6.dp))

@Composable
private fun Chips(opts: List<Pair<String, String>>, cur: String, onPick: (String) -> Unit) {
    val c = Rs.colors
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opts.forEach { (k, l) ->
            val on = k == cur
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) c.accentFill else c.button).rsPressable { onPick(k) }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { RsText(l, Rs.type.cardTitle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), if (on) Color.White else c.text, maxLines = 1) }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Seite „Downloads“

@Composable
fun DownloadsRoute(graph: AppGraph, open: (Route) -> Unit, back: () -> Unit) {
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
    )
}

/** Downloads (zustandslos): Platz, „nur im WLAN“, Filme und Serien (Folgen darunter); antippen spielt ab */
@Composable
fun DownloadsContent(
    list: List<OfflineEntry>, used: Long, free: Long, wifiOnly: Boolean,
    onWifi: () -> Unit, onPlay: (OfflineEntry) -> Unit, onDelete: (OfflineEntry) -> Unit, onRetry: (OfflineEntry) -> Unit, back: () -> Unit,
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val films = list.filter { it.kind == "film" }.sortedByDescending { it.added }
    val shows = list.filter { it.kind == "folge" }.groupBy { it.series.orEmpty() }.toSortedMap()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 32.dp)) {
        item(key = "kopf") {
            at.romeserver.nativ.feature.requests.PageHead("Downloads", "Auf diesem Gerät · auch ohne Netz", back, Modifier.padding(start = 15.dp, end = 15.dp, bottom = 16.dp))
        }
        item(key = "platz") {
            Column(Modifier.padding(horizontal = 15.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).padding(16.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    RsText(bytesDe(used), Rs.type.sectionTitle.copy(fontSize = 22.sp), c.text)
                    RsText("  belegt · ${bytesDe(free)} frei", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, Modifier.padding(bottom = 2.dp))
                }
                val share = if (used + free > 0) used.toFloat() / (used + free) else 0f
                Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.button)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0.01f, 1f)).background(c.accentFill))
                }
                Row(Modifier.padding(top = 12.dp).fillMaxWidth().rsPressable(onWifi), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        RsText("Nur im WLAN laden", Rs.type.body.copy(fontSize = 16.sp), c.text)
                        RsText("Schont das mobile Datenvolumen", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
                    }
                    MiniSwitch(wifiOnly)
                }
            }
        }
        if (list.isEmpty()) item(key = "leer") {
            Column(Modifier.fillMaxWidth().padding(top = 60.dp, start = 40.dp, end = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Download, null, tint = c.textDim, modifier = Modifier.size(44.dp))
                RsText("Noch nichts heruntergeladen", Rs.type.button.copy(fontSize = 17.sp), c.text, Modifier.padding(top = 14.dp))
                RsText(
                    "Auf der Seite eines Films oder einer Folge auf den Pfeil tippen – auch in kleinerer Qualität, das spart Platz.",
                    Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 6.dp), maxLines = 3, align = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        if (films.isNotEmpty()) {
            item(key = "h:f") { Label("Filme") }
            items(films, key = { "f:" + it.id }) { e -> EntryRow(e, onPlay, onDelete, onRetry) }
        }
        shows.forEach { (name, eps) ->
            item(key = "h:s:$name") { Label(name.ifBlank { "Serien" }) }
            items(eps.sortedWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 })), key = { "e:" + it.id }) { e -> EntryRow(e, onPlay, onDelete, onRetry) }
        }
    }
}

@Composable
private fun Label(t: String) =
    RsText(t, Rs.type.sectionTitle.copy(fontSize = 19.sp), Rs.colors.text, Modifier.padding(start = 15.dp, end = 15.dp, top = 24.dp, bottom = 6.dp), maxLines = 1)

@Composable
private fun EntryRow(e: OfflineEntry, onPlay: (OfflineEntry) -> Unit, onDelete: (OfflineEntry) -> Unit, onRetry: (OfflineEntry) -> Unit) {
    val c = Rs.colors
    Row(
        Modifier.fillMaxWidth().animateContentSize(tween(200)).rsPressable { if (e.done) onPlay(e) else if (e.state == "fehler") onRetry(e) }.padding(horizontal = 15.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(62.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(c.surface2), contentAlignment = Alignment.Center) {
            val img = e.poster?.takeIf { File(it).exists() }
            if (img != null) at.romeserver.nativ.design.RsImage("file://$img", Modifier.fillMaxSize())
            else Icon(Icons.Rounded.Movie, null, tint = c.textDim.copy(alpha = 0.5f), modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            val head = if (e.kind == "folge" && e.season != null && e.episode != null) "S${e.season}:E${e.episode} · ${e.title}" else e.title
            RsText(head, Rs.type.body.copy(fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold), c.text, maxLines = 2)
            val q = e.shown
            when (e.state) {
                "fertig" -> RsText(listOfNotNull(q, bytesDe(e.total), if (e.played) "gesehen" else null).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
                "fehler" -> RsText("Fehlgeschlagen · antippen für neuen Versuch", Rs.type.cardSub.copy(fontSize = 14.sp), c.danger, maxLines = 1)
                else -> {
                    RsText("$q · lädt … ${if (e.total > 0) "${(e.progress * 100).toInt()} %" else bytesDe(e.bytes)}", Rs.type.cardSub.copy(fontSize = 14.sp), c.accentText)
                    val p by animateFloatAsState(e.progress, tween(400), label = "p")
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(c.button)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(c.accentFill))
                    }
                }
            }
            // gesehen bis …
            if (e.done && e.posMs > 0 && e.runMs > 0 && !e.played) {
                Box(Modifier.padding(top = 6.dp).fillMaxWidth(0.6f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(c.button)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((e.posMs.toFloat() / e.runMs).coerceIn(0.02f, 1f)).background(c.accent))
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        if (e.done) Box(Modifier.size(40.dp).clip(CircleShape).background(c.button), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, "Abspielen", tint = c.text, modifier = Modifier.size(22.dp))
        } else if (e.state == "fehler") Box(Modifier.size(40.dp).clip(CircleShape).rsPressable { onRetry(e) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Refresh, "Erneut", tint = c.textDim, modifier = Modifier.size(22.dp))
        }
        Box(Modifier.size(40.dp).clip(CircleShape).rsPressable { onDelete(e) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Delete, if (e.done) "Löschen" else "Abbrechen", tint = c.textDim, modifier = Modifier.size(21.dp))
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
