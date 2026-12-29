package at.romeserver.nativ.feature.requests

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.DlEntry
import at.romeserver.nativ.data.RsDownloads
import at.romeserver.nativ.data.RsMe
import at.romeserver.nativ.data.RsRequest
import at.romeserver.nativ.data.RsRequests
import at.romeserver.nativ.data.folgenCode
import at.romeserver.nativ.design.CardMenu
import at.romeserver.nativ.design.LocalCardMenu
import at.romeserver.nativ.design.MenuAction
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.Status
import at.romeserver.nativ.design.pageListState
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.design.wheel
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/*
 * Anfragen und Downloads auf einer Seite: Für den, der wartet, ist es dasselbe – ein Titel ist auf dem Weg. Jeder steht
 * deshalb nur einmal da, mit einem Satz, was gerade passiert. Alles, was man selten braucht (Größe, wer, Pause, Löschen),
 * liegt im Menü hinter den drei Punkten.
 */

/** Name der gemeinsamen Seite – steht nur hier */
const val WAY = "Meine Anfragen"

enum class WayPart(val label: String) { NEED("Braucht dich"), LOAD("Lädt gerade"), SOON("Kommt noch"), DONE("Fertig") }
enum class WayTone { PLAIN, WARN, BAD }

/** ein Titel auf dem Weg: seine Anfrage(n) und seine Downloads zusammen */
@Immutable
data class WayItem(
    val key: String, val part: WayPart, val title: String, val sub: String?, val text: String, val tone: WayTone = WayTone.PLAIN,
    val poster: String? = null, val hinter: String? = null, val art: String = "film", val tmdb: Int? = null,
    /** 0–1; null = kein Balken */
    val progress: Float? = null, val req: RsRequest? = null, val dls: List<DlEntry> = emptyList(), val wann: Long = 0,
    val decide: Boolean = false, val retry: Boolean = false,
)

/**
 * Führt Anfragen und Downloads zusammen (über die TMDB-Nummer). [manage]: darf entscheiden, [steer]: darf Downloads steuern –
 * wer nichts tun kann, sieht Probleme nicht unter „Braucht dich“.
 */
