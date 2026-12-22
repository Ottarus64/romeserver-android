package at.romeserver.nativ.feature.login

import at.romeserver.nativ.design.rsPressable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.Icons
import androidx.compose.material.Icon
import at.romeserver.nativ.design.RsFont
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import at.romeserver.nativ.data.LoginException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class LoginState(
    val server: String = "",
    val user: String = "",
    val password: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    /** Quick Connect läuft: Code, den man in einer angemeldeten App eingibt */
    val quickCode: String? = null,
)

class LoginViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(LoginState(server = graph.sessions.lastServer.orEmpty()))
    val state: StateFlow<LoginState> = _state

    fun server(v: String) { _state.value = _state.value.copy(server = v, error = null) }
    fun user(v: String) { _state.value = _state.value.copy(user = v, error = null) }
    fun password(v: String) { _state.value = _state.value.copy(password = v, error = null) }

    private var quick: kotlinx.coroutines.Job? = null

    /** Quick Connect: Code holen, zeigen, alle 2 s fragen, ob er bestätigt wurde – dann anmelden */
    fun quick() {
        val st = _state.value
        if (st.busy || st.server.isBlank()) return
        _state.value = st.copy(busy = true, error = null)
        quick = viewModelScope.launch {
            val url = graph.repo.findServer(st.server).url
            if (url == null) { _state.value = _state.value.copy(busy = false, error = "Server nicht gefunden."); return@launch }
            runCatching {
                val (secret, code) = graph.repo.quickStart(url)
                _state.value = _state.value.copy(busy = false, quickCode = code)
                val end = System.currentTimeMillis() + 10 * 60_000   // Codes gelten am Server nur ein paar Minuten
                while (!graph.repo.quickDone(url, secret)) {
                    if (System.currentTimeMillis() > end) throw LoginException("Code abgelaufen, bitte neu anfordern.")
                    kotlinx.coroutines.delay(2_000)
                }
                graph.repo.quickLogin(url, secret)
            }.onSuccess { finish(url, it) }
                .onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) _state.value = _state.value.copy(busy = false, quickCode = null, error = e.message ?: "Quick Connect fehlgeschlagen") }
        }
    }

    fun cancelQuick() { quick?.cancel(); quick = null; _state.value = _state.value.copy(busy = false, quickCode = null) }

    private fun finish(url: String, s: at.romeserver.nativ.data.Session) {
        // Wege gelten je Server: erst den neuen wählen, dann einrichten
        graph.conn.select(url)
        graph.scope.launch { runCatching { graph.conn.autoSetup(url) } }
        val switching = graph.sessions.session.value != null
        // neuer Benutzer aus den Einstellungen: danach wieder dort stehen
        if (switching) graph.landing = at.romeserver.nativ.ui.Route.Settings
        graph.sessions.save(s)
        if (switching) graph.userChanged()
    }

    fun submit() {
        val st = _state.value
        if (st.busy || st.server.isBlank() || st.user.isBlank()) return
        _state.value = st.copy(busy = true, error = null)
        viewModelScope.launch {
            val found = graph.repo.findServer(st.server)
            val url = found.url
            if (url == null) {
                _state.value = _state.value.copy(busy = false, error = "Server nicht gefunden.\n" + found.errors.joinToString("\n"))
                return@launch
            }
            // Wege einrichten: diese Adresse + (falls von außen angemeldet) die Heimadresse, die der Server nennt
            runCatching { graph.repo.login(url, st.user.trim(), st.password) }
                .onSuccess { finish(url, it) }
                .onFailure { _state.value = _state.value.copy(busy = false, error = it.message ?: "Anmeldung fehlgeschlagen") }
        }
    }
}

