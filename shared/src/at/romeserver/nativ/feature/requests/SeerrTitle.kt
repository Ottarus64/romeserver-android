package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.design.wheel
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import kotlinx.coroutines.async
import at.romeserver.nativ.design.Status
import at.romeserver.nativ.design.sheetBox
import at.romeserver.nativ.design.RsFont
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.ExtLink
import at.romeserver.nativ.data.Meta
import at.romeserver.nativ.data.MoodMode
import at.romeserver.nativ.data.PersonCard
import at.romeserver.nativ.data.RsOk
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.data.SeerrOptions
import at.romeserver.nativ.data.SeerrSeasonInfo
import at.romeserver.nativ.data.SeerrTitle
import at.romeserver.nativ.data.seerrStatusText
import at.romeserver.nativ.design.CircleButton
import at.romeserver.nativ.design.ExpandableText
import at.romeserver.nativ.design.PlayButton
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.animated
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.detail.CastRow
import at.romeserver.nativ.feature.detail.DetailHero
import at.romeserver.nativ.feature.detail.DetailTopBar
import at.romeserver.nativ.feature.detail.GoldStar
import at.romeserver.nativ.feature.detail.LinkChips
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * Seerr-Titel als eigene Seite (wie in der bisherigen App, Abschnitt 15d): sieht aus wie die Detailseite eines Titels der
 * Bibliothek – Kopfbild, Poster, Titel, Infozeile, Knöpfe, Leitsatz und Text. Statt „Abspielen“ steht „Anfragen“ (öffnet das
 * Anfrage-Blatt von unten: Staffeln, 4K, Erweitert); ist der Titel schon da, führt „Ansehen“ zur Seite in der Bibliothek.
 * Darunter alles, was bei der Entscheidung hilft: Anfragen (genehmigen, ablehnen, löschen), Staffeln mit Folgen, Eckdaten,
 * Besetzung, Sammlung, Empfehlungen und Ähnliches. Bild und Titel der Karte stehen sofort, der Rest blendet ein.
 */

@Immutable
data class SeerrRef(val art: String, val tmdb: Int, val titel: String, val poster: String? = null, val hinter: String? = null, val status: String = "", val request: Boolean = false, /** Schriftzug, wenn man von der Bibliotheksseite kommt */ val logo: String? = null)

fun SeerrItem.ref() = SeerrRef(art, tmdb, titel, poster, hinter, status)
fun SeerrRef.route() = Route.Seerr(art, tmdb, titel, poster, hinter, status, request, logo)

@Immutable
data class AdvUi(
    val open: Boolean = false, val opts: SeerrOptions? = null, val err: String? = null,
    val server: Int? = null, val profil: Int? = null, val ordner: String? = null, val sprache: Int? = null, val tags: Set<Int> = emptySet(), val fuer: Int? = null,
)

/** geöffnete Staffel (Blatt mit Folgen) */
@Immutable data class SeasonUi(val nr: Int, val name: String, val poster: String?, val info: SeerrSeasonInfo? = null, val err: String? = null)

@Immutable
data class SeerrUi(
    val ref: SeerrRef? = null,
    val d: SeerrTitle? = null,
    val err: String? = null,
    val sel: Set<Int> = emptySet(),
    val k4: Boolean = false,
    /** Empfehlungen und Ähnliches */
    val similar: List<SeerrItem> = emptyList(),
    val alike: List<SeerrItem> = emptyList(),
    val busy: Boolean = false,
    /** nach dem Anfragen: „wartet“ oder „genehmigt“ */
    val done: String? = null,
    val msg: String? = null,
    val adv: AdvUi = AdvUi(),
    /** Anfrage-Blatt offen */
    val sheet: Boolean = false,
    val season: SeasonUi? = null,
    /** gewählte Staffel auf der Seite (null: siehe [firstSeason]) und was von den Staffeln schon geladen ist */
    val pick: Int? = null,
    val seasons: Map<Int, SeerrSeasonInfo> = emptyMap(),
    val seasonErr: Map<Int, String> = emptyMap(),
)

class SeerrViewModel(private val graph: AppGraph, ref: SeerrRef) : ViewModel() {
    private val _ui = MutableStateFlow(SeerrUi(ref = ref))
    private val tmdbId = ref.tmdb
    val ui: StateFlow<SeerrUi> = _ui
    private var st: SeerrUi
        get() = _ui.value
        set(v) { _ui.value = v }
    private val art = if (ref.art == "serie") "serie" else "film"
    private val path = "/seerr/titel/$art/${ref.tmdb}"
    /** Staffeln, die gerade laden – muss vor init stehen: bei vorgeladenen Seiten geht es dort sofort los */
    private val seasonJobs = HashSet<Int>()

    init {
        // gemerkt (vorgeladen beim Antippen oder vom letzten Besuch): sofort zeigen, still erneuern
        val known = graph.rs.peek<SeerrTitle>(path)
        val cached = known?.first
        if (cached != null) st = st.copy(d = cached, sel = preselect(cached, false))
        // die Wertung zugleich holen, damit sie mit den Angaben zusammen dasteht
        val mark = viewModelScope.launch { graph.scores.fill(listOf(SeerrItem(art = art, tmdb = ref.tmdb)), 1_500) }
        viewModelScope.launch {
            // läuft das Vorladen noch, dessen Antwort nehmen; eben erst geholt: nicht noch einmal fragen
            runCatching {
                if (cached != null && known.second < at.romeserver.nativ.data.SeerrWarm.FRESH) cached
                else (if (cached == null) graph.seerrWarm.start(ref.art, ref.tmdb).await() else null) ?: graph.rs.get<SeerrTitle>(path)
            }
                .onSuccess { d -> if (st.d == null) mark.join(); st = st.copy(d = d, err = null, sel = if (st.d == null || st.done != null) preselect(d, st.k4) else st.sel) }
                .onFailure { e -> if (st.d == null) st = st.copy(err = e.message ?: "Seerr antwortet gerade nicht") }
            st.d?.let { d -> graph.scores.learn(d); firstSeason(d.staffeln.orEmpty())?.let { if (st.pick == null) pickSeason(it) } }
            // „+“ in der Suche: gleich anfragen
            if (ref.request && st.d?.let { canRequest(it, st.k4) } == true) st = st.copy(sheet = true)
        }
        viewModelScope.launch {
            // beide zugleich holen; gezeigt wird zusammen (sonst schöbe sich die erste Reihe nachträglich vor die zweite)
            val pe = "/seerr/aehnlich/$art/${ref.tmdb}?typ=empfehlung"; val pa = "/seerr/aehnlich/$art/${ref.tmdb}?typ=aehnlich"
            fun show(e: SeerrList?, a: SeerrList?) {
                val sim = near(e?.ergebnisse.orEmpty()).take(20)
                val seen = sim.map { it.art + it.tmdb }.toSet()
                st = st.copy(similar = sim, alike = near(a?.ergebnisse.orEmpty()).filter { it.art + it.tmdb !in seen }.take(20))
                viewModelScope.launch { graph.scores.fill(st.similar + st.alike, 1) }
            }
            val ce = graph.rs.peek<SeerrList>(pe); val ca = graph.rs.peek<SeerrList>(pa)
            if (ce != null) show(ce.first, ca?.first)
            // ändert sich kaum: höchstens einmal am Tag neu
            val (ne, na) = graph.seerrWarm.alike(art, ref.tmdb).await()
            if (ce == null || st.similar.isEmpty()) show(ne, na)
            // und die ersten davon vorbereiten: von Titel zu Titel zu springen fühlt sich dann genauso an
            delay(700)
            graph.seerrWarm.ahead((st.similar + st.alike).take(6))
        }
    }

