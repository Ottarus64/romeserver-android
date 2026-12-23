package at.romeserver.nativ.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TvOff
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Warning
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
import at.romeserver.nativ.data.ActivityUi
import at.romeserver.nativ.data.AdminOverview
import at.romeserver.nativ.data.DiskUi
import at.romeserver.nativ.data.NowPlaying
import at.romeserver.nativ.design.LocalToast
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.Toast
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.requests.ConfirmDialog
import at.romeserver.nativ.feature.requests.SmallButton
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Immutable
data class AdminHomeState(val ov: AdminOverview? = null, val err: String? = null)

class AdminHomeViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(AdminHomeState())
    val state: StateFlow<AdminHomeState> = _state

    fun load() {
        viewModelScope.launch {
            runCatching { graph.admin.overview() }
                .onSuccess { _state.value = AdminHomeState(it) }
                .onFailure { e -> if (_state.value.ov == null) _state.value = AdminHomeState(err = e.message) }
        }
    }

    /** nur die Wiedergaben (oft, leicht) – der Rest bleibt stehen */
    fun pollSessions() {
        val ov = _state.value.ov ?: return
        viewModelScope.launch {
            runCatching { graph.admin.sessions() }.onSuccess { (p, n) -> _state.value = _state.value.copy(ov = _state.value.ov?.copy(playing = p, connected = n) ?: ov) }
        }
    }

    fun messageAll(t: String, toast: (Toast) -> Unit) {
        viewModelScope.launch {
            runCatching { graph.server.messageAll(t) }
                .onSuccess { n -> toast(Toast(when (n) { 0 -> "Gerade ist kein Gerät verbunden"; 1 -> "An 1 Gerät geschickt"; else -> "An $n Geräte geschickt" })) }
                .onFailure { e -> toast(Toast(e.message ?: "Hat nicht geklappt")) }
        }
    }

    fun act(toast: (Toast) -> Unit, ok: String, then: (() -> Unit)? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess { toast(Toast(ok)); then?.invoke() }
                .onFailure { e -> toast(Toast(e.message ?: "Hat nicht geklappt")) }
        }
    }
}

