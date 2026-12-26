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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.data.CardStyle
import at.romeserver.nativ.data.RsRequest
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.genreColors
import at.romeserver.nativ.design.HeaderCircle
import at.romeserver.nativ.design.HoverRow
import at.romeserver.nativ.design.POSTER_W
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsFont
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
import at.romeserver.nativ.design.tileDp
import at.romeserver.nativ.feature.home.Spotlight
import at.romeserver.nativ.feature.home.WidePill
import at.romeserver.nativ.ui.BarSpace

/**
 * Anfragen, dieselbe Sprache wie die Startseite: randloses Startbild mit Empfehlungen und ihrem Grund, die eigenen
 * Anfragen als Zettel mit ihrem Weg, Poster-Reihen, eine große Tafel „Weil du …“, die Rangliste mit Zahlen und unten
 * Stöbern als Kachelfeld mit Umschalter (statt vier Reihen untereinander). Derselbe Aufbau am Rechner und am Handy;
 * am Handy liegt der Kopf mit den runden Knöpfen darüber (mit Verlauf beim Scrollen), am Rechner stehen sie im Bild.
 */
@Composable
internal fun RequestsPage(
    st: RequestsState,
    onItem: (SeerrItem) -> Unit, onAdd: (SeerrItem) -> Unit, onRequest: (RsRequest) -> Unit, onList: (String, String) -> Unit,
    onAllRequests: () -> Unit, onDownloads: () -> Unit, onCalendar: () -> Unit, onRetry: () -> Unit,
    onRank: (String) -> Unit, onTopArt: (String) -> Unit, onArrived: (RsRequest) -> Unit, onDismiss: (RsRequest) -> Unit,
    onGap: (SeerrItem) -> Unit, onReihe: (LibraryGaps.Reihe) -> Unit, onTaste: () -> Unit,
) {
    val me = st.me
    val dlOk = me != null && me.rechte.downloads != "aus" && (me.dienste.sab || me.dienste.sonarr || me.dienste.radarr)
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
    val spots = remember(picks) { picks.map { it.spot() } }
    val byId = remember(picks) { picks.associateBy { it.spotId() } }
    val fyItems = remember(st.fy, picks) { val top = picks.map { it.spotId() }.toSet(); st.fy?.items.orEmpty().filter { it.spotId() !in top }.distinctBy { it.spotId() } }
    val because = remember(st.fy, fyItems, picks) {
        val seen = HashSet<String>().apply { picks.forEach { add(it.spotId()) }; fyItems.take(10).forEach { add(it.spotId()) } }
        st.fy?.weil.orEmpty().mapNotNull { w -> w.items.filter { seen.add(it.spotId()) }.takeIf { it.size >= 4 }?.let { w.titel to it } }
    }
    val bestF = remember(st.topFilme) { bestOf(st.topFilme) }
    val bestS = remember(st.topSerien) { bestOf(st.topSerien) }
    val genre = remember(st.fy) { st.fy?.gen?.let { g -> g.copy(items = g.items.filter { it.stimmen >= 500 }.distinctBy { it.spotId() }) }?.takeIf { it.items.size >= 4 } }

    val tools: @Composable (Modifier) -> Unit = { m ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassPill(Icons.Rounded.CalendarMonth, "Kalender", onClick = onCalendar)
            if (dlOk) GlassPill(Icons.Rounded.Download, "Downloads", st.activeDownloads, onDownloads)
        }
    }

    val list = pageListState()
    Box(Modifier.fillMaxSize()) {
    LazyColumn(state = list, modifier = Modifier.fillMaxSize().wheel(list), contentPadding = PaddingValues(bottom = if (wide) 40.dp else bottom + BarSpace + 16.dp)) {
        if (seerrOn) item(key = "hero") {
            Box(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                AnimatedContent(spots, contentKey = { l -> l.map { it.id } }, transitionSpec = { fadeIn(tween(380)) togetherWith fadeOut(tween(380)) }, label = "empfehlungen") { l ->
                    val warm = LocalSeerrWarm.current
                    if (l.isEmpty()) Box(Modifier.fillMaxWidth().height(spotH).background(Brush.verticalGradient(listOf(Rs.colors.surface, Rs.colors.bg))))
                    else Spotlight(
                        l, spotH, onOpen = { byId[it.id]?.let { x -> onItem(x.big()) } }, onPlay = { byId[it.id]?.let { x -> onAdd(x.big()) } },
                        action = Icons.Rounded.Add, actionLabel = "Anfragen", warm = false,
                        onSettle = { s -> byId[s.id]?.let { warm(it.art, it.tmdb, at.romeserver.nativ.design.heroUrl(it.hinter), it.poster) } },
                        label = { s -> st.whys[s.id] ?: st.pickWhy?.takeIf { s.id == st.pick?.spotId() } ?: "Empfehlung für dich" },
                    )
                }
                if (wide) tools(Modifier.align(Alignment.TopEnd).padding(top = 22.dp, end = pad + 4.dp))
            }
        } else if (!wide) item(key = "top") { Spacer(Modifier.height(top + 84.dp)) }
        else item(key = "top") {
            Row(Modifier.fillMaxWidth().padding(start = pad, end = pad, top = 22.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                RsText("Anfragen", Rs.type.pageTitle, Rs.colors.text, Modifier.weight(1f))
                tools(Modifier)
            }
        }
        if (st.down) item(key = "down") {
            EmptyNote(
                title = "Anfragen sind gerade nicht erreichbar", text = "Der Romeserver-Vermittler antwortet nicht. Läuft er auf dem Server (Port 8099)?",
                action = "Erneut versuchen", onAction = onRetry,
            )
        } else if (me != null && !me.dienste.seerr) item(key = "noseerr") {
            EmptyNote(icon = Icons.Rounded.LinkOff, title = "Seerr ist nicht eingerichtet", text = "Auf diesem Server gibt es keine Anfragen." + if (dlOk) " Downloads findest du oben." else "")
        }
        if (rq != null && !rq.verknuepft) item(key = "note") {
            Box(Modifier.padding(horizontal = pad).padding(bottom = 30.dp).widthIn(max = 720.dp).clip(RoundedCornerShape(16.dp)).background(Rs.colors.surface).padding(18.dp)) {
                RsText("Dein Konto ist noch nicht mit Seerr verbunden. Melde dich einmal bei Seerr mit deinem Jellyfin-Konto an.", Rs.type.body.copy(fontSize = 15.sp, lineHeight = 21.sp), Rs.colors.textDim, maxLines = 4)
            }
        }
        // die eigenen Anfragen: Angekommenes zuerst, dann was noch unterwegs ist
        if (rq != null && (rq.eintraege.isNotEmpty() || st.arrived.isNotEmpty())) item(key = "req") {
            val here = st.arrived.map { it.id }.toSet()
            val list = remember(rq, st.arrived) { st.arrived + rq.eintraege.filter { it.id !in here } }
            val w = ticketDp()
            WideShelf(
                if (rq.alle) "Letzte Anfragen" else "Deine Anfragen", list, key = { it.id }, arrowY = ticketH() / 2,
                caption = rq.zahl?.wartet?.takeIf { it > 0 && rq.entscheiden }?.let { if (it == 1) "1 wartet auf dich" else "$it warten auf dich" }, onAll = onAllRequests,
            ) { _, r ->
                val mine = st.dl.filter { r.tmdb != null && it.tmdb == r.tmdb }
                val new = r.id in here
                TicketCard(
                    r, w, showWho = rq.alle, pct = mine.takeIf { it.isNotEmpty() }?.map { it.prozent }?.average(), eta = mine.mapNotNull { it.eta }.maxOrNull(),
                    onDismiss = if (new) ({ onDismiss(r) }) else null,
                ) { if (new) onArrived(r) else onRequest(r) }
            }
        } else if (seerrOn && rq == null) item(key = "sk0") { SkeletonRow(CardStyle.WIDE) }
        if (seerrOn && st.picked == 0 && rq?.verknuepft != false) item(key = "taste") {
            Box(if (wide) Modifier.widthIn(max = 640.dp) else Modifier) { TastePrompt(fyItems.mapNotNull { it.poster }.take(3), onTaste, Modifier.padding(bottom = 34.dp)) }
        }
        if (fyItems.isNotEmpty()) item(key = "fy") {
            WideShelf("Für dich", fyItems, key = { it.spotId() }, arrowY = pw * 0.75f, onAll = if (st.picked > 0) onTaste else null, allLabel = "Anpassen") { _, x -> SeerrCard(x, pw) { onItem(x) } }
        } else if (seerrOn && st.fy == null) item(key = "sk1") { SkeletonRow(CardStyle.POSTER) }
        // große Tafel: der erste Grund mit Bild, Text und Knopf, daneben die nächsten vier
        because.firstOrNull()?.let { (t, l) -> item(key = "tafel") { FeaturePanel("Weil du „$t“ gesehen hast", l, onItem, onAdd) } }
        if (seerrOn) item(key = "rank") {
            val serie = st.rank == "serie"
            SwitchShelf("Gerade angesagt", if (serie) "serie" else "film", onRank) { k ->
                val l = if (k == "serie") st.rankSerien else st.rankFilme
                if (l == null) SkeletonCards(pw)
                else WideCards(l.distinctBy { it.spotId() }, key = { it.spotId() }, arrowY = pw * 0.75f, gap = 6.dp) { i, x -> RankPoster(i + 1, x, pw) { onItem(x) } }
            }
        }
        val gaps = st.gaps
        if (!gaps?.seasons.isNullOrEmpty()) item(key = "staffeln") {
            WideShelf("Neue Staffeln deiner Serien", gaps!!.seasons, key = { "ns" + it.item.tmdb }, arrowY = pw * 0.75f) { _, n ->
                SeerrCard(n.item, pw, note = if (n.from <= 2) "Du hast Staffel 1" else "Du hast bis Staffel ${n.from - 1}", badge = if (n.from == n.to) "Neu · S${n.from}" else "Neu · S${n.from}–${n.to}") { onGap(n.item) }
            }
        }
        because.drop(1).forEachIndexed { i, (t, l) ->
            item(key = "weil$i") { WideShelf("Weil du „$t“ gesehen hast", l, key = { it.spotId() }, arrowY = pw * 0.75f) { _, x -> SeerrCard(x, pw) { onItem(x) } } }
        }
        if (!gaps?.reihen.isNullOrEmpty()) item(key = "reihen") {
            val w = tileDp(300.dp)
            WideShelf("Filmreihen vervollständigen", gaps!!.reihen, key = { "rh" + it.id }) { _, r -> SeriesGapCard(r, w) { onReihe(r) } }
        }
        if (genre != null) item(key = "gen") {
            WideShelf("Top bewertet: ${genre.name}", genre.items, key = { it.spotId() }, arrowY = pw * 0.75f, onAll = { onList(genre.list, genre.name) }) { _, x -> SeerrCard(x, pw, note = x.stars()) { onItem(x) } }
        }
        if (bestF.size >= 4 || bestS.size >= 4) item(key = "best") {
            SwitchShelf("Top bewertet", if ((st.topArt == "serie" && bestS.size >= 4) || bestF.size < 4) "serie" else "film", onTopArt) { k ->
                WideCards(if (k == "serie") bestS else bestF, key = { it.spotId() }, arrowY = pw * 0.75f) { _, x -> SeerrCard(x, pw, note = x.stars()) { onItem(x) } }
            }
        }
        item(key = "stoebern") { Browse(st, onList) }
    }
    if (!wide) PhoneHead(list, top, seerrOn, st.activeDownloads, onCalendar, if (dlOk) onDownloads else null)
    }
}