internal fun way(open: List<RsRequest>, done: List<RsRequest>, d: RsDownloads?, manage: Boolean, steer: Boolean): List<WayItem> {
    val out = ArrayList<WayItem>()
    val all = (open + done).distinctBy { it.id }
    val byTitle = all.filter { it.tmdb != null }.groupBy { it.art + it.tmdb }
    val used = HashSet<Int>()

    // 1 · was wirklich lädt; Folgen derselben Serie sind ein Titel
    fun groups(l: List<DlEntry>) = l.distinctBy { it.id }.groupBy { if (it.tmdb != null) it.art + it.tmdb else "x" + it.id }
    groups(d?.eintraege.orEmpty()).forEach { (k, l) ->
        // was noch auf eine Entscheidung wartet (z. B. eine weitere Staffel), bleibt eine eigene Zeile
        val rs = byTitle[k].orEmpty().filter { it.status != "wartet" }.also { r -> r.forEach { used += it.id } }
        val r = rs.firstOrNull { it.status == "laedt" } ?: rs.firstOrNull { it.status !in DONE } ?: rs.firstOrNull()
        val e = l.first()
        val bad = l.firstOrNull { it.zustand == "fehler" || it.zustand == "haengt" }
        val sum = l.sumOf { it.groesse }
        val part = if (sum > 0) 1 - l.sumOf { it.rest }.toDouble() / sum else l.map { it.prozent }.average() / 100
        val pct = part.coerceIn(0.0, 1.0)
        val shown = Math.round(pct * 100).toInt().coerceAtMost(99)
        val eta = l.mapNotNull { it.eta }.maxOrNull()?.takeIf { it > 0 }
        val text = when {
            bad != null -> bad.meldung?.takeIf { it.isNotBlank() } ?: "Der Download hängt"
            l.any { it.zustand == "laedt" } -> listOfNotNull("$shown %", eta?.let(::etaText)).joinToString(" · ")
            l.any { it.zustand == "importiert" } -> "Kommt gerade in die Bibliothek"
            l.any { it.zustand == "entpackt" } -> "Wird entpackt"
            l.any { it.zustand == "prueft" } -> "Wird geprüft"
            l.all { it.zustand == "pausiert" } -> "Pausiert" + if (pct > 0.01) " bei $shown %" else ""
            else -> "In der Warteschlange"
        }
        val mine = bad != null && steer
        out += WayItem(
            "t$k", if (mine) WayPart.NEED else WayPart.LOAD, e.titel, if (l.size > 1) "${l.size} Folgen" else folgenCode(e.unter).takeIf { it.isNotBlank() && it != r?.jahr && !it.matches(Regex("\\d{4}")) },
            if (bad != null && !steer) "Es klemmt gerade" else text, if (mine) WayTone.WARN else WayTone.PLAIN, e.poster ?: r?.poster, r?.hinter, if (e.art == "serie") "serie" else "film", e.tmdb,
            if (bad == null) (if (l.any { it.zustand in setOf("entpackt", "prueft", "importiert") } && l.none { it.zustand == "laedt" }) 1f else pct.toFloat().takeIf { it > 0.005f || l.any { e -> e.zustand == "laedt" } }) else null, r, l,
        )
    }

    // 2 · Anfragen ohne laufenden Download
    all.filter { it.id !in used }.forEach { r ->
        val sub = r.staffeln?.takeIf { it.isNotEmpty() }?.let(::seasonsText)
        fun add(part: WayPart, text: String, tone: WayTone = WayTone.PLAIN, bar: Float? = null, decide: Boolean = false, retry: Boolean = false) {
            out += WayItem("r${r.id}", part, r.titel, sub, text, tone, r.poster, r.hinter, r.art, r.tmdb, bar, r, wann = r.wann ?: 0, decide = decide, retry = retry)
        }
        when (r.status) {
            "wartet" -> if (manage) add(WayPart.NEED, listOfNotNull("Angefragt von ${r.von.name}".takeIf { r.von.name.isNotBlank() } ?: "Neue Anfrage", ago(r.wann)).joinToString(" · "), decide = true) else add(WayPart.SOON, "Wartet auf Genehmigung")
            "fehler" -> if (manage) add(WayPart.NEED, "Konnte nicht hinzugefügt werden", WayTone.BAD, retry = true) else add(WayPart.SOON, "Es klemmt gerade")
            "laedt" -> add(WayPart.LOAD, if ((r.prozent ?: 0) >= 100) "Kommt gerade in die Bibliothek" else r.prozent?.let { "$it %" } ?: "Wird geladen", bar = (r.prozent ?: 0) / 100f)
            "demnaechst" -> add(WayPart.SOON, r.erscheint?.let { "Erscheint am " + dateDe(it) } ?: "Erscheint bald")
            "genehmigt" -> add(WayPart.SOON, "Wird gesucht")
            "verfuegbar" -> add(WayPart.DONE, listOfNotNull("In der Bibliothek", ago(r.wann)?.let { "angefragt $it" }).joinToString(" · "))
            "teilweise" -> add(WayPart.DONE, "Zum Teil in der Bibliothek")
            "abgelehnt", "gesperrt" -> add(WayPart.DONE, "Abgelehnt")
        }
    }

    // 3 · zuletzt fertig Geladenes, das nicht schon als Anfrage dasteht
    val there = out.mapNotNull { x -> x.tmdb?.let { x.art + it } }.toHashSet()
    groups(d?.verlauf.orEmpty()).forEach { (k, l) ->
        val e = l.first()
        val t = l.maxOf { it.wann ?: 0 }
        if (e.tmdb != null && k in there) {
            // die Anfrage ist oft Wochen alt, gerade fertig geworden ist sie jetzt
            val i = out.indexOfFirst { it.part == WayPart.DONE && it.art + it.tmdb == k }
            if (i >= 0 && t > out[i].wann) out[i] = out[i].copy(wann = t, text = listOfNotNull("In der Bibliothek", ago(t)).joinToString(" · "), dls = l)
            return@forEach
        }
        val bad = l.all { it.zustand == "fehler" }
        out += WayItem(
            "h$k", WayPart.DONE, e.titel, if (l.size > 1) "${l.size} Folgen" else folgenCode(e.unter).takeIf { it.isNotBlank() && !it.matches(Regex("\\d{4}")) },
            listOfNotNull(if (bad) e.meldung?.takeIf { it.isNotBlank() } ?: "Fehlgeschlagen" else "Geladen", ago(t)).joinToString(" · "), if (bad) WayTone.BAD else WayTone.PLAIN,
            e.poster, null, if (e.art == "serie") "serie" else "film", e.tmdb, dls = l, wann = t,
        )
    }
    // „Kommt noch“: Gesuchtes zuerst, dann nach Erscheinen; „Fertig“: das Neueste zuerst
    return out.distinctBy { it.key }.sortedWith(
        compareBy<WayItem> { it.part }
            .thenBy { if (it.part == WayPart.SOON) it.req?.erscheint ?: 0L else 0L }
            .thenBy { if (it.part == WayPart.DONE) -it.wann else 0L },
    )
}
private val DONE = setOf("verfuegbar", "teilweise", "abgelehnt", "gesperrt", "geloescht")

