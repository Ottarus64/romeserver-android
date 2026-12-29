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
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.ui.graphics.graphicsLayer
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
                Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(at.romeserver.nativ.design.gripTint(0.26f)))
            }
            RsText("Herunterladen", Rs.type.groupTitle, c.text, Modifier.padding(horizontal = 22.dp))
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
    return at.romeserver.nativ.data.dauer(m)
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
            RsText(name, Rs.type.body.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), c.text)
            RsText(sub, Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, maxLines = 1)
        }
        RsText(size, Rs.type.button.copy(fontSize = 15.sp), if (on) c.accentText else c.textDim)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Seite „Downloads“

@Composable
fun DownloadsRoute(graph: AppGraph, open: (Route) -> Unit, back: (() -> Unit)?) {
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

/** Restzeit aus der Angabe des Servers („12× Echtzeit · noch 4 min · QSV“) */
internal fun restOf(speed: String?): String? = speed?.split(" · ")?.firstOrNull { it.startsWith("noch ") }

/** ein Satz zum Stand: „38 % · noch 4 min“ – alles Technische steht im Menü der Zeile */
internal fun busyText(e: OfflineEntry): String = when {
    e.state == "fehler" -> e.note ?: "Fehlgeschlagen"
    e.note != null -> e.note
    e.progress > 0f -> listOfNotNull("${(e.progress * 100).toInt()} %", restOf(e.speed)).joinToString(" · ")
    else -> "Startet …"
}

/** die Einzelheiten für das Menü: Format, wie viel schon da ist, wie schnell der Server rechnet */
internal fun downloadInfo(e: OfflineEntry): String = listOfNotNull(
    episodeOf(e),
    if (e.done) "${e.shown} · ${bytesDe(e.total)}" else e.shown,
    if (e.done || e.bytes <= 0) null else if (e.total > 0) "${bytesDe(e.bytes)} von ${bytesDe(e.total)}" else "${bytesDe(e.bytes)} von ≈ ${bytesDe(e.estimate)}",
    if (e.done) null else e.speed?.let { "Server: $it" },
    if (e.state == "fehler") e.note else null,
).joinToString("\n")

private fun episodeOf(e: OfflineEntry): String? = if (e.kind == "folge") listOfNotNull(e.series?.ifBlank { null }, codeOf(e)).joinToString(" · ").ifBlank { null } else null
private fun codeOf(e: OfflineEntry): String? = if (e.season != null && e.episode != null) "S${e.season}:E${e.episode}" else null

/**
 * Downloads (zustandslos): was gerade lädt, dann was da ist – Filme einzeln, Serien als eine Zeile, die ihre Folgen
 * aufklappt. Jede Zeile sagt nur das Nötige; Antippen zeigt Einzelheiten und Löschen, der runde Knopf spielt ab.
 */
@Composable
fun DownloadsContent(
    list: List<OfflineEntry>, used: Long, free: Long, wifiOnly: Boolean,
    onWifi: () -> Unit, onPlay: (OfflineEntry) -> Unit, onDelete: (OfflineEntry) -> Unit, onRetry: (OfflineEntry) -> Unit, back: (() -> Unit)?,
    onSettings: () -> Unit = {}, startOpen: Set<String> = emptySet(),
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val menu = at.romeserver.nativ.design.LocalCardMenu.current
    val device = at.romeserver.nativ.platform.AppInfo.device
    val cols = at.romeserver.nativ.design.readCols()
    val busy = list.filter { !it.done }.sortedBy { it.added }
    val here = list.filter { it.done }
    // ein Film oder eine Serie = ein Eintrag; das zuletzt Geladene zuerst
    val titles = here.groupBy { if (it.kind == "folge") "s:${it.series.orEmpty()}" else "f:${it.id}" }.entries.sortedByDescending { (_, l) -> l.maxOf { it.added } }
    var open by remember { mutableStateOf(startOpen) }
    fun more(e: OfflineEntry) = menu(
        at.romeserver.nativ.design.CardMenu(e.title, downloadInfo(e), e.poster?.let { "file://$it" }, buildList {
            if (e.done) add(at.romeserver.nativ.design.MenuAction("Abspielen", Icons.Rounded.PlayArrow) { onPlay(e) })
            if (e.state == "fehler") add(at.romeserver.nativ.design.MenuAction("Nochmal versuchen", Icons.Rounded.Refresh) { onRetry(e) })
            add(at.romeserver.nativ.design.MenuAction(if (e.done) "Vom $device löschen" else "Abbrechen", Icons.Rounded.Delete, danger = true) { onDelete(e) })
        }),
    )
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 32.dp, start = 15.dp + at.romeserver.nativ.design.readSide(), end = 15.dp + at.romeserver.nativ.design.readEnd())) {
        item(key = "kopf") {
            val caption = if (here.isEmpty()) "${bytesDe(free)} frei" else (if (here.size == 1) "1 Titel" else "${here.size} Titel") + " · ${bytesDe(used)}, noch ${bytesDe(free)} frei"
            val tune: @Composable () -> Unit = {
                Box(Modifier.size(42.dp).clip(CircleShape).background(c.surface).rsPressable(onSettings), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Tune, "Download-Einstellungen", tint = c.text, modifier = Modifier.size(21.dp))
                }
            }
            // in den Einstellungen am Rechner steht der Titel schon darüber
            if (back == null && at.romeserver.nativ.design.LocalPane.current != null) Row(verticalAlignment = Alignment.CenterVertically) {
                RsText(caption, Rs.type.body, c.textDim, Modifier.weight(1f)); tune()
            } else at.romeserver.nativ.feature.requests.PageHead("Downloads", caption, back) { tune() }
        }
        if (list.isEmpty()) item(key = "leer") {
            Column(Modifier.fillMaxWidth().padding(top = 56.dp, start = 25.dp, end = 25.dp, bottom = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
            item(key = "h:b") { Label(if (busy.any { it.state == "laedt" }) "Lädt gerade" else "Nicht fertig") }
            item(key = "b") {
                Stacks(busy, cols, { it.id }) { e ->
                    val failed = e.state == "fehler"
                    Row(Modifier.fillMaxWidth().rsPressable { more(e) }.rowPad(cols), verticalAlignment = Alignment.CenterVertically) {
                        Poster(e)
                        Texts(e.title, listOfNotNull(episodeOf(e), busyText(e)).joinToString(" · "), if (failed) c.danger else c.textDim)
                        if (failed) at.romeserver.nativ.design.RowButton(Icons.Rounded.Refresh, "Nochmal versuchen") { onRetry(e) } else Ring(e.progress)
                    }
                }
            }
        }
        if (titles.isNotEmpty()) {
            item(key = "h:d") { Label("Auf dem $device") }
            item(key = "d") {
                Stacks(titles, cols, { it.key }) { (key, eps) ->
                    val first = eps.minWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 }))
                    if (eps.size == 1) Row(Modifier.fillMaxWidth().rsPressable { more(first) }.rowPad(cols), verticalAlignment = Alignment.CenterVertically) {
                        Poster(first)
                        val show = first.kind == "folge" && !first.series.isNullOrBlank()
                        Texts(if (show) first.series!! else first.title, listOfNotNull(if (first.kind == "film") "Film" else codeOf(first), if (show) first.title else null, bytesDe(first.total), if (first.played) "gesehen" else null).joinToString(" · "))
                        at.romeserver.nativ.design.RowButton(Icons.Rounded.PlayArrow, "Abspielen", c.accentText) { onPlay(first) }
                    } else Column(Modifier.animateContentSize(tween(240, easing = at.romeserver.nativ.design.RsMotion.standard))) {
                        val on = key in open
                        val rot by animateFloatAsState(if (on) 180f else 0f, tween(220), label = "pfeil")
                        Row(Modifier.fillMaxWidth().rsPressable { open = if (on) open - key else open + key }.rowPad(cols), verticalAlignment = Alignment.CenterVertically) {
                            Poster(first)
                            Texts(first.series.orEmpty().ifBlank { "Serie" }, "${eps.size} Folgen · ${bytesDe(eps.sumOf { it.total })}")
                            Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.ExpandMore, if (on) "Folgen zuklappen" else "Folgen zeigen", tint = c.textDim, modifier = Modifier.size(26.dp).graphicsLayer { rotationZ = rot })
                            }
                        }
                        if (on) Column(Modifier.padding(bottom = 6.dp)) {
                            eps.sortedWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 })).forEach { e ->
                                Row(Modifier.fillMaxWidth().rsPressable { more(e) }.padding(start = if (cols > 1) 80.dp else 66.dp, end = if (cols > 1) 14.dp else 0.dp).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).padding(end = 14.dp)) {
                                        RsText(e.title, Rs.type.body.copy(fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text, maxLines = 1)
                                        RsText(listOfNotNull(codeOf(e), bytesDe(e.total), if (e.played) "gesehen" else null).joinToString(" · "), Rs.type.body.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, maxLines = 1)
                                        Seen(e, Modifier.padding(top = 6.dp).fillMaxWidth(0.6f).clip(RoundedCornerShape(2.dp)))
                                    }
                                    at.romeserver.nativ.design.RowButton(Icons.Rounded.PlayArrow, "Abspielen", c.accentText) { onPlay(e) }
                                }
                            }
                        }
                    }
                }
            }
        }
        // am Rechner gibt es kein mobiles Datenvolumen – dort kein Schalter
        if (!at.romeserver.nativ.platform.AppInfo.desktop) item(key = "wlan") {
            Row(Modifier.padding(top = 26.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).rsPressable(onWifi).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Wifi, null, tint = c.textDim, modifier = Modifier.size(23.dp))
                RsText("Nur im WLAN laden", Rs.type.body.copy(fontSize = 16.sp), c.text, Modifier.weight(1f).padding(horizontal = 14.dp))
                at.romeserver.nativ.design.RsSwitch(wifiOnly)
            }
        }
    }
    at.romeserver.nativ.design.StatusFade()
}