/** Kopf am Handy, wie auf der Startseite: Zeichen links, Kalender und Downloads rechts; beim Scrollen kommt ein Verlauf dahinter */
@Composable
private fun PhoneHead(list: androidx.compose.foundation.lazy.LazyListState, top: Dp, hero: Boolean, active: Int, onCalendar: () -> Unit, onDownloads: (() -> Unit)?) {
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
        if (!hero) RsText("Anfragen", Rs.type.sectionTitle.copy(fontSize = 20.sp), c.text, Modifier.padding(start = 12.dp).graphicsLayer { alpha = 1f - a })
        Spacer(Modifier.weight(1f))
        HeaderCircle(onClick = onCalendar) { Icon(Icons.Rounded.CalendarMonth, "Kalender", tint = Color.White, modifier = Modifier.size(21.dp)) }
        if (onDownloads != null) Box(Modifier.padding(start = 10.dp)) {
            HeaderCircle(onClick = onDownloads) { Icon(Icons.Rounded.Download, "Downloads", tint = Color.White, modifier = Modifier.size(22.dp)) }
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
 * Bestenliste: echte Klassiker statt Neues mit wenigen Stimmen, nur was noch fehlt; kein Anime/Fernes, nach bereinigter
 * Bewertung. Reicht es nicht für zehn, etwas lockerer.
 */
internal fun bestOf(l: List<SeerrItem>?): List<SeerrItem> {
    if (l.isNullOrEmpty()) return emptyList()
    val base = l.distinctBy { it.tmdb }.filter { it.status.isEmpty() && it.jf == null && it.poster != null && !ForYou.farAway(it) && !ForYou.isAnime(it) && it.genres.none { g -> g in ForYou.JUNK } }
    fun pick(votes: Int, adj: Double) = base.filter { it.stimmen >= votes && ForYou.adj(it) >= adj }.sortedByDescending { ForYou.adj(it) }
    val serie = l.first().art == "serie"
    return (pick(if (serie) 1500 else 4000, 7.4).takeIf { it.size >= 10 } ?: pick(if (serie) 600 else 1500, 7.0)).take(20)
}

/** Höhe eines Zettels: am Handy etwas flacher, damit das Poster nicht die halbe Karte füllt */
@Composable
private fun ticketH(): Dp = if (Rs.layout.wide) 156.dp else 132.dp

/** Zettel: gut drei je Reihe (Handy: einer), der nächste schaut herein */
@Composable
private fun ticketDp(): Dp {
    if (!Rs.layout.wide) return (at.romeserver.nativ.platform.screenDp().width * 0.82f).coerceAtMost(360.dp)
    val inner = Rs.layout.inner
    val n = (inner / 400.dp).toInt().coerceAtLeast(2)
    return (inner - RsLayout.GAP * n) / (n + 0.22f)
}

/** Knopf auf dem Bild: dunkel durchscheinend, feiner Rand */
@Composable
private fun GlassPill(icon: ImageVector, label: String, count: Int = 0, onClick: () -> Unit) {
    Row(
        Modifier.height(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f)).border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape).rsPressable(onClick).padding(start = 14.dp, end = if (count > 0) 9.dp else 18.dp),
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
    Column(Modifier.fillMaxWidth().padding(bottom = 36.dp)) {
        ChapterHeader(title, caption = caption, onAll = onAll, allLabel = allLabel)
        WideCards(list, key, arrowY, item = item)
    }
}

@Composable
private fun <T> WideCards(list: List<T>, key: (T) -> Any, arrowY: Dp? = null, gap: Dp = RsLayout.GAP, item: @Composable (Int, T) -> Unit) {
    val row = rowListState()
    HoverRow(row, arrowY = arrowY) {
        LazyRow(state = row, contentPadding = PaddingValues(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(gap)) {
            itemsIndexed(list, key = { _, x -> key(x) }) { i, x -> item(i, x) }
        }
    }
}

/** Reihe mit Umschalter Filme/Serien rechts in der Überschrift */
@Composable
private fun SwitchShelf(title: String, kind: String, onKind: (String) -> Unit, content: @Composable (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 36.dp)) {
        ChapterHeader(title) { Segmented(listOf("film" to "Filme", "serie" to "Serien"), kind, onKind) }
        AnimatedContent(kind, transitionSpec = { fadeIn(tween(220, 60)) togetherWith fadeOut(tween(140)) }, label = "art") { content(it) }
    }
}

@Composable
private fun SkeletonCards(w: Dp) {
    Row(Modifier.padding(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(RsLayout.GAP)) {
        repeat(if (Rs.layout.wide) 8 else 3) { Box(Modifier.width(w).aspectRatio(2f / 3f).clip(RsShapes.card).background(Rs.colors.surface)) }
    }
}

/** Platz in der Rangliste: große umrandete Zahl, das Poster schiebt sich darüber (wie „Von Kritikern empfohlen“ auf Start) */
@Composable
private fun RankPoster(rank: Int, x: SeerrItem, width: Dp, onClick: () -> Unit) {
    val zone = width * 0.36f
    val d = LocalDensity.current
    Box {
        Box(Modifier.width(width).height(width * 1.5f), contentAlignment = Alignment.BottomStart) { BasicText(
            "$rank", maxLines = 1, softWrap = false,
            style = TextStyle(
                fontFamily = RsFont.family, fontSize = with(d) { (width * if (rank >= 10) 0.9f else 1.12f).toSp() }, lineHeight = 0.74.em, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.07).em,
                color = Rs.colors.text.copy(alpha = 0.5f), drawStyle = Stroke(width = with(d) { 2.dp.toPx() }),
            ),
            modifier = Modifier.offset(x = -(width * 0.02f), y = width * 0.16f),
        ) }
        Box(Modifier.padding(start = zone)) { SeerrCard(x, width, onClick = onClick) }
    }
}

/**
 * Eine Anfrage als Zettel: Poster, Titel, was gerade passiert, und unten ihr Weg in vier Strichen (angefragt, genehmigt,
 * lädt, da). Beim Laden füllt sich der dritte Strich mit dem echten Fortschritt. [onDismiss]: gerade angekommen, mit „×“.
 */
@Composable
internal fun TicketCard(r: RsRequest, width: Dp, showWho: Boolean, pct: Double?, eta: Long?, onDismiss: (() -> Unit)?, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    val stage = journeyStage(r.status)
    val here = onDismiss != null
    val tint = when {
        stage == 3 -> Status.good
        stage < 0 -> stateColor(r.status, c.accentText)
        stage == 0 -> Status.warn
        else -> c.accentText
    }
    val shape = RoundedCornerShape(16.dp)
    val wide = Rs.layout.wide
    Box(
        Modifier.width(width).height(ticketH()).rsPressable({ r.tmdb?.let { warm(r.art, it, r.hinter, r.poster) } }, onClick)
            .clip(shape).background(c.surface).border(1.dp, if (here) Status.good.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.05f), shape),
    ) {
        Row(Modifier.fillMaxSize()) {
            RsImage(r.poster ?: r.hinter, Modifier.fillMaxHeight().aspectRatio(2f / 3f))
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = if (wide) 18.dp else 14.dp, end = if (wide) 18.dp else 14.dp, top = if (wide) 16.dp else 13.dp, bottom = if (wide) 18.dp else 15.dp)) {
                RsText(r.titel, Rs.type.button.copy(fontSize = if (wide) 18.sp else 17.sp, lineHeight = if (wide) 23.sp else 21.sp), c.text, Modifier.padding(end = if (here) 26.dp else 0.dp), maxLines = 1)
                val sub = listOfNotNull(if (showWho) r.von.name.ifBlank { null } else null, r.staffeln?.takeIf { it.isNotEmpty() }?.let { seasonsText(it) } ?: r.jahr, ago(r.wann)).joinToString(" · ")
                if (sub.isNotEmpty()) RsText(sub, Rs.type.cardSub.copy(fontSize = if (wide) 14.sp else 13.sp, lineHeight = if (wide) 19.sp else 17.sp), c.textDim, Modifier.padding(top = 3.dp), maxLines = 1)
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RsText(if (here) "Neu da – jetzt ansehen" else journeyText(r, pct, eta), Rs.type.cardSub.copy(fontSize = if (wide) 14.5.sp else 13.5.sp, lineHeight = if (wide) 19.sp else 18.sp, fontWeight = FontWeight.SemiBold), tint, Modifier.weight(1f, fill = false), maxLines = if (wide) 1 else 2)
                    if (here) Icon(Icons.Rounded.PlayArrow, null, tint = tint, modifier = Modifier.padding(start = 4.dp).size(20.dp))
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    val load by animateFloatAsState(((pct ?: 0.0) / 100).toFloat().coerceIn(0f, 1f), tween(600), label = "fill")
                    repeat(4) { i ->
                        val fill = when { stage < 0 -> if (i == 0) 1f else 0f; i < stage || stage == 3 -> 1f; i == stage -> if (stage == 2) load else 1f; else -> 0f }
                        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f))) {
                            if (fill > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(fill).clip(CircleShape).background(tint))
                        }
                    }
                }
            }
        }
        if (onDismiss != null) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(30.dp).clip(CircleShape).rsPressable(onDismiss), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "Ausblenden", tint = c.textDim, modifier = Modifier.size(18.dp))
        }
    }
}

