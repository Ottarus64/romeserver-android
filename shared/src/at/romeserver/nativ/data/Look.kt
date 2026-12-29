package at.romeserver.nativ.data

import at.romeserver.nativ.platform.Platform
import at.romeserver.nativ.platform.edit
import at.romeserver.nativ.design.Mood
import at.romeserver.nativ.design.MoodColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** Farbstimmung: Aus · Adaptiv (Detailseiten und Player nehmen die Farbe des Titels an) · Überall (die ganze App folgt dem zuletzt besuchten Titel) */
enum class MoodMode(val label: String, val hint: String) {
    AUS("Aus", "Immer deine Akzentfarbe"),
    ADAPTIV("Adaptiv", "Detailseiten und Player in der Farbe des Titels"),
    UEBERALL("Überall", "Die ganze App in der Farbe des zuletzt besuchten Titels"),
}

/** was auf der Anfragen-Seite im großen Bild steht */
enum class ReqSpot(val label: String, val hint: String) {
    MIX("Gemischt", "Abwechselnd für dich und gerade angesagt"),
    PERSOENLICH("Nur für dich", "Empfehlungen aus dem, was du gern schaust"),
    BELIEBT("Nur neu und beliebt", "Was gerade viele schauen und gut bewertet ist"),
    ERST("Erst das Beliebteste der Woche", "Danach Empfehlungen für dich"),
}

data class LookPrefs(val accent: String = "Terrakotta", val ground: String = "grau", val mood: MoodMode = MoodMode.ADAPTIV, val spotAuto: Boolean = true, /** Größe der Oberfläche in Prozent (nur Rechner) */ val zoom: Int = 100, /** woraus das Spotlight wählt */ val spotFrom: List<String> = SPOT, /** „Weiter ansehen“ laufend mit den anderen Geräten abgleichen (nur dieses Gerät) */ val live: Boolean = true, /** Einstellungen mit dem Konto abgleichen (nur dieses Gerät) */ val share: Boolean = true, val reqSpot: ReqSpot = ReqSpot.MIX, /** Folgen einer Serie am Handy untereinander statt zum Wischen (nur dieses Gerät) */ val epList: Boolean = false, /** Staffeln und Folgen am Handy wie bis 3.4 */ val epOld: Boolean = false) {
    companion object {
        /** Quellen des Spotlights in der Reihenfolge der Vorgabe */
        val SPOT = listOf("resume", "fresh", "liked", "rated")

        /** gewählte Quellen in der gewünschten Reihenfolge; was darin fehlt, kommt hinten nach */
        fun ordered(chosen: Collection<String>, order: List<String>): List<String> = (order + SPOT).distinct().filter { it in chosen && it in SPOT }
    }
}

/** Aussehen: gewählte Akzentfarbe, Hintergrund, Farbstimmung – und die Stimmungsfarben der Titel (gemerkt im Gerät) */
class Look(private val platform: Platform) {
    private val prefs = platform.prefs("rs-look")
    private val moods = platform.prefs("rs-mood-v6")
    private val mem = HashMap<String, MoodColors?>()

    private val _prefs = MutableStateFlow(
        LookPrefs(
            accent = prefs.getString("accent", null) ?: "Terrakotta",
            ground = prefs.getString("ground", null) ?: "grau",
            mood = runCatching { MoodMode.valueOf(prefs.getString("mood", null) ?: "ADAPTIV") }.getOrDefault(MoodMode.ADAPTIV),
            spotAuto = prefs.getBoolean("spot-auto", true),
            zoom = prefs.getInt("zoom", 100),
            // „spot-order“ gibt es erst seit 3.1.1 – vorher hatte die Reihenfolge keine Bedeutung
            spotFrom = prefs.getString("spot-from", null)?.split(',')?.let { LookPrefs.ordered(it, prefs.getString("spot-order", null)?.split(',').orEmpty()) }?.ifEmpty { null } ?: LookPrefs.SPOT,
            live = prefs.getBoolean("live", true),
            share = prefs.getBoolean("share", true),
            reqSpot = runCatching { ReqSpot.valueOf(prefs.getString("req-spot", null) ?: "MIX") }.getOrDefault(ReqSpot.MIX),
            // bis 3.4 stand die Wahl bei den Folgen selbst
            epList = prefs.getBoolean("ep-list", platform.prefs("rs-app").getString("rs-ep-view", null) == "liste"),
            epOld = prefs.getBoolean("ep-old", false),
        ),
    )
    val look: StateFlow<LookPrefs> = _prefs

    /** „Überall“: Farbe des zuletzt besuchten Titels (auch nach einem Neustart) */
    private val _global = MutableStateFlow(MoodColors.unpack(prefs.getString("global-v6", null)))
    val global: StateFlow<MoodColors?> = _global

