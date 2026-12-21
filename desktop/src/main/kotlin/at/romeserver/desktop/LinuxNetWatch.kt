package at.romeserver.desktop

import at.romeserver.nativ.platform.NetWatch
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Netz am Linux-Rechner: Schnittstellen und Routen aus /proc (im Flatpak teilt die App das Netz des Rechners).
 * Tailscale, WireGuard & Co. zählen als VPN; Docker-/VM-Brücken werden übergangen.
 */
class LinuxNetWatch : NetWatch {
    private data class Iface(val name: String, val vpn: Boolean, val nets: List<Pair<ByteArray, Int>>)

    private fun isVpn(n: String) = n.startsWith("tailscale") || n.startsWith("tun") || n.startsWith("wg") ||
        n.startsWith("tap") || n.startsWith("ppp") || n.startsWith("zt") || n.startsWith("nordlynx") || n.startsWith("proton")
    private fun isVirtual(n: String) = n == "lo" || n.startsWith("docker") || n.startsWith("veth") || n.startsWith("br-") ||
        n.startsWith("virbr") || n.startsWith("vmnet") || n.startsWith("vboxnet") || n.startsWith("podman") || n.startsWith("lxc")

    private fun ifaces(): List<Iface> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !isVirtual(it.name) }.map { ni ->
            Iface(ni.name, isVpn(ni.name), ni.interfaceAddresses.filter { it.address != null }.map { it.address.address to it.networkPrefixLength.toInt() })
        }
    }.getOrElse { emptyList() }

    private fun inNet(a: ByteArray, net: ByteArray, prefix: Int): Boolean {
        if (a.size != net.size) return false
        var bits = prefix
        for (i in a.indices) {
            if (bits <= 0) return true
            val m = if (bits >= 8) 0xFF else (0xFF shl (8 - bits)) and 0xFF
            if ((a[i].toInt() and m) != (net[i].toInt() and m)) return false
            bits -= 8
        }
        return true
    }

    /** Hauptroutentabelle (nur IPv4): Ziel, Maske, Gateway, Schnittstelle */
    private data class Route(val iface: String, val dest: Int, val mask: Int, val gw: Int)
    private fun routes(): List<Route> = runCatching {
        File("/proc/net/route").readLines().drop(1).mapNotNull { l ->
            val p = l.trim().split(Regex("\\s+"))
            if (p.size < 8) null else Route(p[0], p[1].toLong(16).toInt(), p[7].toLong(16).toInt(), p[2].toLong(16).toInt())
        }
    }.getOrElse { emptyList() }

    /** /proc/net/route schreibt die Adressen verkehrt herum (Little Endian) */
    private fun le(a: ByteArray): Int = (a[0].toInt() and 0xFF) or ((a[1].toInt() and 0xFF) shl 8) or ((a[2].toInt() and 0xFF) shl 16) or ((a[3].toInt() and 0xFF) shl 24)

    override fun hasNet(): Boolean {
        val r = routes()
        if (r.any { it.dest == 0 && it.mask == 0 }) return true
        // nur IPv6 (selten): Standardroute in ipv6_route
        return runCatching { File("/proc/net/ipv6_route").readLines().any { it.startsWith("00000000000000000000000000000000 00 ") && !it.trim().endsWith(" lo") } }.getOrDefault(false) ||
            ifaces().any { !it.vpn && it.nets.isNotEmpty() }
    }

    override fun where(addr: InetAddress): NetWatch.Where {
        val a = addr.address
        val list = ifaces()
        if (list.isEmpty()) return NetWatch.Where.UNKNOWN
        // direkt im selben Netz einer echten Schnittstelle (WLAN/LAN)
        if (list.any { !it.vpn && it.nets.any { (n, p) -> p > 0 && inNet(a, n, p) } }) return NetWatch.Where.LINK
        if (addr is Inet4Address) {
            val ai = le(a)
            for (r in routes()) {
                if (r.mask == 0 || (ai and r.mask) != r.dest) continue
                val vpn = isVpn(r.iface)
                if (!vpn && r.gw == 0 && !isVirtual(r.iface)) return NetWatch.Where.LINK
                if (vpn) return NetWatch.Where.ROUTED
            }
        }
        // Tailscale legt seine Routen in eine eigene Tabelle (52) – sein Adressbereich reicht als Hinweis
        val ts = list.any { it.name.startsWith("tailscale") }
        val tsRange = (addr is Inet4Address && (a[0].toInt() and 0xFF) == 100 && (a[1].toInt() and 0xC0) == 64) ||
            (a.size == 16 && (a[0].toInt() and 0xFF) == 0xfd && (a[1].toInt() and 0xFF) == 0x7a && (a[2].toInt() and 0xFF) == 0x11 && (a[3].toInt() and 0xFF) == 0x5c)
        if (ts && tsRange) return NetWatch.Where.ROUTED
        if (list.any { it.vpn && it.nets.any { (n, p) -> p > 0 && inNet(a, n, p) } }) return NetWatch.Where.ROUTED
        return NetWatch.Where.NONE
    }

    /**
     * Kennung des Netzes darunter (ohne VPN): eigene Netzbereiche + Hardware-Adresse des Routers (Standard-Gateway aus
     * der ARP-Tabelle) – so wird das Heimnetz wiedererkannt, auch wenn zwei Netze denselben Adressbereich haben.
     */
    override fun key(): String? {
        val nets = ifaces().filter { !it.vpn }.flatMap { i ->
            i.nets.filter { it.first.size == 4 || (it.first[0].toInt() and 0xE0) == 0x20 }.map { (n, p) -> net(n, p) + "/" + p }
        }.sorted()
        if (nets.isEmpty()) return null
        val gw = routes().firstOrNull { it.dest == 0 && it.mask == 0 && !isVpn(it.iface) }?.gw
        val mac = gw?.let { g ->
            val ip = listOf(g and 0xFF, (g shr 8) and 0xFF, (g shr 16) and 0xFF, (g ushr 24) and 0xFF).joinToString(".")
            runCatching { File("/proc/net/arp").readLines().drop(1).firstOrNull { it.startsWith("$ip ") }?.trim()?.split(Regex("\\s+"))?.getOrNull(3) }.getOrNull()
        }
        return Integer.toHexString((nets.joinToString(",") + "|" + (mac ?: "")).hashCode())
    }

    private fun net(a: ByteArray, p: Int): String {
        val b = a.copyOf()
        var bits = p
        for (i in b.indices) {
            val m = if (bits >= 8) 0xFF else if (bits <= 0) 0 else (0xFF shl (8 - bits)) and 0xFF
            b[i] = (b[i].toInt() and m).toByte(); bits -= 8
        }
        return InetAddress.getByAddress(b).hostAddress
    }

    /** Linux meldet Netzwechsel nicht an Java – alle 3 s nachsehen (kostet nichts: nur /proc lesen) */
    override fun start(onNet: (Boolean) -> Unit, onChange: () -> Unit) {
        Thread({
            var last = sig()
            var net = hasNet()
            while (true) {
                Thread.sleep(3000)
                val s = sig()
                if (s != last) {
                    last = s
                    val n = hasNet()
                    if (n != net) { net = n; runCatching { onNet(n) } }
                    runCatching { onChange() }
                }
            }
        }, "netz").apply { isDaemon = true }.start()
    }

    private fun sig(): String = ifaces().joinToString(";") { i -> i.name + ":" + i.nets.joinToString(",") { InetAddress.getByAddress(it.first).hostAddress + "/" + it.second } } +
        "|" + routes().filter { it.dest == 0 && it.mask == 0 }.joinToString(",") { it.iface + it.gw }
}
