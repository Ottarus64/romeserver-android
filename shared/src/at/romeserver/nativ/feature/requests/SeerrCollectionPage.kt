package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.design.wheel
import at.romeserver.nativ.design.RsFont
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import at.romeserver.nativ.data.Meta
import at.romeserver.nativ.data.RsOk
import at.romeserver.nativ.data.SeerrCollection
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.design.ExpandableText
import at.romeserver.nativ.design.PlayButton
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.feature.detail.DetailHero
import at.romeserver.nativ.feature.detail.DetailTopBar
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/*
 * Sammlung bei Seerr (wie in der bisherigen App): Kopf wie eine Detailseite, „Alle anfragen“ fragt alle fehlenden Teile auf
 * einmal an (einer nach dem anderen), darunter die Filme als Raster.
 */

@Immutable data class CollUi(val d: SeerrCollection? = null, val err: String? = null, val run: Boolean = false, val msg: String? = null)

class SeerrCollectionViewModel(private val graph: AppGraph, private val id: Int) : ViewModel() {
    private val _ui = MutableStateFlow(CollUi(d = graph.rs.peek<SeerrCollection>("/seerr/sammlung/$id")?.first))
    val ui: StateFlow<CollUi> = _ui

    // eben beim Antippen geholt: nicht gleich noch einmal
    init { if ((graph.rs.peek<SeerrCollection>("/seerr/sammlung/$id")?.second ?: Long.MAX_VALUE) > at.romeserver.nativ.data.SeerrWarm.FRESH) load() }

    private fun load() {
        viewModelScope.launch {
            runCatching { graph.rs.get<SeerrCollection>("/seerr/sammlung/$id") }
                .onSuccess { _ui.value = _ui.value.copy(d = it, err = null) }
                .onFailure { e -> if (_ui.value.d == null) _ui.value = _ui.value.copy(err = e.message ?: "Seerr antwortet gerade nicht") }
        }
    }

    fun requestAll() {
        val d = _ui.value.d ?: return
        if (_ui.value.run) return
        val todo = d.teile.filter { it.status.isEmpty() }
        _ui.value = _ui.value.copy(run = true, msg = null)
        viewModelScope.launch {
            var ok = 0; var bad = 0; var last = ""
            for (x in todo) {
                runCatching { graph.rs.send<RsOk>("POST", "/seerr/anfrage", mapOf("art" to "film", "tmdb" to x.tmdb)) }
                    .onSuccess { ok++ }.onFailure { e -> bad++; last = e.message.orEmpty() }
            }
            graph.rs.dirty()
            val m = listOfNotNull(
                if (ok > 0) (if (ok == 1) "1 Film angefragt" else "$ok Filme angefragt") else null,
                if (bad > 0) "$bad nicht möglich" + (if (last.isNotEmpty()) " ($last)" else "") else null,
            ).joinToString(", ") + "."
            _ui.value = _ui.value.copy(run = false, msg = m)
            load()
        }
    }
}

@Composable
fun SeerrCollectionRoute(graph: AppGraph, route: Route.SeerrCollection, open: (Route) -> Unit, back: () -> Unit, home: () -> Unit) {
    val vm: SeerrCollectionViewModel = viewModel(key = route.key, factory = viewModelFactory { initializer { SeerrCollectionViewModel(graph, route.id) } })
    val ui by vm.ui.collectAsStateWithLifecycle()
    val avatar by androidx.compose.runtime.produceState(graph.repo.userImageNow()) {
        value = graph.sessions.session.value?.let { runCatching { graph.repo.userImage(it) }.getOrNull() }
    }
    SeerrCollectionContent(
        route.name, route.poster, route.hinter, ui, onRequestAll = vm::requestAll, onItem = { open(it.ref().route()) }, onBack = back, onHome = home,
        avatarUrl = avatar, userInitial = graph.sessions.session.value?.userName?.take(1)?.uppercase().orEmpty(), onAvatar = { open(Route.Settings) },
    )
}

