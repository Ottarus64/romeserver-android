package at.romeserver.nativ.design

import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.layout
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.data.Meta
import at.romeserver.nativ.data.PersonCard
import java.util.Locale

/** Infozeile: ★ 7,8 · 🍅 92 % · 2020 · FSK 12 – wie im Web (Spotlight und Detailseite) */
@Composable
fun MetaRow(meta: List<Meta>, modifier: Modifier = Modifier, color: Color = Rs.colors.text, center: Boolean = false, size: Float = 15f) {
    val st = TextStyle(fontFamily = RsFont.family, fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = color)
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(14.dp, if (center) Alignment.CenterHorizontally else Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        meta.forEach { m ->
            when (m) {
                is Meta.Stars -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Star, null, tint = Color(0xFFF5C518), modifier = Modifier.size((size + 2).dp))
                    Spacer(Modifier.width(4.dp))
                    BasicText(String.format(Locale.US, "%.1f", m.value), style = st)
                }
                is Meta.Critics -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size((size - 2).dp).clip(CircleShape).background(if (m.percent >= 60) Color(0xFFFA320A) else Color(0xFF0AC855)))
                    Spacer(Modifier.width(5.dp))
                    BasicText("${m.percent} %", style = st)
                }
                is Meta.Text -> BasicText(m.text, style = st, maxLines = 1)
                is Meta.Badge -> BasicText(
                    m.text,
                    style = st.copy(fontSize = (size - 1.5f).sp),
                    maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 7.dp, vertical = 1.dp),
                )
            }
        }
    }
}

/** Runder Knopf (Gesehen, Merkliste …) – dunkle, leicht durchscheinende Fläche */
@Composable
fun CircleButton(
    icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 46.dp, active: Boolean = false, tint: Color? = null,
    /** kleiner Punkt in der Akzentfarbe oben rechts am Zeichen (z. B. Zufall nur aus Ungesehenem – wie der Ungesehen-Punkt) */
    dot: Boolean = false,
    onLong: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val c = Rs.colors
    // mit eigener Farbe (Gesehen grün, Merkliste gold): das Zeichen trägt sie immer, an = zarte Fläche in derselben Farbe
    val bg by androidx.compose.animation.animateColorAsState(
        when { dot -> ShuffleUnseenTint.copy(alpha = 0.16f); active -> (tint ?: c.accent).copy(alpha = 0.22f); else -> c.button },
        androidx.compose.animation.core.tween(200), label = "fläche",
    )
    val fg by androidx.compose.animation.animateColorAsState(
        if (dot) ShuffleUnseenTint else tint ?: if (active) c.accentText else c.text, androidx.compose.animation.core.tween(200), label = "zeichen",
    )
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .rsPressable(null, onLong, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(size * 0.48f))
        ShuffleDot(dot, Modifier.align(Alignment.Center).offset(x = size * 0.22f, y = -size * 0.22f), size * 0.36f)
    }
}

/** Gesehen: Fläche der Haken auf Postern und Folgen */
val WatchedFill = Color(0xFF1FA374)
/** Gesehen: Farbe des Hakens auf dunklen Knöpfen (etwas heller, damit er auf dem Grau leuchtet) */
val WatchedTint = Color(0xFF34C77B)
/** Merkliste: immer dieselbe warme Farbe */
val WatchlistTint = Color(0xFFF2B544)

/** Großer Abspielen-Knopf in der Akzentfarbe, mit Beschriftung (Abspielen / Fortsetzen) */
@Composable
fun PlayButton(text: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Rs.colors
    Row(
        modifier
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(c.accentFill)
            .rsPressable(onClick)
            .padding(start = 16.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Rs.colors.onAccent, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(6.dp))
        RsText(text, Rs.type.button, Rs.colors.onAccent)
    }
}

/** Unterkante des zugeklappten Textes – danach richtet [at.romeserver.nativ.feature.detail.FitHero] die Bildhöhe */
val TextEnd = androidx.compose.ui.layout.HorizontalAlignmentLine(::minOf)

