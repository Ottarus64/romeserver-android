package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.design.Status
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.data.RsRequest
import at.romeserver.nativ.data.SeerrGenre
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrLogo
import at.romeserver.nativ.data.seerrStatusText
import at.romeserver.nativ.design.HeaderCircle
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.SectionHeader
import at.romeserver.nativ.design.rsPressable

/*
 * Bausteine der Anfragen- und Downloadseiten – im selben Stil wie Start und Merkliste: Poster 2:3 mit Titel mittig darunter,
 * Querkarten 16:9, Reihen mit großer Überschrift und „Alle ›“. Der Stand (angefragt, verfügbar …) steht als ruhige Marke
 * mit farbigem Punkt auf dem Bild – Farbe nur als Hinweis, nie als Fläche.
 */

/** Menü eines Seerr-Titels (langes Drücken, Rechtsklick): Anfragen, Details, „Nicht interessiert“ – kommt aus Root */
val LocalSeerrMenu = androidx.compose.runtime.staticCompositionLocalOf<((SeerrItem) -> Unit)?> { null }

/** Seerr-Titel vorladen (beim Aufsetzen des Fingers) – kommt aus Root */
val LocalSeerrWarm = androidx.compose.runtime.staticCompositionLocalOf<(String, Int, String?, String?) -> Unit> { { _, _, _, _ -> } }

/** Farbe je Stand (Downloads und Anfragen teilen sich die Bedeutung) */
fun stateColor(s: String, accent: Color): Color = when (s) {
    "verfuegbar", "fertig" -> Status.good
    "teilweise" -> Color(0xFF8FD6A9)
    "laedt" -> accent
    "wartet", "pausiert", "haengt" -> Status.warn
    "demnaechst", "prueft", "entpackt", "importiert" -> Status.info
    "abgelehnt", "fehler", "geloescht" -> Status.bad
    else -> Color(0xFFA7A9B2)
}

/** Marke auf einem Bild: dunkel durchscheinend, Punkt in der Farbe des Stands */
@Composable
fun StatusMark(status: String, modifier: Modifier = Modifier, text: String? = null) {
    val t = text ?: seerrStatusText(status) ?: return
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.62f)).padding(start = 7.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(stateColor(status, Rs.colors.accentText)))
        Spacer(Modifier.width(5.dp))
        RsText(t, Rs.type.cardSub.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold), Color.White)
    }
}

/** Marke in Listen: getönte Fläche in der Farbe des Stands */
@Composable
fun StatusPill(status: String, modifier: Modifier = Modifier, text: String? = null) {
    val t = text ?: seerrStatusText(status) ?: return
    val col = stateColor(status, Rs.colors.accentText)
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(col.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 4.dp)) {
        RsText(t, Rs.type.cardSub.copy(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold), col)
    }
}

/** IMDb-Wertungen, die schon bekannt sind – kommen aus Root (siehe Scores) */
val LocalScores = androidx.compose.runtime.compositionLocalOf<Map<String, at.romeserver.nativ.data.Score>> { emptyMap() }

/** dieselbe Zahl wie auf der Seite des Titels: IMDb, sonst TMDB (erst ab ein paar Stimmen aussagekräftig) */
fun SeerrItem.score(scores: Map<String, at.romeserver.nativ.data.Score>): Double? = scores[art + tmdb]?.w ?: bewertung?.takeIf { it > 0 && stimmen >= 15 }

/** kurz: „★ 7.3“ – nur wo die Wertung zählt (Bestbewertet); unter den übrigen Postern steht bloß das Jahr */
@Composable
fun SeerrItem.stars(): String? = score(LocalScores.current)?.let { "★ " + String.format(java.util.Locale.US, "%.1f", it) }

/** Poster eines Seerr-Titels: wie die Poster der Startseite, Stand als Marke oben links, darunter Titel und Jahr */
@Composable
fun SeerrCard(x: SeerrItem, width: Dp, showKind: Boolean = false, note: String? = null, badge: String? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    val menu = LocalSeerrMenu.current
    Column(modifier.width(width).rsPressable({ warm(x.art, x.tmdb, x.hinter, x.poster) }, menu?.let { { it(x) } }, onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) {
            if (x.poster != null) RsImage(x.poster, Modifier.fillMaxSize())
            else RsText(x.titel, Rs.type.cardTitle.copy(fontWeight = FontWeight.Bold), c.textDim, Modifier.align(Alignment.Center).padding(10.dp), maxLines = 4, align = TextAlign.Center)
            if (badge != null) Box(
                Modifier.align(Alignment.TopStart).padding(7.dp).clip(RoundedCornerShape(8.dp)).background(c.accentFill).padding(horizontal = 8.dp, vertical = 3.dp),
            ) { RsText(badge, Rs.type.cardSub.copy(fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold), Rs.colors.onAccent) }
            else if (x.status.isNotEmpty()) StatusMark(x.status, Modifier.align(Alignment.TopStart).padding(7.dp))
        }
        Spacer(Modifier.height(9.dp))
        RsText(x.titel, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.86f), align = TextAlign.Center)
        // Begründung („wie Severance“) statt Jahr – sie sagt mehr, warum die Karte hier steht
        val sub = note ?: listOfNotNull(if (showKind) (if (x.art == "serie") "Serie" else "Film") else null, x.jahr).joinToString(" · ")
        if (sub.isNotEmpty()) RsText(sub, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, align = TextAlign.Center)
    }
}

