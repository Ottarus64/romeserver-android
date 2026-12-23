package at.romeserver.nativ.feature.detail

import at.romeserver.nativ.design.sheetBox
import at.romeserver.nativ.design.RsFont
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.data.EpisodeCard
import at.romeserver.nativ.data.ExtLink
import at.romeserver.nativ.data.PersonCard
import at.romeserver.nativ.data.SeasonRef
import at.romeserver.nativ.design.ExpandableText
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.SectionHeader
import at.romeserver.nativ.design.rsPressable

/*
 * Bausteine der Serien- und Folgenseite, abgemessen an der bisherigen App (Pixel 9 Pro XL, 448 dp breit):
 * Staffelkopf mit Cover, Folgenkarten wie bei Apple TV (Bild 16:9, ★-Bewertung, ▶), wahlweise als Liste,
 * Besetzung als große Hochformat-Bilder, Links als ruhige runde Knöpfe.
 */

/** Goldener, runder Stern wie im Web (Form von Materials „star_rounded“, Farbe #F7B62E) */
val GoldStar: ImageVector by lazy {
    ImageVector.Builder("rs-star", 18.dp, 18.dp, 18f, 18f).apply {
        addGroup(translationX = -3f, translationY = -2.2f)
        addPath(
            addPathNodes(
                "M12 17.27l4.15 2.51c.76.46 1.69-.22 1.49-1.08l-1.1-4.72 3.67-3.18c.67-.58.31-1.68-.57-1.75l-4.83-.41-1.89-4.46" +
                    "c-.34-.81-1.5-.81-1.84 0L9.19 8.63l-4.83.41c-.88.07-1.24 1.17-.57 1.75l3.67 3.18-1.1 4.72c-.2.86.73 1.54 1.49 1.08l4.15-2.5z",
            ),
            fill = SolidColor(Color(0xFFF7B62E)),
        )
        clearGroup()
    }.build()
}

private val Played = at.romeserver.nativ.design.WatchedFill
private fun fmt1(v: Float) = String.format(java.util.Locale.US, "%.1f", v)

/** Folgen als Reihe (seitlich, wie bisher) oder als Liste */
enum class EpView { REIHE, LISTE }

/** kleine Bewertung unten links im Folgenbild: dunkles Kästchen, goldener Stern, „8.7“ */
@Composable
fun RatingBadge(value: Float, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xB80A0B0E)).padding(start = 5.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(GoldStar, null, tint = Color.Unspecified, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(3.dp))
        BasicText(fmt1(value), style = TextStyle(fontFamily = RsFont.family, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White))
    }
}

/** „Folge 3 · 53 Min.“, angefangen „noch 20 Min.“, auf der Folgenseite die eigene „Diese Folge“ */
@Composable
private fun epMeta(e: EpisodeCard, current: Boolean): androidx.compose.ui.text.AnnotatedString {
    val c = Rs.colors
    val p = e.progress
    val time = when {
        p != null && e.minutes != null -> "noch " + at.romeserver.nativ.data.dauer(maxOf(1, Math.round(e.minutes * (1 - p))))
        e.minutes != null -> at.romeserver.nativ.data.dauer(e.minutes)
        else -> null
    }
    return buildAnnotatedString {
        append(e.label)
        if (current) {
            if (e.label.isNotEmpty()) append(" · ")
            withStyle(SpanStyle(color = c.accentText, fontWeight = FontWeight.SemiBold)) { append("Diese Folge") }
        } else if (time != null) {
            if (e.label.isNotEmpty()) append(" · ")
            append(time)
        }
    }
}

