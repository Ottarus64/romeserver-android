package at.romeserver.nativ.feature.login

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
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 24.dp).padding(top = 72.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(at.romeserver.nativ.design.RsLogoMark), contentDescription = null, modifier = Modifier.size(76.dp))
            Spacer(Modifier.height(6.dp))
            RsText(if (onCancel != null) "Benutzer hinzufügen" else "Mit Server verbinden", Rs.type.pageTitle, Rs.colors.text, align = TextAlign.Center)
            RsText(
                if (onCancel != null) "Für einen anderen Server dessen Adresse eintragen" else "Adresse deines Jellyfin-Servers und deine Anmeldung",
                Rs.type.body, Rs.colors.textDim, align = TextAlign.Center, maxLines = 2,
            )
            Spacer(Modifier.height(10.dp))
            RsField(st.server, onServer, "Server-Adresse (z. B. 192.168.1.5:8096)", KeyboardType.Uri, ImeAction.Next)
            androidx.compose.animation.AnimatedContent(
                st.quickCode,
                transitionSpec = { fadeIn(androidx.compose.animation.core.tween(220)) togetherWith fadeOut(androidx.compose.animation.core.tween(160)) },
                label = "quick",
            ) { code ->
                if (code != null) QuickCode(code, onQuickCancel)
                else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RsField(st.user, onUser, "Benutzername", KeyboardType.Text, ImeAction.Next)
                    RsField(st.password, onPassword, "Passwort", KeyboardType.Password, ImeAction.Done, secret = true, onDone = onSubmit)
                    AnimatedVisibility(st.error != null, enter = fadeIn(), exit = fadeOut()) {
                        RsText(st.error.orEmpty(), Rs.type.cardSub, Rs.colors.danger, Modifier.fillMaxWidth().padding(top = 2.dp), maxLines = 8, align = TextAlign.Center)
                    }
                    Spacer(Modifier.height(6.dp))
                    RsButton(
                        if (st.busy) "Verbinde …" else "Anmelden",
                        Modifier.fillMaxWidth(),
                        enabled = !st.busy && st.server.isNotBlank() && st.user.isNotBlank(),
                        onClick = onSubmit,
                    )
                    RsButton("Mit Quick Connect anmelden", Modifier.fillMaxWidth(), primary = false, enabled = !st.busy && st.server.isNotBlank(), onClick = onQuick)
                }
            }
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