/** „vor 3 Tagen“ */
fun ago(t: Long?): String? {
    if (t == null || t <= 0) return null
    val s = (System.currentTimeMillis() - t) / 1000
    return when {
        s < 60 -> "gerade eben"
        s < 3600 -> "vor ${s / 60} min"
        s < 86400 -> "vor ${s / 3600} h"
        s < 2 * 86400 -> "gestern"
        s < 30 * 86400 -> "vor ${s / 86400} Tagen"
        else -> java.text.SimpleDateFormat("d. MMM yyyy", java.util.Locale.GERMAN).format(java.util.Date(t))
    }
}

fun dateDe(t: Long): String = java.text.SimpleDateFormat("d. MMMM", java.util.Locale.GERMAN).format(java.util.Date(t))

/** Text der Marke: „Demnächst · 12. März“ statt nur „Demnächst“ */
fun statusLine(r: RsRequest): String? = when {
    r.status == "demnaechst" && r.erscheint != null -> "Ab " + dateDe(r.erscheint)
    r.status == "laedt" && (r.prozent ?: 0) >= 100 -> "Wird eingelesen"
    else -> seerrStatusText(r.status)
}

fun seasonsText(s: List<Int>): String = when {
    s.size == 1 -> "Staffel ${s[0]}"
    s.size <= 3 -> "Staffeln " + s.joinToString(", ")
    else -> "${s.size} Staffeln"
}

/** Genre: große ruhige Farbkachel nur mit dem Namen (wie Stöbern in der Suche) */
@Composable
fun GenreTile(g: SeerrGenre, width: Dp, color: Long = 0xFF3C5A78, onClick: () -> Unit) {
    Box(Modifier.width(width).aspectRatio(16f / 9f).clip(RsShapes.card).rsPressable(onClick)) {
        GenrePic(g, color, Modifier.fillMaxSize())
        RsText(
            g.name, Rs.type.sectionTitle.copy(fontSize = 19.sp, lineHeight = 23.sp, letterSpacing = 0.2.sp), Color.White,
            Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 14.dp), maxLines = 2,
        )
    }
}

/** Szene aus dem Genre in Graustufen, darüber die Farbe – links kräftig (Schrift lesbar), rechts lässt sie das Bild durch */
@Composable
internal fun GenrePic(g: SeerrGenre, color: Long, modifier: Modifier) {
    val tint = Color(color)
    val gray = androidx.compose.runtime.remember { androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }) }
    Box(modifier.background(tint)) {
        if (g.bild != null) coil3.compose.AsyncImage(filterQuality = at.romeserver.nativ.design.imageQuality(),
            model = g.bild, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, colorFilter = gray,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.9f },
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to tint.copy(alpha = 0.96f), 0.55f to tint.copy(alpha = 0.78f), 1f to tint.copy(alpha = 0.42f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.28f))))
    }
}

/** Sender/Studio: weißes Logo mittig auf ruhiger Kachel (wie bei Seerr) */
@Composable
fun LogoTile(l: SeerrLogo, width: Dp, onClick: () -> Unit) {
    val c = Rs.colors
    Box(Modifier.width(width).aspectRatio(16f / 9f).clip(RsShapes.card).background(c.surface).rsPressable(onClick), contentAlignment = Alignment.Center) {
        if (l.logo != null) {
            coil3.compose.AsyncImage(filterQuality = at.romeserver.nativ.design.imageQuality(),
                model = l.logo, contentDescription = l.name, contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(horizontal = 34.dp, vertical = 30.dp),
            )
        } else RsText(l.name, Rs.type.sectionTitle.copy(fontSize = 18.sp), c.text, align = TextAlign.Center)
    }
}

