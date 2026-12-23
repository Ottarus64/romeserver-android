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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import at.romeserver.nativ.data.AdminRepo
import at.romeserver.nativ.data.FolderListing
import at.romeserver.nativ.data.LibUi
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.LocalToast
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.Toast
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.requests.ConfirmDialog
import at.romeserver.nativ.feature.requests.SmallButton
import at.romeserver.nativ.feature.requests.ToolPill
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Immutable
data class LibsState(
    val libs: List<LibUi>? = null, val err: String? = null,
    /** Ordner am Server (Auswahl beim Hinzufügen); null = noch nicht geladen */
    val folders: FolderListing? = null, val folderErr: String? = null, val folderBusy: Boolean = false,
)

class AdminLibrariesViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(LibsState())
    val state: StateFlow<LibsState> = _state

    fun load() {
        viewModelScope.launch {
            runCatching { graph.admin.libraries() }
                .onSuccess { _state.value = _state.value.copy(libs = it, err = null) }
                .onFailure { e -> if (_state.value.libs == null) _state.value = _state.value.copy(err = e.message) }
        }
    }

    fun act(toast: (Toast) -> Unit, ok: String?, block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess { ok?.let { toast(Toast(it)) }; delay(600); load() }
                .onFailure { e -> toast(Toast(e.message ?: "Hat nicht geklappt")) }
        }
    }

    fun browse(path: String?) {
        _state.value = _state.value.copy(folderBusy = true, folderErr = null)
        viewModelScope.launch {
            runCatching { graph.admin.folders(path) }
                .onSuccess { _state.value = _state.value.copy(folders = it, folderBusy = false) }
                .onFailure { e -> _state.value = _state.value.copy(folderErr = e.message, folderBusy = false) }
        }
    }
}