    /** vorausgewählt: alle Staffeln, die es noch nicht gibt und die nicht angefragt sind */
    private fun preselect(d: SeerrTitle, k4: Boolean): Set<Int> =
        d.staffeln.orEmpty().filter { (if (k4) it.st4k else it.st).isEmpty() }.map { it.nr }.toSet()

    fun openSheet() { st = st.copy(sheet = true, msg = null) }
    fun closeSheet() { st = st.copy(sheet = false) }

    fun toggle(nr: Int) { st = st.copy(sel = if (nr in st.sel) st.sel - nr else st.sel + nr) }

    fun toggleAll() {
        val d = st.d ?: return
        val free = preselect(d, st.k4)
        st = st.copy(sel = if (st.sel.containsAll(free) && free.isNotEmpty()) emptySet() else free)
    }

    fun set4k(on: Boolean) {
        val d = st.d ?: return
        st = st.copy(k4 = on, sel = preselect(d, on), adv = st.adv.copy(opts = null, server = null, profil = null, ordner = null, sprache = null, tags = emptySet()))
        if (st.adv.open) loadOptions()
    }

    fun toggleAdvanced() {
        st = st.copy(adv = st.adv.copy(open = !st.adv.open))
        if (st.adv.open && st.adv.opts == null) loadOptions()
    }

    private fun loadOptions() {
        val r = st.ref ?: return
        viewModelScope.launch {
            runCatching { graph.rs.get<SeerrOptions>("/seerr/optionen?art=${r.art}&vierk=${if (st.k4) 1 else 0}") }
                .onSuccess { o ->
                    val s = o.server.firstOrNull { it.standard } ?: o.server.firstOrNull()
                    st = st.copy(adv = st.adv.copy(opts = o, err = null, server = s?.id, profil = s?.profil, ordner = s?.ordner, sprache = s?.sprache, tags = s?.standardTags.orEmpty().toSet()))
                }
                .onFailure { e -> st = st.copy(adv = st.adv.copy(err = e.message)) }
        }
    }

    fun setAdv(a: AdvUi) { st = st.copy(adv = a) }

    fun send() {
        val r = st.ref ?: return
        val d = st.d ?: return
        if (st.busy) return
        val a = st.adv
        val body = buildMap<String, Any?> {
            put("art", r.art); put("tmdb", r.tmdb); put("vierk", st.k4)
            if (r.art == "serie") put("staffeln", st.sel.sorted())
            if (a.opts != null && d.darf.erweitert) {
                a.server?.let { put("server", it) }; a.profil?.let { put("profil", it) }; a.ordner?.let { put("ordner", it) }
                a.sprache?.let { put("sprache", it) }; put("tags", a.tags.toList())
            }
            a.fuer?.let { put("fuer", it) }
        }
        st = st.copy(busy = true, msg = null)
        viewModelScope.launch {
            runCatching { graph.rs.send<RsOk>("POST", "/seerr/anfrage", body) }
                .onSuccess { o ->
                    graph.rs.dirty()
                    graph.askNotes.tryEmit(Unit)
                    st = st.copy(busy = false, done = o.status ?: "wartet")
                    reload()
                    // kurz „Angefragt“ zeigen, dann geht das Blatt von selbst
                    delay(1_300)
                    st = st.copy(sheet = false)
                }
                .onFailure { e -> st = st.copy(busy = false, msg = e.message ?: "Anfrage nicht möglich") }
        }
    }

    private fun reload() {
        viewModelScope.launch {
            runCatching { graph.rs.get<SeerrTitle>(path) }.onSuccess { d -> st = st.copy(d = d, sel = preselect(d, st.k4)) }
        }
    }

    /** Verwalter: genehmigen/ablehnen; löschen (auch die eigene, solange sie wartet) */
    fun manage(id: Int, what: String) {
        viewModelScope.launch {
            runCatching {
                if (what == "loeschen") graph.rs.raw("DELETE", "/anfragen/$id") else graph.rs.raw("POST", "/anfragen/$id/$what")
            }.onSuccess { graph.rs.dirty(); reload() }
                .onFailure { e -> st = st.copy(msg = e.message) }
        }
    }

    /** Verwalten: als verfügbar markieren · aus Seerr entfernen · aus Radarr/Sonarr entfernen (samt Dateien) */
    fun media(what: String) {
        val d = st.d ?: return
        val id = d.medienId
        val svc = arrName(st.d)
        // mit dem Recht „entfernen“ über den Vermittler (löscht in Radarr/Sonarr und setzt Seerr zurück), sonst über Seerr
        if (what == "arrweg" && d.arr?.entfernen == true) {
            viewModelScope.launch {
                runCatching { graph.rs.raw("POST", "/arr/entfernen", """{"art":"$art","tmdb":$tmdbId,"dateien":true}""") }
                    .onSuccess { graph.rs.dirty(); st = st.copy(msg = "Aus $svc entfernt"); reload() }
                    .onFailure { e -> st = st.copy(msg = e.message) }
            }
            return
        }
        id ?: return
        viewModelScope.launch {
            runCatching {
                when (what) {
                    "verfuegbar" -> graph.rs.raw("POST", "/seerr/medien/$id/verfuegbar")
                    "arrweg" -> graph.rs.raw("DELETE", "/seerr/medien/$id/datei")
                    else -> graph.rs.raw("DELETE", "/seerr/medien/$id")
                }
            }.onSuccess {
                graph.rs.dirty()
                st = st.copy(msg = when (what) { "verfuegbar" -> "Als verfügbar markiert"; "arrweg" -> "Aus $svc entfernt"; else -> "Aus Seerr entfernt" })
                reload()
            }
                .onFailure { e -> st = st.copy(msg = e.message) }
        }
    }

    /** Sonarr/Radarr gleich suchen lassen */
    fun arrSearch() {
        val d = st.d ?: return
        viewModelScope.launch {
            runCatching { graph.rs.send<RsOk>("POST", "/arr/suchen", mapOf("art" to d.art, "tmdb" to d.tmdb, "tvdb" to d.tvdb, "imdb" to d.imdb)) }
                .onSuccess { st = st.copy(msg = "Suche gestartet") }
                .onFailure { e -> st = st.copy(msg = e.message) }
        }
    }

    fun report(typ: Int, text: String, done: (String?) -> Unit) {
        val d = st.d ?: return
        viewModelScope.launch {
            runCatching { graph.rs.send<RsOk>("POST", "/seerr/problem", mapOf("medienId" to d.medienId, "typ" to typ, "text" to text)) }
                .onSuccess { done(null) }
                .onFailure { e -> done(e.message ?: "Melden nicht möglich") }
        }
    }

    /** Staffel auf der Seite wählen; Nachbarn gleich mit, damit der nächste Tipp sofort etwas zeigt */
    fun pickSeason(nr: Int) {
        st = st.copy(pick = nr)
        val all = st.d?.staffeln.orEmpty().map { it.nr }
        val i = all.indexOf(nr)
        viewModelScope.launch { loadSeason(nr); listOfNotNull(all.getOrNull(i + 1), all.getOrNull(i - 1)).forEach { loadSeason(it) } }
    }

    private suspend fun loadSeason(nr: Int) {
        val d = st.d ?: return
        if (nr in st.seasons || !seasonJobs.add(nr)) return
        val p = "/seerr/staffel/${d.tmdb}/$nr"
        kotlinx.coroutines.coroutineScope {
            // Wertungen gleich dazu, sonst sprängen die Schildchen nach
            val marks = async { kotlinx.coroutines.withTimeoutOrNull(3_000) { graph.scores.episodes(d.tmdb, nr) }.orEmpty() }
            runCatching { graph.rs.kept<SeerrSeasonInfo>(p, 6 * 3600_000L) }
                .onSuccess { i -> val m = marks.await(); st = st.copy(seasons = st.seasons + (nr to rated(i, m)), seasonErr = st.seasonErr - nr) }
                .onFailure { e -> marks.cancel(); st = st.copy(seasonErr = st.seasonErr + (nr to (e.message ?: "Folgen nicht erreichbar"))) }
        }
        seasonJobs.remove(nr)
    }

