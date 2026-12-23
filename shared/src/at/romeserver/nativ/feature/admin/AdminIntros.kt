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
import at.romeserver.nativ.data.IntroRule
import at.romeserver.nativ.data.IntroUi
import at.romeserver.nativ.data.IntroUpload
import at.romeserver.nativ.data.IntrosUi
import at.romeserver.nativ.ui.Route
import java.time.LocalDate

@Immutable
data class IntrosState(val d: IntrosUi? = null, val err: String? = null, val busy: Boolean = false)

class AdminIntrosViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(IntrosState())
    val state: StateFlow<IntrosState> = _state
    private val queue = kotlinx.coroutines.sync.Mutex()

    fun load() { viewModelScope.launch { fetch() } }

    private suspend fun fetch() {
        runCatching { graph.server.intros() }.onSuccess { _state.value = _state.value.copy(d = it, err = null) }
            .onFailure { e -> if (_state.value.d == null) _state.value = _state.value.copy(err = e.message) }
    }

    /** sofort zeigen, dann speichern (nacheinander – jede Änderung schreibt die ganze Einstellung); klappt es nicht, wieder der echte Stand */
    private fun change(toast: (Toast) -> Unit, now: (IntroUi) -> IntroUi, id: String, save: suspend (String) -> Unit) {
        val d = _state.value.d ?: return
        _state.value = _state.value.copy(d = d.copy(videos = d.videos.map { if (it.id == id) now(it) else it }))
        viewModelScope.launch {
            queue.lock()
            try { runCatching { save(d.plugin) }.onFailure { e -> toast(Toast(e.message ?: "Speichern nicht möglich")); fetch() } } finally { queue.unlock() }
        }
    }

    fun standard(v: IntroUi, on: Boolean, toast: (Toast) -> Unit) = change(toast, { it.copy(standard = on) }, v.id) { graph.server.introStandard(it, v.id, on) }
    fun addRule(v: IntroUi, r: IntroRule, toast: (Toast) -> Unit) = change(toast, { it.copy(rules = it.rules - r + r) }, v.id) { graph.server.introAddRule(it, v.id, r) }
    fun removeRule(v: IntroUi, r: IntroRule, toast: (Toast) -> Unit) = change(toast, { it.copy(rules = it.rules - r) }, v.id) { graph.server.introRemoveRule(it, v.id, r) }

    fun rescan(toast: (Toast) -> Unit) = work(toast, "Ordner eingelesen") { graph.server.introRescan() }
    fun delete(v: IntroUi, toast: (Toast) -> Unit) = work(toast, "„${v.name}“ gelöscht") { graph.server.introDelete(_state.value.d!!.plugin, v) }

    private fun work(toast: (Toast) -> Unit, ok: String, block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch {
            queue.lock()
            try { runCatching { block() }.onSuccess { toast(Toast(ok)) }.onFailure { e -> toast(Toast(e.message ?: "Hat nicht geklappt")) }; fetch() } finally { queue.unlock() }
            _state.value = _state.value.copy(busy = false)
        }
    }
}