/** Tafel über die ganze Breite: links groß der erste Titel auf seinem Bild, rechts die nächsten vier als Poster */
@Composable
private fun FeaturePanel(title: String, l: List<SeerrItem>, onItem: (SeerrItem) -> Unit, onAdd: (SeerrItem) -> Unit) {
    if (!Rs.layout.wide) { PhonePanel(title, l, onItem, onAdd); return }
    val c = Rs.colors
    val x = l.first()
    val shape = RoundedCornerShape(22.dp)
    val side = if (Rs.layout.inner >= 1250.dp) 4 else if (Rs.layout.inner >= 980.dp) 3 else 2
    Column(Modifier.fillMaxWidth().padding(bottom = 40.dp)) {
        ChapterHeader(title)
        Box(
            Modifier.padding(horizontal = Rs.layout.pad).fillMaxWidth().height(368.dp).clip(shape).background(c.surface)
                .clickable(remember { MutableInteractionSource() }, indication = null) { onItem(x) },
        ) {
            RsImage(x.hinter ?: x.poster, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to c.bg.copy(alpha = 0.88f), 0.5f to c.bg.copy(alpha = 0.62f), 1f to c.bg.copy(alpha = 0.78f))))
            Row(Modifier.fillMaxSize().padding(start = 34.dp, end = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 34.dp)) {
                    RsText(x.titel, Rs.type.sectionTitle.copy(fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold), Color.White, maxLines = 2)
                    val meta = listOfNotNull(x.jahr, if (x.art == "serie") "Serie" else "Film", x.stars(), x.genres.mapNotNull { at.romeserver.nativ.data.TMDB_GENRES[it] }.take(2).joinToString(", ").ifEmpty { null }).joinToString("  ·  ")
                    RsText(meta, Rs.type.body.copy(fontSize = 15.sp, lineHeight = 20.sp), Color.White.copy(alpha = 0.78f), Modifier.padding(top = 8.dp))
                    if (x.text.isNotBlank() && !looksEnglish(x.text)) RsText(x.text, Rs.type.body.copy(fontSize = 15.5.sp, lineHeight = 23.sp), Color.White.copy(alpha = 0.84f), Modifier.padding(top = 12.dp).widthIn(max = 560.dp), maxLines = 3)
                    Row(Modifier.padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        WidePill(Icons.Rounded.Add, "Anfragen", c.accentFill, c.onAccent) { onAdd(x) }
                        WidePill(Icons.Outlined.Info, "Details", Color.White.copy(alpha = 0.16f)) { onItem(x) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    l.drop(1).take(side).forEach { y -> SeerrCard(y, 156.dp) { onItem(y) } }
                }
            }
        }
    }
}

