package at.romeserver.nativ.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.AdminRepo
import at.romeserver.nativ.data.AdminUserCard
import at.romeserver.nativ.data.LibChoice
import at.romeserver.nativ.data.UserRights
import at.romeserver.nativ.design.LocalToast
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsShapes
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.Toast
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.feature.requests.ConfirmDialog
import at.romeserver.nativ.feature.requests.SmallButton
import at.romeserver.nativ.feature.requests.ToolPill
import at.romeserver.nativ.feature.requests.ago
import at.romeserver.nativ.ui.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.UserDto

// ---------------------------------------------------------------------------------------------------------------------
// Liste

@Immutable data class UsersState(val users: List<AdminUserCard>? = null, val err: String? = null)

class AdminUsersViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(UsersState())
    val state: StateFlow<UsersState> = _state

    fun load() {
        viewModelScope.launch {
            runCatching { graph.admin.users() }
                .onSuccess { _state.value = UsersState(it) }
                .onFailure { e -> if (_state.value.users == null) _state.value = UsersState(err = e.message) }
        }
    }

    fun create(name: String, pw: String, toast: (Toast) -> Unit, opened: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { graph.admin.createUser(name, pw) }
                .onSuccess { id -> toast(Toast("$name angelegt")); load(); opened(id) }
                .onFailure { e -> toast(Toast(e.message ?: "Anlegen hat nicht geklappt")) }
        }
    }
}