@Composable
private fun Label(t: String) = RsText(t, Rs.type.groupTitle, Rs.colors.text, Modifier.padding(top = 26.dp, bottom = 8.dp))

/** am Handy Zeilen untereinander; am Rechner Karten in zwei Stapeln – klappt eine auf, bleibt die andere Seite stehen */
@Composable
private fun <T> Stacks(l: List<T>, cols: Int, key: (T) -> Any, row: @Composable (T) -> Unit) {
    if (!Rs.layout.wide) { Column { l.forEach { x -> androidx.compose.runtime.key(key(x)) { row(x) } } }; return }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (k in 0 until cols) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            l.filterIndexed { i, _ -> i % cols == k }.forEach { x -> androidx.compose.runtime.key(key(x)) { Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Rs.colors.surface)) { row(x) } } }
        }
    }
}

@Composable
private fun Modifier.rowPad(cols: Int) = if (Rs.layout.wide) this.padding(horizontal = 14.dp, vertical = 12.dp) else this.padding(vertical = 7.dp)

@Composable
private fun androidx.compose.foundation.layout.RowScope.Texts(title: String, sub: String, tint: Color = Rs.colors.textDim) = Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
    RsText(title, Rs.type.body.copy(fontSize = 16.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold), Rs.colors.text, maxLines = 1)
    RsText(sub, Rs.type.body.copy(fontSize = 14.sp, lineHeight = 19.sp), tint, Modifier.padding(top = 1.dp), maxLines = 2)
}

