package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.design.wheel
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LinkOff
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.data.CardStyle
import at.romeserver.nativ.data.RsRequest
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.design.HeaderCircle
import at.romeserver.nativ.design.HoverRow
import at.romeserver.nativ.design.POSTER_W
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsLayout
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.Segmented
import at.romeserver.nativ.design.SkeletonRow
import at.romeserver.nativ.design.Status
import at.romeserver.nativ.design.pageListState
import at.romeserver.nativ.design.rowListState
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.home.Spotlight
import at.romeserver.nativ.ui.BarSpace

/**
 * Anfragen: das große Bild, darunter sechs ruhige Bereiche – Meine Anfragen, Für dich, eine wechselnde Reihe mit Grund, Gerade
 * angesagt als Liste, was der Sammlung fehlt, und Stöbern (führt auf eigene Seiten). Kein Titel steht zweimal auf der Seite.
 * Derselbe Aufbau am Rechner und am Handy; am Handy liegt der Kopf mit den runden Knöpfen darüber.
 */
@Composable
internal fun RequestsPage(
    st: RequestsState,
    onItem: (SeerrItem) -> Unit, onAdd: (SeerrItem) -> Unit, onRequest: (RsRequest) -> Unit,
    onWay: () -> Unit, onCalendar: () -> Unit, onRetry: () -> Unit,
    onRank: (String) -> Unit, onArrived: (RsRequest) -> Unit, onDismiss: (RsRequest) -> Unit,
    onGap: (SeerrItem) -> Unit, onTaste: () -> Unit, onBrowse: (at.romeserver.nativ.ui.Route) -> Unit,
) {
    val me = st.me
    val dlOk = me.seesDownloads()
    val seerrOn = me?.dienste?.seerr != false && !st.down
    val screenH = at.romeserver.nativ.platform.screenDp().height
    val wide = Rs.layout.wide
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // so hoch wie das Startbild auf der Startseite
    val spotH = if (wide) (screenH * 0.66f).coerceIn(480.dp, 880.dp) else (screenH * 0.61f + 36.dp).coerceAtLeast(470.dp)
    val pw = POSTER_W.dp * Rs.layout.cards
    val pad = Rs.layout.pad
    val rq = st.req

    // Abgeleitetes nur neu rechnen, wenn sich seine Quelle ändert (nicht bei jedem Fortschritt der Downloads)
    val picks = remember(st.picks, st.pick) { st.picks.ifEmpty { listOfNotNull(st.pick) } }
    val scores = LocalScores.current
    val spots = remember(picks, scores) { picks.map { it.spot(scores) } }
    val byId = remember(picks) { picks.associateBy { it.spotId() } }
    val parts = remember(st.fy, st.rankFilme, st.rankSerien, st.gaps, picks, wide) { split(st, picks, if (wide) 5 else 10) }
    val way = remember(rq, st.arrived) { underway(rq, st.arrived) }

    val list = pageListState()
    at.romeserver.nativ.ui.ToTop(at.romeserver.nativ.ui.Tab.ANFRAGEN, list)
    Box(Modifier.fillMaxSize()) {
    LazyColumn(state = list, modifier = Modifier.fillMaxSize().wheel(list), contentPadding = PaddingValues(bottom = if (wide) 40.dp else bottom + BarSpace + 16.dp)) {
        if (seerrOn) item(key = "hero") {
            Box(Modifier.fillMaxWidth().padding(bottom = 26.dp)) {
                AnimatedContent(spots, contentKey = { l -> l.map { it.id } }, transitionSpec = { fadeIn(tween(380)) togetherWith fadeOut(tween(380)) }, label = "empfehlungen") { l ->
                    val warm = LocalSeerrWarm.current
                    if (l.isEmpty()) Box(Modifier.fillMaxWidth().height(spotH).background(Brush.verticalGradient(listOf(Rs.colors.surface, Rs.colors.bg))))
                    else Spotlight(
                        l, spotH, onOpen = { byId[it.id]?.let { x -> onItem(x.big()) } }, onPlay = { byId[it.id]?.let { x -> onAdd(x.big()) } },
                        action = Icons.Rounded.Add, actionLabel = "Anfragen", warm = false,
                        onSettle = { s -> byId[s.id]?.let { warm(it.art, it.tmdb, at.romeserver.nativ.design.heroUrl(it.hinter), it.poster) } },
                        label = { s -> st.whys[s.id] ?: st.pickWhy?.takeIf { s.id == st.pick?.spotId() } },
                    )
                }
                if (wide) Row(Modifier.align(Alignment.TopEnd).padding(top = 22.dp, end = pad + 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassPill(Icons.Rounded.CalendarMonth, "Kalender", onClick = onCalendar)
                    GlassPill(Icons.Rounded.Download, WAY, st.activeDownloads, onClick = onWay)
                }
            }
        } else if (!wide) item(key = "top") { Spacer(Modifier.height(top + 84.dp)) }
        else item(key = "top") {
            Row(Modifier.fillMaxWidth().padding(start = pad, end = pad, top = 22.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                RsText("Anfragen", Rs.type.pageTitle, Rs.colors.text, Modifier.weight(1f))
                GlassPill(Icons.Rounded.CalendarMonth, "Kalender", onClick = onCalendar)
                if (dlOk) GlassPill(Icons.Rounded.Download, WAY, st.activeDownloads, Modifier.padding(start = 10.dp), onWay)
            }
        }
        if (st.down) item(key = "down") {
            EmptyNote(
                title = "Anfragen sind gerade nicht erreichbar", text = "Der Romeserver-Vermittler antwortet nicht. Läuft er auf dem Server (Port 8099)?",
                action = "Erneut versuchen", onAction = onRetry,
            )
        } else if (me != null && !me.dienste.seerr) item(key = "noseerr") {
            EmptyNote(icon = Icons.Rounded.LinkOff, title = "Seerr ist nicht eingerichtet", text = "Auf diesem Server gibt es keine Anfragen." + if (dlOk) " Downloads findest du oben unter „$WAY“." else "")
        }
        if (!seerrOn) return@LazyColumn
        if (rq != null && !rq.verknuepft) item(key = "note") {
            Box(Modifier.padding(horizontal = pad).padding(bottom = 30.dp).widthIn(max = 720.dp).clip(RoundedCornerShape(16.dp)).background(Rs.colors.surface).padding(18.dp)) {
                RsText("Dein Konto ist noch nicht mit Seerr verbunden. Melde dich einmal bei Seerr mit deinem Jellyfin-Konto an.", Rs.type.body.copy(fontSize = 15.sp, lineHeight = 21.sp), Rs.colors.textDim, maxLines = 4)
            }
        }
        // die eigenen Anfragen: Angekommenes zuerst, dann was noch unterwegs ist
        if (rq == null) item(key = "req") { Underway(null, st, onWay, {}, {}) }
        else if (way.isNotEmpty()) item(key = "req") {
            val new = remember(st.arrived) { st.arrived.map { it.id }.toSet() }
            Underway(way, st, onWay, { r -> if (r.id in new) onArrived(r) else onRequest(r) }, onDismiss)
        }
        if (parts.fy.isNotEmpty()) item(key = "fy") {
            WideShelf("Für dich", parts.fy, key = { it.spotId() }, arrowY = pw * 0.75f, caption = "Aus allem, was du gern schaust", onAll = onTaste, allLabel = if (wide) "Geschmack anpassen" else "Anpassen") { _, x -> SeerrCard(x, pw, note = x.line()) { onItem(x) } }
        } else if (st.fy == null && !st.fyDone) item(key = "fy") { SkeletonRow(CardStyle.POSTER) }
        // noch nichts geschaut: ein paar Lieblingstitel genügen als Anfang
        else if (st.fy == null) item(key = "fy") { Box(if (wide) Modifier.widthIn(max = 640.dp) else Modifier) { TastePrompt(emptyList(), onTaste, Modifier.padding(bottom = 34.dp)) } }
        val shelf = st.fy?.reihe
        if (shelf != null && parts.shelf.size >= 3) item(key = "reihe") {
            val w = if (wide) tileW(4, 300.dp) else at.romeserver.nativ.platform.screenDp().width * 0.7f
            WideShelf(shelf.title, parts.shelf, key = { it.spotId() }, arrowY = w * 9 / 32, caption = shelf.caption) { _, x -> SceneCard(x, w) { onItem(x) } }
        }
        if (parts.films.isNotEmpty() || parts.series.isNotEmpty()) item(key = "rank") { Ranks(parts.films, parts.series, st.rank, onRank, onItem) }
        else if (st.rankFilme == null) item(key = "rank") { SkeletonRow(CardStyle.POSTER) }
        if (parts.gaps.isNotEmpty()) item(key = "fehlt") {
            WideShelf("Fehlt in deiner Sammlung", parts.gaps, key = { it.item.spotId() }, arrowY = pw * 0.75f, caption = if (wide) "Neue Staffeln und fehlende Teile" else null) { _, g -> SeerrCard(g.item.copy(status = ""), pw, note = g.note) { onGap(g.item) } }
        }
        item(key = "stoebern") {
            BrowseTiles(remember(st.best, st.genres, st.sender) { BrowseArt(st.best, st.genres, st.sender) }, onBrowse)
        }
    }
    if (!wide) PhoneHead(list, top, seerrOn, st.activeDownloads, onCalendar, if (dlOk || seerrOn) onWay else null)
    }
}

/** was der Sammlung fehlt: neue Staffel oder Teil einer Filmreihe, mit dem Satz darunter */
internal class Gap(val item: SeerrItem, val note: String)
internal class PageParts(val fy: List<SeerrItem>, val shelf: List<SeerrItem>, val films: List<SeerrItem>, val series: List<SeerrItem>, val gaps: List<Gap>)

/** verteilt die Titel auf die Bereiche: jeder steht nur einmal da – wer zuerst dran ist, behält ihn */
internal fun split(st: RequestsState, picks: List<SeerrItem>, ranks: Int = 5): PageParts {
    val seen = picks.map { it.spotId() }.toHashSet()
    fun open(x: SeerrItem) = x.jf == null && x.status != "verfuegbar" && x.status != "teilweise"
    // die Rangliste ist die Reihenfolge der Woche und geht deshalb vor; „Für dich“ hat genug andere Titel
    val films = st.rankFilme.orEmpty().filter { open(it) && it.spotId() !in seen }.take(ranks)
    val series = st.rankSerien.orEmpty().filter { open(it) && it.spotId() !in seen }.take(ranks)
    (films + series).forEach { seen += it.spotId() }
    val fy = st.fy?.items.orEmpty().filter { seen.add(it.spotId()) }.take(20)
    val shelf = st.fy?.reihe?.items.orEmpty().filter { seen.add(it.spotId()) }
    val seasons = st.gaps?.seasons.orEmpty().map { Gap(it.item, "Neu · " + LibraryGaps.label(it)) }
    // je Filmreihe höchstens zwei Teile, sonst füllt eine lange Reihe alles
    val parts = st.gaps?.reihen.orEmpty().flatMap { r -> r.missing.take(2).map { Gap(it, "Fehlt: ${LibraryGaps.shortName(r.name)}") } }
    val gaps = (0 until maxOf(seasons.size, parts.size)).flatMap { listOfNotNull(seasons.getOrNull(it), parts.getOrNull(it)) }.filter { it.item.poster != null && seen.add(it.item.spotId()) }.take(20)
    return PageParts(fy, shelf, films, series, gaps)
}

/** gerade angekommen, wartet auf eine Entscheidung, lädt, gesucht, kommt noch – in dieser Reihenfolge */
internal fun underway(rq: at.romeserver.nativ.data.RsRequests?, arrived: List<RsRequest>): List<RsRequest> {
    val new = arrived.map { it.id }.toSet()
    fun rank(r: RsRequest) = when (r.status) { "fehler" -> 0; "wartet" -> if (rq?.entscheiden == true) 1 else 4; "laedt" -> 2; "genehmigt" -> 3; "demnaechst" -> 5; else -> 6 }
    return arrived + rq?.eintraege.orEmpty().filter { it.id !in new && it.status !in setOf("verfuegbar", "teilweise", "abgelehnt", "geloescht") }.sortedWith(compareBy({ rank(it) }, { if (it.status == "demnaechst") it.erscheint ?: Long.MAX_VALUE else 0L }))
}

/** „2016 · ★ 7.9“ – das Genre nur, solange es keine Wertung gibt (für beides ist unter einem Poster kein Platz) */
@Composable
internal fun SeerrItem.line(): String = listOfNotNull(jahr, stars() ?: genres.firstNotNullOfOrNull { at.romeserver.nativ.data.TMDB_GENRES[it] }).joinToString(" · ")

/** [n] Kacheln über die ganze Breite, aber nie schmaler als [least] */
@Composable
private fun tileW(n: Int, least: Dp): Dp {
    val inner = Rs.layout.inner
    val cols = minOf(n, ((inner + RsLayout.GAP) / (least + RsLayout.GAP)).toInt()).coerceAtLeast(1).let { if (inner > 2000.dp) it + 1 else it }
    return at.romeserver.nativ.design.colDp(inner, RsLayout.GAP, cols)
}

/** „Meine Anfragen“: kleine Zeilen – am Rechner nebeneinander, am Handy zwei untereinander; null = lädt noch */
@Composable
private fun Underway(l: List<RsRequest>?, st: RequestsState, onAll: () -> Unit, onOpen: (RsRequest) -> Unit, onDismiss: (RsRequest) -> Unit) {
    val wide = Rs.layout.wide
    val inner = if (wide) Rs.layout.inner else at.romeserver.nativ.platform.screenDp().width - Rs.layout.pad * 2
    val gap = 40.dp
    val cols = if (wide) ((inner + gap) / (330.dp + gap)).toInt().coerceIn(2, 4) else 1
    val w = at.romeserver.nativ.design.colDp(inner, gap, cols)
    Column(Modifier.fillMaxWidth().padding(bottom = 38.dp)) {
        ChapterHeader(WAY, onAll = onAll)
        val n = if (wide) cols else 2
        if (wide) Row(Modifier.padding(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(gap)) {
            if (l == null) repeat(n) { UnderwayGhost(w) } else l.take(n).forEach { r -> UnderwayRow(r, w, st, { onDismiss(r) }) { onOpen(r) } }
        } else Column(Modifier.padding(horizontal = Rs.layout.pad), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (l == null) repeat(n) { UnderwayGhost(w) } else l.take(n).forEach { r -> UnderwayRow(r, w, st, { onDismiss(r) }) { onOpen(r) } }
        }
    }
}

private val MINI_W = 46.dp
private val MINI_H = 69.dp

@Composable
private fun UnderwayGhost(w: Dp) = Row(Modifier.width(w).height(MINI_H), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(MINI_W, MINI_H).clip(RoundedCornerShape(7.dp)).background(Rs.colors.surface))
    Column(Modifier.padding(start = 14.dp)) {
        Box(Modifier.size(150.dp, 14.dp).clip(RoundedCornerShape(5.dp)).background(Rs.colors.surface))
        Box(Modifier.padding(top = 9.dp).size(104.dp, 12.dp).clip(RoundedCornerShape(5.dp)).background(Rs.colors.surface))
    }
}

/** eine Anfrage: kleines Poster, Titel, was gerade passiert; beim Laden eine dünne Leiste mit dem echten Fortschritt */
@Composable
private fun UnderwayRow(r: RsRequest, w: Dp, st: RequestsState, onDismiss: () -> Unit, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    val mine = st.dl.filter { r.tmdb != null && it.tmdb == r.tmdb }
    val pct = mine.takeIf { it.isNotEmpty() }?.map { it.prozent }?.average()
    val new = st.arrived.any { it.id == r.id }
    val text = when {
        new -> if (r.status == "teilweise") "Teilweise da, jetzt ansehen" else "Ist da, jetzt ansehen"
        r.status == "wartet" && st.req?.entscheiden == true -> "Wartet auf deine Entscheidung"
        else -> journeyText(r, pct, mine.mapNotNull { it.eta }.maxOrNull())
    }
    Row(Modifier.width(w).height(MINI_H).rsPressable({ r.tmdb?.let { warm(r.art, it, r.hinter, r.poster) } }, onClick), verticalAlignment = Alignment.CenterVertically) {
        RsImage(r.poster ?: r.hinter, Modifier.size(MINI_W, MINI_H).clip(RoundedCornerShape(7.dp)).background(c.surface))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            val name = listOfNotNull(r.titel, r.staffeln?.takeIf { it.isNotEmpty() }?.let { seasonsText(it) }).joinToString(", ")
            RsText(name, Rs.type.cardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold), c.text, maxLines = 1)
            RsText(
                listOfNotNull(text, r.von.name.takeIf { st.req?.alle == true && !r.eigen && it.isNotBlank() }).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp),
                when { new -> Status.good; r.status == "fehler" -> Status.bad; r.status == "wartet" && st.req?.entscheiden == true -> Status.warn; else -> c.textDim }, Modifier.padding(top = 1.dp), maxLines = 1,
            )
            if (r.status == "laedt") {
                val fill by animateFloatAsState(((pct ?: r.prozent?.toDouble() ?: 0.0) / 100).toFloat().coerceIn(0f, 1f), tween(600), label = "fortschritt")
                Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(fill).clip(CircleShape).background(c.accentFill)) }
            }
        }
        if (new) Box(Modifier.padding(start = 6.dp).size(36.dp).clip(CircleShape).rsPressable(onDismiss), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "Ausblenden", tint = c.textDim, modifier = Modifier.size(18.dp))
        }
    }
}

