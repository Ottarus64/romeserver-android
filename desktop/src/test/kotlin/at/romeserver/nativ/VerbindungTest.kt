package at.romeserver.nativ

import at.romeserver.desktop.FilePrefs
import at.romeserver.nativ.data.Connection
import at.romeserver.nativ.platform.NetWatch
import at.romeserver.nativ.platform.Platform
import at.romeserver.nativ.platform.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** Verbindung gegen einen Server, der absichtlich zickt: Aussetzer dürfen nicht als „offline“ gelten, ein echter Ausfall schon */
class VerbindungTest {
    /** winziger HTTP-Server: antwortet wie /System/Info/Public; [drop] Anfragen lässt er unbeantwortet fallen */
    private class Fake : AutoCloseable {
        val s = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val drop = AtomicInteger(0)
        val slowMs = AtomicInteger(0)
        @Volatile var up = true
        val url = "http://127.0.0.1:${s.localPort}"
        init {
            Thread { while (!s.isClosed) runCatching { val c = s.accept(); Thread { serve(c) }.apply { isDaemon = true }.start() } }.apply { isDaemon = true }.start()
        }
        private fun serve(c: Socket) = runCatching {
            c.use {
                if (!up || drop.getAndUpdate { n -> if (n > 0) n - 1 else 0 } > 0) return@use
                val r = it.getInputStream().bufferedReader()
                while (!r.readLine().isNullOrEmpty()) Unit
                Thread.sleep(slowMs.get().toLong())
                val b = """{"Id":"abc","ServerName":"Test"}"""
                it.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${b.length}\r\nConnection: close\r\n\r\n$b".toByteArray())
            }
        }
        override fun close() = s.close()
    }

    private class Net : NetWatch {
        @Volatile var has = true
        @Volatile var k = "heim"
        lateinit var onNet: (Boolean) -> Unit
        lateinit var onChange: () -> Unit
        override fun start(onNet: (Boolean) -> Unit, onChange: () -> Unit) { this.onNet = onNet; this.onChange = onChange }
        override fun hasNet() = has
        override fun where(addr: InetAddress) = NetWatch.Where.LINK
        override fun key(): String? = k
    }

    private val dir: File = Files.createTempDirectory("conn").toFile()
    private val files = HashMap<String, Prefs>()
    private val platform = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Platform::class.java)) { _, m, a ->
        if (m.name == "prefs") synchronized(files) { files.getOrPut(a[0] as String) { FilePrefs(File(dir, "${a[0]}.json")) } } else error(m.name)
    } as Platform
    private val net = Net()
    private val scope = CoroutineScope(Dispatchers.Default)
    private val seen = CopyOnWriteArrayList<Connection.State>()

    private suspend fun online(home: Fake, away: Fake? = null): Connection {
        val c = Connection(platform, net)
        c.select(home.url)
        c.save(home.url, away?.url)
        until { c.state.value is Connection.State.Online }
        delay(200)
        scope.launch { c.state.collect { seen += it } }
        delay(100)
        return c
    }

    private suspend fun until(ms: Long = 12_000, ok: () -> Boolean) { val t = System.currentTimeMillis(); while (!ok()) { assertTrue("dauert zu lange", System.currentTimeMillis() - t < ms); delay(30) } }

    @After fun end() { scope.cancel(); dir.deleteRecursively() }

    @Test fun einzelneAussetzerBleibenStill() = runBlocking {
        Fake().use { f ->
            val c = online(f)
            f.drop.set(2)
            c.refreshAsync(force = true)
            delay(3_500)
            assertTrue(c.state.value is Connection.State.Online)
            assertFalse("Aussetzer wurde gemeldet: $seen", seen.any { it is Connection.State.Offline || it is Connection.State.Probing })
        }
    }

    @Test fun echterAusfallUndZurueck() = runBlocking {
        Fake().use { f ->
            val c = online(f)
            f.up = false
            c.refreshAsync(force = true)
            until { c.state.value is Connection.State.Offline }
            val from = seen.size
            delay(9_000)
            assertTrue("offline flackert: ${seen.drop(from)}", seen.drop(from).none { it is Connection.State.Probing })
            f.up = true
            until(20_000) { c.state.value is Connection.State.Online }
            assertEquals("genau einmal weg und einmal da", 1, seen.count { it is Connection.State.Offline })
        }
    }

    @Test fun profilUeberAndereAdresseIstDerselbeServer() = runBlocking {
        Fake().use { h -> Fake().use { a ->
            val c = online(h, a)
            c.select(a.url); delay(300); c.select(h.url); delay(300)
            assertEquals(h.url, c.local); assertEquals(a.url, c.tailscale)
            assertEquals("Profilwechsel darf nichts neu anstoßen", 1, seen.size)
        } }
    }

    @Test fun abgebrocheneBilderSindKeinFehler() = runBlocking {
        Fake().use { f ->
            val c = online(f)
            delay(3_200)
            f.slowMs.set(1_500)
            val http = c.http().build()
            val calls = List(5) { http.newCall(Request.Builder().url(f.url + "/bild").build()).also { k -> k.enqueue(object : okhttp3.Callback { override fun onFailure(call: okhttp3.Call, e: java.io.IOException) = Unit; override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) = response.close() }) } }
            delay(300); calls.forEach { it.cancel() }
            delay(1_200)
            assertEquals("keine neue Prüfung nötig", 1, seen.size)
        }
    }

    @Test fun kurzOhneNetzBeimWechsel() = runBlocking {
        Fake().use { f ->
            val c = online(f)
            net.has = false; net.onNet(false); delay(800)
            net.has = true; net.onNet(true); net.k = "mobil"; net.onChange()
            delay(3_000)
            assertTrue(c.net.value); assertTrue(c.state.value is Connection.State.Online)
            net.has = false; net.onNet(false)
            until(5_000) { !c.net.value }
        }
    }
}