/** Reihe mit Überschrift (wie MediaRow), beliebiger Inhalt je Eintrag */
@Composable
fun <T> Shelf(title: String, list: List<T>, key: (T) -> Any, caption: String? = null, onAll: (() -> Unit)? = null, gap: Dp = 19.dp, item: @Composable (T) -> Unit) {
    if (list.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(bottom = 34.dp)) {
        SectionHeader(title, caption = caption, onAll = onAll)
        val row = at.romeserver.nativ.design.rowListState()
        at.romeserver.nativ.design.HoverRow(row) {
            LazyRow(state = row, contentPadding = PaddingValues(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(gap)) {
                items(list.distinctBy(key), key = key) { item(it) }
            }
        }
    }
}

/** Kopf einer Unterseite: Zurück, großer Titel, kleine Angabe darunter, rechts Platz für Knöpfe */
@Composable
fun PageHead(title: String, caption: String?, back: (() -> Unit)?, modifier: Modifier = Modifier, end: @Composable () -> Unit = {}) {
    val c = Rs.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) {
            HeaderCircle(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            // im Seitenfenster der Einstellungen so groß wie die Titel der übrigen Bereiche
            val pane = at.romeserver.nativ.design.LocalPane.current != null
            RsText(title, if (pane) Rs.type.sectionTitle.copy(fontSize = 24.sp, lineHeight = 30.sp) else Rs.type.pageTitle, c.text, if (pane && back == null) Modifier.padding(start = 6.dp) else Modifier)
            if (caption != null && !(pane && back == null)) RsText(caption, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 1.dp))
        }
        end()
    }
}

/** Knopf mit Zeichen und Wort (Downloads, Kalender, NZB …) – wie die Werkzeuge der bisherigen Anfragen-Seite */
@Composable
fun ToolPill(icon: ImageVector, label: String?, modifier: Modifier = Modifier, primary: Boolean = false, badge: Int? = null, onClick: () -> Unit) {
    val c = Rs.colors
    Box(modifier) {
        Row(
            Modifier.height(38.dp).clip(RoundedCornerShape(19.dp)).background(if (primary) c.accentFill else c.button).rsPressable(onClick)
                .padding(start = if (label == null) 9.dp else 11.dp, end = if (label == null) 9.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, label, tint = if (primary) Rs.colors.onAccent else c.text, modifier = Modifier.size(20.dp))
            if (label != null) {
                Spacer(Modifier.width(6.dp))
                RsText(label, Rs.type.button.copy(fontSize = 14.sp), if (primary) Rs.colors.onAccent else c.text)
            }
        }
        if (badge != null && badge > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 0.dp).size(18.dp).clip(CircleShape).background(c.accentFill).border(2.dp, c.bg, CircleShape),
                contentAlignment = Alignment.Center,
            ) { RsText(if (badge > 9) "9+" else badge.toString(), Rs.type.label.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold), Rs.colors.onAccent) }
        }
    }
}

/** Hinweis ohne Daten: Zeichen, Satz, darunter Knopf (Vermittler weg, Seerr nicht verbunden, nichts gefunden …) */
@Composable
fun EmptyNote(icon: ImageVector = Icons.Rounded.CloudOff, title: String, text: String?, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    val c = Rs.colors
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.textDim, modifier = Modifier.size(28.dp))
        }
        RsText(title, Rs.type.groupTitle, c.text, Modifier.padding(top = 14.dp), maxLines = 2, align = TextAlign.Center)
        if (text != null) RsText(text, Rs.type.body.copy(fontSize = 14.sp, lineHeight = 20.sp), c.textDim, Modifier.padding(top = 6.dp), maxLines = 5, align = TextAlign.Center)
        if (action != null && onAction != null) {
            Box(Modifier.padding(top = 16.dp).height(40.dp).clip(RoundedCornerShape(20.dp)).background(c.button).rsPressable(onAction).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                RsText(action, Rs.type.button, c.text)
            }
        }
    }
}

/** Ladestand auf dem Bild: Zahl und Balken am unteren Rand, wie der Fortschritt auf den anderen Karten */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.LoadMark(part: Float) {
    val pct = Math.round(part * 100).coerceIn(0, 99)
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))))
    val p by androidx.compose.animation.core.animateFloatAsState(pct / 100f, androidx.compose.animation.core.tween(600), label = "laden")
    RsText("$pct %", Rs.type.button.copy(fontSize = 17.sp), Color.White, Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 11.dp))
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.22f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(Rs.colors.accentFill))
    }
}

/** Poster auf der Startseite, das sich noch nicht abspielen lässt: etwas zurückgenommen, mit Marke (Termin, Stand) und Ladebalken */
@Composable
fun PosterMark(title: String, sub: String?, poster: String?, width: Dp, status: String, mark: String?, progress: Float? = null, dim: Boolean = true, onClick: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.width(width).rsPressable(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) {
            RsImage(poster, Modifier.fillMaxSize())
            if (dim) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
            if (mark != null) StatusMark(status, Modifier.align(Alignment.TopStart).padding(7.dp), text = mark)
            progress?.let { LoadMark(it) }
        }
        Spacer(Modifier.height(9.dp))
        RsText(title, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.86f), align = TextAlign.Center)
        if (!sub.isNullOrEmpty()) RsText(sub, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, align = TextAlign.Center)
    }
}