/** Querbild mit dem Titel darauf */
@Composable
private fun SceneCard(x: SeerrItem, w: Dp, onClick: () -> Unit) {
    val warm = LocalSeerrWarm.current
    val menu = LocalSeerrMenu.current
    Box(Modifier.width(w).aspectRatio(16f / 9f).rsPressable({ warm(x.art, x.tmdb, x.hinter, x.poster) }, menu?.let { { it(x) } }, onClick).clip(RsShapes.card).background(Rs.colors.surface)) {
        RsImage(x.hinter ?: x.poster, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.42f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.82f))))
        if (x.status.isNotEmpty()) StatusMark(x.status, Modifier.align(Alignment.TopStart).padding(9.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 13.dp)) {
            RsText(x.titel, Rs.type.cardTitle.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold), Color.White, maxLines = 1)
            RsText(x.line(), Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), Color.White.copy(alpha = 0.76f), maxLines = 1)
        }
    }
}

/** „Gerade angesagt“: am Rechner Filme und Serien nebeneinander, am Handy große Poster mit ihrem Platz, zum Wischen */
@Composable
private fun Ranks(films: List<SeerrItem>, series: List<SeerrItem>, kind: String, onKind: (String) -> Unit, onItem: (SeerrItem) -> Unit) {
    val pad = Rs.layout.pad
    Column(Modifier.fillMaxWidth().padding(bottom = 38.dp)) {
        if (Rs.layout.wide) {
            ChapterHeader("Gerade angesagt")
            Row(Modifier.padding(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                listOf("Filme" to films, "Serien" to series).filter { it.second.isNotEmpty() }.forEach { (n, l) ->
                    Column(Modifier.weight(1f)) {
                        RsText(n, Rs.type.cardSub.copy(fontSize = 15.sp, lineHeight = 20.sp), Rs.colors.textDim, Modifier.padding(bottom = 4.dp))
                        l.forEachIndexed { i, x -> RankRow(i + 1, x, i < l.lastIndex) { onItem(x) } }
                    }
                }
            }
        } else {
            val both = films.isNotEmpty() && series.isNotEmpty()
            ChapterHeader("Gerade angesagt") { if (both) Segmented(listOf("film" to "Filme", "serie" to "Serien"), kind, onKind) }
            AnimatedContent(if (!both) (if (films.isEmpty()) "serie" else "film") else kind, transitionSpec = { fadeIn(tween(220, 60)) togetherWith fadeOut(tween(140)) }, label = "art") { k ->
                val l = if (k == "serie") series else films
                val row = rowListState()
                LazyRow(state = row, contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(l, key = { _, x -> x.spotId() }) { i, x -> RankCard(i + 1, x) { onItem(x) } }
                }
            }
        }
    }
}

/** ein Platz der Rangliste am Handy: großes Poster, darunter die Zahl und daneben Titel, Jahr, Wertung. Anfragen geht auf der Seite oder mit langem Drücken */
@Composable
private fun RankCard(n: Int, x: SeerrItem, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    val menu = LocalSeerrMenu.current
    Column(Modifier.width(176.dp).rsPressable({ warm(x.art, x.tmdb, x.hinter, x.poster) }, menu?.let { { it(x) } }, onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) {
            RsImage(x.poster, Modifier.fillMaxSize())
            if (x.status.isNotEmpty()) StatusMark(x.status, Modifier.align(Alignment.TopStart).padding(8.dp))
        }
        Row(Modifier.padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            RsText("$n", Rs.type.pageTitle.copy(fontSize = 34.sp, lineHeight = 40.sp), c.text, maxLines = 1)
            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                RsText(x.titel, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold), c.text.copy(alpha = 0.92f), maxLines = 1)
                RsText(listOfNotNull(x.jahr, x.stars()).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, maxLines = 1)
            }
        }
    }
}