/** Bild einer Folge mit Fortschritt, Gesehen-Haken, Bewertung und ▶ */
@Composable
private fun EpisodeImage(e: EpisodeCard, radius: Dp, playSize: Dp, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val c = Rs.colors
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(radius)).background(c.surface2)) {
        RsImage(e.imageUrl, Modifier.fillMaxSize())
        val p = e.progress
        if (p != null) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.45f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(c.accent))
            }
        }
        if (e.played) {
            Box(Modifier.align(Alignment.TopStart).padding(7.dp).size(21.dp).clip(CircleShape).background(Played), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, "Gesehen", tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
        e.rating?.let { RatingBadge(it, Modifier.align(Alignment.BottomStart).padding(start = 7.dp, bottom = if (p != null) 11.dp else 8.dp)) }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = if (p != null) 11.dp else 8.dp).size(playSize)
                .shadow(6.dp, CircleShape).clip(CircleShape).background(c.accentFill).rsPressable(onPlay),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.PlayArrow, "Abspielen", tint = Rs.colors.onAccent, modifier = Modifier.size(playSize * 0.6f).offset(x = 1.dp)) }
    }
}

/** langes Drücken auf eine Folge (Serienseite setzt es: Gesehen, „Bis hierher gesehen“) */
val LocalEpisodeLong = androidx.compose.runtime.staticCompositionLocalOf<((EpisodeCard) -> Unit)?> { null }

/** Karte in der Reihe: großes Standbild, darunter Titel, „Folge 1 · 53 Min.“ und zwei Zeilen Beschreibung */
@Composable
fun EpisodeShelfCard(e: EpisodeCard, width: Dp, current: Boolean, onClick: () -> Unit, onPlay: () -> Unit) {
    val c = Rs.colors
    val long = LocalEpisodeLong.current
    Column(Modifier.width(width).rsPressable(null, long?.let { { it(e) } }, onClick)) {
        EpisodeImage(e, 10.dp, 32.dp, onPlay, Modifier.fillMaxWidth())
        Spacer(Modifier.height(11.dp))
        BasicText(
            e.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFamily = RsFont.family, fontSize = 16.4.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = c.textDim),
        )
        BasicText(epMeta(e, current), maxLines = 1, style = TextStyle(fontFamily = RsFont.family, fontSize = 15.5.sp, lineHeight = 21.sp, color = c.textDim), modifier = Modifier.padding(top = 1.dp))
        // feste Höhe für zwei Zeilen: alle Karten gleich hoch, auch ohne Beschreibung
        BasicText(
            e.overview.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, lineHeight = 18.sp, color = c.textDim),
            modifier = Modifier.padding(top = 6.dp).height(36.dp),
        )
    }
}

/** Bildbreite der Folgenliste am Rechner */
@Composable
fun episodeImageWidth(): Dp = (Rs.layout.inner * 0.185f).coerceIn(200.dp, 280.dp)

