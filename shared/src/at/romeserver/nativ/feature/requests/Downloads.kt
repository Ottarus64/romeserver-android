package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.design.Status
import at.romeserver.nativ.design.RsFont
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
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
import at.romeserver.nativ.data.RsAnfrageRechte
import at.romeserver.nativ.data.RsDownloads
import at.romeserver.nativ.data.RsMe
import at.romeserver.nativ.data.RsOk
import at.romeserver.nativ.data.RsPerson
import at.romeserver.nativ.data.RsRechte
import at.romeserver.nativ.data.RsRights
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/*
 * Downloads vom Server: Stand aus SABnzbd, Sonarr und Radarr, NZB hinzufügen (Datei oder Link – jede Datei geht sofort hoch)
 * und wer was darf (Admin). Gezeigt wird alles auf der gemeinsamen Seite (siehe Way.kt).
 */

@Immutable
data class Upload(val key: Int, val name: String, val state: String, val msg: String? = null)

@Immutable
data class DownloadsState(
    val me: RsMe? = null,
    val d: RsDownloads? = null,
    val err: String? = null,
    val busy: Set<String> = emptySet(),
    val addOpen: Boolean = false,
    val link: String = "",
    val kat: String = "",
    val uploads: List<Upload> = emptyList(),
    val flash: String? = null,
)

class DownloadsViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(DownloadsState(me = graph.rs.me.value, d = graph.rs.peek<RsDownloads>("/downloads")?.first))
    val state: StateFlow<DownloadsState> = _state
    private var key = 0
    private val gate = Semaphore(3)

    init { viewModelScope.launch { graph.rs.refreshMe()?.let { _state.value = _state.value.copy(me = it) } } }

    suspend fun poll() {
        runCatching { graph.rs.get<RsDownloads>("/downloads") }
            .onSuccess { _state.value = _state.value.copy(d = it, err = null) }
            .onFailure { e -> _state.value = _state.value.copy(err = e.message) }
    }

    /** wie lange bis zum nächsten Nachsehen: läuft etwas, oft – sonst gemächlich */
    fun interval(): Long {
        val d = _state.value.d ?: return 3000
        return if (d.eintraege.any { it.zustand == "laedt" || it.zustand == "entpackt" || it.zustand == "prueft" || it.zustand == "importiert" }) 1500 else 5000
    }

    fun act(id: String, was: String) {
        _state.value = _state.value.copy(busy = _state.value.busy + id)
        viewModelScope.launch {
            runCatching { graph.rs.send<RsOk>("POST", "/aktion", mapOf("was" to was, "id" to id)) }
                .onFailure { e -> _state.value = _state.value.copy(flash = e.message) }
            poll()
            _state.value = _state.value.copy(busy = _state.value.busy - id)
        }
    }

    fun toggleAdd() { _state.value = _state.value.copy(addOpen = !_state.value.addOpen) }
    fun setLink(v: String) { _state.value = _state.value.copy(link = v) }
    fun setKat(v: String) { _state.value = _state.value.copy(kat = if (_state.value.kat == v) "" else v) }
    fun clearFlash() { _state.value = _state.value.copy(flash = null) }

    private fun upd(k: Int, f: (Upload) -> Upload) { _state.value = _state.value.copy(uploads = _state.value.uploads.map { if (it.key == k) f(it) else it }) }

    /** gewählte Dateien (schon eingelesen: Name, Inhalt) zu dritt hochladen */
    fun upload(files: List<Pair<String, ByteArray?>>) {
        val kat = _state.value.kat
        val enc: (String) -> String = { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        files.forEach { (name, bytes) ->
            val k = ++key
            _state.value = _state.value.copy(uploads = _state.value.uploads + Upload(k, name, if (bytes == null) "fehler" else "laedt", if (bytes == null) "Datei nicht lesbar" else null))
            if (bytes == null) return@forEach
            viewModelScope.launch {
                gate.withPermit {
                    runCatching { graph.rs.raw("POST", "/nzb?name=" + enc(name) + (if (kat.isNotEmpty()) "&kat=" + enc(kat) else ""), bytes = bytes, mime = "application/x-nzb") }
                        .onSuccess { upd(k) { it.copy(state = "ok") }; poll() }
                        .onFailure { e -> upd(k) { it.copy(state = "fehler", msg = e.message) } }
                }
            }
        }
    }

    /** NZB-Links (vom Indexer kopiert) – auch mehrere, je Zeile einer */
    fun addLinks() {
        val lines = _state.value.link.lines().map { it.trim() }.filter { it.startsWith("http") }
        if (lines.isEmpty()) { _state.value = _state.value.copy(flash = "Das ist kein gültiger Link"); return }
        val kat = _state.value.kat
        _state.value = _state.value.copy(link = "")
        lines.forEach { l ->
            val k = ++key
            _state.value = _state.value.copy(uploads = _state.value.uploads + Upload(k, l.substringAfter("://").take(60), "laedt"))
            viewModelScope.launch {
                runCatching { graph.rs.send<RsOk>("POST", "/nzb-link", mapOf("url" to l, "kat" to kat)) }
                    .onSuccess { upd(k) { it.copy(state = "ok") }; poll() }
                    .onFailure { e -> upd(k) { it.copy(state = "fehler", msg = e.message) } }
            }
        }
    }

    fun clearUploads() { _state.value = _state.value.copy(uploads = _state.value.uploads.filter { it.state == "laedt" }) }
}