@Composable
private fun RankRow(n: Int, x: SeerrItem, line: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    val menu = LocalSeerrMenu.current
    Row(Modifier.fillMaxWidth().rsPressable({ warm(x.art, x.tmdb, x.hinter, x.poster) }, menu?.let { { it(x) } }, onClick).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        RsText("$n", Rs.type.cardTitle.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold), c.textDim, Modifier.width(30.dp), align = androidx.compose.ui.text.style.TextAlign.Center)
        RsImage(x.poster, Modifier.padding(start = 6.dp).size(MINI_W, MINI_H).clip(RoundedCornerShape(7.dp)).background(c.surface))
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 12.dp)) {
            RsText(x.titel, Rs.type.cardTitle.copy(fontSize = 16.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold), c.text, maxLines = 1)
            RsText(listOfNotNull(x.jahr, x.genres.mapNotNull { at.romeserver.nativ.data.TMDB_GENRES[it] }.take(2).joinToString(", ").ifEmpty { null }).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, maxLines = 1)
        }
        if (x.status.isNotEmpty()) StatusPill(x.status)
        else x.stars()?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 15.sp, lineHeight = 20.sp), c.textDim) }
    }
    if (line) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
}

/** Kopf am Handy, wie auf der Startseite: Zeichen links, Kalender und Meine Anfragen rechts; beim Scrollen kommt ein Verlauf dahinter */
@Composable
private fun PhoneHead(list: androidx.compose.foundation.lazy.LazyListState, top: Dp, hero: Boolean, active: Int, onCalendar: () -> Unit, onWay: (() -> Unit)?) {
    val c = Rs.colors
    // erst, wenn das Bild fast weg ist: darüber stehen die Kreise auf dem Bild gut genug
    val edge = with(LocalDensity.current) { (if (hero) 260.dp else 12.dp).toPx() }
    val past by remember(edge) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > edge } }
    val a by animateFloatAsState(if (past) 1f else 0f, tween(200), label = "kopf")
    val k = androidx.compose.ui.graphics.lerp(c.bg, Color.Black, 0.35f)
    Box(
        Modifier.fillMaxWidth().height(top + 112.dp).graphicsLayer { alpha = a }
            .background(Brush.verticalGradient(0f to k, 0.5f to k.copy(alpha = 0.97f), 0.66f to k.copy(alpha = 0.74f), 0.84f to k.copy(alpha = 0.26f), 1f to k.copy(alpha = 0f))),
    )
    Row(Modifier.fillMaxWidth().padding(top = top + 16.dp, start = 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        HeaderCircle(onClick = {}) {
            androidx.compose.foundation.Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(at.romeserver.nativ.design.RsLogoMark), "Romeserver", modifier = Modifier.size(22.dp))
        }
        if (!hero) RsText("Anfragen", Rs.type.groupTitle, c.text, Modifier.padding(start = 12.dp).graphicsLayer { alpha = 1f - a })
        Spacer(Modifier.weight(1f))
        HeaderCircle(onClick = onCalendar) { Icon(Icons.Rounded.CalendarMonth, "Kalender", tint = Color.White, modifier = Modifier.size(21.dp)) }
        if (onWay != null) Box(Modifier.padding(start = 10.dp)) {
            HeaderCircle(onClick = onWay) { Icon(Icons.Rounded.Download, WAY, tint = Color.White, modifier = Modifier.size(22.dp)) }
            if (active > 0) Box(Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(c.accentFill), contentAlignment = Alignment.Center) {
                RsText(active.coerceAtMost(9).toString(), Rs.type.cardSub.copy(fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold), c.onAccent)
            }
        }
    }
}