/** Anfragen für diese Seite: alles Offene auf einmal, Erledigtes erst beim Aufklappen weiter */
@Immutable
data class WayRequests(
    val open: List<RsRequest> = emptyList(), val done: List<RsRequest> = emptyList(), val page: Int = 0, val pages: Int = 1,
    val manage: Boolean = false, val loaded: Boolean = false, val err: String? = null, val busy: Set<Int> = emptySet(), val doneOpen: Boolean = false,
)

class WayViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(
        graph.rs.peek<RsRequests>(RequestsViewModel.REQ)?.first.let { r ->
            WayRequests(r?.eintraege.orEmpty().filter { it.status !in DONE }, r?.eintraege.orEmpty().filter { it.status in DONE }, manage = r?.entscheiden == true, loaded = r != null)
        },
    )
    val state: StateFlow<WayRequests> = _state

    private suspend fun list(filter: String, page: Int = 1) = graph.rs.get<RsRequests>("/anfragen?filter=$filter&seite=$page")

    suspend fun load() {
        if (graph.rs.me.value?.dienste?.seerr == false) { _state.value = _state.value.copy(loaded = true); return }
        val r = coroutineScope { listOf("alle", "wartet", "verarbeitung", "demnaechst").map { f -> async { runCatching { list(f) } } }.awaitAll() }
        val ok = r.mapNotNull { it.getOrNull() }
        val s = _state.value
        if (ok.isEmpty()) { _state.value = s.copy(loaded = true, err = r.first().exceptionOrNull()?.message); return }
        val all = ok.flatMap { it.eintraege }.distinctBy { it.id }
        val fresh = all.map { it.id }.toSet()
        _state.value = s.copy(open = all.filter { it.status !in DONE }, done = all.filter { it.status in DONE } + s.done.filter { it.id !in fresh }, manage = ok.any { it.entscheiden }, loaded = true, err = null)
    }

    private var more = false
    fun more() {
        val s = _state.value
        if (more || s.page >= s.pages || graph.rs.me.value?.dienste?.seerr == false) return
        more = true
        viewModelScope.launch {
            runCatching { list("verfuegbar", s.page + 1) }.onSuccess { r ->
                _state.value = _state.value.let { n -> n.copy(done = (n.done + r.eintraege).distinctBy { it.id }, page = s.page + 1, pages = r.seiten.coerceAtLeast(1)) }
            }
            more = false
        }
    }

    fun toggleDone() { _state.value = _state.value.copy(doneOpen = !_state.value.doneOpen); if (_state.value.doneOpen && _state.value.page == 0) more() }

    fun act(id: Int, what: String) {
        if (id in _state.value.busy) return
        _state.value = _state.value.copy(busy = _state.value.busy + id)
        viewModelScope.launch {
            runCatching { if (what == "loeschen") graph.rs.raw("DELETE", "/anfragen/$id") else graph.rs.raw("POST", "/anfragen/$id/$what") }
                .onSuccess {
                    graph.rs.dirty()
                    if (what == "loeschen") _state.value = _state.value.let { s -> s.copy(open = s.open.filter { it.id != id }, done = s.done.filter { it.id != id }) }
                    load()
                }
                .onFailure { e -> _state.value = _state.value.copy(err = e.message) }
            _state.value = _state.value.copy(busy = _state.value.busy - id)
        }
    }
}

