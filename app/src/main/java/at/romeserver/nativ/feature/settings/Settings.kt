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
import at.romeserver.nativ.data.PlaySettings
import at.romeserver.nativ.data.SkipMode
import at.romeserver.nativ.update.UpdateState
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
    /** Romeserver-Vermittler (Anfragen, Downloads): eingetragen oder leer = automatisch (auto zeigt, welche Adresse dann gilt) */
    val api: String = "",
    val apiAuto: String = "",
    val testApi: Pair<Boolean, String>? = null,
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
    var api by remember { mutableStateOf(graph.rs.override) }
    var testApi by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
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
        dirty = at.romeserver.nativ.data.Connection.normalize(local) != graph.conn.local || at.romeserver.nativ.data.Connection.normalize(ts) != graph.conn.tailscale ||
            api.trim() != graph.rs.override,
        api = api, apiAuto = graph.rs.base()?.takeIf { graph.rs.override.isBlank() }.orEmpty(), testApi = testApi,
    )
    val session = graph.sessions.session.value
    val avatar by produceState<String?>(null) { value = session?.let { runCatching { graph.repo.userImage(it) }.getOrNull() } }
    val play by graph.play.state.collectAsStateWithLifecycle()
    val update by graph.updater.state.collectAsStateWithLifecycle()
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
        onLogout = { graph.rs.reset(); graph.sessions.clear() },
        back = back,
        conn = conn,
        onLocal = { local = it; test = null to test.second },
        onTailscale = { ts = it; test = test.first to null },
        onApi = { api = it; testApi = null },
        // erst prüfen, dann speichern – so sieht man sofort, ob ein Weg stimmt; gespeichert wird auch, wenn einer gerade nicht
        // erreichbar ist (z. B. Tailscale-Adresse zu Hause eingetragen)
        onCheck = {
            if (!testing) scope.launch {
                testing = true
                val (a, b) = graph.conn.test(local, ts)
                test = res(a) to res(b)
                graph.conn.save(local, ts)
                // Vermittler: eintragen (leer = automatisch) und gleich nachsehen, ob er antwortet
                graph.rs.override = api.trim().let { v -> if (v.isEmpty() || v.startsWith("http")) v else "http://$v" }
                api = graph.rs.override
                val t0 = android.os.SystemClock.elapsedRealtime()
                testApi = runCatching { graph.rs.raw("GET", "/ping") }.fold(
                    { true to "erreichbar · ${android.os.SystemClock.elapsedRealtime() - t0} ms" },
                    { e -> false to (e.message ?: "nicht erreichbar") },
                )
                graph.rs.refreshMe()
                testing = false
            }
        },
        play = play,
        onPlay = graph.play::set,
        update = update,
        onUpdateCheck = { graph.updater.check(force = true) },
        onUpdateStart = graph.updater::start,
        onUpdateCancel = graph.updater::cancel,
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
    onApi: (String) -> Unit = {},
    onCheck: () -> Unit = {},
    play: PlaySettings = PlaySettings(),
    onPlay: (PlaySettings) -> Unit = {},
    update: UpdateState = UpdateState.Idle,
    onUpdateCheck: () -> Unit = {},
    onUpdateStart: () -> Unit = {},
    onUpdateCancel: () -> Unit = {},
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

        // App: Version und Updates (aus der App heraus, wie bisher)
        Section("App")
        UpdateCard(update, onUpdateCheck, onUpdateStart, onUpdateCancel)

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
            // Vermittler für Anfragen und Downloads: meist automatisch (gleicher Rechner, Port 8099)
            ConnField("Vermittler (Anfragen & Downloads)", conn.api, if (conn.apiAuto.isNotEmpty()) "Automatisch · ${conn.apiAuto}" else "Automatisch · Port 8099", conn.testApi, onApi)
            RsButton(
                if (conn.testing) "Wird geprüft …" else if (conn.dirty) "Prüfen & speichern" else "Erneut prüfen",
                Modifier.fillMaxWidth().padding(top = 16.dp), enabled = !conn.testing, primary = conn.dirty, onClick = onCheck,
            )
        }

        Section("Abspielen")
        Card {
            ToggleRow("Romeserver-Intro", "Vor Filmen laufen die Intros (Plugin „Local Intros“)", play.intro) { onPlay(play.copy(intro = !play.intro)) }
            Divider()
            ToggleRow("Nächste Folge automatisch", "Nach dem Abspann geht es nach 8 Sekunden weiter", play.autoNext) { onPlay(play.copy(autoNext = !play.autoNext)) }
            Divider()
            ToggleRow("Zufällig nur Ungesehenes", "Der Zufallsknopf lässt gesehene Folgen aus", play.shuffleUnseen) { onPlay(play.copy(shuffleUnseen = !play.shuffleUnseen)) }
        }

        Section("Überspringen")
        Card {
            val modes = SkipMode.entries.map { it to it.label }
            Pick("Intro", "Vorspann von Serien und Filmen", modes, play.skipIntro) { onPlay(play.copy(skipIntro = it)) }
            Divider()
            Pick("Abspann", "Mit „Automatisch“ startet gleich die nächste Folge", modes, play.skipOutro) { onPlay(play.copy(skipOutro = it)) }
            Divider()
            Pick("Zurückspringen", "Doppeltippen links", listOf(5_000, 10_000, 15_000, 30_000).map { it to "${it / 1000} s" }, play.backMs) { onPlay(play.copy(backMs = it)) }
            Divider()
            Pick("Vorspringen", "Doppeltippen rechts", listOf(10_000, 15_000, 30_000, 60_000).map { it to "${it / 1000} s" }, play.fwdMs) { onPlay(play.copy(fwdMs = it)) }
        }

        Section("Qualität")
        Card {
            Pick("Zuhause", "Höchste Datenrate im Heimnetz (Mbit/s)", listOf(-1 to "Original", 40_000_000 to "40", 20_000_000 to "20", 10_000_000 to "10"), if (play.qHome == 0) -1 else play.qHome) { onPlay(play.copy(qHome = it)) }
            Divider()
            Pick(
                "Unterwegs", "Über Tailscale (Mbit/s) – „Auto“ misst die Leitung und passt sich an",
                listOf(0 to "Auto", -1 to "Original", 15_000_000 to "15", 8_000_000 to "8", 4_000_000 to "4"), play.qAway,
            ) { onPlay(play.copy(qAway = it)) }
        }
        RsText(
            "„Original“ spielt die Datei, wie sie ist. Darunter wandelt der Server Filme mit höherer Datenrate um. Gilt für dieses Gerät.",
            Rs.type.cardSub.copy(fontSize = 12.5.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp), maxLines = 3,
        )

        Section("Im Player")
        Card {
            ToggleRow("Helligkeit und Lautstärke wischen", "Links auf und ab: Helligkeit · rechts: Lautstärke", play.swipeLevels) { onPlay(play.copy(swipeLevels = !play.swipeLevels)) }
            Divider()
            ToggleRow("Seitlich wischen zum Spulen", "Nach links oder rechts ziehen springt im Film", play.swipeSeek) { onPlay(play.copy(swipeSeek = !play.swipeSeek)) }
            Divider()
            ToggleRow("Halten für schneller", "Gedrückt halten spielt kurz doppelt so schnell", play.holdSpeed) { onPlay(play.copy(holdSpeed = !play.holdSpeed)) }
            Divider()
            ToggleRow("Player in Titelfarbe", "Zeitleiste, Knöpfe und Menüs in der Farbe des Titels", play.playerMood) { onPlay(play.copy(playerMood = !play.playerMood)) }
            Divider()
            ToggleRow("HDR hell darstellen", "HDR und Dolby Vision folgen dem Helligkeitsregler, statt dunkel zu wirken", play.hdrBright) { onPlay(play.copy(hdrBright = !play.hdrBright)) }
        }

        Section("Untertitel")
        Card {
            SubPreview(play.subSize, play.subBg)
            Spacer(Modifier.height(4.dp))
            Pick("Größe", null, listOf(80 to "Klein", 100 to "Normal", 125 to "Groß", 150 to "Sehr groß"), play.subSize) { onPlay(play.copy(subSize = it)) }
            Divider()
            Pick("Hintergrund", null, listOf(0 to "Aus", 35 to "Leicht", 75 to "Kräftig"), play.subBg) { onPlay(play.copy(subBg = it)) }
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

        RsText("Romeserver Nativ ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}", Rs.type.cardSub.copy(fontSize = 13.sp), c.textDim, Modifier.padding(start = 20.dp, top = 28.dp))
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

/** Zeile mit Titel, Erklärung und Schalter – die ganze Zeile ist antippbar */
@Composable
private fun ToggleRow(title: String, sub: String?, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            RsText(title, Rs.type.body, c.text)
            sub?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2) }
        }
        Switch(on)
    }
}

