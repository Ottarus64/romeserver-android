package at.romeserver.nativ.data

import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.edit
import androidx.core.graphics.scale
import at.romeserver.nativ.design.Mood
import at.romeserver.nativ.design.MoodColors
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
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

data class LookPrefs(val accent: String = "Terrakotta", val ground: String = "grau", val mood: MoodMode = MoodMode.ADAPTIV, val spotAuto: Boolean = true)

/** Aussehen: gewählte Akzentfarbe, Hintergrund, Farbstimmung – und die Stimmungsfarben der Titel (gemerkt im Gerät) */
class Look(private val context: Context) {
    private val prefs = context.getSharedPreferences("rs-look", Context.MODE_PRIVATE)
    private val moods = context.getSharedPreferences("rs-mood-v5", Context.MODE_PRIVATE)
    private val mem = HashMap<String, MoodColors?>()

    private val _prefs = MutableStateFlow(
        LookPrefs(
            accent = prefs.getString("accent", null) ?: "Terrakotta",
            ground = prefs.getString("ground", null) ?: "grau",
            mood = runCatching { MoodMode.valueOf(prefs.getString("mood", null) ?: "ADAPTIV") }.getOrDefault(MoodMode.ADAPTIV),
            spotAuto = prefs.getBoolean("spot-auto", true),
        ),
    )
    val look: StateFlow<LookPrefs> = _prefs

    /** „Überall“: Farbe des zuletzt besuchten Titels (auch nach einem Neustart) */
    private val _global = MutableStateFlow(MoodColors.unpack(prefs.getString("global", null)))
    val global: StateFlow<MoodColors?> = _global

    fun set(p: LookPrefs) {
        val old = _prefs.value
        _prefs.value = p
        prefs.edit { putString("accent", p.accent); putString("ground", p.ground); putString("mood", p.mood.name); putBoolean("spot-auto", p.spotAuto) }
        // neue Akzentfarbe gewählt: die gemerkte Titelfarbe weicht (wie im Web – erst der nächste Titel färbt wieder um)
        if (p.accent != old.accent || p.mood != MoodMode.UEBERALL) setGlobal(null)
    }

    fun visited(m: MoodColors?) { if (_prefs.value.mood == MoodMode.UEBERALL && m != null) setGlobal(m) }

    private fun setGlobal(m: MoodColors?) {
        _global.value = m
        prefs.edit { if (m == null) remove("global") else putString("global", m.pack()) }
    }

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
        val m = withContext(Dispatchers.Default) {
            coroutineScope {
                val bd = async { backdropUrl?.let { small(it.withWidth(48), 32, 18, 1.0) } }
                val po = async { posterUrl?.let { small(it.withWidth(32), 16, 24, 1.15) } }
                val px = (bd.await() ?: emptyList()) + (po.await() ?: emptyList())
                if (px.isEmpty()) return@coroutineScope null
                Mood.of(px)
            }
        }
        mem[id] = m
        moods.edit { putString(id, m?.pack() ?: "") }
        return m
    }

    private suspend fun small(url: String, w: Int, h: Int, wt: Double): List<Mood.Px>? = runCatching {
        val req = ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).allowHardware(false).build()
        val bmp: Bitmap = SingletonImageLoader.get(context).execute(req).image?.toBitmap() ?: return null
        val s = bmp.scale(w, h, true)
        val per = wt * 84.0 / (w * h)
        val out = ArrayList<Mood.Px>(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val c = s.getPixel(x, y)
            out += Mood.Px((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF, per)
        }
        out
    }.getOrNull()

    private fun String.withWidth(w: Int): String = replace(Regex("([?&])maxWidth=\\d+"), "$1maxWidth=$w")
}
