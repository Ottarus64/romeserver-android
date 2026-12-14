package at.romeserver.nativ.feature.requests

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.Meta
import at.romeserver.nativ.data.PersonCard
import at.romeserver.nativ.data.RsOk
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.data.SeerrOptions
import at.romeserver.nativ.data.SeerrServer
import at.romeserver.nativ.data.SeerrTitle
import at.romeserver.nativ.design.ExpandableText
import at.romeserver.nativ.design.MetaRow
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.detail.CastRow
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * Anfragen-Blatt eines Seerr-Titels (wie in der bisherigen App: Blatt von unten). Oben Bild, Poster und Angaben, dann
 * Bewertungen und Text; bei Serien die Staffeln zum Ankreuzen (vorausgewählt: alles, was noch fehlt). Darunter 4K,
 * „Erweitert“ (Server, Profil, Ordner, Sprache, Tags, für wen), Kontingent, bisherige Anfragen (Verwalter: genehmigen,
 * ablehnen, löschen), Sonarr/Radarr, Infos, Besetzung, Empfehlungen. Unten fest der Knopf „Anfragen“.
 */

@Immutable
data class SeerrRef(val art: String, val tmdb: Int, val titel: String, val poster: String? = null, val hinter: String? = null, val status: String = "")

fun SeerrItem.ref() = SeerrRef(art, tmdb, titel, poster, hinter, status)

@Immutable
data class AdvUi(
    val open: Boolean = false, val opts: SeerrOptions? = null, val err: String? = null,
    val server: Int? = null, val profil: Int? = null, val ordner: String? = null, val sprache: Int? = null, val tags: Set<Int> = emptySet(), val fuer: Int? = null,
)

@Immutable
data class SeerrUi(
    val ref: SeerrRef? = null,
    val d: SeerrTitle? = null,
    val err: String? = null,
    val sel: Set<Int> = emptySet(),
    val k4: Boolean = false,
    val similar: List<SeerrItem> = emptyList(),
    val busy: Boolean = false,
    /** nach dem Anfragen: „wartet“ oder „genehmigt“ */
    val done: String? = null,
    val msg: String? = null,
    val adv: AdvUi = AdvUi(),
    /** es gibt einen vorigen Titel im Blatt (Empfehlung angetippt) → Zurück-Pfeil */
    val canBack: Boolean = false,
)

/** Zustand und Aktionen des Blatts (lebt in Root) */
class SeerrSheetState(private val graph: AppGraph) {
    var ui by mutableStateOf(SeerrUi())
        private set
    val isOpen get() = ui.ref != null
    private val stack = ArrayList<SeerrRef>()
    private var gen = 0

    fun open(r: SeerrRef) { stack.clear(); show(r) }

    /** Empfehlung im Blatt: der bisherige Titel bleibt im Verlauf (Zurück führt dorthin) */
    fun push(r: SeerrRef) { ui.ref?.let { stack += it }; show(r) }

    fun back(): Boolean {
        val prev = stack.removeLastOrNull() ?: return false
        show(prev)
        return true
    }

    fun close() { stack.clear(); ui = SeerrUi(); gen++ }

    private fun show(r: SeerrRef) {
        val g = ++gen
        val path = "/seerr/titel/${if (r.art == "serie") "serie" else "film"}/${r.tmdb}"
        val cached = graph.rs.peek<SeerrTitle>(path)?.takeIf { it.second < 30_000 }?.first
        ui = SeerrUi(ref = r, d = cached, canBack = stack.isNotEmpty()).let { if (cached != null) it.copy(sel = preselect(cached, false)) else it }
        graph.scope.launch {
            runCatching { graph.rs.get<SeerrTitle>(path) }
                .onSuccess { d -> if (g == gen) ui = ui.copy(d = d, err = null, sel = if (ui.d == null) preselect(d, ui.k4) else ui.sel) }
                .onFailure { e -> if (g == gen && ui.d == null) ui = ui.copy(err = e.message ?: "Seerr antwortet gerade nicht") }
        }
        graph.scope.launch {
            val l = runCatching { graph.rs.get<SeerrList>("/seerr/aehnlich/${if (r.art == "serie") "serie" else "film"}/${r.tmdb}?typ=empfehlung") }.getOrNull()
            if (g == gen) ui = ui.copy(similar = l?.ergebnisse.orEmpty().filter { it.poster != null }.take(20))
        }
    }