    /** Folge antippen: das Blatt mit allen Folgen der Staffel */
    fun openSeason(nr: Int) {
        val d = st.d ?: return
        val s = d.staffeln.orEmpty().firstOrNull { it.nr == nr } ?: return
        st = st.copy(season = SeasonUi(nr, s.name, s.poster ?: d.poster, st.seasons[nr], st.seasonErr[nr]))
    }

    fun closeSeason() { st = st.copy(season = null) }
    fun clearMsg() { st = st.copy(msg = null) }
}

/** Ähnliches ohne Fernes – außer der Titel kommt selbst von dort, dann ist fast alles Ähnliche fern und gehört gezeigt */
internal fun near(l: List<SeerrItem>): List<SeerrItem> = l.filter { it.poster != null }.let { p -> p.filter(ForYou::familiar).takeIf { it.size * 2 >= p.size } ?: p }

/** Radarr (Filme) bzw. Sonarr (Serien) */
/** IMDb-Wertung je Folge, sonst die von Seerr – mit TheTVDB als Quelle steht dort überall eine leere „1“ */
internal fun rated(i: SeerrSeasonInfo, imdb: Map<Int, Double>) = i.copy(folgen = i.folgen.map { e -> e.copy(wert = imdb[e.nr] ?: e.wert?.takeIf { it > 1.0 }) })

fun arrName(d: SeerrTitle?) = d?.arr?.dienst?.let { if (it == "sonarr") "Sonarr" else "Radarr" } ?: if (d?.art == "serie") "Sonarr" else "Radarr"

/** Darf man (noch) etwas anfragen? */
fun canRequest(d: SeerrTitle, k4: Boolean): Boolean {
    if (!d.verknuepft || !d.darf.anfragen) return false
    if (d.art == "serie") return d.staffeln.orEmpty().any { (if (k4) it.st4k else it.st).isEmpty() }
    return (if (k4) d.status4k else d.status).isEmpty()
}

@Composable
fun SeerrRoute(graph: AppGraph, route: Route.Seerr, open: (Route) -> Unit, back: () -> Unit, home: () -> Unit) {
    val ref = SeerrRef(route.art, route.tmdb, route.titel, route.poster, route.hinter, route.status, route.request, route.logo)
    val vm: SeerrViewModel = viewModel(key = route.key, factory = viewModelFactory { initializer { SeerrViewModel(graph, ref) } })
    val ui by vm.ui.collectAsStateWithLifecycle()
    val platform = at.romeserver.nativ.platform.LocalPlatform.current
    val avatar by androidx.compose.runtime.produceState(graph.repo.userImageNow()) {
        value = graph.sessions.session.value?.let { runCatching { graph.repo.userImage(it) }.getOrNull() }
    }
    // Farbstimmung aus Kopfbild/Poster – wie auf den Detailseiten der Bibliothek
    val look by graph.look.look.collectAsStateWithLifecycle()
    val moodKey = "sq:${route.art}:${route.tmdb}"
    var mood by remember(moodKey) { mutableStateOf(graph.look.cached(moodKey)) }
    LaunchedEffect(moodKey, look.mood) {
        if (look.mood == MoodMode.AUS) return@LaunchedEffect
        val m = graph.look.moodOf(moodKey, route.hinter ?: ui.d?.hinter, route.poster ?: ui.d?.poster)
        if (m != null) { mood = m; graph.look.visited(m) }
    }
    var reporting by remember { mutableStateOf(false) }
    var reportBusy by remember { mutableStateOf(false) }
    var reportErr by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    at.romeserver.nativ.platform.BackHandler(enabled = ui.sheet || ui.season != null || reporting || confirm != null) {
        when { reporting -> reporting = false; confirm != null -> confirm = null; ui.season != null -> vm.closeSeason(); else -> vm.closeSheet() }
    }
    val link: (String) -> Unit = { u -> platform.openUrl(u) }
    val colors = animated(if (look.mood == MoodMode.AUS) Rs.colors else Rs.colors.withMood(mood))
    androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalRsColors provides colors) {
        SeerrPageContent(
            ui,
            onBack = back, onHome = home, avatarUrl = avatar, userInitial = graph.sessions.session.value?.userName?.take(1)?.uppercase().orEmpty(),
            onAvatar = { open(Route.Settings) },
            onRequest = vm::openSheet,
            onLibrary = { jf ->
                val id = dashed(jf)
                if (graph.look.cached(id) == null) graph.look.adopt(id, moodKey)
                open(Route.Detail(id, ui.d?.titel ?: route.titel, route.poster ?: ui.d?.poster, if (ownImage(route.hinter)) route.hinter else ui.d?.hinterGross ?: route.hinter, route.logo))
            },
            onLink = link,
            onMenu = { what ->
                when (what) {
                    "melden" -> { reportErr = null; reporting = true }
                    "suchen" -> vm.arrSearch()
                    "verfuegbar", "entfernen", "arrweg" -> confirm = what
                    else -> link(what)
                }
            },
            onManage = vm::manage,
            onSeason = vm::openSeason, onSeasonPick = vm::pickSeason,
            onPerson = { p -> p.id.toIntOrNull()?.let { open(Route.SeerrPerson(it, p.name, p.imageUrl)) } },
            onCollection = { s -> open(Route.SeerrCollection(s.id, s.name, s.poster, s.hinter)) },
            onItem = { x -> open(x.ref().route()) },
            onMsgShown = vm::clearMsg,
        )
        SeerrOverlays(
            ui,
            onCloseSheet = vm::closeSheet, onToggle = vm::toggle, onToggleAll = vm::toggleAll, on4k = vm::set4k,
            onAdvanced = vm::toggleAdvanced, onAdv = vm::setAdv, onSend = vm::send, onCloseSeason = vm::closeSeason,
        )
        if (reporting) ReportDialog(
            ui.d?.titel.orEmpty(), busy = reportBusy, error = reportErr, onDismiss = { reporting = false },
            onSend = { typ, text -> reportBusy = true; vm.report(typ, text) { err -> reportBusy = false; if (err == null) reporting = false else reportErr = err } },
        )
        confirm?.let { what ->
            val t = ui.d?.titel.orEmpty()
            val svc = arrName(ui.d)
            ConfirmDialog(
                when (what) { "verfuegbar" -> "Als verfügbar markieren?"; "arrweg" -> "Aus $svc entfernen?"; else -> "Aus Seerr entfernen?" },
                when (what) {
                    "verfuegbar" -> "Seerr behandelt „$t“ dann als vorhanden."
                    "arrweg" -> "„$t“ wird aus $svc gelöscht – samt Dateien auf dem Server."
                    else -> "Seerr vergisst „$t“ samt Anfragen. Dateien bleiben."
                },
                if (what == "verfuegbar") "Markieren" else "Entfernen", danger = what != "verfuegbar",
                onDismiss = { confirm = null }, onOk = { confirm = null; vm.media(what) },
            )
        }
    }
}

/** Was der große Knopf sagt: Zum Film/Zur Serie (schon da), Anfragen, sonst der Stand */
private enum class Primary { ANSEHEN, ANFRAGEN, STAND }

/**
 * Seite eines Seerr-Titels – zustandslos (für die Fotos). Aufbau wie die Detailseite der Bibliothek: Kopf (Bild, Poster,
 * Stand über dem Titel, Infozeile), Knöpfe, Leitsatz, Text, Genres, Links; dann Anfragen, Staffeln, Eckdaten, Besetzung,
 * Sammlung, Empfehlungen, Ähnliches.
 */