/** Text mit „Mehr anzeigen“: gleitet weich auf statt zu springen */
@Composable
fun ExpandableText(
    text: String,
    modifier: Modifier = Modifier,
    lines: Int = 4,
    style: TextStyle = Rs.type.body.copy(color = Rs.colors.text.copy(alpha = 0.9f)),
    linkStyle: TextStyle = Rs.type.cardSub.copy(fontWeight = FontWeight.SemiBold, color = Rs.colors.textDim),
    /** schon vorher ausgemessen, ob der Text länger ist – dann steht „Mehr anzeigen“ vom ersten Bild an da */
    long: Boolean = false,
) {
    var open by rememberSaveable(text) { mutableStateOf(false) }
    var overflow by rememberSaveable(text) { mutableStateOf(long) }
    val c = Rs.colors
    // zugeklappt meldet der Text sein Ende (TextEnd) – innerhalb der Animation, also sofort die endgültige Höhe
    val end = if (open) Modifier else Modifier.layout { m, k -> val p = m.measure(k); layout(p.width, p.height, mapOf(TextEnd to p.height)) { p.place(0, 0) } }
    Column(modifier.animateContentSize(tween(260, easing = RsMotion.standard)).then(end)) {
        BasicText(
            text,
            style = style,
            maxLines = if (open) Int.MAX_VALUE else lines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open) overflow = it.hasVisualOverflow },
            modifier = Modifier.clickable(enabled = overflow || open) { open = !open },
        )
        if (overflow || open) {
            BasicText(if (open) "Weniger anzeigen" else "Mehr anzeigen", style = linkStyle,
                modifier = Modifier.padding(top = 8.dp).clickable { open = !open })
        }
    }
}

/** Auswahl-Chip (Staffeln, Filter) – gewählt in der getönten Akzentfarbe wie die Pille der Leiste */
@Composable
fun Chip(
    text: String, selected: Boolean, modifier: Modifier = Modifier,
    /** auf einer Karte: etwas hellere Fläche, sonst verschwindet die Kapsel darin */
    onCard: Boolean = false,
    onClick: () -> Unit,
) {
    val c = Rs.colors
    Box(
        modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) c.accent.copy(alpha = 0.17f) else if (onCard) c.button else c.surface)
            .border(1.dp, if (selected) c.accent.copy(alpha = 0.45f) else Color.Transparent, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        RsText(text, Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), if (selected) c.accentText else c.text)
    }
}

@Composable
fun PeopleRow(title: String, people: List<PersonCard>, onPerson: (PersonCard) -> Unit) {
    if (people.isEmpty()) return
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        SectionHeader(title)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(people.distinctBy { it.id + (it.role ?: "") }, key = { it.id + (it.role ?: "") }) { p ->
                Column(Modifier.width(88.dp).rsPressable { onPerson(p) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(84.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                        if (p.imageUrl != null) RsImage(p.imageUrl, Modifier.fillMaxSize())
                        else Icon(Icons.Rounded.Person, null, tint = c.textDim, modifier = Modifier.size(38.dp))
                    }
                    Spacer(Modifier.height(7.dp))
                    RsText(p.name, Rs.type.cardTitle, c.text, maxLines = 2, align = TextAlign.Center)
                    p.role?.let { RsText(it, Rs.type.cardSub, c.textDim, maxLines = 1, align = TextAlign.Center) }
                }
            }
        }
    }
}

/** runder Knopf oben (Zurück, Romeserver-Zeichen) – dunkel, leicht durchscheinend, 42 dp wie bisher */
@Composable
fun HeaderCircle(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xB3232428)).rsPressable(onClick), contentAlignment = Alignment.Center) { content() }
}

/** Weg zum Server für das Zeichen am Profilbild: false = Heimnetz/direkt, true = über Tailscale (Root stellt es bereit) */
val LocalViaTailscale = androidx.compose.runtime.compositionLocalOf { false }

/** Tailscale-Zeichen: 3 × 3 Punkte, mittlere Reihe und unten Mitte kräftig (wie das Logo und die bisherige App) */
@Composable
fun TailscaleMark(color: Color, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val step = size.minDimension / 3f
        val r = step * 0.36f
        for (row in 0..2) for (col in 0..2) {
            val strong = row == 1 || (row == 2 && col == 1)
            drawCircle(color.copy(alpha = if (strong) 1f else 0.4f), r, androidx.compose.ui.geometry.Offset(step * (col + 0.5f), step * (row + 0.5f)))
        }
    }
}

