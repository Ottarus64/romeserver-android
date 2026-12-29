package at.romeserver.nativ.feature.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.data.EpisodeCard
import at.romeserver.nativ.data.SeasonRef
import at.romeserver.nativ.data.dauer
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsFont
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsMenu
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.ShuffleDot
import at.romeserver.nativ.design.ShuffleUnseenTint
import at.romeserver.nativ.design.WatchedTint
import at.romeserver.nativ.design.rsPressable

/*
 * Staffeln und Folgen der Serienseite am Handy: die Staffel als Überschrift zum Umschalten statt eines zweiten Posters, freie Bilder,
 * alles Weitere steht im Text darunter. Am Rechner bleiben Staffelkopf und Liste aus Episodes.kt.
 */

/** „12 Folgen · 5 gesehen“ */
internal fun seasonCount(season: SeasonRef, eps: List<EpisodeCard>?): String? {
    val n = eps?.size ?: season.count ?: return null
    val seen = eps?.count { it.played } ?: season.unplayed?.let { (n - it).coerceAtLeast(0) } ?: if (season.played) n else 0
    return listOfNotNull(if (n == 1) "1 Folge" else "$n Folgen", if (n > 0 && seen >= n) "gesehen" else if (seen > 0) "$seen gesehen" else null).joinToString(" · ")
}

@Composable
internal fun PhoneSeasons(
    seasons: List<SeasonRef>, current: Int, eps: List<EpisodeCard>?, view: EpView,
    onPick: (Int) -> Unit, onView: () -> Unit, onShuffle: () -> Unit, onLink: (String) -> Unit, onPlayed: () -> Unit,
    shuffleUnseen: Boolean, onShuffleMode: (Boolean) -> Unit,
) {
    val c = Rs.colors
    val pad = Rs.layout.pad + 7.dp
    val season = seasons.getOrNull(current) ?: seasons.first()
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad - 10.dp), verticalAlignment = Alignment.CenterVertically) {
            // die Staffel ist selbst die Überschrift; antippen öffnet die Auswahl gleich darunter
            Box(Modifier.weight(1f)) {
                var pick by remember { mutableStateOf(false) }
                val turn by animateFloatAsState(if (pick) 180f else 0f, tween(200), label = "pfeil")
                Row(
                    Modifier.offset(x = (-8).dp).clip(RoundedCornerShape(12.dp)).then(if (seasons.size > 1) Modifier.rsPressable { pick = true } else Modifier).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RsText(season.name, Rs.type.pageTitle.copy(fontSize = 23.sp, lineHeight = 29.sp), c.text, Modifier.weight(1f, fill = false), maxLines = 1)
                    if (seasons.size > 1) Icon(Icons.Rounded.KeyboardArrowDown, "Staffel wählen", tint = c.accentText, modifier = Modifier.padding(start = 3.dp).size(27.dp).rotate(turn))
                }
                RsMenu(pick, { pick = false }, Modifier.width(264.dp)) {
                    seasons.forEachIndexed { i, s -> SeasonLine(s, i == current) { pick = false; if (i != current) onPick(i) } }
                }
            }
            Box {
                var menu by remember { mutableStateOf(false) }
                HeadIcon(Icons.Rounded.Shuffle, if (shuffleUnseen) "Zufällige ungesehene Folge der Staffel" else "Zufällige Folge der Staffel", if (shuffleUnseen) ShuffleUnseenTint else c.textDim, { menu = true }, onShuffle) {
                    ShuffleDot(shuffleUnseen, Modifier.offset(x = 9.dp, y = (-9).dp), 14.dp)
                }
                ShuffleMenu(menu, shuffleUnseen, { menu = false; onShuffleMode(it) }) { menu = false }
            }
            Box {
                var menu by remember { mutableStateOf(false) }
                HeadIcon(Icons.Rounded.MoreVert, "Mehr zur Staffel", c.textDim, null, { menu = true })
                RsMenu(menu, { menu = false }) {
                    val done = season.played || season.unplayed == 0
                    MenuLine(Icons.Rounded.Check, if (done) "Alle als ungesehen" else "Alle als gesehen") { menu = false; onPlayed() }
                    if (view == EpView.REIHE) MenuLine(Icons.AutoMirrored.Rounded.ViewList, "Folgen als Liste") { menu = false; onView() }
                    else MenuLine(Icons.Rounded.ViewCarousel, "Folgen zum Wischen") { menu = false; onView() }
                    season.imdbUrl?.let { u -> MenuLine(Icons.AutoMirrored.Rounded.OpenInNew, "Staffel bei IMDb") { menu = false; onLink(u) } }
                }
            }
        }
        val meta = listOfNotNull(season.rating?.let { "★ " + String.format(java.util.Locale.US, "%.1f", it) }, season.year?.toString(), seasonCount(season, eps)).joinToString(" · ")
        RsText(meta, Rs.type.cardSub.copy(fontSize = 14.5.sp, lineHeight = 20.sp), c.textDim, Modifier.padding(start = pad, end = pad, top = 2.dp), maxLines = 1)
        // drei Zeilen genügen als Einstieg, antippen zeigt den Rest
        season.overview?.let { text ->
            var open by remember(season.id) { mutableStateOf(false) }
            RsText(
                text, Rs.type.body.copy(fontSize = 15.sp, lineHeight = 21.sp), c.text.copy(alpha = 0.8f),
                Modifier.padding(start = pad, end = pad, top = 9.dp).fillMaxWidth().animateContentSize(tween(220)).clickable(remember { MutableInteractionSource() }, null) { open = !open },
                maxLines = if (open) 40 else 3,
            )
        }
    }
}

