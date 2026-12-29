package at.romeserver.nativ.feature.detail

import at.romeserver.nativ.design.wheel
import at.romeserver.nativ.feature.requests.ref
import at.romeserver.nativ.feature.requests.route
import kotlinx.coroutines.flow.first
import at.romeserver.nativ.design.RsFont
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Replay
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
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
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
    /** Staffeln und Folgen am Handy wie bis 3.4 */
    val oldEpisodes: Boolean = false,
    /** Zufall dieser Serie nur aus ungesehenen Folgen (je Serie gemerkt, sonst die allgemeine Einstellung) */
    val shuffleUnseen: Boolean = false,
    /** „Radarr“/„Sonarr“, wenn man den Titel dort entfernen darf und er dort ist – sonst null (kein Menüpunkt) */
    val arrRemove: String? = null,
    /** Admin am Server: „Angaben aktualisieren“ und „Neu zuordnen“ im ⋮-Menü */
    val admin: Boolean = false,
    /** Sammlung: die ganze Reihe bei Seerr (für „Fehlt noch“); asking = wird gerade angefragt */
    val reihe: at.romeserver.nativ.data.SeerrCollection? = null,
    val asking: Boolean = false,
)

/** Teile der Reihe, die nicht in der Bibliothek sind */
internal fun DetailState.missing(): List<at.romeserver.nativ.data.SeerrItem> {
    val d = detail ?: return emptyList()
    val mine = d.members.orEmpty().map { it.id.replace("-", "") }.toSet()
    return reihe?.teile.orEmpty().filter { it.tmdb !in d.memberTmdb && it.jf?.replace("-", "") !in mine && it.status != "verfuegbar" }
}


/** Was da ist: der Inhalt der Sammlung, dazu Teile der Reihe, die zwar in der Bibliothek, aber nicht in dieser Sammlung liegen */
internal fun DetailState.owned(): List<MediaCard> {
    val d = detail ?: return emptyList()
    val m = d.members.orEmpty()
    val mine = m.map { it.id.replace("-", "") }.toSet()
    return m + reihe?.teile.orEmpty().mapNotNull { x ->
        val jf = x.jf ?: return@mapNotNull null
        if (x.status != "verfuegbar" || x.tmdb in d.memberTmdb || jf.replace("-", "") in mine) null
        else MediaCard(jf, x.titel, x.jahr, x.poster, kind = Kind.MOVIE)
    }
}

