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
    /** gefundener Server: erst damit geht es zu Passwort oder Quick Connect weiter (null = Schritt 1) */
    val url: String? = null,
    val serverName: String? = null,
    /** der Server bietet Quick Connect an */
    val quickOn: Boolean = true,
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

    /** Schritt 1: Server suchen; antwortet er, weiter zur Anmeldung */
    fun next() {
        val st = _state.value
        if (st.busy || st.server.isBlank()) return
        _state.value = st.copy(busy = true, error = null)
        viewModelScope.launch {
            val found = graph.repo.findServer(st.server)
            val url = found.url
            if (url == null) {
                _state.value = _state.value.copy(busy = false, error = "Server nicht gefunden.\n" + found.errors.joinToString("\n"))
                return@launch
            }
            // Quick Connect nur anbieten, wo es eingeschaltet ist; antwortet das zäh, nicht darauf warten
            val quickOn = kotlinx.coroutines.withTimeoutOrNull(1_500) { graph.repo.quickEnabled(url) } ?: true
            _state.value = _state.value.copy(busy = false, url = url, serverName = found.name, quickOn = quickOn)
        }
    }

    /** zurück zu Schritt 1; das Passwort gehört zum alten Server */
    fun change() { quick?.cancel(); quick = null; _state.value = _state.value.copy(url = null, serverName = null, busy = false, error = null, quickCode = null, password = "") }

    /** Quick Connect: Code holen, zeigen, alle 2 s fragen, ob er bestätigt wurde – dann anmelden */
    fun quick() {
        val st = _state.value
        val url = st.url ?: return
        if (st.busy) return
        _state.value = st.copy(busy = true, error = null)
        quick = viewModelScope.launch {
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
        val url = st.url ?: return
        if (st.busy || st.user.isBlank()) return
        _state.value = st.copy(busy = true, error = null)
        viewModelScope.launch {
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
    if (st.url != null) at.romeserver.nativ.platform.BackHandler(onBack = vm::change)
    if (st.quickCode != null) at.romeserver.nativ.platform.BackHandler(onBack = vm::cancelQuick)
    LoginContent(st, vm::server, vm::user, vm::password, vm::submit, onCancel = onCancel, onNext = vm::next, onChange = vm::change, onQuick = vm::quick, onQuickCancel = vm::cancelQuick)
}

/** Schritte der Anmeldung */
private enum class Step { SERVER, ANMELDEN, CODE }

/** Anmelden in zwei Schritten: zuerst der Server, dann Passwort oder Quick Connect */
@Composable
fun LoginContent(
    st: LoginState,
    onServer: (String) -> Unit,
    onUser: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    /** „Benutzer hinzufügen“: zurück zur App, ohne jemanden anzumelden */
    onCancel: (() -> Unit)? = null,
    onNext: () -> Unit = {},
    onChange: () -> Unit = {},
    onQuick: () -> Unit = {},
    onQuickCancel: () -> Unit = {},
) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    val step = when { st.url == null -> Step.SERVER; st.quickCode != null -> Step.CODE; else -> Step.ANMELDEN }
    // leiser Schein in der Akzentfarbe hinter dem Zeichen – der Grund bleibt ruhig
    Box(Modifier.fillMaxSize().drawBehind {
        val at = androidx.compose.ui.geometry.Offset(size.width / 2, if (wide) size.height * 0.30f else 150.dp.toPx())
        val r = if (wide) size.height * 0.75f else size.width * 0.95f
        drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(c.accent.copy(alpha = if (wide) 0.07f else 0.11f), androidx.compose.ui.graphics.Color.Transparent), at, r), r, at)
    }) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
            val full = maxHeight
            Column(
                // oben angesetzt, auch am Rechner: beim Wechsel der Schritte bleiben Zeichen und Überschrift an ihrem Platz
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = full).padding(horizontal = 24.dp)
                    .padding(top = if (wide) (full * 0.5f - 300.dp).coerceAtLeast(32.dp) else 72.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(at.romeserver.nativ.design.RsLogoMark), contentDescription = null, modifier = Modifier.size(if (wide) 88.dp else 76.dp))
                RsText(if (onCancel != null) "Benutzer hinzufügen" else "Willkommen", Rs.type.pageTitle.copy(fontSize = 30.sp, lineHeight = 36.sp), c.text, Modifier.padding(top = 20.dp), align = TextAlign.Center)
                androidx.compose.animation.AnimatedContent(
                    step, Modifier.widthIn(max = 420.dp).fillMaxWidth(), label = "schritt", contentAlignment = Alignment.TopCenter,
                    transitionSpec = {
                        // vorwärts von rechts, zurück von links – nur ein kleines Stück
                        val d = if (targetState > initialState) 1 else -1
                        (fadeIn(androidx.compose.animation.core.tween(240, 60)) + androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(300)) { it / 10 * d }) togetherWith
                            (fadeOut(androidx.compose.animation.core.tween(140)) + androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(300)) { -it / 10 * d }) using
                            androidx.compose.animation.SizeTransform(clip = false)
                    },
                ) { s ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RsText(
                            when (s) { Step.SERVER -> "Mit welchem Server möchtest du dich verbinden?"; Step.ANMELDEN -> "Melde dich mit deinem Konto an"; Step.CODE -> "Anmelden mit Quick Connect" },
                            Rs.type.body.copy(fontSize = 16.sp), c.textDim, Modifier.padding(top = 4.dp, bottom = 28.dp), align = TextAlign.Center, maxLines = 2,
                        )
                        when (s) {
                            Step.SERVER -> ServerStep(st, onServer, onNext)
                            Step.ANMELDEN -> AccountStep(st, onUser, onPassword, onSubmit, onChange, onQuick)
                            // beim Hinausblenden ist der Code schon weg: den letzten stehen lassen
                            Step.CODE -> { val code = androidx.compose.runtime.remember { st.quickCode.orEmpty() }; QuickCode(st.quickCode ?: code, onQuickCancel) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerStep(st: LoginState, onServer: (String) -> Unit, onNext: () -> Unit) {
    val focus = firstFocus()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Rs.colors.surface)) {
        LoginField(st.server, onServer, "Adresse des Servers", "z. B. 192.168.1.5:8096", Icons.Rounded.Dns, KeyboardType.Uri, focus = focus, ime = ImeAction.Go, onDone = onNext)
    }
    LoginError(st.error)
    MainButton("Weiter", if (st.busy) "Suche Server …" else null, st.server.isNotBlank(), onNext)
}

@Composable
private fun AccountStep(st: LoginState, onUser: (String) -> Unit, onPassword: (String) -> Unit, onSubmit: () -> Unit, onChange: () -> Unit, onQuick: () -> Unit) {
    val c = Rs.colors
    val focus = firstFocus()
    val onUserField = androidx.compose.runtime.remember { st.user.isBlank() }
    // der gewählte Server; Antippen führt zurück
    Row(
        Modifier.padding(bottom = 12.dp).fillMaxWidth().height(60.dp).clip(RoundedCornerShape(18.dp)).background(c.surface).rsPressable(onChange).padding(start = 18.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Dns, null, tint = c.accentText, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            val addr = st.url.orEmpty().substringAfter("://")
            RsText(st.serverName ?: addr, Rs.type.body.copy(fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), c.text)
            if (st.serverName != null) RsText(addr, Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 17.sp), c.textDim)
        }
        RsText("Ändern", Rs.type.button.copy(fontSize = 14.sp), c.accentText, Modifier.padding(start = 12.dp))
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface)) {
        LoginField(st.user, onUser, "Benutzername", "", Icons.Rounded.Person, KeyboardType.Text, focus = focus.takeIf { onUserField })
        FieldLine()
        LoginField(st.password, onPassword, "Passwort", "", Icons.Rounded.Lock, KeyboardType.Password, secret = true, focus = focus.takeIf { !onUserField }, onDone = onSubmit)
    }
    LoginError(st.error)
    MainButton("Anmelden", if (st.busy) "Verbinde …" else null, st.user.isNotBlank(), onSubmit)
    if (!st.quickOn) return
    Row(Modifier.padding(vertical = 18.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val line = Modifier.weight(1f).height(1.dp).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f))
        Box(line); RsText("oder", Rs.type.cardSub, c.textDim, Modifier.padding(horizontal = 14.dp)); Box(line)
    }
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(c.button).then(if (st.busy) Modifier else Modifier.rsPressable(onQuick)),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Devices, null, tint = c.accentText, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        RsText("Quick Connect", Rs.type.button.copy(fontSize = 16.sp), c.text)
    }
    RsText("Ohne Passwort: Code auf einem Gerät bestätigen, auf dem du schon angemeldet bist.", Rs.type.cardSub.copy(fontSize = 13.sp, lineHeight = 18.sp), c.textDim, Modifier.padding(top = 10.dp, start = 12.dp, end = 12.dp), maxLines = 3, align = TextAlign.Center)
}