    /** vorausgewählt: alle Staffeln, die es noch nicht gibt und die nicht angefragt sind */
    private fun preselect(d: SeerrTitle, k4: Boolean): Set<Int> =
        d.staffeln.orEmpty().filter { (if (k4) it.st4k else it.st).isEmpty() }.map { it.nr }.toSet()

    fun toggle(nr: Int) { ui = ui.copy(sel = if (nr in ui.sel) ui.sel - nr else ui.sel + nr) }

    fun toggleAll() {
        val d = ui.d ?: return
        val free = preselect(d, ui.k4)
        ui = ui.copy(sel = if (ui.sel.containsAll(free) && free.isNotEmpty()) emptySet() else free)
    }

    fun set4k(on: Boolean) {
        val d = ui.d ?: return
        ui = ui.copy(k4 = on, sel = preselect(d, on), adv = ui.adv.copy(opts = null, server = null, profil = null, ordner = null, sprache = null, tags = emptySet()))
        if (ui.adv.open) loadOptions()
    }

    fun toggleAdvanced() {
        ui = ui.copy(adv = ui.adv.copy(open = !ui.adv.open))
        if (ui.adv.open && ui.adv.opts == null) loadOptions()
    }

    private fun loadOptions() {
        val r = ui.ref ?: return
        val g = gen
        graph.scope.launch {
            runCatching { graph.rs.get<SeerrOptions>("/seerr/optionen?art=${r.art}&vierk=${if (ui.k4) 1 else 0}") }
                .onSuccess { o ->
                    if (g != gen) return@onSuccess
                    val s = o.server.firstOrNull { it.standard } ?: o.server.firstOrNull()
                    ui = ui.copy(adv = ui.adv.copy(opts = o, err = null, server = s?.id, profil = s?.profil, ordner = s?.ordner, sprache = s?.sprache, tags = s?.standardTags.orEmpty().toSet()))
                }
                .onFailure { e -> if (g == gen) ui = ui.copy(adv = ui.adv.copy(err = e.message)) }
        }
    }

    fun setAdv(a: AdvUi) { ui = ui.copy(adv = a) }

    fun send(onDone: () -> Unit = {}) {
        val r = ui.ref ?: return
        val d = ui.d ?: return
        if (ui.busy) return
        val a = ui.adv
        val body = buildMap<String, Any?> {
            put("art", r.art); put("tmdb", r.tmdb); put("vierk", ui.k4)
            if (r.art == "serie") put("staffeln", ui.sel.sorted())
            if (a.opts != null && d.darf.erweitert) {
                a.server?.let { put("server", it) }; a.profil?.let { put("profil", it) }; a.ordner?.let { put("ordner", it) }
                a.sprache?.let { put("sprache", it) }; put("tags", a.tags.toList())
            }
            a.fuer?.let { put("fuer", it) }
        }
        ui = ui.copy(busy = true, msg = null)
        val g = gen
        graph.scope.launch {
            runCatching { graph.rs.send<RsOk>("POST", "/seerr/anfrage", body) }
                .onSuccess { o ->
                    graph.rs.dirty()
                    if (g == gen) { ui = ui.copy(busy = false, done = o.status ?: "wartet"); reload() }
                    onDone()
                }
                .onFailure { e -> if (g == gen) ui = ui.copy(busy = false, msg = e.message ?: "Anfrage nicht möglich") }
        }
    }

    private fun reload() {
        val r = ui.ref ?: return
        val g = gen
        graph.scope.launch {
            runCatching { graph.rs.get<SeerrTitle>("/seerr/titel/${if (r.art == "serie") "serie" else "film"}/${r.tmdb}") }
                .onSuccess { d -> if (g == gen) ui = ui.copy(d = d, sel = preselect(d, ui.k4)) }
        }
    }