class DetailViewModel(private val graph: AppGraph, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow(DetailState())
    val state: StateFlow<DetailState> = _state
    // vor dem ersten Laden anlegen – sonst setzte die spätere Zuweisung die Zeit des schon vorbereiteten Ladens zurück
    private var loadedAt = 0L

    init {
        load()
        viewModelScope.launch { graph.sessions.session.value?.let { s -> if (graph.repo.isAdmin(s)) _state.value = _state.value.copy(admin = true) } }
        val k = graph.prefs.getString("zufall-$id", null)
        _state.value = _state.value.copy(shuffleUnseen = if (k == null) graph.play.value.shuffleUnseen else k == "neu")
    }

    /** Zufall dieser Serie: nur ungesehene oder alle Folgen (gilt nur für diese Serie) */
    fun setShuffleMode(v: Boolean, toast: (at.romeserver.nativ.design.Toast) -> Unit) {
        if (v == _state.value.shuffleUnseen) return
        _state.value = _state.value.copy(shuffleUnseen = v)
        graph.prefs.edit().putString("zufall-$id", if (v) "neu" else "alle").apply()
        toast(at.romeserver.nativ.design.Toast(if (v) "Zufall aus ungesehenen" else "Zufall aus allen Folgen"))
    }

    fun toggleView() = graph.look.set(graph.look.look.value.let { it.copy(epList = !it.epList) })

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

    /** nach „Neu zuordnen“/„Angaben aktualisieren“: in ein paar Sekunden mit den neuen Angaben */
    fun reloadSoon() {
        graph.preload.forget(id)
        viewModelScope.launch { repeat(2) { kotlinx.coroutines.delay(4_000); loadedAt = 1L; refreshIfOld() } }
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
        checkArr(d)
        loadReihe(d)
    }

    /** Sammlung: welche Teile gibt es insgesamt? (nur mit Seerr) */
    private fun loadReihe(d: Detail) {
        val set = d.setId ?: return
        val path = "/seerr/sammlung/$set"
        graph.rs.peek<at.romeserver.nativ.data.SeerrCollection>(path)?.first?.let { _state.value = _state.value.copy(reihe = it) }
        viewModelScope.launch {
            if (graph.rs.me.value == null) kotlinx.coroutines.withTimeoutOrNull(8_000) { graph.rs.me.first { it != null } }
            if (graph.rs.me.value?.dienste?.seerr != true) return@launch
            runCatching { graph.rs.get<at.romeserver.nativ.data.SeerrCollection>(path) }.onSuccess { _state.value = _state.value.copy(reihe = it) }
        }
    }

    /** alle fehlenden Teile anfragen, einen nach dem anderen */
    fun requestMissing(toast: (at.romeserver.nativ.design.Toast) -> Unit) {
        val d = _state.value.detail ?: return
        if (_state.value.asking) return
        val todo = _state.value.missing().filter { it.status.isEmpty() }
        if (todo.isEmpty()) return
        _state.value = _state.value.copy(asking = true)
        viewModelScope.launch {
            var ok = 0; var why: String? = null
            for (x in todo) runCatching { graph.rs.send<at.romeserver.nativ.data.RsOk>("POST", "/seerr/anfrage", mapOf("art" to "film", "tmdb" to x.tmdb)) }
                .onSuccess { ok++ }.onFailure { e -> why = e.message ?: "Seerr antwortet gerade nicht" }
            graph.rs.dirty()
            _state.value = _state.value.copy(asking = false)
            toast(at.romeserver.nativ.design.Toast(listOfNotNull(
                if (ok > 0) (if (ok == 1) "1 Film angefragt" else "$ok Filme angefragt") else null,
                why?.let { "${todo.size - ok} nicht möglich: $it" },
            ).joinToString(" · ")))
            loadReihe(d)
        }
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

    /**
     * Darf man den Titel aus Radarr/Sonarr entfernen (Admin oder Recht „entfernen“) und ist er dort? Nur dann gibt es den
     * Menüpunkt – gefragt wird einmal, wenn die Seite steht.
     */
    private var arrAsked = false
    private fun checkArr(d: Detail) {
        if (arrAsked || (d.kind != Kind.MOVIE && d.kind != Kind.SERIES)) return
        val me = graph.rs.me.value ?: return
        if (!me.admin && !me.rechte.entfernen) return
        arrAsked = true
        val art = if (d.kind == Kind.SERIES) "serie" else "film"
        val q = listOfNotNull("art=$art", d.ids["tmdb"]?.let { "tmdb=$it" }, d.ids["tvdb"]?.let { "tvdb=$it" }, d.ids["imdb"]?.let { "imdb=$it" }).joinToString("&")
        viewModelScope.launch {
            runCatching { graph.rs.get<at.romeserver.nativ.data.SeerrArr>("/arr?$q") }.getOrNull()
                ?.takeIf { it.gefunden && it.entfernen }
                ?.let { a -> _state.value = _state.value.copy(arrRemove = if (a.dienst == "sonarr") "Sonarr" else "Radarr") }
        }
    }

    /** aus Radarr/Sonarr entfernen, samt Dateien – der Titel verschwindet beim nächsten Einlesen aus der Bibliothek */
    fun removeFromArr(toast: (at.romeserver.nativ.design.Toast) -> Unit, done: () -> Unit) {
        val d = _state.value.detail ?: return
        val svc = _state.value.arrRemove ?: return
        val art = if (d.kind == Kind.SERIES) "serie" else "film"
        val body = buildString {
            append("{\"art\":\"$art\",\"dateien\":true")
            d.ids["tmdb"]?.toIntOrNull()?.let { append(",\"tmdb\":$it") }
            d.ids["tvdb"]?.toIntOrNull()?.let { append(",\"tvdb\":$it") }
            d.ids["imdb"]?.let { append(",\"imdb\":\"$it\"") }
            append("}")
        }
        viewModelScope.launch {
            runCatching { graph.rs.raw("POST", "/arr/entfernen", body) }
                .onSuccess { toast(at.romeserver.nativ.design.Toast("Aus $svc entfernt")); _state.value = _state.value.copy(arrRemove = null); done() }
                .onFailure { e -> toast(at.romeserver.nativ.design.Toast(e.message ?: "Entfernen fehlgeschlagen")) }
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
        graph.preload.forget(id); toggle({ it.played }, { dd, v -> dd.copy(played = v, progress = null, remainMin = null) }) { s, v -> graph.repo.setPlayed(s, id, v) }
    }

    /** Staffel als gesehen/ungesehen (Knopf am Staffelkopf) */
    fun toggleSeasonPlayed(toast: (at.romeserver.nativ.design.Toast) -> Unit) {
        val d = _state.value.detail ?: return
        val season = d.seasons.getOrNull(_state.value.season) ?: return
        markMany(season.id, !(season.played || season.unplayed == 0), toast)
    }

    // ---- Serie/Staffel auf einmal: vorher sichern, danach „Rückgängig“ ----

    private val backupDir get() = java.io.File(graph.platform.filesDir, "gesehen").apply { mkdirs() }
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

    /** eine Folge gesehen/ungesehen (Menü beim langen Drücken); die angefangene Stelle ist danach weg */
    fun markEpisode(e: EpisodeCard, v: Boolean) {
        val s = graph.sessions.session.value ?: return
        fun put(n: EpisodeCard) { _state.value = _state.value.copy(episodes = _state.value.episodes.mapValues { (_, eps) -> eps.map { if (it.id == e.id) n else it } }) }
        graph.preload.forget(id)
        put(e.copy(played = v, progress = null))
        viewModelScope.launch {
            runCatching { graph.repo.setPlayed(s, e.id, v) }.onFailure { put(e) }
            graph.playWarm.forget(e.id); graph.playWarm.forget(id)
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
    val rsMe by graph.rs.me.collectAsStateWithLifecycle()
    val mayEdit = rsMe?.rechte?.metadaten == true
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.refreshIfOld() }
    val platform = at.romeserver.nativ.platform.LocalPlatform.current
    val avatar by androidx.compose.runtime.produceState(graph.repo.userImageNow()) {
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
    // bleibt man auf der Seite, die Seerr-Angaben zum Titel schon holen: der Link „Seerr“ öffnet dann fertig
    val sqLink = st.detail?.links?.firstOrNull { it.url.startsWith("seerr:") }?.url
    androidx.compose.runtime.LaunchedEffect(sqLink) {
        val sq = sqLink?.split(':') ?: return@LaunchedEffect
        kotlinx.coroutines.delay(1_500)
        sq.getOrNull(2)?.toIntOrNull()?.let { graph.seerrWarm.start(sq[1], it) }
    }
    val colors = animated(if (look.mood == MoodMode.AUS) Rs.colors else Rs.colors.withMood(mood))
    // langes Drücken auf eine Folge: gesehen/ungesehen und „Bis hierher gesehen“ (Menü als Blatt von unten)
    val cardMenu = at.romeserver.nativ.design.LocalCardMenu.current
    val epLong: (EpisodeCard) -> Unit = { e ->
        cardMenu(at.romeserver.nativ.design.CardMenu(
            e.title, e.label.ifEmpty { null }, e.imageUrl,
            listOf(at.romeserver.nativ.design.MenuAction("Abspielen", Icons.Rounded.PlayArrow) { open(Route.Player(e.id)) }) +
            at.romeserver.nativ.design.seenActions(e.played, e.progress != null) { vm.markEpisode(e, it) } + listOf(
                at.romeserver.nativ.design.MenuAction("Bis hierher als gesehen markieren", Icons.Rounded.DoneAll) { vm.markUpTo(e, toast) },
            ),
        ))
    }
    var askRemove by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var identify by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalRsColors provides colors, LocalEpisodeLong provides epLong) {
    DetailContent(
        st.copy(view = if (look.epList) EpView.LISTE else EpView.REIHE, oldEpisodes = look.epOld), route.title, route.imageUrl, hintBackdrop = route.backdrop,
        onBack = back,
        // Sammlung: der angefangene oder erste ungesehene Teil (die Sammlung selbst lässt sich nicht abspielen)
        onPlay = {
            val m = raw.detail?.members
            if (m == null) open(Route.Player(route.id, fromStart = raw.detail?.finished == true))
            else if (raw.detail?.finished == true) m.firstOrNull()?.let { open(Route.Player(it.id, fromStart = true)) }
            else (m.firstOrNull { it.progress != null } ?: m.firstOrNull { !it.played } ?: m.firstOrNull())?.let { open(Route.Player(it.id)) }
        },
        onSeerr = { open(it.ref().route()) },
        onRequestMissing = { vm.requestMissing(toast) },
        onFromStart = { open(Route.Player(route.id, fromStart = true)) },
        onShuffle = {
            val s = graph.sessions.session.value
            if (s != null) scope.launch { graph.repo.randomEpisode(s, route.id, raw.shuffleUnseen)?.let { open(Route.Player(it, fromStart = true, shuffle = if (raw.shuffleUnseen) 2 else 1)) } }
        },
        onAvatar = { open(Route.Settings) },
        onPlayed = { vm.togglePlayed(toast) },
        onSeasonPlayed = { vm.toggleSeasonPlayed(toast) },
        onRemoveArr = { askRemove = true },
        onAdminRefresh = if (raw.admin) ({
            scope.launch {
                runCatching { graph.admin.refreshItem(route.id, replace = false) }
                    .onSuccess { toast(at.romeserver.nativ.design.Toast("Angaben und Bilder werden ergänzt")); vm.reloadSoon() }
                    .onFailure { e -> toast(at.romeserver.nativ.design.Toast(e.message ?: "Hat nicht geklappt")) }
            }
        }) else null,
        onIdentify = if (raw.admin && (raw.detail?.kind == at.romeserver.nativ.data.Kind.MOVIE || raw.detail?.kind == at.romeserver.nativ.data.Kind.SERIES)) ({ identify = true }) else null,
        onEditMeta = if ((raw.admin || mayEdit) && raw.detail != null) ({ open(Route.EditMeta(route.id, raw.detail?.title.orEmpty())) }) else null,
        shuffleUnseen = raw.shuffleUnseen,
        onShuffleMode = { vm.setShuffleMode(it, toast) },
        onLiked = vm::toggleLiked,
        onSeason = vm::selectSeason,
        onEpisode = { open(Route.Episode(it.id, it.title, it.imageUrl, seriesHint = route.id)) },
        onEpisodePlay = { open(Route.Player(it.id)) },
        onView = vm::toggleView,
        onLink = { url ->
            val sq = url.removePrefix("seerr:").split(':')
            if (url.startsWith("seerr:") && sq.size == 2) {
                val d = st.detail
                // alles vom Kopf mitgeben: die Seerr-Seite zeigt dieselben Bilder, dieselbe Farbe – es wechselt nur, was darunter steht
                val n = sq[1].toIntOrNull() ?: 0
                graph.look.adopt("sq:${sq[0]}:$n", d?.id ?: route.id)
                open(Route.Seerr(sq[0], n, d?.title.orEmpty(), d?.posterUrl ?: route.imageUrl, d?.backdropUrl ?: route.backdrop, "verfuegbar", logo = d?.logoUrl))
            } else platform.openUrl(url)
        },
        onSeasonShuffle = { eps ->
            val pool = if (raw.shuffleUnseen) eps.filter { !it.played }.ifEmpty { eps } else eps
            pool.randomOrNull()?.let { open(Route.Player(it.id, fromStart = true, shuffle = if (raw.shuffleUnseen) 2 else 1)) }
        },
        onCard = { open(Route.Detail(it.id, it.title, it.imageUrl, it.backdropUrl, it.logoUrl)) },
        onHome = home,
        avatarUrl = avatar,
        userInitial = graph.sessions.session.value?.userName?.take(1)?.uppercase().orEmpty(),
        onTrailer = { url ->
            platform.openUrl(url)
        },
        onPerson = { p -> open(Route.Person(p.id, p.name, p.imageUrl)) },
    )
    if (identify) raw.detail?.let { d ->
        val year = d.meta.firstNotNullOfOrNull { (it as? at.romeserver.nativ.data.Meta.Text)?.text?.take(4)?.toIntOrNull()?.takeIf { y -> y in 1880..2100 } }
        at.romeserver.nativ.feature.admin.IdentifySheet(
            graph, d.id, d.kind == at.romeserver.nativ.data.Kind.SERIES, d.title, year,
            onDone = { identify = false; vm.reloadSoon() }, onDismiss = { identify = false },
        )
    }
    if (askRemove) {
        val t = raw.detail?.title.orEmpty()
        val svc = raw.arrRemove ?: "Radarr"
        at.romeserver.nativ.feature.requests.ConfirmDialog(
            "Aus $svc entfernen?", "„$t“ wird aus $svc gelöscht – samt Dateien auf dem Server. Danach verschwindet es aus der Bibliothek.",
            "Entfernen", danger = true, onDismiss = { askRemove = false },
            onOk = { askRemove = false; vm.removeFromArr(toast) { back() } },
        )
    }
    }
}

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
    /** Sammlung: fehlender Teil angetippt / alle fehlenden anfragen */
    onSeerr: (at.romeserver.nativ.data.SeerrItem) -> Unit = {},
    onRequestMissing: () -> Unit = {},
    avatarUrl: String? = null,
    userInitial: String = "",
    onTrailer: (String) -> Unit = {},
    onFromStart: () -> Unit = {},
    onShuffle: () -> Unit = {},
    onAvatar: () -> Unit = {},
    onEpisodePlay: (EpisodeCard) -> Unit = onEpisode,
    onView: () -> Unit = {},
    onLink: (String) -> Unit = {},
    /** „Aus Radarr/Sonarr entfernen“ (nur wer darf und wenn er dort ist) */
    onRemoveArr: (() -> Unit)? = null,
    /** Admin: fehlende Angaben/Bilder holen bzw. „Neu zuordnen“ öffnen */
    onAdminRefresh: (() -> Unit)? = null,
    onIdentify: (() -> Unit)? = null,
    onEditMeta: (() -> Unit)? = null,
    onSeasonShuffle: (List<EpisodeCard>) -> Unit = {},
    /** Staffel als gesehen/ungesehen (Knopf am Staffelkopf) */
    onSeasonPlayed: () -> Unit = {},
    /** Zufall dieser Serie nur aus ungesehenen Folgen; umschalten im ⋮-Menü */
    shuffleUnseen: Boolean = false,
    onShuffleMode: (Boolean) -> Unit = {},
    seasonSheet: Boolean = false,
    hintBackdrop: String? = null,
    onPerson: (at.romeserver.nativ.data.PersonCard) -> Unit = {},
) {
    val c = Rs.colors
    val d = st.detail
    var sheet by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(seasonSheet) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val screenH = at.romeserver.nativ.platform.screenDp().height
    val list = at.romeserver.nativ.design.pageListState()
    val density = LocalDensity.current
    val wide = Rs.layout.wide
    // breit: Bild höher hinauf, Poster und Titel größer; darunter eine ruhige Spalte statt über die ganze Breite
    val posterTop = detailPosterTop(screenH)
    val pad = Rs.layout.pad
    // breit gehören die Angaben zum Kopf (dort ohne eigenen Rand)
    val ip = if (wide) 0.dp else pad
    val tp = if (wide) 0.dp else pad + 7.dp

    val long = if (wide) false else rememberLong(d?.overview)
    val cols = at.romeserver.nativ.design.setCols(at.romeserver.nativ.platform.screenDp().width - (if (wide) Rs.layout.rail else 0.dp) - pad * 2)
    val fit = remember { FitState() }
    // Knöpfe, Fortschritt, Spruch, Beschreibung
    val meta: @Composable () -> Unit = {
        if (d != null) Column(Modifier.widthIn(max = if (wide) 1000.dp else Dp.Infinity).fillMaxWidth()) {
            Actions(d, onPlay, onPlayed, onLiked, onTrailer, onFromStart, onShuffle, Modifier.padding(start = ip, end = ip, top = if (wide) 26.dp else 17.dp), d.seasons.getOrNull(st.season), shuffleUnseen, onShuffleMode, st.arrRemove, onRemoveArr, onAdminRefresh, onIdentify, onEditMeta, inset = ip)
            Column(Modifier.padding(horizontal = tp)) {
                d.tagline?.let {
                    RsText(it, TextStyle(fontFamily = RsFont.family, fontSize = 16.5.sp, lineHeight = 22.sp, fontStyle = FontStyle.Italic), c.textDim, Modifier.padding(top = if (wide) 24.dp else 30.dp), maxLines = 3)
                }
                // Beschreibung wie bisher: 4 Zeilen, „Mehr anzeigen“ klein in der Akzentfarbe (abgemessen: 17,75 sp / 27 sp)
                d.overview?.let {
                    ExpandableText(
                        it, Modifier.padding(top = if (d.tagline != null) 10.dp else if (wide) 24.dp else 54.dp), lines = 4,
                        style = TextStyle(fontFamily = RsFont.family, fontSize = 17.75.sp, lineHeight = 27.sp, color = c.text.copy(alpha = 0.95f)),
                        linkStyle = TextStyle(fontFamily = RsFont.family, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.accentText),
                        long = long,
                    )
                }
                if (d.kind != Kind.SERIES) d.genres?.let { RsText(it, Rs.type.body, c.textDim, Modifier.padding(top = 14.dp)) }
                d.airTime?.let { RsText(it, TextStyle(fontFamily = RsFont.family, fontSize = 17.75.sp, lineHeight = 24.sp), c.textDim, Modifier.padding(top = 20.dp)) }
                LinkChips(d.links, onLink, Modifier.padding(top = if (d.airTime != null) 6.dp else 20.dp))
            }
            if (!wide) Spacer(Modifier.height(if (d.kind == Kind.SERIES) 27.dp else 30.dp))
        }
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().wheel(list), contentPadding = PaddingValues(bottom = bottom + 28.dp)) {
            if (wide) item(key = "hero") { Hero(d, hintTitle, hintImage, hintBackdrop, screenH, posterTop, meta) }
            else item(key = "hero") { FitHero(fit, d?.id, meta) { top -> Hero(d, hintTitle, hintImage, hintBackdrop, screenH, top) } }
            if (d == null) {
                if (st.error != null) item(key = "err") {
                    RsText("Konnte nicht geladen werden: ${st.error}", Rs.type.body, c.textDim, Modifier.padding(16.dp), maxLines = 3)
                }
                return@LazyColumn
            }
            if (d.kind == Kind.SERIES && d.seasons.isNotEmpty()) {
                val season = d.seasons.getOrNull(st.season) ?: d.seasons.first()
                val eps = st.episodes[season.id]
                item(key = "seasonhead") {
                    Box(Modifier.then(if (wide) Modifier else Modifier.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null))) {
                    Column {
                        Box(Modifier.padding(horizontal = if (wide) pad else pad + 7.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
                        Spacer(Modifier.height(22.dp))
                        if (wide) SeasonHead(
                            season, many = d.seasons.size > 1, count = seasonCount(season, eps),
                            onPick = { sheet = true }, onShuffle = { eps?.let(onSeasonShuffle) }, onLink = onLink,
                            onPlayed = onSeasonPlayed,
                            shuffleUnseen = shuffleUnseen, onShuffleMode = onShuffleMode,
                        ) else if (st.oldEpisodes) ClassicSeasonHead(
                            season, many = d.seasons.size > 1, episodes = eps?.size, view = st.view,
                            onPick = { sheet = true }, onView = onView, onShuffle = { eps?.let(onSeasonShuffle) }, onLink = onLink,
                            onPlayed = onSeasonPlayed,
                            shuffleUnseen = shuffleUnseen, onShuffleMode = onShuffleMode,
                        ) else PhoneSeasons(
                            d.seasons, st.season, eps, st.view, onPick = onSeason, onView = onView, onShuffle = { eps?.let(onSeasonShuffle) },
                            onLink = onLink, onPlayed = onSeasonPlayed, shuffleUnseen = shuffleUnseen, onShuffleMode = onShuffleMode,
                        )
                        Spacer(Modifier.height(18.dp))
                    }
                                    }
}
                // die Folge, die dran ist – erst wenn man die Staffel angefangen hat
                val next = if (eps != null && eps.any { it.played || it.progress != null }) eps.getOrNull(startIndex(eps))?.takeIf { !it.played }?.id else null
                if (wide) {
                    // am Rechner immer untereinander, mit großem Bild und Beschreibung
                    if (eps == null) items(3, key = { "eps$it" }) { EpisodeSkeleton() }
                    else items(eps, key = { it.id }) { e -> EpisodeListRow(e, false, { onEpisode(e) }, { onEpisodePlay(e) }, next = e.id == next) }
                } else if (st.oldEpisodes) {
                    if (st.view == EpView.REIHE) item(key = "alt:${season.id}") {
                        if (eps == null) EpisodeShelfSkeleton() else EpisodeShelf(eps, startIndex(eps), null, onEpisode, onEpisodePlay)
                    } else if (eps == null) item(key = "wait:${season.id}") { PhoneWait(st.view) }
                    else items(eps, key = { it.id }) { e -> EpisodeListRow(e, false, { onEpisode(e) }, { onEpisodePlay(e) }) }
                } else if (eps == null) item(key = "wait:${season.id}") { PhoneWait(st.view) }
                else if (st.view == EpView.REIHE) item(key = "shelf:${season.id}") { PhoneShelf(eps, startIndex(eps), next, onEpisode, onEpisodePlay) }
                else items(eps, key = { it.id }) { e -> PhoneRow(e, e.id == next, { onEpisode(e) }, { onEpisodePlay(e) }) }
                item(key = "sp") { Spacer(Modifier.height(30.dp)) }
            }
            // Sammlung: was da ist, darunter was noch fehlt
            if (d.members != null) {
                val m = st.owned()
                val gone = st.missing()
                if (m.isEmpty() && gone.isEmpty()) item(key = "leer") {
                    RsText("In dieser Sammlung ist noch nichts.", Rs.type.body, c.textDim, Modifier.padding(start = pad, end = pad, bottom = 30.dp), maxLines = 2)
                }
                gridRows("da", if (gone.isEmpty()) null else "In deiner Bibliothek", null, m, cols, pad) { x, w -> at.romeserver.nativ.design.PosterCard(x, w) { onCard(x) } }
                val free = gone.count { it.status.isEmpty() }
                gridRows(
                    "fehlt", "Fehlt noch",
                    if (free == 0) null else ({
                        at.romeserver.nativ.feature.requests.SmallButton(if (st.asking) "Wird angefragt …" else if (free == 1) "Anfragen" else "Alle $free anfragen", primary = true) { onRequestMissing() }
                    }),
                    gone, cols, pad,
                ) { x, w -> at.romeserver.nativ.feature.requests.SeerrCard(x, w, showKind = false) { onSeerr(x) } }
                item(key = "nach-sammlung") { Spacer(Modifier.height(30.dp)) }
            }
            // Medieninfo gleich unter der Beschreibung (Filme/Folgen) – auf einen Blick, was die Datei kann
            d.media?.let { m -> item(key = "media") { MediaInfoSection(m, Modifier.padding(bottom = 34.dp)) } }
            val fade = Modifier
            item(key = "people") { Box(fade.then(if (wide) Modifier else Modifier.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null))) { CastRow("Besetzung & Mitwirkende", d.people, onPerson) } }
            if (st.similar.isNotEmpty()) item(key = "similar") {
                Box(fade.then(if (wide) Modifier else Modifier.animateItem(fadeInSpec = tween(240), placementSpec = null, fadeOutSpec = null))) { MediaRow("Ähnliches", st.similar, RowStyle.POSTER, onCard = onCard, cardWidth = 160.dp) }
            }
        }

        DetailTopBar(list, posterTop, onBack, onHome, avatarUrl, userInitial, onAvatar, minimal = wide)
        if ((wide || st.oldEpisodes) && d != null && d.seasons.size > 1) {
            at.romeserver.nativ.platform.BackHandler(enabled = sheet) { sheet = false }
            SeasonSheet(sheet, d.seasons, st.season, onPick = { onSeason(it); sheet = false }, onDismiss = { sheet = false }, covers = !wide)
        }
    }
}

/**
 * Kopf der Detailseiten am Rechner: steht mit seinem unteren Ende immer gleich weit über dem unteren Fensterrand, darunter
 * beginnen Staffeln oder Besetzung. So ist der Abstand dorthin bei jedem Titel gleich, und bei wenig Text bleibt oben mehr
 * vom Bild frei statt unten ein Loch. Einmal gesetzt, bleibt er stehen: Klappt man den Text auf, wächst er nur nach unten.
 */
@Composable
private fun Modifier.standOnFold(start: Dp, screenH: Dp, settled: Boolean): Modifier {
    val spot = remember { FoldTop() }
    // Angaben kommen erst nach dem Öffnen: vom vorläufigen Platz dorthin gleiten statt springen
    val slide = remember { androidx.compose.animation.core.Animatable(if (settled) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(settled) { if (settled && slide.value < 1f) slide.animateTo(1f, tween(300, easing = at.romeserver.nativ.design.RsMotion.standard)) }
    return this.layout { m, k ->
        val p = m.measure(k.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
        val h = screenH.roundToPx(); val low = FOLD_GAP.roundToPx()
        if (settled && (spot.top < 0 || spot.w != k.maxWidth || spot.h != h)) { spot.top = (h - low - p.height).coerceAtLeast(FOLD_MIN.roundToPx()); spot.w = k.maxWidth; spot.h = h; FoldTop.last = spot.top; FoldTop.lastH = h }
        // noch ohne Angaben: dort anfangen, wo der Kopf der vorigen Seite stand – meist ist es fast dieselbe Stelle
        if (spot.from < 0) spot.from = if (FoldTop.last >= 0 && FoldTop.lastH == h) FoldTop.last else start.roundToPx()
        val from = spot.from; val to = if (spot.top < 0) from else spot.top
        layout(p.width, maxOf(h, to + p.height + low)) { p.place(0, from + ((to - from) * slide.value).roundToInt()) }
    }
}

/** gemerkter Platz des Kopfes samt den Fenstermaßen, für die er gilt */
private class FoldTop { var top = -1; var from = -1; var w = 0; var h = 0; companion object { var last = -1; var lastH = 0 } }
private val FOLD_GAP = 36.dp
private val FOLD_MIN = 88.dp

/** Wo das Poster der Detailseiten beginnt: Handy ab der Bildschirmmitte, breit höher (das Bild ist breiter als hoch) */
@Composable
fun detailPosterTop(screenH: Dp): Dp =
    if (Rs.layout.wide) (screenH - widePosterH(screenH) - 390.dp).coerceIn(96.dp, 460.dp) else (screenH * 0.505f).coerceIn(300.dp, 560.dp)

/** Poster-Raster als Zeilen einer Liste, mit Überschrift und (wahlweise) Knopf rechts */
private fun <T> androidx.compose.foundation.lazy.LazyListScope.gridRows(
    key: String, title: String?, end: (@Composable () -> Unit)?, all: List<T>, cols: Int, pad: Dp, card: @Composable (T, Dp) -> Unit,
) {
    if (all.isEmpty()) return
    if (title != null) item(key = "$key-kopf") {
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad, top = if (key == "fehlt") 34.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            RsText(title, Rs.type.sectionTitle, Rs.colors.text, if (Rs.layout.wide) Modifier else Modifier.weight(1f))
            if (Rs.layout.wide) Spacer(Modifier.width(18.dp))
            end?.invoke()
        }
    }
    all.chunked(cols).forEachIndexed { i, row ->
        item(key = "$key-$i") {
            Row(Modifier.padding(start = pad, end = pad, top = if (i == 0 && title == null) 0.dp else 14.dp), horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(12.dp))) {
                row.forEach { x -> androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) { card(x, maxWidth) } }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Beschreibung der Detailseiten: vier Zeilen (abgemessen: 17,75 sp / 27 sp) */
private const val OVERVIEW_LINES = 4

/** Ist der Text länger als die vier Zeilen? Gleich beim Aufbau gemessen, nicht erst nach dem ersten Bild. */
@Composable
fun rememberLong(text: String?): Boolean {
    if (text.isNullOrBlank()) return false
    val m = androidx.compose.ui.text.rememberTextMeasurer(1)
    val density = LocalDensity.current
    val w = with(density) { (at.romeserver.nativ.platform.screenDp().width - (Rs.layout.pad + 7.dp) * 2).roundToPx() }
    val family = RsFont.family
    return remember(text, w, density) {
        m.measure(
            text, TextStyle(fontFamily = family, fontSize = 17.75.sp, lineHeight = 27.sp), maxLines = OVERVIEW_LINES,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, constraints = androidx.compose.ui.unit.Constraints(maxWidth = w.coerceAtLeast(1)),
        ).hasVisualOverflow
    }
}

/** gemerkte Lage je Titel – beim Aufklappen des Textes bleibt das Bild, wie es war */
class FitState { internal var id: String? = null; internal var top = -1; internal var from = -1; internal companion object { var last = -1 } }

/**
 * Kopf und Angaben am Handy als eins: Das Bild ist gerade so hoch, dass die Beschreibung mit „Mehr anzeigen“ am unteren
 * Bildschirmrand abschließt, statt mitten in der Zeile abzureißen. Je nach Titel stehen Fortschritt und Spruch dazwischen –
 * dann wird das Bild um dieses Stück kürzer (höchstens ein Achtel), nie höher als sonst. Alles im selben Durchgang gemessen,
 * nichts rückt nach.
 */
@Composable
fun FitHero(state: FitState, id: String?, meta: @Composable () -> Unit, frozen: Boolean = false, /** Angaben hier einblenden (sonst macht es die Seite selbst) */ fades: Boolean = true, hero: @Composable (Dp) -> Unit) {
    val screenH = at.romeserver.nativ.platform.screenDp().height
    val normal = detailPosterTop(screenH)
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // mit Wischgeste ist unten nur der dünne Strich, der Text darf fast bis zum Rand; drei Tasten brauchen ihren Platz
    val margin = if (nav <= 32.dp) 14.dp else nav + 6.dp
    // Angaben kamen erst nach dem Öffnen (langsame Leitung): weich hineingleiten statt rucken
    val f = remember { androidx.compose.animation.core.Animatable(if (id == null) 0f else 1f) }
    androidx.compose.runtime.LaunchedEffect(id != null) { if (id != null) f.animateTo(1f, tween(280, easing = at.romeserver.nativ.design.RsMotion.standard)) }
    androidx.compose.ui.layout.SubcomposeLayout(Modifier.fillMaxWidth()) { k ->
        val loose = k.copy(minHeight = 0)
        val body = subcompose("meta") { Box(Modifier.graphicsLayer { alpha = if (fades) f.value else 1f }) { meta() } }.map { it.measure(loose) }
        val def = normal.roundToPx()
        val least = def - (normal + 150.dp).roundToPx() / 8
        if (state.id != id) { state.id = id; state.top = -1 }
        val line = body.firstOrNull()?.get(at.romeserver.nativ.design.TextEnd) ?: androidx.compose.ui.layout.AlignmentLine.Unspecified
        if (line != androidx.compose.ui.layout.AlignmentLine.Unspecified && !(frozen && state.top >= 0)) {
            state.top = ((screenH - margin).roundToPx() - line - POSTER_H.roundToPx()).coerceIn(least, def)
        }
        // Angaben noch unterwegs: dort anfangen, wo der Kopf zuletzt stand – meist ist es fast dieselbe Stelle, nichts wandert
        if (state.from < 0) state.from = if (id == null && FitState.last in least..def) FitState.last else def
        if (state.top >= 0) FitState.last = state.top
        val want = if (state.top >= 0) state.top else if (id == null) state.from else def
        val top = state.from + ((want - state.from) * f.value).toInt()
        val head = subcompose("hero") { hero(top.toDp()) }.map { it.measure(loose) }
        val hh = head.maxOfOrNull { it.height } ?: 0
        layout(k.maxWidth, hh + (body.maxOfOrNull { it.height } ?: 0)) {
            head.forEach { it.place(0, 0) }
            body.forEach { it.place(0, hh) }
        }
    }
}

/** Höhe des Posters am Handy */
private val POSTER_H = 219.dp

/** Oben: Zurück, Romeserver-Zeichen, Profilbild – schweben über dem Bild; weiter unten liegt ein ruhiger Streifen dahinter */
@Composable
fun DetailTopBar(
    list: androidx.compose.foundation.lazy.LazyListState, posterTop: Dp, onBack: () -> Unit, onHome: () -> Unit, avatarUrl: String?, userInitial: String, onAvatar: () -> Unit,
    /** breit: nur Zurück – Zeichen und Profil sitzen in der Leiste links */
    minimal: Boolean = Rs.layout.wide,
) {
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
    // am Rechner kein Schleier beim Scrollen: dort schwebt nur der Zurück-Knopf mit eigenem Grund
    if (!minimal) Box(Modifier.fillMaxWidth().height(top + 86.dp).graphicsLayer { alpha = a }.background(Brush.verticalGradient(listOf(c.bg, c.bg.copy(alpha = 0.92f), c.bg.copy(alpha = 0f)))))
    // wie bisher: knapp unter der Statusleiste
    Row(Modifier.fillMaxWidth().padding(top = top + 16.dp, start = if (minimal) Rs.layout.pad - 4.dp else 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        HeaderCircle(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
        if (minimal) return@Row
        Spacer(Modifier.width(10.dp))
        HeaderCircle(onHome) { Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(at.romeserver.nativ.design.RsLogoMark), "Start", modifier = Modifier.size(22.dp)) }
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
private fun Hero(d: Detail?, hintTitle: String, hintImage: String?, hintBackdrop: String?, screenH: Dp, posterTop: Dp, side: (@Composable () -> Unit)? = null) {
    // Nur ein echter Hintergrund kommt hierher – nie das Poster (das sah aufgeblasen aus und wurde dann ersetzt).
    // Die Karte kennt meist schon dieselbe Adresse; das Bild lädt so ab dem Antippen und bleibt einfach stehen.
    DetailHero(
        backdrop = d?.backdropUrl ?: hintBackdrop, hintBackdrop = hintBackdrop,
        // dieselbe Adresse wie die Karte (420 px) → das Bild bleibt einfach stehen; sonst ist es vorgeladen (prewarm)
        poster = if (d == null) hintImage else d.posterUrl ?: hintImage,
        logo = d?.logoUrl?.takeIf { d.kind != Kind.EPISODE }, title = d?.title ?: hintTitle, label = d?.episodeLabel,
        meta = d?.meta.orEmpty(), posterTop = posterTop, side = side, settled = d != null,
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
    /** breit: Knöpfe, Beschreibung … unter dem Poster */
    side: (@Composable () -> Unit)? = null,
    /** breit: der Kopf füllt das ganze Fenster (Sammlungen nicht – dort sind die Filme die Hauptsache) */
    full: Boolean = true,
    /** Angaben sind da (vorher kennt man die Höhe des Kopfes nicht) */
    settled: Boolean = true,
    /** Angaben hier einblenden (sonst macht es die Seite selbst, mit Platzhaltern) */
    fades: Boolean = true,
) {
    if (Rs.layout.wide) { WideHero(backdrop, hintBackdrop, poster, logo, title, label, meta, posterTop, labelColor, full, side, settled = settled, fades = fades); return }
    val c = Rs.colors
    val bd = backdrop
    // etwas größer als bisher (134 × 201)
    val wide = false
    val posterW = 146.dp
    val posterH = POSTER_H
    val imgH = posterTop + 150.dp
    // Infozeile kam erst nach dem Öffnen: weich einblenden
    val metaIn = remember { androidx.compose.animation.core.Animatable(if (settled) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(settled) { if (settled) metaIn.animateTo(1f, tween(260, easing = at.romeserver.nativ.design.RsMotion.standard)) }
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
            // breit: links abgedunkelt, damit Titel und Angaben auf jedem Bild ruhig lesbar sind
            if (wide) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to c.bg.copy(alpha = 0.78f), 0.35f to c.bg.copy(alpha = 0.35f), 0.6f to Color.Transparent)))
        }
        Row(Modifier.padding(top = posterTop, start = Rs.layout.pad, end = Rs.layout.pad).fillMaxWidth().height(posterH)) {
            Box(
                Modifier.width(posterW).fillMaxHeight()
                    .shadow(14.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(RoundedCornerShape(12.dp)).background(c.surface2),
            ) {
                StayImage(poster)
            }
            Spacer(Modifier.width(if (wide) 32.dp else 22.dp))
            Column(Modifier.weight(1f).fillMaxHeight().then(if (wide) Modifier.widthIn(max = 760.dp) else Modifier)) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    Column {
                        label?.let { RsText(it, Rs.type.body.copy(fontWeight = FontWeight.SemiBold), if (labelColor == Color.Unspecified) c.textDim else labelColor, Modifier.above(4.dp)) }
                        if (logo != null) {
                            AsyncImage(filterQuality = at.romeserver.nativ.design.imageQuality(),
                                model = logo, contentDescription = title, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                                modifier = if (wide) Modifier.widthIn(max = 480.dp).heightIn(max = 140.dp) else Modifier.fillMaxWidth().heightIn(max = 96.dp),
                            )
                        } else {
                            RsText(
                                title,
                                if (wide) TextStyle(fontFamily = RsFont.family, fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp)
                                else TextStyle(fontFamily = RsFont.family, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp),
                                c.text, maxLines = 3,
                            )
                        }
                    }
                }
                if (metaSlot != null) metaSlot()
                else if (meta.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 2.dp).graphicsLayer { alpha = metaIn.value }) {
                        meta.forEach { m -> DetailMetaItem(m) }
                    }
                } else if (!settled) MetaPlace(2.dp)
            }
        }
    }
}

/** kleine Zeile über dem Titel, ohne ihn zu verschieben: Er steht auf Bibliotheks- und Seerr-Seite an derselben Stelle */
private fun Modifier.above(gap: Dp): Modifier = this.layout { m, k ->
    val p = m.measure(k)
    layout(p.width, 0) { p.place(0, -p.height - gap.roundToPx()) }
}

/** Platz der Infozeile, solange sie unterwegs ist – sonst rückte der Titel, sobald sie kommt */
@Composable
private fun MetaPlace(bottom: Dp) = Box(Modifier.padding(bottom = bottom).graphicsLayer { alpha = 0f }) { DetailMetaItem(Meta.Text("2025")) }

/** Poster im Kopf: Kommt nach dem Öffnen ein anderes (Bibliothek statt TMDB), blendet es über das erste – ohne leere Fläche dazwischen */
@Composable
private fun StayImage(url: String?, soft: Boolean = false) {
    val first = remember { url }
    if (first != null && first != url) RsImage(first, Modifier.fillMaxSize(), soft = soft)
    RsImage(url, Modifier.fillMaxSize(), ground = first == null || first == url, soft = soft)
}

/** Höhe des Posters im Kopf am Rechner */
private fun widePosterH(screenH: Dp): Dp = (screenH * 0.36f).coerceIn(250.dp, 420.dp)

/**
 * Kopf der Detailseiten am Rechner: Das Bild füllt das ganze Fenster und läuft nach unten in den Grund aus. Unten links
 * das Poster, daneben Titel und Angaben, darunter in Ruhe Knöpfe und Beschreibung. Alles Weitere (Besetzung, Staffeln …)
 * beginnt erst unter dem Rand ([full]). Die Lage hängt nur vom Fenster ab – nichts rückt nach, wenn die Angaben kommen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WideHero(
    backdrop: String?, hintBackdrop: String?, poster: String?, logo: String?, title: String, label: String?, meta: List<Meta>, posterTop: Dp,
    labelColor: Color, full: Boolean, side: (@Composable () -> Unit)?,
    /** Folgenseite: Standbild 16:9 statt Poster; [onImage]: Klick darauf, [over]: was auf dem Bild liegt */
    ratio: Float = 2f / 3f, imageH: Dp? = null, onImage: (() -> Unit)? = null, over: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
    /** Angaben sind da: erst dann steht fest, wie hoch der Kopf wird */
    settled: Boolean = true,
    fades: Boolean = true,
) {
    val c = Rs.colors
    val screenH = at.romeserver.nativ.platform.screenDp().height
    val posterH = imageH ?: widePosterH(screenH)
    // Angaben kamen erst nach dem Öffnen: weich einblenden
    val ready = if (full) settled else meta.isNotEmpty()
    val f = remember { androidx.compose.animation.core.Animatable(if (ready) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(ready) { if (ready) f.animateTo(1f, tween(260, easing = at.romeserver.nativ.design.RsMotion.standard)) }
    Box(Modifier.fillMaxWidth().heightIn(min = if (full) screenH else 0.dp)) {
        // ohne Hintergrundbild (Folgenseite) bleibt es beim ruhigen Grund
        if (backdrop != null || hintBackdrop != null || imageH == null) Box(Modifier.fillMaxWidth().height(screenH * 0.86f)) {
            Box(Modifier.fillMaxSize().background(c.surface))
            hintBackdrop?.takeIf { it != backdrop }?.let { RsImage(it, Modifier.fillMaxSize(), ground = false) }
            backdrop?.let { RsImage(it, Modifier.fillMaxSize(), ground = false) }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.32f to Color.Transparent, 0.60f to c.bg.copy(alpha = 0.55f), 0.82f to c.bg.copy(alpha = 0.92f), 1f to c.bg)))
            // links abgedunkelt, damit Titel und Text auf jedem Bild ruhig lesbar sind
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to c.bg.copy(alpha = 0.72f), 0.35f to c.bg.copy(alpha = 0.34f), 0.65f to Color.Transparent)))
        }
        Column((if (full) Modifier.standOnFold(posterTop, screenH, settled) else Modifier.padding(top = posterTop, bottom = 44.dp)).padding(horizontal = Rs.layout.pad).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().height(posterH)) {
                Box(
                    Modifier.fillMaxHeight().aspectRatio(ratio).then(if (onImage != null) Modifier.rsPressable(onImage) else Modifier).shadow(18.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(RoundedCornerShape(14.dp)).background(c.surface2),
                ) {
                    StayImage(poster, soft = imageH != null)
                    over?.invoke(this)
                }
                Spacer(Modifier.width(38.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        Column {
                            label?.let { RsText(it, Rs.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), if (labelColor == Color.Unspecified) c.textDim else labelColor, Modifier.above(6.dp)) }
                            if (logo != null) AsyncImage(
                                filterQuality = at.romeserver.nativ.design.imageQuality(), model = logo, contentDescription = title, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                                modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth().height(150.dp),
                            ) else RsText(
                                title, TextStyle(fontFamily = RsFont.family, fontSize = 50.sp, lineHeight = 56.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.9).sp),
                                c.text, Modifier.widthIn(max = 900.dp), maxLines = 2,
                            )
                        }
                    }
                    if (meta.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 4.dp).graphicsLayer { alpha = f.value }) {
                        meta.forEach { m -> DetailMetaItem(m) }
                    } else if (!settled) MetaPlace(4.dp)
                }
            }
            Box(Modifier.graphicsLayer { alpha = if (fades) f.value else 1f }) { Column { side?.invoke() } }
        }
    }
}

