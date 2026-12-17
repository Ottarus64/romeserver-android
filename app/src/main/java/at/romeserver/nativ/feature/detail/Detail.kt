package at.romeserver.nativ.feature.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Theaters
import at.romeserver.nativ.data.MoodMode
import at.romeserver.nativ.design.AvatarCircle
import at.romeserver.nativ.design.HeaderCircle
import at.romeserver.nativ.design.animated
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Star
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import at.romeserver.nativ.R
import at.romeserver.nativ.data.Meta
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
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
import at.romeserver.nativ.data.Detail
import at.romeserver.nativ.data.EpisodeCard
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.design.Chip
import at.romeserver.nativ.design.CircleButton
import at.romeserver.nativ.design.ExpandableText
import at.romeserver.nativ.design.MediaRow
import at.romeserver.nativ.design.MetaRow
import at.romeserver.nativ.design.PeopleRow
import at.romeserver.nativ.design.PlayButton
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.data.CardStyle as RowStyle
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.ui.Route
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class DetailState(
    val detail: Detail? = null,
    val error: String? = null,
    val season: Int = 0,
    val episodes: Map<String, List<EpisodeCard>> = emptyMap(),
    val similar: List<MediaCard> = emptyList(),
    /** Folgen als Reihe (wie bisher) oder Liste – gemerkt */
    val view: EpView = EpView.REIHE,
    /** Zufall dieser Serie nur aus ungesehenen Folgen (je Serie gemerkt, sonst die allgemeine Einstellung) */
    val shuffleUnseen: Boolean = false,
    /** Rückfrage „Gesehen-Verlauf reparieren“ */
    val ask: SeenAsk? = null,
)

/** Rückfrage vor dem Reparieren; confirm = null → nur ein Hinweis (nichts zu tun) */
data class SeenAsk(val title: String, val text: String, val confirm: String?, val eps: List<at.romeserver.nativ.data.SeenSnap> = emptyList())