@Composable
fun WayRoute(graph: AppGraph, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit, back: () -> Unit) {
    val dv: DownloadsViewModel = viewModel(factory = viewModelFactory { initializer { DownloadsViewModel(graph) } })
    val rv: WayViewModel = viewModel(factory = viewModelFactory { initializer { WayViewModel(graph) } })
    val d by dv.state.collectAsStateWithLifecycle()
    val r by rv.state.collectAsStateWithLifecycle()
    val platform = at.romeserver.nativ.platform.LocalPlatform.current
    val owner = LocalLifecycleOwner.current
    val dl = d.me.seesDownloads()
    // nachsehen, solange die Seite im Vordergrund ist; ist ein Download weg, gleich auch bei den Anfragen
    LaunchedEffect(owner, dl) { if (dl) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { dv.poll(); delay(dv.interval()) } } }
    val ids = d.d?.eintraege?.map { it.id }?.toSet()
    LaunchedEffect(owner, ids) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { rv.load(); delay(if (dl) 30_000 else 10_000) } } }
    LaunchedEffect(d.flash) { if (d.flash != null) { delay(3500); dv.clearFlash() } }
    val pick = at.romeserver.nativ.platform.LocalPlatformUi.current.rememberFilePicker { files -> if (files.isNotEmpty()) dv.upload(files) }
    WayContent(
        d, r, back = back,
        onOpen = { x ->
            val q = x.req
            if (q != null) requestTap(q, open, openSeerr) else x.tmdb?.let { openSeerr(SeerrRef(x.art, it, x.title, x.poster, x.hinter)) }
        },
        onRequest = rv::act, onDownload = dv::act, onDone = rv::toggleDone, onMore = rv::more, onRights = { open(Route.Rights) }, onLink = { platform.openUrl(it) },
        onAdd = dv::toggleAdd,
        add = { AddPanel(d, d.me?.kategorien.orEmpty(), { pick() }, dv::setLink, dv::addLinks, dv::setKat, dv::clearUploads) },
    )
}

/** darf Downloads sehen, und es gibt welche */
internal fun RsMe?.seesDownloads() = this != null && rechte.downloads != "aus" && (dienste.sab || dienste.sonarr || dienste.radarr)