@Composable
fun LoginRoute(graph: AppGraph, onCancel: (() -> Unit)? = null) {
    val vm: LoginViewModel = viewModel(factory = viewModelFactory { initializer { LoginViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    if (onCancel != null) at.romeserver.nativ.platform.BackHandler(onBack = onCancel)
    if (st.quickCode != null) at.romeserver.nativ.platform.BackHandler(onBack = vm::cancelQuick)
    LoginContent(st, vm::server, vm::user, vm::password, vm::submit, onCancel = onCancel, onQuick = vm::quick, onQuickCancel = vm::cancelQuick)
}

@Composable
fun LoginContent(
    st: LoginState,
    onServer: (String) -> Unit,
    onUser: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    /** „Benutzer hinzufügen“: zurück zur App, ohne jemanden anzumelden */
    onCancel: (() -> Unit)? = null,
    onQuick: () -> Unit = {},
    onQuickCancel: () -> Unit = {},
) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    // erstes leeres Feld: am Rechner gleich losschreiben (am Handy spränge sonst sofort die Tastatur auf)
    val first = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    val start = androidx.compose.runtime.remember { if (st.server.isBlank()) 0 else if (st.user.isBlank()) 1 else 2 }
    if (wide) androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    // leiser Schein in der Akzentfarbe hinter dem Zeichen – der Grund bleibt ruhig
    Box(Modifier.fillMaxSize().drawBehind {
        val at = androidx.compose.ui.geometry.Offset(size.width / 2, if (wide) size.height * 0.30f else 150.dp.toPx())
        val r = if (wide) size.height * 0.75f else size.width * 0.95f
        drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(c.accent.copy(alpha = if (wide) 0.07f else 0.11f), androidx.compose.ui.graphics.Color.Transparent), at, r), r, at)
    }) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
            val full = maxHeight
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = full).padding(horizontal = 24.dp).padding(top = if (wide) 32.dp else 72.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (wide) Arrangement.Center else Arrangement.Top,
            ) {
                Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(at.romeserver.nativ.design.RsLogoMark), contentDescription = null, modifier = Modifier.size(if (wide) 88.dp else 76.dp))
                RsText(if (onCancel != null) "Benutzer hinzufügen" else "Willkommen", Rs.type.pageTitle.copy(fontSize = 30.sp, lineHeight = 36.sp), c.text, Modifier.padding(top = 20.dp), align = TextAlign.Center)
                RsText(
                    if (onCancel != null) "Für einen anderen Server dessen Adresse eintragen" else "Melde dich bei deinem Server an",
                    Rs.type.body.copy(fontSize = 16.sp), c.textDim, Modifier.padding(top = 4.dp, bottom = 28.dp), align = TextAlign.Center, maxLines = 2,
                )
                androidx.compose.animation.AnimatedContent(
                    st.quickCode, Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                    transitionSpec = { fadeIn(androidx.compose.animation.core.tween(220)) togetherWith fadeOut(androidx.compose.animation.core.tween(160)) },
                    label = "quick",
                ) { code ->
                    if (code != null) QuickCode(code, onQuickCancel)
                    else Column {
                        // die drei Angaben gehören zusammen: eine Karte, feine Linien dazwischen
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface)) {
                            LoginField(st.server, onServer, "Server", "z. B. 192.168.1.5:8096", Icons.Rounded.Dns, KeyboardType.Uri, focus = first.takeIf { start == 0 })
                            FieldLine()
                            LoginField(st.user, onUser, "Benutzername", "", Icons.Rounded.Person, KeyboardType.Text, focus = first.takeIf { start == 1 })
                            FieldLine()
                            LoginField(st.password, onPassword, "Passwort", "", Icons.Rounded.Lock, KeyboardType.Password, secret = true, focus = first.takeIf { start == 2 }, onDone = onSubmit)
                        }
                        // der Text bleibt beim Ausblenden stehen, sonst fiele das Feld leer zusammen
                        val msg = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
                        if (st.error != null) msg.value = st.error
                        AnimatedVisibility(st.error != null, enter = fadeIn() + androidx.compose.animation.expandVertically(), exit = fadeOut() + androidx.compose.animation.shrinkVertically()) {
                            Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.danger.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 11.dp)) {
                                Icon(Icons.Rounded.ErrorOutline, null, tint = c.danger, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                RsText(msg.value, Rs.type.body.copy(fontSize = 14.sp, lineHeight = 20.sp), c.text, Modifier.weight(1f), maxLines = 8)
                            }
                        }
                        val ready = !st.busy && st.server.isNotBlank() && st.user.isNotBlank()
                        Row(
                            Modifier.padding(top = 20.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(if (ready || st.busy) c.accentFill else c.button)
                                .then(if (ready) Modifier.rsPressable(onSubmit) else Modifier),
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (st.busy) {
                                androidx.compose.material.CircularProgressIndicator(Modifier.size(18.dp), color = c.onAccent, strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                            }
                            RsText(if (st.busy) "Verbinde …" else "Anmelden", Rs.type.button.copy(fontSize = 16.sp), if (ready || st.busy) c.onAccent else c.textDim)
                        }
                        val quickOn = !st.busy && st.server.isNotBlank()
                        Row(
                            Modifier.padding(top = 10.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).then(if (quickOn) Modifier.rsPressable(onQuick) else Modifier),
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val tint = if (quickOn) c.accentText else c.textDim.copy(alpha = 0.6f)
                            Icon(Icons.Rounded.Devices, null, tint = tint, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(9.dp))
                            RsText("Ohne Passwort mit Quick Connect", Rs.type.button, tint)
                        }
                    }
                }
            }
        }
    }
}

