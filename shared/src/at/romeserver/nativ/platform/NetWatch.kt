package at.romeserver.nativ.platform

import java.net.InetAddress

/**
 * Netz des Geräts – Android über ConnectivityManager, Linux über die Netzwerk-Schnittstellen. Die Verbindungslogik
 * (Heimnetz ↔ Tailscale) ist gemeinsam und fragt nur hier.
 */
interface NetWatch {
    /** LINK = direkt im WLAN/LAN; ROUTED = über ein VPN erreichbar; NONE = keine Route; UNKNOWN = weiß nicht */
    enum class Where { LINK, ROUTED, NONE, UNKNOWN }

    /** beobachten: [onNet] = Netz da/weg, [onChange] = etwas Wesentliches hat sich geändert (anderes Netz, VPN an/aus) */
    fun start(onNet: (Boolean) -> Unit, onChange: () -> Unit)
    fun hasNet(): Boolean
    fun where(addr: InetAddress): Where
    /** Kennung des Netzes darunter (ohne VPN) – erkennt das Heim-WLAN wieder; null = keins */
    fun key(): String?
}

/** IP-Adresse aus einer Zahl („192.168.1.5“, „fd7a::1“) – ohne Namensauflösung; null = kein Zahlenformat */
fun numericAddress(host: String): InetAddress? {
    val h = host.trim('[', ']')
    val v4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(h)
    val v6 = h.contains(':') && Regex("^[0-9a-fA-F:.%]+$").matches(h)
    return if (v4 || v6) runCatching { InetAddress.getByName(h) }.getOrNull() else null
}