/** angefangen: wie weit */
@Composable
private fun Seen(e: OfflineEntry, modifier: Modifier) {
    if (e.posMs <= 0 || e.runMs <= 0 || e.played || !e.done) return
    Box(modifier.height(3.dp).background(Color.White.copy(alpha = 0.14f))) { Box(Modifier.fillMaxHeight().fillMaxWidth((e.posMs.toFloat() / e.runMs).coerceIn(0.02f, 1f)).background(Rs.colors.accentFill)) }
}

@Composable
private fun Poster(e: OfflineEntry) {
    val c = Rs.colors
    Box(Modifier.width(52.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(9.dp)).background(c.surface2), contentAlignment = Alignment.Center) {
        val img = e.poster?.takeIf { File(it).exists() }
        if (img != null) at.romeserver.nativ.design.RsImage("file://$img", Modifier.fillMaxSize())
        else Icon(Icons.Rounded.Movie, null, tint = c.textDim.copy(alpha = 0.5f), modifier = Modifier.size(22.dp))
        if (e.kind == "film") Seen(e, Modifier.align(Alignment.BottomStart).fillMaxWidth())
    }
}

/** Fortschritt als Ring um den Pfeil – derselbe wie auf der Detailseite */
@Composable
private fun Ring(progress: Float) {
    val c = Rs.colors
    val p by animateFloatAsState(progress, tween(400), label = "ring")
    val track = c.text.copy(alpha = 0.13f); val col = c.accentFill
    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(38.dp)) {
            val w = 3.dp.toPx()
            drawArc(track, 0f, 360f, false, style = Stroke(w))
            if (p > 0f) drawArc(col, -90f, 360f * p, false, style = Stroke(w, cap = StrokeCap.Round))
        }
        Icon(Icons.Rounded.Download, "Lädt", tint = c.text, modifier = Modifier.size(19.dp))
    }
}
