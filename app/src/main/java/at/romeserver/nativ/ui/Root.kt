package at.romeserver.nativ.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.feature.home.HomeRoute
import at.romeserver.nativ.feature.login.LoginRoute

@Composable
fun RomeserverRoot(graph: AppGraph) {
    val session by graph.sessions.session.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(Rs.colors.bg)) {
        val s = session
        if (s == null) LoginRoute(graph) else MainScaffold(graph)
    }
}

/** Leiste unten fährt beim Hinunterscrollen weg und kommt beim Hinaufscrollen wieder (Schwelle gegen Zittern) */
class BarScroll : NestedScrollConnection {
    var visible by mutableStateOf(true)
    private var acc = 0f
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val dy = consumed.y
        if (dy == 0f) return Offset.Zero
        acc = if ((acc < 0) == (dy < 0)) acc + dy else dy
        if (acc < -24f && visible) visible = false
        if (acc > 24f && !visible) visible = true
        return Offset.Zero
    }
}

@Composable
fun MainScaffold(graph: AppGraph) {
    var tab by rememberSaveable { mutableStateOf(Tab.START) }
    val bar = remember { BarScroll() }
    val holder = rememberSaveableStateHolder()
    // Zurück auf einem anderen Bereich: erst nach Start (wie gewohnte Apps), dann raus
    BackHandler(enabled = tab != Tab.START) { tab = Tab.START; bar.visible = true }
    Box(Modifier.fillMaxSize().nestedScroll(bar)) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(tween(RsMotion.FAST, easing = RsMotion.enter)) togetherWith fadeOut(tween(90)) },
            label = "tab",
        ) { t ->
            holder.SaveableStateProvider(t.name) {
                when (t) {
                    Tab.START -> HomeRoute(graph)
                    else -> ComingSoon(t)
                }
            }
        }
        BottomBar(
            selected = tab,
            visible = bar.visible,
            onSelect = { tab = it; bar.visible = true },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun ComingSoon(t: Tab) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 16.dp, vertical = 12.dp)) {
        RsText(t.label, Rs.type.pageTitle, Rs.colors.text)
        RsText("Kommt im nächsten Schritt.", Rs.type.body, Rs.colors.textDim, Modifier.padding(top = 8.dp))
    }
}