/** Zeile in der Liste: Bild links, Titel und Infos daneben, Beschreibung über die volle Breite darunter */
@Composable
fun EpisodeListRow(e: EpisodeCard, current: Boolean, onClick: () -> Unit, onPlay: () -> Unit, next: Boolean = false) {
    val c = Rs.colors
    val long = LocalEpisodeLong.current
    if (Rs.layout.wide) {
        // Rechner: großes Bild links, Text daneben mit Luft; die Zeile unter der Maus ist leicht hinterlegt
        val hover = remember { MutableInteractionSource() }
        val hovered = hover.collectIsHoveredAsState().value
        val bg = androidx.compose.animation.animateColorAsState(if (hovered) Color.White.copy(alpha = 0.055f) else if (next || current) c.accent.copy(alpha = 0.09f) else Color.Transparent, tween(160), label = "zeile").value
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Rs.layout.pad - 14.dp).hoverable(hover).clip(RoundedCornerShape(18.dp)).background(bg)
                .rsPressable(null, long?.let { { it(e) } }, onClick).padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EpisodeImage(e, 11.dp, 36.dp, onPlay, Modifier.width(episodeImageWidth()))
            Spacer(Modifier.width(28.dp))
            Column(Modifier.weight(1f)) {
                if (next) RsText(if (e.progress != null) "Weiter ansehen" else "Als Nächstes", Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold), c.accentText, Modifier.padding(bottom = 4.dp))
                BasicText(
                    e.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = RsFont.family, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, color = c.text),
                )
                BasicText(epMeta(e, current), maxLines = 1, style = TextStyle(fontFamily = RsFont.family, fontSize = 15.5.sp, lineHeight = 21.sp, color = c.textDim), modifier = Modifier.padding(top = 4.dp))
                e.overview?.let {
                    BasicText(
                        it, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, lineHeight = 21.5.sp, color = c.text.copy(alpha = 0.78f)), modifier = Modifier.padding(top = 7.dp).widthIn(max = 860.dp),
                    )
                }
            }
            Spacer(Modifier.width(20.dp))
        }
        return
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(12.dp))
            .background(if (current) c.accent.copy(alpha = 0.10f) else Color.Transparent).rsPressable(null, long?.let { { it(e) } }, onClick).padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EpisodeImage(e, 8.dp, 30.dp, onPlay, Modifier.fillMaxWidth(0.44f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    e.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = RsFont.family, fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = c.text),
                )
                BasicText(epMeta(e, current), maxLines = 1, style = TextStyle(fontFamily = RsFont.family, fontSize = 13.5.sp, lineHeight = 18.sp, color = c.textDim), modifier = Modifier.padding(top = 3.dp))
            }
        }
        e.overview?.let {
            BasicText(
                it, maxLines = 3, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = RsFont.family, fontSize = 14.sp, lineHeight = 20.sp, color = c.textDim), modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** Breite einer Folgenkarte: 70 % des Bildschirms, höchstens 320 dp (wie bisher) */
@Composable
fun episodeCardWidth(): Dp {
    if (at.romeserver.nativ.design.Rs.layout.wide) return 352.dp
    val w = at.romeserver.nativ.platform.screenDp().width
    return min(w * 0.7f, 320.dp)
}

/** Reihe der Folgen; beginnt bei der gewünschten Folge (nächste ungesehene bzw. diese Folge) */
@Composable
fun EpisodeShelf(eps: List<EpisodeCard>, start: Int, currentId: String?, onEpisode: (EpisodeCard) -> Unit, onPlay: (EpisodeCard) -> Unit) {
    val w = episodeCardWidth()
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start.coerceIn(0, (eps.size - 1).coerceAtLeast(0)))
    at.romeserver.nativ.design.HoverRow(state, arrowY = w * 9f / 16f / 2) {
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = Rs.layout.pad + 7.dp), horizontalArrangement = Arrangement.spacedBy(if (Rs.layout.wide) 18.dp else 12.dp)) {
            items(eps, key = { it.id }) { e -> EpisodeShelfCard(e, w, e.id == currentId, { onEpisode(e) }, { onPlay(e) }) }
        }
    }
}

/** Platzhalter der Reihe beim Laden: gleiche Maße, nichts springt */
@Composable
fun EpisodeShelfSkeleton() {
    val c = Rs.colors
    val w = episodeCardWidth()
    Row(Modifier.padding(horizontal = Rs.layout.pad + 7.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(if (Rs.layout.wide) 4 else 2) {
            Column(Modifier.width(w)) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface))
                Box(Modifier.padding(top = 13.dp).fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(c.surface))
                Box(Modifier.padding(top = 9.dp).fillMaxWidth(0.4f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.surface))
                Spacer(Modifier.height(44.dp))
            }
        }
    }
}

/**
 * Staffelkopf: Cover (offene Folgen als Zahl, fertig = Haken), „Staffel 1 ⌄“ (öffnet die Staffelwahl), rechts Ansicht
 * (Reihe/Liste) und Zufall; darunter „★ 8.7 · 2006 · 12 Folgen · IMDb“ und die Beschreibung der Staffel.
 */