class DetailViewModel(private val graph: AppGraph, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow(DetailState(view = if (graph.prefs.getString("rs-ep-view", "reihe") == "liste") EpView.LISTE else EpView.REIHE))
    val state: StateFlow<DetailState> = _state
    // vor dem ersten Laden anlegen – sonst setzte die spätere Zuweisung die Zeit des schon vorbereiteten Ladens zurück
    private var loadedAt = 0L

    init {
        load()
        val k = graph.prefs.getString("zufall-$id", null)
        _state.value = _state.value.copy(shuffleUnseen = if (k == null) graph.play.value.shuffleUnseen else k == "neu")
    }

    /** Zufall dieser Serie: nur ungesehene oder alle Folgen (gilt nur für diese Serie) */
    fun toggleShuffleMode() {
        val v = !_state.value.shuffleUnseen
        _state.value = _state.value.copy(shuffleUnseen = v)
        graph.prefs.edit().putString("zufall-$id", if (v) "neu" else "alle").apply()
    }

    fun toggleView() {
        val v = if (_state.value.view == EpView.REIHE) EpView.LISTE else EpView.REIHE
        _state.value = _state.value.copy(view = v)
        graph.prefs.edit().putString("rs-ep-view", if (v == EpView.LISTE) "liste" else "reihe").apply()
    }

    init {
        // wieder verbunden: stand die Seite mit Fehler da, jetzt still laden – sonst nur auffrischen
        viewModelScope.launch {
            var seen = graph.netEpoch.value
            graph.netEpoch.collect { e ->
                if (e == seen) return@collect
                seen = e
                if (_state.value.detail == null) load() else { loadedAt = 1L; refreshIfOld() }
            }
        }
    }

    /** beim Zurückkommen (z. B. aus dem Player): Fortschritt/Gesehen still auffrischen */
    fun refreshIfOld() {
        if (loadedAt == 0L || System.currentTimeMillis() - loadedAt < 1_500) return
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            runCatching { graph.repo.detail(s, id, graph.lang) }.onSuccess { d -> loadedAt = System.currentTimeMillis(); _state.value = _state.value.copy(detail = d) }
            val sid = _state.value.detail?.seasons?.getOrNull(_state.value.season)?.id ?: return@launch
            runCatching { graph.repo.episodes(s, id, sid) }.onSuccess { eps -> _state.value = _state.value.copy(episodes = _state.value.episodes + (sid to eps)) }
        }
    }

    private fun show(d: Detail) {
        loadedAt = System.currentTimeMillis()
        _state.value = _state.value.copy(detail = d, season = d.startSeason, error = null)
        d.seasons.getOrNull(d.startSeason)?.let { loadSeason(it.id) }
    }

    private fun load() {
        val s = graph.sessions.session.value ?: return
        // Meist schon vorbereitet (beim Antippen: Angaben, Bilder, Farben) → die Seite steht beim ersten Bild vollständig
        val ready = graph.preload.ready(id)
        if (ready != null) show(ready)
        else viewModelScope.launch {
            val d = graph.preload.detail(id)
            if (d != null) show(d) else _state.value = _state.value.copy(error = "Konnte nicht geladen werden")
        }
        viewModelScope.launch {
            val sim = graph.repo.similar(s, id)
            _state.value = _state.value.copy(similar = sim)
        }
    }

    private fun loadSeason(seasonId: String) {
        val s = graph.sessions.session.value ?: return
        val sid = _state.value.detail?.id ?: return
        if (_state.value.episodes.containsKey(seasonId)) return
        viewModelScope.launch {
            runCatching { graph.repo.episodes(s, sid, seasonId) }.onSuccess { eps ->
                _state.value = _state.value.copy(episodes = _state.value.episodes + (seasonId to eps))
            }
        }
    }

    fun selectSeason(i: Int) {
        val d = _state.value.detail ?: return
        _state.value = _state.value.copy(season = i)
        d.seasons.getOrNull(i)?.let { loadSeason(it.id) }
    }

    // Gesehen/Merkliste: sofort umschalten, im Hintergrund speichern; geht es schief, zurück
    fun togglePlayed(toast: (at.romeserver.nativ.design.Toast) -> Unit = {}) {
        val d = _state.value.detail ?: return
        if (d.kind == Kind.SERIES) { markMany(null, !d.played, toast); return }
        graph.preload.forget(id); toggle({ it.played }, { dd, v -> dd.copy(played = v) }) { s, v -> graph.repo.setPlayed(s, id, v) }
    }

    /** Staffel als gesehen/ungesehen (Knopf am Staffelkopf) */
    fun toggleSeasonPlayed(toast: (at.romeserver.nativ.design.Toast) -> Unit) {
        val d = _state.value.detail ?: return
        val season = d.seasons.getOrNull(_state.value.season) ?: return
        markMany(season.id, !(season.played || season.unplayed == 0), toast)
    }

    // ---- Serie/Staffel auf einmal: vorher sichern, danach „Rückgängig“ ----

    private val backupDir get() = java.io.File(graph.app.filesDir, "gesehen").apply { mkdirs() }
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    private fun saveBackup(b: at.romeserver.nativ.data.SeenBackup) =
        runCatching { java.io.File(backupDir, "$id.json").writeText(json.encodeToString(at.romeserver.nativ.data.SeenBackup.serializer(), b)) }

    private fun backup(): at.romeserver.nativ.data.SeenBackup? =
        runCatching { json.decodeFromString(at.romeserver.nativ.data.SeenBackup.serializer(), java.io.File(backupDir, "$id.json").readText()) }.getOrNull()

    /**
     * Ganze Serie (seasonId = null) oder eine Staffel markieren. Vorher wird der Stand jeder Folge gesichert – so lässt
     * sich das jederzeit genau zurücknehmen (gleich über „Rückgängig“ oder später über „Gesehen-Verlauf reparieren“).
     */
    private fun markMany(seasonId: String?, v: Boolean, toast: (at.romeserver.nativ.design.Toast) -> Unit) {
        val s = graph.sessions.session.value ?: return
        val before = _state.value
        graph.preload.forget(id)
        // sofort zeigen: Haken an Staffeln und Folgen
        _state.value = before.copy(
            detail = before.detail?.let { d ->
                d.copy(
                    played = if (seasonId == null) v else d.played && v,
                    seasons = d.seasons.map { if (seasonId == null || it.id == seasonId) it.copy(played = v, unplayed = if (v) 0 else it.count ?: it.unplayed) else it },
                )
            },
            episodes = before.episodes.mapValues { (sid, eps) -> if (seasonId == null || sid == seasonId) eps.map { it.copy(played = v, progress = null) } else eps },
        )
        viewModelScope.launch {
            val r = runCatching {
                val snap = graph.repo.seenState(s, id, seasonId)
                val what = (if (seasonId == null) "Serie" else before.detail?.seasons?.firstOrNull { it.id == seasonId }?.name ?: "Staffel") +
                    (if (v) " als gesehen markiert" else " als ungesehen markiert")
                val b = at.romeserver.nativ.data.SeenBackup(System.currentTimeMillis(), what, snap)
                saveBackup(b)
                graph.repo.setPlayed(s, seasonId ?: id, v)
                b
            }
            r.onSuccess { b ->
                toast(at.romeserver.nativ.design.Toast(b.what.replaceFirstChar { it.uppercase() }, "Rückgängig") { undo(b, toast) })
                refreshIfOld()
            }.onFailure {
                _state.value = _state.value.copy(detail = before.detail, episodes = before.episodes)
                toast(at.romeserver.nativ.design.Toast("Konnte nicht gespeichert werden"))
            }
        }
    }

    private fun undo(b: at.romeserver.nativ.data.SeenBackup, toast: (at.romeserver.nativ.design.Toast) -> Unit) {
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            val n = runCatching {
                val now = graph.repo.seenState(s, id)
                graph.repo.restoreSeen(s, at.romeserver.nativ.data.SeenRepair.changed(b.eps, now))
            }.getOrNull()
            reloadAll()
            toast(at.romeserver.nativ.design.Toast(if (n == null) "Zurücksetzen hat nicht geklappt" else "Wiederhergestellt"))
        }
    }

    /** alles neu (nach dem Zurücksetzen): Angaben der Serie und die gezeigte Staffel */
    private suspend fun reloadAll() {
        val s = graph.sessions.session.value ?: return
        graph.preload.forget(id)
        runCatching { graph.repo.detail(s, id, graph.lang) }.onSuccess { d -> loadedAt = System.currentTimeMillis(); _state.value = _state.value.copy(detail = d, episodes = emptyMap()) }
        _state.value.detail?.seasons?.getOrNull(_state.value.season)?.let { loadSeason(it.id) }
    }

    /**
     * „Gesehen-Verlauf reparieren“: gibt es eine Sicherung vom letzten Markieren, deren Stand anbieten; sonst nach Folgen
     * suchen, die auf einmal (in derselben Minute) als gesehen markiert wurden, und diese wieder auf ungesehen setzen.
     */
    fun repair() {
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            val now = runCatching { graph.repo.seenState(s, id) }.getOrNull()
            if (now == null) { _state.value = _state.value.copy(ask = SeenAsk("Gesehen-Verlauf", "Der Server antwortet gerade nicht.", null)); return@launch }
            val b = backup()
            val back = b?.let { at.romeserver.nativ.data.SeenRepair.changed(it.eps, now) }.orEmpty()
            val fmt = java.text.SimpleDateFormat("d. M. 'um' HH:mm", java.util.Locale.GERMAN)
            _state.value = _state.value.copy(ask = when {
                b != null && back.isNotEmpty() -> SeenAsk(
                    "Stand wiederherstellen?",
                    "${b.what.replaceFirstChar { it.uppercase() }} am ${fmt.format(java.util.Date(b.at))}. ${back.size} ${if (back.size == 1) "Folge bekommt" else "Folgen bekommen"} wieder genau den Stand von davor.",
                    "Wiederherstellen", back,
                )
                else -> {
                    val burst = at.romeserver.nativ.data.SeenRepair.burst(now)
                    if (burst.isEmpty()) SeenAsk("Gesehen-Verlauf", "Nichts Auffälliges gefunden – keine Folgen, die auf einmal als gesehen markiert wurden.", null)
                    else {
                        val t = burst.mapNotNull { it.lastEpoch }.maxOrNull() ?: 0L
                        SeenAsk(
                            "Verlauf reparieren?",
                            "${burst.size} Folgen wurden am ${fmt.format(java.util.Date(t))} auf einmal als gesehen markiert. Diese wieder auf ungesehen setzen? Alle anderen bleiben, wie sie sind.",
                            "Auf ungesehen setzen", burst.map { at.romeserver.nativ.data.SeenSnap(it.id, false) },
                        )
                    }
                }
            })
        }
    }

    fun dismissAsk() { _state.value = _state.value.copy(ask = null) }

    /** eine Folge gesehen/ungesehen (Menü beim langen Drücken) */
    fun toggleEpisode(e: EpisodeCard) {
        val s = graph.sessions.session.value ?: return
        val v = !e.played
        setEpisodes({ it.id == e.id }, v)
        viewModelScope.launch {
            runCatching { graph.repo.setPlayed(s, e.id, v) }.onFailure { setEpisodes({ it.id == e.id }, !v) }
            refreshIfOld()
        }
    }

    /**
     * „Bis hierher gesehen“: alle Folgen der Serie bis einschließlich dieser (über alle Staffeln, ohne Specials) als gesehen –
     * schon gesehene bleiben unberührt. Vorher gesichert, mit „Rückgängig“.
     */
    fun markUpTo(e: EpisodeCard, toast: (at.romeserver.nativ.design.Toast) -> Unit) {
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            val r = runCatching {
                val all = graph.repo.seenState(s, id)
                val upTo = all.indexOfFirst { it.id == e.id }
                if (upTo < 0) error("Folge nicht gefunden")
                // Specials (Staffel 0) nicht mitnehmen – die stehen bei Jellyfin vorne, gehören aber nicht „davor“
                val todo = all.take(upTo + 1).filter { !it.played && ((it.season ?: 1) > 0 || it.id == e.id) }
                val b = at.romeserver.nativ.data.SeenBackup(System.currentTimeMillis(), "Bis „${e.title}“ als gesehen markiert", all)
                saveBackup(b)
                val ids = todo.map { it.id }.toSet()
                setEpisodes({ it.id in ids }, true)
                graph.repo.markPlayedMany(s, todo.map { it.id })
                b to todo.size
            }
            r.onSuccess { (b, n) ->
                toast(at.romeserver.nativ.design.Toast("$n ${if (n == 1) "Folge" else "Folgen"} als gesehen markiert", "Rückgängig") { undo(b, toast) })
                reloadAll()
            }.onFailure { toast(at.romeserver.nativ.design.Toast("Konnte nicht gespeichert werden")) }
        }
    }

    private fun setEpisodes(which: (EpisodeCard) -> Boolean, v: Boolean) {
        graph.preload.forget(id)
        _state.value = _state.value.copy(episodes = _state.value.episodes.mapValues { (_, eps) -> eps.map { if (which(it)) it.copy(played = v, progress = if (v) null else it.progress) else it } })
    }

    fun confirmAsk(toast: (at.romeserver.nativ.design.Toast) -> Unit) {
        val a = _state.value.ask ?: return
        val s = graph.sessions.session.value ?: return
        _state.value = _state.value.copy(ask = null)
        viewModelScope.launch {
            val n = runCatching { graph.repo.restoreSeen(s, a.eps) }.getOrNull()
            reloadAll()
            toast(at.romeserver.nativ.design.Toast(if (n == null) "Hat nicht geklappt" else "$n ${if (n == 1) "Folge" else "Folgen"} repariert"))
        }
    }
    fun toggleLiked() { graph.preload.forget(id); toggle({ it.liked }, { d, v -> d.copy(liked = v) }) { s, v -> graph.repo.setLiked(s, id, v) } }

    private fun toggle(get: (Detail) -> Boolean, set: (Detail, Boolean) -> Detail, save: suspend (at.romeserver.nativ.data.Session, Boolean) -> Unit) {
        val s = graph.sessions.session.value ?: return
        val d = _state.value.detail ?: return
        val v = !get(d)
        _state.value = _state.value.copy(detail = set(d, v))
        viewModelScope.launch {
            runCatching { save(s, v) }.onFailure {
                _state.value.detail?.let { cur -> _state.value = _state.value.copy(detail = set(cur, !v)) }
            }
        }
    }
}