/** Profilbild oben rechts mit kleinem Verbindungszeichen: grünes WLAN = Heimnetz, blaue Punkte = Tailscale, rote Wolke = offline */
@Composable
fun AvatarCircle(url: String?, name: String, onClick: () -> Unit, offline: Boolean = false, dot: Boolean = false) {
    val c = Rs.colors
    Box(Modifier.size(44.dp).rsPressable(onClick)) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
            if (url != null) RsImage(url, Modifier.fillMaxSize())
            else RsText(name.take(1).uppercase().ifEmpty { "?" }, Rs.type.button, c.accentText)
        }
        // Punkt oben rechts: Update verfügbar (Einstellungen → App)
        if (dot) Box(Modifier.align(Alignment.TopEnd).size(12.dp).clip(CircleShape).background(Color(0xFF16171A)).padding(2.dp).clip(CircleShape).background(c.accentFill))
        // Zeichen unten rechts; wechselt es, springt es kurz auf (wie bisher)
        val mode = if (offline) 2 else if (LocalViaTailscale.current) 1 else 0
        val bg by androidx.compose.animation.animateColorAsState(if (offline) Color(0xFFE5484D) else Color(0xFF16171A), label = "netz")
        Box(
            Modifier.align(Alignment.BottomEnd).size(if (offline) 18.dp else 16.dp).clip(CircleShape).background(bg),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedContent(
                mode,
                transitionSpec = {
                    (androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(0.55f, 500f), initialScale = 0.4f) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160))) togetherWith
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
                },
                label = "weg",
            ) { m ->
                when (m) {
                    2 -> Icon(Icons.Rounded.CloudOff, "Offline", tint = Color.White, modifier = Modifier.size(11.dp))
                    1 -> TailscaleMark(Color(0xFF6FA8F5), Modifier.size(9.dp))
                    else -> Icon(Icons.Rounded.Wifi, "Heimnetz", tint = Status.good, modifier = Modifier.size(11.dp))
                }
            }
        }
    }
}

/** Zufall nur aus Ungesehenem: gelb – deutlich anders als Gesehen (grün) und Merkliste (gold, wärmer) */
val ShuffleUnseenTint = Color(0xFFFFD84D)

/**
 * Marke am Zufallszeichen für „nur ungesehene“: kleines durchgestrichenes Auge in Gelb (= Gesehenes ausgelassen).
 * Taucht weich auf und verschwindet weich (kein Springen beim Umschalten).
 */
@Composable
fun ShuffleDot(on: Boolean, modifier: Modifier, size: Dp) {
    val c = Rs.colors
    val k by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, androidx.compose.animation.core.spring(0.6f, 500f), label = "auge")
    if (k > 0.01f) Box(
        modifier.size(size).graphicsLayer { scaleX = k; scaleY = k; alpha = k.coerceAtMost(1f) }
            .clip(CircleShape).background(c.bg).padding(size * 0.1f).clip(CircleShape).background(ShuffleUnseenTint),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.VisibilityOff, null, tint = Color(0xFF2A2300), modifier = Modifier.size(size * 0.6f)) }
}

/** Der eine Schalter der App: gleitet weich, an = Akzentfarbe */
@Composable
fun RsSwitch(on: Boolean, enabled: Boolean = true) {
    val c = Rs.colors
    val x by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, androidx.compose.animation.core.tween(200, easing = RsMotion.standard), label = "schalter")
    Box(
        Modifier.semantics { stateDescription = if (on) "An" else "Aus" }.graphicsLayer { alpha = if (enabled) 1f else 0.45f }.width(48.dp).height(28.dp).clip(CircleShape)
            .background(androidx.compose.ui.graphics.lerp(Color(0xFF4A4E59), c.accentFill, x)),
    ) { Box(Modifier.offset(x = 3.dp + 20.dp * x, y = 3.dp).size(22.dp).clip(CircleShape).background(Color.White)) }
}

/**
 * Umschalter mit zwei, drei Teilen (wie bei iOS): ein heller Schieber gleitet unter die Wahl – ruhiger als zwei Chips
 * nebeneinander und klar „entweder – oder“.
 */
@Composable
fun Segmented(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit, segment: Dp = 72.dp) {
    val c = Rs.colors
    val i = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val x by androidx.compose.animation.core.animateDpAsState(segment * i, androidx.compose.animation.core.spring(0.85f, 600f), label = "schieber")
    Box(Modifier.height(34.dp).width(segment * options.size + 6.dp).clip(RoundedCornerShape(17.dp)).background(c.surface).padding(3.dp)) {
        Box(Modifier.offset(x = x).width(segment).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(c.accent.copy(alpha = 0.28f)))
        Row(Modifier.fillMaxSize()) {
            options.forEach { (k, label) ->
                Box(Modifier.width(segment).fillMaxHeight().clip(RoundedCornerShape(14.dp)).clickable { onPick(k) }, contentAlignment = Alignment.Center) {
                    RsText(label, Rs.type.cardTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), if (k == selected) c.accentText else c.textDim)
                }
            }
        }
    }
}

