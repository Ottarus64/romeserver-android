package at.romeserver.desktop.player

import org.junit.Assume
import org.junit.Test
import java.io.File

/** Bildausgabe von mpv ohne Fenster prüfen (nur, wo libmpv und eine Testdatei da sind – in CI übersprungen) */
class MpvSpikeTest {
    @Test fun rendersFrame() {
        val file = System.getenv("RS_MPV_TEST")
        Assume.assumeTrue(file != null && File(file).exists() && LibMpv.lib != null)
        at.romeserver.nativ.platform.Timber.sink = { l, m, t -> println("$l $m ${t ?: ""}"); t?.printStackTrace(System.out) }
        val mpv = Mpv(mapOf("vo" to "libmpv", "ao" to "null", "hwdec" to (System.getenv("RS_HWDEC") ?: "no"), "keep-open" to "yes")) { e -> println("ev $e") }
        mpv.observe("time-pos", LibMpv.FMT_DOUBLE)
        val r = MpvRenderer(mpv)
        r.resize(1574, 886)
        r.start()
        mpv.command("loadfile", file!!)
        var img: org.jetbrains.skia.Image? = null
        val t0 = System.currentTimeMillis()
        var frames = 0
        while (System.currentTimeMillis() - t0 < 6_000) {
            r.take()?.let {
                frames++
                if (frames % 20 == 1) {
                    val bmp = org.jetbrains.skia.Bitmap.makeFromImage(it)
                    println("Bild $frames: " + listOf(bmp.getColor(100, 100), bmp.getColor(480, 270)).joinToString { c -> Integer.toHexString(c) })
                    File("build/mpv-spike-$frames.png").writeBytes(it.encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes)
                }
                img?.close(); img = it
            }
            Thread.sleep(10)
        }
        println("Bilder: $frames, Fehler: ${r.failed}")
        val out = File("build/mpv-spike.png")
        img?.let { out.writeBytes(it.encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes) }
        r.stop()
        mpv.destroy()
        assert(frames > 10) { "zu wenige Bilder: $frames" }
    }
}