@Composable
fun DetailRoute(graph: AppGraph, route: Route.Detail, open: (Route) -> Unit, back: () -> Unit, home: () -> Unit = {}) {
    val vm: DetailViewModel = viewModel(key = "detail:${route.id}", factory = viewModelFactory { initializer { DetailViewModel(graph, route.id) } })
    val raw by vm.state.collectAsStateWithLifecycle()
    val toast = at.romeserver.nativ.design.LocalToast.current
    // „Seerr“-Chip nur, wenn der Vermittler Seerr kennt
    val seerrOn = graph.rs.me.collectAsStateWithLifecycle().value?.dienste?.seerr == true
    val st = androidx.compose.runtime.remember(raw, seerrOn) {
        if (seerrOn) raw else raw.copy(detail = raw.detail?.let { d -> d.copy(links = d.links.filter { it.name != "Seerr" }) })
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.refreshIfOld() }
    val ctx = LocalContext.current
    val avatar by androidx.compose.runtime.produceState<String?>(null) {
        value = graph.sessions.session.value?.let { runCatching { graph.repo.userImage(it) }.getOrNull() }
    }
    // Farbstimmung: Knöpfe und Akzente im Ton des Titels (sofort aus dem Gerät, sonst sobald berechnet – gleitet hinüber)
    val look by graph.look.look.collectAsStateWithLifecycle()
    var mood by androidx.compose.runtime.remember(route.id) { androidx.compose.runtime.mutableStateOf(graph.look.cached(route.id)) }
    androidx.compose.runtime.LaunchedEffect(route.id, look.mood) {
        if (mood != null || look.mood == MoodMode.AUS || route.backdrop == null) return@LaunchedEffect
        graph.look.moodOf(route.id, route.backdrop, route.imageUrl)?.let { mood = it; graph.look.visited(it) }
    }
    androidx.compose.runtime.LaunchedEffect(st.detail?.id, look.mood) {
        val d = st.detail ?: return@LaunchedEffect
        if (look.mood == MoodMode.AUS) return@LaunchedEffect
        val m = graph.look.moodOf(d.id, d.backdropUrl, d.posterUrl)
        mood = m
        graph.look.visited(m)
    }
    // Abspielen schon vorbereiten, während man liest (Abspiel-Infos, bei Serien die nächste Folge) – „Abspielen“
    // startet dann ohne Runde zum Server; nach einer Änderung (Gesehen …) neu
    androidx.compose.runtime.LaunchedEffect(st.detail) {
        val d = st.detail ?: return@LaunchedEffect
        if (d.kind != at.romeserver.nativ.data.Kind.MOVIE && d.kind != at.romeserver.nativ.data.Kind.SERIES && d.kind != at.romeserver.nativ.data.Kind.EPISODE) return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        graph.playWarm.forget(d.id)
        graph.playWarm.warm(d.id)
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val colors = animated(if (look.mood == MoodMode.AUS) Rs.colors else Rs.colors.withMood(mood))
    // langes Drücken auf eine Folge: gesehen/ungesehen und „Bis hierher gesehen“ (Menü als Blatt von unten)
    val cardMenu = at.romeserver.nativ.design.LocalCardMenu.current
    val epLong: (EpisodeCard) -> Unit = { e ->
        cardMenu(at.romeserver.nativ.design.CardMenu(
            e.title, e.label.ifEmpty { null }, e.imageUrl,
            listOf(
                at.romeserver.nativ.design.MenuAction(if (e.played) "Als ungesehen markieren" else "Als gesehen markieren", Icons.Rounded.Check) { vm.toggleEpisode(e) },
                at.romeserver.nativ.design.MenuAction("Bis hierher als gesehen markieren", Icons.Rounded.DoneAll) { vm.markUpTo(e, toast) },
            ),
        ))
    }
    androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalRsColors provides colors, LocalEpisodeLong provides epLong) {
    DetailContent(
        st, route.title, route.imageUrl, hintBackdrop = route.backdrop,
        onBack = back,
        onPlay = { open(Route.Player(route.id)) },
        onFromStart = { open(Route.Player(route.id, fromStart = true)) },
        onShuffle = {
            val s = graph.sessions.session.value
            if (s != null) scope.launch { graph.repo.randomEpisode(s, route.id, raw.shuffleUnseen)?.let { open(Route.Player(it, fromStart = true)) } }
        },
        onAvatar = { open(Route.Settings) },
        onPlayed = { vm.togglePlayed(toast) },
        onSeasonPlayed = { vm.toggleSeasonPlayed(toast) },
        shuffleUnseen = raw.shuffleUnseen,
        onShuffleMode = vm::toggleShuffleMode,
        onRepair = vm::repair,
        onLiked = vm::toggleLiked,
        onSeason = vm::selectSeason,
        onEpisode = { open(Route.Episode(it.id, it.title, it.imageUrl, seriesHint = route.id)) },
        onEpisodePlay = { open(Route.Player(it.id)) },
        onView = vm::toggleView,
        onLink = { url ->
            val sq = url.removePrefix("seerr:").split(':')
            if (url.startsWith("seerr:") && sq.size == 2) {
                val d = st.detail
                open(Route.Seerr(sq[0], sq[1].toIntOrNull() ?: 0, d?.title.orEmpty(), d?.posterUrl, d?.backdropUrl, "verfuegbar"))
            } else runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
        },
        onSeasonShuffle = { eps ->
            val pool = if (raw.shuffleUnseen) eps.filter { !it.played }.ifEmpty { eps } else eps
            pool.randomOrNull()?.let { open(Route.Player(it.id, fromStart = true)) }
        },
        onCard = { open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) },
        onHome = home,
        avatarUrl = avatar,
        userInitial = graph.sessions.session.value?.userName?.take(1)?.uppercase().orEmpty(),
        onTrailer = { url ->
            runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
        },
        onPerson = { p -> open(Route.Person(p.id, p.name, p.imageUrl)) },
    )
    raw.ask?.let { a -> SeenAskDialog(a, onConfirm = { vm.confirmAsk(toast) }, onDismiss = vm::dismissAsk) }
    }
}

