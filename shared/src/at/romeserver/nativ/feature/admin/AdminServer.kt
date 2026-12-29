package at.romeserver.nativ.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.LocalToast
import at.romeserver.nativ.design.Palette
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.Toast
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.requests.ConfirmDialog
import at.romeserver.nativ.feature.requests.EmptyNote
import at.romeserver.nativ.feature.requests.SmallButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import at.romeserver.nativ.data.BackupUi
import at.romeserver.nativ.data.ServerRepo
import at.romeserver.nativ.data.ServerRepo.Companion.flag
import at.romeserver.nativ.data.ServerRepo.Companion.num
import at.romeserver.nativ.data.ServerRepo.Companion.str
import at.romeserver.nativ.feature.requests.ago
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Immutable
data class ServerSetState(val g: JsonObject? = null, val e: JsonObject? = null, val err: String? = null)

class AdminServerViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(ServerSetState())
    val state: StateFlow<ServerSetState> = _state
    private val queue = kotlinx.coroutines.sync.Mutex()

    fun load() {
        viewModelScope.launch {
            runCatching { graph.server.settings() }.onSuccess { (g, e) -> _state.value = ServerSetState(g, e) }
                .onFailure { x -> if (_state.value.g == null) _state.value = ServerSetState(err = x.message) }
        }
    }

    private fun show(path: String, f: (JsonObject) -> JsonObject) {
        val s = _state.value
        _state.value = if (path == ServerRepo.GENERAL) s.copy(g = s.g?.let(f)) else s.copy(e = s.e?.let(f))
    }

    fun set(path: String, key: String, v: JsonPrimitive, toast: (Toast) -> Unit) {
        show(path) { JsonObject(it + (key to v)) }
        viewModelScope.launch {
            queue.lock()
            try { runCatching { graph.server.set(path, key, v) }.onFailure { e -> toast(Toast(e.message ?: "Speichern nicht möglich")); load() } } finally { queue.unlock() }
        }
    }
}

