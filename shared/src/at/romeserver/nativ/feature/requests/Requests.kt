package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.design.wheel
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.MoreHoriz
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
import at.romeserver.nativ.data.SeerrGenres
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.data.SeerrSender
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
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
 * Anfragen: Daten und Ablauf. Wie die Seite aussieht, steht in RequestsPage.kt.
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

    /** fertig abgeleitet, gerechnet neben der Oberfläche (dort kostete jede eintreffende Antwort ein paar Bilder) */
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
        viewModelScope.launch { graph.requestsLeft.collect { n -> if (n > 0) renewTop() } }
        // „Was gefällt dir?“ gespeichert: neue Empfehlungen übernehmen (gerechnet wird dort im Hintergrund)
        viewModelScope.launch {
            graph.tasteChanged.collect { t ->
                if (t > 0) _state.value = _state.value.copy(fy = ForYou.cached(graph) ?: _state.value.fy, picked = ForYou.picks(graph).size, tick = _state.value.tick + 1)
            }
        }
    }

    /** Bereich verlassen: jetzt, wo niemand hinsieht, oben neu auswählen und gleich vorbereiten */
    private suspend fun renewTop() {
        top = null
        _state.value = _state.value.copy(tick = _state.value.tick + 1)
        kotlinx.coroutines.delay(400)
        if (graph.rs.me.value?.dienste?.seerr == true) graph.seerrWarm.ahead(chosen)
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

    /** was oben steht, samt Begründung: bleibt stehen, bis man den Bereich verlässt – auch wenn man etwas davon anfragt */
    private class Top(val items: List<SeerrItem>, val whys: Map<String, String>)
    @Volatile private var top: Top? = null
    @Volatile private var chosen: List<SeerrItem> = emptyList()
    @Volatile private var chosenAt = 0L

    /**
     * Fünf Empfehlungen für oben. Sie bleiben, solange man auf der Seite ist (siehe Top). Beim nächsten Besuch: Angefragtes
     * ist weg und wird aufgefüllt; liegt der letzte Besuch länger zurück, sind es ganz neue. Was zuletzt
     * oben stand, zählt deutlich weniger (je länger her, desto mehr wieder), dazu etwas Zufall.
     */
    private fun choose(pool: List<SeerrItem>, score: (SeerrItem) -> Double): List<SeerrItem> {
        fun key(x: SeerrItem) = x.art + x.tmdb
        val old = System.currentTimeMillis() - chosenAt > 10 * 60_000L
        val keep = if (old) emptyList() else chosen.mapNotNull { c -> pool.firstOrNull { key(it) == key(c) } }
        if (keep.size == 5) { chosen = keep; return keep }
        val before = graph.prefs.getString("anf-oben", null)?.split(',').orEmpty()
        val rnd = kotlin.random.Random(System.nanoTime())
        val left = pool.filter { x -> keep.none { key(it) == key(x) } }.associateWith { x ->
            val i = before.indexOf(key(x))
            (0.3 + score(x).coerceAtLeast(0.0)) * (if (i < 0) 1.0 else 0.2 + 0.6 * i / 20.0) * (0.8 + 0.4 * rnd.nextDouble())
        }.toMutableMap()
        val out = ArrayList(keep)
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
        if ((top?.items?.size ?: 0) < 3 && pool.isNotEmpty() && st.rankFilme != null) top = choose(pool, ::score).let { l -> Top(l, l.associate { it.spotId() to why(it) }) }
        top?.let { t -> out = out.copy(pick = t.items.firstOrNull(), picks = t.items, pickWhy = t.items.firstOrNull()?.let { t.whys[it.spotId()] }, whys = t.whys) }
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
    val st by vm.shown.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }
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
    RequestsPage(st, onItem, onAdd, onRequest, onList, onAllRequests, onDownloads, onCalendar, onRetry, onRank, onTopArt, onArrived, onDismiss, onGap, onReihe, onTaste)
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
        columns = GridCells.Adaptive(at.romeserver.nativ.design.gridCell(108.dp)), state = grid, modifier = Modifier.fillMaxSize().wheel(grid),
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
    LazyColumn(Modifier.fillMaxSize().wheel(list), state = list, contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 24.dp, start = Rs.layout.pad - 15.dp, end = Rs.layout.pad - 15.dp)) {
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
                at.romeserver.nativ.design.RsMenu(menu, { menu = false }) {
                    androidx.compose.material.DropdownMenuItem({ menu = false; onAct("loeschen") }) { RsText(if (manage) "Anfrage löschen" else "Anfrage zurückziehen", Rs.type.body, Rs.colors.danger) }
                }
            }
        }
        if (!wide) buttons(Modifier.padding(start = 72.dp, top = 8.dp))
    }
}