/** Infozeile wie bisher: schlichte Schrift, ★ 9.0 und Tomate 100 (ohne Freigabe „NR“) */
@Composable
fun DetailMetaItem(m: Meta) {
    // abgemessen an der bisherigen App: etwas kleiner und minimal gedämpft, goldener runder Stern
    val st = TextStyle(fontFamily = RsFont.family, fontSize = if (Rs.layout.wide) 16.sp else 14.6.sp, lineHeight = 21.sp, color = Color(0xFFE8E9EC))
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
/** Wahl des Zufallsmodus (langes Drücken auf den Zufallsknopf): die aktive Zeile mit Haken */
@Composable
fun ShuffleMenu(open: Boolean, unseen: Boolean, onPick: (Boolean) -> Unit, onDismiss: () -> Unit) {
    at.romeserver.nativ.design.RsMenu(open, onDismiss) {
        ShuffleItems(unseen, onPick)
    }
}

/** die beiden Zeilen „Zufall aus allen“ / „Nur ungesehene“ – im eigenen Menü und im ⋮-Menü */
@Composable
fun androidx.compose.foundation.layout.ColumnScope.ShuffleItems(unseen: Boolean, onPick: (Boolean) -> Unit) {
        listOf(false to "Zufall aus allen Folgen", true to "Zufall aus ungesehenen").forEach { (v, label) ->
            androidx.compose.material.DropdownMenuItem(onClick = { onPick(v) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Shuffle, null, tint = if (v) at.romeserver.nativ.design.ShuffleUnseenTint else Rs.colors.textDim, modifier = Modifier.size(20.dp))
                        at.romeserver.nativ.design.ShuffleDot(v, Modifier.offset(x = 8.dp, y = (-8).dp), 12.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    RsText(label, Rs.type.body, Rs.colors.text, Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                        if (unseen == v) Icon(Icons.Rounded.Check, "gewählt", tint = Rs.colors.accentText, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
}

@Composable
private fun Actions(
    d: Detail, onPlay: () -> Unit, onPlayed: () -> Unit, onLiked: () -> Unit, onTrailer: (String) -> Unit,
    onFromStart: () -> Unit, onShuffle: () -> Unit, modifier: Modifier, season: at.romeserver.nativ.data.SeasonRef? = null,
    shuffleUnseen: Boolean = false, onShuffleMode: (Boolean) -> Unit = {},
    arrRemove: String? = null, onRemoveArr: (() -> Unit)? = null,
    onAdminRefresh: (() -> Unit)? = null, onIdentify: (() -> Unit)? = null, onEditMeta: (() -> Unit)? = null, inset: Dp = Rs.layout.pad,
) {
    var more by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var shuffleMenu by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val off = at.romeserver.nativ.feature.offline.LocalOffline.current
    val series = d.kind == Kind.SERIES
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // leere Sammlung: nichts zum Abspielen
        if (d.members == null || d.members.isNotEmpty()) PlayButton(d.playLabel, if (d.finished) Icons.Rounded.Replay else Icons.Rounded.PlayArrow, Modifier.height(52.dp), onClick = onPlay)
        d.trailerUrl?.let { url -> CircleButton(Icons.Rounded.Theaters, "Trailer", size = 48.dp) { onTrailer(url) } }
        // Zufall: Tippen spielt, gedrückt halten wählt „alle“ oder „nur ungesehene“ (Punkt am Zeichen = nur ungesehene)
        if (d.kind == Kind.SERIES) Box {
            CircleButton(
                Icons.Rounded.Shuffle, if (shuffleUnseen) "Zufällige ungesehene Folge" else "Zufällige Folge", size = 48.dp,
                dot = shuffleUnseen, onLong = { shuffleMenu = true }, onClick = onShuffle,
            )
            ShuffleMenu(shuffleMenu, shuffleUnseen, { shuffleMenu = false; onShuffleMode(it) }) { shuffleMenu = false }
        }
        // grün nur, wenn gesehen – sonst ein normaler Knopf (sonst sieht „ungesehen“ wie „gesehen“ aus)
        CircleButton(Icons.Rounded.Check, if (d.played) "Gesehen" else "Als gesehen markieren", size = 48.dp, active = d.played, tint = if (d.played) at.romeserver.nativ.design.WatchedTint else null, onClick = onPlayed)
        CircleButton(if (d.liked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Merkliste", size = 48.dp, active = d.liked, tint = at.romeserver.nativ.design.WatchlistTint, onClick = onLiked)
        // Film: Herunterladen als Knopf; Serie: die gezeigte Staffel im Menü (sonst wird die Reihe zu voll)
        if (!series && d.kind == Kind.MOVIE) at.romeserver.nativ.feature.offline.DownloadButton(off.mine.firstOrNull { it.id == d.id }) {
            off.ask(at.romeserver.nativ.feature.offline.DownloadAsk(d.id))
        }
        val removable = arrRemove != null && onRemoveArr != null
        val adminItems = onAdminRefresh != null || onIdentify != null || onEditMeta != null
        if ((series && season != null) || removable || adminItems) Box {
            CircleButton(Icons.Rounded.MoreVert, "Mehr", size = 48.dp) { more = true }
            at.romeserver.nativ.design.RsMenu(more, { more = false }) {
                if (series && season != null) {
                    androidx.compose.material.DropdownMenuItem(onClick = {
                        more = false
                        off.ask(at.romeserver.nativ.feature.offline.DownloadAsk(d.id, season.id))
                    }) { RsText("${season.name} herunterladen", Rs.type.body, Rs.colors.text) }
                    // Zufallsmodus auch hier (zusätzlich zum langen Drücken auf den Zufallsknopf)
                    androidx.compose.material.Divider(color = Rs.colors.text.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 4.dp))
                    ShuffleItems(shuffleUnseen) { more = false; onShuffleMode(it) }
                }
                if (adminItems) {
                    if (series && season != null) androidx.compose.material.Divider(color = Rs.colors.text.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 4.dp))
                    onEditMeta?.let { f -> androidx.compose.material.DropdownMenuItem(onClick = { more = false; f() }) { RsText("Metadaten bearbeiten …", Rs.type.body, Rs.colors.text) } }
                    onAdminRefresh?.let { f -> androidx.compose.material.DropdownMenuItem(onClick = { more = false; f() }) { RsText("Metadaten aktualisieren", Rs.type.body, Rs.colors.text) } }
                    onIdentify?.let { f -> androidx.compose.material.DropdownMenuItem(onClick = { more = false; f() }) { RsText("Neu zuordnen …", Rs.type.body, Rs.colors.text) } }
                }
                if (removable) {
                    if ((series && season != null) || adminItems) androidx.compose.material.Divider(color = Rs.colors.text.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 4.dp))
                    androidx.compose.material.DropdownMenuItem(onClick = { more = false; onRemoveArr?.invoke() }) {
                        RsText("Aus $arrRemove entfernen", Rs.type.body, Color(0xFFE5484D))
                    }
                }
            }
        }
    }
    // Leiste = wie viel von diesem Titel gesehen ist (wie auf den Postern): Film/Folge die Stelle, Serie die Folgen.
    // Darunter steht, was sie misst – und bei Serien, womit es weitergeht.
    val (left, right) = progressCaption(d)
    if (d.progress != null || left != null) Column(Modifier.padding(start = inset, end = inset, top = if (Rs.layout.wide) 20.dp else 14.dp).widthIn(max = if (Rs.layout.wide) 1000.dp else Dp.Infinity).fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.12f))) {
            val p = d.progress ?: if ((series || d.members != null) && d.total != null && d.seen != null) d.seen.toFloat() / d.total else 0f
            if (p > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(Rs.colors.accentFill))
        }
        if (left != null || right != null) Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            RsText(left.orEmpty(), Rs.type.cardSub.copy(fontSize = 13.sp), Rs.colors.textDim, Modifier.weight(1f), maxLines = 1)
            if (right != null) RsText(right, Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), Rs.colors.text.copy(alpha = 0.85f), maxLines = 1)
        }
    }
}