    /** Verwalter: genehmigen/ablehnen; löschen (auch die eigene, solange sie wartet) */
    fun manage(id: Int, what: String) {
        val g = gen
        graph.scope.launch {
            runCatching {
                if (what == "loeschen") graph.rs.raw("DELETE", "/anfragen/$id") else graph.rs.raw("POST", "/anfragen/$id/$what")
            }.onSuccess { graph.rs.dirty(); if (g == gen) reload() }
                .onFailure { e -> if (g == gen) ui = ui.copy(msg = e.message) }
        }
    }

    /** Sonarr/Radarr gleich suchen lassen */
    fun arrSearch() {
        val d = ui.d ?: return
        graph.scope.launch {
            runCatching { graph.rs.send<RsOk>("POST", "/arr/suchen", mapOf("art" to d.art, "tmdb" to d.tmdb, "tvdb" to d.tvdb, "imdb" to d.imdb)) }
                .onSuccess { ui = ui.copy(msg = "Suche gestartet") }
                .onFailure { e -> ui = ui.copy(msg = e.message) }
        }
    }

    fun report(typ: Int, text: String, done: (String?) -> Unit) {
        val d = ui.d ?: return
        graph.scope.launch {
            runCatching { graph.rs.send<RsOk>("POST", "/seerr/problem", mapOf("medienId" to d.medienId, "typ" to typ, "text" to text)) }
                .onSuccess { done(null) }
                .onFailure { e -> done(e.message ?: "Melden nicht möglich") }
        }
    }

    fun clearMsg() { ui = ui.copy(msg = null) }
}

/** Was der Knopf unten sagt (und ob er geht) */
private fun footer(ui: SeerrUi): Pair<String, Boolean> {
    val d = ui.d ?: return "Anfragen" to false
    if (ui.done != null) return (if (ui.done == "genehmigt") "Angefragt · wird geladen" else "Angefragt") to false
    if (!d.verknuepft) return "Nicht mit Seerr verbunden" to false
    if (!d.darf.anfragen) return "Anfragen nicht freigegeben" to false
    val st = if (ui.k4) d.status4k else d.status
    if (d.art == "serie") {
        val free = d.staffeln.orEmpty().filter { (if (ui.k4) it.st4k else it.st).isEmpty() }
        if (free.isEmpty()) return (seerrDone(st) ?: "Alles angefragt") to false
        val n = ui.sel.size
        return when {
            n == 0 -> "Staffeln auswählen" to false
            n == free.size && n > 1 -> (if (ui.k4) "Alle in 4K anfragen" else "Alle Staffeln anfragen") to true
            n == 1 -> "Staffel ${ui.sel.first()} anfragen" to true
            else -> "$n Staffeln anfragen" to true
        }
    }
    if (st.isNotEmpty()) return (seerrDone(st) ?: "Angefragt") to false
    return (if (ui.k4) "In 4K anfragen" else "Anfragen") to true
}

