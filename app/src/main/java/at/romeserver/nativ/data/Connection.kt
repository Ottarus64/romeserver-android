package at.romeserver.nativ.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Automatischer Wechsel zwischen Heimnetz und Tailscale (wie in der bisherigen App, dort RsConnection).
 *
 * Zwei Wege zum selben Server: zu Hause die lokale Adresse (schnell), unterwegs die Tailscale-Adresse. Beide werden
 * gleichzeitig gefragt (/System/Info/Public); die lokale gewinnt, wenn sie antwortet – und nur, wenn dort wirklich derselbe
 * Server läuft (Server-Id), nicht irgendein Gerät mit derselben Adresse in einem fremden WLAN. Neu geprüft wird bei jedem
 * Netzwechsel, wenn eine Anfrage scheitert, offline alle paar Sekunden, nach einer Pause im Vordergrund und über Tailscale
 * regelmäßig (vielleicht ist man wieder zu Hause).
 *
 * Anders als in der alten App gibt es keinen Vermittler: Jellyfin-Aufrufe nehmen einfach die gerade gültige Adresse
 * ([current]); Bilder und Videos, deren Adressen noch den alten Weg enthalten, biegt [rewrite] unterwegs um – so laufen
 * Reihen und Wiedergaben nach einem Wechsel einfach weiter.
 *
 * Schneller Wechsel (Vorbild AFinity): Bevor gefragt wird, schaut die App ins Netz selbst – liegt die Heim-Adresse direkt
 * im WLAN, in dem man gerade ist (Route ohne Gateway)? Wenn nein, wird auf sie gar nicht erst gewartet. Je Netz merkt sie
 * sich den Weg, der zuletzt ging, und nimmt ihn beim Wiederkommen sofort (geprüft wird danach). Alle Verbindungen teilen
 * einen Pool ([pool]); bei jedem Netzwechsel fliegen die alten, toten Verbindungen hinaus, statt auf Zeitüberschreitung
 * zu warten.
 */
class Connection(context: Context) {
    enum class Kind { LOCAL, TAILSCALE }

    sealed interface State {
        /** keine zwei Wege eingerichtet → es gilt einfach die Anmelde-Adresse */
        data object Off : State
        data object Probing : State
        data class Online(val base: String, val kind: Kind, val ms: Long) : State
        data object Offline : State
    }

    /** Ergebnis einer Prüfung (Einstellungen: „Prüfen“) */
    data class Probe(val ok: Boolean, val ms: Long = 0, val name: String = "", val id: String = "", val why: String? = null)

    private val app = context.applicationContext
    /** Wege gelten je Server ([select]); „rs-conn“ gehört dem ersten Server, weitere bekommen eine eigene Datei */
    @Volatile private var prefs = app.getSharedPreferences("rs-conn", Context.MODE_PRIVATE)
    @Volatile private var server: String? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    private val _state = MutableStateFlow<State>(State.Off)
    val state: StateFlow<State> = _state

    /** hat das Gerät überhaupt ein Netz? (Flugmodus, kein WLAN/Mobilfunk → sofort offline, ohne auf Zeitüberschreitungen zu warten) */
    private val _net = MutableStateFlow(true)
    val net: StateFlow<Boolean> = _net

    // Prüfen immer über eine frische Verbindung: eine alte (z. B. noch aus dem WLAN) wäre nach einem Netzwechsel tot
    /** gemeinsamer Verbindungs-Pool aller Clients der App – nach einem Netzwechsel wird er geleert */
    val pool = ConnectionPool()

    /** Grundlage für jeden Client, der mit dem Server spricht: gemeinsamer Pool, folgt dem gültigen Weg */
    fun http(): OkHttpClient.Builder = OkHttpClient.Builder().connectionPool(pool).addInterceptor(rewrite)

    private val probeClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .retryOnConnectionFailure(false)
        .followRedirects(true)
        .build()

    val local: String? get() = prefs.getString("local", null)?.ifBlank { null }
    val tailscale: String? get() = prefs.getString("tailscale", null)?.ifBlank { null }
    val enabled: Boolean get() = local != null || tailscale != null

