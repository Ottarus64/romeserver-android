package at.romeserver.nativ.feature.home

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
 * Offline wie bei Afinity, im Romeserver-Aussehen: ruhig in der Mitte ein Zeichen, „Du bist offline“ und ein Satz dazu;
 * oben im Kopf eine Kapsel „Erneut versuchen“ und am Profilbild die rote Wolke. Die App prüft im Hintergrund weiter
 * (Heimnetz und Tailscale) und macht von selbst weiter, sobald der Server wieder antwortet.
 */

/** Kapsel oben in der Mitte des Kopfs: Wolke mit Strich + „Erneut versuchen“; dreht sich kurz, während geprüft wird */
@Composable
fun RetryPill(checking: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Rs.colors
    Row(
        modifier.height(42.dp).clip(RoundedCornerShape(21.dp)).background(Color(0xB3232428)).rsPressable(onClick).padding(start = 14.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (checking) {
            val spin = rememberInfiniteTransition(label = "dreh")
            val r by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900)), label = "r")
            Icon(Icons.Rounded.Refresh, null, tint = c.text, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = r })
        } else {
            Icon(Icons.Rounded.CloudOff, null, tint = c.text, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(9.dp))
        RsText(if (checking) "Wird geprüft …" else "Erneut versuchen", TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), c.text)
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
            RsText("Du bist offline", TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp), c.text, align = TextAlign.Center)
            RsText(
                when {
                    noNet -> "Dein Gerät hat gerade kein Netz. Sobald WLAN oder mobile Daten wieder da sind, geht es hier von selbst weiter."
                    twoWays -> "Der Server antwortet gerade nicht – weder im Heimnetz noch über Tailscale. Sobald er wieder da ist, geht es hier von selbst weiter."
                    else -> "Der Server antwortet gerade nicht. Sobald er wieder da ist, geht es hier von selbst weiter."
                },
                TextStyle(fontSize = 16.sp, lineHeight = 23.sp), c.textDim, Modifier.padding(top = 10.dp), maxLines = 4, align = TextAlign.Center,
            )
            // leiser Hinweis, dass weiter geprüft wird: ein Punkt, der ruhig atmet
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                val t = rememberInfiniteTransition(label = "atmen")
                val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "a")
                Box(Modifier.size(7.dp).graphicsLayer { alpha = a }.clip(CircleShape).background(c.accentText))
                Spacer(Modifier.width(8.dp))
                RsText(if (checking) "Wird geprüft …" else "Wird im Hintergrund weiter versucht", TextStyle(fontSize = 13.5.sp), c.textDim)
            }
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(c.accentFill).rsPressable(onRetry).padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center,
                ) { RsText("Erneut versuchen", TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), Color.White) }
                Box(
                    Modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(c.button).rsPressable(onSettings).padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) { RsText("Verbindung", TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), c.text) }
            }
            // Heruntergeladenes geht auch offline
            if (downloads > 0) Box(
                Modifier.padding(top = 12.dp).height(46.dp).clip(RoundedCornerShape(23.dp)).background(c.button).rsPressable(onDownloads).padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center,
            ) { RsText(if (downloads == 1) "1 Download ansehen" else "$downloads Downloads ansehen", TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), c.accentText) }
        }
    }
}