@Composable
fun SeasonHead(
    season: SeasonRef,
    many: Boolean,
    episodes: Int?,
    view: EpView,
    onPick: () -> Unit,
    onView: () -> Unit,
    onShuffle: () -> Unit,
    onLink: (String) -> Unit,
    /** Staffel als gesehen/ungesehen markieren; null = kein Knopf */
    onPlayed: (() -> Unit)? = null,
    /** Zufall nur aus ungesehenen (Punkt am Zeichen); gedrückt halten wechselt den Modus */
    shuffleUnseen: Boolean = false,
    onShuffleMode: ((Boolean) -> Unit)? = null,
) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    Row(Modifier.fillMaxWidth().padding(horizontal = if (wide) Rs.layout.pad else Rs.layout.pad + 7.dp)) {
        Box(
            Modifier.width(if (wide) 140.dp else 108.dp).aspectRatio(2f / 3f).shadow(10.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(10.dp)).background(c.surface2),
        ) {
            RsImage(season.posterUrl, Modifier.fillMaxSize())
            val open = season.unplayed
            when {
                season.played || open == 0 -> Box(Modifier.align(Alignment.TopStart).padding(5.dp).size(26.dp).clip(CircleShape).background(Played), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, "Gesehen", tint = Color.White, modifier = Modifier.size(17.dp))
                }
                open != null -> Box(
                    Modifier.align(Alignment.TopStart).padding(top = 3.dp, start = 5.dp).heightIn(min = 28.dp).shadow(4.dp, CircleShape).clip(CircleShape)
                        .background(c.accentFill).padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { BasicText("$open", style = TextStyle(fontFamily = RsFont.family, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Rs.colors.onAccent)) }
            }
        }
        Spacer(Modifier.width(if (wide) 28.dp else 15.dp))
        Column(Modifier.weight(1f).padding(top = if (wide) 8.dp else 0.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Titel nimmt den Platz, Ansicht und Zufall sitzen am rechten Rand (wie bisher Zufall/Anfragen)
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).then(if (many) Modifier.clickable(onClick = onPick) else Modifier).padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        season.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = RsFont.family, fontSize = if (wide) 26.sp else 20.5.sp, lineHeight = if (wide) 32.sp else 26.sp, fontWeight = FontWeight.Bold, color = c.text),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (many) Icon(Icons.Rounded.KeyboardArrowDown, "Staffel wählen", tint = c.accentText, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(8.dp))
                if (!wide) {
                    SmallRound(if (view == EpView.REIHE) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.ViewCarousel, if (view == EpView.REIHE) "Als Liste" else "Als Reihe", onView)
                    Spacer(Modifier.width(8.dp))
                }
                Box {
                    var menu by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    SmallRound(Icons.Rounded.Shuffle, if (shuffleUnseen) "Zufällige ungesehene Folge der Staffel" else "Zufällige Folge der Staffel", onShuffle, dot = shuffleUnseen,
                        onLong = onShuffleMode?.let { { menu = true } })
                    if (onShuffleMode != null) ShuffleMenu(menu, shuffleUnseen, { menu = false; onShuffleMode(it) }) { menu = false }
                }
                if (onPlayed != null) {
                    Spacer(Modifier.width(8.dp))
                    // Staffel gesehen: grüner Haken auf grüner Fläche; sonst wie die anderen Knöpfe
                    val done = season.played || season.unplayed == 0
                    val bg = androidx.compose.animation.animateColorAsState(if (done) Played.copy(alpha = 0.24f) else c.button, androidx.compose.animation.core.tween(200), label = "staffel").value
                    Box(Modifier.size(if (Rs.layout.wide) 44.dp else 34.dp).clip(CircleShape).background(bg).rsPressable(onPlayed), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, if (done) "Staffel ungesehen machen" else "Staffel als gesehen markieren", tint = if (done) at.romeserver.nativ.design.WatchedTint else c.accentText, modifier = Modifier.size(19.dp))
                    }
                }
            }
            val parts = buildList {
                season.year?.let { add(it.toString()) }
                (episodes ?: season.count)?.let { add(if (it == 1) "1 Folge" else "$it Folgen") }
            }
            val meta = buildAnnotatedString {
                season.rating?.let { withStyle(SpanStyle(color = Color(0xFFF5C518))) { append("★ ") }; append(fmt1(it)); if (parts.isNotEmpty() || season.imdbUrl != null) append(" · ") }
                append(parts.joinToString(" · "))
                if (season.imdbUrl != null) {
                    if (parts.isNotEmpty()) append(" · ")
                    withStyle(SpanStyle(color = c.accentText, fontWeight = FontWeight.SemiBold)) { append("IMDb") }
                }
            }
            if (meta.isNotEmpty()) {
                BasicText(
                    meta, maxLines = 2, style = TextStyle(fontFamily = RsFont.family, fontSize = 15.5.sp, lineHeight = 20.sp, color = c.textDim),
                    modifier = Modifier.padding(top = 12.dp).then(if (season.imdbUrl != null) Modifier.clickable { onLink(season.imdbUrl) } else Modifier),
                )
            }
            season.overview?.let {
                ExpandableText(
                    it, Modifier.padding(top = 6.dp).widthIn(max = if (wide) 900.dp else Dp.Infinity), lines = 3,
                    style = TextStyle(fontFamily = RsFont.family, fontSize = 15.5.sp, lineHeight = 20.sp, color = c.textDim),
                    linkStyle = TextStyle(fontFamily = RsFont.family, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = c.accentText),
                )
            }
        }
    }
}

