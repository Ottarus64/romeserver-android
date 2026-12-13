package at.romeserver.nativ.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import at.romeserver.nativ.feature.detail.DetailRoute
import at.romeserver.nativ.feature.home.HomeRoute
import at.romeserver.nativ.feature.login.LoginRoute
import at.romeserver.nativ.feature.merkliste.MerklisteRoute
import at.romeserver.nativ.player.PlayerRoute
import at.romeserver.nativ.feature.library.LibraryRoute
import at.romeserver.nativ.feature.settings.SettingsRoute

@Composable
fun RomeserverRoot(graph: AppGraph) {
    val session by graph.sessions.session.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(Rs.colors.bg)) {
        if (session == null) LoginRoute(graph) else MainScaffold(graph)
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

/** Was gerade zu sehen ist – Bereich, Seite und Tiefe (für die Richtung des Übergangs) */
private data class Screen(val tab: Tab, val route: Route, val depth: Int)

@Composable
fun MainScaffold(graph: AppGraph) {
    val nav = remember { Navigator() }
    val bar = remember { BarScroll() }
    val holder = rememberSaveableStateHolder()
    BackHandler(enabled = nav.depth > 1 || nav.tab != Tab.START) { nav.back(); bar.visible = true }
    val screen = Screen(nav.tab, nav.top, nav.depth)
    Box(Modifier.fillMaxSize().nestedScroll(bar)) {
        AnimatedContent(
            targetState = screen,
            contentKey = { "${it.tab}/${it.route.key}/${it.depth}" },
            transitionSpec = { transition(initialState, targetState) },
            label = "screen",
        ) { sc ->
            holder.SaveableStateProvider("${sc.tab}/${sc.route.key}/${sc.depth}") {
                val open: (Route) -> Unit = { nav.push(it) }
                when (val r = sc.route) {
                    is Route.Detail -> DetailRoute(graph, r, open = open, back = { nav.back() }, home = { nav.home() })
                    is Route.Player -> PlayerRoute(graph, r.id, r.fromStart, back = { nav.back() })
                    is Route.Library -> LibraryRoute(graph, r, open = open, back = { nav.back() })
                    Route.Settings -> SettingsRoute(graph, back = { nav.back() })
                    Route.Root -> when (sc.tab) {
                        Tab.START -> HomeRoute(graph, open, onTab = { nav.select(Tab.MERKLISTE) })
                        Tab.MERKLISTE -> MerklisteRoute(graph, open)
                        else -> ComingSoon(sc.tab)
                    }
                }
            }
        }
        // Leiste nur auf den Hauptseiten; auf Detailseiten ist sie sofort weg (ohne Bewegung – wie in der bisherigen App)
        if (nav.depth == 1) {
            BottomBar(
                selected = nav.tab,
                visible = bar.visible,
                onSelect = { nav.select(it); bar.visible = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * Übergänge: Bereich wechseln = kurzes Überblenden. Detailseite öffnen = sie blendet ein und kommt dabei ganz leicht näher,
 * die alte Seite tritt zurück. Zurück = umgekehrt.
 */
private fun androidx.compose.animation.AnimatedContentTransitionScope<Screen>.transition(from: Screen, to: Screen): ContentTransform = when {
    from.tab != to.tab -> fadeIn(tween(RsMotion.FAST, easing = RsMotion.enter)) togetherWith fadeOut(tween(90))
    to.depth > from.depth -> (fadeIn(tween(240, easing = RsMotion.enter)) + scaleIn(tween(300, easing = RsMotion.enter), initialScale = 0.96f)) togetherWith
        fadeOut(tween(200, easing = RsMotion.exit))
    else -> (fadeIn(tween(200, easing = RsMotion.enter))) togetherWith
        (fadeOut(tween(200, easing = RsMotion.exit)) + scaleOut(tween(220, easing = RsMotion.exit), targetScale = 0.96f))
}.apply { targetContentZIndex = to.depth.toFloat() }

@Composable
private fun ComingSoon(t: Tab) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 16.dp, vertical = 12.dp)) {
        RsText(t.label, Rs.type.pageTitle, Rs.colors.text)
        RsText("Kommt in einem der nächsten Schritte.", Rs.type.body, Rs.colors.textDim, Modifier.padding(top = 8.dp))
    }
}
