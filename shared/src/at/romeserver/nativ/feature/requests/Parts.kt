package at.romeserver.nativ.feature.requests

import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import at.romeserver.nativ.design.Status
import at.romeserver.nativ.design.RsFont
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.Check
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

/** Bewertung kurz („★ 7,3“) – erst ab ein paar Stimmen aussagekräftig */
fun SeerrItem.stars(): String? = bewertung?.takeIf { it > 0 && stimmen >= 15 }?.let { "★ " + String.format(java.util.Locale.US, "%.1f", it) }

/** Poster eines Seerr-Titels: wie die Poster der Startseite, Stand als Marke oben links, darunter Titel und Jahr */
@Composable
fun SeerrCard(x: SeerrItem, width: Dp, showKind: Boolean = false, note: String? = null, badge: String? = null, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    Column(Modifier.width(width).rsPressable({ warm(x.art, x.tmdb, x.hinter, x.poster) }, onClick), horizontalAlignment = Alignment.CenterHorizontally) {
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

/**
 * Rangliste (wie bei Neptune/Netflix): große, nur umrandete Zahl, das Poster schiebt sich ein Stück darüber.
 * Ohne Titel darunter – die Poster sprechen für sich, die Zahl ist das Thema.
 */
@Composable
fun RankCard(rank: Int, x: SeerrItem, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    // die Zahl steigt beim ersten Erscheinen leicht auf (gestaffelt nach Platz) – nur einmal, nicht bei jedem Scrollen
    val shown = androidx.compose.runtime.saveable.rememberSaveable(x.art + x.tmdb) { androidx.compose.runtime.mutableStateOf(false) }
    val k by androidx.compose.animation.core.animateFloatAsState(
        if (shown.value) 1f else 0f, androidx.compose.animation.core.tween(520, delayMillis = (rank - 1).coerceAtMost(4) * 70, easing = at.romeserver.nativ.design.RsMotion.standard), label = "zahl",
    )
    androidx.compose.runtime.LaunchedEffect(Unit) { shown.value = true }
    Row(Modifier.height(186.dp).rsPressable({ warm(x.art, x.tmdb, x.hinter, x.poster) }, onClick), verticalAlignment = Alignment.Bottom) {
        androidx.compose.foundation.text.BasicText(
            "$rank",
            style = androidx.compose.ui.text.TextStyle(
                fontFamily = RsFont.family,
                fontSize = 128.sp, lineHeight = 128.sp, fontWeight = FontWeight.Black, letterSpacing = (-6).sp,
                color = c.text.copy(alpha = 0.55f), drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = 5f),
            ),
            modifier = Modifier.offset(y = 14.dp).graphicsLayer { alpha = k; translationY = (1f - k) * 28.dp.toPx() },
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
            ) { RsText(label, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold), if (e.date == today) c.onAccent else Color.White) }
        }
        Spacer(Modifier.height(9.dp))
        RsText(e.title, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.9f), maxLines = 1)
        if (e.sub.isNotBlank()) RsText(e.sub, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, maxLines = 1)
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