@Composable
private fun SmallRound(icon: ImageVector, label: String, onClick: () -> Unit, dot: Boolean = false, onLong: (() -> Unit)? = null) {
    val c = Rs.colors
    val bg = androidx.compose.animation.animateColorAsState(if (dot) at.romeserver.nativ.design.ShuffleUnseenTint.copy(alpha = 0.16f) else c.button, androidx.compose.animation.core.tween(200), label = "fläche").value
    val fg = androidx.compose.animation.animateColorAsState(if (dot) at.romeserver.nativ.design.ShuffleUnseenTint else c.accentText, androidx.compose.animation.core.tween(200), label = "zeichen").value
    Box(Modifier.size(if (Rs.layout.wide) 44.dp else 34.dp).clip(CircleShape).background(bg).rsPressable(null, onLong, onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(if (Rs.layout.wide) 23.dp else 18.dp))
        at.romeserver.nativ.design.ShuffleDot(dot, Modifier.offset(x = 9.dp, y = (-9).dp), 14.dp)
    }
}

/** Staffelwahl als Blatt von unten (wie bisher): Cover, Name, Folgen, offene Folgen; die aktuelle in der Akzentfarbe */
@Composable
fun SeasonSheet(visible: Boolean, seasons: List<SeasonRef>, current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val c = Rs.colors
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(250)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss))
        }
        AnimatedVisibility(
            visible, modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(340, easing = RsMotion.sheet)) { it },
            exit = slideOutVertically(tween(250, easing = RsMotion.exit)) { it },
        ) {
            Column(
                Modifier.sheetBox(560.dp).fillMaxWidth().heightIn(max = 560.dp).clip(at.romeserver.nativ.design.sheetShape(22.dp))
                    .background(c.surface).border(BorderStroke(1.dp, c.border), at.romeserver.nativ.design.sheetShape(22.dp))
                    .clickable(remember { MutableInteractionSource() }, null) {},
            ) {
                Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(38.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(at.romeserver.nativ.design.gripTint(0.28f)))
                }
                RsText("Staffel wählen", TextStyle(fontFamily = RsFont.family, fontSize = 18.sp, fontWeight = FontWeight.Bold), c.text, Modifier.padding(start = 20.dp, bottom = 8.dp))
                LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = bottom + 10.dp)) {
                    itemsIndexed(seasons, key = { _, s -> s.id }) { i, s ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).rsPressable { onPick(i) }.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(40.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(5.dp)).background(c.surface2)) {
                                RsImage(s.posterUrl, Modifier.fillMaxSize())
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                BasicText(s.name, style = TextStyle(fontFamily = RsFont.family, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (i == current) c.accentText else c.text), maxLines = 1)
                                val sub = listOfNotNull(s.count?.let { if (it == 1) "1 Folge" else "$it Folgen" }, s.unplayed?.takeIf { it > 0 }?.let { "$it offen" }, if (s.played) "gesehen" else null)
                                if (sub.isNotEmpty()) BasicText(sub.joinToString(" · "), style = TextStyle(fontFamily = RsFont.family, fontSize = 13.sp, color = c.textDim), modifier = Modifier.padding(top = 1.dp))
                            }
                            if (i == current) Icon(Icons.Rounded.Check, null, tint = c.accentText, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Links zu IMDb, TMDB, TVDB …: runde Knöpfe mit kleinem Markenzeichen vor dem Namen */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkChips(links: List<ExtLink>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    if (links.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        links.forEach { l ->
            Row(
                Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(Color.White.copy(alpha = 0.055f))
                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(17.dp)).rsPressable { onOpen(l.url) }
                    .padding(start = 12.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandMark(l.name)
                Spacer(Modifier.width(8.dp))
                BasicText(l.name, style = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFD9DBE0)))
            }
        }
    }
}