/** Rückfrage „Gesehen-Verlauf reparieren“ (zustandslos): Titel, Erklärung, Abbrechen und – wenn es etwas zu tun gibt – Bestätigen */
@Composable
fun SeenAskDialog(a: SeenAsk, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val c = Rs.colors
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) { SeenAskCard(a, onConfirm, onDismiss) }
}

@Composable
fun SeenAskCard(a: SeenAsk, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val c = Rs.colors
    run {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surface2).padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 16.dp)) {
            RsText(a.title, Rs.type.cardTitle.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold), c.text)
            RsText(a.text, Rs.type.body.copy(fontSize = 15.sp, lineHeight = 21.sp), c.textDim, Modifier.padding(top = 10.dp), maxLines = 8)
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                at.romeserver.nativ.design.RsButton(if (a.confirm == null) "OK" else "Abbrechen", Modifier, primary = a.confirm == null, onClick = onDismiss)
                a.confirm?.let { at.romeserver.nativ.design.RsButton(it, Modifier, onClick = onConfirm) }
            }
        }
    }
}

/*
 * Aufbau wie die Detailseite der bisherigen App (Web-Theme, abgemessen am Pixel 9 Pro XL):
 * Bild randlos bis gut über die Hälfte, darauf links das Poster (134 × 201 dp, ab der Bildschirmmitte), rechts daneben das Logo
 * (mittig in der Höhe) und unten neben dem Poster die Infozeile (Jahr, Laufzeit, ★ 9.0, Tomate 100). Darunter die Knöpfe
 * links ausgerichtet, dann Leitsatz (kursiv) und Beschreibung in großer Schrift, „Mehr anzeigen“ in der Akzentfarbe.
 * Oben schweben Zurück, das Romeserver-Zeichen (zur Startseite) und rechts das Profilbild.
 */
