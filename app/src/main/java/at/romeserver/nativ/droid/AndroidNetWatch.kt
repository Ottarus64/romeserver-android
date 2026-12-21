package at.romeserver.nativ.droid

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import at.romeserver.nativ.platform.NetWatch
import java.net.InetAddress

/** Netz am Handy über ConnectivityManager (wie bisher in Connection) */
class AndroidNetWatch(context: Context) : NetWatch {
    private val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private var transport = ""

    override fun hasNet(): Boolean = cm?.activeNetwork != null

    override fun start(onNet: (Boolean) -> Unit, onChange: () -> Unit) {
        val cm = cm ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { onNet(true); onChange() }
                override fun onLost(network: Network) { onNet(cm.activeNetwork != null); onChange() }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    // nur echte Wechsel (WLAN ↔ mobil, VPN an/aus) – Signalstärke & Co. lösen das hier dauernd aus
                    val sig = buildString {
                        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) append("wlan ")
                        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) append("mobil ")
                        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) append("lan ")
                        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) append("vpn")
                    }
                    if (sig != transport) { transport = sig; onChange() }
                }
            })
            // Mit Tailscale ist das VPN das Standardnetz und bleibt es auch, wenn darunter WLAN gegen mobil getauscht wird –
            // das merkt nur, wer auf die Netze darunter selbst hört (wie AFinity); ob sich wirklich etwas geändert hat,
            // entscheidet Connection an der Kennung (key)
            cm.registerNetworkCallback(
                android.net.NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = onChange()
                    override fun onLost(network: Network) = onChange()
                    override fun onLinkPropertiesChanged(network: Network, lp: android.net.LinkProperties) = onChange()
                },
            )
        }
    }

    @Suppress("DEPRECATION")
    override fun where(addr: InetAddress): NetWatch.Where {
        val cm = cm ?: return NetWatch.Where.UNKNOWN
        var routed = false
        for (n in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(n) ?: continue
            val lp = cm.getLinkProperties(n) ?: continue
            val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            val hit = lp.routes.any { r -> !r.isDefaultRoute && r.destination.contains(addr) && (vpn || !r.hasGateway()) }
            if (!hit) continue
            if (!vpn && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) return NetWatch.Where.LINK
            if (vpn) routed = true
        }
        return if (routed) NetWatch.Where.ROUTED else NetWatch.Where.NONE
    }

    /**
     * Kennung des Netzes darunter (ohne VPN): direkt angebundene Bereiche + DNS des WLANs/LANs, sonst „mobil“. So wird das
     * Heim-WLAN wiedererkannt, ohne den WLAN-Namen zu brauchen (der verlangt die Standort-Berechtigung).
     */
    @Suppress("DEPRECATION")
    override fun key(): String? {
        val cm = cm ?: return null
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
}