/** Anfrage als Querkarte (wie bei Seerr): Hintergrundbild, kleines Poster, Stand, darunter Titel und „von … · vor …“ */
@Composable
fun RequestCard(r: RsRequest, width: Dp, showWho: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    Column(Modifier.width(width).rsPressable({ r.tmdb?.let { warm(r.art, it, r.hinter, r.poster) } }, onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RsShapes.card).background(c.surface)) {
            RsImage(r.hinter ?: r.poster, Modifier.fillMaxSize())
            StatusMark(r.status, Modifier.align(Alignment.TopStart).padding(8.dp), text = statusLine(r))
            LoadMark(r)
        }
        Spacer(Modifier.height(9.dp))
        RsText(r.titel, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.86f), align = TextAlign.Center)
        val sub = listOfNotNull(if (showWho) r.von.name.ifBlank { null } else null, ago(r.wann)).joinToString(" · ")
        if (sub.isNotEmpty()) RsText(sub, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, align = TextAlign.Center)
    }
}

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
    val tint = Color(color)
    val gray = androidx.compose.runtime.remember { androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }) }
    Box(Modifier.width(width).aspectRatio(16f / 9f).clip(RsShapes.card).background(tint).rsPressable(onClick)) {
        // Szene aus dem Genre in Graustufen, darüber die Farbe – links kräftig (Schrift lesbar), rechts lässt sie das Bild durch
        if (g.bild != null) coil3.compose.AsyncImage(filterQuality = at.romeserver.nativ.design.imageQuality(),
            model = g.bild, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, colorFilter = gray,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.9f },
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to tint.copy(alpha = 0.96f), 0.55f to tint.copy(alpha = 0.78f), 1f to tint.copy(alpha = 0.42f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.28f))))
        RsText(
            g.name, Rs.type.sectionTitle.copy(fontSize = 19.sp, lineHeight = 23.sp, letterSpacing = 0.2.sp), Color.White,
            Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 14.dp), maxLines = 2,
        )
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
        Icon(Icons.Rounded.Add, "Anfragen", tint = Rs.colors.onAccent, modifier = Modifier.size(18.dp))
    }
}

/** Ladestand auf dem Bild: Zahl und Balken am unteren Rand, wie der Fortschritt auf den anderen Karten */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.LoadMark(r: RsRequest) {
    val pct = r.prozent ?: return
    if (r.status != "laedt") return
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))))
    val p by androidx.compose.animation.core.animateFloatAsState(pct / 100f, androidx.compose.animation.core.tween(600), label = "laden")
    RsText("$pct %", Rs.type.button.copy(fontSize = 17.sp), Color.White, Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 11.dp))
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.22f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.02f, 1f)).background(Rs.colors.accentFill))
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
            LoadMark(r)
        }
        Spacer(Modifier.height(9.dp))
        RsText(r.titel, Rs.type.cardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium), c.text.copy(alpha = 0.86f), align = TextAlign.Center)
        val sub = listOfNotNull(r.staffeln?.takeIf { it.isNotEmpty() }?.let { seasonsText(it) } ?: r.jahr, ago(r.wann)).joinToString(" · ")
        if (sub.isNotEmpty()) RsText(sub, Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, align = TextAlign.Center)
    }
}


// ---------------------------------------------------------------------------------------------------------------------
// Anfragen-Seite: Kapitelköpfe, der Weg einer Anfrage, „Neu für dich da“

/** Kapitelkopf: die Überschrift, darunter höchstens ein kurzer Satz, rechts „Alle“ */
@Composable
fun ChapterHeader(title: String, modifier: Modifier = Modifier, caption: String? = null, onAll: (() -> Unit)? = null, allLabel: String = "Alle", end: @Composable () -> Unit = {}) {
    val c = Rs.colors
    Row(modifier.fillMaxWidth().padding(start = Rs.layout.pad, end = Rs.layout.pad, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            RsText(title, Rs.type.sectionTitle, c.text, maxLines = 1)
            caption?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, maxLines = 1) }
        }
        if (onAll != null) Row(Modifier.padding(bottom = 3.dp).clip(RoundedCornerShape(8.dp)).rsPressable(onAll).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            RsText(allLabel, Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), c.accentText)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.accentText, modifier = Modifier.size(20.dp))
        }
        end()
    }
}