@Composable
fun AdminIntrosRoute(graph: AppGraph, open: (Route) -> Unit, back: () -> Unit) {
    val vm: AdminIntrosViewModel = viewModel(key = "admin-intros", factory = viewModelFactory { initializer { AdminIntrosViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val up by graph.server.upload.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    // rs-api könnte seit dem Start der App aktualisiert worden sein – erst fragen, was es kann
    LaunchedEffect(Unit) { graph.rs.refreshMe(); vm.load() }
    LaunchedEffect(up?.done) { if (up?.done == true) { vm.load(); toast(Toast("„${up?.name}“ ist da")); graph.server.clearUpload() } }
    val pick = at.romeserver.nativ.platform.LocalPlatformUi.current.rememberVideoPicker { f -> graph.server.uploadIntro(f.name, f.size, f.open) }
    AdminIntrosContent(
        st, up, back, retry = vm::load, onUpload = { pick() }, onCancelUpload = { graph.server.cancelUpload() }, onRescan = { vm.rescan(toast) },
        onPlay = { v -> open(Route.Player(v.id)) }, onStandard = { v, on -> vm.standard(v, on, toast) }, onAddRule = { v, r -> vm.addRule(v, r, toast) },
        onRemoveRule = { v, r -> vm.removeRule(v, r, toast) }, onDelete = { v -> vm.delete(v, toast) },
    )
}

private val DAY = java.time.format.DateTimeFormatter.ofPattern("d.M.yyyy")

private fun IntroRule.text() = when (art) {
    "zeit" -> "${from?.format(DAY) ?: "?"} – ${to?.format(DAY) ?: "?"}"
    "studio" -> "Studio: $value"
    "tag" -> "Stichwort: $value"
    else -> value
}

/**
 * Intro-Videos des Plugins „Local Intros“: je Video, ob es normal läuft, und seine Regeln. Eine passende Regel geht vor –
 * dann läuft nur dieses Video. Hochladen und Löschen übernimmt der Vermittler (Jellyfin selbst nimmt keine Dateien an).
 */
@Composable
fun AdminIntrosContent(
    st: IntrosState, up: IntroUpload?, back: () -> Unit, retry: () -> Unit = {}, onUpload: () -> Unit = {}, onCancelUpload: () -> Unit = {}, onRescan: () -> Unit = {},
    onPlay: (IntroUi) -> Unit = {}, onStandard: (IntroUi, Boolean) -> Unit = { _, _ -> }, onAddRule: (IntroUi, IntroRule) -> Unit = { _, _ -> },
    onRemoveRule: (IntroUi, IntroRule) -> Unit = { _, _ -> }, onDelete: (IntroUi) -> Unit = {}, startRule: Boolean = false,
) {
    val c = Rs.colors
    val d = st.d
    var ruleFor by remember { mutableStateOf(if (startRule) d?.videos?.firstOrNull() else null) }
    var confirm by remember { mutableStateOf<IntroUi?>(null) }
    Box(Modifier.fillMaxSize()) {
        AdminPage("Intros", d?.videos?.size?.let { if (it == 1) "1 Video" else "$it Videos" }, back, end = {
            if (d != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundAction(Icons.Rounded.Sync, "Ordner einlesen", size = 40.dp, bg = c.button, tint = if (st.busy) c.textDim else c.text, onClick = onRescan)
                if (d.store.ready && up?.running != true) SmallButton("Hochladen", primary = true, icon = Icons.Rounded.FileUpload, onClick = onUpload)
            }
        }) {
            if (!loadingOr(st.err, d != null, retry, 3)) return@AdminPage
            d!!
            if (up != null && !up.done) item(key = "up") { UploadCard(up, onCancelUpload) }
            if (d.videos.isEmpty()) item(key = "leer") {
                EmptyNote(Icons.Rounded.Movie, "Noch keine Intros", if (d.path.isBlank()) "Im Plugin ist noch kein Ordner eingetragen." else "Lade ein Video hoch oder lege es in ${d.path} und lies den Ordner ein.")
            }
            items(d.videos, key = { it.id }) { v ->
                IntroCard(v, canDelete = d.store.ready && v.file != null, onPlay = { onPlay(v) }, onStandard = { onStandard(v, !v.standard) }, onRule = { ruleFor = v }, onRemoveRule = { onRemoveRule(v, it) }, onDelete = { confirm = v })
            }
            item(key = "info") {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                    RsText("Ohne Regel läuft ein zufälliges der eingeschalteten Videos. Passt eine Regel, geht sie vor; ein Zeitraum schlägt Genre, Studio und Stichwort.", Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 18.sp), c.textDim, maxLines = 5)
                    val where = listOfNotNull(d.path.ifBlank { null }?.let { "Ordner: $it" }, d.store.free?.let { "${bytes(it)} frei" }).joinToString(" · ")
                    if (where.isNotEmpty()) RsText(where, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(top = 8.dp), maxLines = 2)
                }
            }
            d.store.hint?.let { h -> item(key = "hint") { Notice("Hochladen noch nicht möglich", h, null) {} } }
        }
        ruleFor?.let { v -> RuleDialog(v, d?.genres.orEmpty(), onDismiss = { ruleFor = null }) { r -> ruleFor = null; onAddRule(v, r) } }
        confirm?.let { v -> ConfirmDialog("„${v.name}“ löschen?", "Die Datei ${v.file} wird vom Server gelöscht, samt ihren Regeln.", "Löschen", danger = true, onDismiss = { confirm = null }) { confirm = null; onDelete(v) } }
    }
}

@Composable
private fun UploadCard(up: IntroUpload, onCancel: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RsShapes.card).background(c.surface).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RsText(up.name, Rs.type.button.copy(fontSize = 16.sp), c.text, maxLines = 1)
                val sub = when {
                    up.err != null -> up.err
                    up.total > 0 && up.sent >= up.total -> "Wird eingelesen …"
                    up.total > 0 -> "${bytes(up.sent)} von ${bytes(up.total)}"
                    else -> bytes(up.sent)
                }
                RsText(sub, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), if (up.err != null) Bad else c.textDim, Modifier.padding(top = 2.dp), maxLines = 3)
            }
            RoundAction(Icons.Rounded.Close, if (up.err != null) "Schließen" else "Abbrechen", bg = Color.Transparent, tint = c.textDim, onClick = onCancel)
        }
        if (up.err == null && up.total > 0) Bar(up.sent.toFloat() / up.total, Modifier.padding(top = 10.dp), height = 5.dp)
    }
}