fun sizeText(b: Long): String = when {
    b >= 1_000_000_000_000L -> String.format(java.util.Locale.GERMAN, "%.1f TB", b / 1e12)
    b >= 1_000_000_000L -> String.format(java.util.Locale.GERMAN, "%.1f GB", b / 1e9)
    b >= 1_000_000L -> "${b / 1_000_000} MB"
    else -> "${(b / 1000).coerceAtLeast(1)} KB"
}

fun speedText(bps: Long): String = if (bps >= 1_000_000) String.format(java.util.Locale.GERMAN, "%.1f MB/s", bps / 1e6) else "${bps / 1000} KB/s"

fun etaText(s: Long): String = when {
    s < 60 -> "noch ${s.coerceAtLeast(1)} s"
    s < 86400 -> "noch " + at.romeserver.nativ.data.dauer((s / 60).toInt())
    s < 2 * 86400 -> "noch 1 Tag"
    else -> "noch ${s / 86400} Tage"
}

/** NZB hinzufügen: Dateien wählen (jede geht sofort hoch) oder Links einfügen; Kategorie wie in SABnzbd */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddPanel(st: DownloadsState, kats: List<String>, onPick: () -> Unit, onLink: (String) -> Unit, onAddLinks: () -> Unit, onKat: (String) -> Unit, onClear: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RsShapes.card).background(c.surface).padding(14.dp)) {
        RsText("NZB hinzufügen", Rs.type.button.copy(fontSize = 16.sp), c.text)
        RsText("Gewählte Dateien gehen direkt an SABnzbd. Links zeilenweise einfügen.", Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 3)
        if (kats.isNotEmpty()) {
            Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniChip("Automatisch", st.kat.isEmpty()) { onKat(st.kat) }
                kats.forEach { k -> MiniChip(k, st.kat == k) { onKat(k) } }
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton("Dateien wählen", primary = true, icon = Icons.Rounded.FolderOpen, onClick = onPick)
        }
        Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.bg).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Link, null, tint = c.textDim, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (st.link.isEmpty()) RsText("NZB-Link einfügen", Rs.type.body.copy(fontSize = 14.sp), c.textDim)
                BasicTextField(st.link, onLink, textStyle = TextStyle(fontFamily = RsFont.family, fontSize = 14.sp, color = c.text), cursorBrush = SolidColor(c.accent), maxLines = 4, modifier = Modifier.fillMaxWidth())
            }
            if (st.link.isNotBlank()) SmallButton("Hinzufügen", onClick = onAddLinks)
        }
        if (st.uploads.isNotEmpty()) {
            Column(Modifier.padding(top = 10.dp)) {
                st.uploads.forEach { u ->
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        val (ic, col) = when (u.state) { "ok" -> Icons.Rounded.CheckCircle to Status.good; "fehler" -> Icons.Rounded.Error to Status.bad; else -> Icons.Rounded.Description to c.textDim }
                        Icon(ic, null, tint = col, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            RsText(u.name, Rs.type.body.copy(fontSize = 14.sp), c.text)
                            u.msg?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 12.sp), Status.bad, maxLines = 2) }
                        }
                        RsText(when (u.state) { "ok" -> "Hinzugefügt"; "fehler" -> "Nicht möglich"; else -> "Lädt hoch …" }, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
                    }
                }
                if (st.uploads.none { it.state == "laedt" }) RsText("Liste leeren", Rs.type.button.copy(fontSize = 14.sp), c.accentText, Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).rsPressable(onClear).padding(vertical = 4.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Wer darf was (nur Admin): Standard für alle, je Person eigene Rechte oder „wie Standard“

@Immutable
data class RightsState(val r: RsRights? = null, val err: String? = null, val saving: Boolean = false)

class RightsViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(RightsState())
    val state: StateFlow<RightsState> = _state

    init { load() }

    private fun load() {
        viewModelScope.launch {
            runCatching { graph.rs.get<RsRights>("/rechte") }
                .onSuccess { _state.value = RightsState(it) }
                .onFailure { e -> _state.value = RightsState(err = e.message) }
        }
    }

    private fun save(body: Map<String, Any?>) = save("/rechte", body)

    private fun save(path: String, body: Map<String, Any?>) {
        _state.value = _state.value.copy(saving = true)
        viewModelScope.launch {
            runCatching { graph.rs.raw("PUT", path, graph.rs.encode(body)) }
                .onFailure { e -> _state.value = _state.value.copy(err = e.message) }
            runCatching { graph.rs.get<RsRights>("/rechte") }.onSuccess { _state.value = RightsState(it) }
        }
    }

    fun standard(r: RsRechte) {
        _state.value = _state.value.copy(r = _state.value.r?.copy(standard = r))
        save(mapOf("standard" to r))
    }

    /** Anfrage-Rechte (Seerr): sofort zeigen, dann speichern und neu laden */
    fun anfragen(p: RsPerson, a: RsAnfrageRechte) {
        _state.value = _state.value.copy(r = _state.value.r?.let { all -> all.copy(personen = all.personen.map { if (it.id == p.id) it.copy(anfragen = a) else it }) })
        save("/rechte/anfragen", mapOf("id" to p.id, "anfragen" to a.anfragen, "vierk" to a.vierk, "auto" to a.auto, "verwalten" to a.verwalten))
    }

    fun person(p: RsPerson, r: RsRechte?) {
        _state.value = _state.value.copy(r = _state.value.r?.let { all -> all.copy(personen = all.personen.map { if (it.id == p.id) it.copy(eigen = r != null, rechte = r ?: all.standard) else it }) })
        save(mapOf("personen" to mapOf(p.id to r)))
    }
}