@Composable
fun AdminUsersRoute(graph: AppGraph, open: (Route) -> Unit, back: () -> Unit) {
    val vm: AdminUsersViewModel = viewModel(key = "admin-users", factory = viewModelFactory { initializer { AdminUsersViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    // bei jedem Erscheinen neu (nach Änderungen auf der Seite einer Person stimmt die Liste dann)
    LaunchedEffect(Unit) { vm.load() }
    AdminUsersContent(st, back, retry = vm::load, onOpen = { u -> open(Route.AdminUser(u.id, u.name, u.image)) }, onCreate = { n, p -> vm.create(n, p, toast) { id -> open(Route.AdminUser(id, n)) } })
}

@Composable
fun AdminUsersContent(st: UsersState, back: () -> Unit, retry: () -> Unit = {}, onOpen: (AdminUserCard) -> Unit = {}, onCreate: (String, String) -> Unit = { _, _ -> }, startCreate: Boolean = false) {
    var create by remember { mutableStateOf(startCreate) }
    val n = st.users?.size
    Box(Modifier.fillMaxSize()) {
        AdminPage("Benutzer", n?.let { if (it == 1) "1 Person" else "$it Personen" }, back, end = { ToolPill(Icons.Rounded.PersonAdd, "Neu") { create = true } }) {
            if (!loadingOr(st.err, st.users != null, retry, 5)) return@AdminPage
            items(st.users!!, key = { it.id }) { u -> UserCard(u, Modifier.padding(bottom = 10.dp)) { onOpen(u) } }
        }
        if (create) CreateDialog(onDismiss = { create = false }) { name, pw -> create = false; onCreate(name, pw) }
    }
}

@Composable
private fun UserCard(u: AdminUserCard, modifier: Modifier, onClick: () -> Unit) {
    val c = Rs.colors
    Row(modifier.fillMaxWidth().clip(RsShapes.card).background(c.surface).rsPressable(onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box { Face(u.name, u.image, 48.dp); if (u.disabled) Box(Modifier.matchParentSize().clip(androidx.compose.foundation.shape.CircleShape).background(c.surface.copy(alpha = 0.55f))) }
        Spacer(Modifier.width(14.dp))
        // Marken unter dem Namen (rechts daneben drängten sie am Handy den Text zusammen)
        Column(Modifier.weight(1f)) {
            RsText(u.name, Rs.type.button.copy(fontSize = 17.sp), if (u.disabled) c.textDim else c.text, maxLines = 1)
            RsText(
                if (u.me) "Du" else ago(u.lastActive)?.let { "Zuletzt aktiv $it" } ?: "Noch nie angemeldet",
                Rs.type.cardSub.copy(fontSize = 14.sp), c.textDim, maxLines = 1,
            )
            if (u.admin || u.disabled || u.hidden || !u.hasPassword) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (u.admin) Tag("Admin", c.accentText, filled = true)
                if (u.disabled) Tag("Gesperrt", Bad, filled = true)
                if (u.hidden && !u.disabled) Tag("Verborgen")
                if (!u.hasPassword) Tag("Ohne Passwort", Warn, filled = true)
            }
        }
    }
}

/** neue Person: Name und (wahlweise) Passwort */
@Composable
private fun CreateDialog(onDismiss: () -> Unit, onOk: (String, String) -> Unit) {
    val c = Rs.colors
    var name by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).rsPressable(onDismiss).padding(28.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).rsPressable {}.padding(20.dp)) {
            RsText("Neue Person", Rs.type.groupTitle, c.text)
            RsText("Bekommt zuerst die üblichen Rechte – danach lässt sich alles einstellen.", Rs.type.body.copy(fontSize = 14.sp, lineHeight = 19.sp), c.textDim, Modifier.padding(top = 6.dp), maxLines = 3)
            Box(Modifier.padding(top = 14.dp)) { Field(name, { name = it }, "Name") }
            Box(Modifier.padding(top = 10.dp)) { Field(pw, { pw = it }, "Passwort (leer = keins)", secret = true) { if (name.isNotBlank()) onOk(name, pw) } }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Abbrechen", onClick = onDismiss)
                SmallButton("Anlegen", primary = true) { if (name.isNotBlank()) onOk(name, pw) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Eine Person

@Immutable
data class UserState(
    val name: String = "", val image: String? = null, val hasPassword: Boolean = true, val lastActive: Long? = null, val me: Boolean = false,
    val rights: UserRights? = null, val libs: List<LibChoice> = emptyList(), val err: String? = null,
)

class AdminUserViewModel(private val graph: AppGraph, private val id: String, name: String, image: String?) : ViewModel() {
    private val _state = MutableStateFlow(UserState(name = name, image = image))
    val state: StateFlow<UserState> = _state
    private var raw: UserDto? = null

    init { load() }

    fun load() {
        viewModelScope.launch {
            runCatching {
                val u = graph.admin.user(id)
                val libs = runCatching { graph.admin.libraryChoices() }.getOrDefault(emptyList())
                u to libs
            }.onSuccess { (u, libs) ->
                raw = u
                val me = graph.sessions.session.value?.userId?.replace("-", "")?.lowercase() == u.id.toString().replace("-", "")
                _state.value = UserState(
                    u.name.orEmpty(), _state.value.image, u.hasPassword, AdminRepo.epoch(u.lastActivityDate), me, AdminRepo.rights(u.policy), libs,
                )
            }.onFailure { e -> if (_state.value.rights == null) _state.value = _state.value.copy(err = e.message) }
        }
    }

    /** sofort zeigen, im Hintergrund speichern; klappt es nicht, wieder zurück */
    fun set(r: UserRights, toast: (Toast) -> Unit) {
        val u = raw ?: return
        val p = u.policy ?: return
        val before = _state.value.rights
        _state.value = _state.value.copy(rights = r)
        viewModelScope.launch {
            val np = AdminRepo.apply(p, r)
            runCatching { graph.admin.savePolicy(id, np) }
                .onSuccess { raw = u.copy(policy = np) }
                .onFailure { e -> _state.value = _state.value.copy(rights = before); toast(Toast(e.message ?: "Speichern hat nicht geklappt")) }
        }
    }

    fun rename(name: String, toast: (Toast) -> Unit) {
        val u = raw ?: return
        viewModelScope.launch {
            runCatching { graph.admin.rename(u, name) }
                .onSuccess { raw = u.copy(name = name.trim()); _state.value = _state.value.copy(name = name.trim()); toast(Toast("Heißt jetzt ${name.trim()}")) }
                .onFailure { e -> toast(Toast(e.message ?: "Umbenennen hat nicht geklappt")) }
        }
    }

    fun password(pw: String, toast: (Toast) -> Unit) {
        viewModelScope.launch {
            runCatching { graph.admin.setPassword(id, pw) }
                .onSuccess { _state.value = _state.value.copy(hasPassword = pw.isNotEmpty()); toast(Toast(if (pw.isEmpty()) "Passwort entfernt" else "Passwort gesetzt")) }
                .onFailure { e -> toast(Toast(e.message ?: "Hat nicht geklappt")) }
        }
    }

    fun delete(toast: (Toast) -> Unit, done: () -> Unit) {
        val name = _state.value.name
        viewModelScope.launch {
            runCatching { graph.admin.deleteUser(id) }
                .onSuccess { toast(Toast("$name gelöscht")); done() }
                .onFailure { e -> toast(Toast(e.message ?: "Löschen hat nicht geklappt")) }
        }
    }
}

@Composable
fun AdminUserRoute(graph: AppGraph, r: Route.AdminUser, back: () -> Unit) {
    val vm: AdminUserViewModel = viewModel(key = "admin-user:${r.id}", factory = viewModelFactory { initializer { AdminUserViewModel(graph, r.id, r.name, r.imageUrl) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    AdminUserContent(
        st, back, retry = vm::load, onRights = { vm.set(it, toast) }, onRename = { vm.rename(it, toast) },
        onPassword = { vm.password(it, toast) }, onDelete = { vm.delete(toast, back) },
    )
}

private val RATES = listOf(0 to "Unbegrenzt", 40_000_000 to "40 Mbit/s", 20_000_000 to "20 Mbit/s", 12_000_000 to "12 Mbit/s", 8_000_000 to "8 Mbit/s", 4_000_000 to "4 Mbit/s", 2_000_000 to "2 Mbit/s")
private val SESSIONS = listOf(0 to "Beliebig", 1 to "1", 2 to "2", 3 to "3", 4 to "4", 6 to "6")

/**
 * Eine Person: oben wer (Name, Passwort), dann was sie darf – in der Reihenfolge, in der man es braucht: Zugang,
 * Bibliotheken, Wiedergabe, Inhalte. Jeder Schalter speichert sofort.
 */
@Composable
fun AdminUserContent(
    st: UserState, back: () -> Unit, retry: () -> Unit = {}, onRights: (UserRights) -> Unit = {}, onRename: (String) -> Unit = {},
    onPassword: (String) -> Unit = {}, onDelete: () -> Unit = {},
) {
    val c = Rs.colors
    var dialog by remember { mutableStateOf<String?>(null) }
    val r = st.rights
    val cols = at.romeserver.nativ.design.readCols()
    Box(Modifier.fillMaxSize()) {
        AdminPage(st.name.ifEmpty { "Person" }, if (st.me) "Das bist du" else ago(st.lastActive)?.let { "Zuletzt aktiv $it" }, back) {
            item(key = "who") {
                Panel(pad = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Face(st.name, st.image, 60.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            RsText(st.name, Rs.type.button.copy(fontSize = 19.sp), c.text, maxLines = 1)
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (r?.admin == true) Tag("Admin", c.accentText, filled = true)
                                if (r?.disabled == true) Tag("Gesperrt", Bad, filled = true)
                                Tag(if (st.hasPassword) "Mit Passwort" else "Ohne Passwort", if (st.hasPassword) c.textDim else Warn, filled = !st.hasPassword)
                            }
                        }
                    }
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SmallButton("Umbenennen") { dialog = "name" }
                        SmallButton(if (st.hasPassword) "Passwort ändern" else "Passwort setzen") { dialog = "pw" }
                        if (st.hasPassword && !st.me) SmallButton("Passwort entfernen") { dialog = "nopw" }
                    }
                }
            }
            if (!loadingOr(st.err, r != null, retry, 4)) return@AdminPage
            r!!
            sections(cols,
            "acc" to @Composable {
                Label("Zugang")
                Panel {
                    SwitchRow("Admin", "Darf den Server verwalten – alles auf diesen Seiten", r.admin, enabled = !st.me) { onRights(r.copy(admin = !r.admin)) }
                    SwitchRow("Gesperrt", "Kann sich nicht mehr anmelden", r.disabled, enabled = !st.me) { onRights(r.copy(disabled = !r.disabled)) }
                    SwitchRow("Beim Anmelden verbergen", "Steht nicht in der Liste auf dem Anmeldebildschirm", r.hidden) { onRights(r.copy(hidden = !r.hidden)) }
                    SwitchRow("Zugriff von unterwegs", "Auch außerhalb des Heimnetzes schauen", r.remote, last = true) { onRights(r.copy(remote = !r.remote)) }
                }
            },
            "libs" to @Composable {
                Label("Bibliotheken")
                Panel {
                    SwitchRow("Alle Bibliotheken", "Auch solche, die später dazukommen", r.allLibraries, last = r.allLibraries || st.libs.isEmpty()) {
                        // beim Abschalten erst einmal alle angehakt lassen – sonst sieht die Person plötzlich nichts mehr
                        onRights(if (r.allLibraries) r.copy(allLibraries = false, libraries = r.libraries.ifEmpty { st.libs.map { it.id }.toSet() }) else r.copy(allLibraries = true))
                    }
                    if (!r.allLibraries) st.libs.forEachIndexed { i, l ->
                        val on = l.id in r.libraries
                        SwitchRow(l.name, null, on, last = i == st.libs.lastIndex) { onRights(r.copy(libraries = if (on) r.libraries - l.id else r.libraries + l.id)) }
                    }
                }
            },
            "play" to @Composable {
                Label("Wiedergabe")
                Panel {
                    SwitchRow("Herunterladen", "Filme und Folgen aufs Gerät laden", r.download) { onRights(r.copy(download = !r.download)) }
                    SwitchRow("Bild umwandeln", "Wenn ein Gerät das Format nicht abspielen kann", r.transcodeVideo) { onRights(r.copy(transcodeVideo = !r.transcodeVideo)) }
                    SwitchRow("Ton umwandeln", null, r.transcodeAudio) { onRights(r.copy(transcodeAudio = !r.transcodeAudio)) }
                    SwitchRow("Umverpacken", "Anderer Container, ohne Bild und Ton anzufassen", r.remux) { onRights(r.copy(remux = !r.remux)) }
                    PickRow("Höchste Datenrate unterwegs", null, RATES, r.remoteBitrate) { onRights(r.copy(remoteBitrate = it)) }
                    PickRow("Gleichzeitige Wiedergaben", null, SESSIONS, r.maxSessions, last = true) { onRights(r.copy(maxSessions = it)) }
                }
            },
            "content" to @Composable {
                Label("Inhalte")
                Panel {
                    SwitchRow("Löschen", "Filme und Folgen am Server löschen", r.delete) { onRights(r.copy(delete = !r.delete)) }
                    SwitchRow("Sammlungen verwalten", null, r.manageCollections) { onRights(r.copy(manageCollections = !r.manageCollections)) }
                    SwitchRow("Untertitel verwalten", "Untertitel suchen und löschen", r.manageSubtitles, last = true) { onRights(r.copy(manageSubtitles = !r.manageSubtitles)) }
                }
            },
            )
            if (!st.me) item(key = "del") {
                Box(Modifier.padding(top = 26.dp)) {
                    Row(Modifier.fillMaxWidth().clip(RsShapes.card).background(c.surface).rsPressable { dialog = "del" }.padding(16.dp), horizontalArrangement = Arrangement.Center) {
                        RsText("${st.name} löschen", Rs.type.button, Bad)
                    }
                }
            }
        }
        when (dialog) {
            "name" -> TextDialog("Umbenennen", null, "Name", "Speichern", initial = st.name, onDismiss = { dialog = null }) { dialog = null; onRename(it) }
            "pw" -> TextDialog("Neues Passwort", "Für ${st.name}. Angemeldete Geräte bleiben angemeldet.", "Passwort", "Setzen", secret = true, onDismiss = { dialog = null }) { pw ->
                dialog = null; if (pw.isNotEmpty()) onPassword(pw)
            }
            "nopw" -> ConfirmDialog("Passwort entfernen?", "${st.name} meldet sich dann nur mit dem Namen an.", "Entfernen", danger = true, onDismiss = { dialog = null }) { dialog = null; onPassword("") }
            "del" -> ConfirmDialog("${st.name} löschen?", "Konto, Gesehen-Stand und Merkliste sind danach weg. Das lässt sich nicht zurücknehmen.", "Löschen", danger = true, onDismiss = { dialog = null }) { dialog = null; onDelete() }
        }
    }
}
