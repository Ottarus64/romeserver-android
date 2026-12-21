package at.romeserver.nativ.feature.requests

import at.romeserver.nativ.design.RsFont
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.Meta
import at.romeserver.nativ.data.PersonCard
import at.romeserver.nativ.data.RsOk
import at.romeserver.nativ.data.SeerrItem
import at.romeserver.nativ.data.SeerrList
import at.romeserver.nativ.data.SeerrOptions
import at.romeserver.nativ.data.SeerrServer
import at.romeserver.nativ.data.SeerrTitle
import at.romeserver.nativ.design.ExpandableText
import at.romeserver.nativ.design.MetaRow
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.detail.CastRow
import kotlinx.coroutines.launch
import kotlin.math.abs

/* Bausteine der Anfrage (Knöpfe, Schalter, Auswahl-Chips, „Erweitert“, Problem melden) – genutzt von der Seerr-Seite */

@Composable
fun SmallButton(label: String, primary: Boolean = false, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val c = Rs.colors
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (primary) c.accentFill else c.button).rsPressable(onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = if (primary) Color.White else c.text, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)) }
        RsText(label, Rs.type.button.copy(fontSize = 14.sp), if (primary) Color.White else c.text)
    }
}

@Composable
internal fun Check(on: Boolean, enabled: Boolean) {
    val c = Rs.colors
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(if (on) c.accentFill else Color.Transparent)
            .border(2.dp, if (on) c.accentFill else Color.White.copy(alpha = if (enabled) 0.35f else 0.15f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(17.dp)) }
}

@Composable
fun ToggleLine(title: String, sub: String?, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(c.surface).rsPressable(onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            RsText(title, Rs.type.button.copy(fontSize = 15.5.sp), c.text)
            if (sub != null) RsText(sub, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, maxLines = 2)
        }
        Spacer(Modifier.width(10.dp))
        val x by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "an")
        Box(Modifier.width(46.dp).height(28.dp).clip(CircleShape).background(androidx.compose.ui.graphics.lerp(Color(0xFF4A4C55), c.accentFill, x))) {
            Box(Modifier.padding(start = 3.dp + 18.dp * x, top = 3.dp).size(22.dp).clip(CircleShape).background(Color.White))
        }
    }
}

/** Erweitert: je Angabe eine Zeile mit Auswahl-Chips (seitlich scrollbar) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Advanced(a: AdvUi, onAdv: (AdvUi) -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val o = a.opts
        if (o == null) {
            RsText(a.err ?: "Lädt …", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(vertical = 10.dp), maxLines = 3)
            return@Column
        }
        val srv: SeerrServer? = o.server.firstOrNull { it.id == a.server }
        if (o.server.size > 1) PickRow("Server", o.server.map { it.id to it.name }, a.server) { id ->
            val s = o.server.first { it.id == id }
            onAdv(a.copy(server = id, profil = s.profil, ordner = s.ordner, sprache = s.sprache, tags = s.standardTags.toSet()))
        }
        if (srv != null) {
            PickRow("Qualität", srv.profile.map { it.id to it.name }, a.profil) { onAdv(a.copy(profil = it)) }
            PickRow("Speicherort", srv.ordnerListe.mapIndexed { i, f -> i to (f.pfad + (f.frei?.let { b -> " · " + freeText(b) } ?: "")) }, srv.ordnerListe.indexOfFirst { it.pfad == a.ordner }.takeIf { it >= 0 }) { i ->
                onAdv(a.copy(ordner = srv.ordnerListe[i].pfad))
            }
            srv.sprachen?.takeIf { it.isNotEmpty() }?.let { l -> PickRow("Sprache", l.map { it.id to it.name }, a.sprache) { onAdv(a.copy(sprache = it)) } }
            if (srv.tags.isNotEmpty()) {
                RsText("Tags", Rs.type.cardSub.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold), c.textDim, Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    srv.tags.forEach { t -> MiniChip(t.name, t.id in a.tags) { onAdv(a.copy(tags = if (t.id in a.tags) a.tags - t.id else a.tags + t.id)) } }
                }
            }
        }
        o.personen?.takeIf { it.isNotEmpty() }?.let { ps -> PickRow("Für", listOf(-1 to "Mich") + ps.map { it.id to it.name }, a.fuer ?: -1) { onAdv(a.copy(fuer = it.takeIf { v -> v >= 0 })) } }
    }
}

private fun freeText(b: Long): String = if (b >= 1_000_000_000_000L) String.format(java.util.Locale.GERMAN, "%.1f TB frei", b / 1e12) else "${b / 1_000_000_000} GB frei"

@Composable
private fun PickRow(label: String, opts: List<Pair<Int, String>>, cur: Int?, onPick: (Int) -> Unit) {
    if (opts.isEmpty()) return
    val c = Rs.colors
    RsText(label, Rs.type.cardSub.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold), c.textDim, Modifier.padding(top = 12.dp, bottom = 6.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opts.forEach { (id, name) -> MiniChip(name, id == cur) { onPick(id) } }
    }
}

@Composable
fun MiniChip(label: String, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Box(
        Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(if (on) c.accent.copy(alpha = 0.2f) else c.button).rsPressable(onClick).padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) { RsText(label, Rs.type.button.copy(fontSize = 13.5.sp), if (on) c.accentText else c.textDim) }
}

/** Problem melden: Art und Beschreibung – ein kleines Fenster in der Mitte */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportDialog(title: String, onSend: (Int, String) -> Unit, onDismiss: () -> Unit, busy: Boolean, error: String?) {
    val c = Rs.colors
    var typ by remember { mutableStateOf(1) }
    var text by remember { mutableStateOf("") }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).rsPressable(onDismiss).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).rsPressable {}.padding(20.dp)) {
            RsText("Problem melden", Rs.type.sectionTitle.copy(fontSize = 19.sp), c.text)
            RsText(title, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 2.dp, bottom = 14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "Bild", 2 to "Ton", 3 to "Untertitel", 4 to "Sonstiges").forEach { (k, l) -> MiniChip(l, typ == k) { typ = k } }
            }
            Box(Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(12.dp)).background(c.bg).padding(12.dp)) {
                if (text.isEmpty()) RsText("Was stimmt nicht?", Rs.type.body, c.textDim)
                BasicTextField(text, { text = it }, textStyle = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, color = c.text), cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth())
            }
            error?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp), Color(0xFFE5484D), Modifier.padding(top = 8.dp), maxLines = 3) }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Abbrechen", onClick = onDismiss)
                SmallButton(if (busy) "Wird gesendet …" else "Senden", primary = true) { if (!busy) onSend(typ, text) }
            }
        }
    }
}