@Composable
fun RightsRoute(graph: AppGraph, back: () -> Unit) {
    val vm: RightsViewModel = viewModel(factory = viewModelFactory { initializer { RightsViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    RightsContent(st, onStandard = vm::standard, onPerson = vm::person, onAnfragen = vm::anfragen, back = back)
}

/**
 * Berechtigungen: oben die Personen (das, was man am häufigsten ändert), jede mit zwei Marken – Downloads und Anfragen –,
 * aufgeklappt zwei klar getrennte Blöcke. Ganz unten die Vorgabe für alle ohne eigene Einstellung.
 */
@Composable
fun RightsContent(
    st: RightsState, onStandard: (RsRechte) -> Unit, onPerson: (RsPerson, RsRechte?) -> Unit,
    onAnfragen: (RsPerson, RsAnfrageRechte) -> Unit = { _, _ -> }, back: () -> Unit, startOpen: String? = null,
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val r = st.r
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 24.dp, start = 15.dp + at.romeserver.nativ.design.readSide(), end = 15.dp + at.romeserver.nativ.design.readSide())) {
        item(key = "head") { PageHead("Berechtigungen", "Downloads, Metadaten und Anfragen", back, Modifier.padding(bottom = 18.dp)) }
        if (r == null) {
            item(key = "x") { if (st.err != null) EmptyNote(title = "Nicht erreichbar", text = st.err) else Box(Modifier.fillMaxWidth().height(220.dp).clip(RsShapes.card).background(c.surface)) }
            return@LazyColumn
        }
        item(key = "pl") { SectionLabel("PERSONEN", Modifier.padding(start = 4.dp)) }
        items(r.personen, key = { it.id }) { p ->
            var open by remember(p.id) { mutableStateOf(p.id == startOpen) }
            val turn by animateFloatAsState(if (open) 180f else 0f, tween(220), label = "pfeil")
            Column(Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(RsShapes.card).background(c.surface).animateContentSize(tween(220))) {
                Row(Modifier.fillMaxWidth().rsPressable { open = !open }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                        RsText(p.name.take(1).uppercase(), Rs.type.button, c.accentText)
                        if (p.bild != null) RsImage(p.bild, Modifier.fillMaxSize(), ground = false)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        RsText(p.name, Rs.type.button.copy(fontSize = 16.sp), c.text)
                        Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RightsTag(Icons.Rounded.Download, dlLabel(p))
                            p.anfragen?.let { RightsTag(Icons.Rounded.Add, reqLabel(it)) }
                        }
                    }
                    Icon(Icons.Rounded.ExpandMore, null, Modifier.size(22.dp).graphicsLayer { rotationZ = turn }, tint = c.textDim)
                }
                if (open) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                    RightsBlock("Downloads") {
                        if (p.admin) RsText("Admin – hat bei Downloads alle Rechte.", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
                        else {
                            ChoiceLine("Einstellung", listOf("std" to "Vorgabe", "eigen" to "Eigene"), if (p.eigen) "eigen" else "std") { k ->
                                if (k == "std" && p.eigen) onPerson(p, null) else if (k == "eigen" && !p.eigen) onPerson(p, p.rechte)
                            }
                            if (p.eigen) RightsEditor(p.rechte) { onPerson(p, it) }
                        }
                    }
                    RightsBlock("Metadaten und Bilder", Modifier.padding(top = 12.dp)) {
                        if (p.admin) RsText("Admin – darf alles bearbeiten.", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
                        // liegt bei den eigenen Rechten: wer bisher die Vorgabe hatte, behält deren Downloads-Rechte
                        else if ("metadaten" in r.kann) SwitchLine("Titel, Beschreibung und Bilder bearbeiten", p.rechte.metadaten) { onPerson(p, p.rechte.copy(metadaten = !p.rechte.metadaten)) }
                        else RsText("Braucht eine neuere rs-api mit eingetragenem Jellyfin-Schlüssel.", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, maxLines = 3)
                    }
                    val a = p.anfragen
                    if (a != null) RightsBlock("Anfragen", Modifier.padding(top = 12.dp)) {
                        if (a.seerrAdmin) RsText("Seerr-Admin – hat bei Anfragen alle Rechte.", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim)
                        else {
                            if (!a.da) RsText("Noch kein Seerr-Konto. Es wird beim ersten Recht angelegt.", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(bottom = 8.dp))
                            // drei Stufen statt zwei Schalter, die voneinander abhängen
                            val lvl = when { !a.anfragen -> "aus"; a.auto -> "sofort"; else -> "freigabe" }
                            ChoiceLine("Anfragen", listOf("aus" to "Nein", "freigabe" to "Mit Freigabe", "sofort" to "Sofort"), lvl, segment = 96.dp) { k ->
                                onAnfragen(p, a.copy(anfragen = k != "aus", auto = k == "sofort"))
                            }
                            SwitchLine("In 4K anfragen", a.vierk) { onAnfragen(p, a.copy(vierk = !a.vierk)) }
                            SwitchLine("Anfragen anderer verwalten", a.verwalten) { onAnfragen(p, a.copy(verwalten = !a.verwalten)) }
                        }
                    }
                }
            }
        }
        item(key = "std") {
            SectionLabel("VORGABE", Modifier.padding(top = 18.dp, start = 4.dp))
            Column(Modifier.fillMaxWidth().clip(RsShapes.card).background(c.surface).padding(14.dp)) {
                RsText("Downloads für alle ohne eigene Einstellung", Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, Modifier.padding(bottom = 4.dp))
                RightsEditor(r.standard, onStandard)
            }
        }
        if (r.seerr == null) item(key = "alt") {
            RsText("Anfrage-Rechte brauchen rs-api 0.11 oder neuer.", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(top = 10.dp, start = 4.dp))
        }
    }
}

