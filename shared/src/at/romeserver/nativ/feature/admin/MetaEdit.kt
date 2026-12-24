package at.romeserver.nativ.feature.admin

import at.romeserver.nativ.design.wheel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.ImageOffer
import at.romeserver.nativ.data.MetaEdit
import at.romeserver.nativ.data.MetaImage
import at.romeserver.nativ.data.MetaItem
import at.romeserver.nativ.data.MetaRepo
import at.romeserver.nativ.design.LocalToast
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.Segmented
import at.romeserver.nativ.design.Toast
import at.romeserver.nativ.design.readSide
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.design.sheetBox
import at.romeserver.nativ.design.sheetShape
import at.romeserver.nativ.feature.requests.ConfirmDialog
import at.romeserver.nativ.feature.requests.EmptyNote
import at.romeserver.nativ.feature.requests.PageHead
import at.romeserver.nativ.feature.requests.SmallButton
import at.romeserver.nativ.platform.BackHandler
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Bild aussuchen: [type] wie am Server, [busy] = Adresse des Bildes, das gerade übernommen wird („weg“ beim Entfernen) */
@Immutable data class PickState(val type: String, val offers: List<ImageOffer>? = null, val err: String? = null, val busy: String? = null)

@Immutable data class MetaState(
    val item: MetaItem? = null, val edit: MetaEdit = MetaEdit(), val err: String? = null, val saving: Boolean = false,
    /** Geändertes beim Speichern gegen Überschreiben schützen */
    val protect: Boolean = true, val pick: PickState? = null,
) {
    val dirty get() = item != null && edit != item.edit
}

class MetaViewModel(private val graph: AppGraph, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow(MetaState())
    val state: StateFlow<MetaState> = _state

    init { load() }

    fun load() {
        _state.value = MetaState()
        viewModelScope.launch {
            runCatching { graph.meta.load(id) }
                .onSuccess { _state.value = MetaState(it, it.edit) }
                .onFailure { _state.value = MetaState(err = it.message ?: "Server nicht erreichbar") }
        }
    }

    fun edit(e: MetaEdit) { _state.value = _state.value.copy(edit = e) }
    fun protect(on: Boolean) { _state.value = _state.value.copy(protect = on) }
    fun reset() { _state.value.item?.let { _state.value = _state.value.copy(edit = it.edit) } }

    fun save(toast: (Toast) -> Unit, done: () -> Unit) {
        val st = _state.value
        val item = st.item ?: return
        if (st.saving) return
        MetaRepo.problem(st.edit)?.let { toast(Toast(it)); return }
        _state.value = st.copy(saving = true)
        viewModelScope.launch {
            runCatching { graph.meta.save(id, item.edit, st.edit, st.protect) }
                .onSuccess { toast(Toast("Gespeichert")); done() }
                .onFailure { e -> _state.value = _state.value.copy(saving = false); toast(Toast(e.message ?: "Hat nicht geklappt")) }
        }
    }

    fun pick(type: String) {
        val item = _state.value.item ?: return
        _state.value = _state.value.copy(pick = PickState(type))
        viewModelScope.launch {
            val r = runCatching { graph.meta.offers(id, type, still = item.kind == "Episode") }
            // inzwischen geschlossen oder ein anderes Bild gewählt: nichts mehr zeigen
            val p = _state.value.pick?.takeIf { it.type == type } ?: return@launch
            _state.value = _state.value.copy(pick = r.fold({ p.copy(offers = it) }, { p.copy(err = it.message ?: "Hat nicht geklappt") }))
        }
    }

    fun closePick() { _state.value = _state.value.copy(pick = null) }

    fun use(o: ImageOffer, toast: (Toast) -> Unit) = image(o.url, "Bild übernommen", toast) { graph.meta.useImage(id, it, o.url) }
    fun remove(toast: (Toast) -> Unit) = image("weg", "Bild entfernt", toast) { graph.meta.removeImage(id, it) }

    private fun image(busy: String, ok: String, toast: (Toast) -> Unit, run: suspend (String) -> Unit) {
        val p = _state.value.pick ?: return
        if (p.busy != null) return
        _state.value = _state.value.copy(pick = p.copy(busy = busy))
        viewModelScope.launch {
            runCatching { run(p.type); graph.meta.reloadImages(id, _state.value.item?.kind.orEmpty()) }
                .onSuccess { l -> _state.value = _state.value.copy(item = _state.value.item?.copy(images = l), pick = null); toast(Toast(ok)) }
                .onFailure { e -> _state.value = _state.value.copy(pick = _state.value.pick?.copy(busy = null)); toast(Toast(e.message ?: "Hat nicht geklappt")) }
        }
    }
}