@Composable
fun SeerrPageContent(
    ui: SeerrUi,
    onBack: () -> Unit,
    onHome: () -> Unit = {},
    avatarUrl: String? = null,
    userInitial: String = "",
    onAvatar: () -> Unit = {},
    onRequest: () -> Unit,
    onLibrary: (String) -> Unit,
    onLink: (String) -> Unit,
    onMenu: (String) -> Unit,
    onManage: (Int, String) -> Unit,
    onSeason: (Int) -> Unit,
    onSeasonPick: (Int) -> Unit = {},
    onPerson: (PersonCard) -> Unit,
    onCollection: (at.romeserver.nativ.data.SeerrCollRef) -> Unit,
    onItem: (SeerrItem) -> Unit,
    onMsgShown: () -> Unit = {},
) {
    val c = Rs.colors
    val r = ui.ref ?: return
    val d = ui.d
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val screenH = at.romeserver.nativ.platform.screenDp().height
    val posterTop = at.romeserver.nativ.feature.detail.detailPosterTop(screenH)
    val list = at.romeserver.nativ.design.pageListState()
    val serie = r.art == "serie"
    val st = d?.status ?: r.status
    val wide = Rs.layout.wide
    val fit = remember { at.romeserver.nativ.feature.detail.FitState() }
    val long = if (wide) false else at.romeserver.nativ.feature.detail.rememberLong(d?.text)
    // Angaben unterwegs: Platzhalter an derselben Stelle, die weich in die echten übergehen
    val shown = remember { androidx.compose.animation.core.Animatable(if (d != null) 1f else 0f) }
    LaunchedEffect(d != null) { if (d != null) shown.animateTo(1f, androidx.compose.animation.core.tween(260, easing = at.romeserver.nativ.design.RsMotion.standard)) }
    val waits by remember { androidx.compose.runtime.derivedStateOf { shown.value < 1f } }
    // Knöpfe, Spruch, Beschreibung, Fakten
    val info: @Composable () -> Unit = {
      Box {
        if (waits && (ui.err == null || d != null)) InfoWaits(Modifier.graphicsLayer { alpha = 1f - shown.value })
        // breit: gehört zum Kopf (wie die Detailseite), dort ohne eigenen Rand
        val ip = if (wide) 0.dp else Rs.layout.pad
        if (d != null) Column(Modifier.graphicsLayer { alpha = shown.value }.widthIn(max = if (wide) 1400.dp else androidx.compose.ui.unit.Dp.Infinity).fillMaxWidth()) {
            SeerrActions(d, onRequest, onLibrary, onLink, onMenu, Modifier.padding(start = ip, end = ip, top = if (wide) 26.dp else 17.dp))
            val words: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                ui.msg?.let { m ->
                    LaunchedEffect(m) { delay(4_000); onMsgShown() }
                    RsText(m, Rs.type.cardSub.copy(fontSize = 13.5.sp), c.textDim, Modifier.padding(top = 12.dp), maxLines = 3)
                }
                if (d.tagline.isNotBlank()) {
                    RsText(d.tagline, TextStyle(fontFamily = RsFont.family, fontSize = 16.5.sp, lineHeight = 22.sp, fontStyle = FontStyle.Italic), c.textDim, Modifier.padding(top = if (wide) 24.dp else 30.dp), maxLines = 3)
                }
                if (d.text.isNotBlank()) ExpandableText(
                    d.text, Modifier.padding(top = if (d.tagline.isNotBlank()) 10.dp else 30.dp), lines = 4,
                    style = TextStyle(fontFamily = RsFont.family, fontSize = 17.75.sp, lineHeight = 27.sp, color = c.text.copy(alpha = 0.95f)),
                    linkStyle = TextStyle(fontFamily = RsFont.family, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.accentText),
                    long = long,
                )
                if (d.genres.isNotEmpty()) RsText(d.genres.joinToString(" • "), Rs.type.body, c.textDim, Modifier.padding(top = 14.dp))
                if (!wide) Facts(d, serie, Modifier.padding(top = 18.dp))
                val links = buildList {
                    d.imdb?.let { add(ExtLink("IMDb", "https://www.imdb.com/title/$it/")) }
                    add(ExtLink("TMDB", "https://www.themoviedb.org/${if (serie) "tv" else "movie"}/${d.tmdb}"))
                }
                LinkChips(links, onLink, Modifier.padding(top = 20.dp))
            }
            }
            // breit: Eckdaten rechts neben dem Text – der Platz ist da, und der Kopf bleibt auf einen Blick
            if (wide) Row(Modifier.fillMaxWidth()) {
                words(Modifier.weight(1f))
                Spacer(Modifier.width(70.dp))
                Facts(d, serie, Modifier.width(330.dp).padding(top = 26.dp))
            } else words(Modifier.padding(horizontal = ip + 7.dp))
            if (!wide) Spacer(Modifier.height(30.dp))
        }
      }
    }
    val head: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { posterTop ->
        val meta = seerrMeta(d, serie, LocalScores.current[r.art + r.tmdb]?.w)
        val label = when {
            st.isEmpty() -> "Nicht in deiner Bibliothek"
            st == "verfuegbar" -> "In deiner Bibliothek"
            st == "teilweise" -> "Teilweise in deiner Bibliothek"
            else -> seerrStatusText(st)
        }
        DetailHero(
            // aus der Bibliothek gekommen: deren Bild behalten – ein anderes Motiv, das sich nachträglich darüberlegt, wirkt wie ein Ruckler
            backdrop = (if (ownImage(r.hinter) || fromSpot(r.hinter, d?.hinterGross ?: d?.hinter)) r.hinter else d?.hinterGross ?: d?.hinter ?: r.hinter).let { if (wide) at.romeserver.nativ.design.heroUrl(it) else it },
            hintBackdrop = if (wide) at.romeserver.nativ.design.heroUrl(r.hinter) else r.hinter, poster = r.poster ?: d?.poster, logo = r.logo,
            // Bild und Titel der angetippten Karte bleiben stehen – dieselben Angaben unter anderer Adresse blitzten sonst
            title = r.titel.ifBlank { d?.titel.orEmpty() }, label = label, meta = meta, posterTop = posterTop,
            labelColor = if (st.isEmpty()) c.textDim else stateColor(st, c.accentText), side = info, settled = d != null, fades = false,
        )
    }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().wheel(list), contentPadding = PaddingValues(bottom = bottom + 28.dp)) {
            if (wide) item(key = "hero") { head(posterTop) }
            else item(key = "hero") { at.romeserver.nativ.feature.detail.FitHero(fit, d?.tmdb?.toString(), info, frozen = ui.msg != null, fades = false, hero = head) }
            if (d == null) {
                item(key = "wait") {
                    if (ui.err != null) RsText(ui.err, Rs.type.body, c.textDim, Modifier.padding(horizontal = 22.dp, vertical = 24.dp), maxLines = 4)
                }
                return@LazyColumn
            }
            // Anfragen zu diesem Titel (wer, wann, welche Staffeln – Verwalter: genehmigen, ablehnen, löschen)
            if (d.anfragen.isNotEmpty()) item(key = "req") {
                Box(Modifier.then(if (wide) Modifier else Modifier.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null))) {
                Section("Anfragen") {
                    d.anfragen.forEachIndexed { i, q ->
                        Column(Modifier.widthIn(max = if (wide) 860.dp else androidx.compose.ui.unit.Dp.Infinity).fillMaxWidth().padding(vertical = 10.dp)) {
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
                                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            }
}
            // Staffeln: antippen zeigt die Folgen
            d.staffeln?.takeIf { it.isNotEmpty() }?.let { ss ->
                item(key = "seasons") {
                    Box(Modifier.then(if (wide) Modifier else Modifier.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null))) {
                        SeasonsPart(ui, ss, onPick = onSeasonPick, onOpen = onSeason)
                    }
                }
            }
            // Regie bzw. Erfinder vorne, dann die Besetzung (gleiche Person nur einmal)
            val cast = (d.regiePersonen + d.besetzung).distinctBy { it.id }
            if (cast.isNotEmpty()) item(key = "cast") {
                Box(Modifier.then(if (wide) Modifier else Modifier.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null))) {
                    CastRow(if (d.regiePersonen.isEmpty()) "Besetzung" else "Besetzung & Mitwirkende", cast.map { PersonCard(it.id.toString(), it.name, it.rolle.ifBlank { null }, it.bild) }, onPerson)
                }
            }
            d.sammlung?.let { s -> item(key = "coll") { CollectionCard(s, Modifier.padding(start = Rs.layout.pad, end = Rs.layout.pad, bottom = 34.dp).widthIn(max = if (Rs.layout.wide) 720.dp else androidx.compose.ui.unit.Dp.Infinity)) { onCollection(s) } } }
            // Empfehlungen und Ähnliches in einer Reihe (Empfehlungen zuerst)
            val more = (ui.similar + ui.alike).distinctBy { it.art + it.tmdb }.take(20)
            if (more.isNotEmpty()) item(key = "similar") {
                Box(Modifier.then(if (wide) Modifier else Modifier.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null))) {
                Shelf("Ähnliches", more, key = { it.art + it.tmdb }) { x -> SeerrCard(x, 142.dp * Rs.layout.cards) { onItem(x) } }
                            }
}
        }
        DetailTopBar(list, posterTop, onBack, onHome, avatarUrl, userInitial, onAvatar)
    }
}