@Composable
fun SeerrCollectionContent(
    hintName: String, hintPoster: String?, hintBackdrop: String?, ui: CollUi,
    onRequestAll: () -> Unit, onItem: (SeerrItem) -> Unit, onBack: () -> Unit, onHome: () -> Unit = {},
    avatarUrl: String? = null, userInitial: String = "R", onAvatar: () -> Unit = {},
) {
    val c = Rs.colors
    val d = ui.d
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val screenH = at.romeserver.nativ.platform.screenDp().height
    val posterTop = at.romeserver.nativ.feature.detail.detailPosterTop(screenH)
    val list = at.romeserver.nativ.design.pageListState()
    val parts = d?.teile.orEmpty()
    val have = parts.count { it.status == "verfuegbar" }
    val free = parts.filter { it.status.isEmpty() }
    // Teile kommen nach dem Öffnen: weich einblenden
    val shown = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (d != null) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(d != null) { if (d != null) shown.animateTo(1f, androidx.compose.animation.core.tween(260)) }
    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg)) {
        val pad = Rs.layout.pad
        val cols = at.romeserver.nativ.design.setCols(maxWidth - pad * 2)
        androidx.compose.foundation.lazy.LazyColumn(state = list, modifier = Modifier.fillMaxSize().wheel(list), contentPadding = PaddingValues(bottom = bottom + 28.dp)) {
            item(key = "hero") {
                // Knopf und Beschreibung: breit im Kopf, am Handy darunter
                val wide = Rs.layout.wide
                val ip = if (wide) 0.dp else pad
                val body: @Composable () -> Unit = {
                    Column {
                    Row(Modifier.padding(start = ip, end = ip, top = if (wide) 26.dp else 17.dp), verticalAlignment = Alignment.CenterVertically) {
                        when {
                            d == null -> Box(Modifier.width(170.dp).height(52.dp).clip(RoundedCornerShape(26.dp)).background(c.surface))
                            ui.run -> StandPill(Icons.Rounded.Schedule, "Wird angefragt …")
                            free.isNotEmpty() -> PlayButton(
                                if (free.size == parts.size) "Alle anfragen" else if (free.size == 1) "1 fehlenden anfragen" else "${free.size} fehlende anfragen",
                                Icons.Rounded.Add, Modifier.height(52.dp), onClick = onRequestAll,
                            )
                            else -> StandPill(Icons.Rounded.Check, if (have == parts.size) "Alle da" else "Alle angefragt")
                        }
                    }
                    Column(Modifier.padding(horizontal = if (wide) 0.dp else pad + 7.dp)) {
                        ui.msg?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.5.sp), c.textDim, Modifier.padding(top = 12.dp), maxLines = 3) }
                        ui.err?.takeIf { d == null }?.let { RsText(it, Rs.type.body, c.textDim, Modifier.padding(top = 20.dp), maxLines = 3) }
                        d?.text?.takeIf { it.isNotBlank() }?.let {
                            ExpandableText(
                                it, Modifier.padding(top = 30.dp).widthIn(max = if (wide) 1000.dp else androidx.compose.ui.unit.Dp.Infinity), lines = 4,
                                style = TextStyle(fontFamily = RsFont.family, fontSize = 17.75.sp, lineHeight = 27.sp, color = c.text.copy(alpha = 0.95f)),
                                linkStyle = TextStyle(fontFamily = RsFont.family, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.accentText),
                            )
                        }
                    }
                    }
                }
                Column {
                    DetailHero(
                        backdrop = d?.hinter ?: hintBackdrop, hintBackdrop = hintBackdrop, poster = d?.poster ?: hintPoster, logo = null,
                        title = d?.name?.ifBlank { null } ?: hintName, label = "Sammlung",
                        meta = listOfNotNull(if (parts.isNotEmpty()) Meta.Text("${parts.size} Filme") else null, if (have > 0) Meta.Text("$have davon da") else null),
                        posterTop = posterTop, side = body, full = false,
                    )
                    if (!wide) body()
                    if (parts.isNotEmpty()) RsText("Filme", Rs.type.sectionTitle, c.text, Modifier.padding(start = pad, top = if (wide) 0.dp else 30.dp))
                }
            }
            parts.chunked(cols).forEachIndexed { i, row ->
                item(key = "r$i") {
                    Row(Modifier.graphicsLayer { alpha = shown.value }.padding(start = pad, end = pad, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(at.romeserver.nativ.design.gridGap(12.dp))) {
                        row.forEach { x -> BoxWithConstraints(Modifier.weight(1f)) { SeerrCard(x, maxWidth, showKind = false) { onItem(x) } } }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        DetailTopBar(list, posterTop, onBack, onHome, avatarUrl, userInitial, onAvatar)
    }
}

@Composable
private fun StandPill(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val c = Rs.colors
    Row(Modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.07f)).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.textDim, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(8.dp))
        RsText(text, Rs.type.button.copy(fontSize = 16.sp), c.textDim)
    }
}
