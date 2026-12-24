package at.romeserver.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import at.romeserver.nativ.data.CardStyle
import at.romeserver.nativ.data.HomeCache
import at.romeserver.nativ.data.HomeData
import at.romeserver.nativ.data.HomeSection
import at.romeserver.nativ.data.Kind
import at.romeserver.nativ.data.MediaCard
import at.romeserver.nativ.data.Meta
import at.romeserver.nativ.data.SpotItem
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsTheme
import at.romeserver.nativ.design.WideFrame
import at.romeserver.nativ.feature.home.HomeContent
import at.romeserver.nativ.feature.home.HomeState
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.zip.ZipFile

/**
 * Nur beim Bauen des Pakets (--vorwaermen): einmal alles anfassen, was beim Öffnen gebraucht wird, damit Java daraus sein
 * Startarchiv schreibt. Ohne das lädt und übersetzt es bei jedem Start tausende Klassen neu – sekundenlang und mit Rucklern.
 * Braucht weder Bildschirm noch Netz.
 */
object WarmUp {
    /** Bausteine, die ohne Fenster und Server nicht von selbst drankommen */
    private val PARTS = listOf(
        "at/romeserver/", "dev/nucleusframework/application/", "dev/nucleusframework/window/", "dev/nucleusframework/core/", "dev/nucleusframework/darkmodedetector/",
        "okhttp3/", "okio/", "coil3/", "org/jellyfin/sdk/api/client/", "org/jellyfin/sdk/api/okhttp/", "org/jellyfin/sdk/model/api/BaseItem", "org/jellyfin/sdk/model/api/UserItem",
        "org/jellyfin/sdk/model/api/Image", "org/jellyfin/sdk/model/serializer/", "org/jellyfin/sdk/api/operations/", "kotlinx/serialization/json/", "org/json/",
    )

    fun run() {
        runCatching { classes() }
        pages()
    }

    private fun classes() {
        val loader = javaClass.classLoader
        System.getProperty("java.class.path").split(File.pathSeparator).filter { it.endsWith(".jar") }.forEach { jar ->
            ZipFile(jar).use { z ->
                z.entries().asSequence().map { it.name }.filter { n -> n.endsWith(".class") && PARTS.any { n.startsWith(it) } }.forEach { n ->
                    // nur laden, nicht ausführen: manche Bausteine gibt es nur für andere Systeme
                    try { Class.forName(n.removeSuffix(".class").replace('/', '.'), false, loader) } catch (_: Throwable) { }
                }
            }
        }
    }

    private fun pages() {
        val rows = listOf(CardStyle.LIBRARY, CardStyle.WIDE, CardStyle.POSTER, CardStyle.RANK).map { st ->
            HomeSection(st.name, "Reihe", st, (1..12).map { MediaCard("$it", "Titel $it", "2024 · Folge", progress = 0.4f, kind = Kind.MOVIE, unplayed = 3, playable = st == CardStyle.WIDE) }, "Angabe")
        }
        val data = HomeCache.decode(HomeCache.encode(HomeData(
            (1..3).map { SpotItem("$it", "Titel $it", null, null, listOf(Meta.Stars(8.2f), Meta.Critics(92), Meta.Text("2024"), Meta.Badge("12")), "Drama", "Beschreibung mit ein paar Worten") }, rows,
        )))!!
        // alles auf diesem Faden, damit der Lauf sicher endet
        val queue = ConcurrentLinkedQueue<Runnable>()
        val here = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { queue += block }
        }
        val scene = ImageComposeScene(1920, 1080, Density(1.25f), coroutineContext = here) {
            WideFrame {
                RsTheme {
                    Row(Modifier.fillMaxSize().background(Rs.colors.bg)) {
                        at.romeserver.nativ.ui.SideRail(at.romeserver.nativ.ui.Tab.START, {}, {}, {}, {}, settingsActive = false, avatarUrl = null, userName = "R", offline = false, update = false)
                        Box(Modifier.weight(1f)) { HomeContent(HomeState(spotlight = data.spotlight, sections = data.sections, loading = false), "R", {}, {}, {}, {}) }
                    }
                }
            }
        }
        var t = 0L
        repeat(80) { i ->
            while (true) (queue.poll() ?: break).run()
            scene.render(t).close(); t += 16_000_000L
            // blättern: die Reihen weiter unten gehören dazu
            if (i in 30..60) scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Scroll, androidx.compose.ui.geometry.Offset(1000f, 700f), androidx.compose.ui.geometry.Offset(0f, 1f))
        }
        scene.close()
    }
}
