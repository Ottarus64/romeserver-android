package at.romeserver.nativ.feature.admin

import at.romeserver.nativ.design.wheel
import at.romeserver.nativ.design.Status
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.readSide
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.requests.EmptyNote
import at.romeserver.nativ.feature.requests.PageHead

/*
 * Bausteine der Verwaltungsseiten – im Stil der Einstellungen und der Berechtigungen: ruhige Karten auf dunklem Grund,
 * farbige Zeichen, eine Spalte (breit in der Mitte, wie die anderen Leseseiten).
 */

internal val Ok = Status.good
internal val Warn = Status.warn
internal val Bad = Status.bad
internal val Away = Status.info

/** Seite mit Kopf (Zurück, Titel, Angabe, rechts Knöpfe) und einer Spalte */
@Composable
internal fun AdminPage(
    title: String, caption: String?, back: () -> Unit, state: LazyListState = rememberLazyListState(),
    end: @Composable () -> Unit = {}, content: LazyListScope.() -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(Modifier.fillMaxSize().background(Rs.colors.bg).wheel(state), state = state, contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom + 32.dp, start = 15.dp + readSide(), end = 15.dp + at.romeserver.nativ.design.readEnd())) {
        item(key = "head") { PageHead(title, caption, back, Modifier.padding(bottom = 18.dp), end) }
        content()
    }
    at.romeserver.nativ.design.StatusFade()
}

/** Abschnitte einer Seite: am Handy untereinander, am Rechner auf zwei Spalten verteilt ([cols] aus readCols) */
internal fun LazyListScope.sections(cols: Int, vararg l: Pair<String, @Composable () -> Unit>?) {
    val all = l.filterNotNull()
    if (cols == 1) all.forEach { (k, f) -> item(key = k) { f() } }
    else item(key = "spalten") { at.romeserver.nativ.design.SplitColumns(cols) { all.forEach { (k, f) -> androidx.compose.runtime.key(k) { Column { f() } } } } }
}

/** Fehler/Leer der ganzen Seite: nichts springt, wenn die Daten dann doch kommen */
internal fun LazyListScope.loadingOr(err: String?, loaded: Boolean, retry: () -> Unit, skeletonRows: Int = 4): Boolean {
    if (loaded) return true
    if (err != null) item(key = "err") { EmptyNote(title = "Nicht erreichbar", text = err, action = "Nochmal", onAction = retry) }
    else item(key = "sk") {
        Column(Modifier.fillMaxWidth().clip(RsShapes.card).background(Rs.colors.surface).padding(vertical = 6.dp)) {
            repeat(skeletonRows) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(Rs.colors.surface2))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Box(Modifier.width(150.dp).height(14.dp).clip(RsShapes.small).background(Rs.colors.surface2))
                        Spacer(Modifier.height(7.dp))
                        Box(Modifier.width(220.dp).height(11.dp).clip(RsShapes.small).background(Rs.colors.surface2))
                    }
                }
            }
        }
    }
    return false
}

@Composable
internal fun Label(t: String, modifier: Modifier = Modifier, end: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 22.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        RsText(t, Rs.type.cardSub.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold), Rs.colors.textDim, Modifier.weight(1f))
        end?.invoke()
    }
}

/** Karte (Gruppe von Zeilen) */
@Composable
internal fun Panel(modifier: Modifier = Modifier, pad: Dp = 6.dp, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(RsShapes.card).background(Rs.colors.surface).padding(pad)) { content() }
}

@Composable
internal fun Hairline(start: Dp = 65.dp) = Box(Modifier.padding(start = start).fillMaxWidth().height(1.dp).background(Rs.colors.border))

/** farbiges Zeichen im abgerundeten Quadrat (wie in den Einstellungen) */
@Composable
internal fun IconTile(icon: ImageVector, tint: Color, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.275f)).background(tint), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.575f))
    }
}

/** Zeile, die weiterführt: Zeichen, Titel, Angabe, Pfeil */
@Composable
internal fun NavLine(icon: ImageVector, tint: Color, title: String, sub: String?, last: Boolean = false, dot: Color? = null, onClick: () -> Unit) {
    val c = Rs.colors
    Column {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).rsPressable(onClick).padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, tint)
            Spacer(Modifier.width(15.dp))
            Column(Modifier.weight(1f)) {
                RsText(title, Rs.type.body.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), c.text)
                if (sub != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    dot?.let { Box(Modifier.padding(end = 6.dp).size(7.dp).clip(CircleShape).background(it)) }
                    RsText(sub, Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, maxLines = 1)
                }
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textDim, modifier = Modifier.size(22.dp))
        }
        if (!last) Hairline()
    }
}