// ---------------------------------------------------------------------------------------------------------------------
// Anfragen-Seite: Kapitelköpfe, der Weg einer Anfrage, „Neu für dich da“

/** Kapitelkopf: die Überschrift, höchstens ein kurzer Satz dazu (am Rechner daneben, am Handy darunter), rechts ein Verweis */
@Composable
fun ChapterHeader(title: String, modifier: Modifier = Modifier, caption: String? = null, onAll: (() -> Unit)? = null, allLabel: String = "Alle", end: @Composable () -> Unit = {}) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    Row(modifier.fillMaxWidth().padding(start = Rs.layout.pad, end = Rs.layout.pad, bottom = if (wide) 16.dp else 13.dp), verticalAlignment = if (wide || caption == null) Alignment.CenterVertically else Alignment.Top) {
        if (wide) Row(Modifier.weight(1f)) {
            RsText(title, Rs.type.sectionTitle, c.text, Modifier.alignByBaseline(), maxLines = 1)
            caption?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 15.sp, lineHeight = 20.sp), c.textDim, Modifier.padding(start = 14.dp).alignByBaseline(), maxLines = 1) }
        } else Column(Modifier.weight(1f)) {
            RsText(title, Rs.type.sectionTitle, c.text, maxLines = 1)
            caption?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 1) }
        }
        if (onAll != null) RsText(allLabel, Rs.type.cardTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), c.accentText,
            // Schrift schließt mit dem Rand ab, die Fläche zum Antippen ragt etwas darüber hinaus
            Modifier.offset(x = 8.dp).clip(RoundedCornerShape(8.dp)).rsPressable(onAll).padding(horizontal = 8.dp, vertical = 6.dp), maxLines = 1)
        end()
    }
}

/** Station einer Anfrage: 0 angefragt (wartet) · 1 genehmigt · 2 lädt · 3 da; -1 = abgelehnt/Fehler */
fun journeyStage(status: String): Int = when (status) {
    "wartet" -> 0
    "genehmigt", "demnaechst" -> 1
    "laedt" -> 2
    "teilweise", "verfuegbar" -> 3
    else -> -1
}

/** was gerade passiert, in einem Satz */
fun journeyText(r: RsRequest, pct: Double?, eta: Long?): String = when (r.status) {
    "wartet" -> "Wartet auf Genehmigung"
    "genehmigt" -> "Genehmigt, wird gesucht"
    "demnaechst" -> r.erscheint?.let { "Erscheint am " + dateDe(it) } ?: "Genehmigt, erscheint bald"
    "laedt" -> listOfNotNull("Wird geladen", pct?.let { "${it.toInt()} %" }, eta?.takeIf { it > 0 }?.let { etaText(it) }).joinToString(" · ")
    "teilweise" -> "Teilweise da"
    "verfuegbar" -> "In deiner Bibliothek"
    else -> r.statusText.ifEmpty { seerrStatusText(r.status) ?: "" }
}

/**
 * Bitte um ein paar Lieblingstitel (solange noch keine gewählt sind): drei Poster aus der Bibliothek leicht gefächert,
 * kurzer Satz, ein Knopf. Ruhig, eine Karte – keine Pflicht.
 */
@Composable
fun TastePrompt(posters: List<String>, onPick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Rs.colors
    Row(
        modifier.fillMaxWidth().padding(horizontal = Rs.layout.pad).clip(RoundedCornerShape(20.dp)).background(c.surface).rsPressable(onPick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (posters.isNotEmpty()) Box(Modifier.width(92.dp).height(92.dp)) {
            posters.take(3).forEachIndexed { i, p ->
                Box(
                    Modifier.align(Alignment.CenterStart).padding(start = (i * 22).dp).width(50.dp).aspectRatio(2f / 3f)
                        .graphicsLayer { rotationZ = (i - 1) * 7f }.clip(RoundedCornerShape(7.dp)).background(c.surface2),
                ) { RsImage(p, Modifier.fillMaxSize()) }
            }
        }
        if (posters.isNotEmpty()) Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            RsText("Was gefällt dir?", Rs.type.button.copy(fontSize = 17.sp, lineHeight = 21.sp), c.text)
            RsText("Wähle ein paar Titel aus deiner Bibliothek, die dir gefallen.", Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 3.dp), maxLines = 3)
            RsText("Auswählen", Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), c.accentText, Modifier.padding(top = 8.dp))
        }
    }
}