/** „Angaben bearbeiten“ (Admin, aus dem Menü der Detail- und Folgenseite) */
@Composable
fun MetaEditRoute(graph: AppGraph, route: Route.EditMeta, back: () -> Unit) {
    val vm: MetaViewModel = viewModel(key = "meta:${route.id}", factory = viewModelFactory { initializer { MetaViewModel(graph, route.id) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    var ask by remember { mutableStateOf(false) }
    BackHandler(enabled = st.dirty) { ask = true }
    BackHandler(enabled = ask) { ask = false }
    BackHandler(enabled = st.pick != null) { vm.closePick() }
    MetaEditContent(
        st, route.title, back = { if (st.dirty) ask = true else back() }, onEdit = vm::edit, onProtect = vm::protect, onReset = vm::reset, onRetry = vm::load,
        onSave = { vm.save(toast, back) }, onPick = vm::pick, onClosePick = vm::closePick, onUse = { vm.use(it, toast) }, onRemove = { vm.remove(toast) },
    )
    if (ask) ConfirmDialog("Änderungen verwerfen?", "Du hast etwas geändert und noch nicht gespeichert.", "Verwerfen", danger = true, onDismiss = { ask = false }, onOk = { ask = false; back() })
}

/** am Handy eine Spalte (Bilder oben), am Rechner die Bilder links und die Felder daneben */
@Composable
fun MetaEditContent(
    st: MetaState, title: String, back: () -> Unit, onEdit: (MetaEdit) -> Unit = {}, onProtect: (Boolean) -> Unit = {}, onReset: () -> Unit = {}, onRetry: () -> Unit = {},
    onSave: () -> Unit = {}, onPick: (String) -> Unit = {}, onClosePick: () -> Unit = {}, onUse: (ImageOffer) -> Unit = {}, onRemove: () -> Unit = {},
) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val item = st.item
    Box(Modifier.fillMaxSize().background(c.bg).imePadding()) {
        // bewusst kein LazyColumn: herausgescrollte Felder verlören sonst Schreibmarke und Tastatur
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().wheel(scroll).verticalScroll(scroll).padding(horizontal = 15.dp + readSide()).padding(top = top + 16.dp, bottom = bottom + 110.dp)) {
            PageHead("Angaben bearbeiten", item?.edit?.title ?: title.ifBlank { null }, back, Modifier.padding(bottom = 18.dp))
            when {
                st.err != null -> EmptyNote(title = "Nicht erreichbar", text = st.err, action = "Nochmal", onAction = onRetry)
                item == null -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(4) { Box(Modifier.fillMaxWidth().height(if (it == 0) 200.dp else 74.dp).clip(RsShapes.card).background(c.surface)) }
                }
                wide -> Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) { item.images.forEach { i -> ImageSlot(i, item.kind, Modifier.fillMaxWidth()) { onPick(i.type) } } }
                    Column(Modifier.weight(1f)) { Fields(st, item, onEdit, onProtect) }
                }
                else -> {
                    if (item.images.size == 1) ImageSlot(item.images[0], item.kind, Modifier.fillMaxWidth()) { onPick(item.images[0].type) }
                    else Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        ImageSlot(item.images[0], item.kind, Modifier.weight(1f)) { onPick(item.images[0].type) }
                        Column(Modifier.weight(1.32f), verticalArrangement = Arrangement.spacedBy(12.dp)) { item.images.drop(1).forEach { i -> ImageSlot(i, item.kind, Modifier.fillMaxWidth()) { onPick(i.type) } } }
                    }
                    Spacer(Modifier.height(22.dp))
                    Fields(st, item, onEdit, onProtect)
                }
            }
        }
        // erscheint erst, wenn es etwas zu speichern gibt
        AnimatedVisibility(
            st.dirty, Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 }, exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 2 },
        ) {
            Row(
                Modifier.padding(start = 15.dp, end = 15.dp, bottom = bottom + 16.dp).widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.surface2)
                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(24.dp)).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RsButton("Verwerfen", Modifier.weight(1f), enabled = !st.saving, primary = false, onClick = onReset)
                RsButton(if (st.saving) "Speichert …" else "Speichern", Modifier.weight(1.4f), enabled = !st.saving, onClick = onSave)
            }
        }
        if (st.pick != null && item != null) ImagePicker(st.pick, item, onClosePick, onUse, onRemove)
    }
}