private fun seerrDone(st: String) = when (st) {
    "verfuegbar" -> "Schon verfügbar"
    "teilweise" -> "Teilweise verfügbar"
    "laedt" -> "Wird geladen"
    "wartet" -> "Angefragt"
    "gesperrt" -> "Gesperrt"
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeerrSheetContent(
    ui: SeerrUi,
    onClose: () -> Unit,
    onBack: () -> Unit,
    onToggle: (Int) -> Unit,
    onToggleAll: () -> Unit,
    on4k: (Boolean) -> Unit,
    onAdvanced: () -> Unit,
    onAdv: (AdvUi) -> Unit,
    onSend: () -> Unit,
    onManage: (Int, String) -> Unit,
    onArrSearch: () -> Unit,
    onReport: () -> Unit,
    onOpenLibrary: (String) -> Unit,
    onSimilar: (SeerrItem) -> Unit,
    onLink: (String) -> Unit,
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scroll = rememberScrollState()
    val drop = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val r = ui.ref ?: return
    val d = ui.d
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp - top - 10.dp)
                .graphicsLayer { translationY = drop.value }
                .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape).background(c.bg)
                .border(1.dp, Color.White.copy(alpha = 0.06f), shape)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var dy = 0f
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                            if (!ch.pressed || ch.isConsumed) return@awaitEachGesture
                            dy += ch.positionChange().y
                            if (dy > 10.dp.toPx() && scroll.value == 0) break
                            if (abs(dy) > 10.dp.toPx() || abs(ch.positionChange().x) > 14.dp.toPx()) return@awaitEachGesture
                        }
                        var total = dy
                        verticalDrag(down.id) { ch -> total += ch.positionChange().y; ch.consume(); scope.launch { drop.snapTo(total.coerceAtLeast(0f)) } }
                        if (total > with(density) { 110.dp.toPx() }) onClose()
                        else scope.launch { drop.animateTo(0f, tween(240, easing = RsMotion.standard)) }
                    }
                },
        ) {
            Box(Modifier.weight(1f, fill = false)) {
                Column(Modifier.verticalScroll(scroll).animateContentSize(tween(240, easing = RsMotion.standard))) {
                    // Kopf: Bild, darauf Poster, Titel und Angaben
                    Box(Modifier.fillMaxWidth().height(236.dp)) {
                        RsImage(d?.hinterGross ?: d?.hinter ?: r.hinter, Modifier.fillMaxSize(), ground = false)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to c.bg.copy(alpha = 0.35f), 0.35f to Color.Transparent, 0.75f to c.bg.copy(alpha = 0.85f), 1f to c.bg)))
                        // Griff und Knöpfe über dem Bild
                        Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.5f)))
                        }
                        if (ui.canBack) SmallRound(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", Modifier.align(Alignment.TopStart).padding(12.dp), onBack)
                        SmallRound(Icons.Rounded.Close, "Schließen", Modifier.align(Alignment.TopEnd).padding(12.dp), onClose)
                        Row(Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp), verticalAlignment = Alignment.Bottom) {
                            Box(Modifier.width(96.dp).aspectRatio(2f / 3f).shadow(12.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).background(c.surface)) {
                                RsImage(d?.poster ?: r.poster, Modifier.fillMaxSize())
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f).padding(bottom = 2.dp)) {
                                RsText(d?.titel ?: r.titel, Rs.type.sectionTitle.copy(fontSize = 22.sp, lineHeight = 26.sp), Color.White, maxLines = 3)
                                val meta = listOfNotNull(
                                    if (r.art == "serie") "Serie" else "Film", d?.jahr ?: null,
                                    d?.laufzeit?.let { m -> if (r.art == "serie") "$m Min/Folge" else if (m >= 60) "${m / 60} Std ${m % 60} Min" else "$m Min" },
                                    d?.fsk,
                                ).joinToString(" · ")
                                RsText(meta, Rs.type.body.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 4.dp))
                                val st = d?.let { if (ui.k4) it.status4k else it.status } ?: r.status
                                if (st.isNotEmpty()) StatusPill(st, Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                    Column(Modifier.padding(horizontal = 18.dp)) {
                        if (d == null) {
                            if (ui.err != null) RsText(ui.err, Rs.type.body, c.textDim, Modifier.padding(top = 18.dp), maxLines = 4)
                            else repeat(4) { i -> Box(Modifier.padding(top = if (i == 0) 20.dp else 10.dp).fillMaxWidth(if (i == 3) 0.6f else 1f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(c.surface)) }
                            Spacer(Modifier.height(24.dp))
                        } else {
                            // Bewertungen: TMDB, Rotten Tomatoes, IMDb
                            val rt = d.bewertungen.rt
                            val meta = buildList {
                                d.bewertungen.imdb?.wert?.let { add(Meta.Text("IMDb " + String.format(java.util.Locale.GERMAN, "%.1f", it))) }
                                    ?: d.bewertung?.takeIf { it > 0 }?.let { add(Meta.Stars(it.toFloat())) }
                                rt?.kritik?.let { add(Meta.Critics(it)) }
                                rt?.publikum?.let { add(Meta.Text("Publikum $it %")) }
                            }
                            if (meta.isNotEmpty()) MetaRow(meta, Modifier.padding(top = 16.dp), color = c.text, size = 14.5f)
                            if (d.genres.isNotEmpty()) RsText(d.genres.joinToString(" • "), Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 10.dp), maxLines = 2)
                            // in der Bibliothek: gleich dorthin
                            d.jf?.let { jf ->
                                Row(Modifier.padding(top = 14.dp).height(44.dp).clip(RoundedCornerShape(22.dp)).background(c.button).rsPressable { onOpenLibrary(jf) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = c.text, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(6.dp))
                                    RsText("In der Bibliothek ansehen", Rs.type.button, c.text)
                                }
                            }
                            if (d.tagline.isNotBlank()) RsText(d.tagline, Rs.type.body.copy(fontStyle = FontStyle.Italic, fontSize = 15.sp), c.textDim, Modifier.padding(top = 16.dp), maxLines = 2)
                            if (d.text.isNotBlank()) ExpandableText(d.text, Modifier.padding(top = if (d.tagline.isBlank()) 16.dp else 6.dp), lines = 4)
                            // Staffeln
                            d.staffeln?.takeIf { it.isNotEmpty() }?.let { ss ->
                                val free = ss.filter { (if (ui.k4) it.st4k else it.st).isEmpty() }
                                Row(Modifier.padding(top = 24.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RsText("Staffeln", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text, Modifier.weight(1f))
                                    if (free.size > 1 && d.darf.anfragen && ui.done == null) {
                                        val all = ui.sel.containsAll(free.map { it.nr })
                                        RsText(if (all) "Keine" else "Alle", Rs.type.button, c.accentText, Modifier.clip(RoundedCornerShape(8.dp)).rsPressable(onToggleAll).padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                }
                                ss.forEach { s ->
                                    val st = if (ui.k4) s.st4k else s.st
                                    val can = st.isEmpty() && d.darf.anfragen && d.verknuepft && ui.done == null
                                    val on = s.nr in ui.sel
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).rsPressable { if (can) onToggle(s.nr) }.padding(vertical = 9.dp, horizontal = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(Modifier.width(38.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(5.dp)).background(c.surface)) { RsImage(s.poster, Modifier.fillMaxSize()) }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            RsText(s.name, Rs.type.button.copy(fontSize = 15.5.sp), c.text)
                                            RsText(listOfNotNull(if (s.folgen > 0) "${s.folgen} Folgen" else null, s.jahr).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
                                        }
                                        if (st.isNotEmpty()) StatusPill(st)
                                        else Check(on, enabled = can)
                                    }
                                }
                            }
                            // 4K und Erweitert
                            if (d.darf.vierk || d.darf.erweitert) Spacer(Modifier.height(14.dp))
                            if (d.darf.vierk && ui.done == null) {
                                ToggleLine("In 4K anfragen", "Eigene 4K-Fassung – getrennt von der normalen", ui.k4) { on4k(!ui.k4) }
                            }
                            if (d.darf.erweitert && ui.done == null) {
                                Row(
                                    Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(c.surface).rsPressable(onAdvanced).padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        RsText("Erweitert", Rs.type.button.copy(fontSize = 15.5.sp), c.text)
                                        RsText("Server, Qualität, Speicherort, Tags" + if (d.darf.admin) ", für wen" else "", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
                                    }
                                    val rot by animateFloatAsState(if (ui.adv.open) 180f else 0f, tween(220), label = "pfeil")
                                    Icon(Icons.Rounded.ExpandMore, null, tint = c.textDim, modifier = Modifier.graphicsLayer { rotationZ = rot })
                                }
                                AnimatedVisibility(ui.adv.open, enter = expandVertically(tween(240)) + fadeIn(tween(200)), exit = shrinkVertically(tween(200)) + fadeOut(tween(150))) {
                                    Advanced(ui.adv, onAdv)
                                }
                            }
                            d.kontingent?.let { k ->
                                RsText(
                                    "Noch ${k.rest} von ${k.limit} Anfragen" + (k.tage?.let { " in $it Tagen" } ?: ""),
                                    Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(top = 12.dp),
                                )
                            }
                            if (d.auto && ui.done == null && d.darf.anfragen) RsText("Wird ohne Freigabe gleich geladen", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(top = 4.dp))
                            // bisherige Anfragen
                            if (d.anfragen.isNotEmpty()) {
                                RsText("Anfragen", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text, Modifier.padding(top = 26.dp, bottom = 6.dp))
                                d.anfragen.forEach { q ->
                                    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                RsText(if (q.eigen) "Deine Anfrage" else q.von.ifBlank { "Anfrage" }, Rs.type.button.copy(fontSize = 15.sp), c.text)
                                                RsText(
                                                    listOfNotNull(ago(q.wann), q.staffeln.takeIf { it.isNotEmpty() }?.let { seasonsText(it) }, if (q.vierk) "4K" else null).joinToString(" · "),
                                                    Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim,
                                                )
                                            }
                                            StatusPill(q.status, text = when (q.status) { "fertig" -> "Erledigt"; "wartet" -> "Wartet"; else -> null })
                                        }
                                        if (q.darfEntscheiden || q.darfLoeschen) {
                                            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (q.darfEntscheiden) {
                                                    SmallButton("Genehmigen", primary = true) { onManage(q.id, "genehmigen") }
                                                    SmallButton("Ablehnen") { onManage(q.id, "ablehnen") }
                                                }
                                                if (q.darfLoeschen) SmallButton(if (q.eigen && !q.darfEntscheiden) "Zurückziehen" else "Löschen") { onManage(q.id, "loeschen") }
                                            }
                                        }
                                    }
                                }
                            }
                            // Sonarr/Radarr
                            d.arr?.let { a ->
                                Row(Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(14.dp)).background(c.surface).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        RsText(if (a.dienst == "sonarr") "Sonarr" else "Radarr", Rs.type.button.copy(fontSize = 15.sp), c.text)
                                        RsText(
                                            listOfNotNull(if (a.vorhanden) "Dateien vorhanden" else "Noch keine Datei", a.fehlend?.takeIf { it > 0 }?.let { "$it Folgen fehlen" }, if (a.ueberwacht) "überwacht" else "nicht überwacht").joinToString(" · "),
                                            Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, maxLines = 2,
                                        )
                                    }
                                    if (a.suchen) SmallButton("Suchen", icon = Icons.Rounded.Search) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onArrSearch() }
                                    a.link?.let { l -> Spacer(Modifier.width(8.dp)); SmallButton("Öffnen") { onLink(l) } }
                                }
                            }
                            // Infos
                            val info = buildList {
                                d.zustand?.let { add("Status" to it) }
                                if (d.regie.isNotEmpty()) add((if (r.art == "serie") "Erfunden von" else "Regie") to d.regie.joinToString(", "))
                                if (d.studio.isNotEmpty()) add((if (r.art == "serie") "Sender" else "Studio") to d.studio.joinToString(", "))
                                d.erschienen?.let { add((if (r.art == "serie") "Erste Folge" else "Erschienen") to dayDe(it)) }
                                d.kino?.let { add("Im Kino" to dayDe(it)) }
                                d.digital?.let { add("Digital" to dayDe(it)) }
                                d.naechste?.datum?.let { add("Nächste Folge" to (dayDe(it) + (if (d.naechste.s != null && d.naechste.e != null) " · S${d.naechste.s}:E${d.naechste.e}" else ""))) }
                                d.folgen?.let { add("Folgen" to it.toString()) }
                            }
                            if (info.isNotEmpty()) {
                                Column(Modifier.fillMaxWidth().padding(top = 22.dp).clip(RoundedCornerShape(14.dp)).background(c.surface).padding(horizontal = 14.dp, vertical = 6.dp)) {
                                    info.forEachIndexed { i, (k, v) ->
                                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.05f)))
                                        Row(Modifier.padding(vertical = 9.dp)) {
                                            RsText(k, Rs.type.body.copy(fontSize = 13.5.sp), c.textDim, Modifier.width(118.dp))
                                            RsText(v, Rs.type.body.copy(fontSize = 14.5.sp), c.text, Modifier.weight(1f), maxLines = 3)
                                        }
                                    }
                                }
                            }
                            if (d.anbieter.isNotEmpty()) {
                                RsText("Läuft bei", Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), c.textDim, Modifier.padding(top = 18.dp, bottom = 8.dp))
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    d.anbieter.forEach { p -> Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(c.surface)) { RsImage(p.logo, Modifier.fillMaxSize()) } }
                                }
                            }
                            // Trailer · Problem melden
                            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                d.trailer?.let { t -> SmallButton("Trailer", icon = Icons.Rounded.Movie) { onLink(t) } }
                                if (d.darf.melden) SmallButton("Problem melden", icon = Icons.Rounded.Flag, onClick = onReport)
                            }
                        }
                    }
                    if (d != null) {
                        Spacer(Modifier.height(24.dp))
                        CastRow("Besetzung", d.besetzung.map { PersonCard(it.id.toString(), it.name, it.rolle.ifBlank { null }, it.bild) }) {}
                        Shelf("Empfehlungen", ui.similar, key = { it.art + it.tmdb }) { x -> SeerrCard(x, 124.dp, showKind = false) { onSimilar(x) } }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
            // unten fest: Anfragen
            Column(Modifier.fillMaxWidth().background(c.bg).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = bottom + 14.dp)) {
                ui.msg?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(bottom = 8.dp), maxLines = 3) }
                val (label, ok) = footer(ui)
                val doneCol = ui.done != null
                Row(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (ok) c.accentFill else if (doneCol) Color(0xFF4CC38A).copy(alpha = 0.18f) else c.button)
                        .graphicsLayer { alpha = if (ui.busy) 0.6f else 1f }
                        .rsPressable { if (ok && !ui.busy) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onSend() } },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (doneCol) Icons.Rounded.Check else Icons.Rounded.Add, null, tint = if (ok) Color.White else if (doneCol) Color(0xFF4CC38A) else c.textDim, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    RsText(label, Rs.type.button.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), if (ok) Color.White else if (doneCol) Color(0xFF4CC38A) else c.textDim)
                }
            }
        }
    }
}