@Composable
private fun SectionLabel(t: String, modifier: Modifier = Modifier) =
    RsText(t, Rs.type.label.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp), Rs.colors.textDim, modifier.padding(bottom = 8.dp))

/** kleine Marke unter dem Namen: Zeichen + Stand */
@Composable
private fun RightsTag(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val c = Rs.colors
    Row(Modifier.clip(RoundedCornerShape(8.dp)).background(c.surface2).padding(start = 6.dp, end = 8.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.textDim, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        RsText(text, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 15.sp), c.text.copy(alpha = 0.85f))
    }
}

private fun dlLabel(p: RsPerson): String = when {
    p.admin -> "Alle Rechte"
    !p.eigen -> "Vorgabe"
    else -> when (p.rechte.downloads) { "alle" -> "Sieht alle"; "eigene" -> "Sieht eigene"; else -> "Keine" }
}

private fun reqLabel(a: RsAnfrageRechte): String = when {
    a.seerrAdmin -> "Alle Rechte"
    !a.anfragen -> "Keine"
    a.auto -> "Sofort"
    else -> "Mit Freigabe"
}

/** Block mit Überschrift und etwas dunklerem Grund – Downloads und Anfragen deutlich getrennt */
@Composable
private fun RightsBlock(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = Rs.colors
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface2).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp)) {
        RsText(title, Rs.type.button.copy(fontSize = 15.sp), c.text, Modifier.padding(bottom = 8.dp))
        content()
    }
}