    fun set(p: LookPrefs) {
        val old = _prefs.value
        _prefs.value = p
        prefs.edit { putString("accent", p.accent); putString("ground", p.ground); putString("mood", p.mood.name); putBoolean("spot-auto", p.spotAuto); putInt("zoom", p.zoom); p.spotFrom.joinToString(",").let { putString("spot-from", it); putString("spot-order", it) }; putBoolean("live", p.live); putBoolean("share", p.share); putBoolean("ep-list", p.epList); putBoolean("ep-old", p.epOld); putString("req-spot", p.reqSpot.name) }
        // neue Akzentfarbe gewählt: die gemerkte Titelfarbe weicht (wie im Web – erst der nächste Titel färbt wieder um)
        if (p.accent != old.accent || p.mood != MoodMode.UEBERALL) setGlobal(null)
    }

    /** Strg + Plus/Minus: eine Stufe größer (1) oder kleiner (-1), Strg + 0: zurück auf 100 % (0) */
    fun zoomStep(dir: Int) {
        val all = at.romeserver.nativ.design.RsLayout.ZOOMS
        val i = all.indexOf(_prefs.value.zoom).let { if (it < 0) all.indexOf(100) else it }
        set(_prefs.value.copy(zoom = if (dir == 0) 100 else all[(i + dir).coerceIn(0, all.lastIndex)]))
    }

    fun visited(m: MoodColors?) { if (_prefs.value.mood == MoodMode.UEBERALL && m != null) setGlobal(m) }

    private fun setGlobal(m: MoodColors?) {
        _global.value = m
        prefs.edit { if (m == null) remove("global-v6") else putString("global-v6", m.pack()) }
    }

    /** derselbe Titel auf einer anderen Seite (Bibliothek ↔ Seerr): gleich dieselbe Farbe, statt dass sie beim Öffnen wechselt */
    fun adopt(id: String, from: String) { cached(from)?.let { mem[id] = it } }

    fun cached(id: String): MoodColors? = mem[id] ?: MoodColors.unpack(moods.getString(id, null))

    /**
     * Stimmung eines Titels: Hintergrundbild (48 px) und Poster (32 px) winzig holen, wie im Web auf 32 × 18 bzw. 16 × 24 Punkte
     * verkleinern (jede Quelle zählt gleich viel, das Poster etwas mehr) und daraus die Farbe bestimmen. Gemerkt im Gerät.
     */
    suspend fun moodOf(id: String, backdropUrl: String?, posterUrl: String?): MoodColors? {
        if (mem.containsKey(id)) return mem[id]
        moods.getString(id, null)?.let { s -> return (if (s.isEmpty()) null else MoodColors.unpack(s)).also { mem[id] = it } }
        // läuft schon (beim Antippen angestoßen): dasselbe Ergebnis abwarten statt ein zweites Mal zu rechnen
        val d = synchronized(running) {
            running[id] ?: work.async { compute(id, backdropUrl, posterUrl) }.also { running[id] = it }
        }
        return d.await().also { synchronized(running) { running.remove(id) } }
    }

    /** schon beim Antippen einer Karte anstoßen (Bilder der Karte) – beim Öffnen ist die Farbe dann meist schon da */
    fun prime(id: String, backdropUrl: String?, posterUrl: String?) {
        if (_prefs.value.mood == MoodMode.AUS || (backdropUrl == null && posterUrl == null)) return
        if (mem.containsKey(id) || moods.contains(id)) return
        work.launch { runCatching { moodOf(id, backdropUrl, posterUrl) } }
    }

    private val running = HashMap<String, kotlinx.coroutines.Deferred<MoodColors?>>()
    private val work = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)

    private suspend fun compute(id: String, backdropUrl: String?, posterUrl: String?): MoodColors? {
        var got = false
        val m = withContext(Dispatchers.Default) {
            coroutineScope {
                val bd = async { backdropUrl?.let { small(it.withWidth(48), 32, 18, 1.0) } }
                val po = async { posterUrl?.let { small(it.withWidth(32), 16, 24, 1.15) } }
                val px = (bd.await() ?: emptyList()) + (po.await() ?: emptyList())
                if (px.isEmpty()) return@coroutineScope null
                got = true
                Mood.of(px)
            }
        }
        // Bilder nicht bekommen (Funkloch): nicht als „farblos“ merken, beim nächsten Öffnen neu versuchen
        if (!got && (backdropUrl != null || posterUrl != null)) return null
        mem[id] = m
        moods.edit { putString(id, m?.pack() ?: "") }
        return m
    }

    private suspend fun small(url: String, w: Int, h: Int, wt: Double): List<Mood.Px>? = runCatching {
        // die Plattform holt das Bild und verkleinert es (Android: Coil + Bitmap, Linux: Skia)
        val px = platform.pixels(url, w, h) ?: return null
        val per = wt * 84.0 / (w * h)
        px.map { c -> Mood.Px((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF, per) }
    }.getOrNull()

    private fun String.withWidth(w: Int): String = replace(Regex("([?&])maxWidth=\\d+"), "$1maxWidth=$w")
}
