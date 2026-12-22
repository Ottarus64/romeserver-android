package at.romeserver.nativ.feature.home

import at.romeserver.nativ.design.sheetBox
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.settings.HomeRowsEditor

/**
 * Blatt „Startseite anpassen“ (zustandslos): Reihen am Griff verschieben, ein- und ausblenden. Kommt von unten über die
 * Startseite – kein Sprung in die Einstellungen; jede Änderung gilt sofort, die Seite dahinter ordnet sich mit um.
 */
@Composable
fun HomeEditSheet(rows: List<String>, onRows: (List<String>) -> Unit, onDone: () -> Unit) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val shape = at.romeserver.nativ.design.sheetShape()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.sheetBox(640.dp).fillMaxWidth().heightIn(max = at.romeserver.nativ.platform.screenDp().height - top - 40.dp - if (at.romeserver.nativ.design.Rs.layout.wide) 60.dp else 0.dp)
                .shadow(24.dp, shape).clip(shape).background(c.bg).border(1.dp, Color.White.copy(alpha = 0.06f), shape)
                .rsPressable {},
        ) {
            Box(Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(at.romeserver.nativ.design.gripTint(0.26f)))
            }
            RsText("Startseite anpassen", Rs.type.sectionTitle.copy(fontSize = 22.sp, lineHeight = 27.sp), c.text, Modifier.padding(horizontal = 22.dp))
            RsText(
                "Ziehen ändert die Reihenfolge, Tippen blendet ein oder aus.",
                Rs.type.cardSub.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(start = 22.dp, end = 22.dp, top = 4.dp, bottom = 12.dp), maxLines = 2,
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                HomeRowsEditor(rows, onRows)
                Spacer(Modifier.height(14.dp))
            }
            RsButton("Fertig", Modifier.padding(start = 20.dp, end = 20.dp, bottom = bottom + 14.dp).fillMaxWidth(), onClick = onDone)
        }
    }
}