@Composable
fun AdminRoute(graph: AppGraph, open: (Route) -> Unit, back: () -> Unit) {
    val vm: AdminHomeViewModel = viewModel(key = "admin", factory = viewModelFactory { initializer { AdminHomeViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    // solange die Seite steht: Wiedergaben alle 4 s, alles andere alle 30 s
    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            if (n % 8 == 0) vm.load() else vm.pollSessions()
            n++
            delay(4_000)
        }
    }
    AdminHomeContent(
        st, back = back, open = open, retry = vm::load,
        onStop = { p -> vm.act(toast, "Wiedergabe bei ${p.user} beendet", vm::pollSessions) { graph.admin.stop(p.session) } },
        onMessage = { p, t -> vm.act(toast, "Nachricht an ${p.device} geschickt") { graph.admin.message(p.session, t) } },
        onScanAll = { vm.act(toast, "Alle Bibliotheken werden eingelesen") { graph.admin.scanAll() } },
        onMessageAll = { t -> vm.messageAll(t, toast) },
        onRestart = { vm.act(toast, "Server startet neu …", { viewModelLater(vm) }) { graph.admin.restart() } },
    )
}

/** nach dem Neustart den Überblick neu holen, sobald der Server wieder da ist */
private fun viewModelLater(vm: AdminHomeViewModel) {
    vm.viewModelScope.launch { delay(12_000); vm.load() }
}

/**
 * Überblick: oben, was gerade läuft (das, was man am häufigsten wissen will), darunter die Bereiche, Speicher und was
 * zuletzt passiert ist. Ganz unten die zwei großen Knöpfe.
 */
@Composable
fun AdminHomeContent(
    st: AdminHomeState, back: () -> Unit, open: (Route) -> Unit = {}, retry: () -> Unit = {},
    onStop: (NowPlaying) -> Unit = {}, onMessage: (NowPlaying, String) -> Unit = { _, _ -> }, onScanAll: () -> Unit = {}, onRestart: () -> Unit = {}, onMessageAll: (String) -> Unit = {},
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
) {
    val c = Rs.colors
    var askRestart by remember { mutableStateOf(false) }
    var askAll by remember { mutableStateOf(false) }
    var messageTo by remember { mutableStateOf<NowPlaying?>(null) }
    val ov = st.ov
    Box(Modifier.fillMaxSize()) {
        AdminPage(
            "Server", ov?.info?.let { listOf(it.name, "Jellyfin ${it.version}").filter { s -> s.isNotBlank() }.joinToString(" · ") } ?: "Verwaltung", back, listState,
        ) {
            if (!loadingOr(st.err, ov != null, retry, 5)) return@AdminPage
            ov!!
            val info = ov.info
            if (info?.pendingRestart == true || info?.updateAvailable == true) item(key = "hint") {
                Notice(
                    if (info.pendingRestart) "Neustart ausstehend" else "Neue Jellyfin-Version",
                    if (info.pendingRestart) "Manche Änderungen gelten erst nach einem Neustart des Servers." else "Am Server steht ein Update bereit.",
                    if (info.pendingRestart && info.canRestart) "Neu starten" else null,
                ) { askRestart = true }
            }

            item(key = "pl") { Label("Läuft gerade", end = { if (ov.connected > 0) RsText(if (ov.connected == 1) "1 Gerät verbunden" else "${ov.connected} Geräte verbunden", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim) }) }
            if (ov.playing.isEmpty()) item(key = "none") {
                Panel(pad = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.TvOff, null, tint = c.textDim, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        RsText("Gerade schaut niemand.", Rs.type.body.copy(fontSize = 15.sp), c.textDim)
                    }
                }
            }
            items(ov.playing, key = { "np:" + it.session }) { p -> PlayingCard(p, Modifier.padding(bottom = 10.dp), onStop = { onStop(p) }, onMessage = { messageTo = p }) }

            ov.counts?.let { n ->
                item(key = "counts") {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CountTile("Filme", n.movies, Modifier.weight(1f))
                        CountTile("Serien", n.series, Modifier.weight(1f))
                        CountTile("Folgen", n.episodes, Modifier.weight(1f))
                    }
                }
            }

            item(key = "areas") {
                Label("Verwalten")
                Panel {
                    NavLine(Icons.Rounded.Group, at.romeserver.nativ.design.Palette.tile(295), "Benutzer", ov.users?.let { if (it == 1) "1 Person" else "$it Personen" } ?: "Konten, Passwörter, Rechte") { open(Route.AdminUsers) }
                    val scanning = ov.tasksRunning.firstOrNull { it.key == "RefreshLibrary" || it.name.contains("Medienbibliothek") || it.name.contains("Media Library", true) }
                    NavLine(
                        Icons.Rounded.VideoLibrary, at.romeserver.nativ.design.Palette.tile(155), "Bibliotheken",
                        scanning?.let { "Wird eingelesen" + (it.progress?.let { p -> " · ${p.toInt()} %" } ?: "") } ?: ov.libraries?.let { "$it Bibliotheken · einlesen, Ordner" } ?: "Einlesen, Ordner",
                        dot = if (scanning != null) c.accentFill else null,
                    ) { open(Route.AdminLibraries) }
                    if (ov.intros) NavLine(Icons.Rounded.Movie, at.romeserver.nativ.design.Palette.tile(32), "Intros", "Videos vor dem Film, hochladen, Regeln") { open(Route.AdminIntros) }
                    NavLine(Icons.Rounded.Devices, at.romeserver.nativ.design.Palette.tile(272), "Geräte", ov.devices?.let { if (it == 1) "1 Gerät angemeldet" else "$it Geräte angemeldet" } ?: "Angemeldete Geräte", last = true) { open(Route.AdminDevices) }
                }
            }

            item(key = "tech") {
                Label("Technik")
                Panel {
                    NavLine(Icons.Rounded.Tune, at.romeserver.nativ.design.Palette.tile(215), "Server-Einstellungen", "Name, Weiter ansehen, Umwandeln") { open(Route.AdminServer) }
                    NavLine(Icons.Rounded.Extension, at.romeserver.nativ.design.Palette.tile(272), "Plugins", ov.plugins?.let { "$it installiert · Updates, Katalog" } ?: "Updates, Katalog") { open(Route.AdminPlugins) }
                    NavLine(
                        Icons.Rounded.Schedule, at.romeserver.nativ.design.Palette.tile(32), "Aufgaben",
                        if (ov.tasksRunning.isEmpty()) "Starten und Zeitpläne" else ov.tasksRunning.joinToString { it.name }, dot = if (ov.tasksRunning.isNotEmpty()) c.accentFill else null,
                    ) { open(Route.AdminTasks) }
                    NavLine(Icons.Rounded.Inventory2, at.romeserver.nativ.design.Palette.tile(195), "Sicherungen", "Benutzer, Gesehen-Stände, Einstellungen") { open(Route.AdminBackups) }
                    NavLine(Icons.Rounded.ReceiptLong, at.romeserver.nativ.design.Palette.tile(235), "Protokolle", "Aktivität und Server-Protokolle", last = true) { open(Route.AdminLogs()) }
                }
            }

            if (ov.disks.isNotEmpty()) {
                item(key = "dl") { Label("Speicher") }
                item(key = "disks") { Panel(pad = 14.dp) { ov.disks.forEachIndexed { i, d -> DiskLine(d, Modifier.padding(top = if (i == 0) 0.dp else 16.dp)) } } }
            }

            if (ov.activity.isNotEmpty()) {
                item(key = "al") {
                    Label("Zuletzt", end = { RsText("Alle", Rs.type.cardSub.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), c.accentText, Modifier.rsPressable { open(Route.AdminLogs()) }) })
                }
                item(key = "act") { Panel { ov.activity.forEachIndexed { i, a -> ActivityRow(a, last = i == ov.activity.lastIndex) } } }
            }

            item(key = "actions") {
                Label("Aktionen")
                Panel {
                    NavLine(Icons.Rounded.Campaign, at.romeserver.nativ.design.Palette.tile(295), "Nachricht an alle", "Erscheint auf jedem verbundenen Bildschirm") { askAll = true }
                    NavLine(Icons.Rounded.Sync, at.romeserver.nativ.design.Palette.tile(195), "Alle Bibliotheken einlesen", "Neue und geänderte Dateien suchen", onClick = onScanAll)
                    if (info?.canRestart != false) NavLine(Icons.Rounded.RestartAlt, at.romeserver.nativ.design.Palette.tile(320), "Server neu starten", "Dauert meist unter einer Minute", last = true) { askRestart = true }
                }
            }
        }
        if (askRestart) ConfirmDialog(
            "Server neu starten?", "Laufende Wiedergaben brechen ab. Der Server ist meist nach weniger als einer Minute wieder da.",
            "Neu starten", danger = true, onDismiss = { askRestart = false }, onOk = { askRestart = false; onRestart() },
        )
        if (askAll) TextDialog("Nachricht an alle", "Zum Beispiel vor einem Neustart.", "Nachricht", "Senden", onDismiss = { askAll = false }) { t -> askAll = false; onMessageAll(t) }
        messageTo?.let { p -> TextDialog("Nachricht an ${p.device}", "Erscheint auf dem Bildschirm von ${p.user}.", "Nachricht", "Senden", onDismiss = { messageTo = null }) { t -> messageTo = null; onMessage(p, t) } }
    }
}

