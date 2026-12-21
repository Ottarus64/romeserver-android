package at.romeserver.nativ

import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.LookPrefs
import at.romeserver.nativ.feature.detail.DetailContent
import at.romeserver.nativ.feature.detail.DetailState
import at.romeserver.nativ.feature.home.HomeContent
import at.romeserver.nativ.feature.home.HomeState
import at.romeserver.nativ.feature.library.LibraryContent
import at.romeserver.nativ.feature.library.LibraryState
import at.romeserver.nativ.feature.login.LoginContent
import at.romeserver.nativ.feature.login.LoginState
import at.romeserver.nativ.feature.settings.SettingsContent
import org.junit.Test

/** die Bildschirme der Linux-App (Dateinamen mit „l“, damit sie sich nicht mit den Handy-Fotos mischen) */
class LinuxScreens : DesktopShots() {
    @Test fun login() = shot("l01-anmelden") {
        LoginContent(LoginState(server = "192.168.1.5:8096"), {}, {}, {}, {})
    }

    @Test fun home() = shot("l02-start") {
        HomeContent(HomeState(spotlight = spot, sections = sections, loading = false), "Romeo", {}, {}, {}, {})
    }

    @Test fun detailMovie() = shot("l03-detail-film") {
        DetailContent(DetailState(detail = movie, similar = sections[1].cards), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun detailSeries() = shot("l04-detail-serie") {
        DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps)), "", null, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun library() = shot("l05-bibliothek") {
        val cards = (3..17).map { card(it, listOf("Matrix", "Dark", "Tenet", "Severance", "Dune", "Arrival")[it % 6], "${1990 + it}", played = it % 4 == 0) }
        LibraryContent("Filme", LibraryState(items = cards, loading = false), {}, {}, {})
    }

    @Test fun settings() = shot("l06-einstellungen") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {})
    }
}