@Composable
private fun HeadIcon(icon: ImageVector, label: String, tint: Color, onLong: (() -> Unit)?, onClick: () -> Unit, extra: @Composable BoxScope.() -> Unit = {}) {
    Box(Modifier.size(44.dp).clip(CircleShape).rsPressable(null, onLong, onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(23.dp))
        extra()
    }
}

@Composable
private fun MenuLine(icon: ImageVector, label: String, onClick: () -> Unit) {
    DropdownMenuItem(onClick = onClick) {
        Icon(icon, null, tint = Rs.colors.textDim, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        RsText(label, Rs.type.body, Rs.colors.text, maxLines = 1)
    }
}

/** eine Staffel in der Auswahl: Name, darunter wie weit man ist; die gewählte in der Akzentfarbe */
@Composable
private fun SeasonLine(s: SeasonRef, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    val done = s.played || s.unplayed == 0
    DropdownMenuItem(onClick = onClick, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp)) {
        Column(Modifier.weight(1f)) {
            RsText(s.name, Rs.type.body.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold), if (on) c.accentText else c.text, maxLines = 1)
            seasonCount(s, null)?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, maxLines = 1) }
        }
        if (done) Icon(Icons.Rounded.CheckCircle, null, tint = WatchedTint, modifier = Modifier.padding(start = 12.dp).size(19.dp))
    }
}

/** „3. Der Titel“ – die Nummer gehört zum Namen, dann braucht es keine eigene Zeile dafür */
private fun EpisodeCard.numbered(): String = if (index != null && title != label) "$index. $title" else title

private fun EpisodeCard.left(): String? {
    val m = minutes ?: return null
    return progress?.let { "noch " + dauer(maxOf(1, Math.round(m * (1 - it)))) } ?: dauer(m)
}

/** freies Bild: nur wie weit man ist; Gesehenes tritt zurück */
@Composable
private fun CalmImage(e: EpisodeCard, radius: Dp, next: Boolean, play: Dp, onPlay: () -> Unit, modifier: Modifier) {
    val c = Rs.colors
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(radius)).background(c.surface2)) {
        RsImage(e.imageUrl, Modifier.fillMaxSize().alpha(if (e.played) 0.5f else 1f))
        e.progress?.let { p ->
            Box(Modifier.align(Alignment.BottomStart).padding(8.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.03f, 1f)).clip(CircleShape).background(c.accent))
            }
        }
        // ▶ nur bei der Folge, die dran ist
        if (next) Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = if (e.progress != null) 19.dp else 9.dp).size(play).shadow(6.dp, CircleShape).clip(CircleShape).background(c.accentFill).rsPressable(onPlay),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.PlayArrow, "Abspielen", tint = c.onAccent, modifier = Modifier.size(play * 0.6f).offset(x = 1.dp)) }
    }
}