private fun slotName(type: String, kind: String) = when (type) { "Primary" -> if (kind == "Episode") "Folgenbild" else "Poster"; "Backdrop" -> "Hintergrund"; else -> "Logo" }

private fun ratio(type: String, kind: String) = if (type == "Primary" && kind != "Episode") 2f / 3f else 16f / 9f

/** zu klein für den großen Bildschirm? (dann steht die Größe in Gelb da) */
private fun small(type: String, kind: String, w: Int) = w > 0 && when (type) { "Primary" -> w < if (kind == "Episode") 1000 else 600; "Backdrop" -> w < 1600; else -> w < 400 }

@Composable
private fun ImageSlot(i: MetaImage, kind: String, modifier: Modifier, onClick: () -> Unit) {
    val c = Rs.colors
    Column(modifier.rsPressable(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio(i.type, kind)).clip(RsShapes.card).background(c.surface), contentAlignment = Alignment.Center) {
            when {
                i.url == null -> RsText("Kein Bild", Rs.type.cardSub, c.textDim)
                i.type == "Logo" -> coil3.compose.AsyncImage(i.url, null, Modifier.fillMaxSize().padding(16.dp), contentScale = ContentScale.Fit)
                else -> RsImage(i.url, Modifier.fillMaxSize())
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Icon(if (i.url == null) Icons.Rounded.Add else Icons.Rounded.Edit, "${slotName(i.type, kind)} ändern", tint = Color.White, modifier = Modifier.size(17.dp))
            }
        }
        Row(Modifier.padding(top = 7.dp, start = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RsText(slotName(i.type, kind), Rs.type.cardSub.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), c.text, maxLines = 1)
            if (i.w > 0) RsText("${i.w} × ${i.h}", Rs.type.cardSub.copy(fontSize = 13.sp), if (small(i.type, kind, i.w)) Warn else c.textDim, maxLines = 1)
        }
    }
}

@Composable
private fun Fields(st: MetaState, item: MetaItem, onEdit: (MetaEdit) -> Unit, onProtect: (Boolean) -> Unit) {
    val e = st.edit
    val episode = item.kind == "Episode"
    // Schloss am Feld: von Hand sperren oder freigeben
    fun lock(k: String): Pair<Boolean, () -> Unit> = (k in e.locked) to { onEdit(e.copy(locked = if (k in e.locked) e.locked - k else e.locked + k)) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Labeled("Titel", lock("Name")) { Input(e.title, { onEdit(e.copy(title = it)) }, "Titel") }
        Labeled("Beschreibung", lock("Overview")) { Input(e.overview, { onEdit(e.copy(overview = it)) }, "Worum geht es?", lines = 5) }
        if (!episode) Labeled("Slogan") { Input(e.tagline, { onEdit(e.copy(tagline = it)) }, "Kurzer Spruch") }
        if (episode) Pair2({ Labeled("Staffel") { Input(e.season, { onEdit(e.copy(season = it)) }, "1", KeyboardType.Number) } }, { Labeled("Folge") { Input(e.episode, { onEdit(e.copy(episode = it)) }, "1", KeyboardType.Number) } })
        Pair2({ Labeled("Jahr") { Input(e.year, { onEdit(e.copy(year = it)) }, "2024", KeyboardType.Number) } }, { Labeled("Erschienen am") { Input(e.date, { onEdit(e.copy(date = it)) }, "TT.MM.JJJJ") } })
        Pair2({ Labeled("Bewertung") { Input(e.score, { onEdit(e.copy(score = it)) }, "0 bis 10", KeyboardType.Decimal) } }, { Labeled("Altersfreigabe", lock("OfficialRating")) { Input(e.fsk, { onEdit(e.copy(fsk = it)) }, "z. B. FSK-12") } })
        if (item.kind == "Series") Labeled("Status") {
            Segmented(listOf("Continuing" to "Läuft", "Ended" to "Beendet") + if (e.status == "Unreleased") listOf("Unreleased" to "Geplant") else emptyList(), e.status, { onEdit(e.copy(status = it)) }, segment = 96.dp)
        }
        if (!episode) {
            Labeled("Genres", lock("Genres")) { Words(e.genres, "Genre") { onEdit(e.copy(genres = it)) } }
            Labeled("Studios", lock("Studios")) { Words(e.studios, "Studio") { onEdit(e.copy(studios = it)) } }
        }
        Labeled("Schlagwörter", lock("Tags")) { Words(e.tags, "Schlagwort") { onEdit(e.copy(tags = it)) } }
        Pair2({ Labeled("Originaltitel") { Input(e.original, { onEdit(e.copy(original = it)) }, "wie im Original") } }, { Labeled("Sortieren unter") { Input(e.sort, { onEdit(e.copy(sort = it)) }, item.sortHint.ifBlank { "von selbst" }) } })
        val ids = listOf<Triple<String, String, (String) -> MetaEdit>>(Triple("IMDb", e.imdb) { e.copy(imdb = it) }, Triple("TMDB", e.tmdb) { e.copy(tmdb = it) }, Triple("TVDB", e.tvdb) { e.copy(tvdb = it) })
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { ids.forEach { (n, v, set) -> Box(Modifier.weight(1f)) { Labeled(n) { Input(v, { onEdit(set(it)) }, "–") } } } }
        Panel(Modifier.padding(top = 6.dp)) {
            SwitchRow("Geändertes schützen", "Titel, Beschreibung, Genres, Studios, Schlagwörter und Altersfreigabe bleiben, wenn Jellyfin neu lädt. Das Schloss am Feld zeigt es.", st.protect) { onProtect(!st.protect) }
            SwitchRow("Ganzen Titel sperren", "Jellyfin ändert dann gar nichts mehr von selbst, auch keine Bilder." + if (item.kind == "Series") " Gilt auch für alle Staffeln und Folgen." else "", e.lockAll, last = true) { onEdit(e.copy(lockAll = !e.lockAll)) }
        }
    }
}