/** Bild vom eigenen Server (nicht von TMDB) */
private fun ownImage(u: String?): Boolean = u != null && "/Items/" in u

/** aus dem Startbild gekommen und dasselbe Motiv: dessen großes Bild behalten, statt es in anderer Größe noch einmal zu laden */
private fun fromSpot(u: String?, d: String?): Boolean = u != null && u == at.romeserver.nativ.design.heroUrl(u) && "/w1920" in u && (d == null || d.substringAfterLast('/') == u.substringAfterLast('/'))

/** Platz von Knopf und Beschreibung, solange die Angaben unterwegs sind */
@Composable
private fun InfoWaits(modifier: Modifier) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    val pad = if (wide) 0.dp else Rs.layout.pad
    Column(modifier.widthIn(max = if (wide) 900.dp else androidx.compose.ui.unit.Dp.Infinity).fillMaxWidth().padding(horizontal = pad).padding(top = if (wide) 26.dp else 17.dp)) {
        Box(Modifier.width(170.dp).height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.07f)))
        Spacer(Modifier.height(34.dp))
        listOf(0.96f, 0.9f, 0.62f).forEach { w ->
            Box(Modifier.padding(start = if (wide) 0.dp else 7.dp, bottom = 13.dp).fillMaxWidth(w).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color.White.copy(alpha = 0.055f)))
        }
    }
}

/** Infozeile wie auf der Detailseite: Jahr, Laufzeit, ★ (dieselbe wie auf den Karten: [imdb], sonst Seerr, sonst TMDB), Tomate, Freigabe */
fun seerrMeta(d: SeerrTitle?, serie: Boolean, imdb: Double? = null): List<Meta> {
    if (d == null) return emptyList()
    val out = ArrayList<Meta>()
    d.jahr?.let { out += Meta.Text(it) }
    d.laufzeit?.let { m -> out += Meta.Text(at.romeserver.nativ.data.dauer(m)) }
    val stars = imdb ?: d.bewertungen.imdb?.wert ?: d.bewertung?.takeIf { it > 0 }
    if (stars != null) out += Meta.Stars(stars.toFloat())
    d.bewertungen.rt?.kritik?.let { out += Meta.Critics(it) }
    d.fsk?.let { out += Meta.Badge(it) }
    return out
}

/** Welche Staffel zuerst: die erste, die noch fehlt – ist nichts oder alles da, die erste */
internal fun firstSeason(ss: List<at.romeserver.nativ.data.SeerrSeason>): Int? =
    (if (ss.any { it.st == "verfuegbar" }) ss.firstOrNull { it.st.isEmpty() && it.folgen > 0 } else null)?.nr ?: ss.firstOrNull { it.nr > 0 }?.nr ?: ss.firstOrNull()?.nr

/** Schnitt der Folgen – erst sinnvoll, wenn die meisten eine Wertung haben */
internal fun seasonStars(l: List<at.romeserver.nativ.data.SeerrEpisode>): Double? =
    l.mapNotNull { it.wert }.takeIf { it.isNotEmpty() && it.size * 2 >= l.size }?.average()

/**
 * Staffeln wie auf der Detailseite der Bibliothek: oben die Auswahl, darunter in einer Zeile, was für die Staffel gilt, und ihre
 * Folgen als Bilder zum Wischen. Antippen öffnet das Blatt mit allen Folgen samt Text.
 */
@Composable
internal fun SeasonsPart(ui: SeerrUi, all: List<at.romeserver.nativ.data.SeerrSeason>, onPick: (Int) -> Unit, onOpen: (Int) -> Unit) {
    val c = Rs.colors
    val pad = Rs.layout.pad
    val nr = ui.pick ?: firstSeason(all) ?: return
    val s = all.firstOrNull { it.nr == nr } ?: return
    val info = ui.seasons[nr]
    Column(Modifier.fillMaxWidth().padding(bottom = 34.dp)) {
        at.romeserver.nativ.design.SectionHeader(if (all.size == 1) s.name else "Staffeln")
        if (all.size > 1) {
            val row = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = all.indexOfFirst { it.nr == nr }.let { if (it > 2) it - 1 else 0 })
            androidx.compose.foundation.lazy.LazyRow(state = row, contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                items(all.size, key = { all[it].nr }) { i -> SeasonChip(all[i], all[i].nr == nr) { onPick(all[i].nr) } }
            }
        }
        // immer gleich hoch – beim Wechseln verrutscht nichts
        Row(Modifier.padding(horizontal = pad).height(26.dp), verticalAlignment = Alignment.CenterVertically) {
            val n = info?.folgen?.size?.takeIf { it > 0 } ?: s.folgen
            val st = Rs.type.cardSub.copy(fontSize = if (Rs.layout.wide) 15.5.sp else 14.5.sp, lineHeight = 20.sp)
            RsText(listOfNotNull(if (n == 1) "1 Folge" else if (n > 1) "$n Folgen" else "Noch keine Folgen", s.jahr, info?.let { seasonStars(it.folgen) }?.let { "★ " + String.format(java.util.Locale.US, "%.1f", it) }).joinToString(" · "), st, c.textDim)
            if (s.st.isNotEmpty()) RsText("  ·  " + (seerrStatusText(s.st) ?: ""), st.copy(fontWeight = FontWeight.SemiBold), stateColor(s.st, c.accentText))
        }
        val w = at.romeserver.nativ.feature.detail.episodeCardWidth()
        androidx.compose.animation.AnimatedContent(
            nr to (info != null || ui.seasonErr[nr] != null), Modifier.padding(top = 10.dp),
            transitionSpec = { androidx.compose.animation.fadeIn(tween(220, 40)) togetherWith androidx.compose.animation.fadeOut(tween(140)) }, label = "folgen",
        ) { (k, _) ->
            val l = ui.seasons[k]?.folgen
            when {
                l == null && ui.seasonErr[k] != null || l != null && l.isEmpty() || s.folgen == 0 && l == null ->
                    if (ui.seasonErr[k] != null) RsText(ui.seasonErr[k]!!, Rs.type.body, c.textDim, Modifier.padding(horizontal = pad, vertical = 14.dp), maxLines = 3) else Spacer(Modifier.height(1.dp))
                else -> androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(16.dp), userScrollEnabled = l != null) {
                    if (l == null) items(3) { SeasonWait(w) } else items(l.size, key = { l[it].nr }) { i -> SeasonEpisode(l[i], w) { onOpen(k) } }
                }
            }
        }
    }
}

