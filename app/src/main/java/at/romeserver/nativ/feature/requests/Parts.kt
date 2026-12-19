package at.romeserver.nativ.feature.requests

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.shadow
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
import androidx.compose.material.icons.rounded.Add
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

/** Seerr-Titel vorladen (beim Aufsetzen des Fingers) – kommt aus Root */
val LocalSeerrWarm = androidx.compose.runtime.staticCompositionLocalOf<(String, Int, String?, String?) -> Unit> { { _, _, _, _ -> } }

/** Farbe je Stand (Downloads und Anfragen teilen sich die Bedeutung) */
fun stateColor(s: String, accent: Color): Color = when (s) {
    "verfuegbar", "fertig" -> Color(0xFF4CC38A)
    "teilweise" -> Color(0xFF8FD6A9)
    "laedt" -> accent
    "wartet", "pausiert", "haengt" -> Color(0xFFF0B429)
    "demnaechst", "prueft", "entpackt", "importiert" -> Color(0xFF6CB6FF)
    "abgelehnt", "fehler", "geloescht" -> Color(0xFFE5484D)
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

/** Bewertung kurz („★ 7,3“) – erst ab ein paar Stimmen aussagekräftig */
fun SeerrItem.stars(): String? = bewertung?.takeIf { it > 0 && stimmen >= 15 }?.let { "★ " + String.format(java.util.Locale.GERMAN, "%.1f", it) }

/** Poster eines Seerr-Titels: wie die Poster der Startseite, Stand als Marke oben links, darunter Titel und Jahr */
@Composable
fun SeerrCard(x: SeerrItem, width: Dp, showKind: Boolean = false, note: String? = null, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    Column(Modifier.width(width).rsPressable({ warm(x.art, x.tmdb, x.hinter, x.poster) }, onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) {
            if (x.poster != null) RsImage(x.poster, Modifier.fillMaxSize())
            else RsText(x.titel, Rs.type.cardTitle.copy(fontWeight = FontWeight.Bold), c.textDim, Modifier.align(Alignment.Center).padding(10.dp), maxLines = 4, align = TextAlign.Center)
            if (x.status.isNotEmpty()) StatusMark(x.status, Modifier.align(Alignment.TopStart).padding(7.dp))
        }
        Spacer(Modifier.height(9.dp))
        RsText(x.titel, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.86f), align = TextAlign.Center)
        // Begründung („wie Severance“) statt Jahr – sie sagt mehr, warum die Karte hier steht
        val sub = note ?: listOfNotNull(if (showKind) (if (x.art == "serie") "Serie" else "Film") else null, x.jahr).joinToString(" · ")
        if (sub.isNotEmpty()) RsText(sub, Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, align = TextAlign.Center)
    }
}

/**
 * Rangliste (wie bei Neptune/Netflix): große, nur umrandete Zahl, das Poster schiebt sich ein Stück darüber.
 * Ohne Titel darunter – die Poster sprechen für sich, die Zahl ist das Thema.
 */
@Composable
fun RankCard(rank: Int, x: SeerrItem, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    Row(Modifier.height(186.dp).rsPressable({ warm(x.art, x.tmdb, x.hinter, x.poster) }, onClick), verticalAlignment = Alignment.Bottom) {
        androidx.compose.foundation.text.BasicText(
            "$rank",
            style = androidx.compose.ui.text.TextStyle(
                fontSize = 128.sp, lineHeight = 128.sp, fontWeight = FontWeight.Black, letterSpacing = (-6).sp,
                color = c.text.copy(alpha = 0.55f), drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = 5f),
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            ),
            modifier = Modifier.padding(bottom = 0.dp).offset(y = 14.dp),
        )
        // Poster rückt 22 dp über die Zahl (zählt aber nur mit seiner sichtbaren Breite)
        Box(
            Modifier
                .layout { m, cs ->
                    val p = m.measure(cs)
                    val s = 22.dp.roundToPx()
                    layout(p.width - s, p.height) { p.place(-s, 0) }
                }
                .width(120.dp).aspectRatio(2f / 3f).shadow(8.dp, RsShapes.card, ambientColor = Color.Black, spotColor = Color.Black).clip(RsShapes.card).background(c.surface),
        ) {
            if (x.poster != null) RsImage(x.poster, Modifier.fillMaxSize())
            else RsText(x.titel, Rs.type.cardTitle.copy(fontWeight = FontWeight.Bold), c.textDim, Modifier.align(Alignment.Center).padding(10.dp), maxLines = 4, align = TextAlign.Center)
            if (x.status.isNotEmpty()) StatusMark(x.status, Modifier.align(Alignment.TopStart).padding(7.dp))
        }
    }
}