/** kleines Zeichen des Dienstes: IMDb gelbes Schild, TVDB grünes Kästchen, TMDB türkise Kapsel, sonst ein Punkt in seiner Farbe */
@Composable
private fun BrandMark(name: String) {
    val small = TextStyle(fontFamily = RsFont.family, fontSize = 8.sp, lineHeight = 9.sp, fontWeight = FontWeight.Black, color = Color.Black, textAlign = TextAlign.Center)
    when (name) {
        "IMDb" -> Box(Modifier.width(18.dp).height(9.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFF5C518)), contentAlignment = Alignment.Center) {
            BasicText("IMDb", style = small.copy(fontSize = 6.sp, lineHeight = 7.sp))
        }
        "TVDB" -> Box(Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF4B4D53)), contentAlignment = Alignment.Center) {
            BasicText("tv", style = small.copy(fontSize = 9.sp, color = Color(0xFF6CD491)))
        }
        "TMDB" -> Box(Modifier.width(18.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF90CEA1), Color(0xFF01B4E4)))))
        // Seerr: violetter Verlauf wie das Seerr-Zeichen
        "Seerr" -> Box(Modifier.size(12.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF6366F1), Color(0xFFA855F7)))))
        else -> {
            val col = when (name) { "Trakt" -> Color(0xFFED2224); "TVmaze" -> Color(0xFF3C948B); else -> Color.White.copy(alpha = 0.45f) }
            Box(Modifier.size(8.dp).clip(CircleShape).background(col))
        }
    }
}

/** Besetzung wie bisher: große Hochformat-Bilder (160 × 240), Name und „als Rolle“ mittig darunter */
@Composable
fun CastRow(title: String, people: List<PersonCard>, onPerson: (PersonCard) -> Unit) {
    if (people.isEmpty()) return
    val c = Rs.colors
    val w = if (Rs.layout.wide) 190.dp else 160.dp
    Column(Modifier.fillMaxWidth().padding(bottom = 34.dp)) {
        SectionHeader(title)
        val castState = androidx.compose.foundation.lazy.rememberLazyListState()
        at.romeserver.nativ.design.HoverRow(castState, arrowY = w * 0.75f) {
        LazyRow(state = castState, contentPadding = PaddingValues(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(19.dp)) {
            items(people, key = { it.id + (it.role ?: "") }) { p ->
                Column(Modifier.width(w).rsPressable { onPerson(p) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(c.surface2), contentAlignment = Alignment.Center) {
                        if (p.imageUrl != null) RsImage(p.imageUrl, Modifier.fillMaxSize())
                        else Icon(Icons.Rounded.Person, null, tint = c.textDim, modifier = Modifier.size(56.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    BasicText(
                        p.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = RsFont.family, fontSize = 16.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, color = c.text.copy(alpha = 0.78f), textAlign = TextAlign.Center),
                    )
                    p.role?.let {
                        BasicText(
                            if (it == "Regie") it else "als $it", maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, lineHeight = 20.sp, color = c.textDim.copy(alpha = 0.8f), textAlign = TextAlign.Center),
                        )
                    }
                }
            }
        }
        }
    }
}

/** „Alle ›“-artiger Textknopf in der Akzentfarbe */
@Composable
fun AccentLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Rs.colors
    Row(modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(text, style = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.accentText))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.accentText, modifier = Modifier.size(20.dp))
    }
}