/** Schalter mit Titel und kleiner Erklärung */
@Composable
internal fun SwitchRow(title: String, sub: String?, on: Boolean, enabled: Boolean = true, last: Boolean = false, onClick: () -> Unit) {
    val c = Rs.colors
    Column {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (enabled) Modifier.rsPressable(onClick) else Modifier).padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                RsText(title, Rs.type.body.copy(fontSize = 16.sp), if (enabled) c.text else c.textDim)
                if (sub != null) RsText(sub, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, maxLines = 3)
            }
            Toggle(on, enabled)
        }
        if (!last) Hairline(12.dp)
    }
}

@Composable
internal fun Toggle(on: Boolean, enabled: Boolean = true) = at.romeserver.nativ.design.RsSwitch(on, enabled)

/** Auswahl aus mehreren Werten als Zeile: Titel links, gewählter Wert rechts – Antippen öffnet die Liste darunter */
@Composable
internal fun <T> PickRow(title: String, sub: String?, options: List<Pair<T, String>>, current: T, last: Boolean = false, onPick: (T) -> Unit) {
    val c = Rs.colors
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Column(Modifier.animateContentSize(tween(220, easing = at.romeserver.nativ.design.RsMotion.standard))) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).rsPressable { open = !open }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                RsText(title, Rs.type.body.copy(fontSize = 16.sp), c.text)
                if (sub != null) RsText(sub, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, maxLines = 2)
            }
            RsText(options.firstOrNull { it.first == current }?.second ?: current.toString(), Rs.type.body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), c.accentText)
        }
        if (open) androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (v, l) -> at.romeserver.nativ.design.Chip(l, v == current, onCard = true) { onPick(v); open = false } }
        }
        if (!last) Hairline(12.dp)
    }
}

/** Fortschritt (0…1) als ruhige Leiste */
@Composable
internal fun Bar(p: Float, modifier: Modifier = Modifier, color: Color = Rs.colors.accentFill, height: Dp = 4.dp) {
    val v by animateFloatAsState(p.coerceIn(0f, 1f), tween(400), label = "leiste")
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(Color.White.copy(alpha = 0.10f))) {
        if (v > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(v.coerceAtLeast(0.015f)).clip(RoundedCornerShape(height / 2)).background(color))
    }
}

/** kleine Marke (Admin, Gesperrt …) */
@Composable
internal fun Tag(text: String, color: Color = Rs.colors.textDim, filled: Boolean = false) {
    val c = Rs.colors
    Box(Modifier.clip(RoundedCornerShape(7.dp)).background(if (filled) color.copy(alpha = 0.18f) else c.surface2).padding(horizontal = 7.dp, vertical = 2.5.dp)) {
        RsText(text, Rs.type.label.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), if (filled) color else c.text.copy(alpha = 0.8f))
    }
}

/** rundes Bild (Person) mit Initiale dahinter */
@Composable
internal fun Face(name: String, url: String?, size: Dp) {
    val c = Rs.colors
    Box(Modifier.size(size).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
        RsText(name.take(1).uppercase(), Rs.type.button.copy(fontSize = (size.value * 0.4f).sp, lineHeight = (size.value * 0.48f).sp), c.accentText)
        if (url != null) RsImage(url, Modifier.fillMaxSize(), ground = false)
    }
}

/** kleiner runder Knopf mit Zeichen (Starten, Stoppen, Entfernen) */
@Composable
internal fun RoundAction(icon: ImageVector, label: String, tint: Color = Rs.colors.text, bg: Color = Rs.colors.surface2, size: Dp = 36.dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(bg).rsPressable(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

/** Texteingabe auf dunklem Grund (wie bei der Anmeldung) */
@Composable
internal fun Field(value: String, onChange: (String) -> Unit, placeholder: String, secret: Boolean = false, done: () -> Unit = {}) =
    at.romeserver.nativ.feature.login.RsField(
        value, onChange, placeholder, androidx.compose.ui.text.input.KeyboardType.Text, androidx.compose.ui.text.input.ImeAction.Done,
        secret = secret, onDone = done, bg = Rs.colors.surface2,
    )

internal fun bytes(b: Long): String {
    val u = listOf("B", "KB", "MB", "GB", "TB", "PB")
    var v = b.toDouble(); var i = 0
    while (v >= 1000 && i < u.lastIndex) { v /= 1000; i++ }
    return if (i == 0) "$b B" else String.format(java.util.Locale.GERMANY, if (v >= 100) "%.0f %s" else "%.1f %s", v, u[i])
}

internal fun clock(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) else String.format("%d:%02d", s / 60, s % 60)
}

/** „heute 21:04“, „gestern 08:15“, „12.12. 14:30“ */
internal fun stamp(t: Long): String {
    val z = java.time.ZoneId.systemDefault()
    val d = java.time.Instant.ofEpochMilli(t).atZone(z)
    val today = java.time.LocalDate.now(z)
    val time = String.format("%02d:%02d", d.hour, d.minute)
    return when (d.toLocalDate()) {
        today -> "heute $time"
        today.minusDays(1) -> "gestern $time"
        else -> String.format("%d.%d. %s", d.dayOfMonth, d.monthValue, time)
    }
}