/** feine Linie zwischen zwei Feldern, erst ab dem Text */
@Composable
private fun FieldLine() = Box(Modifier.padding(start = 54.dp).fillMaxWidth().height(1.dp).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.07f)))

/** Feld der Anmeldung: Zeichen, kleine Beschriftung, Eingabe – das aktive Feld trägt sein Zeichen im Akzent */
@Composable
private fun LoginField(
    value: String, onChange: (String) -> Unit, label: String, hint: String, icon: androidx.compose.ui.graphics.vector.ImageVector, type: KeyboardType,
    secret: Boolean = false, focus: androidx.compose.ui.focus.FocusRequester? = null, onDone: () -> Unit = {},
) {
    val c = Rs.colors
    val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    var show by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(64.dp).background(if (focused) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.035f) else androidx.compose.ui.graphics.Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            value, onChange, singleLine = true, interactionSource = src,
            textStyle = Rs.type.body.copy(fontSize = 16.sp, color = c.text), cursorBrush = SolidColor(c.accent),
            visualTransformation = if (secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = if (secret) ImeAction.Done else ImeAction.Next, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.weight(1f).then(if (focus != null) Modifier.focusRequester(focus) else Modifier).semantics { contentDescription = label },
            decorationBox = { inner ->
                Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 18.dp, end = if (secret) 4.dp else 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = if (focused) c.accentText else c.textDim, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        RsText(label, Rs.type.cardSub.copy(fontSize = 12.sp, lineHeight = 16.sp), c.textDim)
                        Box {
                            if (value.isEmpty() && hint.isNotEmpty()) RsText(hint, Rs.type.body.copy(fontSize = 16.sp), c.textDim.copy(alpha = 0.55f))
                            inner()
                        }
                    }
                }
            },
        )
        if (secret && value.isNotEmpty()) Box(Modifier.padding(end = 8.dp).size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).rsPressable { show = !show }, contentAlignment = Alignment.Center) {
            Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Passwort verbergen" else "Passwort anzeigen", tint = c.textDim, modifier = Modifier.size(20.dp))
        }
    }
}

/** Quick Connect: großer Code, darunter, wo man ihn eingibt; tippt man ihn dort ein, geht es von selbst weiter */
@Composable
private fun QuickCode(code: String, onCancel: () -> Unit) {
    val c = Rs.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        RsText("Dein Code", Rs.type.cardSub, c.textDim)
        androidx.compose.foundation.text.BasicText(
            code.chunked(3).joinToString(" "),
            Modifier.padding(vertical = 10.dp),
            style = androidx.compose.ui.text.TextStyle(fontFamily = RsFont.family, fontSize = 40.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 4.sp, color = c.text),
        )
        RsText(
            "Öffne Jellyfin auf einem Gerät, auf dem du angemeldet bist, und gib den Code unter Einstellungen → Quick Connect ein.",
            Rs.type.cardSub.copy(lineHeight = 19.sp), c.textDim, align = TextAlign.Center, maxLines = 4,
        )
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material.CircularProgressIndicator(Modifier.size(16.dp), color = c.accent, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            RsText("Warte auf Bestätigung …", Rs.type.cardSub, c.textDim)
        }
        RsButton("Abbrechen", Modifier.padding(top = 16.dp).fillMaxWidth(), primary = false, onClick = onCancel)
    }
}

/** Eingabefeld der App (Anmeldung, Verbindung) – bg: Fläche, z. B. heller innerhalb einer Karte */
@Composable
fun RsField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    type: KeyboardType,
    ime: ImeAction,
    secret: Boolean = false,
    onDone: () -> Unit = {},
    bg: androidx.compose.ui.graphics.Color? = null,
) {
    val c = Rs.colors
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = Rs.type.body.copy(color = c.text),
        cursorBrush = SolidColor(c.accent),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ime, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(bg ?: c.surface).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) RsText(placeholder, Rs.type.body, c.textDim)
                inner()
            }
        },
    )
}
