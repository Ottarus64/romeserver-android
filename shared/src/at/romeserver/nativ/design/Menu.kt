package at.romeserver.nativ.design

import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Menü einer Karte (langes Drücken) und kurzer Hinweis mit „Rückgängig“ – beide ruhig, im Stil der übrigen Blätter.
 */

/** Blatt von unten: Bild und Titel der Karte, darunter die Aktionen als große Zeilen */
@Composable
fun CardMenuSheet(m: CardMenu, onDismiss: () -> Unit) {
    val c = Rs.colors
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val shape = sheetShape()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.sheetBox(560.dp).fillMaxWidth().shadow(24.dp, shape).clip(shape).background(c.bg).border(1.dp, Color.White.copy(alpha = 0.06f), shape)
                .rsPressable {}.padding(bottom = bottom + 10.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(at.romeserver.nativ.design.gripTint(0.26f)))
            }
            Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (m.imageUrl != null) {
                    Box(Modifier.width(96.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(c.surface)) { RsImage(m.imageUrl, Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(14.dp))
                }
                Column(Modifier.weight(1f)) {
                    RsText(m.title, Rs.type.button.copy(fontSize = 16.sp), c.text, maxLines = 2)
                    m.subtitle?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 1.dp), maxLines = 5) }
                }
            }
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
            m.actions.forEach { a ->
                val col = if (a.danger) Color(0xFFE5484D) else c.text
                Row(
                    Modifier.fillMaxWidth().rsPressable { onDismiss(); a.onClick() }.padding(horizontal = 20.dp).height(54.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(a.icon, null, tint = col, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(16.dp))
                    RsText(a.label, Rs.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), col)
                }
            }
        }
    }
}

/** Hinweis unten (über der Leiste): Text, rechts die Aktion */
@Composable
fun ToastBar(t: Toast, modifier: Modifier = Modifier, onAction: () -> Unit) {
    val c = Rs.colors
    Row(
        modifier.widthIn(max = 520.dp).shadow(16.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(c.surface2)
            .border(1.dp, c.border, RoundedCornerShape(14.dp)).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RsText(t.text, Rs.type.body.copy(fontSize = 14.5.sp), c.text, Modifier.weight(1f, fill = false).padding(vertical = 6.dp))
        if (t.action != null) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.height(36.dp).clip(RsShapes.pill).rsPressable(onAction).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                RsText(t.action, Rs.type.button.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold), c.accentText)
            }
        }
    }
}

/** gesehen/ungesehen im Menü; Angefangenes bekommt beides – „ungesehen“ setzt es ganz zurück */
fun seenActions(played: Boolean, begun: Boolean, mark: (Boolean) -> Unit): List<MenuAction> = buildList {
    if (!played) add(MenuAction("Als gesehen markieren", androidx.compose.material.icons.Icons.Rounded.Check) { mark(true) })
    if (played || begun) add(MenuAction("Als ungesehen markieren", androidx.compose.material.icons.Icons.Rounded.RemoveDone) { mark(false) })
}