@Composable
fun DetailContent(
    st: DetailState,
    hintTitle: String,
    hintImage: String?,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onPlayed: () -> Unit,
    onLiked: () -> Unit,
    onSeason: (Int) -> Unit,
    onEpisode: (EpisodeCard) -> Unit,
    onCard: (MediaCard) -> Unit,
    onHome: () -> Unit = {},
    avatarUrl: String? = null,
    userInitial: String = "",
    onTrailer: (String) -> Unit = {},
    onFromStart: () -> Unit = {},
    onShuffle: () -> Unit = {},
    onAvatar: () -> Unit = {},
    onEpisodePlay: (EpisodeCard) -> Unit = onEpisode,
    onView: () -> Unit = {},
    onLink: (String) -> Unit = {},
    onSeasonShuffle: (List<EpisodeCard>) -> Unit = {},
    /** Staffel als gesehen/ungesehen (Knopf am Staffelkopf) */
    onSeasonPlayed: () -> Unit = {},
    /** Zufall dieser Serie nur aus ungesehenen Folgen; umschalten im ⋮-Menü */
    shuffleUnseen: Boolean = false,
    onShuffleMode: () -> Unit = {},
    onRepair: () -> Unit = {},
    seasonSheet: Boolean = false,
    hintBackdrop: String? = null,
    onPerson: (at.romeserver.nativ.data.PersonCard) -> Unit = {},
) {
    val c = Rs.colors
    val d = st.detail
    var sheet by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(seasonSheet) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val posterTop = (screenH * 0.505f).coerceIn(300.dp, 560.dp)

    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 28.dp)) {
            item(key = "hero") { Hero(d, hintTitle, hintImage, hintBackdrop, screenH, posterTop) }
            if (d == null) {
                if (st.error != null) item(key = "err") {
                    RsText("Konnte nicht geladen werden: ${st.error}", Rs.type.body, c.textDim, Modifier.padding(16.dp), maxLines = 3)
                }
                return@LazyColumn
            }
            item(key = "meta") {
                Box(Modifier.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null)) {
                Column(Modifier.fillMaxWidth()) {
                    Actions(d, onPlay, onPlayed, onLiked, onTrailer, onFromStart, onShuffle, Modifier.padding(start = 15.dp, end = 15.dp, top = 17.dp), d.seasons.getOrNull(st.season), shuffleUnseen, onShuffleMode, onRepair)
                    Column(Modifier.padding(horizontal = 22.dp)) {
                        d.tagline?.let {
                            RsText(it, TextStyle(fontSize = 16.5.sp, lineHeight = 22.sp, fontStyle = FontStyle.Italic), c.textDim, Modifier.padding(top = 30.dp), maxLines = 3)
                        }
                        // Beschreibung wie bisher: 4 Zeilen, „Mehr anzeigen“ klein in der Akzentfarbe (abgemessen: 17,75 sp / 27 sp)
                        d.overview?.let {
                            ExpandableText(
                                it, Modifier.padding(top = if (d.tagline != null) 10.dp else 54.dp), lines = 4,
                                style = TextStyle(fontSize = 17.75.sp, lineHeight = 27.sp, color = c.text.copy(alpha = 0.95f)),
                                linkStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.accentText),
                            )
                        }
                        if (d.kind != Kind.SERIES) d.genres?.let { RsText(it, Rs.type.body, c.textDim, Modifier.padding(top = 14.dp)) }
                        d.airTime?.let { RsText(it, TextStyle(fontSize = 17.75.sp, lineHeight = 24.sp), c.textDim, Modifier.padding(top = 20.dp)) }
                        LinkChips(d.links, onLink, Modifier.padding(top = if (d.airTime != null) 6.dp else 20.dp))
                    }
                    Spacer(Modifier.height(if (d.kind == Kind.SERIES) 27.dp else 30.dp))
                }
                            }
}
            if (d.kind == Kind.SERIES && d.seasons.isNotEmpty()) {
                val season = d.seasons.getOrNull(st.season) ?: d.seasons.first()
                val eps = st.episodes[season.id]
                item(key = "seasonhead") {
                    Box(Modifier.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null)) {
                    Column {
                        Box(Modifier.padding(horizontal = 22.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
                        Spacer(Modifier.height(22.dp))
                        SeasonHead(
                            season, many = d.seasons.size > 1, episodes = eps?.size, view = st.view,
                            onPick = { sheet = true }, onView = onView, onShuffle = { eps?.let(onSeasonShuffle) }, onLink = onLink,
                            onPlayed = onSeasonPlayed,
                        )
                        Spacer(Modifier.height(18.dp))
                    }
                                    }
}
                if (st.view == EpView.REIHE) {
                    item(key = "shelf:${season.id}") {
                        if (eps == null) EpisodeShelfSkeleton() else EpisodeShelf(eps, startIndex(eps), null, onEpisode, onEpisodePlay)
                    }
                } else if (eps == null) {
                    items(3, key = { "eps$it" }) { EpisodeSkeleton() }
                } else {
                    items(eps, key = { it.id }) { e -> EpisodeListRow(e, false, { onEpisode(e) }, { onEpisodePlay(e) }) }
                }
                item(key = "sp") { Spacer(Modifier.height(30.dp)) }
            }
            // Medieninfo gleich unter der Beschreibung (Filme/Folgen) – auf einen Blick, was die Datei kann
            d.media?.let { m -> item(key = "media") { MediaInfoSection(m, Modifier.padding(bottom = 34.dp)) } }
            val fade = Modifier
            item(key = "people") { Box(fade.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null)) { CastRow("Besetzung & Mitwirkende", d.people, onPerson) } }
            if (st.similar.isNotEmpty()) item(key = "similar") {
                Box(fade.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null)) { MediaRow("Ähnliches", st.similar, RowStyle.POSTER, onCard = onCard, cardWidth = 160.dp) }
            }
        }

        DetailTopBar(list, posterTop, onBack, onHome, avatarUrl, userInitial, onAvatar)
        if (d != null && d.seasons.size > 1) {
            androidx.activity.compose.BackHandler(enabled = sheet) { sheet = false }
            SeasonSheet(sheet, d.seasons, st.season, onPick = { onSeason(it); sheet = false }, onDismiss = { sheet = false })
        }
    }
}