/** Auswahl in einer Reihe (Kapseln): die gewählte in der Akzentfarbe – wie bisher */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Pick(title: String, sub: String?, options: List<Pair<T, String>>, current: T, onPick: (T) -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        RsText(title, Rs.type.body, c.text)
        sub?.let { RsText(it, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 2) }
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, label) ->
                val sel = v == current
                val bg by animateColorAsState(if (sel) c.accentFill else c.button, tween(180), label = "pick")
                Box(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(bg).rsPressable { onPick(v) }.padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) { RsText(label, Rs.type.cardTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), if (sel) Color.White else c.text) }
            }
        }
    }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(Rs.colors.border))

/** Vorschau der Untertitel auf einem dunklen Bild – so groß wie im Player (Anteil der Bildhöhe) */
@Composable
private fun SubPreview(size: Int, bg: Int) {
    Box(
        Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(12.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF3A4A5C), Color(0xFF1C232C), Color(0xFF0E1216)))),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Höhe 120 dp steht für ein Bild von ~200 dp Höhe im Querformat: Schrift wie im Player (5,8 % der Bildhöhe)
        val fs = (200f * 0.058f * size / 100f).sp
        RsText(
            "So sehen Untertitel aus.",
            androidx.compose.ui.text.TextStyle(
                fontSize = fs, fontWeight = FontWeight.Medium,
                shadow = if (bg == 0) androidx.compose.ui.graphics.Shadow(Color.Black, androidx.compose.ui.geometry.Offset(1.5f, 1.5f), 4f) else null,
            ),
            Color.White,
            Modifier.padding(bottom = 12.dp).clip(RoundedCornerShape(3.dp)).background(Color.Black.copy(alpha = bg / 100f)).padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

/** App-Version und Update: verfügbar (mit Neuerungen) · lädt (Balken) · installiert · aktuell · Fehler */
@Composable
private fun UpdateCard(u: UpdateState, onCheck: () -> Unit, onStart: () -> Unit, onCancel: () -> Unit) {
    val c = Rs.colors
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RsText("Romeserver Nativ ${BuildConfig.VERSION_NAME}", Rs.type.button.copy(fontSize = 16.sp), c.text)
                val (line, col) = when (u) {
                    UpdateState.Idle -> "Updates kommen direkt aus der App" to c.textDim
                    UpdateState.Checking -> "Wird gesucht …" to c.textDim
                    UpdateState.UpToDate -> "Du hast die neueste Version" to Color(0xFF2FBF71)
                    is UpdateState.Available -> "Version ${u.rel.version} ist da · ${u.rel.size / 1_048_576} MB" to c.accentText
                    is UpdateState.Downloading -> "Lädt … ${(u.progress * 100).toInt()} %" to c.accentText
                    is UpdateState.Ready -> (if (u.needsPermission) "Bitte „Unbekannte Apps installieren“ erlauben" else "Bereit zum Installieren") to c.accentText
                    is UpdateState.Installing -> "Wird installiert …" to c.accentText
                    is UpdateState.Failed -> u.msg to Color(0xFFE5484D)
                    is UpdateState.Updated -> "Gerade aktualisiert" to Color(0xFF2FBF71)
                }
                RsText(line, Rs.type.cardSub.copy(fontSize = 13.sp), col, Modifier.padding(top = 2.dp), maxLines = 2)
            }
        }
        // Fortschritt: ruhiger Balken in der Akzentfarbe (Platz bleibt reserviert, nichts springt)
        val p = (u as? UpdateState.Downloading)?.progress
        if (p != null) {
            val w by androidx.compose.animation.core.animateFloatAsState(p, tween(120), label = "dl")
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.button)) {
                Box(Modifier.fillMaxWidth(w.coerceIn(0.02f, 1f)).height(4.dp).background(c.accentFill))
            }
        }
        val rel = (u as? UpdateState.Available)?.rel
        if (rel != null && rel.notes.isNotEmpty()) {
            Column(Modifier.padding(top = 10.dp)) {
                rel.notes.take(5).forEach { n -> RsText("• $n", Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 2.dp), maxLines = 3) }
            }
        }
        when (u) {
            is UpdateState.Available, is UpdateState.Ready -> RsButton("Aktualisieren", Modifier.fillMaxWidth().padding(top = 14.dp), onClick = onStart)
            is UpdateState.Downloading -> RsButton("Abbrechen", Modifier.fillMaxWidth().padding(top = 14.dp), primary = false, onClick = onCancel)
            is UpdateState.Failed -> RsButton(if (u.rel != null) "Erneut versuchen" else "Nach Updates suchen", Modifier.fillMaxWidth().padding(top = 14.dp), primary = false, onClick = if (u.rel != null) onStart else onCheck)
            UpdateState.Checking, is UpdateState.Installing -> RsButton("Nach Updates suchen", Modifier.fillMaxWidth().padding(top = 14.dp), primary = false, enabled = false, onClick = {})
            else -> RsButton("Nach Updates suchen", Modifier.fillMaxWidth().padding(top = 14.dp), primary = false, onClick = onCheck)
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