    /** Adresse für Jellyfin-Aufrufe: der gerade gültige Weg; offline/unbekannt der zuletzt gültige, sonst null (→ Anmelde-Adresse) */
    fun current(): String? = (_state.value as? State.Online)?.base ?: prefs.getString("last", null)?.takeIf { it == local || it == tailscale }

    // vor init: watchNetwork() setzt sie dort schon
    private var transport = ""
    @Volatile private var lastKey: String? = null
    private var lastProbe = 0L
    private var loop: Job? = null
    private var debounce: Job? = null

    init {
        watchNetwork()
        if (enabled) { refreshAsync(); startLoop() }
    }

    /**
     * Zweiter Server: Heimnetz/Tailscale sind Wege zu genau einem Server. Beim Wechsel auf ein Konto eines anderen Servers
     * gelten dessen Wege (oder keine – dann einfach die Anmelde-Adresse); nichts von Server A wird für B benutzt.
     */
    fun select(serverIn: String?) {
        val s = normalize(serverIn) ?: return
        if (s == server) return
        server = s
        val main = app.getSharedPreferences("rs-conn", Context.MODE_PRIVATE)
        val owner = main.getString("owner", null)
        val next = when {
            owner == null -> { main.edit { putString("owner", s) }; main }
            owner == s -> main
            else -> app.getSharedPreferences("rs-conn-" + Integer.toHexString(s.hashCode()), Context.MODE_PRIVATE)
        }
        if (next === prefs) return
        prefs = next
        loop?.cancel(); loop = null
        if (enabled) { _state.value = State.Probing; startLoop(); refreshAsync(force = true) } else _state.value = State.Off
    }

    // ---- Einrichten ----

    /** Wege speichern; geänderte Adressen → Server-Id neu lernen */
    fun save(localIn: String?, tailscaleIn: String?) {
        val l = normalize(localIn)
        val t = normalize(tailscaleIn)
        val changed = l != local || t != tailscale
        prefs.edit {
            putString("local", l); putString("tailscale", t)
            if (changed) { remove("id"); remove("last") }
        }
        if (enabled) { startLoop(); refreshAsync(force = true) } else _state.value = State.Off
    }

    /**
     * Nach der Anmeldung: die eingegebene Adresse ist – je nachdem, ob sie im Heimnetz liegt – der Weg „zu Hause“ oder
     * „unterwegs“. Den Heimweg nennt der Server selbst (LocalAddress; Docker-interne 172er-Adressen zählen nicht).
     * Ein schon eingetragener anderer Weg bleibt erhalten.
     */
    suspend fun autoSetup(server: String) {
        val h = normalize(server) ?: return
        val host = h.toHttpUrlOrNull()?.host ?: return
        if (isLan(host)) save(h, tailscale)
        else save(local ?: serverLocalAddress(h), h)
    }

    // ---- Prüfen ----

    fun onForeground() {
        if (enabled && SystemClock.elapsedRealtime() - lastProbe > 20_000) refreshAsync()
    }

    /** Eine Anfrage über [base] ist gescheitert → sofort neu prüfen (höchstens alle 1,5 s) */
    fun reportFailure(base: String) {
        val s = _state.value
        if (s is State.Online && s.base == base && SystemClock.elapsedRealtime() - lastProbe > 1_500) refreshAsync()
    }

    /** „Erneut versuchen“: jetzt prüfen und das Ergebnis abwarten (höchstens ein paar Sekunden) */
    suspend fun checkNow() { if (enabled) withTimeoutOrNull(5_000) { refresh(force = true) } }

    fun refreshAsync(force: Boolean = false) {
        if (!enabled) return
        scope.launch { refresh(force) }
    }