/** „Demnächst“: Querbild mit Datum oben links (Heute/Morgen/„Fr 26. 12.“), darunter Titel und was kommt */
@Composable
fun UpcomingCard(e: at.romeserver.nativ.data.CalEntry, width: Dp, today: java.time.LocalDate = java.time.LocalDate.now(), onClick: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.width(width).rsPressable(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RsShapes.card).background(c.surface)) {
            RsImage(e.imageUrl, Modifier.fillMaxSize())
            val label = when (e.date) {
                today -> "Heute"
                today.plusDays(1) -> "Morgen"
                else -> e.date.format(java.time.format.DateTimeFormatter.ofPattern("EE d. M.", java.util.Locale.GERMAN)).replace(".,", ",")
            }
            Box(
                Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (e.date == today) c.accentFill else Color.Black.copy(alpha = 0.62f)).padding(horizontal = 9.dp, vertical = 4.dp),
            ) { RsText(label, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold), Color.White) }
        }
        Spacer(Modifier.height(9.dp))
        RsText(e.title, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.9f), maxLines = 1)
        if (e.sub.isNotBlank()) RsText(e.sub, Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, maxLines = 1)
    }
}

/** „vor 3 Tagen“ */
fun ago(t: Long?): String? {
    if (t == null || t <= 0) return null
    val s = (System.currentTimeMillis() - t) / 1000
    return when {
        s < 60 -> "gerade eben"
        s < 3600 -> "vor ${s / 60} Min"
        s < 86400 -> "vor ${s / 3600} Std"
        s < 2 * 86400 -> "gestern"
        s < 30 * 86400 -> "vor ${s / 86400} Tagen"
        else -> java.text.SimpleDateFormat("d. MMM yyyy", java.util.Locale.GERMAN).format(java.util.Date(t))
    }
}

fun dateDe(t: Long): String = java.text.SimpleDateFormat("d. MMMM", java.util.Locale.GERMAN).format(java.util.Date(t))

/** Anfrage als Querkarte (wie bei Seerr): Hintergrundbild, kleines Poster, Stand, darunter Titel und „von … · vor …“ */
@Composable
fun RequestCard(r: RsRequest, width: Dp, showWho: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    Column(Modifier.width(width).rsPressable({ r.tmdb?.let { warm(r.art, it, r.hinter, r.poster) } }, onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RsShapes.card).background(c.surface)) {
            RsImage(r.hinter ?: r.poster, Modifier.fillMaxSize())
            StatusMark(r.status, Modifier.align(Alignment.TopStart).padding(8.dp), text = statusLine(r))
        }
        Spacer(Modifier.height(9.dp))
        RsText(r.titel, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.86f), align = TextAlign.Center)
        val sub = listOfNotNull(if (showWho) r.von.name.ifBlank { null } else null, ago(r.wann)).joinToString(" · ")
        if (sub.isNotEmpty()) RsText(sub, Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, align = TextAlign.Center)
    }
}

