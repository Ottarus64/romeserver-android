package at.romeserver.nativ.design

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Farben wie im Web-Theme (08-7-farbvarianten, 00-kopf): Akzentfarben und Hintergründe. Die Akzente kommen entweder fest aus dem
 * Design-CSS oder werden – wie dort – aus wenigen Zahlen im OKLCH-Farbraum gerechnet (gleich empfundene Helligkeit bei jedem Ton).
 */
object Palette {
    /** Akzent: Farbe, helle Schrift-Variante, gefüllte Variante (Abspielknopf) */
    data class Accent(val name: String, val accent: Color, val text: Color, val fill: Color, val on: Color = Color.White)

    data class Ground(
        val key: String,
        val label: String,
        val bg: Color,
        val surface: Color,
        val surface2: Color,
        val button: Color,
        val border: Color,
        val bar: Color,
    )

    private fun hex(s: String) = Color(("FF" + s.removePrefix("#")).toLong(16))

    private data class Ok(val h: Double, val l: Double, val c: Double, val fl: Double, val fc: Double? = null, val fh: Double? = null)

    // Reihenfolge wie im Web: einmal um den Farbkreis
    val accents: List<Accent> = listOf(
        Accent("Terrakotta", hex("#DD7A58"), hex("#EFA88E"), hex("#B85632")),
        computed("Himbeere", Ok(4.0, 0.69, 0.185, 0.58)),
        computed("Pflaume", Ok(322.0, 0.68, 0.095, 0.53)),
        computed("Amethyst", Ok(298.0, 0.69, 0.16, 0.55)),
        computed("Indigo", Ok(270.0, 0.68, 0.16, 0.54, fc = 0.18)),
        Accent("Stahlblau", hex("#6F9FD8"), hex("#A3C4EC"), hex("#4274B0")),
        Accent("Salbei", hex("#64AB88"), hex("#93CCB0"), hex("#467A62")),
        computed("Smaragd", Ok(152.0, 0.74, 0.15, 0.53)),
        computed("Bernstein", Ok(78.0, 0.79, 0.14, 0.77), on = Color(0xFF1D1505)),
    )

    val grounds: List<Ground> = listOf(
        Ground("grau", "Graphit", hex("#15171B"), hex("#21242A"), hex("#2B2E36"), hex("#2D3039"), hex("#32353F"), hex("#1B1D22")),
        Ground("dunkel", "Dunkel", hex("#0F1013"), hex("#1A1C21"), hex("#25272E"), hex("#282B32"), hex("#2B2E36"), hex("#15171A")),
        Ground("schwarz", "Schwarz", hex("#000000"), hex("#111113"), hex("#1A1A1D"), hex("#1F1F23"), hex("#18181B"), hex("#0E0E10")),
    )

    /** Fläche hinter einem Zeichen (Einstellungen, Verwaltung): jeder Ton gleich hell und gleich kräftig, damit keiner heraussticht */
    fun tile(h: Int): Color = oklch(0.55, 0.095, h.toDouble())

    fun accent(name: String?): Accent = accents.firstOrNull { it.name == name } ?: accents.first()
    fun ground(key: String?): Ground = grounds.firstOrNull { it.key == key } ?: grounds.first()

    private fun computed(name: String, o: Ok, on: Color = Color.White): Accent {
        val fh = o.fh ?: o.h
        val fc = o.fc ?: o.c
        return Accent(name, oklch(o.l, o.c, o.h), oklch(max(0.82, o.l + 0.08), min(o.c, 0.12), o.h), oklch(o.fl, fc, fh), on)
    }

    /** OKLCH → Farbe (Chroma wird so weit verringert, bis die Farbe darstellbar ist) */
    fun oklch(l0: Double, c0: Double, h: Double): Color {
        val (r, g, b) = oklchRgb(l0, c0, h)
        return Color(r, g, b)
    }

    fun oklchRgb(l0: Double, c0: Double, h: Double): Triple<Int, Int, Int> {
        var c = c0
        repeat(30) {
            val a = c * cos(h * PI / 180)
            val bb = c * sin(h * PI / 180)
            val l = (l0 + 0.3963377774 * a + 0.2158037573 * bb).pow(3)
            val m = (l0 - 0.1055613458 * a - 0.0638541728 * bb).pow(3)
            val s = (l0 - 0.0894841775 * a - 1.2914855480 * bb).pow(3)
            val r = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
            val g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
            val b = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
            if ((r >= -0.001 && r <= 1.001 && g >= -0.001 && g <= 1.001 && b >= -0.001 && b <= 1.001) || c < 0.004) {
                return Triple(gam(r), gam(g), gam(b))
            }
            c *= 0.9
        }
        return Triple(0, 0, 0)
    }

    private fun gam(v0: Double): Int {
        val v = max(0.0, v0)
        val s = if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - 0.055
        return (max(0.0, min(1.0, s)) * 255).roundToInt()
    }
}
