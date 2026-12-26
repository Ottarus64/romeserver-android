package at.romeserver.nativ.data

import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.platform.edit
import at.romeserver.nativ.player.LangMemory
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import org.jellyfin.sdk.api.client.extensions.displayPreferencesApi
import java.util.UUID

/**
 * Kleiner Speicher im Jellyfin-Konto (Anzeigeeinstellungen „romeserver“) – für alles, was auf jedem Gerät gleich sein soll.
 * Jellyfin nimmt nur den ganzen Satz an: ein Schloss sorgt dafür, dass sich zwei Schreiber nicht gegenseitig überschreiben.
 */
class AccountStore(private val graph: AppGraph) {
    private val lock = Mutex()

    private suspend fun load(s: Session) = graph.repo.client(s).displayPreferencesApi.getDisplayPreferences("romeserver", UUID.fromString(s.userId), "emby").content

    suspend fun read(s: Session, key: String): String? = load(s).customPrefs?.get(key)

    suspend fun write(s: Session, key: String, value: String): Unit = lock.withLock {
        val p = load(s)
        graph.repo.client(s).displayPreferencesApi.updateDisplayPreferences("romeserver", UUID.fromString(s.userId), "emby", p.copy(customPrefs = p.customPrefs.orEmpty() + (key to value)))
    }
}

/** ein abgeglichener Wert: Inhalt und wann er geändert wurde (0 = nie angefasst, 1 = schon vor dem Abgleich eingestellt) */
@Serializable data class SyncValue(val v: String, val t: Long = 0)

/**
 * Einstellungen, die zum Konto gehören und nicht zum Gerät: Aussehen, Startseite, Spotlight, Sprache, Untertitel, Überspringen.
 * Je Wert gilt die jüngste Änderung. Nicht dabei ist, was vom Gerät abhängt (Verbindung, Downloads, Größe, Videoqualität, Gesten).
 */
class SettingsSync(private val graph: AppGraph) {
    private val prefs = graph.platform.prefs("rs-sync")
    private val busy = Mutex()
    @Volatile private var at = 0L

    @OptIn(FlowPreview::class)
    fun start() {
        graph.scope.launch {
            combine(graph.look.look, graph.play.state, graph.homeRows, graph.lang.state) { _, _, _, _ -> values() }
                .drop(1).debounce(1_200).collect { sync() }
        }
        pull()
    }

    /** beim Öffnen, nach dem Wiederverbinden und beim Zurückkommen auf die Startseite – höchstens einmal pro Minute */
    fun pull(force: Boolean = true) {
        if (!force && System.currentTimeMillis() - at < 60_000) return
        graph.scope.launch { sync() }
    }

    private fun values(): Map<String, String> {
        val l = graph.look.look.value; val p = graph.play.value; val g = graph.lang.state.value
        return mapOf(
            "accent" to l.accent, "ground" to l.ground, "mood" to l.mood.name, "spotAuto" to "${l.spotAuto}", "spotFrom" to l.spotFrom.sorted().joinToString(","), "spotOrder" to l.spotFrom.joinToString(","), "reqSpot" to l.reqSpot.name,
            "rows" to graph.homeRows.value.joinToString(","),
            "intro" to p.introFor.name, "next" to "${p.autoNext}", "unseen" to "${p.shuffleUnseen}", "playerMood" to "${p.playerMood}",
            "skipIntro" to p.skipIntro.name, "skipOutro" to p.skipOutro.name, "back" to "${p.backMs}", "fwd" to "${p.fwdMs}",
            "subSize" to "${p.subSize}", "subBg" to "${p.subBg}", "subLight" to "${p.subLight}",
            "lang" to g.rules.joinToString(";") { "${it.audio}>${it.sub}" }, "learn" to "${g.learn}",
        )
    }

    private fun apply(m: Map<String, String>) {
        fun <E : Enum<E>> pick(k: String, old: E): E = m[k]?.let { x -> old.declaringJavaClass.enumConstants.firstOrNull { it.name == x } } ?: old
        fun on(k: String, old: Boolean) = m[k]?.toBooleanStrictOrNull() ?: old
        fun num(k: String, old: Int) = m[k]?.toIntOrNull() ?: old
        val l = graph.look.look.value
        val l2 = l.copy(
            accent = m["accent"] ?: l.accent, ground = m["ground"] ?: l.ground, mood = pick("mood", l.mood), spotAuto = on("spotAuto", l.spotAuto), reqSpot = pick("reqSpot", l.reqSpot),
            // Auswahl und Reihenfolge getrennt: Apps vor 3.1.1 kennen nur die Auswahl
            spotFrom = LookPrefs.ordered(m["spotFrom"]?.split(',') ?: l.spotFrom, m["spotOrder"]?.split(',') ?: l.spotFrom).ifEmpty { l.spotFrom },
        )
        if (l2 != l) graph.look.set(l2)
        val p = graph.play.value
        val p2 = p.copy(
            introFor = pick("intro", p.introFor), autoNext = on("next", p.autoNext), shuffleUnseen = on("unseen", p.shuffleUnseen), playerMood = on("playerMood", p.playerMood),
            skipIntro = pick("skipIntro", p.skipIntro), skipOutro = pick("skipOutro", p.skipOutro), backMs = num("back", p.backMs), fwdMs = num("fwd", p.fwdMs),
            subSize = num("subSize", p.subSize), subBg = num("subBg", p.subBg), subLight = num("subLight", p.subLight),
        )
        if (p2 != p) graph.play.set(p2)
        m["rows"]?.split(',')?.filter { it.isNotBlank() }?.let { if (it.isNotEmpty() && it != graph.homeRows.value) graph.setHomeRows(it) }
        m["lang"]?.let { raw ->
            val r = raw.split(';').mapNotNull { x -> x.split('>').takeIf { it.size == 2 }?.let { LangMemory.Rule(it[0], it[1]) } }
            if (r != graph.lang.state.value.rules) graph.lang.setRules(r)
        }
        m["learn"]?.toBooleanStrictOrNull()?.let { if (it != graph.lang.state.value.learn) graph.lang.setLearn(it) }
    }

