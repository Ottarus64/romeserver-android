package at.romeserver.nativ.data

import at.romeserver.nativ.platform.Prefs
import androidx.compose.runtime.Immutable
import at.romeserver.nativ.platform.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Abschnitt überspringen: nichts · Knopf „Überspringen“ · gleich von selbst (wie bisher) */
enum class SkipMode(val label: String) { AUS("Aus"), KNOPF("Knopf"), AUTO("Automatisch") }

/** wovor das Romeserver-Intro läuft */
enum class IntroFor(val label: String) {
    ALLE("Überall"), FILME("Filme"), SERIEN("Serien"), AUS("Aus");

    fun allows(episode: Boolean): Boolean = this == ALLE || this == if (episode) SERIEN else FILME
}

/**
 * Einstellungen fürs Abspielen – dieselben Punkte wie in der bisherigen App (Einstellungen → Abspielen/Überspringen/
 * Qualität/Im Player/Untertitel). Was davon auf allen Geräten gleich ist, regelt [SettingsSync].
 *
 * Qualität: 0 = Automatisch (zu Hause Original, unterwegs passend zur gemessenen Leitung), -1 = Original, sonst Höchstrate.
 */
@Immutable
data class PlaySettings(
    /** Romeserver-Intro: Jellyfins Kinomodus – wovor die Intros des Plugins „Local Intros“ laufen */
    val introFor: IntroFor = IntroFor.ALLE,
    val autoNext: Boolean = true,
    /** Zufallsknopf nimmt nur Ungesehenes */
    val shuffleUnseen: Boolean = false,
    /** Zeitleiste, Knöpfe und Menüs im Player in der Farbe des Titels */
    val playerMood: Boolean = true,
    val skipIntro: SkipMode = SkipMode.KNOPF,
    val skipOutro: SkipMode = SkipMode.KNOPF,
    val backMs: Int = 10_000,
    val fwdMs: Int = 10_000,
    val qHome: Int = -1,
    val qAway: Int = 0,
    /** links/rechts auf und ab: Helligkeit/Lautstärke */
    val swipeLevels: Boolean = true,
    /** seitlich wischen spult */
    val swipeSeek: Boolean = true,
    /** gedrückt halten: kurz doppelt so schnell */
    val holdSpeed: Boolean = true,
    /** Untertitel: Größe in % (80/100/125/150), Hintergrund 0/35/75 % */
    val subSize: Int = 100,
    val subBg: Int = 0,
    /** Untertitel: Helligkeit in % (reines Weiß blendet in dunklen Szenen) */
    val subLight: Int = 78,
    /**
     * HDR/Dolby Vision hell darstellen: der Decoder rechnet das Bild auf normalen Kontrast um (SDR). Dann folgt es dem
     * Helligkeitsregler wie jedes andere Video, statt als HDR dunkel zu wirken; aus = Original-HDR.
     */
    val hdrBright: Boolean = true,
    /** Rechner: Aufwand fürs Videobild – 0 = automatisch, 1 = immer schönstes Bild, 2 = sparsam */
    val picture: Int = 0,
) {
    /** überhaupt Intros? (dann schon beim Start mit anfragen) */
    val intro: Boolean get() = introFor != IntroFor.AUS
}

class PlayPrefs(private val prefs: Prefs) {
    private val _s = MutableStateFlow(read())
    val state: StateFlow<PlaySettings> = _s
    val value: PlaySettings get() = _s.value

    private fun read(): PlaySettings {
        val d = PlaySettings()
        // bisherige einzelne Qualitätswahl (rs-max-bitrate) übernehmen: eine feste Rate gilt dann für beide
        val old = prefs.getInt("rs-max-bitrate", 0)
        return PlaySettings(
            // früher nur an/aus (p-intro)
            introFor = runCatching { IntroFor.valueOf(prefs.getString("p-intro-vor", null)!!) }.getOrElse { if (prefs.getBoolean("p-intro", true)) IntroFor.ALLE else IntroFor.AUS },
            autoNext = prefs.getBoolean("p-next", d.autoNext),
            shuffleUnseen = prefs.getBoolean("p-shufun", d.shuffleUnseen),
            playerMood = prefs.getBoolean("p-pmood", d.playerMood),
            skipIntro = runCatching { SkipMode.valueOf(prefs.getString("p-skip-intro", null)!!) }.getOrDefault(d.skipIntro),
            skipOutro = runCatching { SkipMode.valueOf(prefs.getString("p-skip-outro", null)!!) }.getOrDefault(d.skipOutro),
            backMs = prefs.getInt("p-back", d.backMs),
            fwdMs = prefs.getInt("p-fwd", d.fwdMs),
            qHome = prefs.getInt("p-q-home", if (old > 0) old else d.qHome),
            qAway = prefs.getInt("p-q-away", if (old > 0) old else d.qAway),
            swipeLevels = prefs.getBoolean("p-sw-lv", d.swipeLevels),
            swipeSeek = prefs.getBoolean("p-sw-seek", d.swipeSeek),
            holdSpeed = prefs.getBoolean("p-hold", d.holdSpeed),
            subSize = prefs.getInt("p-sub-size", d.subSize),
            subBg = prefs.getInt("p-sub-bg", d.subBg),
            subLight = prefs.getInt("p-sub-light", d.subLight),
            hdrBright = prefs.getBoolean("p-hdr-sdr", d.hdrBright),
            picture = prefs.getInt("p-bild", d.picture),
        )
    }

    fun set(n: PlaySettings) {
        _s.value = n
        prefs.edit {
            putString("p-intro-vor", n.introFor.name); putBoolean("p-next", n.autoNext); putBoolean("p-shufun", n.shuffleUnseen)
            putBoolean("p-pmood", n.playerMood)
            putString("p-skip-intro", n.skipIntro.name); putString("p-skip-outro", n.skipOutro.name)
            putInt("p-back", n.backMs); putInt("p-fwd", n.fwdMs)
            putInt("p-q-home", n.qHome); putInt("p-q-away", n.qAway)
            putBoolean("p-sw-lv", n.swipeLevels); putBoolean("p-sw-seek", n.swipeSeek); putBoolean("p-hold", n.holdSpeed)
            putInt("p-sub-size", n.subSize); putInt("p-sub-bg", n.subBg); putInt("p-sub-light", n.subLight)
            putBoolean("p-hdr-sdr", n.hdrBright); putInt("p-bild", n.picture)
        }
    }

    fun update(f: (PlaySettings) -> PlaySettings) = set(f(value))
}
