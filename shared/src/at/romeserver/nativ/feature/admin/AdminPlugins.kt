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
import at.romeserver.nativ.data.CatalogUi
import at.romeserver.nativ.data.PluginUi
import at.romeserver.nativ.ui.Route

@Immutable
data class PluginsState(val list: List<PluginUi>? = null, val catalog: List<CatalogUi>? = null, val err: String? = null, val busy: Set<String> = emptySet(), val intros: String? = null)

class AdminPluginsViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(PluginsState())
    val state: StateFlow<PluginsState> = _state

    fun load() {
        viewModelScope.launch {
            val l = runCatching { graph.server.plugins() }.getOrElse { e -> if (_state.value.list == null) _state.value = _state.value.copy(err = e.message); return@launch }
            // bekannte Update-Hinweise stehen lassen, bis der Katalog (langsam, aus dem Internet) da ist
            val old = _state.value.list.orEmpty().associate { it.id to it.update }
            _state.value = _state.value.copy(list = l.map { it.copy(update = old[it.id]?.takeIf { u -> u != it.version }) }, err = null, intros = graph.server.introPlugin(l)?.id)
            runCatching { graph.server.catalog(l) }.onSuccess { (mine, cat) -> _state.value = _state.value.copy(list = mine, catalog = cat) }
                .onFailure { if (_state.value.catalog == null) _state.value = _state.value.copy(catalog = emptyList()) }
        }
    }

    fun act(id: String, toast: (Toast) -> Unit, ok: String, block: suspend () -> Unit) {
        if (id in _state.value.busy) return
        _state.value = _state.value.copy(busy = _state.value.busy + id)
        viewModelScope.launch {
            runCatching { block() }.onSuccess { toast(Toast(ok)) }.onFailure { e -> toast(Toast(e.message ?: "Hat nicht geklappt")) }
            _state.value = _state.value.copy(busy = _state.value.busy - id)
            load()
        }
    }
}

@Composable
fun AdminPluginsRoute(graph: AppGraph, open: (Route) -> Unit, back: () -> Unit) {
    val vm: AdminPluginsViewModel = viewModel(key = "admin-plugins", factory = viewModelFactory { initializer { AdminPluginsViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    LaunchedEffect(Unit) { vm.load() }
    AdminPluginsContent(
        st, back, retry = vm::load, onIntros = { open(Route.AdminIntros) },
        onToggle = { p -> vm.act(p.id, toast, if (p.state == "aus") "${p.name}: an nach dem Neustart" else "${p.name}: aus nach dem Neustart") { graph.server.setPlugin(p, p.state == "aus") } },
        onUpdate = { p -> vm.act(p.id, toast, "${p.name} wird aktualisiert – gilt nach dem Neustart") { graph.server.install(p.id, p.name, p.update!!) } },
        onRemove = { p -> vm.act(p.id, toast, "${p.name} verschwindet beim Neustart") { graph.server.removePlugin(p) } },
        onInstall = { k -> vm.act(k.id, toast, "${k.name} wird installiert – gilt nach dem Neustart") { graph.server.install(k.id, k.name, k.version) } },
        onRestart = { vm.act("neustart", toast, "Server startet neu …") { graph.admin.restart() } },
    )
}

/** Plugins: installierte (Updates zuerst), darunter der Katalog. Änderungen gelten erst nach einem Neustart – das steht oben */
@Composable
fun AdminPluginsContent(
    st: PluginsState, back: () -> Unit, retry: () -> Unit = {}, onIntros: () -> Unit = {}, onToggle: (PluginUi) -> Unit = {}, onUpdate: (PluginUi) -> Unit = {},
    onRemove: (PluginUi) -> Unit = {}, onInstall: (CatalogUi) -> Unit = {}, onRestart: () -> Unit = {}, startCatalog: Boolean = false,
) {
    val c = Rs.colors
    var tab by remember { mutableStateOf(if (startCatalog) "neu" else "da") }
    var q by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<PluginUi?>(null) }
    var askRestart by remember { mutableStateOf(false) }
    val list = st.list
    val updates = list?.count { it.update != null } ?: 0
    Box(Modifier.fillMaxSize()) {
        AdminPage("Plugins", when { list == null -> null; updates > 0 -> if (updates == 1) "1 Update verfügbar" else "$updates Updates verfügbar"; else -> "${list.size} installiert" }, back) {
            if (!loadingOr(st.err, list != null, retry, 5)) return@AdminPage
            item(key = "tabs") {
                Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Installiert", tab == "da") { tab = "da" }
                    Chip("Katalog", tab == "neu") { tab = "neu" }
                }
            }
            if (list!!.any { it.state == "neustart" || it.state == "weg" }) item(key = "re") {
                Notice("Neustart ausstehend", "Neue und entfernte Plugins gelten erst danach.", "Neu starten", Modifier.padding(bottom = 12.dp)) { askRestart = true }
            }
            if (tab == "da") {
                item(key = "list") {
                    Panel {
                        val l = list.sortedWith(compareBy<PluginUi> { it.update == null }.thenBy { it.name.lowercase() })
                        l.forEachIndexed { i, p ->
                            PluginRow(p, p.id in st.busy, last = i == l.lastIndex, onOpen = if (p.id == st.intros) onIntros else null, onToggle = { onToggle(p) }, onUpdate = { onUpdate(p) }, onRemove = { confirm = p })
                        }
                    }
                }
            } else {
                val all = st.catalog
                if (all == null) item(key = "kl") { RsText("Katalog wird geladen …", Rs.type.body.copy(fontSize = 15.sp), c.textDim, Modifier.padding(4.dp)) }
                else if (all.isEmpty()) item(key = "ke") { EmptyNote(Icons.Rounded.Extension, "Katalog nicht erreichbar", "Der Server konnte die Plugin-Quellen nicht laden.", action = "Nochmal", onAction = retry) }
                else {
                    item(key = "q") { Box(Modifier.padding(bottom = 12.dp)) { Field(q, { q = it }, "Katalog durchsuchen") } }
                    val hit = all.filter { q.isBlank() || it.name.contains(q.trim(), true) || it.text?.contains(q.trim(), true) == true }
                    items(hit, key = { "k" + it.id }) { k ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RsShapes.card).background(c.surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                RsText(k.name, Rs.type.button.copy(fontSize = 16.sp), c.text)
                                k.text?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 3) }
                                RsText(listOfNotNull("Version ${k.version}", k.source).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 12.sp), c.textDim.copy(alpha = 0.8f), Modifier.padding(top = 4.dp), maxLines = 1)
                            }
                            Spacer(Modifier.width(12.dp))
                            SmallButton(if (k.id in st.busy) "Lädt …" else "Installieren") { onInstall(k) }
                        }
                    }
                }
            }
        }
        confirm?.let { p -> ConfirmDialog("${p.name} entfernen?", "Das Plugin und seine Einstellungen verschwinden beim nächsten Neustart.", "Entfernen", danger = true, onDismiss = { confirm = null }) { confirm = null; onRemove(p) } }
        if (askRestart) ConfirmDialog("Server neu starten?", "Laufende Wiedergaben brechen ab. Der Server ist meist nach weniger als einer Minute wieder da.", "Neu starten", danger = true, onDismiss = { askRestart = false }) { askRestart = false; onRestart() }
    }
}

