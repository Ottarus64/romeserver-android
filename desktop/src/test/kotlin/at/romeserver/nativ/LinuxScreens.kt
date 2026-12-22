package at.romeserver.nativ

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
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
        withRail { HomeContent(HomeState(spotlight = spot.mapIndexed { i, x -> if (i == 0) x.copy(overview = movie.overview) else x }, sections = sections, loading = false), "Romeo", {}, {}, {}, {}) }
    }

    @Test fun homeSmall() = shot("l02b-start-laptop", w = 1366, h = 768) {
        withRail { HomeContent(HomeState(spotlight = spot.mapIndexed { i, x -> if (i == 0) x.copy(overview = movie.overview) else x }, sections = sections, loading = false), "Romeo", {}, {}, {}, {}) }
    }

    @Test fun detailMovie() = shot("l03-detail-film") {
        withRail { DetailContent(DetailState(detail = movie, similar = sections[1].cards), "", null, {}, {}, {}, {}, {}, {}, {}) }
    }

    @Test fun detailSeries() = shot("l04-detail-serie") {
        withRail { DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps), similar = sections[2].cards), "", null, {}, {}, {}, {}, {}, {}, {}) }
    }

    @Test fun detailSeriesLong() = shot("l04b-detail-serie-ganz", h = 2200) {
        withRail { DetailContent(DetailState(detail = series, season = 1, episodes = mapOf("se2" to eps), similar = sections[2].cards), "", null, {}, {}, {}, {}, {}, {}, {}) }
    }

    @Test fun library() = shot("l05-bibliothek") {
        val cards = (3..17).map { card(it, listOf("Matrix", "Dark", "Tenet", "Severance", "Dune", "Arrival")[it % 6], "${1990 + it}", played = it % 4 == 0).copy(genres = listOf("Drama", "Action", "Krimi").take(1 + it % 3)) }
        withRail { LibraryContent("Filme", LibraryState(items = cards, loading = false), {}, {}, {}) }
    }

    /** Folgenseite: Kopf und (höheres Fenster) die Folgen der Staffel darunter */
    private val folge = @androidx.compose.runtime.Composable { withRail { at.romeserver.nativ.feature.episode.EpisodeContent(at.romeserver.nativ.feature.episode.EpisodeState(detail = episode, all = eps), "", "img://24", {}, {}, {}, {}, {}, {}, {}, {}, null, {}, {}, hasPrev = true, hasNext = true) } }
    @Test fun folge() = shot("l10-folge", content = folge)
    @Test fun folgeGanz() = shot("l10b-folge-ganz", h = 1700, content = folge)

    /** Folgen der Staffel untereinander (auf der Serienseite unter dem Kopf) */
    @Test fun folgenliste() = shot("l04c-folgenliste", w = 2560, h = 1440, scale = 1.25f) {
        withRail {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 30.dp)) {
                at.romeserver.nativ.feature.detail.SeasonHead(series.seasons[1], many = true, episodes = 6, view = at.romeserver.nativ.feature.detail.EpView.LISTE, onPick = {}, onView = {}, onShuffle = {}, onLink = {}, onPlayed = {})
                (eps + eps).forEachIndexed { i, e -> at.romeserver.nativ.feature.detail.EpisodeListRow(e, false, {}, {}, next = i == 1) }
            }
        }
    }

    /** 1440p-Monitor bei 1,25-facher Skalierung */
    @Test fun homeGross() = shot("l02c-start-1440p", w = 2560, h = 1440, scale = 1.25f) {
        withRail { HomeContent(HomeState(spotlight = spot.mapIndexed { i, x -> if (i == 0) x.copy(overview = movie.overview) else x }, sections = sections, loading = false), "Romeo", {}, {}, {}, {}) }
    }

    @Test fun settings() = shot("l06-einstellungen") {
        SettingsContent(LookPrefs(accent = "Stahlblau"), accts, null, JellyfinRepo.DEFAULT, {}, {}, {}, {})
    }
}