@Composable
private fun SeasonChip(s: at.romeserver.nativ.data.SeerrSeason, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    val bg by androidx.compose.animation.animateColorAsState(if (on) c.text.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.07f), tween(180), label = "chip")
    Row(Modifier.height(38.dp).clip(RoundedCornerShape(19.dp)).background(bg).rsPressable(onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        // schon da oder unterwegs: ein kleiner Punkt in der Farbe des Stands
        if (s.st.isNotEmpty()) { Box(Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape).background(stateColor(s.st, c.accentText))); Spacer(Modifier.width(8.dp)) }
        RsText(s.name, Rs.type.button.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), if (on) c.bg else c.text.copy(alpha = 0.85f), maxLines = 1)
    }
}

/** Folge wie in der Bibliothek, nur ohne Abspielen */
@Composable
private fun SeasonEpisode(e: at.romeserver.nativ.data.SeerrEpisode, w: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.width(w).rsPressable(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface), contentAlignment = Alignment.Center) {
            RsText(e.nr.toString(), Rs.type.pageTitle, c.textDim.copy(alpha = 0.35f))
            if (e.bild != null) RsImage(e.bild, Modifier.fillMaxSize())
            e.wert?.let { at.romeserver.nativ.feature.detail.RatingBadge(it.toFloat(), Modifier.align(Alignment.TopEnd).padding(8.dp)) }
        }
        RsText(e.name.ifBlank { "Folge ${e.nr}" }, Rs.type.cardTitle.copy(fontSize = 16.4.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold), c.text.copy(alpha = 0.9f), Modifier.padding(top = 11.dp), maxLines = 1)
        RsText(listOfNotNull("Folge ${e.nr}", e.laenge?.let { at.romeserver.nativ.data.dauer(it) }, e.datum?.let(::dayMid)).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 14.5.sp, lineHeight = 20.sp), c.textDim, Modifier.padding(top = 1.dp), maxLines = 1)
    }
}

@Composable
private fun SeasonWait(w: androidx.compose.ui.unit.Dp) {
    val c = Rs.colors
    Column(Modifier.width(w)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface))
        Box(Modifier.padding(top = 11.dp).height(21.dp), contentAlignment = Alignment.CenterStart) { Box(Modifier.width(w * 0.6f).height(13.dp).clip(RoundedCornerShape(4.dp)).background(c.surface)) }
        Box(Modifier.padding(top = 1.dp).height(20.dp), contentAlignment = Alignment.CenterStart) { Box(Modifier.width(w * 0.4f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(c.surface)) }
    }
}

/** „5. Mai 2023“ */
private fun dayMid(iso: String): String = runCatching {
    java.time.LocalDate.parse(iso.take(10)).format(java.time.format.DateTimeFormatter.ofPattern("d. MMM yyyy", java.util.Locale.GERMAN))
}.getOrDefault(iso)

/** Abschnitt: Überschrift wie die Reihen, Inhalt auf einer ruhigen Fläche */
@Composable
private fun Section(title: String, caption: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 30.dp)) {
        at.romeserver.nativ.design.SectionHeader(title, caption = caption)
        Column(Modifier.padding(horizontal = Rs.layout.pad).fillMaxWidth(), content = content)
    }
}

/** Knöpfe wie auf der Detailseite: Anfragen bzw. Ansehen, Trailer, ⋮ (Problem melden, Verwalten) */
@Composable
private fun SeerrActions(d: SeerrTitle, onRequest: () -> Unit, onLibrary: (String) -> Unit, onLink: (String) -> Unit, onMenu: (String) -> Unit, modifier: Modifier) {
    val c = Rs.colors
    var more by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val there = d.jf != null && (d.status == "verfuegbar" || d.status == "teilweise")
    val can = canRequest(d, false) || (d.darf.vierk && canRequest(d, true))
    val p = when { there -> Primary.ANSEHEN; can -> Primary.ANFRAGEN; else -> Primary.STAND }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (p) {
            // kein Abspielzeichen: der Knopf startet nichts, er führt zur Seite in der eigenen Bibliothek
            Primary.ANSEHEN -> PlayButton(if (d.art == "serie") "Zur Serie" else "Zum Film", Icons.AutoMirrored.Rounded.ArrowForward, Modifier.height(52.dp)) { onLibrary(d.jf!!) }
            Primary.ANFRAGEN -> PlayButton("Anfragen", Icons.Rounded.Add, Modifier.height(52.dp)) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onRequest() }
            Primary.STAND -> {
                val t = when {
                    !d.verknuepft -> "Nicht verbunden"
                    !d.darf.anfragen && d.status.isEmpty() -> "Nicht freigegeben"
                    else -> seerrStatusText(d.status) ?: "Angefragt"
                }
                Row(
                    Modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.07f)).padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Schedule, null, tint = c.textDim, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(8.dp))
                    RsText(t, Rs.type.button.copy(fontSize = 16.sp), c.textDim)
                }
            }
        }
        // schon da, aber es fehlen Staffeln (oder 4K): weitere anfragen
        if (p == Primary.ANSEHEN && can) CircleButton(Icons.Rounded.Add, "Weitere anfragen", size = 48.dp, onClick = onRequest)
        d.trailer?.let { url -> CircleButton(Icons.Rounded.Theaters, "Trailer", size = 48.dp) { onLink(url) } }
        val svc = arrName(d)
        val a = d.arr
        val items = buildList {
            if (d.darf.melden && d.medienId != null) add("melden" to "Problem melden")
            if (a?.suchen == true) add("suchen" to "In $svc suchen")
            a?.link?.let { add(it to "In $svc öffnen") }
            d.seerr?.let { add(it to "In Seerr öffnen") }
            if (d.darf.verwalten && d.medienId != null && d.status != "verfuegbar") add("verfuegbar" to "Als verfügbar markieren")
            // gibt es ihn in Radarr/Sonarr (geladen, wird geladen, teilweise): dort samt Dateien entfernen
            // Seerr-Admins oder wer das Recht „Aus Radarr/Sonarr entfernen“ hat (Berechtigungen)
            if ((d.darf.admin && d.medienId != null || a?.entfernen == true) && (a?.vorhanden == true || d.status == "verfuegbar" || d.status == "teilweise" || d.status == "laedt")) add("arrweg" to "Aus $svc entfernen")
            if (d.darf.verwalten && d.medienId != null) add("entfernen" to "Aus Seerr entfernen")
        }
        if (items.isNotEmpty()) Box {
            CircleButton(Icons.Rounded.MoreVert, "Mehr", size = 48.dp) { more = true }
            at.romeserver.nativ.design.RsMenu(more, { more = false }) {
                items.forEach { (k, l) ->
                    androidx.compose.material.DropdownMenuItem(onClick = { more = false; onMenu(k) }) {
                        RsText(l, Rs.type.body, if (k == "entfernen" || k == "arrweg") Status.bad else c.text)
                    }
                }
            }
        }
    }
}