/** Oben: Zurück, Romeserver-Zeichen, Profilbild – schweben über dem Bild; weiter unten liegt ein ruhiger Streifen dahinter */
@Composable
fun DetailTopBar(list: androidx.compose.foundation.lazy.LazyListState, posterTop: Dp, onBack: () -> Unit, onHome: () -> Unit, avatarUrl: String?, userInitial: String, onAvatar: () -> Unit) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    val barAlpha by remember {
        derivedStateOf {
            val past = list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { (posterTop - 80.dp).toPx() }
            if (past) 1f else 0f
        }
    }
    val a by animateFloatAsState(barAlpha, tween(200), label = "bar")
    Box(Modifier.fillMaxWidth().height(top + 86.dp).graphicsLayer { alpha = a }.background(Brush.verticalGradient(listOf(c.bg, c.bg.copy(alpha = 0.92f), c.bg.copy(alpha = 0f)))))
    // wie bisher: knapp unter der Statusleiste
    Row(Modifier.fillMaxWidth().padding(top = top + 16.dp, start = 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        HeaderCircle(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.width(10.dp))
        HeaderCircle(onHome) { Image(painterResource(R.drawable.rs_logo_mark), "Start", modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.weight(1f))
        AvatarCircle(avatarUrl, userInitial, onClick = onAvatar)
    }
}

@Composable
private fun TopRound(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xCC232428)).rsPressable(onClick), contentAlignment = Alignment.Center) { content() }
}