/** mit dem großen Bild: die Seite dahinter beginnt so mit genau dem Bild, das im Startbild zu sehen war */
private fun SeerrItem.big() = copy(hinter = at.romeserver.nativ.design.heroUrl(hinter))

/** Kennung wie im Startbild („film:123“) */
internal fun SeerrItem.spotId() = "$art:$tmdb"

/**
 * Bestenliste: echte Klassiker statt Neues mit wenigen Stimmen, nur was noch fehlt; kein Anime/Fernes. Gereiht nach IMDb – so,
 * wie IMDb selbst seine Bestenliste rechnet (wenige Stimmen ziehen zur Mitte). Kennt der Vermittler für zu wenige Titel eine
 * IMDb-Wertung (Serien ohne den Zusatz), gilt die von TMDB; reicht es nicht für zehn, etwas lockerer.
 */
internal fun bestOf(l: List<SeerrItem>?, most: Int = 20, scores: Map<String, at.romeserver.nativ.data.Score> = emptyMap()): List<SeerrItem> {
    if (l.isNullOrEmpty()) return emptyList()
    val base = l.distinctBy { it.tmdb }.filter { it.status.isEmpty() && it.jf == null && it.poster != null && !ForYou.farAway(it) && !ForYou.isAnime(it) && it.genres.none { g -> g in ForYou.JUNK } }
    fun pick(votes: Int, adj: Double) = base.filter { it.stimmen >= votes && ForYou.adj(it) >= adj }.sortedByDescending { ForYou.adj(it) }
    val serie = l.first().art == "serie"
    val imdb = base.mapNotNull { x -> scores[x.art + x.tmdb]?.let { s -> s.w?.let { w -> Triple(x, w, s.n) } } }
    if (imdb.size >= 10 && imdb.size * 2 >= base.size) {
        val m = if (serie) 15_000.0 else 25_000.0
        // Stimmen fehlen, wenn die Wertung von Seerr kommt – dort gelten die von TMDB als Maß für die Bekanntheit
        fun rated(t: Triple<SeerrItem, Double, Int>) = (if (t.third > 0) t.third.toDouble() else t.first.stimmen * 40.0).let { v -> (v * t.second + m * 7.0) / (v + m) }
        return imdb.map { it.first to rated(it) }.filter { it.second >= 7.6 }.sortedByDescending { it.second }.map { it.first }.take(most)
    }
    return (pick(if (serie) 1500 else 4000, 7.4).takeIf { it.size >= 10 } ?: pick(if (serie) 600 else 1500, 7.0)).take(most)
}

