package at.romeserver.nativ.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText

enum class Tab(val label: String, val on: ImageVector, val off: ImageVector) {
    START("Start", Icons.Rounded.Home, Icons.Outlined.Home),
    MERKLISTE("Merkliste", Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder),
    ANFRAGEN("Anfragen", Icons.Rounded.AddCircle, Icons.Outlined.AddCircleOutline),
    SUCHE("Suche", Icons.Rounded.Search, Icons.Outlined.Search),
}

/** Platz, den Inhalte unten für die Kapsel frei lassen (ohne Systemleiste); breit gibt es keine Leiste unten */
val BarSpace: androidx.compose.ui.unit.Dp @Composable get() = if (Rs.layout.wide) 16.dp else 78.dp

/**
 * Leiste unten wie im Web am Handy: schwebende, runde Kapsel über dem Inhalt; der aktive Bereich liegt auf einer kleinen
 * getönten Pille. Beim Hinunterscrollen fährt sie weg, beim Hinaufscrollen kommt sie wieder.
 */
@Composable
fun BottomBar(selected: Tab, visible: Boolean, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val c = Rs.colors
    val density = LocalDensity.current
    val hide by animateFloatAsState(
        targetValue = if (visible) 0f else 1f,
        animationSpec = tween(RsMotion.MEDIUM, easing = if (visible) RsMotion.enter else RsMotion.standard),
        label = "bar",
    )
    val haptic = LocalHapticFeedback.current
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 10.dp, end = 10.dp, bottom = 6.dp)
            .graphicsLayer { translationY = hide * with(density) { 120.dp.toPx() } },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(18.dp, RsShapes.capsule, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RsShapes.capsule)
                .background(c.bar)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RsShapes.capsule)
                .padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Tab.entries.filter { it != Tab.ANFRAGEN }.forEach { t ->
                BarItem(t, t == selected, Modifier.weight(1f)) {
                    if (t != selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelect(t)
                }
            }
        }
    }
}

@Composable
private fun BarItem(tab: Tab, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Rs.colors
    val pill by animateColorAsState(if (active) c.accent.copy(alpha = 0.17f) else Color.Transparent, tween(250), label = "pill")
    val tint by animateColorAsState(if (active) c.accentText else c.textDim, tween(200), label = "tint")
    Column(
        modifier
            .height(50.dp)
            .clip(RsShapes.capsule)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(width = 56.dp, height = 30.dp).clip(RsShapes.pill).background(pill), contentAlignment = Alignment.Center) {
            Icon(if (active) tab.on else tab.off, contentDescription = tab.label, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(2.dp))
        RsText(tab.label, Rs.type.label, tint)
    }
}