/** Kapsel mit Auswahl: zeigt, was gilt; Antippen öffnet die Liste. active = es wird gefiltert (getönt wie ein gewählter Chip) */
@Composable
fun PickPill(label: String, active: Boolean, options: List<Pair<String, String>>, current: String, modifier: Modifier = Modifier, ground: Color = Rs.colors.surface, onPick: (String) -> Unit) {
    val c = Rs.colors
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val shape = androidx.compose.foundation.shape.CircleShape
    Box(modifier) {
        Row(
            Modifier.height(36.dp).clip(shape).background(if (active) c.accent.copy(alpha = 0.17f) else ground)
                .border(1.dp, if (active) c.accent.copy(alpha = 0.45f) else Color.Transparent, shape).rsPressable { open = true }.padding(start = 15.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RsText(label, Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), if (active) c.accentText else c.text, Modifier.weight(1f, fill = false))
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = if (active) c.accentText else c.textDim, modifier = Modifier.padding(start = 2.dp).size(20.dp))
        }
        RsMenu(open, { open = false }, Modifier.heightIn(max = 420.dp)) {
            options.forEach { (k, l) ->
                androidx.compose.material.DropdownMenuItem(onClick = { open = false; if (k != current) onPick(k) }) {
                    RsText(l, Rs.type.body, if (k == current) c.accentText else c.text, Modifier.weight(1f))
                    if (k == current) Icon(Icons.Rounded.Check, "Gewählt", tint = c.accentText, modifier = Modifier.padding(start = 16.dp).size(19.dp))
                }
            }
        }
    }
}

/** eine Möglichkeit in [ValueRow]; [hint] erklärt sie, wo der Name allein nicht reicht */
class Opt<T>(val value: T, val label: String, val hint: String? = null)

/**
 * Einstellung in einer ruhigen Zeile: links der Name, rechts, was gerade gilt. Antippen öffnet die Möglichkeiten gleich daneben –
 * dort steht auch die Erklärung, damit die Seite selbst kurz bleibt.
 */
@Composable
fun <T> ValueRow(title: String, options: List<Opt<T>>, current: T, hint: String? = null, onPick: (T) -> Unit) {
    val c = Rs.colors
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = true }.heightIn(min = 55.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RsText(title, Rs.type.body.copy(fontSize = 17.sp, lineHeight = 26.sp), c.text, Modifier.weight(1f).padding(end = 12.dp), maxLines = 2)
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RsText(options.firstOrNull { it.value == current }?.label.orEmpty(), Rs.type.body.copy(fontSize = 16.sp, lineHeight = 22.sp), c.textDim, maxLines = 1)
                Icon(Icons.Rounded.UnfoldMore, null, tint = c.textDim.copy(alpha = 0.7f), modifier = Modifier.padding(start = 5.dp).size(18.dp))
            }
            RsMenu(open, { open = false }, Modifier.heightIn(max = 460.dp).widthIn(max = 320.dp)) { ValueChoices(options, current, hint) { open = false; if (it != current) onPick(it) } }
        }
    }
}

/** Inhalt des Menüs von [ValueRow] */
@Composable
fun <T> ValueChoices(options: List<Opt<T>>, current: T, hint: String?, onPick: (T) -> Unit) {
    val c = Rs.colors
    if (hint != null) {
        RsText(hint, Rs.type.cardSub.copy(fontSize = 13.5.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp), maxLines = 5)
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
    }
    options.forEach { o ->
        Row(Modifier.fillMaxWidth().clickable { onPick(o.value) }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RsText(o.label, Rs.type.body.copy(fontSize = 16.sp, lineHeight = 22.sp), if (o.value == current) c.accentText else c.text)
                o.hint?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, maxLines = 3) }
            }
            // Platz für den Haken ist immer da – sonst wäre die Zeile der Wahl schmaler als die anderen
            Box(Modifier.padding(start = 14.dp).size(19.dp)) { if (o.value == current) Icon(Icons.Rounded.Check, "Gewählt", tint = c.accentText) }
        }
    }
}