/** Knopf auf dem Bild: dunkel durchscheinend, feiner Rand */
@Composable
private fun GlassPill(icon: ImageVector, label: String, count: Int = 0, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f)).border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape).rsPressable(onClick).padding(start = 14.dp, end = if (count > 0) 9.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        RsText(label, Rs.type.button.copy(fontSize = 15.sp), Color.White)
        if (count > 0) Box(Modifier.padding(start = 9.dp).height(24.dp).widthIn(min = 24.dp).clip(CircleShape).background(Rs.colors.accentFill).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
            RsText(if (count > 99) "99+" else "$count", Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold), Rs.colors.onAccent)
        }
    }
}

/** Reihe mit Überschrift; [arrowY]: Mitte der Bilder für die Mauspfeile */
@Composable
private fun <T> WideShelf(title: String, list: List<T>, key: (T) -> Any, arrowY: Dp? = null, caption: String? = null, onAll: (() -> Unit)? = null, allLabel: String = "Alle", item: @Composable (Int, T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 38.dp)) {
        ChapterHeader(title, caption = caption, onAll = onAll, allLabel = allLabel)
        WideCards(list, key, arrowY, item = item)
    }
}

@Composable
private fun <T> WideCards(list: List<T>, key: (T) -> Any, arrowY: Dp? = null, gap: Dp = RsLayout.GAP, item: @Composable (Int, T) -> Unit) {
    val row = rowListState()
    HoverRow(row, arrowY = arrowY) {
        LazyRow(state = row, contentPadding = PaddingValues(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(gap)) {
            itemsIndexed(list, key = { _, x -> key(x) }) { i, x -> Box(Modifier.animateItem()) { item(i, x) } }
        }
    }
}

