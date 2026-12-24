package at.romeserver.nativ.feature.requests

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

/**
 * Anfragen am Rechner – eigener Aufbau, dieselbe Sprache wie die Startseite: randloses Startbild mit Empfehlungen, die
 * eigenen Anfragen als Zettel mit ihrem Weg, Poster-Reihen, eine große Tafel „Weil du …“, die Rangliste mit Zahlen und
 * unten Stöbern als Kachelfeld mit Umschalter (statt vier Reihen untereinander). Kein Schleier beim Scrollen.
 */
@Composable
internal fun RequestsWide(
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
    val spotH = (screenH * 0.66f).coerceIn(480.dp, 880.dp)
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

    LazyColumn(state = pageListState(), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        if (seerrOn) item(key = "hero") {
            Box(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                AnimatedContent(spots, contentKey = { l -> l.map { it.id } }, transitionSpec = { fadeIn(tween(380)) togetherWith fadeOut(tween(380)) }, label = "empfehlungen") { l ->
                    val warm = LocalSeerrWarm.current
                    if (l.isEmpty()) Box(Modifier.fillMaxWidth().height(spotH).background(Brush.verticalGradient(listOf(Rs.colors.surface, Rs.colors.bg))))
                    else Spotlight(
                        l, spotH, onOpen = { byId[it.id]?.let(onItem) }, onPlay = { byId[it.id]?.let(onAdd) },
                        action = Icons.Rounded.Add, actionLabel = "Anfragen", warm = false,
                        onSettle = { s -> byId[s.id]?.let { warm(it.art, it.tmdb, it.hinter, it.poster) } },
                        label = { s -> st.whys[s.id] ?: st.pickWhy?.takeIf { s.id == st.pick?.spotId() } ?: "Empfehlung für dich" },
                    )
                }
                tools(Modifier.align(Alignment.TopEnd).padding(top = 22.dp, end = pad + 4.dp))
            }
        } else item(key = "top") {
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
                if (rq.alle) "Letzte Anfragen" else "Deine Anfragen", list, key = { it.id }, arrowY = TICKET_H / 2,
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
            Box(Modifier.widthIn(max = 640.dp)) { TastePrompt(fyItems.mapNotNull { it.poster }.take(3), onTaste, Modifier.padding(bottom = 34.dp)) }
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
}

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

private val TICKET_H = 156.dp

/** Zettel: gut drei je Reihe, der nächste schaut herein */
@Composable
private fun ticketDp(): Dp {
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
        repeat(8) { Box(Modifier.width(w).aspectRatio(2f / 3f).clip(RsShapes.card).background(Rs.colors.surface)) }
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
    Box(
        Modifier.width(width).height(TICKET_H).rsPressable({ r.tmdb?.let { warm(r.art, it, r.hinter, r.poster) } }, onClick)
            .clip(shape).background(c.surface).border(1.dp, if (here) Status.good.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.05f), shape),
    ) {
        Row(Modifier.fillMaxSize()) {
            RsImage(r.poster ?: r.hinter, Modifier.fillMaxHeight().aspectRatio(2f / 3f))
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp)) {
                RsText(r.titel, Rs.type.button.copy(fontSize = 18.sp, lineHeight = 23.sp), c.text, Modifier.padding(end = if (here) 26.dp else 0.dp), maxLines = 1)
                val sub = listOfNotNull(if (showWho) r.von.name.ifBlank { null } else null, r.staffeln?.takeIf { it.isNotEmpty() }?.let { seasonsText(it) } ?: r.jahr, ago(r.wann)).joinToString(" · ")
                if (sub.isNotEmpty()) RsText(sub, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 3.dp))
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RsText(if (here) "Neu da – jetzt ansehen" else journeyText(r, pct, eta), Rs.type.cardSub.copy(fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold), tint, Modifier.weight(1f, fill = false))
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

/** Stöbern: ein Kachelfeld über die ganze Breite, oben umschalten zwischen Genres, Studios und Sendern */
@Composable
private fun Browse(st: RequestsState, onList: (String, String) -> Unit) {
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
    val gap = 14.dp
    val cols = ((Rs.layout.inner + gap) / (212.dp + gap)).toInt().coerceAtLeast(3)
    val w = (Rs.layout.inner - gap * (cols - 1)) / cols
    Column(Modifier.fillMaxWidth().padding(bottom = 30.dp)) {
        ChapterHeader("Stöbern") { Segmented(tabs, tab, { want = it }, segment = 124.dp) }
        AnimatedContent(tab, Modifier.padding(horizontal = Rs.layout.pad), transitionSpec = { fadeIn(tween(220, 60)) togetherWith fadeOut(tween(140)) }, label = "stöbern") { t ->
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                if (t == "gf" || t == "gs") {
                    val l = (if (t == "gf") g?.film else g?.serie).orEmpty()
                    val tint = remember(l) { genreColors(l.map { it.name }) }
                    l.withIndex().chunked(cols).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { r.forEach { (i, x) -> GenreTile(x, w, tint[i]) { onList("$t-${x.id}", x.name) } } } }
                } else {
                    val l = (if (t == "st") s?.studios else s?.sender).orEmpty()
                    l.chunked(cols).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { r.forEach { x -> LogoTile(x, w) { onList("$t-${x.id}", x.name) } } } }
                }
            }
        }
    }
}