/** Reihe mit Kapitelkopf */
@Composable
fun <T> Chapter(title: String, list: List<T>, key: (T) -> Any, caption: String? = null, onAll: (() -> Unit)? = null, allLabel: String = "Alle", gap: Dp = 19.dp, item: @Composable (T) -> Unit) {
    if (list.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(bottom = 36.dp)) {
        ChapterHeader(title, caption = caption, onAll = onAll, allLabel = allLabel)
        val row = at.romeserver.nativ.design.rowListState()
        at.romeserver.nativ.design.HoverRow(row) {
            androidx.compose.foundation.lazy.LazyRow(state = row, contentPadding = PaddingValues(horizontal = Rs.layout.pad), horizontalArrangement = Arrangement.spacedBy(gap)) {
                items(list.distinctBy(key), key = key) { item(it) }
            }
        }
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
 * Eine eigene Anfrage: Bild mit Titel, darunter in einer Zeile, wo sie steht (farbiger Punkt + Satz). Beim Laden läuft
 * am unteren Bildrand eine dünne Leiste mit dem echten Fortschritt. Antippen öffnet die Seerr-Seite (Staffeln verwalten).
 */
@Composable
fun JourneyCard(r: RsRequest, width: Dp, showWho: Boolean, pct: Double?, eta: Long?, onClick: () -> Unit) {
    val c = Rs.colors
    val warm = LocalSeerrWarm.current
    val green = Status.good
    val dot = when (r.status) {
        "verfuegbar", "teilweise" -> green
        "laedt", "genehmigt", "demnaechst" -> c.accentFill
        "wartet" -> Status.warn
        else -> stateColor(r.status, c.accentText)
    }
    Column(Modifier.width(width).clip(RsShapes.card).background(c.surface).rsPressable({ r.tmdb?.let { warm(r.art, it, r.hinter, r.poster) } }, onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 8.6f).background(c.surface2)) {
            RsImage(r.hinter ?: r.poster, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                RsText(r.titel, Rs.type.button.copy(fontSize = 17.sp, lineHeight = 20.sp), Color.White, maxLines = 1)
                val sub = listOfNotNull(if (showWho) r.von.name.ifBlank { null } else null, r.staffeln?.takeIf { it.isNotEmpty() }?.let { seasonsText(it) } ?: r.jahr, ago(r.wann)).joinToString(" · ")
                if (sub.isNotEmpty()) RsText(sub, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 16.sp), Color.White.copy(alpha = 0.75f), maxLines = 1)
            }
            if (r.status == "laedt") {
                val fill by androidx.compose.animation.core.animateFloatAsState(((pct ?: 0.0) / 100).toFloat().coerceIn(0f, 1f), androidx.compose.animation.core.tween(600), label = "fill")
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(c.accentFill))
                }
            }
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(8.dp))
            RsText(journeyText(r, pct, eta), Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold), c.text.copy(alpha = 0.88f), maxLines = 1)
        }
    }
}


/**
 * „Neu für dich da“: eine angefragte Sache ist angekommen – breit, mit Bild, grünem Etikett und „Jetzt ansehen“.
 * Verschwindet, sobald man sie öffnet oder wegtippt.
 */
@Composable
fun ArrivedCard(r: RsRequest, onPlay: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val c = Rs.colors
    val green = Status.good
    // breit: Rand wie die Reihen, flacher und höchstens so breit wie eine Lese-Spalte
    Box(modifier.padding(horizontal = if (Rs.layout.wide) 0.dp else Rs.layout.pad).widthIn(max = if (Rs.layout.wide) 900.dp else androidx.compose.ui.unit.Dp.Infinity).fillMaxWidth().aspectRatio(if (Rs.layout.wide) 16f / 5.6f else 16f / 7.4f).clip(RoundedCornerShape(20.dp)).background(c.surface).rsPressable(onPlay)) {
        RsImage(r.hinter ?: r.poster, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.82f), 0.65f to Color.Black.copy(alpha = 0.25f), 1f to Color.Transparent)))
        Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 90.dp)) {
            Row(Modifier.clip(RoundedCornerShape(50)).background(green.copy(alpha = 0.22f)).padding(horizontal = 9.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(green))
                Spacer(Modifier.width(6.dp))
                RsText("NEU DA", Rs.type.cardSub.copy(fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold), green)
            }
            RsText(r.titel, Rs.type.sectionTitle.copy(fontSize = 22.sp, lineHeight = 26.sp), Color.White, Modifier.padding(top = 8.dp), maxLines = 2)
            RsText(if (r.status == "teilweise") "Teilweise da" else "Deine Anfrage ist da", Rs.type.cardSub.copy(fontSize = 13.sp), Color.White.copy(alpha = 0.78f), maxLines = 1)
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).size(56.dp).shadow(10.dp, CircleShape).clip(CircleShape).background(green), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Zur Seite in der Bibliothek", tint = Color.White, modifier = Modifier.size(34.dp))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).rsPressable(onDismiss), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "Ausblenden", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(17.dp))
        }
    }
}

