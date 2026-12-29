package at.romeserver.nativ.feature.home

import at.romeserver.nativ.design.RsFont
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable

/*
 * Offline bleibt die Startseite vom letzten Mal stehen; oben im Kopf sagt es eine Kapsel, am Profilbild die rote Wolke. Nur wenn
 * es nichts zu zeigen gibt: ruhig in der Mitte ein Zeichen, „Du bist offline“ und ein Satz dazu. Die App prüft im Hintergrund weiter
 * (Heimnetz und Tailscale) und macht von selbst weiter, sobald der Server wieder antwortet.
 */

/**
 * Kapsel oben in der Mitte des Kopfs: „Offline“, antippen versucht es erneut (das Zeichen dreht sich, solange geprüft wird);
 * daneben der Weg zu dem, was auch ohne Server geht. Die Breite bleibt beim Prüfen gleich.
 */
@Composable
fun OfflinePill(checking: Boolean, downloads: Int, onRetry: () -> Unit, onDownloads: () -> Unit, modifier: Modifier = Modifier) {
    val c = Rs.colors
    val font = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Row(modifier.height(42.dp).clip(RoundedCornerShape(21.dp)).background(Color(0xD9232428)), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.fillMaxHeight().rsPressable(onRetry).padding(start = 14.dp, end = if (downloads > 0) 12.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CloudOff, null, tint = at.romeserver.nativ.design.Status.bad, modifier = Modifier.size(19.dp))
            RsText("Offline", font, c.text, Modifier.padding(start = 9.dp, end = 9.dp))
            val turn = if (checking) rememberInfiniteTransition(label = "dreh").animateFloat(0f, 360f, infiniteRepeatable(tween(900)), label = "r").value else 0f
            Icon(Icons.Rounded.Refresh, "Erneut versuchen", tint = c.textDim, modifier = Modifier.size(19.dp).graphicsLayer { rotationZ = turn })
        }
        if (downloads > 0) {
            Box(Modifier.width(1.dp).height(20.dp).background(Color.White.copy(alpha = 0.14f)))
            Box(Modifier.fillMaxHeight().rsPressable(onDownloads).padding(start = 13.dp, end = 17.dp), contentAlignment = Alignment.Center) { RsText("Downloads", font, c.accentText) }
        }
    }
}

/** Ganzer Bildschirm, wenn die Startseite nichts zeigen kann */
@Composable
fun OfflineContent(
    twoWays: Boolean, checking: Boolean, onRetry: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier, noNet: Boolean = false,
    downloads: Int = 0, onDownloads: () -> Unit = {},
) {
    val c = Rs.colors
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(horizontal = 36.dp).padding(bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Zeichen: Wolke mit Strich in einem ruhigen Kreis, dahinter ganz leise die Akzentfarbe
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(150.dp).background(Brush.radialGradient(listOf(c.accent.copy(alpha = 0.13f), Color.Transparent))))
                Box(
                    Modifier.size(92.dp).clip(CircleShape).background(c.surface).border(1.dp, Color.White.copy(alpha = 0.06f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.CloudOff, null, tint = c.textDim, modifier = Modifier.size(44.dp)) }
            }
            Spacer(Modifier.height(18.dp))
            RsText("Du bist offline", TextStyle(fontFamily = RsFont.family, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp), c.text, align = TextAlign.Center)
            RsText(
                when {
                    noNet -> "Kein WLAN und keine mobilen Daten."
                    twoWays -> "Der Server antwortet weder im Heimnetz noch über Tailscale."
                    else -> "Der Server antwortet nicht."
                },
                TextStyle(fontFamily = RsFont.family, fontSize = 16.sp, lineHeight = 23.sp), c.textDim, Modifier.padding(top = 10.dp), maxLines = 4, align = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(c.accentFill).rsPressable(onRetry).padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center,
                ) { RsText("Erneut versuchen", TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), Rs.colors.onAccent) }
                Box(
                    Modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(c.button).rsPressable(onSettings).padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) { RsText("Verbindung", TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), c.text) }
            }
            // Heruntergeladenes geht auch offline
            if (downloads > 0) Box(
                Modifier.padding(top = 12.dp).height(46.dp).clip(RoundedCornerShape(23.dp)).background(c.button).rsPressable(onDownloads).padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center,
            ) { RsText(if (downloads == 1) "1 Download ansehen" else "$downloads Downloads ansehen", TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), c.accentText) }
        }
    }
}