@Composable
fun AdminServerRoute(graph: AppGraph, back: () -> Unit) {
    val vm: AdminServerViewModel = viewModel(key = "admin-server", factory = viewModelFactory { initializer { AdminServerViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    LaunchedEffect(Unit) { vm.load() }
    AdminServerContent(st, back, vm::load) { p, k, v -> vm.set(p, k, v, toast) }
}

private val HW = listOf("none" to "Aus (Prozessor)", "qsv" to "Intel Quick Sync", "vaapi" to "VAAPI", "nvenc" to "Nvidia NVENC", "amf" to "AMD AMF", "rkmpp" to "Rockchip", "videotoolbox" to "Apple", "v4l2m2m" to "V4L2")

/** Die Server-Einstellungen, die man wirklich anfasst – alles Übrige bleibt im Dashboard. Jede Änderung gilt sofort */
@Composable
fun AdminServerContent(st: ServerSetState, back: () -> Unit, retry: () -> Unit = {}, onSet: (String, String, JsonPrimitive) -> Unit = { _, _, _ -> }) {
    var rename by remember { mutableStateOf(false) }
    val g = st.g; val e = st.e
    val cols = at.romeserver.nativ.design.readCols()
    val gen = ServerRepo.GENERAL; val enc = ServerRepo.ENCODING
    Box(Modifier.fillMaxSize()) {
        AdminPage("Server-Einstellungen", "Gilt für alle, sofort gespeichert", back) {
            if (!loadingOr(st.err, g != null && e != null, retry, 6)) return@AdminPage
            g!!; e!!
            @Composable fun sw(p: String, o: JsonObject, k: String, title: String, sub: String?, last: Boolean = false) {
                if (k in o) SwitchRow(title, sub, o.flag(k), last = last) { onSet(p, k, JsonPrimitive(!o.flag(k))) }
            }
            sections(cols,
            "gen" to @Composable {
                Label("Allgemein")
                Panel {
                    Column {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).rsPressable { rename = true }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            RsText("Name des Servers", Rs.type.body.copy(fontSize = 16.sp), Rs.colors.text, Modifier.weight(1f))
                            RsText(g.str("ServerName").ifBlank { "Festlegen" }, Rs.type.body.copy(fontSize = 15.sp), Rs.colors.accentText, maxLines = 1)
                        }
                        Hairline(12.dp)
                    }
                    sw(gen, g, "QuickConnectAvailable", "Quick Connect", "Neue Geräte mit einem Code statt Passwort anmelden")
                    if ("RemoteClientBitrateLimit" in g) PickRow(
                        "Höchste Datenrate unterwegs", "Für Geräte außerhalb des Heimnetzes", options(listOf(0 to "Ohne Grenze", 4 to "4 Mbit/s", 8 to "8 Mbit/s", 12 to "12 Mbit/s", 20 to "20 Mbit/s", 40 to "40 Mbit/s"), g.num("RemoteClientBitrateLimit") / 1_000_000) { "$it Mbit/s" },
                        g.num("RemoteClientBitrateLimit") / 1_000_000, last = true,
                    ) { onSet(gen, "RemoteClientBitrateLimit", JsonPrimitive(it * 1_000_000)) }
                }
            },
            "resume" to @Composable {
                Label("Weiter ansehen")
                Panel {
                    PickRow("Ab wann merken", "Vorher gilt ein Titel als nicht angefangen", options(listOf(1, 2, 3, 5, 10).map { it to "$it %" }, g.num("MinResumePct")) { "$it %" }, g.num("MinResumePct")) { onSet(gen, "MinResumePct", JsonPrimitive(it)) }
                    PickRow("Ab wann gesehen", "Danach gilt ein Titel als fertig", options(listOf(80, 85, 90, 93, 95).map { it to "$it %" }, g.num("MaxResumePct")) { "$it %" }, g.num("MaxResumePct"), last = true) { onSet(gen, "MaxResumePct", JsonPrimitive(it)) }
                }
            },
            "enc" to @Composable {
                Label("Umwandeln")
                Panel {
                    PickRow("Hardware-Beschleunigung", "Muss zur Grafik im Server passen", options(HW.take(5), e.str("HardwareAccelerationType").lowercase()) { v -> HW.firstOrNull { it.first == v }?.second ?: v }, e.str("HardwareAccelerationType").lowercase()) { onSet(enc, "HardwareAccelerationType", JsonPrimitive(it)) }
                    sw(enc, e, "EnableHardwareEncoding", "Auch in Hardware kodieren", "Deutlich schneller als der Prozessor")
                    sw(enc, e, "AllowHevcEncoding", "HEVC erlauben", "Gleiche Qualität bei weniger Daten")
                    sw(enc, e, "EnableTonemapping", "HDR für normale Bildschirme anpassen", "Sonst wirkt umgewandeltes HDR blass")
                    sw(enc, e, "EnableThrottling", "Nicht weiter als nötig voraus", "Schont den Server beim Umwandeln")
                    sw(enc, e, "EnableSegmentDeletion", "Gesehene Teile gleich löschen", "Spart Platz im Zwischenspeicher", last = true)
                }
            },
            "logs" to @Composable {
                Label("Aufräumen")
                Panel {
                    PickRow("Aktivität aufheben", null, options(listOf(7 to "7 Tage", 30 to "30 Tage", 90 to "90 Tage", 365 to "1 Jahr"), g.num("ActivityLogRetentionDays")) { "$it Tage" }, g.num("ActivityLogRetentionDays")) { onSet(gen, "ActivityLogRetentionDays", JsonPrimitive(it)) }
                    PickRow("Protokolle aufheben", null, options(listOf(3 to "3 Tage", 7 to "7 Tage", 14 to "14 Tage", 30 to "30 Tage"), g.num("LogFileRetentionDays")) { "$it Tage" }, g.num("LogFileRetentionDays"), last = true) { onSet(gen, "LogFileRetentionDays", JsonPrimitive(it)) }
                }
            },
            )
        }
        if (rename) TextDialog("Name des Servers", "So erscheint er in allen Apps.", "Name", "Speichern", initial = g?.str("ServerName").orEmpty(), onDismiss = { rename = false }) { rename = false; onSet(gen, "ServerName", JsonPrimitive(it.trim())) }
    }
}

/** steht am Server ein Wert, der nicht zur Auswahl gehört, kommt er dazu – sonst wäre nichts gewählt */
private fun <T> options(l: List<Pair<T, String>>, cur: T, name: (T) -> String): List<Pair<T, String>> = if (l.any { it.first == cur }) l else listOf(cur to name(cur)) + l

// ---------------------------------------------------------------------------------------------------------------------

@Immutable
data class BackupsState(val list: List<BackupUi>? = null, val err: String? = null, val running: Boolean = false)

class AdminBackupsViewModel(private val graph: AppGraph) : ViewModel() {
    val state: StateFlow<BackupsState> get() = shared(graph)

    fun load() {
        viewModelScope.launch {
            val f = shared(graph)
            runCatching { graph.server.backups() }.onSuccess { f.value = f.value.copy(list = it, err = null) }.onFailure { e -> if (f.value.list == null) f.value = f.value.copy(err = e.message) }
        }
    }

    /** läuft im Hintergrund weiter, auch wenn man die Seite verlässt */
    fun create(full: Boolean, toast: (Toast) -> Unit) {
        val f = shared(graph)
        if (f.value.running) return
        f.value = f.value.copy(running = true)
        graph.scope.launch {
            val r = runCatching { graph.server.backup(full) }
            f.value = f.value.copy(running = false)
            viewModelScope.launch { toast(Toast(if (r.isSuccess) "Sicherung ist fertig" else r.exceptionOrNull()?.message ?: "Sicherung nicht möglich")) }
            load()
        }
    }

    companion object {
        private var of: Pair<AppGraph, MutableStateFlow<BackupsState>>? = null
        private fun shared(g: AppGraph) = of?.takeIf { it.first === g }?.second ?: MutableStateFlow(BackupsState()).also { of = g to it }
    }
}

@Composable
fun AdminBackupsRoute(graph: AppGraph, back: () -> Unit) {
    val vm: AdminBackupsViewModel = viewModel(key = "admin-backups", factory = viewModelFactory { initializer { AdminBackupsViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    LaunchedEffect(Unit) { vm.load() }
    AdminBackupsContent(st, back, vm::load) { vm.create(it, toast) }
}

/** Sicherungen von Jellyfin (ab 10.11): anlegen und sehen, wann die letzte war. Zurückspielen nur im Dashboard – das ersetzt den ganzen Server */
@Composable
fun AdminBackupsContent(st: BackupsState, back: () -> Unit, retry: () -> Unit = {}, onCreate: (Boolean) -> Unit = {}) {
    val c = Rs.colors
    AdminPage("Sicherungen", st.list?.firstOrNull()?.at?.let { "Letzte ${ago(it)}" } ?: st.list?.let { "Noch keine" }, back) {
        if (!loadingOr(st.err, st.list != null, retry, 3)) return@AdminPage
        item(key = "neu") {
            Column(Modifier.fillMaxWidth().clip(RsShapes.card).background(c.surface).padding(16.dp)) {
                RsText(if (st.running) "Sicherung läuft …" else "Neue Sicherung", Rs.type.button.copy(fontSize = 17.sp), c.text)
                RsText(
                    if (st.running) "Das dauert je nach Größe ein paar Minuten. Du kannst die Seite verlassen." else "Benutzer, Gesehen-Stände und Einstellungen. Filme und Serien selbst sind nie dabei.",
                    Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 4.dp), maxLines = 4,
                )
                if (st.running) androidx.compose.material.LinearProgressIndicator(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(3.dp)), color = c.accentFill, backgroundColor = c.surface2)
                else FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton("Jetzt sichern", primary = true, icon = Icons.Rounded.Backup) { onCreate(false) }
                    SmallButton("Mit Bildern und Untertiteln") { onCreate(true) }
                }
            }
        }
        if (st.list!!.isNotEmpty()) item(key = "l") {
            Label("Vorhanden")
            Panel {
                st.list.forEachIndexed { i, b ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Rounded.Inventory2, Palette.tile(195))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            RsText(b.at?.let { stamp(it) } ?: b.path.substringAfterLast('/'), Rs.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), c.text, maxLines = 1)
                            RsText(listOf("Jellyfin ${b.version}", b.parts).filter { it.isNotBlank() }.joinToString(" · "), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, maxLines = 1)
                        }
                    }
                    if (i < st.list.lastIndex) Hairline()
                }
            }
            RsText("Die Dateien liegen am Server im Datenordner von Jellyfin. Zurückspielen geht im Dashboard.", Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(horizontal = 4.dp, vertical = 10.dp), maxLines = 3)
        }
    }
}