/** Tafel am Handy: der erste Titel groß auf seinem Bild, darunter die übrigen als Reihe */
@Composable
private fun PhonePanel(title: String, l: List<SeerrItem>, onItem: (SeerrItem) -> Unit, onAdd: (SeerrItem) -> Unit) {
    val c = Rs.colors
    val x = l.first()
    Column(Modifier.fillMaxWidth().padding(bottom = 36.dp)) {
        ChapterHeader(title)
        Box(
            Modifier.padding(horizontal = Rs.layout.pad).fillMaxWidth().aspectRatio(1.24f).clip(RoundedCornerShape(20.dp)).background(c.surface)
                .clickable(remember { MutableInteractionSource() }, indication = null) { onItem(x) },
        ) {
            RsImage(x.hinter ?: x.poster, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.15f to Color.Transparent, 0.55f to c.bg.copy(alpha = 0.66f), 1f to c.bg.copy(alpha = 0.95f))))
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp)) {
                RsText(x.titel, Rs.type.sectionTitle.copy(fontSize = 23.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold), Color.White, maxLines = 2)
                val meta = listOfNotNull(x.jahr, if (x.art == "serie") "Serie" else "Film", x.stars(), x.genres.mapNotNull { at.romeserver.nativ.data.TMDB_GENRES[it] }.firstOrNull()).joinToString("  ·  ")
                RsText(meta, Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), Color.White.copy(alpha = 0.78f), Modifier.padding(top = 3.dp), maxLines = 1)
                if (x.text.isNotBlank() && !looksEnglish(x.text)) RsText(x.text, Rs.type.body.copy(fontSize = 14.sp, lineHeight = 19.sp), Color.White.copy(alpha = 0.84f), Modifier.padding(top = 7.dp), maxLines = 2)
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WidePill(Icons.Rounded.Add, "Anfragen", c.accentFill, c.onAccent) { onAdd(x) }
                    WidePill(Icons.Outlined.Info, "Details", Color.White.copy(alpha = 0.16f)) { onItem(x) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        WideCards(l.drop(1), key = { it.spotId() }) { _, y -> SeerrCard(y, POSTER_W.dp * Rs.layout.cards) { onItem(y) } }
    }
}