/** Kopf: Bild randlos von oben, läuft unten in den Hintergrund aus; Poster ab der Bildschirmmitte, daneben Logo und Infozeile */
@Composable
private fun Hero(d: Detail?, hintTitle: String, hintImage: String?, hintBackdrop: String?, screenH: Dp, posterTop: Dp) {
    // Nur ein echter Hintergrund kommt hierher – nie das Poster (das sah aufgeblasen aus und wurde dann ersetzt).
    // Die Karte kennt meist schon dieselbe Adresse; das Bild lädt so ab dem Antippen und bleibt einfach stehen.
    DetailHero(
        backdrop = d?.backdropUrl ?: hintBackdrop, hintBackdrop = hintBackdrop,
        // dieselbe Adresse wie die Karte (420 px) → das Bild bleibt einfach stehen; sonst ist es vorgeladen (prewarm)
        poster = if (d == null) hintImage else d.posterUrl ?: hintImage,
        logo = d?.logoUrl?.takeIf { d.kind != Kind.EPISODE }, title = d?.title ?: hintTitle, label = d?.episodeLabel,
        meta = d?.meta.orEmpty(), posterTop = posterTop,
    )
}

/**
 * Kopf der Detailseiten (Bibliothek und Seerr): Bild randlos von oben, läuft unten in den Hintergrund aus; Poster ab der
 * Bildschirmmitte, daneben Logo (sonst Titel) mittig in der Höhe und unten die Infozeile. label: kleine Zeile über dem Titel.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailHero(
    backdrop: String?, hintBackdrop: String?, poster: String?, logo: String?, title: String, label: String?, meta: List<Meta>, posterTop: Dp,
    labelColor: Color = Color.Unspecified, metaSlot: (@Composable () -> Unit)? = null,
) {
    val c = Rs.colors
    val bd = backdrop
    // etwas größer als bisher (134 × 201)
    val posterW = 146.dp
    val posterH = 219.dp
    val imgH = posterTop + 150.dp
    Box(Modifier.fillMaxWidth().height(posterTop + posterH)) {
        Box(Modifier.fillMaxWidth().height(imgH)) {
            Box(Modifier.fillMaxSize().background(c.surface))
            hintBackdrop?.takeIf { it != bd }?.let { RsImage(it, Modifier.fillMaxSize(), ground = false) }
            bd?.let { RsImage(it, Modifier.fillMaxSize(), ground = false) }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Transparent, 0.62f to Color.Transparent, 0.8f to c.bg.copy(alpha = 0.6f), 0.93f to c.bg.copy(alpha = 0.94f), 1f to c.bg,
                    ),
                ),
            )
        }
        Row(Modifier.padding(top = posterTop, start = 15.dp, end = 15.dp).fillMaxWidth().height(posterH)) {
            Box(
                Modifier.width(posterW).fillMaxHeight()
                    .shadow(14.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(RoundedCornerShape(12.dp)).background(c.surface2),
            ) {
                RsImage(poster, Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    Column {
                        label?.let { RsText(it, Rs.type.body.copy(fontWeight = FontWeight.SemiBold), if (labelColor == Color.Unspecified) c.textDim else labelColor, Modifier.padding(bottom = 4.dp)) }
                        if (logo != null) {
                            AsyncImage(
                                model = logo, contentDescription = title, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 96.dp),
                            )
                        } else {
                            RsText(
                                title,
                                TextStyle(fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp),
                                c.text, maxLines = 3,
                            )
                        }
                    }
                }
                if (metaSlot != null) metaSlot()
                else if (meta.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(17.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 2.dp)) {
                        meta.forEach { m -> DetailMetaItem(m) }
                    }
                }
            }
        }
    }
}

/** Infozeile wie bisher: schlichte Schrift, ★ 9.0 und Tomate 100 (ohne Freigabe „NR“) */
@Composable
fun DetailMetaItem(m: Meta) {
    // abgemessen an der bisherigen App: etwas kleiner und minimal gedämpft, goldener runder Stern
    val st = TextStyle(fontSize = 14.6.sp, lineHeight = 20.sp, color = Color(0xFFE8E9EC))
    when (m) {
        is Meta.Text -> BasicText(m.text, style = st, maxLines = 1)
        is Meta.Stars -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(GoldStar, null, tint = Color.Unspecified, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            BasicText(String.format(java.util.Locale.US, "%.1f", m.value), style = st)
        }
        is Meta.Critics -> Row(verticalAlignment = Alignment.CenterVertically) {
            Tomato(fresh = m.percent >= 60, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            BasicText("${m.percent}", style = st)
        }
        is Meta.Badge -> if (!m.text.equals("NR", true) && !m.text.equals("Not Rated", true)) {
            BasicText(m.text, style = st.copy(fontSize = 15.sp), modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 7.dp, vertical = 1.dp))
        }
    }
}