/** Sammlung: breites Bild mit dem Namen – führt zu allen Teilen */
@Composable
private fun CollectionCard(s: at.romeserver.nativ.data.SeerrCollRef, modifier: Modifier, onClick: () -> Unit) {
    val c = Rs.colors
    Column(modifier) {
        RsText("Sammlung", Rs.type.sectionTitle, c.text, Modifier.padding(bottom = 12.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(2.4f).clip(RoundedCornerShape(14.dp)).background(c.surface).rsPressable(onClick)) {
            RsImage(s.hinter ?: s.poster, Modifier.fillMaxSize(), ground = false)
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
            RsText(s.name, Rs.type.button.copy(fontSize = 17.sp, lineHeight = 21.sp), Color.White, Modifier.align(Alignment.BottomStart).padding(14.dp), maxLines = 2)
        }
    }
}

/** Eckdaten als ruhige Zeilen: nur, was bei der Entscheidung hilft */
@Composable
private fun Facts(d: SeerrTitle, serie: Boolean, modifier: Modifier) {
    val c = Rs.colors
    val rows = buildList {
        if (d.regie.isNotEmpty()) add((if (serie) "Erfunden von" else "Regie") to d.regie.joinToString(", "))
        if (d.studio.isNotEmpty()) add((if (serie) "Sender" else "Studio") to d.studio.first())
        if (serie) d.naechste?.datum?.let { add("Nächste Folge" to dayDe(it)) }
        else {
            d.kino?.let { add("Im Kino" to dayDe(it)) }
            d.digital?.let { add("Digital" to dayDe(it)) }
        }
    }
    if (rows.isEmpty()) return
    Column(modifier) {
        rows.forEach { (k, v) ->
            Row(Modifier.padding(vertical = 3.dp)) {
                RsText(k, Rs.type.body.copy(fontSize = 15.sp), c.textDim, Modifier.width(118.dp))
                RsText(v, Rs.type.body.copy(fontSize = 15.sp), c.text.copy(alpha = 0.9f), Modifier.weight(1f), maxLines = 2)
            }
        }
    }
}

/** Blätter über der Seite: Anfragen (Staffeln, 4K, Erweitert) und Staffel (Folgen) */
@Composable
fun SeerrOverlays(
    ui: SeerrUi,
    onCloseSheet: () -> Unit,
    onToggle: (Int) -> Unit,
    onToggleAll: () -> Unit,
    on4k: (Boolean) -> Unit,
    onAdvanced: () -> Unit,
    onAdv: (AdvUi) -> Unit,
    onSend: () -> Unit,
    onCloseSeason: () -> Unit,
) {
    val open = ui.sheet || ui.season != null
    AnimatedVisibility(open, enter = fadeIn(tween(260)), exit = fadeOut(tween(220))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(remember { MutableInteractionSource() }, null) { if (ui.season != null) onCloseSeason() else onCloseSheet() })
    }
    // Inhalt bleibt beim Schließen stehen, bis das Blatt unten ist
    var last by remember { mutableStateOf(ui) }
    if (open) last = ui
    AnimatedVisibility(
        ui.sheet, enter = slideInVertically(tween(360, easing = RsMotion.sheet)) { it },
        exit = slideOutVertically(tween(250, easing = CubicBezierEasing(0.3f, 0.1f, 0.45f, 1f))) { it },
    ) {
        BottomSheet(onCloseSheet) { scroll -> RequestSheetBody(if (ui.sheet) ui else last, scroll, onToggle, onToggleAll, on4k, onAdvanced, onAdv, onSend) }
    }
    AnimatedVisibility(
        ui.season != null, enter = slideInVertically(tween(360, easing = RsMotion.sheet)) { it },
        exit = slideOutVertically(tween(250, easing = CubicBezierEasing(0.3f, 0.1f, 0.45f, 1f))) { it },
    ) {
        val s = ui.season ?: last.season
        if (s != null) BottomSheet(onCloseSeason, 1040.dp) { scroll -> SeasonSheetBody(s, scroll) }
    }
}

/** Blatt von unten: Griff, nach unten ziehen schließt (nur, wenn oben angekommen) */
@Composable
private fun BottomSheet(onClose: () -> Unit, max: androidx.compose.ui.unit.Dp = 720.dp, content: @Composable ColumnScope.(androidx.compose.foundation.ScrollState) -> Unit) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val scroll = rememberScrollState()
    val drop = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val shape = at.romeserver.nativ.design.sheetShape()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.sheetBox(max).fillMaxWidth()
                .heightIn(max = at.romeserver.nativ.platform.screenDp().height - top - 40.dp - if (at.romeserver.nativ.design.Rs.layout.wide) 60.dp else 0.dp)
                .graphicsLayer { translationY = drop.value }
                .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape).background(c.bg)
                .border(1.dp, Color.White.copy(alpha = 0.06f), shape)
                .clickable(remember { MutableInteractionSource() }, null) {}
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
            Box(Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(at.romeserver.nativ.design.gripTint(0.26f)))
            }
            content(scroll)
        }
    }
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
        if (free.isEmpty()) return (seerrStatusText(st) ?: "Alles angefragt") to false
        val n = ui.sel.size
        return when {
            n == 0 -> "Staffeln auswählen" to false
            n == free.size && n > 1 -> (if (ui.k4) "Alle in 4K anfragen" else "Alle Staffeln anfragen") to true
            n == 1 -> "Staffel ${ui.sel.first()} anfragen" to true
            else -> "$n Staffeln anfragen" to true
        }
    }
    if (st.isNotEmpty()) return (seerrStatusText(st) ?: "Angefragt") to false
    return (if (ui.k4) "In 4K anfragen" else "Anfragen") to true
}

