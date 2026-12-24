package at.romeserver.nativ.feature.requests

import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.RsDownloads
import at.romeserver.nativ.data.RsMe
import at.romeserver.nativ.data.RsRequest
import at.romeserver.nativ.data.RsRequests
import at.romeserver.nativ.data.SeerrGenre
import at.romeserver.nativ.data.SeerrGenres
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.data.SeerrSender
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.ui.BarSpace
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/*
 * Anfragen – vom Wichtigsten nach unten:
 *  1. „Top Empfehlung“: fünf persönlich ausgewählte Titel, groß, zum Durchwischen (sie wechseln langsam von selbst) und bei
 *     jedem Besuch andere – mit „Anfragen“ direkt dort.
 *  2. Die eigenen (Admins: die letzten) Anfragen – was man angefragt hat, will man als Nächstes wiederfinden.
 *  3. Persönliches: „Für dich“ (je Karte „wie …“), „Weil du … gesehen hast“, das Lieblingsgenre.
 *  4. Genau eine Reihe „Gerade angesagt“ als Rangliste mit großen Zahlen (Filme/Serien).
 *  5. „Demnächst“: neue Folgen, Angefragtes und Neuerscheinungen – alles davon auch im Kalender.
 *  6. Stöbern wie gehabt: Film- und Serien-Genres, Studios, Sender.
 * Was schon da oder angefragt ist, trägt ein Zeichen am Poster. Alles erscheint sofort aus dem Zwischenspeicher.
 */

@Immutable
data class RequestsState(
    val me: RsMe? = null,
    /** Vermittler nicht erreichbar (und nichts gemerkt) */
    val down: Boolean = false,
    val req: RsRequests? = null,
    val trending: List<SeerrItem>? = null,
    val kino: List<SeerrItem>? = null,
    val tvbald: List<SeerrItem>? = null,
    val genres: SeerrGenres? = null,
    val sender: SeerrSender? = null,
    val fy: ForYou.Result? = null,
    /** „“ alle · „film“ · „serie“ */
    val filter: String = "",
    val activeDownloads: Int = 0,
    /** Rangliste: Trends (zwei Seiten) je Art, aufgefüllt mit „Beliebt“ – je zehn */
    val rankFilme: List<SeerrItem>? = null,
    val rankSerien: List<SeerrItem>? = null,
    /** welche Rangliste gezeigt wird: „film“ oder „serie“ */
    val rank: String = "film",
    /** Demnächst: neue Folgen und angefragte Titel mit Termin */
    val soon: List<at.romeserver.nativ.data.CalEntry>? = null,
    /** Am besten bewertet (Filme und Serien abwechselnd) */
    val top: List<SeerrItem>? = null,
    /** Top bewertet je Art, und welche gezeigt wird („film“/„serie“) */
    val topFilme: List<SeerrItem>? = null,
    val topSerien: List<SeerrItem>? = null,
    val topArt: String = "film",
    /** Empfehlung der Woche und warum */
    val pick: SeerrItem? = null,
    /** die Empfehlungen oben, zum Durchwischen (die erste ist [pick]) */
    val picks: List<SeerrItem> = emptyList(),
    val pickWhy: String? = null,
    /** warum empfohlen, je Titel im Startbild („film:123“) */
    val whys: Map<String, String> = emptyMap(),
    /** neue Staffeln und Lücken in Filmreihen (aus der eigenen Bibliothek) */
    val gaps: LibraryGaps.Result? = null,
    /** laufende Downloads – für den Fortschritt auf den Anfragen */
    val dl: List<at.romeserver.nativ.data.DlEntry> = emptyList(),
    /** angekommen und noch nicht angesehen/weggetippt */
    val arrived: List<RsRequest> = emptyList(),
    /** Vorname für die Begrüßung */
    val name: String = "",
    /** zählt hoch, wenn etwas weggetippt wurde (damit neu abgeleitet wird) */
    val tick: Int = 0,
    /** wie viele Lieblingstitel unter „Was gefällt dir?“ gewählt sind */
    val picked: Int = 0,
)

/** zehn für die Rangliste: erst die Trends dieser Art, dann – falls zu wenige – die beliebtesten */
fun rankOf(trend: List<SeerrItem>, popular: List<SeerrItem>, art: String): List<SeerrItem> =
    (trend.filter { it.art == art } + popular.map { it.copy(art = art) }).filter { it.poster != null }.distinctBy { it.tmdb }.take(10)

/** zwei Listen abwechselnd (Film, Serie, Film …), ohne Doppelte */
fun interleave(a: List<SeerrItem>, b: List<SeerrItem>): List<SeerrItem> =
    (0 until maxOf(a.size, b.size)).flatMap { i -> listOfNotNull(a.getOrNull(i), b.getOrNull(i)) }.filter { it.poster != null }.distinctBy { it.art + it.tmdb }

class RequestsViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(takeReady(graph) ?: fromCache(graph))
    val state: StateFlow<RequestsState> = _state

    /** Rechner: fertig abgeleitet, gerechnet neben der Oberfläche (dort kostete jede eintreffende Antwort ein paar Bilder) */
    val shown: StateFlow<RequestsState> by lazy {
        _state.map { derive(it) }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, derive(_state.value))
    }

    companion object {
        const val REQ = "/anfragen?filter=alle&seite=1"
        @Volatile private var ready: Pair<String?, RequestsState>? = null
        private fun takeReady(graph: AppGraph) = ready?.takeIf { it.first == graph.sessions.session.value?.userId }?.second.also { ready = null }

        /** Rechner: Gemerktes schon kurz nach dem Start entpacken – die Seite steht beim ersten Öffnen im ersten Bild */
        fun prepare(graph: AppGraph) { ready = graph.sessions.session.value?.userId to fromCache(graph) }

    private fun fromCache(graph: AppGraph): RequestsState {
        val rs = graph.rs
        fun l(k: String) = rs.peek<SeerrList>("/seerr/entdecken?liste=$k")?.first?.ergebnisse
        val tr = l("trending").orEmpty() + l("trending&seite=2").orEmpty()
        return RequestsState(
            rankFilme = if (tr.isEmpty()) null else rankOf(tr, l("filme").orEmpty(), "film"),
            rankSerien = if (tr.isEmpty()) null else rankOf(tr, l("serien").orEmpty(), "serie"),
            soon = upcomingCache,
            gaps = LibraryGaps.cached(graph),
            dl = rs.peek<RsDownloads>("/downloads")?.first?.eintraege.orEmpty(),
            name = graph.sessions.session.value?.userName.orEmpty(),
            top = l("filme&sort=bewertung")?.let { f -> interleave(f, l("serien&sort=bewertung").orEmpty()) },
            topFilme = TOP_PAGES.mapNotNull { p -> l("filme&sort=bewertung$p") }.flatten().takeIf { it.isNotEmpty() }?.map { it.copy(art = "film") },
            topSerien = TOP_PAGES.mapNotNull { p -> l("serien&sort=bewertung$p") }.flatten().takeIf { it.isNotEmpty() }?.map { it.copy(art = "serie") },
            me = rs.me.value,
            req = rs.peek<RsRequests>(REQ)?.first,
            trending = rs.peek<SeerrList>("/seerr/entdecken?liste=trending")?.first?.ergebnisse,
            kino = rs.peek<SeerrList>("/seerr/entdecken?liste=kino")?.first?.ergebnisse,
            tvbald = rs.peek<SeerrList>("/seerr/entdecken?liste=tvbald")?.first?.ergebnisse,
            genres = rs.peek<SeerrGenres>("/seerr/genres")?.first,
            sender = rs.peek<SeerrSender>("/seerr/sender")?.first,
            fy = ForYou.cached(graph),
            picked = ForYou.picks(graph).size,
            activeDownloads = rs.peek<RsDownloads>("/downloads")?.first?.eintraege?.count { it.zustand == "laedt" || it.zustand == "wartet" } ?: 0,
        )
    }
    }

    private var last = 0L

    init {
        // etwas geschaut: „Für dich“ im Hintergrund neu rechnen (höchstens alle 15 Minuten) – so wandert Gesehenes raus
        // und Neues kommt rein, ohne dass man die Seite selbst neu laden muss
        viewModelScope.launch {
            var lastFy = 0L
            graph.playChanged.collect { t ->
                if (t <= 0 || t - lastFy < 15 * 60_000L) return@collect
                lastFy = t
                runCatching { ForYou.compute(graph, force = true) }.getOrNull()?.let { r -> _state.value = _state.value.copy(fy = r) }
            }
        }
        // „Was gefällt dir?“ gespeichert: neue Empfehlungen übernehmen (gerechnet wird dort im Hintergrund)
        viewModelScope.launch {
            graph.tasteChanged.collect { t ->
                if (t > 0) _state.value = _state.value.copy(fy = ForYou.cached(graph) ?: _state.value.fy, picked = ForYou.picks(graph).size, tick = _state.value.tick + 1)
            }
        }
    }

    /** beim Öffnen des Bereichs: still erneuern (höchstens alle 20 s) */
    fun refresh(force: Boolean = false) {
        // neuer Besuch: oben dürfen andere Empfehlungen stehen (nie, während man gerade hinsieht)
        if (System.currentTimeMillis() - chosenAt > 10 * 60_000L) chosen = emptyList()
        if (!force && System.currentTimeMillis() - last < 20_000) return
        last = System.currentTimeMillis()
        val rs = graph.rs
        viewModelScope.launch {
            // wer man ist, weiß die App vom letzten Mal: alles gleich holen, nicht erst darauf warten (spart eine ganze Runde)
            val fresh = async { rs.refreshMe() }
            val known = _state.value.me
            val m = known ?: fresh.await() ?: run {
                if (rs.down.value) _state.value = _state.value.copy(down = _state.value.req == null && _state.value.trending == null)
                return@launch
            }
            if (known == null) _state.value = _state.value.copy(me = m, down = false)
            else launch {
                val n = fresh.await()
                _state.value = if (n != null) _state.value.copy(me = n, down = false) else _state.value.copy(down = rs.down.value && _state.value.req == null && _state.value.trending == null)
            }
            val jobs = buildList {
                if (m.dienste.seerr) {
                    add(async { runCatching { rs.get<RsRequests>(REQ) }.onSuccess { r -> _state.value = _state.value.copy(req = r) } })
                    // Rangliste: zwei Seiten Trends + Beliebt je Art (falls eine Art in den Trends zu kurz kommt)
                    add(async {
                        val parts = listOf("trending", "trending&seite=2", "filme", "serien").map { k -> async { runCatching { rs.get<SeerrList>("/seerr/entdecken?liste=$k") }.getOrNull()?.ergebnisse } }.awaitAll()
                        val tr = parts[0].orEmpty() + parts[1].orEmpty()
                        if (tr.isNotEmpty()) _state.value = _state.value.copy(rankFilme = rankOf(tr, parts[2].orEmpty(), "film"), rankSerien = rankOf(tr, parts[3].orEmpty(), "serie"))
                    })
                    add(async {
                        // vier Seiten je Art: oben stehen bei TMDB viele neue Titel mit wenigen Stimmen und Anime –
                        // nach dem Aussieben (siehe classic) sollen noch gut zehn echte Bestenlisten-Titel bleiben
                        suspend fun pages(k: String) = TOP_PAGES.map { p -> async { runCatching { rs.get<SeerrList>("/seerr/entdecken?liste=$k&sort=bewertung$p") }.getOrNull()?.ergebnisse } }
                            .awaitAll().filterNotNull().takeIf { it.isNotEmpty() }?.flatten()
                        val f = async { pages("filme") }
                        val se = async { pages("serien") }
                        val a = f.await(); val b = se.await()
                        if (a != null || b != null) _state.value = _state.value.copy(
                            top = interleave(a.orEmpty(), b.orEmpty()),
                            topFilme = a?.map { it.copy(art = "film") } ?: _state.value.topFilme,
                            topSerien = b?.map { it.copy(art = "serie") } ?: _state.value.topSerien,
                        )
                    })
                    add(async { runCatching { rs.get<SeerrGenres>("/seerr/genres") }.onSuccess { g -> _state.value = _state.value.copy(genres = g) } })
                    add(async { runCatching { rs.get<SeerrSender>("/seerr/sender") }.onSuccess { g -> _state.value = _state.value.copy(sender = g) } })
                    add(async { ForYou.compute(graph)?.let { r -> _state.value = _state.value.copy(fy = r) } })
                    add(async { runCatching { LibraryGaps.compute(graph) }.getOrNull()?.let { r -> _state.value = _state.value.copy(gaps = r) } })
                }
                // Demnächst (auch ohne Seerr: neue Folgen aus der Bibliothek)
                add(async { upcomingEntries(graph)?.let { l -> _state.value = _state.value.copy(soon = l) } })
                if (m.rechte.downloads != "aus" && (m.dienste.sab || m.dienste.sonarr || m.dienste.radarr)) {
                    add(async {
                        runCatching { rs.get<RsDownloads>("/downloads") }.onSuccess { d ->
                            _state.value = _state.value.copy(dl = d.eintraege, activeDownloads = d.eintraege.count { it.zustand == "laedt" || it.zustand == "wartet" })
                        }
                    })
                }
            }
            jobs.awaitAll()
            // was oben steht, schon vorbereiten – beim Antippen ist die Seite dann sofort vollständig
            if (m.dienste.seerr) _state.value.let { s -> graph.seerrWarm.ahead(chosen + s.fy?.items.orEmpty().take(6) + s.rankFilme.orEmpty().take(3) + s.rankSerien.orEmpty().take(3)) }
        }
    }

    @Volatile private var chosen: List<SeerrItem> = emptyList()
    @Volatile private var chosenAt = 0L

    /**
     * Fünf Empfehlungen für oben. Sie bleiben, solange man auf der Seite ist, und wechseln beim nächsten Besuch: was zuletzt
     * oben stand, zählt deutlich weniger (je länger her, desto mehr wieder), dazu etwas Zufall.
     */
    private fun choose(pool: List<SeerrItem>, score: (SeerrItem) -> Double): List<SeerrItem> {
        fun key(x: SeerrItem) = x.art + x.tmdb
        val keep = chosen.mapNotNull { c -> pool.firstOrNull { key(it) == key(c) } }
        if (keep.isNotEmpty() && keep.size >= minOf(3, pool.size)) { chosen = keep; return keep }
        val before = graph.prefs.getString("anf-oben", null)?.split(',').orEmpty()
        val rnd = kotlin.random.Random(System.nanoTime())
        val left = pool.associateWith { x ->
            val i = before.indexOf(key(x))
            (0.3 + score(x).coerceAtLeast(0.0)) * (if (i < 0) 1.0 else 0.2 + 0.6 * i / 20.0) * (0.8 + 0.4 * rnd.nextDouble())
        }.toMutableMap()
        val out = ArrayList<SeerrItem>()
        while (out.size < 5 && left.isNotEmpty()) {
            // Filme und Serien mischen: dreimal dieselbe Art hintereinander nur, wenn es nichts anderes gibt
            val same = out.takeLast(2).map { it.art }.distinct().singleOrNull()?.takeIf { out.size >= 2 }
            val x = left.maxBy { (k, v) -> if (k.art == same) v * 0.4 else v }.key
            left.remove(x); out += x
        }
        chosen = out; chosenAt = System.currentTimeMillis()
        graph.prefs.edit().putString("anf-oben", (out.map(::key) + before).distinct().take(20).joinToString(",")).apply()
        return out
    }

    fun filter(f: String) { _state.value = _state.value.copy(filter = f) }

    fun rank(r: String) { _state.value = _state.value.copy(rank = r) }

    fun topArt(r: String) { _state.value = _state.value.copy(topArt = r) }

    /** Fortschritt der Downloads still nachladen, solange etwas angefragt lädt (alle 5 s, nur bei offener Seite) */
    suspend fun pollDownloads() {
        runCatching { graph.rs.get<RsDownloads>("/downloads") }.onSuccess { d ->
            _state.value = _state.value.copy(dl = d.eintraege, activeDownloads = d.eintraege.count { it.zustand == "laedt" || it.zustand == "wartet" })
        }
    }

    /** „Neu für dich da“ wegtippen oder angesehen */
    fun ack(id: Int) {
        val set = (graph.prefs.getStringSet("anf-da", emptySet()).orEmpty() + id.toString())
        graph.prefs.edit().putStringSet("anf-da", set).apply()
        _state.value = _state.value.copy(tick = _state.value.tick + 1)
    }

    /**
     * Abgeleitetes: Empfehlungen oben und „Neu für dich da“.
     *
     * Empfehlungen – nicht nur aus dem, was man geschaut hat: persönlich (Platz in „Für dich“), gerade angesagt
     * (Platz in der Rangliste) und gut bewertet zählen zusammen; wer in beidem vorkommt, bekommt einen Bonus. Dazu nur
     * Titel mit Bild und Text, die noch nicht da oder angefragt sind. Bei jedem Besuch andere (siehe choose).
     */
    fun derive(st: RequestsState): RequestsState {
        val now = java.time.LocalDate.now()
        fun ok(x: SeerrItem) = x.hinter != null && x.poster != null && x.text.isNotBlank() && x.status.isEmpty() && x.jf == null
        val year = now.year
        // wie frisch: dieses/letztes Jahr voll, bis 6 Jahre halb, älter nichts
        fun fresh(x: SeerrItem) = x.jahr?.take(4)?.toIntOrNull()?.let { y -> when { y >= year - 2 -> 1.0; y >= year - 6 -> 0.5; else -> 0.0 } } ?: 0.0
        val personal = st.fy?.items.orEmpty().take(20).withIndex().associate { (i, x) -> x.art + x.tmdb to i }
        val trend = (st.rankFilme.orEmpty().withIndex() + st.rankSerien.orEmpty().withIndex()).associate { (i, x) -> x.art + x.tmdb to i }
        // Kandidaten: angesagt, neu oder ein echter Klassiker (≥ 7,8 bei vielen Stimmen) – eine alte Sitcom, die nur zur
        // Watch-History passt, ist keine „Empfehlung der Woche“ (dafür gibt es „Für dich“)
        // Kandidaten: vor allem „Für dich“ (eigene Vorlieben, beste zuerst); Trends nur, wenn sie auch persönlich passen –
        // oder als Ersatz, solange es noch nichts Persönliches gibt. Uralt (älter als 25 Jahre) kommt nicht nach oben.
        fun recentEnough(x: SeerrItem) = (x.jahr?.take(4)?.toIntOrNull() ?: year) >= year - 25
        // ganz oben nur, was wirklich taugt: bekannt, gut bewertet (bereinigt um die Stimmen), kein Anime/Fernes, deutscher Text
        val mine = st.fy?.items.orEmpty().take(20).filter { ok(it) && recentEnough(it) && ForYou.heroWorthy(it) }
        val hot = (st.rankFilme.orEmpty() + st.rankSerien.orEmpty()).filter { ok(it) && ForYou.heroWorthy(it) }
        val pool = (if (mine.size >= 5) mine + hot.filter { x -> personal.containsKey(x.art + x.tmdb) } else mine + hot).distinctBy { it.art + it.tmdb }
        fun score(x: SeerrItem): Double {
            val k = x.art + x.tmdb
            val p = personal[k]?.let { 1.0 - it / 20.0 } ?: 0.0
            val t = trend[k]?.let { 1.0 - it / 10.0 } ?: 0.0
            val q = if (x.stimmen >= 100) (((x.bewertung ?: 0.0) - 6.0) / 3.0).coerceIn(0.0, 1.0) else 0.0
            // englischer Inhaltstext = keine deutsche Fassung bei TMDB → eher nicht ganz oben zeigen
            val de = if (looksEnglish(x.text)) -0.15 else 0.0
            return 0.6 * p + 0.12 * t + 0.1 * q + 0.18 * fresh(x) + de
        }
        fun why(x: SeerrItem): String {
            val k = x.art + x.tmdb
            val w = st.fy?.wegen?.get(k)
            return when {
                k in personal && k in trend && w != null -> "Gerade angesagt – und passt zu „$w“"
                k in personal && w != null -> "Weil du „$w“ geschaut hast"
                k in trend -> "Diese Woche überall gefragt"
                else -> "Hervorragend bewertet"
            }
        }
        var out = st
        // gewählt wird erst, wenn die Trends da sind (sonst gewönne, was zufällig zuerst geladen war)
        if (pool.isNotEmpty() && st.rankFilme != null) {
            val l = choose(pool, ::score)
            out = out.copy(pick = l.firstOrNull(), picks = l, pickWhy = l.firstOrNull()?.let(::why), whys = l.associate { it.spotId() to why(it) })
        }
        // „Neu für dich da“: eigene Anfragen, die angekommen sind. Beim allerersten Mal gilt alles schon Vorhandene als gesehen.
        val rq = st.req
        if (rq != null) {
            val done = rq.eintraege.filter { it.eigen && (it.status == "verfuegbar" || it.status == "teilweise") }
            if (!graph.prefs.contains("anf-da")) graph.prefs.edit().putStringSet("anf-da", done.map { it.id.toString() }.toSet()).apply()
            val ack = graph.prefs.getStringSet("anf-da", emptySet()).orEmpty()
            out = out.copy(arrived = done.filter { it.id.toString() !in ack }.take(2))
        }
        return out
    }
}

