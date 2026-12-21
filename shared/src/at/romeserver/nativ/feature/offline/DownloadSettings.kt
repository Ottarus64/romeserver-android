package at.romeserver.nativ.feature.offline

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.OfflineLadder
import at.romeserver.nativ.data.OfflineSpec
import at.romeserver.nativ.data.OfflineStep
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Woher die Stufen gerade kommen */
@Immutable
enum class LadderFrom { EIGEN, ADMIN, STANDARD }

@Composable
fun DownloadSettingsRoute(graph: AppGraph, back: () -> Unit) {
    val mine by graph.offline.ladderMine.collectAsStateWithLifecycle()
    val server by graph.offline.ladderServer.collectAsStateWithLifecycle()
    val me by graph.rs.me.collectAsStateWithLifecycle()
    var wifi by remember { mutableStateOf(graph.offline.wifiOnly) }
    var msg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // Transkodier-Einstellungen lesen: klappt nur für Admins, sonst bleibt der Check einfach weg
    var enc by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var encMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        graph.offline.pullServer()
        graph.sessions.session.value?.let { s -> enc = graph.repo.encodingConfig(s) }
    }
    DownloadSettingsContent(
        ladder = mine ?: server ?: OfflineLadder.DEFAULT,
        from = when { mine != null -> LadderFrom.EIGEN; server != null -> LadderFrom.ADMIN; else -> LadderFrom.STANDARD },
        hasServer = server != null,
        admin = me?.admin == true && (me?.v ?: 0) >= 9,
        wifiOnly = wifi,
        msg = msg,
        onChange = { graph.offline.setMine(it); msg = null },
        onReset = { graph.offline.setMine(null); msg = null },
        onWifi = { wifi = !wifi; graph.offline.wifiOnly = wifi },
        onPublish = { l -> scope.launch { msg = if (graph.offline.pushServer(l)) "Gilt jetzt für alle" else "Fehlgeschlagen. Ist der Vermittler aktuell?" } },
        onUnpublish = { scope.launch { msg = if (graph.offline.pushServer(null)) "Vorgabe für alle entfernt" else "Hat nicht geklappt" } },
        back = back,
        hints = enc?.let { at.romeserver.nativ.data.ServerCheck.hints(it) },
        hintMsg = encMsg,
        onFix = {
            val s = graph.sessions.session.value
            val o = enc
            if (s != null && o != null) scope.launch {
                val n = at.romeserver.nativ.data.ServerCheck.fix(o)
                encMsg = if (graph.repo.saveEncodingConfig(s, n)) { enc = graph.repo.encodingConfig(s) ?: n; "Gespeichert, gilt ab der nächsten Umwandlung" } else "Hat nicht geklappt"
            }
        },
    )
}

/**
 * Download-Einstellungen (zustandslos): drei Stufen mit Auflösung, Bild-Datenrate, Bild- und Ton-Codec, Ton-Datenrate und
 * Kanälen; Untertitel mitladen; nur im WLAN. Wer etwas ändert, hat eigene Stufen (zurück: „Vorgabe verwenden“). Admins
 * können ihre Stufen für alle festlegen (über den Vermittler).
 */