    private suspend fun refresh(force: Boolean = false) {
        if (!enabled) { _state.value = State.Off; return }
        if (lock.isLocked && !force) return
        lock.withLock {
            lastProbe = SystemClock.elapsedRealtime()
            val before = _state.value
            if (before !is State.Online) _state.value = State.Probing
            val id = prefs.getString("id", null)
            val where = localWhere()
            // Heim-Adresse gar nicht erreichbar von hier (mobil, fremdes WLAN ohne passende Route) → nicht fragen, nicht warten
            val l = local?.takeIf { where != Where.NONE }
            val t = tailscale
            val lj = l?.let { scope.async { probe(it, if (where == Where.LINK) 1_500 else 1_800) } }
            val tj = t?.let { scope.async { probe(it, 3_000) } }
            // auf die lokale warten – hat Tailscale schon geantwortet, nur noch kurz (liegt sie im WLAN, etwas länger)
            var lr: Probe? = null
            if (lj != null) {
                val end = SystemClock.elapsedRealtime() + 2_000
                val grace = if (where == Where.LINK) 500L else 200L
                while (true) {
                    if (lj.isCompleted) { lr = lj.await(); break }
                    if (tj != null && tj.isCompleted && tj.await().ok) { lr = withTimeoutOrNull(grace) { lj.await() }; break }
                    if (SystemClock.elapsedRealtime() > end) break
                    delay(20)
                }
                if (lr == null) lj.cancel()
            }
            val next: State = if (l != null && lr != null && lr.ok && (id == null || lr.id == id)) {
                tj?.cancel()
                learn(lr.id)
                State.Online(l, Kind.LOCAL, lr.ms)
            } else {
                val tr = tj?.await()
                if (t != null && tr != null && tr.ok && (id == null || tr.id == id)) {
                    learn(tr.id)
                    State.Online(t, Kind.TAILSCALE, tr.ms)
                } else State.Offline
            }
            (next as? State.Online)?.let { on ->
                prefs.edit { putString("last", on.base); netKey()?.let { putString("weg-$it", on.kind.name) } }
            }
            if ((before as? State.Online)?.base != (next as? State.Online)?.base) pool.evictAll()
            _state.value = next
        }
    }

    private fun learn(id: String) {
        if (id.isNotEmpty() && prefs.getString("id", null) == null) prefs.edit { putString("id", id) }
    }