@Composable
fun RequestsRoute(graph: AppGraph, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit, onSearch: () -> Unit) {
    val vm: RequestsViewModel = viewModel(factory = viewModelFactory { initializer { RequestsViewModel(graph) } })
    val desk = graph.platform.isDesktop
    val raw by (if (desk) vm.shown else vm.state).collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }
    val st = remember(raw) { if (desk) raw else vm.derive(raw) }
    // hier gesehen → keine Benachrichtigung mehr dafür
    LaunchedEffect(st.arrived) { if (st.arrived.isNotEmpty()) graph.news.seen(st.arrived.map { it.id }) }
    // lädt etwas Angefragtes: Fortschritt alle 5 s still nachladen (nur solange die Seite offen ist)
    val loading = st.req?.eintraege?.any { it.status == "laedt" } == true
    LaunchedEffect(loading) { while (loading) { kotlinx.coroutines.delay(5_000); vm.pollDownloads() } }
    // die Seite nimmt die Stimmung der Empfehlung der Woche an – jede Woche ein anderes Gesicht
    val look by graph.look.look.collectAsStateWithLifecycle()
    val pk = st.pick
    // am Rechner bleibt der Grund wie auf der Startseite: das Umfärben baute beim Öffnen die ganze Seite mehrmals neu auf
    val moodKey = pk?.takeIf { !desk }?.let { "sq:${it.art}:${it.tmdb}" }
    var mood by androidx.compose.runtime.remember(moodKey) { androidx.compose.runtime.mutableStateOf(moodKey?.let { graph.look.cached(it) }) }
    LaunchedEffect(moodKey, look.mood) {
        if (moodKey == null || look.mood == at.romeserver.nativ.data.MoodMode.AUS) return@LaunchedEffect
        graph.look.moodOf(moodKey, pk?.hinter, pk?.poster)?.let { mood = it }
    }
    val colors = at.romeserver.nativ.design.animated(if (look.mood == at.romeserver.nativ.data.MoodMode.AUS) Rs.colors else Rs.colors.withMood(mood))
    androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalRsColors provides colors) {
    RequestsContent(
        st,
        onItem = { openSeerr(it.ref()) },
        onAdd = { openSeerr(it.ref().copy(request = true)) },
        onRequest = { r -> requestTap(r, open, openSeerr) },
        onList = { k, t ->
            // Studio/Sender: das Logo kommt mit auf die Seite
            val id = k.substringAfter('-').toIntOrNull()
            val logo = when {
                k.startsWith("st-") -> st.sender?.studios?.firstOrNull { it.id == id }?.logo
                k.startsWith("nw-") -> st.sender?.sender?.firstOrNull { it.id == id }?.logo
                else -> null
            }
            open(Route.SeerrList(k, t, logo))
        },
        onAllRequests = { open(Route.MyRequests) },
        onDownloads = { open(Route.Downloads) },
        onCalendar = { open(Route.Calendar) },
        onRetry = { vm.refresh(force = true) },
        onRank = vm::rank,
        onTopArt = vm::topArt,
        onSoon = { e ->
            if (e.kind == at.romeserver.nativ.data.Kind.EPISODE) open(Route.Episode(e.id, e.sub, e.imageUrl, seriesHint = e.seriesId))
            else e.tmdb?.let { openSeerr(SeerrRef(e.art ?: "film", it, e.title, e.poster, e.imageUrl, e.status)) }
        },
        // „Neu für dich da – ansehen“ führt direkt in die Bibliothek
        onArrived = { r -> vm.ack(r.id); r.jfId?.let { open(Route.Detail(dashed(it), r.titel, r.poster, null)) } ?: requestTap(r, open, openSeerr) },
        onDismiss = { r -> vm.ack(r.id) },
        onGap = { x -> openSeerr(x.ref()) },
        onReihe = { r -> open(Route.SeerrCollection(r.id, r.name, r.poster, r.hinter)) },
        onTaste = { open(Route.Taste) },
    )
    }
}