@Composable
fun DownloadSettingsContent(
    ladder: OfflineLadder, from: LadderFrom, hasServer: Boolean, admin: Boolean, wifiOnly: Boolean, msg: String?,
    onChange: (OfflineLadder) -> Unit, onReset: () -> Unit, onWifi: () -> Unit,
    onPublish: (OfflineLadder) -> Unit, onUnpublish: () -> Unit, back: () -> Unit,
    startOpen: Int = -1,
    hints: List<at.romeserver.nativ.data.ServerHint>? = null, hintMsg: String? = null, onFix: () -> Unit = {},
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var open by remember { mutableStateOf(startOpen) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 32.dp, start = at.romeserver.nativ.design.readSide(), end = at.romeserver.nativ.design.readSide())) {
        item(key = "kopf") {
            at.romeserver.nativ.feature.requests.PageHead("Download-Einstellungen", "Stufen, Codecs, Datenraten", back, Modifier.padding(start = 15.dp, end = 15.dp, bottom = 14.dp))
        }
        item(key = "quelle") {
            Card {
                RsText(
                    when (from) { LadderFrom.EIGEN -> "Deine eigenen Stufen"; LadderFrom.ADMIN -> "Vom Admin für alle vorgegeben"; LadderFrom.STANDARD -> "Standard der App" },
                    Rs.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), c.text,
                )
                RsText(
                    when (from) {
                        LadderFrom.EIGEN -> "Sie gelten nur für dich auf diesem ${at.romeserver.nativ.platform.AppInfo.device}."
                        LadderFrom.ADMIN -> "Ändern legt eigene Stufen für dich an."
                        LadderFrom.STANDARD -> "Hoch und Mittel in 1080p, Sparsam in 720p. Ändern legt eigene Stufen an."
                    },
                    Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 3,
                )
                if (from == LadderFrom.EIGEN) RsButton(if (hasServer) "Vorgabe des Admins verwenden" else "Standard wiederherstellen", Modifier.padding(top = 12.dp).fillMaxWidth(), primary = false, onClick = onReset)
            }
        }
        ladder.steps.take(3).forEachIndexed { i, st ->
            item(key = "s$i") {
                StepCard(st, open == i, { open = if (open == i) -1 else i }) { n ->
                    onChange(ladder.copy(steps = ladder.steps.mapIndexed { j, x -> if (j == i) n else x }))
                }
            }
        }
        item(key = "allg") {
            Card(Modifier.padding(top = 14.dp)) {
                Toggle("Untertitel mitladen", "Text-Untertitel als eigene Dateien (klein)", ladder.subs) { onChange(ladder.copy(subs = !ladder.subs)) }
                if (!at.romeserver.nativ.platform.AppInfo.desktop) {
                    Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(1.dp).background(c.border))
                    Toggle("Nur im WLAN laden", "Schont das mobile Datenvolumen", wifiOnly, onWifi)
                }
            }
        }
        if (admin) item(key = "admin") {
            Card(Modifier.padding(top = 14.dp)) {
                RsText("Für alle festlegen", Rs.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), c.text)
                RsText(
                    "Als Admin kannst du diese Stufen allen vorgeben. Wer keine eigenen eingestellt hat, bekommt sie automatisch.",
                    Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 3,
                )
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RsButton("Für alle übernehmen", Modifier.weight(1f)) { onPublish(ladder) }
                    if (hasServer) RsButton("Vorgabe entfernen", Modifier.weight(1f), primary = false, onClick = onUnpublish)
                }
                msg?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), c.accentText, Modifier.padding(top = 10.dp)) }
            }
        }
        if (hints != null) item(key = "check") { ServerCheckCard(hints, hintMsg, onFix) }
        item(key = "hinweis") {
            RsText(
                "„Automatisch“ nimmt HEVC, wenn der Server es kodieren darf (Dashboard → Wiedergabe → „HEVC-Kodierung erlauben“), sonst H.264. " +
                    "Datenraten sind Obergrenzen, nie mehr als das Original.",
                Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.5.sp), c.textDim, Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp), maxLines = 4,
            )
        }
    }
}

/** Server-Check (nur Admins): was das Umwandeln langsam macht, mit einem Knopf zum Beheben */
@Composable
private fun ServerCheckCard(hints: List<at.romeserver.nativ.data.ServerHint>, msg: String?, onFix: () -> Unit) {
    val c = Rs.colors
    val bad = hints.count { !it.ok }
    Card(Modifier.padding(top = 14.dp).animateContentSize(tween(220))) {
        RsText("Server-Check", Rs.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), c.text)
        RsText(
            if (bad == 0) "Alles bereit: Umwandeln läuft über die Grafikeinheit." else "$bad ${if (bad == 1) "Punkt macht" else "Punkte machen"} das Umwandeln langsamer oder lastet den Prozessor aus.",
            Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 2.dp, bottom = 4.dp), maxLines = 2,
        )
        hints.forEach { h ->
            Row(Modifier.padding(top = 10.dp)) {
                Box(Modifier.padding(top = 5.dp).size(9.dp).clip(CircleShape).background(if (h.ok) Color(0xFF34C759) else Color(0xFFFF9F0A)))
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    RsText(h.title, Rs.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), c.text, maxLines = 1)
                    if (!h.ok) RsText(h.text, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, maxLines = 3)
                }
            }
        }
        if (hints.any { !it.ok && it.fixable }) RsButton("Empfehlungen übernehmen", Modifier.padding(top = 14.dp).fillMaxWidth(), onClick = onFix)
        msg?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), c.accentText, Modifier.padding(top = 10.dp)) }
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Column(modifier.padding(horizontal = 15.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Rs.colors.surface).padding(16.dp)) { content() }