private fun dayDe(iso: String): String = runCatching {
    val d = java.time.LocalDate.parse(iso.take(10))
    d.format(java.time.format.DateTimeFormatter.ofPattern("d. MMMM yyyy", java.util.Locale.GERMAN))
}.getOrDefault(iso)

@Composable
private fun SmallRound(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).rsPressable(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SmallButton(label: String, primary: Boolean = false, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val c = Rs.colors
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (primary) c.accentFill else c.button).rsPressable(onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = if (primary) Color.White else c.text, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)) }
        RsText(label, Rs.type.button.copy(fontSize = 14.sp), if (primary) Color.White else c.text)
    }
}

@Composable
private fun Check(on: Boolean, enabled: Boolean) {
    val c = Rs.colors
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(if (on) c.accentFill else Color.Transparent)
            .border(2.dp, if (on) c.accentFill else Color.White.copy(alpha = if (enabled) 0.35f else 0.15f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(17.dp)) }
}

@Composable
fun ToggleLine(title: String, sub: String?, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(c.surface).rsPressable(onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            RsText(title, Rs.type.button.copy(fontSize = 15.5.sp), c.text)
            if (sub != null) RsText(sub, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, maxLines = 2)
        }
        Spacer(Modifier.width(10.dp))
        val x by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "an")
        Box(Modifier.width(46.dp).height(28.dp).clip(CircleShape).background(androidx.compose.ui.graphics.lerp(Color(0xFF4A4C55), c.accentFill, x))) {
            Box(Modifier.padding(start = 3.dp + 18.dp * x, top = 3.dp).size(22.dp).clip(CircleShape).background(Color.White))
        }
    }
}