/**
 * Anfrage antippen: immer die Seerr-Seite – dort lässt sich weiter anfragen und verwalten (z. B. weitere Staffeln);
 * „Ansehen“ führt von dort in die Bibliothek. Nur ohne TMDB-Nummer direkt zur Bibliothek.
 */
fun requestTap(r: RsRequest, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit) {
    val t = r.tmdb
    if (t != null) openSeerr(SeerrRef(r.art, t, r.titel, r.poster, r.hinter, r.status))
    else r.jfId?.let { open(Route.Detail(dashed(it), r.titel, r.poster, null)) }
}

/** Seerr liefert Jellyfin-Kennungen ohne Bindestriche */
fun dashed(id: String): String =
    if (id.length == 32 && !id.contains('-')) "${id.substring(0, 8)}-${id.substring(8, 12)}-${id.substring(12, 16)}-${id.substring(16, 20)}-${id.substring(20)}" else id

@Composable
fun RequestsContent(
    st: RequestsState,
    onItem: (SeerrItem) -> Unit,
    onAdd: (SeerrItem) -> Unit = onItem,
    onRequest: (RsRequest) -> Unit,
    onList: (String, String) -> Unit,
    onAllRequests: () -> Unit,
    onDownloads: () -> Unit,
    onCalendar: () -> Unit,
    onRetry: () -> Unit,
    onRank: (String) -> Unit = {},
    onTopArt: (String) -> Unit = {},
    onSoon: (at.romeserver.nativ.data.CalEntry) -> Unit = {},
    onArrived: (RsRequest) -> Unit = onRequest,
    onDismiss: (RsRequest) -> Unit = {},
    onGap: (SeerrItem) -> Unit = onItem,
    onReihe: (LibraryGaps.Reihe) -> Unit = {},
    onTaste: () -> Unit = {},
) {
    if (Rs.layout.wide) {
        RequestsWide(st, onItem, onAdd, onRequest, onList, onAllRequests, onDownloads, onCalendar, onRetry, onRank, onTopArt, onArrived, onDismiss, onGap, onReihe, onTaste)
        return
    }
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val me = st.me
    val dlOk = me != null && me.rechte.downloads != "aus" && (me.dienste.sab || me.dienste.sonarr || me.dienste.radarr)
    val seerrOn = me?.dienste?.seerr != false && !st.down
    val list = rememberLazyListState()
    val wideList = Rs.layout.wide
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + BarSpace + 16.dp)) {
            // 1) Empfehlung der Woche – fester Platz, auch solange sie noch lädt (nichts springt)
            if (seerrOn) item(key = "hero") {
                val picks = st.picks.ifEmpty { listOfNotNull(st.pick) }
                androidx.compose.animation.AnimatedContent(
                    picks, contentKey = { l -> l.map { x -> x.art + x.tmdb } },
                    transitionSpec = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(380)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)) },
                    label = "empfehlungen",
                ) { l ->
                    val m = Modifier.padding(top = top + if (Rs.layout.wide) 84.dp else 74.dp, bottom = 34.dp)
                    if (l.isNotEmpty()) HeroPager(l, m, onOpen = onItem, onRequest = onAdd)
                    else Box(m.padding(horizontal = Rs.layout.pad).fillMaxWidth().aspectRatio(heroRatio()).clip(RoundedCornerShape(24.dp)).background(c.surface))
                }
            } else item(key = "top") { Spacer(Modifier.height(top + 74.dp)) }
            // Hinweise statt Inhalt
            when {
                st.down -> item(key = "down") {
                    EmptyNote(
                        title = "Anfragen sind gerade nicht erreichbar",
                        text = "Der Romeserver-Vermittler antwortet nicht. Läuft er auf dem Server (Port 8099)?",
                        action = "Erneut versuchen", onAction = onRetry,
                    )
                }
                me != null && !me.dienste.seerr -> item(key = "noseerr") {
                    EmptyNote(icon = Icons.Rounded.LinkOff, title = "Seerr ist nicht eingerichtet", text = "Auf diesem Server gibt es keine Anfragen." + if (dlOk) " Downloads findest du oben." else "")
                }
            }
            val rq = st.req
            if (rq != null && !rq.verknuepft) item(key = "note") {
                Box(Modifier.padding(horizontal = Rs.layout.pad).padding(bottom = 22.dp).fillMaxWidth().clip(RsShapes.card).background(c.surface).padding(14.dp)) {
                    RsText("Dein Konto ist noch nicht mit Seerr verbunden. Melde dich einmal bei Seerr mit deinem Jellyfin-Konto an.", Rs.type.body.copy(fontSize = 14.sp, lineHeight = 20.sp), c.textDim, maxLines = 4)
                }
            }
            // angekommen: die Belohnung zuerst
            if (wideList) items(st.arrived.chunked(2), key = { "da" + it.first().id }) { l ->
                Row(Modifier.padding(horizontal = Rs.layout.pad).padding(bottom = 19.dp).animateItem(), horizontalArrangement = Arrangement.spacedBy(19.dp)) {
                    l.forEach { r -> ArrivedCard(r, onPlay = { onArrived(r) }, onDismiss = { onDismiss(r) }, modifier = Modifier.weight(1f)) }
                    if (l.size == 1) Spacer(Modifier.weight(1f))
                }
            } else items(st.arrived, key = { "da" + it.id }) { r ->
                ArrivedCard(r, onPlay = { onArrived(r) }, onDismiss = { onDismiss(r) }, modifier = Modifier.padding(bottom = 14.dp).animateItem())
            }
            if (st.arrived.isNotEmpty()) item(key = "da-gap") { Spacer(Modifier.height(20.dp)) }
            // 2) der Weg der eigenen Anfragen
            if (rq != null) {
                if (rq.eintraege.isNotEmpty()) item(key = "req") {
                    Chapter(
                        if (rq.alle) "Letzte Anfragen" else "Deine Anfragen", rq.eintraege, key = { it.id },
                        caption = rq.zahl?.wartet?.takeIf { it > 0 && rq.entscheiden }?.let { if (it == 1) "1 wartet auf dich" else "$it warten auf dich" }, onAll = onAllRequests, gap = 12.dp,
                    ) { r ->
                        val mine = st.dl.filter { r.tmdb != null && it.tmdb == r.tmdb }
                        val pct = mine.takeIf { it.isNotEmpty() }?.map { it.prozent }?.average()
                        val eta = mine.mapNotNull { it.eta }.maxOrNull()
                        JourneyCard(r, at.romeserver.nativ.design.tileDp(264.dp), showWho = rq.alle, pct = pct, eta = eta) { onRequest(r) }
                    }
                }
            } else if (seerrOn) item(key = "sk0") { ShelfSkeleton(wide = true) }
            // 3) persönlich
            val fy = st.fy
            val heroKey = st.pick?.let { it.art + it.tmdb }
            val fyItems = fy?.items?.filter { it.art + it.tmdb != heroKey }.orEmpty()
            // noch nichts unter „Was gefällt dir?“ gewählt: freundlich darum bitten (die History ist nicht immer die eigene)
            if (seerrOn && st.picked == 0 && rq?.verknuepft != false) item(key = "taste") {
                TastePrompt(fyItems.mapNotNull { it.poster }.take(3), onTaste, Modifier.padding(bottom = 30.dp))
            }
            if (fyItems.isNotEmpty()) item(key = "fy") {
                Chapter("Für dich", fyItems, key = { it.art + it.tmdb }, onAll = if (st.picked > 0) onTaste else null, allLabel = "Anpassen") { x -> SeerrCard(x, 142.dp * Rs.layout.cards) { onItem(x) } }
            } else if (seerrOn && fy == null) item(key = "sk1") { ShelfSkeleton() }
            // „Weil du …“: was oben schon steht (Empfehlung, die ersten von „Für dich“, die Reihe davor), nicht noch einmal
            val seen = HashSet<String>().apply { heroKey?.let(::add); fyItems.take(10).forEach { add(it.art + it.tmdb) } }
            val gp = st.gaps
            val ns = gp?.seasons.orEmpty()
            val rh = gp?.reihen.orEmpty()
            // Filmreihen: je Reihe eine Karte (da / fehlt), zwischen den „Weil du …“-Reihen – lockert die Poster-Reihen auf
            var rhDone = rh.isEmpty()
            val reihen: () -> Unit = {
                if (!rhDone) { rhDone = true; item(key = "reihen") { Shelf("Filmreihen vervollständigen", rh, key = { "rh" + it.id }, gap = 12.dp) { r -> SeriesGapCard(r, at.romeserver.nativ.design.tileDp(300.dp)) { onReihe(r) } } } }
            }
            var weilN = 0
            fy?.weil?.forEachIndexed { i, w ->
                val l = w.items.filter { seen.add(it.art + it.tmdb) }.takeIf { it.size >= 4 } ?: return@forEachIndexed
                if (weilN == 1) reihen()
                weilN++
                item(key = "weil$i") { Shelf("Weil du „${w.titel}“ gesehen hast", l, key = { it.art + it.tmdb }) { x -> SeerrCard(x, 142.dp * Rs.layout.cards) { onItem(x) } } }
            }
            reihen()
            // 4) was nur deine Bibliothek weiß
            // neue Staffeln: unter der Karte, bis wohin man sie hat – die Marke oben sagt, was neu ist
            val seasonNote: (LibraryGaps.NewSeason) -> String = { n -> if (n.from <= 2) "Du hast Staffel 1" else "Du hast bis Staffel ${n.from - 1}" }
            if (ns.isNotEmpty()) item(key = "staffeln") {
                Chapter("Neue Staffeln deiner Serien", ns, key = { "ns" + it.item.tmdb }) { n ->
                    SeerrCard(n.item, 142.dp * Rs.layout.cards, note = seasonNote(n), badge = if (n.from == n.to) "Neu · S${n.from}" else "Neu · S${n.from}–${n.to}") { onGap(n.item) }
                }
            }
            // Lieblingsgenre: nur, was viele bewertet haben (sonst stehen kaum bekannte Titel mit 9,0 vorne)
            fy?.gen?.let { g0 -> g0.copy(items = g0.items.filter { it.stimmen >= 500 }) }?.takeIf { it.items.size >= 4 }?.let { g ->
                item(key = "gen") { Chapter("Top bewertet: ${g.name}", g.items, key = { it.art + it.tmdb }, onAll = { onList(g.list, g.name) }) { x -> SeerrCard(x, 142.dp * Rs.layout.cards, note = x.stars()) { onItem(x) } } }
            }
            // 5) genau eine Reihe „Gerade angesagt“
            if (seerrOn) item(key = "rank") {
                val l = if (st.rank == "serie") st.rankSerien else st.rankFilme
                Column(Modifier.fillMaxWidth().padding(bottom = 36.dp)) {
                    ChapterHeader("Gerade angesagt") {
                        Box(Modifier.padding(bottom = 2.dp)) { at.romeserver.nativ.design.Segmented(listOf("film" to "Filme", "serie" to "Serien"), if (st.rank == "serie") "serie" else "film", onRank) }
                    }
                    androidx.compose.animation.AnimatedContent(
                        l, contentKey = { st.rank + (it?.size ?: -1) },
                        transitionSpec = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, 60)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) },
                        label = "rang",
                    ) { items ->
                        if (items == null) Row(Modifier.padding(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(19.dp)) {
                            repeat(if (Rs.layout.wide) 8 else 3) { Box(Modifier.width(142.dp * Rs.layout.cards).aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
                        } else {
                            val row = rememberLazyListState()
                            at.romeserver.nativ.design.HoverRow(row, arrowY = 142.dp * Rs.layout.cards * 0.75f) {
                                androidx.compose.foundation.lazy.LazyRow(
                                    state = row, contentPadding = PaddingValues(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(19.dp),
                                ) { items(items.distinctBy { x -> x.art + x.tmdb }, key = { x -> x.art + x.tmdb }) { x -> SeerrCard(x, 142.dp * Rs.layout.cards) { onItem(x) } } }
                            }
                        }
                    }
                }
            }
            // Top bewertet: nur, was viele bewertet haben und noch nicht da oder angefragt ist
            // Bestenliste: echte Klassiker statt Neues mit wenigen Stimmen (Neues steht unter „Gerade angesagt“);
            // kein Anime/Fernes, bereinigte Bewertung, sortiert danach. Reicht es nicht für zehn, etwas lockerer.
            val bf = bestOf(st.topFilme)
            val bs = bestOf(st.topSerien)
            if (bf.size >= 4 || bs.size >= 4) item(key = "best") {
                val kind = if ((st.topArt == "serie" && bs.size >= 4) || bf.size < 4) "serie" else "film"
                Column(Modifier.fillMaxWidth().padding(bottom = 36.dp)) {
                    ChapterHeader("Top bewertet") {
                        Box(Modifier.padding(bottom = 2.dp)) { at.romeserver.nativ.design.Segmented(listOf("film" to "Filme", "serie" to "Serien"), kind, onTopArt) }
                    }
                    androidx.compose.animation.AnimatedContent(
                        kind, transitionSpec = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, 60)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) },
                        label = "best",
                    ) { k ->
                        val row = rememberLazyListState()
                        at.romeserver.nativ.design.HoverRow(row, arrowY = 142.dp * Rs.layout.cards * 0.75f) {
                            androidx.compose.foundation.lazy.LazyRow(state = row, contentPadding = PaddingValues(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(19.dp)) {
                                items((if (k == "serie") bs else bf).distinctBy { x -> x.art + x.tmdb }, key = { x -> x.art + x.tmdb }) { x -> SeerrCard(x, 142.dp * Rs.layout.cards, note = x.stars()) { onItem(x) } }
                            }
                        }
                    }
                }
            }
            // Demnächst steht nur im Kalender (Knopf oben rechts), nicht zusätzlich als Reihe hier
            // 7) Stöbern wie gehabt
            val g = st.genres
            val snd = st.sender
            g?.film?.takeIf { it.isNotEmpty() }?.let { l ->
                item(key = "gf") {
                    val cols = remember(l) { at.romeserver.nativ.data.genreColors(l.map { it.name }) }
                    Chapter("Film-Genres", l.withIndex().toList(), key = { it.value.id }, gap = 12.dp) { (i, x) -> GenreTile(x, at.romeserver.nativ.design.tileDp(240.dp, 0.78f), cols[i]) { onList("gf-${x.id}", x.name) } }
                }
            }
            g?.serie?.takeIf { it.isNotEmpty() }?.let { l -> item(key = "gs") { GenreShelf("Serien-Genres", l) { x -> onList("gs-${x.id}", x.name) } } }
            snd?.studios?.takeIf { it.isNotEmpty() }?.let { l -> item(key = "stu") { Shelf("Studios", l, key = { it.id }, gap = 12.dp) { x -> LogoTile(x, at.romeserver.nativ.design.tileDp(240.dp, 0.78f)) { onList("st-${x.id}", x.name) } } } }
            snd?.sender?.takeIf { it.isNotEmpty() }?.let { l -> item(key = "nw") { Shelf("Sender", l, key = { it.id }, gap = 12.dp) { x -> LogoTile(x, at.romeserver.nativ.design.tileDp(240.dp, 0.78f)) { onList("nw-${x.id}", x.name) } } } }
        }
        // Kopf wie auf der Startseite: Zeichen links, rechts Kalender und Downloads; weggescrollt liegt ein ruhiger Verlauf dahinter
        // der Kopf liegt oben auf dem Seitengrund; sobald etwas darunter rutscht, kommt der Verlauf
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
        val past by remember(edge) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > edge } }
        val a by androidx.compose.animation.core.animateFloatAsState(if (past || !seerrOn) 1f else 0f, androidx.compose.animation.core.tween(200), label = "kopf")
        val bg = c.bg
        // reicht unter die Kreise hinaus: Überschriften verschwinden darin, statt von den Kreisen angeschnitten zu werden
        val k = androidx.compose.ui.graphics.lerp(bg, androidx.compose.ui.graphics.Color.Black, 0.35f)
        Box(
            Modifier.fillMaxWidth().height(top + 112.dp).graphicsLayer { alpha = a }
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to k, 0.5f to k.copy(alpha = 0.97f), 0.66f to k.copy(alpha = 0.74f), 0.84f to k.copy(alpha = 0.26f), 1f to k.copy(alpha = 0f))),
        )
        val wide = Rs.layout.wide
        Row(Modifier.fillMaxWidth().padding(top = top + 16.dp, start = if (wide) Rs.layout.pad else 14.dp, end = if (wide) Rs.layout.pad - 4.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
            // breit: das Zeichen sitzt in der Leiste links, hier nur der Seitenname
            if (!wide) {
                at.romeserver.nativ.design.HeaderCircle(onClick = {}) {
                    androidx.compose.foundation.Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(at.romeserver.nativ.design.RsLogoMark), "Romeserver", modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
            }
            // der Name steht oben auf dem Grund; weggescrollt bleiben – wie auf der Startseite – nur die Kreise
            // (auf dem leichten Verlauf stieß die Schrift sonst mit den Karten darunter zusammen)
            RsText("Anfragen", if (wide) Rs.type.pageTitle else Rs.type.sectionTitle.copy(fontSize = 20.sp), c.text, Modifier.graphicsLayer { alpha = 1f - a })
            Spacer(Modifier.weight(1f))
            at.romeserver.nativ.design.HeaderCircle(onClick = onCalendar) {
                Icon(Icons.Rounded.CalendarMonth, "Kalender", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(21.dp))
            }
            if (dlOk) {
                Spacer(Modifier.width(10.dp))
                Box {
                    at.romeserver.nativ.design.HeaderCircle(onClick = onDownloads) {
                        Icon(Icons.Rounded.Download, "Downloads", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(22.dp))
                    }
                    if (st.activeDownloads > 0) Box(
                        Modifier.align(Alignment.TopEnd).size(18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.accentFill),
                        contentAlignment = Alignment.Center,
                    ) { RsText(st.activeDownloads.coerceAtMost(9).toString(), Rs.type.cardSub.copy(fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), Rs.colors.onAccent) }
                }
            }
        }
    }
}