@Composable
private fun IntroCard(v: IntroUi, canDelete: Boolean, onPlay: () -> Unit, onStandard: () -> Unit, onRule: () -> Unit, onRemoveRule: (IntroRule) -> Unit, onDelete: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RsShapes.card).background(c.surface).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundAction(Icons.Rounded.PlayArrow, "Ansehen", tint = c.accentText, size = 44.dp, onClick = onPlay)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                RsText(v.name, Rs.type.button.copy(fontSize = 17.sp), c.text, maxLines = 1)
                RsText(
                    listOfNotNull(when { v.standard -> "Läuft normal"; v.rules.isNotEmpty() -> "Nur nach Regel"; else -> "Aus" }, v.size?.let { bytes(it) }).joinToString(" · "),
                    Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim,
                )
            }
            Box(Modifier.clip(RoundedCornerShape(16.dp)).rsPressable(onStandard).padding(4.dp)) { Toggle(v.standard) }
        }
        FlowRow(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            v.rules.forEach { r ->
                Row(Modifier.clip(RoundedCornerShape(17.dp)).background(c.surface2).padding(start = 11.dp, end = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (r.art == "zeit") Icons.Rounded.CalendarMonth else Icons.Rounded.Sell, null, tint = c.textDim, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(7.dp))
                    RsText(r.text(), Rs.type.cardSub.copy(fontSize = 14.sp), c.text)
                    RoundAction(Icons.Rounded.Close, "Regel entfernen", size = 32.dp, bg = Color.Transparent, tint = c.textDim) { onRemoveRule(r) }
                }
            }
            SmallButton("Regel", icon = Icons.Rounded.Add, onClick = onRule)
            if (canDelete) RoundAction(Icons.Rounded.DeleteOutline, "Video löschen", size = 34.dp, bg = Color.Transparent, tint = c.textDim, onClick = onDelete)
        }
    }
}

/** wann soll dieses Video laufen? Genre antippen, Zeitraum oder Studio/Stichwort eintragen */
@Composable
private fun RuleDialog(v: IntroUi, genres: List<String>, onDismiss: () -> Unit, onOk: (IntroRule) -> Unit) {
    val c = Rs.colors
    var art by remember { mutableStateOf(if (genres.isEmpty()) "zeit" else "genre") }
    var value by remember { mutableStateOf("") }
    val y = LocalDate.now().year
    var from by remember { mutableStateOf("1.12.$y") }
    var to by remember { mutableStateOf("6.1.${y + 1}") }
    fun date(s: String) = runCatching { LocalDate.parse(s.trim(), DAY) }.getOrNull()
    val a = date(from); val b = date(to)
    val ready = if (art == "zeit") a != null && b != null && !b.isBefore(a) else value.isNotBlank()
    val ok = { if (ready) onOk(if (art == "zeit") IntroRule(art, from = a, to = b) else IntroRule(art, value.trim())) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).rsPressable(onDismiss).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).rsPressable {}.padding(20.dp)) {
            RsText("Wann läuft „${v.name}“?", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text, maxLines = 2)
            FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("genre" to "Genre", "zeit" to "Zeitraum", "studio" to "Studio", "tag" to "Stichwort").forEach { (k, l) -> Chip(l, art == k, onCard = true) { art = k; value = "" } }
            }
            Box(Modifier.padding(top = 16.dp)) {
                when (art) {
                    "zeit" -> Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f)) { RsText("Von", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(bottom = 6.dp)); Field(from, { from = it }, "1.12.$y") }
                            Column(Modifier.weight(1f)) { RsText("Bis", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(bottom = 6.dp)); Field(to, { to = it }, "6.1.${y + 1}") }
                        }
                        RsText(
                            if (a == null || b == null) "Bitte als Tag.Monat.Jahr" else if (b.isBefore(a)) "Das Ende liegt vor dem Anfang" else "Gilt einmal für diesen Zeitraum, nicht jedes Jahr.",
                            Rs.type.cardSub.copy(fontSize = 13.sp), if (ready) c.textDim else Warn, Modifier.padding(top = 8.dp), maxLines = 2,
                        )
                    }
                    "genre" -> Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        val used = v.rules.filter { it.art == "genre" }.map { it.value }.toSet()
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            genres.filter { it !in used }.forEach { g -> Chip(g, value == g, onCard = true) { value = g } }
                        }
                    }
                    else -> Field(value, { value = it }, if (art == "studio") "Name wie in Jellyfin, z. B. Marvel Studios" else "Stichwort (Tag) wie in Jellyfin") { ok() }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Abbrechen", onClick = onDismiss)
                SmallButton("Hinzufügen", primary = ready) { ok() }
            }
        }
    }
}