@Composable
private fun Pair2(a: @Composable () -> Unit, b: @Composable () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Box(Modifier.weight(1f)) { a() }; Box(Modifier.weight(1f)) { b() } }

@Composable
private fun Labeled(label: String, lock: Pair<Boolean, () -> Unit>? = null, content: @Composable () -> Unit) {
    val c = Rs.colors
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 4.dp).height(26.dp), verticalAlignment = Alignment.CenterVertically) {
            RsText(label, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold), c.textDim, Modifier.weight(1f), maxLines = 1)
            if (lock != null) Box(Modifier.size(26.dp).clip(CircleShape).rsPressable(lock.second), contentAlignment = Alignment.Center) {
                Icon(if (lock.first) Icons.Rounded.Lock else Icons.Rounded.LockOpen, if (lock.first) "$label ist geschützt" else "$label schützen", tint = if (lock.first) c.accentText else c.textDim.copy(alpha = 0.55f), modifier = Modifier.size(16.dp))
            }
        }
        content()
    }
}

@Composable
private fun Input(value: String, onChange: (String) -> Unit, hint: String, type: KeyboardType = KeyboardType.Text, lines: Int = 1) {
    val c = Rs.colors
    BasicTextField(
        value, onChange, singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else 14,
        textStyle = Rs.type.body.copy(color = c.text, fontSize = 16.sp, lineHeight = 23.sp), cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, keyboardType = type, imeAction = if (lines == 1) ImeAction.Next else ImeAction.Default),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(14.dp)).background(c.surface).padding(horizontal = 15.dp, vertical = 13.dp), contentAlignment = if (lines == 1) Alignment.CenterStart else Alignment.TopStart) {
                if (value.isEmpty()) RsText(hint, Rs.type.body.copy(fontSize = 16.sp, lineHeight = 23.sp), c.textDim.copy(alpha = 0.7f), maxLines = 1)
                inner()
            }
        },
    )
}

