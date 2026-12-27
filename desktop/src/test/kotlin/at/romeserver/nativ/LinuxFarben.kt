package at.romeserver.nativ

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.LookPrefs
import at.romeserver.nativ.design.LocalLayout
import at.romeserver.nativ.design.Palette
import at.romeserver.nativ.design.RsColors
import at.romeserver.nativ.design.RsLayout
import at.romeserver.nativ.feature.home.HomeContent
import at.romeserver.nativ.feature.home.HomeState
import at.romeserver.nativ.feature.settings.SettingsContent
import at.romeserver.nativ.ui.BottomBar
import at.romeserver.nativ.ui.Tab
import org.junit.Test

/** Alle Akzente und Hintergründe auf einen Blick (Handyformat) und die Einstellungen breit – für Farbänderungen */
class LinuxFarben : DesktopShots() {
    private fun phone(name: String, accent: String, ground: String = "grau", c: @Composable () -> Unit) =
        shot(name, RsColors.of(Palette.accent(accent), Palette.ground(ground)), w = 824, h = 1830, scale = 2f) { CompositionLocalProvider(LocalLayout provides RsLayout.Phone) { c() } }

    @Composable private fun settings(page: String?, accent: String = "Stahlblau", ground: String = "grau") =
        SettingsContent(LookPrefs(accent = accent, ground = ground), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {}, page = page, onAdmin = {}, window = at.romeserver.nativ.feature.settings.WindowUi())

    @Test fun akzente() = Palette.accents.forEachIndexed { i, a -> phone("f%02d-aussehen-%s".format(i, a.name.lowercase()), a.name) { settings("aussehen", a.name) } }
    @Test fun uebersicht() = phone("f10-einstellungen", "Stahlblau") { settings(null) }
    @Test fun wiedergabe() = phone("f11-wiedergabe", "Stahlblau") { settings("wiedergabe") }
    @Test fun gruende() = Palette.grounds.forEach { g ->
        phone("f12-start-${g.key}", "Stahlblau", g.key) {
            HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { BottomBar(Tab.START, true, {}) }
        }
    }
    @Test fun breit() = shot("f20-einstellungen-breit") { withRail(settings = true) { settings(null) } }
    @Test fun breitAussehen() = shot("f21-aussehen-breit") { withRail(settings = true) { settings("aussehen") } }
    @Test fun kachelnKlein() = shot("f24-einstellungen-kacheln-klein", w = 1024, h = 576) { withRail(settings = true) { settings(null) } }
    @Test fun kachelnLaptop() = shot("f25-einstellungen-kacheln-laptop", w = 1366, h = 768) { withRail(settings = true) { settings(null) } }
    @Test fun breitKlein() = shot("f23-einstellungen-kleines-fenster", w = 1024, h = 576) { withRail(settings = true) { settings("sprache") } }
    @Test fun breitLaptop() = shot("f22-einstellungen-laptop", w = 1366, h = 768) { withRail(settings = true) { settings("wiedergabe") } }
}