/** am Rechner gleich losschreiben; am Handy spränge sonst sofort die Tastatur auf */
@Composable
private fun firstFocus(): androidx.compose.ui.focus.FocusRequester {
    val f = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    if (Rs.layout.wide) androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { f.requestFocus() } }
    return f
}

@Composable
private fun LoginError(error: String?) {
    val c = Rs.colors
    // der Text bleibt beim Ausblenden stehen, sonst fiele das Feld leer zusammen
    val msg = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    if (error != null) msg.value = error
    AnimatedVisibility(error != null, enter = fadeIn() + androidx.compose.animation.expandVertically(), exit = fadeOut() + androidx.compose.animation.shrinkVertically()) {
        Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.danger.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 11.dp)) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = c.danger, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            RsText(msg.value, Rs.type.body.copy(fontSize = 14.sp, lineHeight = 20.sp), c.text, Modifier.weight(1f), maxLines = 8)
        }
    }
}

/** großer Knopf eines Schritts; [busy]: was gerade läuft */
@Composable
private fun MainButton(label: String, busy: String?, on: Boolean, onClick: () -> Unit) {
    val c = Rs.colors
    val lit = on || busy != null
    Row(
        Modifier.padding(top = 20.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(if (lit) c.accentFill else c.button)
            .then(if (on && busy == null) Modifier.rsPressable(onClick) else Modifier),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy != null) {
            androidx.compose.material.CircularProgressIndicator(Modifier.size(18.dp), color = c.onAccent, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        }
        RsText(busy ?: label, Rs.type.button.copy(fontSize = 16.sp), if (lit) c.onAccent else c.textDim)
    }
}

/** feine Linie zwischen zwei Feldern, erst ab dem Text */
@Composable
private fun FieldLine() = Box(Modifier.padding(start = 54.dp).fillMaxWidth().height(1.dp).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.07f)))

/** Feld der Anmeldung: Zeichen, kleine Beschriftung, Eingabe – das aktive Feld trägt sein Zeichen im Akzent */
@Composable
private fun LoginField(
    value: String, onChange: (String) -> Unit, label: String, hint: String, icon: androidx.compose.ui.graphics.vector.ImageVector, type: KeyboardType,
    secret: Boolean = false, focus: androidx.compose.ui.focus.FocusRequester? = null,
    ime: ImeAction = if (secret) ImeAction.Done else ImeAction.Next, onDone: () -> Unit = {},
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
            keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ime, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { onDone() }, onGo = { onDone() }),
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
        at.romeserver.nativ.design.CodeBoxes(code, Modifier.padding(top = 14.dp, bottom = 18.dp))
        RsText(
            "Öffne Romeserver oder Jellyfin auf einem Gerät, auf dem du angemeldet bist, und gib den Code unter Einstellungen → Quick Connect ein.",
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
