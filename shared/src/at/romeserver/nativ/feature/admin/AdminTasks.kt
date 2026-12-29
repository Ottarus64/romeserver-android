package at.romeserver.nativ.feature.admin

import androidx.compose.runtime.setValue
import at.romeserver.nativ.design.rsPressable
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.data.TaskUi
import at.romeserver.nativ.design.LocalToast
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.Toast
import at.romeserver.nativ.feature.requests.ago
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Immutable data class TasksState(val tasks: List<TaskUi>? = null, val err: String? = null)

class AdminTasksViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(TasksState())
    val state: StateFlow<TasksState> = _state

    fun load() {
        viewModelScope.launch {
            runCatching { graph.admin.tasks() }
                .onSuccess { _state.value = TasksState(it) }
                .onFailure { e -> if (_state.value.tasks == null) _state.value = TasksState(err = e.message) }
        }
    }

    /** sofort als „läuft“ zeigen (der Server meldet das erst einen Moment später) */
    fun start(t: TaskUi, toast: (Toast) -> Unit) {
        mark(t.id) { it.copy(running = true, progress = 0f) }
        viewModelScope.launch {
            runCatching { graph.admin.startTask(t.id) }.onFailure { e -> toast(Toast(e.message ?: "Starten hat nicht geklappt")) }
            delay(800); load()
        }
    }

    fun stop(t: TaskUi, toast: (Toast) -> Unit) {
        mark(t.id) { it.copy(cancelling = true) }
        viewModelScope.launch {
            runCatching { graph.admin.stopTask(t.id) }.onFailure { e -> toast(Toast(e.message ?: "Stoppen hat nicht geklappt")) }
            delay(800); load()
        }
    }

    fun plan(t: TaskUi, p: String, toast: (Toast) -> Unit) {
        mark(t.id) { it.copy(plan = p) }
        viewModelScope.launch { runCatching { graph.admin.setPlan(t.id, p) }.onFailure { e -> toast(Toast(e.message ?: "Zeitplan nicht gespeichert")) }; load() }
    }

    private fun mark(id: String, f: (TaskUi) -> TaskUi) {
        _state.value = _state.value.copy(tasks = _state.value.tasks?.map { if (it.id == id) f(it) else it })
    }
}

