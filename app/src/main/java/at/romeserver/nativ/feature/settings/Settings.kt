package at.romeserver.nativ.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.BuildConfig
import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.LookPrefs
import at.romeserver.nativ.data.MoodMode
import at.romeserver.nativ.design.HeaderCircle
import at.romeserver.nativ.design.Palette
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsImage
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable

/** Verbindung (Heimnetz/Tailscale) für die Anzeige – zustandslos, damit sie ohne Server fotografiert werden kann */
data class ConnUi(
    /** „Im Heimnetz · 12 ms“ */
    val status: String = "Nur die Anmelde-Adresse",
    /** 0 = aus/prüft, 1 = Heimnetz, 2 = Tailscale, 3 = offline */
    val kind: Int = 0,
    val local: String = "",
    val tailscale: String = "",
    /** Ergebnis der letzten Prüfung je Feld: (ok, Text) */
    val testLocal: Pair<Boolean, String>? = null,
    val testTailscale: Pair<Boolean, String>? = null,
    val testing: Boolean = false,
    val dirty: Boolean = false,
)

private fun shortAddr(a: String?) = a?.removePrefix("http://").orEmpty()

@Composable
fun SettingsRoute(graph: AppGraph, back: () -> Unit) {
    val look by graph.look.look.collectAsStateWithLifecycle()
    val cs by graph.conn.state.collectAsStateWithLifecycle()
    var local by remember { mutableStateOf(shortAddr(graph.conn.local)) }
    var ts by remember { mutableStateOf(shortAddr(graph.conn.tailscale)) }
    var test by remember { mutableStateOf<Pair<Pair<Boolean, String>?, Pair<Boolean, String>?>>(null to null) }
    var testing by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun res(p: at.romeserver.nativ.data.Connection.Probe?): Pair<Boolean, String>? = p?.let {
        if (it.ok) true to "erreichbar · ${it.ms} ms" + (it.name.takeIf { n -> n.isNotBlank() }?.let { n -> " · $n" } ?: "") else false to (it.why ?: "nicht erreichbar")
    }
    val conn = ConnUi(
        status = when (val s = cs) {
            is at.romeserver.nativ.data.Connection.State.Online -> (if (s.kind == at.romeserver.nativ.data.Connection.Kind.LOCAL) "Im Heimnetz" else "Über Tailscale") + " · ${s.ms} ms"
            at.romeserver.nativ.data.Connection.State.Offline -> "Server gerade nicht erreichbar"
            at.romeserver.nativ.data.Connection.State.Probing -> "Wird geprüft …"
            at.romeserver.nativ.data.Connection.State.Off -> "Nur die Anmelde-Adresse"
        },
        kind = when (val s = cs) {
            is at.romeserver.nativ.data.Connection.State.Online -> if (s.kind == at.romeserver.nativ.data.Connection.Kind.LOCAL) 1 else 2
            at.romeserver.nativ.data.Connection.State.Offline -> 3
            else -> 0
        },
        local = local, tailscale = ts, testLocal = test.first, testTailscale = test.second, testing = testing,
        dirty = at.romeserver.nativ.data.Connection.normalize(local) != graph.conn.local || at.romeserver.nativ.data.Connection.normalize(ts) != graph.conn.tailscale,
    )
    val session = graph.sessions.session.value
    val avatar by produceState<String?>(null) { value = session?.let { runCatching { graph.repo.userImage(it) }.getOrNull() } }
    var rows by remember {
        mutableStateOf(graph.prefs.getString("rs-home-rows", null)?.split(',')?.filter { it.isNotBlank() } ?: JellyfinRepo.DEFAULT)
    }
    SettingsContent(
        look = look,
        userName = session?.userName.orEmpty(),
        server = session?.server.orEmpty(),
        avatarUrl = avatar,
        rows = rows,
        onLook = graph.look::set,
        onRows = { r -> rows = r; graph.prefs.edit().putString("rs-home-rows", r.joinToString(",")).apply() },
        onLogout = { graph.sessions.clear() },
        back = back,
        conn = conn,
        onLocal = { local = it; test = null to test.second },
        onTailscale = { ts = it; test = test.first to null },
        // erst prüfen, dann speichern – so sieht man sofort, ob ein Weg stimmt; gespeichert wird auch, wenn einer gerade nicht
        // erreichbar ist (z. B. Tailscale-Adresse zu Hause eingetragen)
        onCheck = {
            if (!testing) scope.launch {
                testing = true
                val (a, b) = graph.conn.test(local, ts)
                test = res(a) to res(b)
                graph.conn.save(local, ts)
                testing = false
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsContent(
    look: LookPrefs,
    userName: String,
    server: String,
    avatarUrl: String?,
    rows: List<String>,
    onLook: (LookPrefs) -> Unit,
    onRows: (List<String>) -> Unit,
    onLogout: () -> Unit,
    back: () -> Unit,
    conn: ConnUi = ConnUi(),
    onLocal: (String) -> Unit = {},
    onTailscale: (String) -> Unit = {},
    onCheck: () -> Unit = {},
) {
    val c = Rs.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = top + 16.dp, bottom = bottom + 32.dp)) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            HeaderCircle(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(14.dp))
            RsText("Einstellungen", Rs.type.pageTitle, c.text)
        }

        // Profil
        Card(Modifier.padding(top = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                    if (avatarUrl != null) RsImage(avatarUrl, Modifier.fillMaxSize()) else RsText(userName.take(1).uppercase(), Rs.type.pageTitle, c.accentText)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    RsText(userName, Rs.type.button.copy(fontSize = 17.sp), c.text)
                    RsText(server, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim)
                }
            }
            RsButton("Abmelden", Modifier.fillMaxWidth().padding(top = 16.dp), primary = false, onClick = onLogout)
        }

        // Verbindung: zu Hause direkt, unterwegs über Tailscale – die App wechselt selbst
        Section("Verbindung")
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val dot by animateColorAsState(
                    when (conn.kind) { 1 -> Color(0xFF2FBF71); 2 -> Color(0xFF5B8DEF); 3 -> Color(0xFFE5484D); else -> c.textDim },
                    tween(250), label = "punkt",
                )
                Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(10.dp))
                RsText(conn.status, Rs.type.button.copy(fontSize = 15.5.sp), c.text)
            }
            RsText(
                "Zu Hause nimmt die App die Heimnetz-Adresse, unterwegs Tailscale. Gewechselt wird von selbst – Reihen und Wiedergaben laufen weiter.",
                Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 8.dp), maxLines = 4,
            )
            ConnField("Heimnetz", conn.local, "z. B. 192.168.68.50:8096", conn.testLocal, onLocal)
            ConnField("Tailscale", conn.tailscale, "z. B. 100.101.102.103:8096 oder server.tail1234.ts.net", conn.testTailscale, onTailscale)
            RsButton(
                if (conn.testing) "Wird geprüft …" else if (conn.dirty) "Prüfen & speichern" else "Erneut prüfen",
                Modifier.fillMaxWidth().padding(top = 16.dp), enabled = !conn.testing, primary = conn.dirty, onClick = onCheck,
            )
        }

        Section("Akzentfarbe")
        Card {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Palette.accents.forEach { a ->
                    val sel = a.name == look.accent
                    val ring by animateDpAsState(if (sel) 3.dp else 0.dp, tween(200), label = "ring")
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).border(ring, Color.White.copy(alpha = 0.9f), CircleShape)
                            .padding(if (sel) 5.dp else 0.dp).clip(CircleShape).background(a.fill)
                            .rsPressable { onLook(look.copy(accent = a.name)) },
                        contentAlignment = Alignment.Center,
                    ) { if (sel) Icon(Icons.Rounded.Check, a.name, tint = Color.White, modifier = Modifier.size(20.dp)) }
                }
            }
            RsText(look.accent, Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), c.accentText, Modifier.padding(top = 12.dp))
        }

        Section("Hintergrund")
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Palette.grounds.forEach { g ->
                    val sel = g.key == look.ground
                    val bc by animateColorAsState(if (sel) c.accent else c.border, tween(200), label = "b")
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).border(2.dp, bc, RoundedCornerShape(14.dp)).background(g.bg)
                            .clickable { onLook(look.copy(ground = g.key)) }.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(7.dp)).background(g.surface2))
                        RsText(g.label, Rs.type.cardTitle.copy(fontWeight = FontWeight.SemiBold), if (sel) c.accentText else c.text, Modifier.padding(top = 8.dp))
                    }
                }
            }
        }

        Section("Farbstimmung")
        Card {
            MoodMode.entries.forEachIndexed { i, m ->
                val sel = m == look.mood
                Row(Modifier.fillMaxWidth().clickable { onLook(look.copy(mood = m)) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (sel) c.accent else c.textDim, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (sel) Box(Modifier.size(11.dp).clip(CircleShape).background(c.accent)) }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        RsText(m.label, Rs.type.button, c.text)
                        RsText(m.hint, Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, maxLines = 2)
                    }
                }
                if (i < MoodMode.entries.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            }
        }

        Section("Startseite")
        Card {
            JellyfinRepo.ALL.forEachIndexed { i, (k, label) ->
                val on = k in rows
                Row(
                    Modifier.fillMaxWidth().clickable {
                        // Reihenfolge bleibt die feste (wie im Web), nur an/aus
                        onRows(JellyfinRepo.ALL.map { it.first }.filter { key -> if (key == k) !on else key in rows })
                    }.padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RsText(label, Rs.type.body, c.text, Modifier.weight(1f))
                    Switch(on)
                }
                if (i < JellyfinRepo.ALL.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            }
        }

        RsText("Romeserver Nativ ${BuildConfig.VERSION_NAME}", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(start = 20.dp, top = 28.dp))
    }
}