@Composable
private fun PluginRow(p: PluginUi, busy: Boolean, last: Boolean, onOpen: (() -> Unit)?, onToggle: () -> Unit, onUpdate: () -> Unit, onRemove: () -> Unit) {
    val c = Rs.colors
    var menu by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (onOpen != null) Modifier.rsPressable(onOpen) else Modifier).padding(start = 10.dp, end = 4.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(if (onOpen != null) Icons.Rounded.Movie else Icons.Rounded.Extension, if (p.state == "aus" || p.state == "weg") c.surface2 else Palette.tile(if (onOpen != null) 32 else 272))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                RsText(p.name, Rs.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), if (p.state == "aus" || p.state == "weg") c.textDim else c.text, maxLines = 1)
                RsText(if (onOpen != null) "Videos und Regeln verwalten" else p.text ?: "Version ${p.version}", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, maxLines = 1)
                val tag = when (p.state) { "aus" -> "Aus" to c.textDim; "neustart" -> "Nach Neustart" to Away; "weg" -> "Wird entfernt" to Warn; "fehler" -> "Läuft nicht" to Bad; else -> null }
                if (tag != null || p.update != null) Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tag?.let { Tag(it.first, it.second, filled = true) }
                    p.update?.let { Tag("${p.version} → $it", c.accentText, filled = true) }
                }
            }
            if (p.update != null) { Spacer(Modifier.width(8.dp)); SmallButton(if (busy) "Lädt …" else "Update", primary = true, onClick = onUpdate) }
            if (p.state != "weg") Box {
                RoundAction(Icons.Rounded.MoreHoriz, "Mehr", bg = Color.Transparent, tint = c.textDim) { menu = true }
                DropdownMenu(menu, { menu = false }, Modifier.background(c.surface2)) {
                    if (p.state != "neustart") DropdownMenuItem({ menu = false; onToggle() }) { RsText(if (p.state == "aus") "Einschalten" else "Ausschalten", Rs.type.body, c.text) }
                    if (p.canRemove) DropdownMenuItem({ menu = false; onRemove() }) { RsText("Entfernen", Rs.type.body, Bad) }
                }
            }
        }
        if (!last) Hairline()
    }
}