/** Wahl aus wenigen Stufen: Name links, Schieber rechts (wie „Filme | Serien“) */
@Composable
private fun ChoiceLine(title: String, options: List<Pair<String, String>>, selected: String, segment: androidx.compose.ui.unit.Dp = 84.dp, onPick: (String) -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        RsText(title, Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, Modifier.padding(bottom = 6.dp))
        at.romeserver.nativ.design.Segmented(options, selected, onPick, segment = segment)
    }
}

/** Schalterzeile ohne eigenen Kasten (liegt schon im Block) */
@Composable
private fun SwitchLine(title: String, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().rsPressable(onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RsText(title, Rs.type.body.copy(fontSize = 15.sp), c.text, Modifier.weight(1f))
        at.romeserver.nativ.design.RsSwitch(on)
    }
}

@Composable
private fun RightsEditor(r: RsRechte, onChange: (RsRechte) -> Unit) {
    ChoiceLine("Downloads sehen", listOf("aus" to "Keine", "eigene" to "Eigene", "alle" to "Alle"), r.downloads) { onChange(r.copy(downloads = it)) }
    SwitchLine("Pausieren und löschen", r.steuern) { onChange(r.copy(steuern = !r.steuern)) }
    SwitchLine("NZB-Dateien hinzufügen", r.nzb) { onChange(r.copy(nzb = !r.nzb)) }
    SwitchLine("Suche in Sonarr/Radarr starten", r.suchen) { onChange(r.copy(suchen = !r.suchen)) }
    SwitchLine("Sonarr/Radarr öffnen", r.links) { onChange(r.copy(links = !r.links)) }
    SwitchLine("Aus Radarr/Sonarr entfernen", r.entfernen) { onChange(r.copy(entfernen = !r.entfernen)) }
}