@Composable
private fun ConnField(label: String, value: String, hint: String, result: Pair<Boolean, String>?, onChange: (String) -> Unit) {
    val c = Rs.colors
    RsText(label, Rs.type.cardSub.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), c.textDim, Modifier.padding(top = 16.dp, bottom = 6.dp, start = 2.dp))
    at.romeserver.nativ.feature.login.RsField(
        value, onChange, hint, androidx.compose.ui.text.input.KeyboardType.Uri, androidx.compose.ui.text.input.ImeAction.Done, bg = c.surface2,
    )
    // Ergebnis darunter; die Zeile ist immer da (leer), damit nach dem Prüfen nichts springt
    Row(Modifier.padding(top = 6.dp, start = 2.dp).height(18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (result != null) {
            val col = if (result.first) Color(0xFF2FBF71) else Color(0xFFE5484D)
            RsText((if (result.first) "✓ " else "✕ ") + result.second, Rs.type.cardSub.copy(fontSize = 12.5.sp), col)
        }
    }
}

@Composable
private fun Section(title: String) {
    RsText(title, Rs.type.cardSub.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), Rs.colors.textDim, Modifier.padding(start = 20.dp, top = 28.dp, bottom = 10.dp))
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.padding(horizontal = 14.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Rs.colors.surface).padding(16.dp)) { content() }
}

/** Schalter in der Akzentfarbe, gleitet weich */
@Composable
private fun Switch(on: Boolean) {
    val c = Rs.colors
    val track by animateColorAsState(if (on) c.accentFill else c.button, tween(180), label = "t")
    val x by animateDpAsState(if (on) 20.dp else 2.dp, tween(180), label = "x")
    Box(Modifier.width(46.dp).height(28.dp).clip(RoundedCornerShape(14.dp)).background(track)) {
        Box(Modifier.offset(x = x, y = 2.dp).size(24.dp).clip(CircleShape).background(Color.White))
    }
}