@Composable
internal fun Notice(title: String, text: String, action: String?, modifier: Modifier = Modifier, onAction: () -> Unit) {
    val c = Rs.colors
    Row(modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RsShapes.card).background(Warn.copy(alpha = 0.13f)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Warning, null, tint = Warn, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            RsText(title, Rs.type.button.copy(fontSize = 16.sp), c.text)
            RsText(text, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, maxLines = 3)
        }
        if (action != null) { Spacer(Modifier.width(10.dp)); SmallButton(action, primary = true, onClick = onAction) }
    }
}

/** laufende Wiedergabe: Bild mit Stelle, Titel, wer wo, wie abgespielt wird; „…“ für Beenden/Nachricht */
@Composable
internal fun PlayingCard(p: NowPlaying, modifier: Modifier = Modifier, onStop: () -> Unit, onMessage: () -> Unit) {
    val c = Rs.colors
    var menu by remember { mutableStateOf(false) }
    val imgW = if (Rs.layout.wide) 176.dp else 124.dp
    Row(modifier.fillMaxWidth().clip(RsShapes.card).background(c.surface).padding(10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(imgW).aspectRatio(16f / 9f).clip(RoundedCornerShape(9.dp)).background(c.surface2)) {
            RsImage(p.image, Modifier.fillMaxSize())
            if (p.paused) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Pause, "Angehalten", tint = Color.White, modifier = Modifier.size(28.dp))
            }
            if (p.durMs > 0) Bar(p.posMs.toFloat() / p.durMs, Modifier.align(Alignment.BottomCenter), height = 3.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    RsText(p.title.orEmpty(), Rs.type.button.copy(fontSize = 16.sp, lineHeight = 20.sp), c.text, maxLines = 1)
                    if (!p.sub.isNullOrBlank()) RsText(p.sub, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, maxLines = 1)
                }
                Box {
                    RoundAction(Icons.Rounded.MoreHoriz, "Mehr", size = 32.dp, bg = Color.Transparent, tint = c.textDim) { menu = true }
                    androidx.compose.material.DropdownMenu(menu, { menu = false }, Modifier.background(c.surface2)) {
                        if (p.canStop) androidx.compose.material.DropdownMenuItem({ menu = false; onStop() }) { RsText("Wiedergabe beenden", Rs.type.body, Bad) }
                        androidx.compose.material.DropdownMenuItem({ menu = false; onMessage() }) { RsText("Nachricht senden", Rs.type.body, c.text) }
                    }
                }
            }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Face(p.user, p.userImage, 20.dp)
                Spacer(Modifier.width(6.dp))
                RsText("${p.user} · ${p.device}", Rs.type.cardSub.copy(fontSize = 13.sp), c.text.copy(alpha = 0.85f), Modifier.weight(1f), maxLines = 1)
            }
            androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                p.method?.let { Tag(it, if (p.transcoding) Warn else Ok, filled = true) }
                if (p.away) Tag("Unterwegs", Away, filled = true)
                if (p.durMs > 0) RsText("${clock(p.posMs)} / ${clock(p.durMs)}", Rs.type.cardSub.copy(fontSize = 12.sp), c.textDim, maxLines = 1)
            }
            if (p.methodDetail != null) RsText(p.methodDetail, Rs.type.cardSub.copy(fontSize = 12.sp, lineHeight = 16.sp), c.textDim, Modifier.padding(top = 4.dp), maxLines = 2)
        }
    }
}

