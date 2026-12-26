package at.romeserver.nativ.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.design.AvatarCircle
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsLogoMark
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable

/**
 * Leiste links (Linux, 16:9): dieselben vier Bereiche wie unten am Handy, darunter Zufall und Einstellungen,
 * ganz unten das Profil mit dem Verbindungszeichen. Ruhig: dunkler als der Grund, aktive Stelle auf getönter Pille.
 */
@Composable
fun SideRail(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    onHome: () -> Unit,
    onRandom: () -> Unit,
    onSettings: () -> Unit,
    settingsActive: Boolean,
    avatarUrl: String?,
    userName: String,
    offline: Boolean,
    update: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = Rs.colors
    val ground = lerp(c.bg, Color.Black, 0.28f)
    val full = Rs.layout.railWide
    Box(modifier.width(Rs.layout.rail).fillMaxHeight().background(ground)) {
        // feine Kante zur Seite
        Box(Modifier.align(Alignment.CenterEnd).width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.05f)))
        // genug Platz: Beschriftung neben den Zeichen, Kopf mit Namen, unten das Profil in einer Zeile
        if (full) Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 13.dp, top = 20.dp, bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(48.dp).clip(RsShapes.card).rsPressable(onHome).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(rememberVectorPainter(RsLogoMark), null, Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                RsText("Romeserver", Rs.type.button.copy(fontSize = 17.sp), c.text)
            }
            Spacer(Modifier.height(22.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Tab.entries.filter { it != Tab.ANFRAGEN }.forEach { t ->
                    val on = t == selected && !settingsActive
                    RailRow(t.label, if (on) t.on else t.off, on) { onSelect(t) }
                }
            }
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RailRow("Zufall", Icons.Rounded.Casino, false, onRandom)
                RailRow("Einstellungen", Icons.Outlined.Settings, settingsActive, onSettings)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AvatarCircle(avatarUrl, userName, onClick = onSettings, offline = offline, dot = update)
                Spacer(Modifier.width(12.dp))
                RsText(userName, Rs.type.button, c.text, Modifier.weight(1f))
            }
        } else
        Column(Modifier.fillMaxSize().padding(top = 22.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(46.dp).clip(RsShapes.pill).rsPressable(onHome), contentAlignment = Alignment.Center) {
                Image(rememberVectorPainter(RsLogoMark), "Romeserver", Modifier.size(30.dp))
            }
            Spacer(Modifier.height(26.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Tab.entries.filter { it != Tab.ANFRAGEN }.forEach { t ->
                    val on = t == selected && !settingsActive
                    RailItem(t.label, if (on) t.on else t.off, on, onClick = { onSelect(t) })
                }
            }
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                RailItem("Zufall", Icons.Rounded.Casino, false, onRandom)
                RailItem("Einstellungen", Icons.Outlined.Settings, settingsActive, onSettings, small = true)
            }
            Spacer(Modifier.height(16.dp))
            AvatarCircle(avatarUrl, userName, onClick = onSettings, offline = offline, dot = update)
        }
    }
}

/** Eintrag der breiten Leiste: Zeichen und Text in einer Zeile, die ganze Zeile ist klickbar */
@Composable
private fun RailRow(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val pill by animateColorAsState(
        when { active -> c.accent.copy(alpha = 0.18f); hovered -> Color.White.copy(alpha = 0.07f); else -> Color.Transparent }, tween(200), label = "pill",
    )
    val tint by animateColorAsState(if (active) c.accentText else if (hovered) c.text else c.textDim, tween(180), label = "tint")
    Row(
        Modifier.fillMaxWidth().height(46.dp).hoverable(hover).clip(RsShapes.card).background(pill).rsPressable(onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(23.dp))
        Spacer(Modifier.width(14.dp))
        RsText(label, Rs.type.button, tint)
    }
}

@Composable
private fun RailItem(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit, small: Boolean = false) {
    val c = Rs.colors
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val pill by animateColorAsState(
        when { active -> c.accent.copy(alpha = 0.18f); hovered -> Color.White.copy(alpha = 0.07f); else -> Color.Transparent }, tween(200), label = "pill",
    )
    val tint by animateColorAsState(if (active) c.accentText else if (hovered) c.text else c.textDim, tween(180), label = "tint")
    Column(
        Modifier.width(Rs.layout.rail - 12.dp).hoverable(hover).clip(RsShapes.card).rsPressable(onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(width = 56.dp, height = 32.dp).clip(RsShapes.pill).background(pill), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = tint, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.height(4.dp))
        RsText(label, Rs.type.label.copy(fontSize = if (small) 10.sp else 11.sp), tint, maxLines = 1)
    }
}
