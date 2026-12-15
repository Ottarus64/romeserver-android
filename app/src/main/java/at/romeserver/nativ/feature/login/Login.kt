package at.romeserver.nativ.feature.login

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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.R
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
)

class LoginViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(LoginState(server = graph.sessions.lastServer.orEmpty()))
    val state: StateFlow<LoginState> = _state

    fun server(v: String) { _state.value = _state.value.copy(server = v, error = null) }
    fun user(v: String) { _state.value = _state.value.copy(user = v, error = null) }
    fun password(v: String) { _state.value = _state.value.copy(password = v, error = null) }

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
            runCatching { graph.repo.login(url, st.user.trim(), st.password) }
                .onSuccess {
                    // Wege einrichten: diese Adresse + (falls von außen angemeldet) die Heimadresse, die der Server nennt
                    graph.scope.launch { runCatching { graph.conn.autoSetup(url) } }
                    val switching = graph.sessions.session.value != null
                    // neuer Benutzer aus den Einstellungen: danach wieder dort stehen
                    if (switching) graph.landing = at.romeserver.nativ.ui.Route.Settings
                    graph.sessions.save(it)
                    if (switching) graph.userChanged()
                }
                .onFailure { _state.value = _state.value.copy(busy = false, error = it.message ?: "Anmeldung fehlgeschlagen") }
        }
    }
}

@Composable
fun LoginRoute(graph: AppGraph, onCancel: (() -> Unit)? = null) {
    val vm: LoginViewModel = viewModel(factory = viewModelFactory { initializer { LoginViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    if (onCancel != null) androidx.activity.compose.BackHandler(onBack = onCancel)
    LoginContent(st, vm::server, vm::user, vm::password, vm::submit, onCancel = onCancel)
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
            Image(painterResource(R.drawable.rs_logo_mark), contentDescription = null, modifier = Modifier.size(76.dp))
            Spacer(Modifier.height(6.dp))
            RsText(if (onCancel != null) "Benutzer hinzufügen" else "Mit Server verbinden", Rs.type.pageTitle, Rs.colors.text, align = TextAlign.Center)
            RsText("Adresse deines Jellyfin-Servers und deine Anmeldung", Rs.type.body, Rs.colors.textDim, align = TextAlign.Center, maxLines = 2)
            Spacer(Modifier.height(10.dp))
            RsField(st.server, onServer, "Server-Adresse (z. B. 192.168.1.5:8096)", KeyboardType.Uri, ImeAction.Next)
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
        }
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