/** Erweitert: je Angabe eine Zeile mit Auswahl-Chips (seitlich scrollbar) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Advanced(a: AdvUi, onAdv: (AdvUi) -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val o = a.opts
        if (o == null) {
            RsText(a.err ?: "Lädt …", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(vertical = 10.dp), maxLines = 3)
            return@Column
        }
        val srv: SeerrServer? = o.server.firstOrNull { it.id == a.server }
        if (o.server.size > 1) PickRow("Server", o.server.map { it.id to it.name }, a.server) { id ->
            val s = o.server.first { it.id == id }
            onAdv(a.copy(server = id, profil = s.profil, ordner = s.ordner, sprache = s.sprache, tags = s.standardTags.toSet()))
        }
        if (srv != null) {
            PickRow("Qualität", srv.profile.map { it.id to it.name }, a.profil) { onAdv(a.copy(profil = it)) }
            PickRow("Speicherort", srv.ordnerListe.mapIndexed { i, f -> i to (f.pfad + (f.frei?.let { b -> " · " + freeText(b) } ?: "")) }, srv.ordnerListe.indexOfFirst { it.pfad == a.ordner }.takeIf { it >= 0 }) { i ->
                onAdv(a.copy(ordner = srv.ordnerListe[i].pfad))
            }
            srv.sprachen?.takeIf { it.isNotEmpty() }?.let { l -> PickRow("Sprache", l.map { it.id to it.name }, a.sprache) { onAdv(a.copy(sprache = it)) } }
            if (srv.tags.isNotEmpty()) {
                RsText("Tags", Rs.type.cardSub.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold), c.textDim, Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    srv.tags.forEach { t -> MiniChip(t.name, t.id in a.tags) { onAdv(a.copy(tags = if (t.id in a.tags) a.tags - t.id else a.tags + t.id)) } }
                }
            }
        }
        o.personen?.takeIf { it.isNotEmpty() }?.let { ps -> PickRow("Für", listOf(-1 to "Mich") + ps.map { it.id to it.name }, a.fuer ?: -1) { onAdv(a.copy(fuer = it.takeIf { v -> v >= 0 })) } }
    }
}

private fun freeText(b: Long): String = if (b >= 1_000_000_000_000L) String.format(java.util.Locale.GERMAN, "%.1f TB frei", b / 1e12) else "${b / 1_000_000_000} GB frei"

@Composable
private fun PickRow(label: String, opts: List<Pair<Int, String>>, cur: Int?, onPick: (Int) -> Unit) {
    if (opts.isEmpty()) return
    val c = Rs.colors
    RsText(label, Rs.type.cardSub.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold), c.textDim, Modifier.padding(top = 12.dp, bottom = 6.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opts.forEach { (id, name) -> MiniChip(name, id == cur) { onPick(id) } }
    }
}

@Composable
fun MiniChip(label: String, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Box(
        Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(if (on) c.accent.copy(alpha = 0.2f) else c.button).rsPressable(onClick).padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) { RsText(label, Rs.type.button.copy(fontSize = 13.5.sp), if (on) c.accentText else c.textDim) }
}

/** Problem melden: Art und Beschreibung – ein kleines Fenster in der Mitte */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportDialog(title: String, onSend: (Int, String) -> Unit, onDismiss: () -> Unit, busy: Boolean, error: String?) {
    val c = Rs.colors
    var typ by remember { mutableStateOf(1) }
    var text by remember { mutableStateOf("") }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).rsPressable(onDismiss).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).rsPressable {}.padding(20.dp)) {
            RsText("Problem melden", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text)
            RsText(title, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 2.dp, bottom = 14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "Bild", 2 to "Ton", 3 to "Untertitel", 4 to "Sonstiges").forEach { (k, l) -> MiniChip(l, typ == k) { typ = k } }
            }
            Box(Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(12.dp)).background(c.bg).padding(12.dp)) {
                if (text.isEmpty()) RsText("Was stimmt nicht?", Rs.type.body, c.textDim)
                BasicTextField(text, { text = it }, textStyle = TextStyle(fontSize = 15.sp, color = c.text), cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth())
            }
            error?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp), Color(0xFFE5484D), Modifier.padding(top = 8.dp), maxLines = 3) }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Abbrechen", onClick = onDismiss)
                SmallButton(if (busy) "Wird gesendet …" else "Senden", primary = true) { if (!busy) onSend(typ, text) }
            }
        }
    }
}