/** Seerr-Titel als Bild im Startbild: Titel, Jahr · ★ · Film/Serie, Genres */
internal fun SeerrItem.spot() = at.romeserver.nativ.data.SpotItem(
    id = "$art:$tmdb", title = titel, backdropUrl = at.romeserver.nativ.design.heroUrl(hinter), logoUrl = null,
    meta = listOfNotNull(
        jahr?.let { at.romeserver.nativ.data.Meta.Text(it) },
        bewertung?.takeIf { it > 0 && stimmen >= 15 }?.let { at.romeserver.nativ.data.Meta.Stars(it.toFloat()) },
        at.romeserver.nativ.data.Meta.Badge(if (art == "serie") "Serie" else "Film"),
    ),
    genres = genres.mapNotNull { at.romeserver.nativ.data.TMDB_GENRES[it] }.take(3).joinToString(" • ").ifEmpty { null },
    overview = text.ifBlank { null },
)

/** Seitenverhältnis der Top-Empfehlung: Handy fast quadratisch, breit wie ein Kinobild */
@Composable
private fun heroRatio(): Float = if (Rs.layout.wide) 2.85f else 0.92f

/** Empfehlungen zum Durchwischen; alle 9 Sekunden gleitet die nächste herein, bis man selbst wischt */
@Composable
private fun HeroPager(l: List<SeerrItem>, modifier: Modifier, onOpen: (SeerrItem) -> Unit, onRequest: (SeerrItem) -> Unit) {
    val pad = Rs.layout.pad
    if (l.size == 1) { WeekHero(l[0], modifier.padding(horizontal = pad), onOpen = { onOpen(l[0]) }, onRequest = { onRequest(l[0]) }); return }
    // im Kreis: nach der letzten kommt ohne Rücksprung wieder die erste
    val state = androidx.compose.foundation.pager.rememberPagerState(initialPage = l.size * 200) { l.size * 400 }
    val auto = at.romeserver.nativ.design.LocalAutoPlay.current
    val touched by state.interactionSource.collectIsDraggedAsState()
    var hands by remember { mutableStateOf(false) }
    LaunchedEffect(touched) { if (touched) hands = true }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    if (auto && !hands) LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(9_000)
            state.animateScrollToPage(state.settledPage + 1, animationSpec = androidx.compose.animation.core.tween(720, easing = at.romeserver.nativ.design.RsMotion.standard))
        }
    }
    Box(modifier) {
        androidx.compose.foundation.pager.HorizontalPager(state, contentPadding = PaddingValues(horizontal = pad), pageSpacing = 12.dp) { i ->
            val x = l[i % l.size]
            WeekHero(x, onOpen = { onOpen(x) }, onRequest = { onRequest(x) })
        }
        // Punkte oben rechts im Bild (antippen springt dorthin – am Rechner der schnellste Weg)
        Row(Modifier.align(Alignment.TopEnd).padding(end = pad + 14.dp, top = 14.dp).clip(RoundedCornerShape(50)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.42f)).padding(horizontal = 7.dp, vertical = 5.dp)) {
            l.indices.forEach { i ->
                val on = state.currentPage % l.size == i
                Box(Modifier.size(14.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { hands = true; scope.launch { state.animateScrollToPage(state.currentPage - state.currentPage % l.size + i) } }, contentAlignment = Alignment.Center) {
                    val w by androidx.compose.animation.core.animateDpAsState(if (on) 8.dp else 5.dp, label = "punkt")
                    Box(Modifier.size(w).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color.White.copy(alpha = if (on) 1f else 0.45f)))
                }
            }
        }
    }
}

