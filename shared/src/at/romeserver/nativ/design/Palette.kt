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
    data class Accent(val name: String, val accent: Color, val text: Color, val fill: Color)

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
        Accent("Terrakotta", hex("#D97757"), hex("#EBA085"), hex("#BD5D3A")),
        computed("Himbeere", Ok(4.0, 0.69, 0.185, 0.58)),
        Accent("Pflaume", hex("#A687B0"), hex("#C2AACA"), hex("#8D6D98")),
        computed("Amethyst", Ok(298.0, 0.69, 0.16, 0.55)),
        computed("Indigo", Ok(266.0, 0.67, 0.19, 0.55, fc = 0.22)),
        Accent("Stahlblau", hex("#7194BF"), hex("#99B5D6"), hex("#567BA7")),
        Accent("Salbei", hex("#5D9F7E"), hex("#86BEA2"), hex("#53826B")),
        computed("Smaragd", Ok(145.0, 0.73, 0.16, 0.58)),
        computed("Bernstein", Ok(78.0, 0.765, 0.15, 0.63, fh = 72.0)),
    )

    val grounds: List<Ground> = listOf(
        Ground("grau", "Graphit", hex("#18191C"), hex("#222327"), hex("#2A2B31"), hex("#2B2C32"), hex("#2A2B30"), hex("#1E1F23")),
        Ground("dunkel", "Dunkel", hex("#141518"), hex("#1C1D21"), hex("#25262B"), hex("#2A2B30"), hex("#25262B"), hex("#1A1B1F")),
        Ground("schwarz", "Schwarz", hex("#000000"), hex("#111113"), hex("#1A1A1D"), hex("#1F1F23"), hex("#18181B"), hex("#0E0E10")),
    )

    fun accent(name: String?): Accent = accents.firstOrNull { it.name == name } ?: accents.first()
    fun ground(key: String?): Ground = grounds.firstOrNull { it.key == key } ?: grounds.first()

    private fun computed(name: String, o: Ok): Accent {
        val fh = o.fh ?: o.h
        val fc = o.fc ?: o.c
        return Accent(name, oklch(o.l, o.c, o.h), oklch(max(0.82, o.l + 0.08), min(o.c, 0.12), o.h), oklch(o.fl, fc, fh))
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