/** Text der Marke: „Demnächst · 12. März“ statt nur „Demnächst“ */
fun statusLine(r: RsRequest): String? = when {
    r.status == "demnaechst" && r.erscheint != null -> "Ab " + dateDe(r.erscheint)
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
    Box(
        Modifier.width(width).aspectRatio(16f / 9f).clip(RsShapes.card).background(Color(color)).rsPressable(onClick).padding(16.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        RsText(g.name, Rs.type.sectionTitle.copy(fontSize = 19.sp, lineHeight = 23.sp), Color.White, maxLines = 2)
    }
}

/** Sender/Studio: weißes Logo mittig auf ruhiger Kachel (wie bei Seerr) */
@Composable
fun LogoTile(l: SeerrLogo, width: Dp, onClick: () -> Unit) {
    val c = Rs.colors
    Box(Modifier.width(width).aspectRatio(16f / 9f).clip(RsShapes.card).background(c.surface).rsPressable(onClick), contentAlignment = Alignment.Center) {
        if (l.logo != null) {
            coil3.compose.AsyncImage(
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
        LazyRow(contentPadding = PaddingValues(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            items(list, key = key) { item(it) }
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
            RsText(title, Rs.type.pageTitle, c.text)
            if (caption != null) RsText(caption, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 1.dp))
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
            Icon(icon, label, tint = if (primary) Color.White else c.text, modifier = Modifier.size(20.dp))
            if (label != null) {
                Spacer(Modifier.width(6.dp))
                RsText(label, Rs.type.button.copy(fontSize = 14.sp), if (primary) Color.White else c.text)
            }
        }
        if (badge != null && badge > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 0.dp).size(18.dp).clip(CircleShape).background(c.accentFill).border(2.dp, c.bg, CircleShape),
                contentAlignment = Alignment.Center,
            ) { RsText(if (badge > 9) "9+" else badge.toString(), Rs.type.label.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold), Color.White) }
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
        RsText(title, Rs.type.sectionTitle.copy(fontSize = 18.sp), c.text, Modifier.padding(top = 14.dp), maxLines = 2, align = TextAlign.Center)
        if (text != null) RsText(text, Rs.type.body.copy(fontSize = 14.sp, lineHeight = 20.sp), c.textDim, Modifier.padding(top = 6.dp), maxLines = 5, align = TextAlign.Center)
        if (action != null && onAction != null) {
            Box(Modifier.padding(top = 16.dp).height(40.dp).clip(RoundedCornerShape(20.dp)).background(c.button).rsPressable(onAction).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                RsText(action, Rs.type.button, c.text)
            }
        }
    }
}

/** Platzhalter für eine Reihe (gleiche Maße wie echt – nichts springt) */
@Composable
fun ShelfSkeleton(wide: Boolean = false) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 34.dp)) {
        Box(Modifier.padding(start = 15.dp, bottom = 14.dp).width(150.dp).height(22.dp).clip(RsShapes.small).background(c.surface))
        Row(Modifier.padding(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(19.dp)) {
            repeat(4) {
                val m = if (wide) Modifier.width(240.dp).aspectRatio(16f / 9f) else Modifier.width(142.dp).aspectRatio(2f / 3f)
                Box(m.clip(RsShapes.card).background(c.surface))
            }
        }
    }
}

/** kleines rundes „+“ (anfragen) */
@Composable
fun AddBadge(modifier: Modifier = Modifier) {
    Box(modifier.size(28.dp).clip(CircleShape).background(Rs.colors.accentFill), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Add, "Anfragen", tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/** „Bald da“ (Startseite): angefragtes Poster, Stand als Marke – etwas zurückgenommen, denn abspielen lässt es sich noch nicht */
@Composable
fun SoonCard(r: RsRequest, width: Dp, onClick: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.width(width).rsPressable(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RsShapes.card).background(c.surface)) {
            RsImage(r.poster, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
            StatusMark(r.status, Modifier.align(Alignment.TopStart).padding(7.dp), text = statusLine(r))
        }
        Spacer(Modifier.height(9.dp))
        RsText(r.titel, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.86f), align = TextAlign.Center)
        val sub = listOfNotNull(r.staffeln?.takeIf { it.isNotEmpty() }?.let { seasonsText(it) } ?: r.jahr, ago(r.wann)).joinToString(" · ")
        if (sub.isNotEmpty()) RsText(sub, Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, align = TextAlign.Center)
    }
}
