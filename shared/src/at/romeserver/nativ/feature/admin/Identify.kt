package at.romeserver.nativ.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.RemoteHit
import at.romeserver.nativ.design.LocalToast
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.Toast
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.design.sheetBox
import at.romeserver.nativ.design.sheetShape
import at.romeserver.nativ.feature.requests.SmallButton
import kotlinx.coroutines.launch

@Immutable data class IdentifyState(val hits: List<RemoteHit>? = null, val busy: Boolean = false, val err: String? = null, val applying: String? = null)

/**
 * „Neu zuordnen“ (Admin, Detailseite): falsch erkannter Film oder Serie – Name und Jahr anpassen, suchen, den richtigen
 * Treffer antippen. Angaben und Bilder werden dann ganz ersetzt.
 */
@Composable
fun IdentifySheet(graph: AppGraph, itemId: String, series: Boolean, name: String, year: Int?, onDone: () -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    var st by remember { mutableStateOf(IdentifyState()) }
    fun search(n: String, y: Int?) {
        st = st.copy(busy = true, err = null)
        scope.launch {
            st = runCatching { graph.admin.identifySearch(itemId, series, n, y) }
                .fold({ IdentifyState(it) }, { e -> st.copy(busy = false, err = e.message) })
        }
    }
    LaunchedEffect(Unit) { search(name, year) }
    IdentifyContent(
        st, name, year?.toString().orEmpty(), series, onSearch = ::search, onDismiss = onDismiss,
        onPick = { h ->
            st = st.copy(applying = h.key)
            scope.launch {
                runCatching { graph.admin.identifyApply(itemId, h.key) }
                    .onSuccess { toast(Toast("Zugeordnet: ${h.name} – Angaben und Bilder werden neu geladen")); onDone() }
                    .onFailure { e -> st = st.copy(applying = null); toast(Toast(e.message ?: "Hat nicht geklappt")) }
            }
        },
    )
}

@Composable
fun IdentifyContent(
    st: IdentifyState, name0: String, year0: String, series: Boolean,
    onSearch: (String, Int?) -> Unit = { _, _ -> }, onPick: (RemoteHit) -> Unit = {}, onDismiss: () -> Unit = {},
) {
    val c = Rs.colors
    var name by remember { mutableStateOf(name0) }
    var year by remember { mutableStateOf(year0) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).rsPressable(onDismiss), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.sheetBox(720.dp).fillMaxWidth().clip(sheetShape()).background(c.surface).rsPressable {}.padding(top = 18.dp, bottom = 18.dp)) {
            Column(Modifier.padding(horizontal = 18.dp)) {
                RsText("Neu zuordnen", Rs.type.sectionTitle.copy(fontSize = 20.sp), c.text)
                RsText(if (series) "Die richtige Serie wählen – Angaben, Bilder und Folgen werden neu geholt." else "Den richtigen Film wählen – Angaben und Bilder werden neu geholt.", Rs.type.body.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 4.dp), maxLines = 3)
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(name, { name = it }, "Titel") { onSearch(name, year.toIntOrNull()) } }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.width(92.dp)) { Field(year, { v -> year = v.filter { it.isDigit() }.take(4) }, "Jahr") { onSearch(name, year.toIntOrNull()) } }
                    Spacer(Modifier.width(8.dp))
                    SmallButton("Suchen", primary = true) { onSearch(name, year.toIntOrNull()) }
                }
            }
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 160.dp, max = 460.dp)) {
                val hits = st.hits
                when {
                    st.err != null -> RsText(st.err, Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(18.dp))
                    hits == null -> Unit
                    hits.isEmpty() -> RsText("Nichts gefunden. Titel kürzer oder auf Englisch probieren, Jahr weglassen.", Rs.type.body.copy(fontSize = 14.sp), c.textDim, Modifier.padding(18.dp), maxLines = 3)
                    else -> LazyColumn(Modifier.fillMaxWidth()) {
                        items(hits, key = { it.key }) { h ->
                            Row(Modifier.fillMaxWidth().rsPressable { if (st.applying == null) onPick(h) }.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.width(54.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(7.dp)).background(c.surface2)) { RsImage(h.image, Modifier.fillMaxSize()) }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    RsText(h.name + (h.year?.let { " ($it)" } ?: ""), Rs.type.button.copy(fontSize = 15.5.sp), c.text, maxLines = 2)
                                    h.provider?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 12.sp), c.accentText) }
                                    h.overview?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 12.5.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2) }
                                }
                                if (st.applying == h.key) androidx.compose.material.CircularProgressIndicator(Modifier.padding(start = 8.dp, top = 10.dp).width(20.dp), color = c.accent, strokeWidth = 2.dp)
                            }
                        }
                    }
                }
                if (st.busy) androidx.compose.material.LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter), color = c.accentFill, backgroundColor = Color.Transparent)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) { SmallButton("Schließen", onClick = onDismiss) }
        }
    }
}