/** Anfrage-Blatt (wie in der bisherigen App, 13b): Kopf mit Poster, Staffel-Zeilen zum Ankreuzen, 4K, Erweitert, Knopf unten */
@Composable
fun ColumnScope.RequestSheetBody(
    ui: SeerrUi, scroll: androidx.compose.foundation.ScrollState,
    onToggle: (Int) -> Unit, onToggleAll: () -> Unit, on4k: (Boolean) -> Unit, onAdvanced: () -> Unit, onAdv: (AdvUi) -> Unit, onSend: () -> Unit,
) {
    val c = Rs.colors
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val haptic = LocalHapticFeedback.current
    val r = ui.ref ?: return
    val d = ui.d ?: return
    Box(Modifier.weight(1f, fill = false)) {
        Column(Modifier.verticalScroll(scroll).padding(horizontal = 18.dp)) {
            Row(Modifier.padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(54.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(c.surface)) { RsImage(d.poster ?: r.poster, Modifier.fillMaxSize()) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    RsText(if (r.art == "serie") "Serie anfragen" else "Film anfragen", Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), c.accentText)
                    RsText(d.titel, Rs.type.groupTitle, c.text, maxLines = 2)
                    d.jahr?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim) }
                }
            }
            // Staffeln
            d.staffeln?.takeIf { it.isNotEmpty() }?.let { ss ->
                val free = ss.filter { (if (ui.k4) it.st4k else it.st).isEmpty() }
                Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RsText("Staffeln", Rs.type.groupTitle, c.text, Modifier.weight(1f))
                    if (free.size > 1 && ui.done == null) {
                        val all = ui.sel.containsAll(free.map { it.nr })
                        RsText(if (all) "Keine" else "Alle", Rs.type.button, c.accentText, Modifier.clip(RoundedCornerShape(8.dp)).rsPressable(onToggleAll).padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
                ss.forEach { s ->
                    val st = if (ui.k4) s.st4k else s.st
                    val can = st.isEmpty() && ui.done == null
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).rsPressable { if (can) onToggle(s.nr) }.padding(vertical = 8.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(38.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(5.dp)).background(c.surface)) { RsImage(s.poster ?: d.poster, Modifier.fillMaxSize()) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            RsText(s.name, Rs.type.button.copy(fontSize = 15.5.sp), c.text)
                            RsText(listOfNotNull(if (s.folgen > 0) "${s.folgen} Folgen" else null, s.jahr).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
                        }
                        if (st.isNotEmpty()) StatusPill(st) else Check(s.nr in ui.sel, enabled = can)
                    }
                }
            }
            if (d.darf.vierk || d.darf.erweitert) Spacer(Modifier.height(10.dp))
            if (d.darf.vierk && ui.done == null) ToggleLine("In 4K", null, ui.k4) { on4k(!ui.k4) }
            if (d.darf.erweitert && ui.done == null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(c.surface).rsPressable(onAdvanced).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RsText("Erweitert", Rs.type.button.copy(fontSize = 15.5.sp), c.text, Modifier.weight(1f))
                    val rot by androidx.compose.animation.core.animateFloatAsState(if (ui.adv.open) 180f else 0f, tween(220), label = "pfeil")
                    Icon(Icons.Rounded.ExpandMore, null, tint = c.textDim, modifier = Modifier.graphicsLayer { rotationZ = rot })
                }
                AnimatedVisibility(ui.adv.open, enter = androidx.compose.animation.expandVertically(tween(240)) + fadeIn(tween(200)), exit = androidx.compose.animation.shrinkVertically(tween(200)) + fadeOut(tween(150))) {
                    Advanced(ui.adv, onAdv)
                }
            }
            d.kontingent?.let { k ->
                RsText("Noch ${k.rest} von ${k.limit} Anfragen" + (k.tage?.let { " in $it Tagen" } ?: ""), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(top = 12.dp))
            }
            if ((if (ui.k4) d.auto4k else d.auto) && ui.done == null) RsText("Wird gleich geladen", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(10.dp))
        }
    }
    // unten fest: Anfragen
    Column(Modifier.fillMaxWidth().background(c.bg).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = bottom + 14.dp)) {
        ui.msg?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp), Status.bad, Modifier.padding(bottom = 8.dp), maxLines = 3) }
        val (label, ok) = footer(ui)
        val done = ui.done != null
        Row(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp))
                .background(if (ok) c.accentFill else if (done) Status.good.copy(alpha = 0.18f) else c.button)
                .graphicsLayer { alpha = if (ui.busy) 0.6f else 1f }
                .rsPressable { if (ok && !ui.busy) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onSend() } },
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (done) Icons.Rounded.Check else Icons.Rounded.Add, null, tint = if (ok) Rs.colors.onAccent else if (done) Status.good else c.textDim, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            RsText(label, Rs.type.button.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), if (ok) Rs.colors.onAccent else if (done) Status.good else c.textDim)
        }
    }
}

/** Staffel-Blatt: Kopf mit Poster, Text der Staffel, darunter die Folgen als ruhige Liste (Bild links, Text daneben) */
@Composable
fun ColumnScope.SeasonSheetBody(s: SeasonUi, scroll: androidx.compose.foundation.ScrollState) {
    val c = Rs.colors
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val info = s.info
    val wide = Rs.layout.wide
    Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(start = if (wide) 30.dp else 18.dp, end = if (wide) 30.dp else 18.dp, bottom = bottom + 18.dp)) {
        Row(Modifier.padding(top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(if (wide) 84.dp else 54.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(c.surface)) { RsImage(info?.poster ?: s.poster, Modifier.fillMaxSize()) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                RsText(info?.name?.ifBlank { null } ?: s.name, Rs.type.groupTitle, c.text, maxLines = 2)
                info?.let { RsText("${it.folgen.size} Folgen", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim) }
            }
        }
        info?.text?.takeIf { it.isNotBlank() }?.let { ExpandableText(it, Modifier.padding(top = 8.dp, bottom = 6.dp), lines = 3) }
        when {
            info != null -> info.folgen.forEach { e ->
                Row(Modifier.fillMaxWidth().padding(vertical = if (wide) 13.dp else 9.dp), verticalAlignment = if (wide) Alignment.CenterVertically else Alignment.Top) {
                    Box(Modifier.width(if (wide) 230.dp else 128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(9.dp)).background(c.surface), contentAlignment = Alignment.Center) {
                        RsText(e.nr.toString(), Rs.type.sectionTitle, c.textDim.copy(alpha = 0.5f))
                        if (e.bild != null) RsImage(e.bild, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(if (wide) 24.dp else 12.dp))
                    Column(Modifier.weight(1f)) {
                        BasicText("${e.nr}. ${e.name}", maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = RsFont.family, fontSize = if (wide) 18.sp else 15.sp, lineHeight = if (wide) 23.sp else 19.sp, fontWeight = FontWeight.SemiBold, color = c.text))
                        // wie bei den Folgen in der Bibliothek: „48 Min. · ★ 8.2 · 16.09.2026“
                        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            val st = TextStyle(fontFamily = RsFont.family, fontSize = if (wide) 14.5.sp else 12.5.sp, lineHeight = if (wide) 19.sp else 16.sp, color = c.textDim)
                            val parts = listOfNotNull(e.laenge?.let { at.romeserver.nativ.data.dauer(it) }, e.wert?.let { "★" }, e.datum?.let { dayShort(it) })
                            parts.forEachIndexed { i, p ->
                                if (i > 0) BasicText("  ·  ", style = st)
                                if (p == "★") {
                                    Icon(GoldStar, null, tint = Color.Unspecified, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(3.dp))
                                    BasicText(String.format(java.util.Locale.US, "%.1f", e.wert), style = st)
                                } else BasicText(p, style = st)
                            }
                        }
                        if (e.text.isNotBlank()) BasicText(e.text, Modifier.padding(top = 4.dp), maxLines = 3, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = RsFont.family, fontSize = if (wide) 15.5.sp else 13.sp, lineHeight = if (wide) 22.sp else 17.5.sp, color = c.textDim.copy(alpha = 0.9f)))
                    }
                }
            }
            s.err != null -> RsText(s.err, Rs.type.body, c.textDim, Modifier.padding(vertical = 20.dp), maxLines = 3)
            // Platzhalter in genau der Form der Folgen – beim Füllen verrutscht nichts
            else -> repeat(4) {
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    Box(Modifier.width(if (wide) 230.dp else 128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(9.dp)).background(c.surface))
                    Spacer(Modifier.width(if (wide) 24.dp else 12.dp))
                    Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxWidth(0.8f).height(13.dp).clip(RoundedCornerShape(4.dp)).background(c.surface))
                        Box(Modifier.fillMaxWidth(0.5f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(c.surface))
                        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(4.dp)).background(c.surface))
                    }
                }
            }
        }
    }
}

fun dayDe(iso: String): String = runCatching {
    java.time.LocalDate.parse(iso.take(10)).format(java.time.format.DateTimeFormatter.ofPattern("d. MMMM yyyy", java.util.Locale.GERMAN))
}.getOrDefault(iso)

private fun dayShort(iso: String): String = runCatching {
    java.time.LocalDate.parse(iso.take(10)).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"))
}.getOrDefault(iso)

/** Rückfrage vor etwas, das sich nicht einfach zurücknehmen lässt */
@Composable
fun ConfirmDialog(title: String, text: String, ok: String, danger: Boolean, onDismiss: () -> Unit, onOk: () -> Unit) {
    val c = Rs.colors
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).rsPressable(onDismiss).padding(28.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).rsPressable {}.padding(20.dp)) {
            RsText(title, Rs.type.groupTitle, c.text)
            RsText(text, Rs.type.body.copy(fontSize = 14.5.sp, lineHeight = 20.sp), c.textDim, Modifier.padding(top = 8.dp), maxLines = 5)
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Abbrechen", onClick = onDismiss)
                if (danger) Row(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(Status.badFill).rsPressable(onOk).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { RsText(ok, Rs.type.button.copy(fontSize = 14.sp), Color.White) }
                else SmallButton(ok, primary = true, onClick = onOk)
            }
        }
    }
}