/** Menü an einem Knopf (⋮, Auswahl): runde Ecken wie die Karten der App – von sich aus wäre es fast eckig */
@Composable
fun RsMenu(open: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val m = androidx.compose.material.MaterialTheme
    // Grund gleich in der Menüfarbe: sonst schimmerte an den runden Ecken ein heller Rand durch
    androidx.compose.material.MaterialTheme(colors = m.colors.copy(surface = Rs.colors.surface2), shapes = m.shapes.copy(medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp))) {
        androidx.compose.material.DropdownMenu(
            expanded = open, onDismissRequest = onDismiss, offset = androidx.compose.ui.unit.DpOffset(0.dp, 6.dp),
            modifier = Modifier.background(Rs.colors.surface2).widthIn(min = 200.dp).then(modifier), content = content,
        )
    }
}

/** Grund runder Zeichen auf Bildern (Plus, Abspielen, Uhr): überall gleich dunkel, damit das Bild die Farbe behält */
val OnImage = Color(0xD9202125)

/** rundes Zeichen auf einem Poster, z. B. Plus zum Anfragen */
@Composable
fun ImageBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 34.dp, onClick: () -> Unit) =
    Box(modifier.size(size).clip(CircleShape).background(OnImage).rsPressable(onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(size * 0.6f)) }

/** runder Knopf am Ende einer Zeile (Plus, Abspielen) */
@Composable
fun RowButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color = Rs.colors.text, onClick: () -> Unit) =
    Box(Modifier.size(42.dp).clip(CircleShape).background(Rs.colors.surface2).rsPressable(onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = tint, modifier = Modifier.size(23.dp)) }

/**
 * Abschnitte einer Seite auf [cols] Spalten verteilt, der Reihe nach und möglichst gleich hoch (jedes Kind = ein Abschnitt).
 * Die Aufteilung bleibt stehen, solange die Anzahl gleich ist – klappt etwas auf, springt nichts in die andere Spalte.
 */
@Composable
fun SplitColumns(cols: Int, gap: Dp = 24.dp, content: @Composable () -> Unit) {
    val kept = androidx.compose.runtime.remember(cols) { arrayOf<IntArray?>(null) }
    androidx.compose.ui.layout.Layout(content, Modifier.fillMaxWidth()) { ms, cs ->
        val n = cols.coerceIn(1, ms.size.coerceAtLeast(1))
        val g = gap.roundToPx()
        val w = (cs.maxWidth - g * (n - 1)) / n
        val ps = ms.map { it.measure(androidx.compose.ui.unit.Constraints(minWidth = w, maxWidth = w)) }
        val h = ps.map { it.height }
        val starts = kept[0]?.takeIf { it.last() == h.size && it.size == n + 1 } ?: splitEven(h, n).also { kept[0] = it }
        layout(cs.maxWidth, (0 until n).maxOf { c -> (starts[c] until starts[c + 1]).sumOf { h[it] } }) {
            for (c in 0 until n) { var y = 0; for (i in starts[c] until starts[c + 1]) { ps[i].place(c * (w + g), y); y += ps[i].height } }
        }
    }
}

/** [h] der Reihe nach auf [n] Spalten: Anfänge der Spalten und am Ende die Anzahl */
fun splitEven(h: List<Int>, n: Int): IntArray {
    fun fit(max: Int): IntArray? {
        val out = IntArray(n + 1); var c = 0; var sum = 0
        h.forEachIndexed { i, v ->
            if (v > max) return null
            if (sum + v > max) { c++; if (c >= n) return null; out[c] = i; sum = 0 }
            sum += v
        }
        for (k in c + 1..n) out[k] = h.size
        return out
    }
    var lo = 0; var hi = h.sum()
    while (lo < hi) { val m = (lo + hi) / 2; if (fit(m) != null) hi = m else lo = m + 1 }
    return fit(lo) ?: IntArray(n + 1) { if (it == 0) 0 else h.size }
}

/** unter der Uhrzeit: Listen laufen weich aus statt durch sie hindurch (am Rechner gibt es dort nichts) */
@Composable
fun StatusFade() {
    val top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bg = Rs.colors.bg
    if (top > 0.dp) Box(Modifier.fillMaxWidth().height(top + 14.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(0.55f to bg, 1f to bg.copy(alpha = 0f))))
}