/** eine Stufe: zugeklappt Name und Kurzfassung; aufgeklappt alle Regler */
@Composable
private fun StepCard(st: OfflineStep, open: Boolean, onToggle: () -> Unit, onChange: (OfflineStep) -> Unit) {
    val c = Rs.colors
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, tween(220), label = "pfeil")
    Column(Modifier.padding(start = 15.dp, end = 15.dp, top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).animateContentSize(tween(220))) {
        Row(Modifier.fillMaxWidth().rsPressable(onToggle).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RsText(st.name, Rs.type.body.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), c.text)
                RsText(summary(st), Rs.type.cardSub.copy(fontSize = 13.5.sp), c.textDim, maxLines = 1)
            }
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(22.dp).graphicsLayer { rotationZ = turn }, tint = c.textDim)
        }
        if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Small("Auflösung")
            Chips(listOf("3840" to "4K", "1920" to "1080p", "1280" to "720p"), st.maxW.toString()) { onChange(st.copy(maxW = it.toInt())) }
            Row(verticalAlignment = Alignment.Bottom) {
                Small("Bild-Datenrate", Modifier.weight(1f))
                RsText(OfflineSpec.mbit(st.videoBps), Rs.type.button.copy(fontSize = 15.sp), c.accentText, Modifier.padding(bottom = 6.dp))
            }
            androidx.compose.material.Slider(
                value = (st.videoBps / 1e6f).coerceIn(1f, 40f),
                onValueChange = { v -> onChange(st.copy(videoBps = ((v * 2).roundToInt() * 500_000).coerceAtLeast(1_000_000))) },
                valueRange = 1f..40f,
                colors = androidx.compose.material.SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accentFill, inactiveTrackColor = c.button),
            )
            Small("Bild-Codec")
            Chips(listOf("auto" to "Automatisch", "h264" to "H.264", "hevc" to "HEVC", "av1" to "AV1"), st.videoCodec) { onChange(st.copy(videoCodec = it)) }
            Small("Ton-Codec")
            Chips(listOf("aac" to "AAC", "ac3" to "AC3", "eac3" to "E-AC3", "opus" to "Opus"), st.audioCodec) { onChange(st.copy(audioCodec = it)) }
            Small("Ton")
            Chips(listOf("2" to "Stereo", "6" to "5.1"), st.channels.toString()) { onChange(st.copy(channels = it.toInt())) }
            Small("Ton-Datenrate")
            Chips(listOf("128000" to "128", "192000" to "192", "256000" to "256", "384000" to "384", "640000" to "640"), st.audioBps.toString()) { onChange(st.copy(audioBps = it.toInt())) }
        }
    }
}

private fun summary(st: OfflineStep) = listOf(
    when (st.maxW) { 3840 -> "4K"; 1920 -> "1080p"; 1280 -> "720p"; else -> "${st.maxW}px" },
    when (st.videoCodec) { "h264" -> "H.264"; "hevc" -> "HEVC"; "av1" -> "AV1"; else -> "automatisch" },
    OfflineSpec.mbit(st.videoBps),
    "${st.audioCodec.uppercase().replace("EAC3", "E-AC3")} ${if (st.channels > 2) "5.1" else "Stereo"} ${st.audioBps / 1000} kbit/s",
).joinToString(" · ")

@Composable
private fun Small(t: String, modifier: Modifier = Modifier) =
    RsText(t, Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), Rs.colors.textDim, modifier.padding(top = 14.dp, bottom = 7.dp))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(opts: List<Pair<String, String>>, cur: String, onPick: (String) -> Unit) {
    val c = Rs.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        opts.forEach { (k, l) ->
            val on = k == cur
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) c.accentFill else c.button).rsPressable { onPick(k) }.padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) { RsText(l, Rs.type.cardTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), if (on) Color.White else c.text, maxLines = 1) }
        }
    }
}

@Composable
private fun Toggle(title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().rsPressable(onClick), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            RsText(title, Rs.type.body.copy(fontSize = 16.sp), c.text)
            RsText(sub, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, maxLines = 2)
        }
        val x by androidx.compose.animation.core.animateDpAsState(if (on) 23.dp else 2.dp, tween(180), label = "x")
        val bg by androidx.compose.animation.animateColorAsState(if (on) c.accentFill else c.button, tween(180), label = "t")
        Box(Modifier.width(52.dp).height(31.dp).clip(RoundedCornerShape(15.5.dp)).background(bg)) {
            Box(Modifier.padding(start = x, top = 2.dp).size(27.dp).clip(CircleShape).background(Color.White))
        }
    }
}
