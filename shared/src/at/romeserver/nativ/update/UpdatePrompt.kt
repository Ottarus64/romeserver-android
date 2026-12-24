package at.romeserver.nativ.update

import at.romeserver.nativ.design.Status
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsText

/**
 * Hinweis beim Öffnen: neue Version mit den Neuerungen, „Später“ oder „Aktualisieren“. Lädt es, zeigt dieselbe Karte den
 * Fortschritt (man kann sie schließen, es lädt weiter); installiert wird wie in den Einstellungen.
 */
@Composable
fun UpdatePromptContent(u: UpdateState, onStart: () -> Unit, onCancel: () -> Unit, onClose: () -> Unit) {
    val c = Rs.colors
    val rel = when (u) { is UpdateState.Available -> u.rel; is UpdateState.Downloading -> u.rel; is UpdateState.Ready -> u.rel; is UpdateState.Installing -> u.rel; is UpdateState.Failed -> u.rel; else -> null }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(24.dp).widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.surface)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}.padding(22.dp),
        ) {
            RsText("Update verfügbar", Rs.type.sectionTitle, c.text)
            RsText(listOfNotNull(rel?.version?.let { "Version $it" }, rel?.size?.takeIf { it > 0 }?.let { "${it / 1_048_576} MB" }).joinToString(" · "), Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, Modifier.padding(top = 2.dp))
            rel?.notes?.takeIf { it.isNotEmpty() }?.let { n ->
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    n.take(5).forEach { RsText("• $it", Rs.type.body.copy(fontSize = 14.5.sp, lineHeight = 20.sp), c.text.copy(alpha = 0.85f), maxLines = 3) }
                }
            }
            when (u) {
                is UpdateState.Downloading -> {
                    val w by animateFloatAsState(u.progress, tween(120), label = "dl")
                    RsText("Lädt … ${(u.progress * 100).toInt()} %", Rs.type.cardSub.copy(fontSize = 14.sp), c.accentText, Modifier.padding(top = 18.dp))
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.button)) {
                        Box(Modifier.fillMaxWidth(w.coerceIn(0.02f, 1f)).height(4.dp).background(c.accentFill))
                    }
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RsButton("Abbrechen", Modifier.weight(1f), primary = false, onClick = onCancel)
                        RsButton("Ausblenden", Modifier.weight(1f), primary = false, onClick = onClose)
                    }
                }
                is UpdateState.Ready, is UpdateState.Installing -> {
                    RsText(if (u is UpdateState.Ready && u.needsPermission) "Bitte „Unbekannte Apps installieren“ erlauben" else if (at.romeserver.nativ.platform.AppInfo.desktop) (if (u is UpdateState.Ready) "Fertig geladen" else "Startet neu …") else "Wird installiert …", Rs.type.cardSub.copy(fontSize = 14.sp), c.accentText, Modifier.padding(top = 18.dp))
                    RsButton(if (u is UpdateState.Ready) (if (at.romeserver.nativ.platform.AppInfo.desktop) "Neu starten" else "Installieren") else "Schließen", Modifier.fillMaxWidth().padding(top = 14.dp), primary = u is UpdateState.Ready, onClick = if (u is UpdateState.Ready) onStart else onClose)
                }
                is UpdateState.Failed -> {
                    RsText(u.msg, Rs.type.cardSub.copy(fontSize = 14.sp), Status.bad, Modifier.padding(top = 18.dp), maxLines = 3)
                    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RsButton("Schließen", Modifier.weight(1f), primary = false, onClick = onClose)
                        if (u.rel != null) RsButton(u.action ?: "Erneut", Modifier.weight(if (u.action != null) 1.7f else 1f), onClick = onStart)
                    }
                }
                else -> Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RsButton("Später", Modifier.weight(1f), primary = false, onClick = onClose)
                    RsButton("Aktualisieren", Modifier.weight(1f), onClick = onStart)
                }
            }
        }
    }
}