/** Text unter der Leiste: links, was sie misst; rechts, womit es weitergeht (Serie) */
private fun progressCaption(d: Detail): Pair<String?, String?> {
    fun rest(m: Int) = "noch " + at.romeserver.nativ.data.dauer(m)
    return if (d.kind == Kind.SERIES) {
        val left = if (d.total != null && d.seen != null && d.seen > 0) "${d.seen} von ${d.total} Folgen gesehen" else null
        val right = d.nextLabel?.takeIf { left != null || d.remainMin != null }?.let { n -> "Weiter mit $n" + (d.remainMin?.let { " · ${rest(it)}" } ?: "") }
        left to right
    } else if (d.members != null) {
        (if (d.total != null && d.seen != null && d.seen > 0) (if (d.seen >= d.total) "Alles gesehen" else "${d.seen} von ${d.total} gesehen") else null) to null
    } else (d.remainMin?.let { rest(it).replaceFirstChar(Char::uppercase) }) to null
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
    if (Rs.layout.wide) {
        // gleiche Maße wie die Zeile, nichts springt
        Row(Modifier.fillMaxWidth().padding(horizontal = Rs.layout.pad, vertical = 9.dp)) {
            Box(Modifier.width(episodeImageWidth()).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(c.surface))
            Column(Modifier.padding(start = 28.dp, top = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.width(300.dp).height(18.dp).clip(RsShapes.small).background(c.surface))
                Box(Modifier.width(160.dp).height(13.dp).clip(RsShapes.small).background(c.surface))
                Box(Modifier.width(560.dp).height(13.dp).clip(RsShapes.small).background(c.surface))
            }
        }
    }
}