/** „✓ Gesehen · ★ 8.4“, „noch 20 Min. · ★ 8.1“ */
@Composable
private fun EpisodeLine(e: EpisodeCard, modifier: Modifier = Modifier) {
    val c = Rs.colors
    val st = Rs.type.cardSub.copy(fontSize = 14.5.sp, lineHeight = 20.sp)
    val rate = e.rating?.let { "★ " + String.format(java.util.Locale.US, "%.1f", it) }
    Row(modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
        if (e.played) { Icon(Icons.Rounded.CheckCircle, null, tint = WatchedTint, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
        val first = if (e.played) "Gesehen" else e.left()
        first?.let { RsText(it, st, if (e.progress != null) c.accentText else c.textDim, maxLines = 1) }
        rate?.let { RsText(if (first != null) " · $it" else it, st, c.textDim, maxLines = 1) }
    }
}

private val EpTitle = TextStyle(fontFamily = RsFont.family, fontSize = 16.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
private val EpText = TextStyle(fontFamily = RsFont.family, fontSize = 14.5.sp, lineHeight = 20.sp)

/** Folgen zum Wischen; beginnt bei der, die dran ist */
@Composable
internal fun PhoneShelf(eps: List<EpisodeCard>, start: Int, next: String?, onEpisode: (EpisodeCard) -> Unit, onPlay: (EpisodeCard) -> Unit) {
    val c = Rs.colors
    val w = episodeCardWidth()
    val long = LocalEpisodeLong.current
    val texts = remember(eps) { eps.any { it.overview != null } }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start.coerceIn(0, (eps.size - 1).coerceAtLeast(0)))
    LazyRow(state = state, contentPadding = PaddingValues(horizontal = Rs.layout.pad + 7.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(eps, key = { it.id }) { e ->
            Column(Modifier.width(w).rsPressable(null, long?.let { { it(e) } }) { onEpisode(e) }) {
                CalmImage(e, 12.dp, e.id == next, 38.dp, { onPlay(e) }, Modifier.fillMaxWidth())
                RsText(e.numbered(), EpTitle, if (e.played) c.textDim else c.text, Modifier.padding(top = 11.dp), maxLines = 1)
                EpisodeLine(e, Modifier.padding(top = 1.dp))
                // immer Platz für zwei Zeilen: alle Karten gleich hoch (außer keine Folge hat einen Text)
                if (texts) RsText(e.overview.orEmpty(), EpText, c.textDim, Modifier.padding(top = 6.dp).height(40.dp), maxLines = 2)
            }
        }
    }
}

/** Folge in der Liste: Bild links, daneben Name und Stand, darunter die Beschreibung; die nächste liegt auf einer ruhigen Fläche */
@Composable
internal fun PhoneRow(e: EpisodeCard, next: Boolean, onClick: () -> Unit, onPlay: () -> Unit) {
    val c = Rs.colors
    val long = LocalEpisodeLong.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Rs.layout.pad - 4.dp, vertical = 1.dp).clip(RoundedCornerShape(16.dp))
            .background(if (next) Color.White.copy(alpha = 0.06f) else Color.Transparent).rsPressable(null, long?.let { { it(e) } }, onClick).padding(11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CalmImage(e, 10.dp, next, 32.dp, onPlay, Modifier.width(148.dp))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                if (next) RsText(if (e.progress != null) "Weiter ansehen" else "Als Nächstes", Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold), c.accentText, Modifier.padding(bottom = 2.dp), maxLines = 1)
                RsText(e.numbered(), EpTitle.copy(fontSize = 16.sp), if (e.played) c.textDim else c.text, maxLines = 2)
                EpisodeLine(e, Modifier.padding(top = 3.dp))
            }
        }
        e.overview?.let { RsText(it, EpText, c.textDim, Modifier.padding(top = 9.dp), maxLines = 2) }
    }
}

/** Platzhalter, gleiche Maße wie Karte und Zeile */
@Composable
internal fun PhoneWait(view: EpView) {
    val c = Rs.colors
    @Composable fun bar(w: Float, box: Dp, h: Dp) = Box(Modifier.height(box), contentAlignment = Alignment.CenterStart) { Box(Modifier.fillMaxWidth(w).height(h).clip(RoundedCornerShape(5.dp)).background(c.surface)) }
    if (view == EpView.REIHE) Row(Modifier.padding(start = Rs.layout.pad + 7.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        val w = episodeCardWidth()
        repeat(2) { i ->
            Column(if (i == 0) Modifier.width(w) else Modifier.weight(1f)) {
                Box(Modifier.height(w * 9f / 16f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface))
                Spacer(Modifier.height(11.dp)); bar(0.7f, 21.dp, 14.dp); Spacer(Modifier.height(1.dp)); bar(0.4f, 20.dp, 11.dp); Spacer(Modifier.height(46.dp))
            }
        }
    } else Column {
        repeat(4) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Rs.layout.pad + 7.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(148.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface))
                Column(Modifier.weight(1f).padding(start = 14.dp)) { bar(0.8f, 21.dp, 13.dp); bar(0.45f, 23.dp, 10.dp) }
            }
        }
    }
}