@Composable
fun WayContent(
    d: DownloadsState, r: WayRequests, back: () -> Unit, onOpen: (WayItem) -> Unit = {}, onRequest: (Int, String) -> Unit = { _, _ -> }, onDownload: (String, String) -> Unit = { _, _ -> },
    onDone: () -> Unit = {}, onMore: () -> Unit = {}, onRights: () -> Unit = {}, onLink: (String) -> Unit = {}, onAdd: () -> Unit = {}, add: @Composable () -> Unit = {},
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val menu = LocalCardMenu.current
    val dl = d.me.seesDownloads()
    val x = d.d
    val darf = x?.darf
    val steer = darf?.steuern == true
    val items = remember(x, r.open, r.done, r.manage, steer) { way(r.open, r.done, x, r.manage, steer) }
    val parts = remember(items) { items.groupBy { it.part } }
    val live = x?.eintraege.orEmpty().filter { it.zustand == "laedt" || it.zustand == "wartet" }
    val busy = { i: WayItem -> i.req?.id in r.busy || i.dls.any { it.id in d.busy } }

    /** eine Zeile sagt, wie es insgesamt steht – statt vier Kästchen */
    val state = when {
        !dl -> null
        x == null -> if (d.err != null) "Downloads sind gerade nicht erreichbar" else " "
        x.pausiert -> "Downloads sind pausiert"
        x.tempo > 0 -> {
            val left = live.sumOf { it.rest }
            val eta = live.maxOfOrNull { it.eta ?: 0 }?.takeIf { it > 0 } ?: if (left > 0) left / x.tempo else 0
            listOfNotNull(speedText(x.tempo), if (eta > 0) etaText(eta) else null).joinToString(" · ")
        }
        // ohne Tempo (SABnzbd schweigt oder entpackt) nichts behaupten, was der Liste widerspricht
        live.isNotEmpty() -> null
        else -> "Gerade lädt nichts"
    }
    val tools = buildList {
        if (darf?.alleSteuern == true && (x.pausiert || live.isNotEmpty())) add(MenuAction(if (x.pausiert) "Downloads fortsetzen" else "Alle Downloads pausieren", if (x.pausiert) Icons.Rounded.PlayArrow else Icons.Rounded.Pause) { onDownload("*", if (x.pausiert) "weiter" else "pause") })
        if (darf?.nzb == true) add(MenuAction(if (d.addOpen) "NZB-Feld schließen" else "NZB hinzufügen", if (d.addOpen) Icons.Rounded.Close else Icons.Rounded.Add) { onAdd() })
        if (d.me?.admin == true) add(MenuAction("Wer darf was", Icons.Rounded.ManageAccounts) { onRights() })
    }

    val list = pageListState()
    val nearEnd by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > list.layoutInfo.totalItemsCount - 6 } }
    LaunchedEffect(nearEnd, r.doneOpen, r.done.size) { if (nearEnd && r.doneOpen) onMore() }
    val cols = at.romeserver.nativ.design.readCols()
    LazyColumn(Modifier.fillMaxSize().wheel(list), state = list, contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 32.dp, start = 15.dp + at.romeserver.nativ.design.readSide(), end = 15.dp + at.romeserver.nativ.design.readEnd())) {
        item(key = "head") {
            Column {
                PageHead(WAY, state, back) { if (tools.isNotEmpty()) ToolPill(Icons.Rounded.MoreHoriz, null) { menu(CardMenu(WAY, x?.frei?.takeIf { d.me?.admin == true }?.let { "${sizeText(it)} frei auf dem Server" }, null, tools)) } }
                val msg = d.flash ?: r.err ?: x?.fehler?.takeIf { it.isNotEmpty() }?.let { it.joinToString(" und ") + " antwortet gerade nicht." }
                if (msg != null) Row(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RsShapes.card).background(c.surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudOff, null, tint = c.textDim, modifier = Modifier.size(18.dp))
                    RsText(msg, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(start = 10.dp), maxLines = 3)
                }
                AnimatedVisibility(d.addOpen && darf?.nzb == true, enter = expandVertically(tween(240)) + fadeIn(tween(200)), exit = shrinkVertically(tween(200)) + fadeOut(tween(150))) { add() }
            }
        }
        if (items.isEmpty()) {
            if (!r.loaded || (dl && x == null && d.err == null)) items(3) { Box(Modifier.padding(top = if (it == 0) 26.dp else 10.dp).fillMaxWidth().height(94.dp).clip(RsShapes.card).background(c.surface)) }
            else item(key = "empty") { EmptyNote(icon = Icons.Rounded.CloudDone, title = "Gerade ist nichts unterwegs", text = "Was du anfragst, siehst du hier, bis es da ist.") }
            return@LazyColumn
        }
        val row: @Composable (WayItem, Boolean, Boolean) -> Unit = { w, first, last ->
            val more = { menu(wayMenu(w, r.manage, steer, menu, onOpen, onRequest, onDownload, onLink)) }
            WayRow(w, first, last, busy = busy(w), onMenu = more, onRequest = onRequest) { if (w.tmdb != null || w.req != null) onOpen(w) else more() }
        }
        // schmal: ein Abschnitt ist ein Block aus Zeilen; breit: Karten zu zweit, sonst stünden Titel und Knopf weit auseinander
        fun rows(l: List<WayItem>) {
            if (cols == 1) itemsIndexed(l, key = { _, i -> i.key }) { i, w -> row(w, i == 0, i == l.lastIndex) }
            else items(l.chunked(cols), key = { it.first().key }) { pair ->
                Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { w -> Box(Modifier.weight(1f)) { row(w, true, true) } }
                    repeat(cols - pair.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        listOf(WayPart.NEED, WayPart.LOAD, WayPart.SOON).forEach { p ->
            val l = parts[p] ?: return@forEach
            item(key = "k$p") { WayHeader(p.label, null, null) {} }
            rows(l)
        }
        parts[WayPart.DONE]?.let { l ->
            item(key = "kdone") { WayHeader(WayPart.DONE.label, null, r.doneOpen, onDone) }
            if (r.doneOpen) rows(l)
        }
        if (items.none { it.part != WayPart.DONE }) item(key = "ruhe") { RsText("Gerade ist nichts unterwegs. Was du anfragst, siehst du hier, bis es da ist.", Rs.type.body.copy(fontSize = 15.sp, lineHeight = 21.sp), c.textDim, Modifier.padding(top = 18.dp, start = 4.dp), maxLines = 3) }
    }
    at.romeserver.nativ.design.StatusFade()
}

@Composable
private fun WayHeader(title: String, count: Int?, open: Boolean?, onClick: () -> Unit) {
    val c = Rs.colors
    Row(
        Modifier.padding(top = 26.dp, bottom = 6.dp).fillMaxWidth().then(if (open != null) Modifier.clip(RoundedCornerShape(10.dp)).rsPressable(onClick) else Modifier).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RsText(title, Rs.type.groupTitle, c.text)
        if (count != null) RsText("$count", Rs.type.body, c.textDim, Modifier.padding(start = 8.dp))
        if (open != null) {
            val rot by animateFloatAsState(if (open) 180f else 0f, tween(220), label = "pfeil")
            Icon(Icons.Rounded.ExpandMore, if (open) "Zuklappen" else "Aufklappen", tint = c.textDim, modifier = Modifier.padding(start = 6.dp).size(24.dp).graphicsLayer { rotationZ = rot })
        }
    }
}

/** eine Zeile: Poster, Titel, ein Satz; beim Laden ein dünner Balken. Die Zeilen eines Abschnitts sind ein Block */
@Composable
private fun WayRow(w: WayItem, first: Boolean, last: Boolean, busy: Boolean, onMenu: () -> Unit, onRequest: (Int, String) -> Unit, onClick: () -> Unit) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    val warm = LocalSeerrWarm.current
    val round = 18.dp
    val shape = RoundedCornerShape(if (first) round else 0.dp, if (first) round else 0.dp, if (last) round else 0.dp, if (last) round else 0.dp)
    val buttons: @Composable (Modifier) -> Unit = { m ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (w.decide) { SmallButton("Genehmigen", primary = true) { w.req?.let { onRequest(it.id, "genehmigen") } }; SmallButton("Ablehnen") { w.req?.let { onRequest(it.id, "ablehnen") } } }
            if (w.retry) SmallButton("Nochmal versuchen") { w.req?.let { onRequest(it.id, "wiederholen") } }
        }
    }
    val act = w.decide || w.retry
    Column(Modifier.fillMaxWidth().clip(shape).background(c.surface).rsPressable({ w.tmdb?.let { warm(w.art, it, w.hinter, w.poster) } }, onMenu, onClick).graphicsLayer { alpha = if (busy) 0.5f else 1f }) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp, 69.dp).clip(RoundedCornerShape(7.dp)).background(c.surface2), contentAlignment = Alignment.Center) {
                if (w.poster != null) RsImage(w.poster, Modifier.fillMaxSize()) else Icon(if (w.art == "serie") Icons.Rounded.Tv else Icons.Rounded.Movie, null, tint = c.textDim, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                RsText(listOfNotNull(w.title, w.sub).joinToString(" · "), Rs.type.cardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold), c.text, maxLines = 1)
                val col = when (w.tone) { WayTone.WARN -> Status.warn; WayTone.BAD -> Status.bad; else -> c.textDim }
                RsText(w.text, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), col, Modifier.padding(top = 1.dp), maxLines = if (wide) 1 else 2)
                if (w.progress != null) {
                    val f by animateFloatAsState(w.progress.coerceIn(0f, 1f), tween(600), label = "fortschritt")
                    Box(Modifier.padding(top = 9.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f))) { Box(Modifier.fillMaxWidth(f).height(4.dp).clip(CircleShape).background(c.accentFill)) }
                }
                if (act && !wide) buttons(Modifier.padding(top = 10.dp))
            }
            if (act && wide) buttons(Modifier.padding(end = 6.dp))
            Box(Modifier.size(42.dp).clip(CircleShape).rsPressable(onMenu), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MoreHoriz, "Mehr", tint = c.textDim, modifier = Modifier.size(22.dp)) }
        }
        if (!last) Box(Modifier.padding(start = 74.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
    }
}

