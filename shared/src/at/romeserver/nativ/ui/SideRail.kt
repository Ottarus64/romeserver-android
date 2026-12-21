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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
    Box(modifier.width(Rs.layout.rail).fillMaxHeight().background(ground)) {
        // feine Kante zur Seite
        Box(Modifier.align(Alignment.CenterEnd).width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.05f)))
        Column(Modifier.fillMaxSize().padding(top = 22.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(46.dp).clip(RsShapes.pill).rsPressable(onHome), contentAlignment = Alignment.Center) {
                Image(rememberVectorPainter(RsLogoMark), "Romeserver", Modifier.size(30.dp))
            }
            Spacer(Modifier.height(26.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Tab.entries.forEach { t ->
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