/**
 * „Top Empfehlung“ als eigene Karte (nicht noch ein Startbild wie auf der Startseite): abgerundet, etwas Rand, das Bild
 * bewegt sich langsam. Unten auf dem Bild Marke, Titel, Angaben, zwei Zeilen Inhalt und „Anfragen“ – alles in einem Blick.
 */
@Composable
fun WeekHero(x: SeerrItem, modifier: Modifier = Modifier, onOpen: () -> Unit, onRequest: () -> Unit) {
    val c = Rs.colors
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier.fillMaxWidth().aspectRatio(heroRatio()).shadow(18.dp, shape, ambientColor = androidx.compose.ui.graphics.Color.Black, spotColor = androidx.compose.ui.graphics.Color.Black)
            .clip(shape).background(c.surface)
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onOpen),
    ) {
        // das Bild bewegt sich ganz langsam (26 s hin, 26 s zurück) – lebendig, aber nie unruhig
        val moving = at.romeserver.nativ.design.LocalAutoPlay.current
        val drift = androidx.compose.animation.core.rememberInfiniteTransition(label = "drift")
        val z by drift.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(26_000, easing = androidx.compose.animation.core.LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "z")
        at.romeserver.nativ.design.RsImage(
            x.hinter?.replace("/w780/", "/w1280/") ?: x.poster,
            Modifier.fillMaxSize().graphicsLayer { val zz = if (moving) z else 0.5f; val sc = 1.04f + 0.08f * zz; scaleX = sc; scaleY = sc; translationX = (zz - 0.5f) * 20.dp.toPx() },
        )
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.28f to androidx.compose.ui.graphics.Color.Transparent, 0.62f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f), 1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.92f))))
        val wide = Rs.layout.wide
        // breit: links abgedunkelt (unter dem Schild, sonst wird es mit dunkel), Text in einer Spalte wie das Startbild
        if (wide) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.7f), 0.45f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.25f), 0.7f to androidx.compose.ui.graphics.Color.Transparent)))
        Row(
            Modifier.align(Alignment.TopStart).padding(14.dp).clip(RoundedCornerShape(50)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.42f)).padding(start = 9.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = androidx.compose.ui.graphics.Color(0xFFFFD84D), modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            RsText("TOP EMPFEHLUNG", Rs.type.cardSub.copy(fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.2.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), androidx.compose.ui.graphics.Color.White)
        }
        Column(Modifier.align(Alignment.BottomStart).then(if (wide) Modifier.widthIn(max = 620.dp) else Modifier.fillMaxWidth()).padding(start = if (wide) 32.dp else 18.dp, end = 18.dp, bottom = if (wide) 30.dp else 18.dp)) {
            RsText(x.titel, Rs.type.sectionTitle.copy(fontSize = if (wide) 38.sp else 24.sp, lineHeight = if (wide) 42.sp else 28.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), androidx.compose.ui.graphics.Color.White, maxLines = 2)
            val meta = listOfNotNull(x.jahr, if (x.art == "serie") "Serie" else "Film", x.stars(), x.genres.mapNotNull { at.romeserver.nativ.data.TMDB_GENRES[it] }.take(2).joinToString(", ").ifEmpty { null }).joinToString("  ·  ")
            RsText(meta, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), androidx.compose.ui.graphics.Color.White.copy(alpha = 0.78f), Modifier.padding(top = 4.dp), maxLines = 1)
            if (x.text.isNotBlank() && !looksEnglish(x.text)) RsText(x.text, Rs.type.body.copy(fontSize = if (wide) 15.5.sp else 14.sp, lineHeight = if (wide) 22.sp else 19.sp), androidx.compose.ui.graphics.Color.White.copy(alpha = 0.72f), Modifier.padding(top = 10.dp), maxLines = if (wide) 3 else 2)
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                at.romeserver.nativ.design.PlayButton("Anfragen", Icons.Rounded.Add, (if (wide) Modifier.width(220.dp) else Modifier.weight(1f)).height(46.dp), onClick = onRequest)
                Spacer(Modifier.width(10.dp))
                at.romeserver.nativ.design.CircleButton(Icons.Outlined.Info, "Details", size = 46.dp, onClick = onOpen)
            }
        }
    }
}