@Composable
private fun CountTile(label: String, n: Int, modifier: Modifier) {
    val c = Rs.colors
    Column(modifier.clip(RsShapes.card).background(c.surface).padding(horizontal = 14.dp, vertical = 12.dp)) {
        RsText(String.format(java.util.Locale.GERMANY, "%,d", n), Rs.type.sectionTitle.copy(fontSize = 22.sp), c.text)
        RsText(label, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
    }
}

@Composable
private fun DiskLine(d: DiskUi, modifier: Modifier = Modifier) {
    val c = Rs.colors
    val total = d.used + d.free
    val p = if (total > 0) d.used.toFloat() / total else 0f
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            RsText(d.label, Rs.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), c.text, Modifier.weight(1f), maxLines = 1)
            if (total > 0) RsText("${bytes(d.free)} frei von ${bytes(total)}", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
        }
        RsText(d.path, Rs.type.cardSub.copy(fontSize = 12.sp), c.textDim.copy(alpha = 0.8f), maxLines = 1)
        Bar(p, Modifier.padding(top = 8.dp), color = if (p > 0.92f) Bad else if (p > 0.8f) Warn else c.accentFill, height = 6.dp)
    }
}

/** ein Eintrag der Aktivität: Bild der Person (oder Zeichen), was passiert ist, wann */
@Composable
internal fun ActivityRow(a: ActivityUi, last: Boolean) {
    val c = Rs.colors
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
            Box {
                if (a.userImage != null) Face(a.name, a.userImage, 36.dp)
                else Box(Modifier.size(36.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                    Icon(if (a.level > 0) Icons.Rounded.Warning else Icons.Rounded.ReceiptLong, null, tint = if (a.level == 2) Bad else if (a.level == 1) Warn else c.textDim, modifier = Modifier.size(18.dp))
                }
                if (a.level > 0 && a.userImage != null) Box(Modifier.align(Alignment.BottomEnd).size(11.dp).clip(CircleShape).background(c.surface).padding(2.dp).clip(CircleShape).background(if (a.level == 2) Bad else Warn))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                RsText(a.name, Rs.type.body.copy(fontSize = 15.sp, lineHeight = 19.sp), c.text, maxLines = 2)
                Row {
                    RsText(stamp(a.at), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
                    if (!a.text.isNullOrBlank()) RsText(" · " + a.text, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.weight(1f, fill = false), maxLines = 1)
                }
            }
        }
        if (!last) Hairline(58.dp)
    }
}

/** kleine Eingabe in der Mitte (Nachricht, Name …) */
@Composable
internal fun TextDialog(title: String, text: String?, placeholder: String, ok: String, initial: String = "", secret: Boolean = false, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    val c = Rs.colors
    var v by remember { mutableStateOf(initial) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).rsPressable(onDismiss).padding(28.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).rsPressable {}.padding(20.dp)) {
            RsText(title, Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text)
            if (text != null) RsText(text, Rs.type.body.copy(fontSize = 15.sp, lineHeight = 20.sp), c.textDim, Modifier.padding(top = 6.dp), maxLines = 4)
            Box(Modifier.padding(top = 14.dp)) { Field(v, { v = it }, placeholder, secret = secret) { if (v.isNotBlank() || secret) onOk(v) } }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Abbrechen", onClick = onDismiss)
                SmallButton(ok, primary = true) { if (v.isNotBlank() || secret) onOk(v) }
            }
        }
    }
}

@Composable
internal fun WideButton(text: String, primary: Boolean = false, onClick: () -> Unit) = RsButton(text, Modifier.fillMaxWidth().height(48.dp), primary = primary, onClick = onClick)