@Composable
fun AdminLibrariesRoute(graph: AppGraph, back: () -> Unit) {
    val vm: AdminLibrariesViewModel = viewModel(key = "admin-libs", factory = viewModelFactory { initializer { AdminLibrariesViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    // während eingelesen wird, öfter nachsehen (Fortschritt), sonst ruhig
    LaunchedEffect(Unit) { while (true) { vm.load(); delay(if (vm.state.value.libs.orEmpty().any { it.progress != null }) 2_000 else 10_000) } }
    val a = graph.admin
    AdminLibrariesContent(
        st, back, retry = vm::load,
        onScan = { l, full -> vm.act(toast, if (full) "${l.name}: alles wird neu geladen" else "${l.name} wird eingelesen") { a.refresh(l.id, full) } },
        onScanAll = { vm.act(toast, "Alle Bibliotheken werden eingelesen") { a.scanAll() } },
        onAddPath = { l, p -> vm.act(toast, "Ordner hinzugefügt") { a.addPath(l.name, p) } },
        onRemovePath = { l, p -> vm.act(toast, "Ordner entfernt") { a.removePath(l.name, p) } },
        onRename = { l, n -> vm.act(toast, "Heißt jetzt $n") { a.renameLibrary(l.name, n) } },
        onRemove = { l -> vm.act(toast, "${l.name} entfernt") { a.removeLibrary(l.name) } },
        onCreate = { n, t, p -> vm.act(toast, "$n angelegt – wird eingelesen") { a.addLibrary(n, t, p) } },
        onBrowse = vm::browse,
    )
}

internal fun libIcon(type: String): Pair<ImageVector, Color> = when (type) {
    "movies" -> Icons.Rounded.Movie to at.romeserver.nativ.design.Palette.tile(32)
    "tvshows" -> Icons.Rounded.Tv to at.romeserver.nativ.design.Palette.tile(235)
    "music" -> Icons.Rounded.MusicNote to at.romeserver.nativ.design.Palette.tile(295)
    "musicvideos" -> Icons.Rounded.MusicNote to at.romeserver.nativ.design.Palette.tile(320)
    "homevideos" -> Icons.Rounded.Videocam to at.romeserver.nativ.design.Palette.tile(155)
    "books" -> Icons.AutoMirrored.Rounded.MenuBook to at.romeserver.nativ.design.Palette.tile(70)
    else -> Icons.Rounded.VideoLibrary to at.romeserver.nativ.design.Palette.tile(272)
}

/** was beim Hinzufügen gerade offen ist: Ordnerwahl für eine bestehende Bibliothek oder für eine neue */
private sealed interface Pick { data class For(val lib: LibUi) : Pick; data object New : Pick }

@Composable
fun AdminLibrariesContent(
    st: LibsState, back: () -> Unit, retry: () -> Unit = {},
    onScan: (LibUi, Boolean) -> Unit = { _, _ -> }, onScanAll: () -> Unit = {},
    onAddPath: (LibUi, String) -> Unit = { _, _ -> }, onRemovePath: (LibUi, String) -> Unit = { _, _ -> },
    onRename: (LibUi, String) -> Unit = { _, _ -> }, onRemove: (LibUi) -> Unit = {},
    onCreate: (String, String, List<String>) -> Unit = { _, _, _ -> }, onBrowse: (String?) -> Unit = {},
    startCreate: Boolean = false, startPicker: Boolean = false,
) {
    var creating by remember { mutableStateOf(startCreate) }
    var picking by remember { mutableStateOf<Pick?>(if (startPicker) Pick.New else null) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var renaming by remember { mutableStateOf<LibUi?>(null) }
    // neue Bibliothek: Angaben bleiben stehen, während die Ordnerwahl offen ist
    var newName by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf("movies") }
    val newPaths = remember { mutableStateListOf<String>().apply { if (startPicker || startCreate) addAll(listOf("/mnt/medien/Filme")) } }
    val n = st.libs?.size
    Box(Modifier.fillMaxSize()) {
        AdminPage("Bibliotheken", n?.let { if (it == 1) "1 Bibliothek" else "$it Bibliotheken" }, back, end = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolPill(Icons.Rounded.Sync, if (Rs.layout.wide) "Alle einlesen" else null, onClick = onScanAll)
                ToolPill(Icons.Rounded.Add, "Neu") { newName = ""; newType = "movies"; newPaths.clear(); creating = true }
            }
        }) {
            if (!loadingOr(st.err, st.libs != null, retry, 4)) return@AdminPage
            items(st.libs!!.distinctBy { it.id + it.name }, key = { it.id + it.name }) { l ->
                LibCard(
                    l, Modifier.padding(bottom = 12.dp), onScan = { onScan(l, it) }, onAddPath = { picking = Pick.For(l); onBrowse(null) },
                    onRemovePath = { p -> confirm = "„$p“ aus ${l.name} entfernen? Die Dateien bleiben auf der Platte." to { onRemovePath(l, p) } },
                    onRename = { renaming = l },
                    onRemove = { confirm = "${l.name} entfernen? Die Bibliothek verschwindet aus der App, die Dateien bleiben auf der Platte." to { onRemove(l) } },
                )
            }
            if (st.libs.isEmpty()) item(key = "empty") {
                at.romeserver.nativ.feature.requests.EmptyNote(Icons.Rounded.VideoLibrary, "Noch keine Bibliothek", "Lege eine an und wähle die Ordner am Server.", action = "Bibliothek anlegen") { creating = true }
            }
        }
        if (creating) CreateLibDialog(
            newName, { newName = it }, newType, { newType = it }, newPaths,
            onPick = { picking = Pick.New; onBrowse(null) }, onDismiss = { creating = false },
        ) { creating = false; onCreate(newName, newType, newPaths.toList()) }
        picking?.let { pk ->
            FolderPicker(st.folders, st.folderErr, st.folderBusy, onBrowse, onDismiss = { picking = null }) { path ->
                picking = null
                when (pk) { is Pick.For -> onAddPath(pk.lib, path); Pick.New -> if (path !in newPaths) newPaths.add(path) }
            }
        }
        renaming?.let { l -> TextDialog("Umbenennen", null, "Name", "Speichern", initial = l.name, onDismiss = { renaming = null }) { renaming = null; onRename(l, it) } }
        confirm?.let { (text, ok) -> ConfirmDialog("Sicher?", text, "Entfernen", danger = true, onDismiss = { confirm = null }) { confirm = null; ok() } }
    }
}

@Composable
private fun LibCard(l: LibUi, modifier: Modifier, onScan: (Boolean) -> Unit, onAddPath: () -> Unit, onRemovePath: (String) -> Unit, onRename: () -> Unit, onRemove: () -> Unit) {
    val c = Rs.colors
    var menu by remember { mutableStateOf(false) }
    val (icon, tint) = libIcon(l.type)
    Column(modifier.fillMaxWidth().clip(RsShapes.card).background(c.surface).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, tint)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                RsText(l.name, Rs.type.button.copy(fontSize = 17.sp), c.text, maxLines = 1)
                RsText(AdminRepo.typeName(l.type) + " · " + if (l.paths.size == 1) "1 Ordner" else "${l.paths.size} Ordner", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
            }
            SmallButton("Einlesen", icon = Icons.Rounded.Sync) { onScan(false) }
            Box {
                RoundAction(Icons.Rounded.MoreHoriz, "Mehr", bg = Color.Transparent, tint = c.textDim) { menu = true }
                androidx.compose.material.DropdownMenu(menu, { menu = false }, Modifier.background(c.surface2)) {
                    androidx.compose.material.DropdownMenuItem({ menu = false; onScan(true) }) { RsText("Alles neu laden (Angaben, Bilder)", Rs.type.body, c.text) }
                    androidx.compose.material.DropdownMenuItem({ menu = false; onAddPath() }) { RsText("Ordner hinzufügen", Rs.type.body, c.text) }
                    androidx.compose.material.DropdownMenuItem({ menu = false; onRename() }) { RsText("Umbenennen", Rs.type.body, c.text) }
                    androidx.compose.material.DropdownMenuItem({ menu = false; onRemove() }) { RsText("Bibliothek entfernen", Rs.type.body, Bad) }
                }
            }
        }
        if (l.progress != null) Column(Modifier.padding(top = 12.dp)) {
            Bar(l.progress / 100f)
            RsText("Wird eingelesen · ${l.progress.toInt()} %", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(top = 5.dp))
        }
        Column(Modifier.padding(top = 10.dp)) {
            l.paths.forEach { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp)).background(c.surface2).padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Folder, null, tint = c.textDim, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    RsText(p, Rs.type.cardSub.copy(fontSize = 13.sp, fontFamily = FontFamily.Monospace), c.text.copy(alpha = 0.85f), Modifier.weight(1f), maxLines = 1)
                    RoundAction(Icons.Rounded.Close, "Ordner entfernen", size = 30.dp, bg = Color.Transparent, tint = c.textDim) { onRemovePath(p) }
                }
            }
        }
    }
}