@Composable
fun AdminTasksRoute(graph: AppGraph, back: () -> Unit) {
    val vm: AdminTasksViewModel = viewModel(key = "admin-tasks", factory = viewModelFactory { initializer { AdminTasksViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    LaunchedEffect(Unit) { while (true) { vm.load(); delay(if (vm.state.value.tasks.orEmpty().any { it.running }) 1_500 else 8_000) } }
    AdminTasksContent(st, back, retry = vm::load, onStart = { vm.start(it, toast) }, onStop = { vm.stop(it, toast) }, onPlan = { t, p -> vm.plan(t, p, toast) })
}

private val PLANS = listOf("", "start", "std:1", "std:6", "std:12", "std:24", "tag:2:00", "tag:4:00", "tag:6:00", "tag:14:00")

/** Jellyfin nennt die Gruppen englisch, wenn der Server so eingestellt ist – die üblichen übersetzt */
private fun category(c: String) = when (c.lowercase()) {
    "library" -> "Bibliothek"; "maintenance" -> "Wartung"; "application" -> "Anwendung"; "live tv" -> "Live-TV"; else -> c
}

/**
 * Geplante Aufgaben nach Gruppe: was gerade läuft, mit Fortschritt und Stopp; sonst wann zuletzt und ob es geklappt hat,
 * und ein Knopf zum Starten.
 */
@Composable
fun AdminTasksContent(st: TasksState, back: () -> Unit, retry: () -> Unit = {}, onStart: (TaskUi) -> Unit = {}, onStop: (TaskUi) -> Unit = {}, onPlan: (TaskUi, String) -> Unit = { _, _ -> }) {
    val running = st.tasks?.count { it.running } ?: 0
    val cols = at.romeserver.nativ.design.readCols()
    AdminPage("Aufgaben", if (st.tasks == null) null else if (running == 0) "Gerade läuft nichts" else if (running == 1) "1 Aufgabe läuft" else "$running Aufgaben laufen", back) {
        if (!loadingOr(st.err, st.tasks != null, retry, 6)) return@AdminPage
        // laufende zuerst, dann die Gruppen
        val groups = st.tasks!!.groupBy { category(it.category) }.toSortedMap(compareBy<String> { g -> st.tasks.none { it.running && category(it.category) == g } }.thenBy { it })
        sections(cols, *groups.map { (g, list) ->
            "g:$g" to @Composable {
                Label(g)
                Panel { list.sortedWith(compareByDescending<TaskUi> { it.running }.thenBy { it.name }).forEachIndexed { i, t -> TaskRow(t, i == list.lastIndex, onStart, onStop) { onPlan(t, it) } } }
            }
        }.toTypedArray())
    }
}

@Composable
private fun TaskRow(t: TaskUi, last: Boolean, onStart: (TaskUi) -> Unit, onStop: (TaskUi) -> Unit, onPlan: (String) -> Unit) {
    val c = Rs.colors
    var menu by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                RsText(t.name, Rs.type.body.copy(fontSize = 16.sp, fontWeight = if (t.running) FontWeight.SemiBold else FontWeight.Normal), c.text, maxLines = 2)
                if (t.running) {
                    Bar((t.progress ?: 0f) / 100f, Modifier.padding(top = 7.dp))
                    RsText(if (t.cancelling) "Wird gestoppt …" else "Läuft · ${(t.progress ?: 0f).toInt()} %", Rs.type.cardSub.copy(fontSize = 13.sp), c.accentText, Modifier.padding(top = 4.dp))
                } else {
                    val when_ = ago(t.lastEnd)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (t.lastOk != null) { Box(Modifier.padding(end = 6.dp).size(7.dp).clip(CircleShape).background(if (t.lastOk) Ok else Bad)) }
                        RsText(
                            when {
                                when_ == null -> "Noch nie gelaufen"
                                t.lastOk == false -> "Fehlgeschlagen $when_" + (t.lastError?.let { " · $it" } ?: "")
                                else -> "Zuletzt $when_"
                            },
                            Rs.type.cardSub.copy(fontSize = 13.sp), if (t.lastOk == false) Bad.copy(alpha = 0.9f) else c.textDim, maxLines = 2,
                        )
                    }
                }
                // Zeitplan: antippen zum Ändern
                Box {
                    Row(Modifier.padding(top = 4.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).rsPressable { menu = true }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, tint = c.accentText, modifier = Modifier.size(14.dp))
                        RsText(at.romeserver.nativ.data.AdminRepo.planText(t.plan), Rs.type.cardSub.copy(fontSize = 13.sp), c.accentText, Modifier.padding(start = 6.dp))
                    }
                    at.romeserver.nativ.design.RsMenu(menu, { menu = false }) {
                        (listOfNotNull(t.plan.takeIf { it !in PLANS }) + PLANS).forEach { p ->
                            androidx.compose.material.DropdownMenuItem({ menu = false; if (p != t.plan) onPlan(p) }) { RsText(at.romeserver.nativ.data.AdminRepo.planText(p), Rs.type.body, if (p == t.plan) c.accentText else c.text) }
                        }
                    }
                }
            }
            if (t.running) RoundAction(Icons.Rounded.Stop, "Stoppen", tint = Color.White, bg = if (t.cancelling) c.surface2 else Bad.copy(alpha = 0.85f)) { if (!t.cancelling) onStop(t) }
            else RoundAction(Icons.Rounded.PlayArrow, "Starten", tint = c.accentText) { onStart(t) }
        }
        if (!last) Hairline(12.dp)
    }
}