/** Wörter als Kärtchen: „×“ entfernt, das Feld am Ende fügt hinzu (Eingabetaste, Komma oder „+“) */
@Composable
private fun Words(l: List<String>, what: String, onChange: (List<String>) -> Unit) {
    val c = Rs.colors
    var next by remember { mutableStateOf("") }
    fun add(t: String) { val w = t.trim().trim(','); next = ""; if (w.isNotEmpty() && l.none { it.equals(w, true) }) onChange(l + w) }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        l.forEach { w ->
            Row(Modifier.height(38.dp).clip(CircleShape).background(c.surface2).padding(start = 14.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                RsText(w, Rs.type.body.copy(fontSize = 15.sp, lineHeight = 19.sp), c.text, Modifier.weight(1f, fill = false), maxLines = 1)
                Box(Modifier.padding(start = 3.dp).size(28.dp).clip(CircleShape).rsPressable { onChange(l - w) }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "$w entfernen", tint = c.textDim, modifier = Modifier.size(16.dp)) }
            }
        }
        BasicTextField(
            next, { v -> if (v.endsWith(',')) add(v) else next = v }, singleLine = true, textStyle = Rs.type.body.copy(color = c.text, fontSize = 15.sp), cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add(next) }), modifier = Modifier.width(176.dp),
            decorationBox = { inner ->
                Row(Modifier.height(38.dp).clip(CircleShape).background(c.surface).padding(start = 14.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { if (next.isEmpty()) RsText("$what dazu", Rs.type.body.copy(fontSize = 15.sp), c.textDim, maxLines = 1); inner() }
                    Box(Modifier.size(28.dp).clip(CircleShape).rsPressable { add(next) }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "$what hinzufügen", tint = if (next.isBlank()) c.textDim else c.accentText, modifier = Modifier.size(18.dp)) }
                }
            },
        )
    }
}

/** Vorschläge aus dem Netz als Raster, mit Größe und Sprache – ein Tipp übernimmt das Bild sofort */
@Composable
private fun ImagePicker(p: PickState, item: MetaItem, onClose: () -> Unit, onUse: (ImageOffer) -> Unit, onRemove: () -> Unit) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    val name = slotName(p.type, item.kind)
    val ratio = ratio(p.type, item.kind)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).rsPressable(onClose), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.sheetBox(1080.dp).fillMaxWidth().clip(sheetShape()).background(c.surface).rsPressable {}.padding(top = 18.dp, bottom = 14.dp)) {
            Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    RsText("$name wählen", Rs.type.sectionTitle.copy(fontSize = 20.sp), c.text)
                    RsText("Ein Tipp übernimmt es sofort.", Rs.type.body.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim)
                }
                // ein Titel ohne Poster sähe überall kaputt aus: dort nur tauschen
                if (p.type != "Primary" && item.images.any { it.type == p.type && it.url != null }) { SmallButton(if (p.busy == "weg") "Entfernt …" else "Entfernen", onClick = onRemove); Spacer(Modifier.width(8.dp)) }
                SmallButton("Schließen", onClick = onClose)
            }
            Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(at.romeserver.nativ.platform.screenDp().height * if (wide) 0.66f else 0.62f)) {
                when {
                    p.err != null -> RsText(p.err, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(18.dp), maxLines = 3)
                    p.offers == null -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(30.dp), color = c.accent, strokeWidth = 3.dp)
                    p.offers.isEmpty() -> RsText("Dafür gibt es im Netz keine Bilder. Stimmt die Zuordnung (IMDb, TMDB, TVDB)?", Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(18.dp), maxLines = 3)
                    else -> LazyVerticalGrid(
                        GridCells.Adaptive(cell(ratio, wide)), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) { items(p.offers, key = { it.url }) { o -> Offer(o, p, item.kind, ratio) { if (p.busy == null) onUse(o) } } }
                }
            }
        }
    }
}

private fun cell(ratio: Float, wide: Boolean): Dp = if (ratio < 1f) (if (wide) 150.dp else 104.dp) else (if (wide) 236.dp else 156.dp)

@Composable
private fun Offer(o: ImageOffer, p: PickState, kind: String, ratio: Float, onClick: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.rsPressable(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(10.dp)).background(c.surface2), contentAlignment = Alignment.Center) {
            if (p.type == "Logo") coil3.compose.AsyncImage(o.preview, null, Modifier.fillMaxSize().padding(12.dp), contentScale = ContentScale.Fit) else RsImage(o.preview, Modifier.fillMaxSize())
            if (p.busy == o.url) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp), color = Color.White, strokeWidth = 2.5.dp) }
        }
        RsText(if (o.w > 0) "${o.w} × ${o.h}" else "Größe unbekannt", Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold), if (small(p.type, kind, o.w)) Warn else c.text, Modifier.padding(top = 5.dp), maxLines = 1)
        val lang = o.lang?.let { runCatching { java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale.GERMAN) }.getOrNull() }
        RsText(listOfNotNull(lang ?: if (p.type == "Logo" || kind == "Episode") null else "ohne Text", o.source.replace("TheMovieDb", "TMDB").ifBlank { null }).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 12.sp, lineHeight = 15.sp), c.textDim, maxLines = 1)
    }
}