@Composable
private fun CreateLibDialog(
    name: String, onName: (String) -> Unit, type: String, onType: (String) -> Unit, paths: List<String>,
    onPick: () -> Unit, onDismiss: () -> Unit, onOk: () -> Unit,
) {
    val c = Rs.colors
    val ready = name.isNotBlank() && paths.isNotEmpty()
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).rsPressable(onDismiss).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 540.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).rsPressable {}.padding(20.dp)) {
            RsText("Neue Bibliothek", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text)
            Box(Modifier.padding(top = 14.dp)) { Field(name, onName, "Name (z. B. Filme)") }
            RsText("Art", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 14.dp, bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminRepo.TYPES.filter { it.first != "boxsets" }.forEach { (k, l) -> Chip(l, k == type, onCard = true) { onType(k) } }
            }
            RsText("Ordner am Server", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 14.dp, bottom = 8.dp))
            paths.forEach { p ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(10.dp)).background(c.surface2).padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Folder, null, tint = c.textDim, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    RsText(p, Rs.type.cardSub.copy(fontSize = 13.sp, fontFamily = FontFamily.Monospace), c.text, maxLines = 1)
                }
            }
            Row(Modifier.clip(RoundedCornerShape(10.dp)).rsPressable(onPick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Add, null, tint = c.accentText, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                RsText(if (paths.isEmpty()) "Ordner wählen" else "Weiteren Ordner", Rs.type.button.copy(fontSize = 15.sp), c.accentText)
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Abbrechen", onClick = onDismiss)
                SmallButton("Anlegen", primary = ready) { if (ready) onOk() }
            }
        }
    }
}

/** Ordner am Server wählen: Laufwerke, dann hinein; oben der Weg zurück */
@Composable
private fun FolderPicker(f: FolderListing?, err: String?, busy: Boolean, onBrowse: (String?) -> Unit, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val c = Rs.colors
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).rsPressable(onDismiss).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).rsPressable {}.padding(vertical = 16.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (f?.path != null) {
                    RoundAction(Icons.AutoMirrored.Rounded.ArrowBack, "Hoch", size = 34.dp) { onBrowse(f.parent) }
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    RsText("Ordner wählen", Rs.type.sectionTitle.copy(fontSize = 18.sp), c.text)
                    RsText(f?.path ?: "Laufwerke am Server", Rs.type.cardSub.copy(fontSize = 13.sp, fontFamily = FontFamily.Monospace), c.textDim, maxLines = 1)
                }
            }
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 120.dp, max = 380.dp)) {
                when {
                    err != null -> RsText(err, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(16.dp))
                    f == null -> Unit
                    f.entries.isEmpty() -> RsText("Keine Unterordner", Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(16.dp))
                    else -> LazyColumn(Modifier.fillMaxWidth()) {
                        items(f.entries, key = { it.path }) { e ->
                            Row(Modifier.fillMaxWidth().rsPressable { onBrowse(e.path) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.FolderOpen, null, tint = c.accentText, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                RsText(e.name, Rs.type.body.copy(fontSize = 15.sp), c.text, Modifier.weight(1f), maxLines = 1)
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textDim, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
                if (busy) androidx.compose.material.LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter), color = c.accentFill, backgroundColor = Color.Transparent)
            }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Abbrechen", onClick = onDismiss)
                f?.path?.let { p -> SmallButton("Diesen Ordner nehmen", primary = true) { onPick(p) } }
            }
        }
    }
}