/** Tomate (Rotten Tomatoes): rot mit grünem Stiel; „faul“ als grüner Klecks */
@Composable
private fun Tomato(fresh: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension
        if (fresh) {
            drawCircle(Color(0xFFFA320A), radius = r * 0.42f, center = androidx.compose.ui.geometry.Offset(r * 0.5f, r * 0.56f))
            drawOval(Color(0xFF00912D), topLeft = androidx.compose.ui.geometry.Offset(r * 0.28f, r * 0.08f), size = androidx.compose.ui.geometry.Size(r * 0.44f, r * 0.2f))
        } else {
            drawCircle(Color(0xFF0AC855), radius = r * 0.42f, center = androidx.compose.ui.geometry.Offset(r * 0.5f, r * 0.52f))
        }
    }
}

/** Knöpfe wie bisher, links ausgerichtet: Abspielen, Trailer, Zufall (Serien), Gesehen, Merkliste, ⋮ – Flächen in der Stimmungsfarbe */
@Composable
private fun Actions(
    d: Detail, onPlay: () -> Unit, onPlayed: () -> Unit, onLiked: () -> Unit, onTrailer: (String) -> Unit,
    onFromStart: () -> Unit, onShuffle: () -> Unit, modifier: Modifier, season: at.romeserver.nativ.data.SeasonRef? = null,
    shuffleUnseen: Boolean = false, onShuffleMode: () -> Unit = {}, onRepair: () -> Unit = {},
) {
    var more by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val off = at.romeserver.nativ.feature.offline.LocalOffline.current
    val series = d.kind == Kind.SERIES
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PlayButton(if (d.progress != null) "Fortsetzen" else "Abspielen", Icons.Rounded.PlayArrow, Modifier.height(52.dp), onClick = onPlay)
        d.trailerUrl?.let { url -> CircleButton(Icons.Rounded.Theaters, "Trailer", size = 48.dp) { onTrailer(url) } }
        if (d.kind == Kind.SERIES) CircleButton(Icons.Rounded.Shuffle, "Zufällige Folge", size = 48.dp, onClick = onShuffle)
        // grün nur, wenn gesehen – sonst ein normaler Knopf (sonst sieht „ungesehen“ wie „gesehen“ aus)
        CircleButton(Icons.Rounded.Check, if (d.played) "Gesehen" else "Als gesehen markieren", size = 48.dp, active = d.played, tint = if (d.played) at.romeserver.nativ.design.WatchedTint else null, onClick = onPlayed)
        CircleButton(if (d.liked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Merkliste", size = 48.dp, active = d.liked, tint = at.romeserver.nativ.design.WatchlistTint, onClick = onLiked)
        // Film: Herunterladen als Knopf; Serie: die gezeigte Staffel im Menü (sonst wird die Reihe zu voll)
        if (!series && d.kind == Kind.MOVIE) at.romeserver.nativ.feature.offline.DownloadButton(off.mine.firstOrNull { it.id == d.id }) {
            off.ask(at.romeserver.nativ.feature.offline.DownloadAsk(d.id))
        }
        if (series && season != null) Box {
            CircleButton(Icons.Rounded.MoreVert, "Mehr", size = 48.dp) { more = true }
            androidx.compose.material.DropdownMenu(expanded = more, onDismissRequest = { more = false }, modifier = Modifier.background(Rs.colors.surface2)) {
                if (series && season != null) androidx.compose.material.DropdownMenuItem(onClick = {
                    more = false
                    off.ask(at.romeserver.nativ.feature.offline.DownloadAsk(d.id, season.id))
                }) { RsText("${season.name} herunterladen", Rs.type.body, Rs.colors.text) }
                // Zufall je Serie: nur ungesehene oder alle Folgen (Haken = nur ungesehene)
                androidx.compose.material.DropdownMenuItem(onClick = { more = false; onShuffleMode() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RsText("Zufall nur aus ungesehenen Folgen", Rs.type.body, Rs.colors.text, Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(12.dp))
                        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                            if (shuffleUnseen) Icon(Icons.Rounded.Check, "an", tint = Rs.colors.accentText, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                androidx.compose.material.DropdownMenuItem(onClick = { more = false; onRepair() }) { RsText("Gesehen-Verlauf reparieren …", Rs.type.body, Rs.colors.text) }
            }
        }
    }
    d.progress?.let { p ->
        Box(Modifier.padding(start = 15.dp, end = 15.dp, top = 14.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(Rs.colors.accentFill))
        }
    }
}

@Composable
private fun EpisodeRow(e: EpisodeCard, onClick: () -> Unit) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().rsPressable(onClick).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(148.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface2)) {
            RsImage(e.imageUrl, Modifier.fillMaxSize())
            e.progress?.let { p ->
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.45f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(c.accent))
                }
            }
            if (e.played) {
                Box(Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp).clip(CircleShape).background(at.romeserver.nativ.design.WatchedFill), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            RsText(listOfNotNull(e.label.ifEmpty { null }, e.runtime).joinToString(" · "), Rs.type.cardSub, c.textDim)
            RsText(e.title, Rs.type.cardTitle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold), c.text, Modifier.padding(top = 2.dp), maxLines = 2)
            e.overview?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 12.5.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 4.dp), maxLines = 2) }
        }
    }
}

@Composable
private fun EpisodeSkeleton() {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp)) {
        Box(Modifier.width(148.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(70.dp).height(10.dp).clip(RsShapes.small).background(c.surface))
            Box(Modifier.fillMaxWidth(0.8f).height(13.dp).clip(RsShapes.small).background(c.surface))
            Box(Modifier.fillMaxWidth(0.6f).height(10.dp).clip(RsShapes.small).background(c.surface))
        }
    }
}
