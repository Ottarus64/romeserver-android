package at.romeserver.nativ

import at.romeserver.nativ.data.JellyfinRepo
import at.romeserver.nativ.data.LoginException
import at.romeserver.nativ.platform.Platform
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.jellyfin.sdk.JellyfinOptions
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.DeviceInfo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.net.InetSocketAddress

/**
 * Anmelden über das echte Jellyfin-SDK mit genau den Bibliotheken der Linux-App (ein fehlendes slf4j fiel vorher erst am
 * Rechner auf: „org/slf4j/LoggerFactory“).
 */
class AnmeldenTest {
    private val uid = "0123456789abcdef0123456789abcdef"
    private var quick = "true"
    private val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { x ->
            val body = x.requestBody.readBytes().decodeToString()
            val (code, out) = when {
                x.requestURI.path.endsWith("/QuickConnect/Enabled") -> 200 to quick
                x.requestURI.path.endsWith("/QuickConnect/Initiate") ->
                    200 to """{"Authenticated":false,"Secret":"s","Code":"482913","DeviceId":"d","DeviceName":"n","AppName":"a","AppVersion":"1","DateAdded":"2026-12-22T12:00:00.0000000Z"}"""
                x.requestURI.path.endsWith("/Users/AuthenticateByName") && "richtig" in body ->
                    200 to """{"User":{"Name":"romeo","Id":"$uid","HasPassword":true,"HasConfiguredPassword":true,"HasConfiguredEasyPassword":false},"AccessToken":"t0","ServerId":"x"}"""
                x.requestURI.path.endsWith("/Users/AuthenticateByName") -> 401 to ""
                else -> 404 to ""
            }
            val b = out.toByteArray()
            x.responseHeaders.add("Content-Type", "application/json")
            x.sendResponseHeaders(code, if (b.isEmpty()) -1 else b.size.toLong())
            if (b.isNotEmpty()) x.responseBody.write(b)
            x.close()
        }
        start()
    }
    private val url = "http://127.0.0.1:${srv.address.port}"

    @Suppress("UNCHECKED_CAST")
    private val repo = JellyfinRepo(Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Platform::class.java)) { _, m, a ->
        when (m.name) {
            "getAppVersion" -> "1"
            "jellyfin" -> createJellyfin { deviceInfo = DeviceInfo("d", "n"); (a[0] as JellyfinOptions.Builder.() -> Unit)() }
            else -> error(m.name)
        }
    } as Platform)

    @After fun stop() = srv.stop(0)

    @Test fun anmelden() = runBlocking {
        val s = repo.login(url, "romeo", "richtig")
        assertEquals("t0", s.token); assertEquals("romeo", s.userName)
    }

    @Test fun falschesPasswort() = runBlocking {
        val e = runCatching { repo.login(url, "romeo", "nein") }.exceptionOrNull()
        assertTrue("$e", e is LoginException && "stimmt nicht" in e.message.orEmpty())
    }

    @Test fun quickConnect() = runBlocking {
        assertEquals("s" to "482913", repo.quickStart(url))
        quick = "false"
        assertTrue("ausgeschaltet" in runCatching { repo.quickStart(url) }.exceptionOrNull()?.message.orEmpty())
        // Server weg ist nicht „ausgeschaltet“
        srv.stop(0)
        assertTrue("ausgeschaltet" !in runCatching { repo.quickStart(url) }.exceptionOrNull()?.message.orEmpty())
    }
}