    private fun stored(k: String): Map<String, SyncValue>? = runCatching { prefs.getString(k, null)?.let { graph.rs.json.decodeFromString<Map<String, SyncValue>>(it) } }.getOrNull()

    private suspend fun sync() = busy.withLock {
        val s = graph.sessions.session.value ?: return@withLock
        at = System.currentTimeMillis()
        val cur = values()
        // was hier zuletzt stand, samt Zeitpunkten – gehört es einem anderen Konto, zählt es für dieses nicht
        val owner = prefs.getString("wer", null)
        val known = stamp(cur, if (owner == null) null else if (owner == s.userId) stored("stand") else cur.mapValues { SyncValue(it.value) }, DEFAULTS, at)
        // gleich merken: fällt das Netz jetzt aus, geht die Änderung beim nächsten Mal mit
        prefs.edit { putString("wer", s.userId); putString("stand", graph.rs.json.encodeToString(known)) }
        // abgeschaltet: nichts holen, nichts senden – die Zeitpunkte oben laufen mit, damit beim Einschalten die jüngste Änderung gilt
        if (!graph.look.look.value.share) return@withLock
        runCatching {
            val cloud = graph.accountStore.read(s, KEY)?.let { graph.rs.json.decodeFromString<Map<String, SyncValue>>(it) }.orEmpty()
            val m = merge(known, cloud)
            if (graph.sessions.session.value?.userId != s.userId) return@runCatching
            // inzwischen hier geändert? Dann diesen Wert stehen lassen, der nächste Durchgang bringt ihn ins Konto
            val now = values()
            apply(m.filter { (k, x) -> x.v != cur[k] && now[k] == cur[k] }.mapValues { it.value.v })
            val after = values()
            prefs.edit { putString("stand", graph.rs.json.encodeToString(m.mapValues { (k, x) -> if (now[k] == cur[k] && after[k] != null) x.copy(v = after.getValue(k)) else known[k] ?: x })) }
            // unbekannte Schlüssel (neuere App auf einem anderen Gerät) bleiben im Konto stehen
            if (m.any { (k, x) -> cloud[k] != x }) graph.accountStore.write(s, KEY, graph.rs.json.encodeToString(cloud + m))
        }.onFailure { at = 0L }
    }

    companion object {
        private const val KEY = "einstellungen"
        /** Vorgaben: was davon abweicht, hat jemand bewusst eingestellt und schlägt beim ersten Abgleich eine Vorgabe */
        private val DEFAULTS: Map<String, String> by lazy {
            val l = LookPrefs(); val p = PlaySettings()
            mapOf(
                "accent" to l.accent, "ground" to l.ground, "mood" to l.mood.name, "spotAuto" to "${l.spotAuto}", "spotFrom" to l.spotFrom.sorted().joinToString(","), "spotOrder" to l.spotFrom.joinToString(","), "reqSpot" to l.reqSpot.name,
                "rows" to JellyfinRepo.DEFAULT.joinToString(","),
                "intro" to p.introFor.name, "next" to "${p.autoNext}", "unseen" to "${p.shuffleUnseen}", "playerMood" to "${p.playerMood}",
                "skipIntro" to p.skipIntro.name, "skipOutro" to p.skipOutro.name, "back" to "${p.backMs}", "fwd" to "${p.fwdMs}",
                "subSize" to "${p.subSize}", "subBg" to "${p.subBg}", "subLight" to "${p.subLight}", "lang" to "", "learn" to "true",
            )
        }

        /** Zeitpunkte zum jetzigen Stand: Geändertes bekommt [now]; ohne früheren Stand 1 für Eingestelltes, 0 für Vorgaben */
        fun stamp(cur: Map<String, String>, last: Map<String, SyncValue>?, defaults: Map<String, String>, now: Long): Map<String, SyncValue> = cur.mapValues { (k, v) ->
            val old = last?.get(k)
            when { old == null -> SyncValue(v, if (v == defaults[k]) 0 else 1); old.v == v -> old; else -> SyncValue(v, now) }
        }

        /** je Wert die jüngere Änderung; bei Gleichstand gilt das Konto */
        fun merge(here: Map<String, SyncValue>, cloud: Map<String, SyncValue>): Map<String, SyncValue> = here.mapValues { (k, h) -> cloud[k]?.takeIf { it.t >= h.t } ?: h }
    }
}