    /** Antwortet unter [base] ein Jellyfin? (mit Antwortzeit, Name, Id – oder dem Grund in Worten) */
    fun probe(base: String, timeoutMs: Long): Probe {
        val t0 = SystemClock.elapsedRealtime()
        return try {
            val c = probeClient.newBuilder()
                .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS).readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .callTimeout(timeoutMs + 500, TimeUnit.MILLISECONDS).build()
            val req = Request.Builder().url("$base/System/Info/Public").header("Accept", "application/json").header("Connection", "close").build()
            c.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return Probe(false, why = "Antwort ${r.code}")
                val j = JSONObject(r.body?.string().orEmpty())
                val id = j.optString("Id")
                if (id.isEmpty()) Probe(false, why = "kein Jellyfin") else Probe(true, SystemClock.elapsedRealtime() - t0, j.optString("ServerName"), id)
            }
        } catch (e: Exception) {
            Probe(false, why = when (e) {
                is java.net.UnknownHostException -> "Name nicht gefunden"
                is java.net.SocketTimeoutException, is java.io.InterruptedIOException -> "keine Antwort"
                is java.net.ConnectException -> "nicht erreichbar"
                is javax.net.ssl.SSLException -> "kein HTTPS"
                else -> e.javaClass.simpleName
            })
        }
    }

    /** Einstellungen: beide Adressen prüfen, ohne den Weg zu ändern */
    suspend fun test(l: String?, t: String?): Pair<Probe?, Probe?> = kotlinx.coroutines.coroutineScope {
        val a = normalize(l)?.let { async(Dispatchers.IO) { probe(it, 3_000) } }
        val b = normalize(t)?.let { async(Dispatchers.IO) { probe(it, 4_000) } }
        a?.await() to b?.await()
    }

    private fun serverLocalAddress(base: String): String? = try {
        val c = probeClient.newBuilder().callTimeout(3, TimeUnit.SECONDS).build()
        c.newCall(Request.Builder().url("$base/System/Info/Public").header("Accept", "application/json").build()).execute().use { r ->
            if (!r.isSuccessful) return null
            val la = normalize(JSONObject(r.body?.string().orEmpty()).optString("LocalAddress"))
            val host = la?.toHttpUrlOrNull()?.host
            la?.takeIf { host != null && isLan(host) && !DOCKER.containsMatchIn(host) }
        }
    } catch (_: Exception) { null }

    // ---- Netzwechsel und regelmäßige Prüfung ----

    private fun watchNetwork() {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        _net.value = cm.activeNetwork != null
        lastKey = netKey()
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { _net.value = true; changed() }
                override fun onLost(network: Network) { _net.value = cm.activeNetwork != null; changed() }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    // nur echte Wechsel (WLAN ↔ mobil, VPN an/aus) – Signalstärke & Co. lösen das hier dauernd aus
                    val sig = buildString {
                        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) append("wlan ")
                        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) append("mobil ")
                        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) append("lan ")
                        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) append("vpn")
                    }
                    if (sig != transport) { transport = sig; changed() }
                }
            })
            // Mit Tailscale ist das VPN das Standardnetz und bleibt es auch, wenn darunter WLAN gegen mobil getauscht wird –
            // das merkt nur, wer auf die Netze darunter selbst hört (wie AFinity)
            cm.registerNetworkCallback(
                android.net.NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = keyChanged()
                    override fun onLost(network: Network) = keyChanged()
                    override fun onLinkPropertiesChanged(network: Network, lp: android.net.LinkProperties) = keyChanged()
                },
            )
        }
    }

    /** nur reagieren, wenn sich das Netz wirklich geändert hat (anderes WLAN, WLAN weg, mobil dazu) */
    private fun keyChanged() {
        val k = netKey()
        if (k != lastKey) { lastKey = k; changed() }
    }

    private fun changed() {
        if (!enabled) return
        // tote Verbindungen des alten Netzes sofort weg – sonst hängen Anfragen bis zur Zeitüberschreitung
        pool.evictAll()
        quickSwitch()
        debounce?.cancel()
        debounce = scope.launch { delay(300); refresh(force = true) }
    }

    /**
     * Sofort, ohne zu fragen: liegt die Heim-Adresse nicht mehr im Netz, gilt gleich Tailscale; kommt man in ein Netz, in
     * dem zuletzt das Heimnetz ging, gilt gleich wieder das Heimnetz. Die Prüfung danach bestätigt oder korrigiert.
     */
    private fun quickSwitch() {
        val s = _state.value as? State.Online ?: return
        val l = local ?: return
        val t = tailscale
        val where = localWhere()
        val remembered = netKey()?.let { prefs.getString("weg-$it", null) }
        when {
            s.kind == Kind.LOCAL && where == Where.NONE && t != null -> _state.value = State.Online(t, Kind.TAILSCALE, s.ms)
            s.kind == Kind.TAILSCALE && where == Where.LINK && remembered == Kind.LOCAL.name -> _state.value = State.Online(l, Kind.LOCAL, s.ms)
        }
    }

    // ---- Wo liegt die Heim-Adresse? ----

    private enum class Where { LINK, ROUTED, NONE, UNKNOWN }

    /**
     * LINK = direkt im WLAN/LAN, in dem man gerade ist; ROUTED = über ein VPN erreichbar (z. B. Tailscale-Subnetz);
     * NONE = von hier aus keine Route (mobil unterwegs); UNKNOWN = Name statt Zahl o. Ä. → wie bisher einfach fragen.
     */
    @Suppress("DEPRECATION")
    private fun localWhere(): Where {
        val host = local?.toHttpUrlOrNull()?.host ?: return Where.UNKNOWN
        val addr = runCatching { if (android.net.InetAddresses.isNumericAddress(host)) android.net.InetAddresses.parseNumericAddress(host) else null }.getOrNull()
            ?: return Where.UNKNOWN
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return Where.UNKNOWN
        var routed = false
        for (n in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(n) ?: continue
            val lp = cm.getLinkProperties(n) ?: continue
            val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            val hit = lp.routes.any { r -> !r.isDefaultRoute && r.destination.contains(addr) && (vpn || !r.hasGateway()) }
            if (!hit) continue
            if (!vpn && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) return Where.LINK
            if (vpn) routed = true
        }
        return if (routed) Where.ROUTED else Where.NONE
    }

    /**
     * Kennung des Netzes darunter (ohne VPN): direkt angebundene Bereiche + DNS des WLANs/LANs, sonst „mobil“. So wird das
     * Heim-WLAN wiedererkannt, ohne den WLAN-Namen zu brauchen (der verlangt die Standort-Berechtigung).
     */
    @Suppress("DEPRECATION")
    private fun netKey(): String? {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return null
        val parts = cm.allNetworks.mapNotNull { n ->
            val caps = cm.getNetworkCapabilities(n) ?: return@mapNotNull null
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return@mapNotNull null
            val lp = cm.getLinkProperties(n) ?: return@mapNotNull null
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ->
                    "w:" + lp.routes.filter { !it.isDefaultRoute && !it.hasGateway() }.map { it.destination.toString() }.sorted().joinToString(",") +
                        "|" + lp.dnsServers.mapNotNull { it.hostAddress }.sorted().joinToString(",")
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobil"
                else -> null
            }
        }.sorted()
        if (parts.isEmpty()) return null
        // im WLAN zählt nur das WLAN (mobil läuft oft nebenher mit)
        val key = parts.filter { it.startsWith("w:") }.ifEmpty { parts }.joinToString(";")
        return Integer.toHexString(key.hashCode())
    }

    private fun startLoop() {
        if (loop?.isActive == true) return
        loop = scope.launch {
            var wait = 4_000L
            while (true) {
                when (val s = _state.value) {
                    State.Offline -> { delay(wait); wait = (wait * 3 / 2).coerceAtMost(15_000); if (_state.value == State.Offline) refresh() }
                    is State.Online -> {
                        wait = 4_000
                        delay(30_000)
                        // über Tailscale: vielleicht wieder zu Hause?
                        if (s.kind == Kind.TAILSCALE && local != null && _state.value == s) refresh()
                    }
                    State.Off -> return@launch
                    State.Probing -> delay(500)
                }
            }
        }
    }

    // ---- Umbiegen ----

    /**
     * Für Bilder und Videos: eine Adresse, die noch auf den anderen Weg zeigt (in Reihen, die vor dem Wechsel geladen
     * wurden; im Player), geht an den gültigen. Scheitert der Weg mit einem Netzfehler, wird sofort neu geprüft.
     */
    val rewrite = Interceptor { chain ->
        val req = chain.request()
        val cur = current()?.toHttpUrlOrNull()
        val u = req.url
        val other = listOfNotNull(local, tailscale).mapNotNull { it.toHttpUrlOrNull() }
        val swap = cur != null && other.any { o -> o.host == u.host && o.port == u.port && o.scheme == u.scheme } &&
            (cur.host != u.host || cur.port != u.port || cur.scheme != u.scheme)
        val out: Request = if (swap) req.newBuilder().url(u.newBuilder().scheme(cur!!.scheme).host(cur.host).port(cur.port).build()).build() else req
        try {
            chain.proceed(out)
        } catch (e: IOException) {
            current()?.let { reportFailure(it) }
            throw e
        }
    }

    companion object {
        private val LAN = Regex("^(10\\.|192\\.168\\.|172\\.(1[6-9]|2\\d|3[01])\\.|169\\.254\\.)|\\.local$|^localhost$", RegexOption.IGNORE_CASE)
        private val DOCKER = Regex("^172\\.(1[7-9]|2\\d|3[01])\\.")

        fun isLan(host: String) = LAN.containsMatchIn(host)

        /** Adresse vereinheitlichen: Schema ergänzen, Schrägstrich am Ende weg; „“ → null */
        fun normalize(raw: String?): String? {
            var s = raw?.trim().orEmpty()
            if (s.isEmpty()) return null
            if (!s.contains("://")) s = "http://$s"
            s = s.trimEnd('/')
            val u = s.toHttpUrlOrNull() ?: return null
            // ohne Port: Jellyfins Standard (8096) – wie beim Anmelden; https ohne Port bleibt 443 (Reverse-Proxy)
            if (u.scheme == "http" && !Regex(":\\d+").containsMatchIn(s.substringAfter("://").substringBefore('/'))) {
                return u.newBuilder().port(8096).build().toString().trimEnd('/')
            }
            return s
        }
    }
}
