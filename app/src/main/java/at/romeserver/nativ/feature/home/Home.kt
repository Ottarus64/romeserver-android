package at.romeserver.nativ.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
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
import at.romeserver.nativ.data.HomeSection
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.design.MediaRow
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.RowStyle
import at.romeserver.nativ.design.SkeletonRow
import at.romeserver.nativ.design.rsPressable
import at.romeserver.nativ.ui.BarSpace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class HomeState(
    val sections: List<HomeSection> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
)

class HomeViewModel(private val graph: AppGraph) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state

    init { load() }

    fun load() {
        val s = graph.sessions.session.value ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = _state.value.sections.isEmpty(), error = null)
            runCatching { graph.repo.home(s) }
                .onSuccess { _state.value = HomeState(sections = it, loading = false) }
                .onFailure { _state.value = _state.value.copy(loading = false, error = it.message ?: "Server nicht erreichbar") }
        }
    }

    fun logout() = graph.sessions.clear()
}

@Composable
fun HomeRoute(graph: AppGraph) {
    val vm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(graph) } })
    val st by vm.state.collectAsStateWithLifecycle()
    val name = graph.sessions.session.value?.userName.orEmpty()
    HomeContent(st, name, onCard = {}, onRetry = vm::load, onLogout = vm::logout)
}

@Composable
fun HomeContent(st: HomeState, userName: String, onCard: (MediaCard) -> Unit, onRetry: () -> Unit, onLogout: () -> Unit) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = rememberLazyListState()
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = top, bottom = bottom + BarSpace + 12.dp),
    ) {
        item(key = "head") { HomeHeader(userName, onLogout) }
        when {
            st.loading -> {
                item(key = "sk1") { SkeletonRow(RowStyle.WIDE) }
                item(key = "sk2") { SkeletonRow(RowStyle.POSTER) }
                item(key = "sk3") { SkeletonRow(RowStyle.POSTER) }
            }
            st.error != null && st.sections.isEmpty() -> item(key = "err") {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    RsText("Der Server antwortet gerade nicht.", Rs.type.body, Rs.colors.text, align = TextAlign.Center)
                    RsText(st.error, Rs.type.cardSub, Rs.colors.textDim, Modifier.padding(top = 6.dp, bottom = 18.dp), maxLines = 2, align = TextAlign.Center)
                    RsButton("Erneut versuchen", primary = false, onClick = onRetry, modifier = Modifier.fillMaxWidth())
                }
            }
            else -> items(st.sections, key = { it.key }) { sec ->
                MediaRow(sec.title, sec.cards, if (sec.wide) RowStyle.WIDE else RowStyle.POSTER, onCard = onCard)
            }
        }
    }
}

@Composable
private fun HomeHeader(userName: String, onLogout: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.rs_logo_mark), contentDescription = null, modifier = Modifier.size(30.dp))
        Box(Modifier.weight(1f))
        Box {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Rs.colors.surface2).rsPressable { menu = true },
                contentAlignment = Alignment.Center,
            ) {
                RsText(userName.take(1).uppercase().ifEmpty { "?" }, Rs.type.button, Rs.colors.accentText)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(onClick = { menu = false; onLogout() }) { RsText("Abmelden", Rs.type.body, Rs.colors.text) }
            }
        }
    }
}