/** alles Seltene zu einem Titel: oben die Einzelheiten, darunter, was man tun darf */
internal fun wayMenu(
    w: WayItem, manage: Boolean, steer: Boolean, menu: (CardMenu) -> Unit, onOpen: (WayItem) -> Unit, onRequest: (Int, String) -> Unit, onDownload: (String, String) -> Unit, onLink: (String) -> Unit,
): CardMenu {
    val q = w.req
    val sab = w.dls.filter { it.quelle == "sab" }
    val run = sab.filter { it.zustand in setOf("laedt", "wartet", "pausiert") }
    val pic = w.hinter ?: w.poster
    val size = w.dls.sumOf { it.groesse }
    val info = listOfNotNull(
        q?.von?.name?.takeIf { it.isNotBlank() }?.let { "Angefragt von $it" + (ago(q.wann)?.let { t -> ", $t" } ?: "") },
        if (size > 0) (if (run.isNotEmpty() && size - w.dls.sumOf { it.rest } > 1_000_000) "${sizeText(size - w.dls.sumOf { it.rest })} von ${sizeText(size)}" else sizeText(size)) else null,
    ).joinToString(" · ").ifEmpty { w.sub }
    fun sure(title: String, text: String, label: String, go: () -> Unit) = menu(CardMenu(title, text, pic, listOf(MenuAction(label, Icons.Rounded.Delete, danger = true) { go() }, MenuAction("Abbrechen", Icons.Rounded.Close) {})))
    return CardMenu(w.title, info, pic, buildList {
        if (w.tmdb != null || q != null) add(MenuAction("Details", Icons.Outlined.Info) { onOpen(w) })
        if (steer && run.isNotEmpty()) {
            val held = run.all { it.zustand == "pausiert" }
            add(MenuAction(if (held) "Fortsetzen" else "Pausieren", if (held) Icons.Rounded.PlayArrow else Icons.Rounded.Pause) { run.filter { (it.zustand == "pausiert") == held }.forEach { onDownload(it.id, if (held) "weiter" else "pause") } })
            if (run.none { it.zustand == "laedt" } && !held) add(MenuAction("Als Nächstes laden", Icons.Rounded.VerticalAlignTop) { run.reversed().forEach { onDownload(it.id, "oben") } })
        }
        w.dls.firstNotNullOfOrNull { it.link }?.let { l -> add(MenuAction(if (w.art == "serie") "In Sonarr öffnen" else "In Radarr öffnen", Icons.Rounded.FolderOpen) { onLink(l) }) }
        if (w.retry && q != null) add(MenuAction("Nochmal versuchen", Icons.Rounded.Refresh) { onRequest(q.id, "wiederholen") })
        if (steer && run.isNotEmpty()) add(MenuAction("Download löschen", Icons.Rounded.Delete, danger = true) { sure("Download löschen?", "Auch schon Geladenes wird entfernt.", "Löschen") { run.forEach { onDownload(it.id, "loeschen") } } })
        if (steer && w.part == WayPart.DONE && sab.isNotEmpty() && q == null) add(MenuAction("Aus der Liste entfernen", Icons.Rounded.Close) { sab.forEach { onDownload(it.id, "entfernen") } })
        if (q != null && (manage || (q.eigen && q.status == "wartet"))) add(MenuAction(if (manage) "Anfrage löschen" else "Anfrage zurückziehen", Icons.Rounded.Delete, danger = true) {
            sure(if (manage) "Anfrage löschen?" else "Anfrage zurückziehen?", w.title, if (manage) "Löschen" else "Zurückziehen") { onRequest(q.id, "loeschen") }
        })
    })
}