/** Index der Folge, mit der die Reihe beginnt: erste angefangene/ungesehene */
fun startIndex(eps: List<EpisodeCard>): Int {
    val i = eps.indexOfFirst { it.progress != null || !it.played }
    return if (i < 0) 0 else i
}

/** Medieninfo auf einen Blick */
@Composable
fun MediaInfoSection(m: at.romeserver.nativ.data.MediaInfo, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        SectionHeader("Medieninfo")
        MediaTable(m.tiles, Modifier.padding(horizontal = Rs.layout.pad))
    }
}

/**
 * Technik der Datei, geordnet in einem Rahmen: Bild, Ton, Untertitel, Datei. Als lose Kacheln sah es aus wie Knöpfe, als
 * fortlaufende Zeile zufällig. Handy: eine Zeile je Bereich; breit: die Bereiche nebeneinander.
 */
@Composable
fun MediaTable(tiles: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val rows = androidx.compose.runtime.remember(tiles) { mediaRows(tiles) }
    if (rows.isEmpty()) return
    val c = Rs.colors
    val shape = RoundedCornerShape(16.dp)
    val label = TextStyle(fontFamily = RsFont.family, fontSize = 13.5.sp, lineHeight = 20.sp, color = c.textDim)
    val value = TextStyle(fontFamily = RsFont.family, fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = c.text)
    // durchscheinend statt fester Fläche: passt so auch auf den Stimmungsgrund der Folgenseite
    val box = Modifier.clip(shape).background(Color.White.copy(alpha = 0.045f)).border(1.dp, Color.White.copy(alpha = 0.07f), shape)
    if (Rs.layout.wide) {
        FlowRow(modifier.then(box).padding(horizontal = 22.dp, vertical = 15.dp), horizontalArrangement = Arrangement.spacedBy(44.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { (k, v) -> Column { BasicText(k, style = label); BasicText(v, style = value, modifier = Modifier.padding(top = 1.dp)) } }
        }
    } else Column(modifier.fillMaxWidth().then(box).padding(horizontal = 16.dp)) {
        rows.forEachIndexed { i, (k, v) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
                BasicText(k, style = label, modifier = Modifier.width(84.dp).alignByBaseline())
                BasicText(v, style = value, modifier = Modifier.weight(1f).alignByBaseline())
            }
        }
    }
}

/** Angaben nach Bereichen; Umbruch nur zwischen den Angaben, nie mitten in einer */
internal fun mediaRows(tiles: List<Pair<String, String>>): List<Pair<String, String>> {
    val m = tiles.toMap()
    fun row(vararg k: String) = k.mapNotNull { m[it] }.joinToString("\u00A0· ") { it.replace(" · ", ", ").replace(' ', '\u00A0') }
    return listOf(
        "Bild" to row("res", "hdr", "video"),
        "Ton" to row("audio", at.romeserver.nativ.data.MediaInfo.LANG),
        "Untertitel" to row(at.romeserver.nativ.data.MediaInfo.SUBS).removePrefix("UT\u00A0"),
        "Datei" to row("size", "rate", at.romeserver.nativ.data.MediaInfo.GROUP, "versions"),
    ).filter { it.second.isNotEmpty() }
}
