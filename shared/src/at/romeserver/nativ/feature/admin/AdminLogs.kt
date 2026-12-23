package at.romeserver.nativ.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.ActivityUi
import at.romeserver.nativ.data.DeviceUi
import at.romeserver.nativ.data.LogFileUi
import at.romeserver.nativ.design.LocalToast
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.Segmented
import at.romeserver.nativ.design.Toast
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.requests.ConfirmDialog
import at.romeserver.nativ.feature.requests.ago
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Ecken einer Zeile in einer Gruppe (so wirkt eine lange Liste wie eine Karte, ohne alles auf einmal zu bauen) */
private fun groupShape(i: Int, n: Int) = RoundedCornerShape(
    topStart = if (i == 0) 12.dp else 0.dp, topEnd = if (i == 0) 12.dp else 0.dp,
    bottomStart = if (i == n - 1) 12.dp else 0.dp, bottomEnd = if (i == n - 1) 12.dp else 0.dp,
)

private fun dayLabel(t: Long): String {
    val z = java.time.ZoneId.systemDefault()
    val d = java.time.Instant.ofEpochMilli(t).atZone(z).toLocalDate()
    val today = java.time.LocalDate.now(z)
    return when (d) {
        today -> "Heute"
        today.minusDays(1) -> "Gestern"
        else -> d.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d. MMMM", java.util.Locale.GERMAN))
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Aktivität und Protokolldateien

@Immutable
data class LogsState(
    val activity: List<ActivityUi>? = null, val more: Boolean = true, val files: List<LogFileUi>? = null, val err: String? = null,
)

class AdminLogsViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(LogsState())
    val state: StateFlow<LogsState> = _state
    private var loading = false

    fun loadActivity() {
        viewModelScope.launch {
            runCatching { graph.admin.activity(0, 50) }
                .onSuccess { _state.value = _state.value.copy(activity = it, more = it.size == 50, err = null) }
                .onFailure { e -> if (_state.value.activity == null) _state.value = _state.value.copy(err = e.message) }
        }
    }

    fun more() {
        val have = _state.value.activity ?: return
        if (loading || !_state.value.more) return
        loading = true
        viewModelScope.launch {
            runCatching { graph.admin.activity(have.size, 50) }
                .onSuccess { n -> _state.value = _state.value.copy(activity = have + n.filter { e -> have.none { it.id == e.id } }, more = n.size == 50) }
            loading = false
        }
    }

    fun loadFiles() {
        viewModelScope.launch {
            runCatching { graph.admin.logFiles() }
                .onSuccess { _state.value = _state.value.copy(files = it) }
                .onFailure { e -> if (_state.value.files == null) _state.value = _state.value.copy(err = e.message) }
        }
    }
}

@Composable
fun AdminLogsRoute(graph: AppGraph, r: Route.AdminLogs, open: (Route) -> Unit, back: () -> Unit) {
    val vm: AdminLogsViewModel = viewModel(key = "admin-logs", factory = viewModelFactory { initializer { AdminLogsViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    var page by remember { mutableStateOf(r.page) }
    LaunchedEffect(page) { if (page == "dateien") vm.loadFiles() else vm.loadActivity() }
    AdminLogsContent(st, page, { page = it }, back, retry = { if (page == "dateien") vm.loadFiles() else vm.loadActivity() }, onMore = vm::more, onFile = { open(Route.AdminLogFile(it.name)) })
}

@Composable
fun AdminLogsContent(
    st: LogsState, page: String, onPage: (String) -> Unit, back: () -> Unit, retry: () -> Unit = {},
    onMore: () -> Unit = {}, onFile: (LogFileUi) -> Unit = {},
) {
    val c = Rs.colors
    AdminPage("Protokolle", if (page == "dateien") "Dateien des Servers" else "Was am Server passiert ist", back) {
        item(key = "seg") {
            Box(Modifier.padding(bottom = 6.dp)) { Segmented(listOf("aktivitaet" to "Aktivität", "dateien" to "Server-Protokolle"), page, onPage, segment = 150.dp) }
        }
        if (page == "dateien") {
            if (!loadingOr(st.err, st.files != null, retry, 5)) return@AdminPage
            item(key = "fl") { Label("${st.files!!.size} Dateien") }
            itemsIndexed(st.files!!, key = { _, f -> "f:" + f.name }) { i, f ->
                Column(Modifier.fillMaxWidth().clip(groupShape(i, st.files.size)).background(c.surface)) {
                    Row(Modifier.fillMaxWidth().rsPressable { onFile(f) }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Rounded.ReceiptLong, at.romeserver.nativ.design.Palette.tile(235), 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            RsText(f.name, Rs.type.body.copy(fontSize = 15.sp, fontFamily = FontFamily.Monospace), c.text, maxLines = 1)
                            RsText("${bytes(f.size)} · geändert ${stamp(f.modified)}", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, maxLines = 1)
                        }
                    }
                    if (i < st.files.lastIndex) Hairline(60.dp)
                }
            }
        } else {
            if (!loadingOr(st.err, st.activity != null, retry, 6)) return@AdminPage
            val list = st.activity!!
            // nach Tagen: Überschrift, dann die Einträge als eine Karte
            var i = 0
            while (i < list.size) {
                val day = dayLabel(list[i].at)
                var j = i
                while (j < list.size && dayLabel(list[j].at) == day) j++
                val group = list.subList(i, j)
                item(key = "d:$day:${group.first().id}") { Label(day) }
                group.forEachIndexed { k, a ->
                    item(key = "a:" + a.id) { Box(Modifier.fillMaxWidth().clip(groupShape(k, group.size)).background(c.surface).padding(horizontal = 6.dp)) { ActivityRow(a, k == group.lastIndex) } }
                }
                i = j
            }
            if (st.more) item(key = "more") {
                LaunchedEffect(list.size) { onMore() }
                Box(Modifier.fillMaxWidth().height(56.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// eine Protokolldatei

@Immutable data class LogLine(val at: String, val level: String, val text: String)

@Immutable data class LogFileState(val lines: List<LogLine>? = null, val err: String? = null, val size: Long? = null)

/** „[2026-12-21 20:15:25.123 +01:00] [INF] [12] Quelle: Text“ → Zeit, Stufe, Text (Folgezeilen gehören zum Eintrag davor) */
internal fun parseLog(t: String): List<LogLine> {
    val head = Regex("^\\[(\\d{4}-\\d\\d-\\d\\d) (\\d\\d:\\d\\d:\\d\\d)[^\\]]*\\] \\[(\\w{3})\\] (?:\\[\\d+\\] )?(.*)$")
    val out = ArrayList<LogLine>()
    t.lineSequence().forEach { l ->
        val m = head.find(l)
        if (m != null) { val d = m.groupValues[1]; out += LogLine("${d.substring(8, 10)}.${d.substring(5, 7)}. ${m.groupValues[2]}", m.groupValues[3], m.groupValues[4]) }
        else if (l.isNotBlank()) {
            if (out.isEmpty()) out += LogLine("", "", l)
            else { val last = out.removeAt(out.lastIndex); out += last.copy(text = last.text + "\n" + l) }
        }
    }
    return out.takeLast(3000).asReversed()
}

class AdminLogFileViewModel(private val graph: AppGraph, private val name: String) : ViewModel() {
    private val _state = MutableStateFlow(LogFileState())
    val state: StateFlow<LogFileState> = _state
    init { load() }
    fun load() {
        viewModelScope.launch {
            runCatching { graph.admin.logText(name).let { it.length.toLong() to parseLog(it) } }
                .onSuccess { (n, l) -> _state.value = LogFileState(l, size = n) }
                .onFailure { e -> _state.value = LogFileState(err = e.message) }
        }
    }
}

@Composable
fun AdminLogFileRoute(graph: AppGraph, r: Route.AdminLogFile, back: () -> Unit) {
    val vm: AdminLogFileViewModel = viewModel(key = "admin-log:${r.name}", factory = viewModelFactory { initializer { AdminLogFileViewModel(graph, r.name) } })
    val st by vm.state.collectAsStateWithLifecycle()
    AdminLogFileContent(r.name, st, back, retry = vm::load)
}

/** Protokoll: das Neueste oben; Filter auf Warnungen und Fehler, die man meistens sucht */
@Composable
fun AdminLogFileContent(name: String, st: LogFileState, back: () -> Unit, retry: () -> Unit = {}, start: String = "alles") {
    val c = Rs.colors
    var filter by remember { mutableStateOf(start) }
    val shown = remember(st.lines, filter) {
        st.lines?.filter { l -> when (filter) { "fehler" -> l.level == "ERR" || l.level == "FTL"; "warn" -> l.level in setOf("WRN", "ERR", "FTL"); else -> true } }
    }
    AdminPage(name, st.lines?.let { "Neueste zuerst · ${it.size} Einträge" }, back) {
        item(key = "seg") { Box(Modifier.padding(bottom = 10.dp)) { Segmented(listOf("alles" to "Alles", "warn" to "Warnungen", "fehler" to "Fehler"), filter, { filter = it }, segment = 110.dp) } }
        if (!loadingOr(st.err, shown != null, retry, 8)) return@AdminPage
        if (shown!!.isEmpty()) item(key = "none") { RsText("Nichts davon in diesem Protokoll.", Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(16.dp)) }
        itemsIndexed(shown, key = { i, _ -> i }) { i, l ->
            val col = when (l.level) { "ERR", "FTL" -> Bad; "WRN" -> Warn; else -> c.textDim }
            Column(Modifier.fillMaxWidth().clip(groupShape(i, shown.size)).background(c.surface).padding(horizontal = 12.dp, vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RsText(l.at, Rs.type.cardSub.copy(fontSize = 12.sp, fontFamily = FontFamily.Monospace), c.textDim)
                    if (l.level.isNotEmpty()) { Spacer(Modifier.width(8.dp)); RsText(l.level, Rs.type.cardSub.copy(fontSize = 12.sp, fontFamily = FontFamily.Monospace), col) }
                }
                RsText(l.text, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp, fontFamily = FontFamily.Monospace), if (l.level == "ERR" || l.level == "FTL") c.text else c.text.copy(alpha = 0.85f), maxLines = 12)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Geräte

@Immutable data class DevicesState(val devices: List<DeviceUi>? = null, val err: String? = null)

class AdminDevicesViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(DevicesState())
    val state: StateFlow<DevicesState> = _state
    init { load() }
    fun load() {
        viewModelScope.launch {
            runCatching { graph.admin.devices() }
                .onSuccess { _state.value = DevicesState(it) }
                .onFailure { e -> if (_state.value.devices == null) _state.value = DevicesState(err = e.message) }
        }
    }

    fun delete(d: DeviceUi, toast: (Toast) -> Unit) {
        val before = _state.value.devices
        _state.value = _state.value.copy(devices = before?.filter { it.id != d.id })
        viewModelScope.launch {
            runCatching { graph.admin.deleteDevice(d.id) }
                .onSuccess { toast(Toast("${d.name} abgemeldet")) }
                .onFailure { e -> _state.value = _state.value.copy(devices = before); toast(Toast(e.message ?: "Hat nicht geklappt")) }
        }
    }
}

@Composable
fun AdminDevicesRoute(graph: AppGraph, back: () -> Unit) {
    val vm: AdminDevicesViewModel = viewModel(key = "admin-devices", factory = viewModelFactory { initializer { AdminDevicesViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    AdminDevicesContent(st, back, retry = vm::load, onDelete = { vm.delete(it, toast) })
}

private fun deviceIcon(d: DeviceUi) = when {
    Regex("tv|fire(?!fox)|roku|shield|chromecast|webos|tizen", RegexOption.IGNORE_CASE).containsMatchIn(d.name + " " + d.app) -> Icons.Rounded.Tv to at.romeserver.nativ.design.Palette.tile(235)
    Regex("web|firefox|chrome|safari|edge", RegexOption.IGNORE_CASE).containsMatchIn(d.app) -> Icons.Rounded.Language to at.romeserver.nativ.design.Palette.tile(272)
    Regex("android|iphone|ipad|ios|phone|pixel|samsung", RegexOption.IGNORE_CASE).containsMatchIn(d.name + " " + d.app) -> Icons.Rounded.PhoneAndroid to at.romeserver.nativ.design.Palette.tile(155)
    Regex("linux|windows|mac|desktop|rechner|pc", RegexOption.IGNORE_CASE).containsMatchIn(d.name + " " + d.app) -> Icons.Rounded.Computer to at.romeserver.nativ.design.Palette.tile(320)
    else -> Icons.Rounded.Devices to at.romeserver.nativ.design.Palette.tile(70)
}

/** angemeldete Geräte: wer, womit, wann zuletzt; abmelden (das eigene nicht) */
@Composable
fun AdminDevicesContent(st: DevicesState, back: () -> Unit, retry: () -> Unit = {}, onDelete: (DeviceUi) -> Unit = {}) {
    val c = Rs.colors
    var ask by remember { mutableStateOf<DeviceUi?>(null) }
    Box(Modifier.fillMaxSize()) {
        AdminPage("Geräte", st.devices?.let { if (it.size == 1) "1 Gerät angemeldet" else "${it.size} Geräte angemeldet" }, back) {
            if (!loadingOr(st.err, st.devices != null, retry, 6)) return@AdminPage
            val list = st.devices!!
            itemsIndexed(list, key = { _, d -> d.id }) { i, d ->
                Column(Modifier.fillMaxWidth().clip(groupShape(i, list.size)).background(c.surface)) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        val (icon, tint) = deviceIcon(d)
                        IconTile(icon, tint, 38.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RsText(d.name, Rs.type.body.copy(fontSize = 16.sp), c.text, Modifier.weight(1f, fill = false), maxLines = 1)
                                if (d.mine) { Spacer(Modifier.width(8.dp)); Tag("Dieses Gerät", c.accentText, filled = true) }
                            }
                            RsText(listOfNotNull(d.app.ifBlank { null }, d.user, ago(d.last)).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, maxLines = 1)
                        }
                        if (!d.mine) RoundAction(Icons.Rounded.Delete, "Abmelden", tint = c.textDim, bg = Color.Transparent) { ask = d }
                    }
                    if (i < list.lastIndex) Hairline(62.dp)
                }
            }
        }
        ask?.let { d ->
            ConfirmDialog("${d.name} abmelden?", if (d.user?.contains(", ") == true) "Danach müssen sich dort alle neu anmelden: ${d.user}." else "Das Gerät muss sich danach neu anmelden.", "Abmelden", danger = true, onDismiss = { ask = null }) { ask = null; onDelete(d) }
        }
    }
}