/** Genres: große Farbkacheln nur mit dem Namen (wie Stöbern in der Suche), seitlich scrollbar */
@Composable
private fun GenreShelf(title: String, list: List<SeerrGenre>, onGenre: (SeerrGenre) -> Unit) {
    val cols = remember(list) { at.romeserver.nativ.data.genreColors(list.map { it.name }) }
    val idx = remember(list) { list.withIndex().associate { it.value.id to it.index } }
    Shelf(title, list, key = { it.id }, gap = 12.dp) { x -> GenreTile(x, at.romeserver.nativ.design.tileDp(240.dp, 0.78f), cols[idx[x.id] ?: 0]) { onGenre(x) } }
}

// ---------------------------------------------------------------------------------------------------------------------
// Liste („Alle“, Genre, Studio, Sender): Raster, lädt beim Scrollen weiter; sortierbar, wo Seerr es kann

@Immutable
data class SeerrListState(val items: List<SeerrItem> = emptyList(), val page: Int = 0, val pages: Int = 1, val loading: Boolean = true, val sort: String = "", val sortable: Boolean = false, val err: String? = null)

class SeerrListViewModel(private val graph: AppGraph, private val key: String) : ViewModel() {
    private val _state = MutableStateFlow(SeerrListState())
    val state: StateFlow<SeerrListState> = _state
    private var gen = 0

    init { more() }

    fun more() {
        val s = _state.value
        if (s.page >= s.pages || (s.loading && s.page > 0)) return
        val g = gen
        _state.value = s.copy(loading = true)
        viewModelScope.launch {
            val n = s.page + 1
            runCatching { graph.rs.get<SeerrList>("/seerr/entdecken?liste=$key&seite=$n" + (if (s.sort.isNotEmpty()) "&sort=${s.sort}" else "")) }
                .onSuccess { l ->
                    if (g != gen) return@onSuccess
                    val seen = _state.value.items.map { it.art + it.tmdb }.toHashSet()
                    _state.value = _state.value.copy(items = _state.value.items + l.ergebnisse.filter { seen.add(it.art + it.tmdb) }, page = n, pages = l.seiten.coerceAtLeast(1), loading = false, sortable = l.sortierbar || _state.value.sortable)
                }
                .onFailure { e -> if (g == gen) _state.value = _state.value.copy(loading = false, err = e.message) }
        }
    }

    fun sort(k: String) {
        if (k == _state.value.sort) return
        gen++
        _state.value = SeerrListState(sort = k, sortable = true)
        more()
    }
}

private val LIST_SORTS = listOf("" to "Beliebt", "neu" to "Neu", "bewertung" to "Bewertung", "alt" to "Alt")

@Composable
fun SeerrListRoute(graph: AppGraph, route: Route.SeerrList, openSeerr: (SeerrRef) -> Unit, back: () -> Unit) {
    val vm: SeerrListViewModel = viewModel(key = "sl:${route.key}", factory = viewModelFactory { initializer { SeerrListViewModel(graph, route.list) } })
    val st by vm.state.collectAsStateWithLifecycle()
    SeerrListContent(route.title, st, onSort = vm::sort, onMore = vm::more, onItem = { openSeerr(it.ref()) }, back = back, logo = route.logo)
}

@Composable
fun SeerrListContent(title: String, st: SeerrListState, onSort: (String) -> Unit, onMore: () -> Unit, onItem: (SeerrItem) -> Unit, back: () -> Unit, logo: String? = null) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val grid = rememberLazyGridState()
    // kurz vor dem Ende weiterladen
    val nearEnd by remember { derivedStateOf { (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > grid.layoutInfo.totalItemsCount - 8 } }
    LaunchedEffect(nearEnd, st.items.size) { if (nearEnd) onMore() }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(at.romeserver.nativ.design.gridCell(108.dp)), state = grid, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = at.romeserver.nativ.design.gridPad(15.dp), end = at.romeserver.nativ.design.gridPad(15.dp), top = top + 16.dp, bottom = bottom + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(12.dp)), verticalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(18.dp)),
    ) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                if (logo != null) {
                    // Studio/Sender: das Logo statt der Überschrift – mittig, immer gleich viel Platz (nichts springt, wenn es lädt)
                    at.romeserver.nativ.design.HeaderCircle(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(24.dp)) }
                    Box(Modifier.fillMaxWidth().height(112.dp).padding(horizontal = 40.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                        coil3.compose.AsyncImage(filterQuality = at.romeserver.nativ.design.imageQuality(), model = logo, contentDescription = title, contentScale = androidx.compose.ui.layout.ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                } else PageHead(title, null, back)
                if (st.sortable) {
                    Row(Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LIST_SORTS.forEach { (k, l) -> Chip(l, st.sort == k) { onSort(k) } }
                    }
                }
            }
        }
        items(st.items, key = { it.art + it.tmdb }) { x -> BoxWithConstraints(Modifier.fillMaxWidth()) { SeerrCard(x, maxWidth) { onItem(x) } } }
        if (st.loading) items(if (st.items.isEmpty()) 12 else 3, key = { "sk$it" }) { Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) }
        if (!st.loading && st.items.isEmpty()) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyNote(icon = Icons.Rounded.Inbox, title = if (st.err != null) "Konnte nicht geladen werden" else "Hier ist nichts", text = st.err)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Alle Anfragen: Filter mit Zahlen, Liste mit Stand; Verwalter genehmigen, lehnen ab, löschen, wiederholen

@Immutable
data class MyRequestsState(val filter: String = "alle", val items: List<RsRequest> = emptyList(), val page: Int = 0, val pages: Int = 1, val loading: Boolean = true, val res: RsRequests? = null, val err: String? = null, val busy: Set<Int> = emptySet())

class MyRequestsViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(MyRequestsState(res = graph.rs.peek<RsRequests>(RequestsViewModel.REQ)?.first, items = graph.rs.peek<RsRequests>(RequestsViewModel.REQ)?.first?.eintraege.orEmpty()))
    val state: StateFlow<MyRequestsState> = _state
    private var gen = 0

    init { load(reset = true) }

    fun load(reset: Boolean = false) {
        val s = _state.value
        if (!reset && (s.page >= s.pages || s.loading && s.page > 0)) return
        val g = if (reset) ++gen else gen
        val n = if (reset) 1 else s.page + 1
        _state.value = s.copy(loading = true)
        viewModelScope.launch {
            runCatching { graph.rs.get<RsRequests>("/anfragen?filter=${s.filter}&seite=$n") }
                .onSuccess { r ->
                    if (g != gen) return@onSuccess
                    val list = if (n == 1) r.eintraege else (_state.value.items + r.eintraege).distinctBy { it.id }
                    _state.value = _state.value.copy(items = list, page = n, pages = r.seiten.coerceAtLeast(1), loading = false, res = r, err = null)
                }
                .onFailure { e -> if (g == gen) _state.value = _state.value.copy(loading = false, err = e.message) }
        }
    }

    fun filter(f: String) {
        if (f == _state.value.filter) return
        _state.value = MyRequestsState(filter = f, res = _state.value.res)
        load(reset = true)
    }

    fun act(id: Int, what: String) {
        _state.value = _state.value.copy(busy = _state.value.busy + id)
        viewModelScope.launch {
            runCatching { if (what == "loeschen") graph.rs.raw("DELETE", "/anfragen/$id") else graph.rs.raw("POST", "/anfragen/$id/$what") }
                .onSuccess {
                    graph.rs.dirty()
                    _state.value = _state.value.copy(busy = _state.value.busy - id, items = if (what == "loeschen") _state.value.items.filter { it.id != id } else _state.value.items)
                    if (what != "loeschen") load(reset = true)
                }
                .onFailure { e -> _state.value = _state.value.copy(busy = _state.value.busy - id, err = e.message) }
        }
    }
}

/** Seiten der Bestenliste (erste ohne Zusatz) */
private val TOP_PAGES = listOf("", "&seite=2", "&seite=3", "&seite=4")

private val REQ_FILTERS = listOf("alle" to "Alle", "wartet" to "Wartet", "verarbeitung" to "In Arbeit", "demnaechst" to "Demnächst", "verfuegbar" to "Verfügbar")

@Composable
fun MyRequestsRoute(graph: AppGraph, open: (Route) -> Unit, openSeerr: (SeerrRef) -> Unit, back: () -> Unit) {
    val vm: MyRequestsViewModel = viewModel(factory = viewModelFactory { initializer { MyRequestsViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    MyRequestsContent(st, onFilter = vm::filter, onMore = { vm.load() }, onOpen = { requestTap(it, open, openSeerr) }, onAct = vm::act, back = back)
}

@Composable
fun MyRequestsContent(st: MyRequestsState, onFilter: (String) -> Unit, onMore: () -> Unit, onOpen: (RsRequest) -> Unit, onAct: (Int, String) -> Unit, back: () -> Unit) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > list.layoutInfo.totalItemsCount - 5 } }
    LaunchedEffect(nearEnd, st.items.size) { if (nearEnd) onMore() }
    val r = st.res
    val manage = r?.entscheiden == true
    val wideList = Rs.layout.wide
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 24.dp, start = Rs.layout.pad - 15.dp, end = Rs.layout.pad - 15.dp)) {
        item(key = "head") {
            Column(Modifier.padding(horizontal = 15.dp)) {
                PageHead(if (r?.alle == true) "Alle Anfragen" else "Deine Anfragen", r?.let { "${it.gesamt} insgesamt" }, back)
                Row(Modifier.padding(top = 16.dp, bottom = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    REQ_FILTERS.forEach { (k, l) ->
                        val n = when (k) { "alle" -> r?.zahl?.alle; "wartet" -> r?.zahl?.wartet; "verarbeitung" -> r?.zahl?.verarbeitung; "verfuegbar" -> r?.zahl?.verfuegbar; else -> null }
                        Chip(if (n != null && n > 0) "$l · $n" else l, st.filter == k) { onFilter(k) }
                    }
                }
            }
        }
        // breit: zwei Karten nebeneinander
        if (wideList) items(st.items.chunked(2), key = { it.first().id }) { l ->
            Row(Modifier.padding(horizontal = 15.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                l.forEach { q -> Box(Modifier.weight(1f)) { RequestRow(q, showWho = r?.alle == true, manage = manage, busy = q.id in st.busy, onOpen = { onOpen(q) }, onAct = { onAct(q.id, it) }) } }
                if (l.size == 1) Spacer(Modifier.weight(1f))
            }
        } else items(st.items, key = { it.id }) { q -> RequestRow(q, showWho = r?.alle == true, manage = manage, busy = q.id in st.busy, onOpen = { onOpen(q) }, onAct = { onAct(q.id, it) }) }
        if (st.loading && st.items.isEmpty()) items(6, key = { "sk$it" }) {
            Box(Modifier.padding(horizontal = 15.dp, vertical = 8.dp).fillMaxWidth().height(96.dp).clip(RsShapes.card).background(c.surface))
        }
        if (!st.loading && st.items.isEmpty()) item(key = "empty") {
            EmptyNote(icon = Icons.Rounded.Inbox, title = if (st.err != null) "Konnte nicht geladen werden" else "Keine Anfragen", text = st.err ?: "Noch nichts angefragt.")
        }
    }
}

/** Eine Anfrage in der Liste: Poster, Titel, Jahr/Staffeln, wer und wann, Stand; darunter die Knöpfe für Verwalter */
@Composable
private fun RequestRow(q: RsRequest, showWho: Boolean, manage: Boolean, busy: Boolean, onOpen: () -> Unit, onAct: (String) -> Unit) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    val canDecide = manage && q.status == "wartet"
    val canRetry = manage && q.status == "fehler"
    val canDelete = manage || (q.eigen && q.status == "wartet")
    // Verwalter: Wartendes genehmigen/ablehnen, Fehlgeschlagenes wiederholen. Löschen liegt im Menü (⋯) – ein Knopf in
    // jeder Zeile machte die Liste schwer
    val buttons: @Composable (Modifier) -> Unit = { m ->
        if (canDecide || canRetry) Row(m.graphicsLayer { alpha = if (busy) 0.5f else 1f }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canDecide) { SmallButton("Genehmigen", primary = true) { if (!busy) onAct("genehmigen") }; SmallButton("Ablehnen") { if (!busy) onAct("ablehnen") } }
            if (canRetry) SmallButton("Wiederholen") { if (!busy) onAct("wiederholen") }
        }
    }
    Column(
        if (wide) Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).rsPressable(onOpen).padding(16.dp)
        else Modifier.fillMaxWidth().rsPressable(onOpen).padding(horizontal = 15.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(if (wide) 112.dp else 58.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(c.surface)) { at.romeserver.nativ.design.RsImage(q.poster, Modifier.fillMaxSize()) }
            Spacer(Modifier.width(if (wide) 22.dp else 14.dp))
            Column(Modifier.weight(1f)) {
                RsText(q.titel, Rs.type.button.copy(fontSize = if (wide) 19.sp else 16.sp), c.text, maxLines = 2)
                RsText(listOfNotNull(if (q.art == "serie") "Serie" else "Film", q.jahr, q.staffeln?.takeIf { it.isNotEmpty() }?.let { seasonsText(it) }).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(top = 2.dp))
                RsText(listOfNotNull(if (showWho) q.von.name.ifBlank { null } else null, ago(q.wann)).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
                StatusPill(q.status, Modifier.padding(top = if (wide) 9.dp else 6.dp), text = statusLine(q))
                if (wide) buttons(Modifier.padding(top = 12.dp))
            }
            if (canDelete) Box {
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).rsPressable { if (!busy) menu = true }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MoreHoriz, "Mehr", tint = c.textDim, modifier = Modifier.size(22.dp))
                }
                androidx.compose.material.DropdownMenu(menu, { menu = false }, Modifier.background(c.surface2)) {
                    androidx.compose.material.DropdownMenuItem({ menu = false; onAct("loeschen") }) { RsText(if (manage) "Anfrage löschen" else "Anfrage zurückziehen", Rs.type.body, Rs.colors.danger) }
                }
            }
        }
        if (!wide) buttons(Modifier.padding(start = 72.dp, top = 8.dp))
    }
}