/**
 * Eine Filmreihe, der etwas fehlt: Bild mit Name und „3 von 5 da“, darunter alle Teile der Reihe nach als kleine Poster –
 * Vorhandenes hell mit grünem Haken, Angefragtes halb, Fehlendes blass mit „+“. Antippen öffnet die Reihe (dort anfragen).
 */
@Composable
fun SeriesGapCard(r: LibraryGaps.Reihe, width: Dp, onClick: () -> Unit) {
    val c = Rs.colors
    val green = Status.good
    val miss = r.missing.size
    Column(Modifier.width(width).clip(RsShapes.card).background(c.surface).rsPressable(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 7.6f).background(c.surface2)) {
            RsImage(r.hinter ?: r.poster, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                RsText(r.name, Rs.type.button.copy(fontSize = 17.sp, lineHeight = 20.sp), Color.White, maxLines = 1)
                RsText("${r.have} von ${r.teile.size} in deiner Bibliothek", Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 16.sp), Color.White.copy(alpha = 0.75f), maxLines = 1)
            }
            Box(Modifier.align(Alignment.TopEnd).padding(9.dp).clip(RoundedCornerShape(50)).background(c.accentFill).padding(horizontal = 9.dp, vertical = 3.dp)) {
                RsText(if (miss == 1) "1 fehlt" else "$miss fehlen", Rs.type.cardSub.copy(fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold), Rs.colors.onAccent)
            }
        }
        // alle Teile in Reihenfolge; passen nicht alle hin, zählt „+n“ den Rest
        val n = 6
        val shown = if (r.teile.size > n) r.teile.take(n - 1) else r.teile
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            shown.forEach { t ->
                val have = t.jf != null || t.status == "verfuegbar"
                val asked = !have && t.status.isNotEmpty()
                Box(Modifier.weight(1f).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)).background(c.surface2)) {
                    RsImage(t.poster, Modifier.fillMaxSize().graphicsLayer { alpha = when { have -> 1f; asked -> 0.6f; else -> 0.3f } })
                    if (have) Box(Modifier.align(Alignment.BottomEnd).padding(3.dp).size(15.dp).clip(CircleShape).background(green), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(11.dp))
                    } else if (!asked) Icon(Icons.Rounded.Add, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.align(Alignment.Center).size(20.dp))
                }
            }
            if (r.teile.size > n) Box(Modifier.weight(1f).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)).background(c.surface2), contentAlignment = Alignment.Center) {
                RsText("+${r.teile.size - shown.size}", Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), c.textDim)
            }
            // weniger Teile als Platz: Rest leer lassen, damit alle Karten gleich groß sind
            repeat((n - shown.size - if (r.teile.size > n) 1 else 0).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        }
    }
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
        Box(Modifier.width(92.dp).height(92.dp)) {
            posters.take(3).forEachIndexed { i, p ->
                Box(
                    Modifier.align(Alignment.CenterStart).padding(start = (i * 22).dp).width(50.dp).aspectRatio(2f / 3f)
                        .graphicsLayer { rotationZ = (i - 1) * 7f }.clip(RoundedCornerShape(7.dp)).background(c.surface2),
                ) { RsImage(p, Modifier.fillMaxSize()) }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            RsText("Was gefällt dir?", Rs.type.button.copy(fontSize = 17.sp, lineHeight = 21.sp), c.text)
            RsText("Wähle ein paar Titel aus deiner Bibliothek, die dir gefallen.", Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 3.dp), maxLines = 3)
            RsText("Auswählen", Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), c.accentText, Modifier.padding(top = 8.dp))
        }
    }
}