/** Stöbern: ein Kachelfeld über die ganze Breite, oben umschalten zwischen Genres, Studios und Sendern */
@Composable
internal fun Browse(st: RequestsState, onList: (String, String) -> Unit) {
    val g = st.genres
    val s = st.sender
    val tabs = buildList {
        if (!g?.film.isNullOrEmpty()) add("gf" to "Film-Genres")
        if (!g?.serie.isNullOrEmpty()) add("gs" to "Serien-Genres")
        if (!s?.studios.isNullOrEmpty()) add("st" to "Studios")
        if (!s?.sender.isNullOrEmpty()) add("nw" to "Sender")
    }
    if (tabs.isEmpty()) return
    var want by rememberSaveable { mutableStateOf("gf") }
    val tab = if (tabs.any { it.first == want }) want else tabs.first().first
    val wide = Rs.layout.wide
    val gap = if (wide) 14.dp else 12.dp
    val inner = if (wide) Rs.layout.inner else at.romeserver.nativ.platform.screenDp().width - Rs.layout.pad * 2
    val cols = if (wide) ((inner + gap) / (212.dp + gap)).toInt().coerceAtLeast(3) else (inner / 180.dp).toInt().coerceAtLeast(2)
    val w = at.romeserver.nativ.design.colDp(inner, gap, cols)
    // Handy: erst vier Zeilen, der Rest auf Wunsch (sonst ist das Ende der Seite weit weg)
    var all by rememberSaveable { mutableStateOf(false) }
    val most = if (wide || all) Int.MAX_VALUE else cols * 4
    Column(Modifier.fillMaxWidth().padding(bottom = 30.dp)) {
        if (wide) ChapterHeader("Stöbern") { Segmented(tabs, tab, { want = it }, segment = 124.dp) }
        else {
            ChapterHeader("Stöbern")
            // vier Wörter nebeneinander: am Handy ohne „-Genres“, sonst wird es zu eng
            val short = tabs.map { (k, l) -> k to when (k) { "gf" -> "Filme"; "gs" -> "Serien"; else -> l } }
            Box(Modifier.padding(start = Rs.layout.pad, bottom = 14.dp)) { Segmented(short, tab, { want = it; all = false }, segment = (inner - 6.dp) / short.size) }
        }
        AnimatedContent(tab, Modifier.padding(horizontal = Rs.layout.pad), transitionSpec = { fadeIn(tween(220, 60)) togetherWith fadeOut(tween(140)) }, label = "stöbern") { t ->
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                var more = false
                if (t == "gf" || t == "gs") {
                    val l = (if (t == "gf") g?.film else g?.serie).orEmpty()
                    val tint = remember(l) { genreColors(l.map { it.name }) }
                    more = l.size > most
                    // erst kürzen, dann zählen: nach withIndex() legte take() eine Liste in voller Länge von „most“ an (Absturz)
                    l.take(most).withIndex().chunked(cols).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { r.forEach { (i, x) -> GenreTile(x, w, tint[i]) { onList("$t-${x.id}", x.name) } } } }
                } else {
                    val l = (if (t == "st") s?.studios else s?.sender).orEmpty()
                    more = l.size > most
                    l.take(most).chunked(cols).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { r.forEach { x -> LogoTile(x, w) { onList("$t-${x.id}", x.name) } } } }
                }
                if (more) at.romeserver.nativ.design.RsButton("Alle zeigen", Modifier.fillMaxWidth(), primary = false, onClick = { all = true })
            }
        }
    }
}
