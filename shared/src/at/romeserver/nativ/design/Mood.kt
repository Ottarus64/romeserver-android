package at.romeserver.nativ.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Farben einer Titel-Stimmung: Akzent, gefüllter Akzent (Abspielen), helle Schrift, Knopf-Fläche */
@Immutable
data class MoodColors(val accent: Color, val fill: Color, val text: Color, val button: Color) {
    /** Schrift auf [fill]: weiß – nur auf hellem Gold dunkel (wie beim Akzent Bernstein) */
    val on: Color get() = if (1.05f / (fill.luminance() + 0.05f) >= 4.4f) Color.White else Color(0xFF1D1505)

    fun pack(): String = listOf(accent, fill, text, button).joinToString(",") { it.value.toString() }

    companion object {
        fun unpack(s: String?): MoodColors? = runCatching {
            val v = s!!.split(',').map { Color(it.toULong()) }
            MoodColors(v[0], v[1], v[2], v[3])
        }.getOrNull()
    }
}

/**
 * Farbstimmung – Erkennung aus dem Web-Theme (15-14-farbstimmung, v2), die Töne passend zu den Akzentfarben der App:
 *  1. jedes Pixel in OKLab; fast schwarze/weiße und graue weg
 *  2. Gewicht je Pixel: Farbigkeit × Eignung der Helligkeit (× Quelle: Poster zählt etwas mehr als das Hintergrundbild)
 *  3. 5 Gruppen (k-means, Helligkeit schwächer gewichtet als Farbe)
 *  4. Gruppe bewerten: Fläche × Farbigkeit^0,8 × Helligkeits-Eignung; Haut/Holz/Sepia × 0,4
 *  5. Sieger → einer von zwölf abgestimmten Akzenttönen; unschöne Töne (Oliv, Braun, trübes Rot) gedämpft oder ersetzt
 */
object Mood {
    /** Pixel: r, g, b (0–255) und Gewicht */
    class Px(val r: Int, val g: Int, val b: Int, val w: Double)

    private class Pt(val l: Double, val a: Double, val b: Double, val c: Double, val w: Double)
    private class Grp(var l: Double, var a: Double, var b: Double) { var w = 0.0; var cw = 0.0; var h = 0.0; var c = 0.0; var s = -1.0 }

    private fun lin(v0: Int): Double { val v = v0 / 255.0; return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) }

    private fun oklab(r0: Int, g0: Int, b0: Int): DoubleArray {
        val r = lin(r0); val g = lin(g0); val b = lin(b0)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return doubleArrayOf(
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s,
        )
    }

    private fun dist(q: Pt, c: DoubleArray): Double { val dl = (q.l - c[0]) * 0.55; val da = q.a - c[1]; val db = q.b - c[2]; return dl * dl + da * da + db * db }

    private class Pick(val h: Double, val c: Double, val l: Double, val alts: List<Grp>)

    private fun pick(px: List<Px>): Pick? {
        if (px.isEmpty()) return null
        val pts = ArrayList<Pt>()
        var tot = 0.0
        var n = 0.0
        for (p in px) {
            val o = oklab(p.r, p.g, p.b)
            val l = o[0]; val c = hypot(o[1], o[2])
            n += p.w
            if (l < 0.14 || l > 0.97 || c < 0.028) continue
            val w = p.w * min(1.0, (c - 0.028) / 0.09) * (1 - min(0.7, abs(l - 0.62) * 1.1))
            if (w <= 0) continue
            pts += Pt(l, o[1], o[2], c, w)
            tot += w
        }
        val share = if (n > 0) tot / n else 0.0
        if (pts.isEmpty() || share < 0.018) return null
        val k = min(5, pts.size)
        val cen = ArrayList<DoubleArray>()
        val top = pts.maxBy { it.w * it.c }
        cen += doubleArrayOf(top.l, top.a, top.b)
        while (cen.size < k) {
            var far: Pt? = null
            var fd = 0.0
            for (q in pts) {
                var d = Double.MAX_VALUE
                for (c in cen) d = min(d, dist(q, c))
                d *= q.w
                if (d > fd) { fd = d; far = q }
            }
            val f = far ?: break
            cen += doubleArrayOf(f.l, f.a, f.b)
        }
        val asg = IntArray(pts.size) { -1 }
        for (it in 0 until 10) {
            var moved = false
            pts.forEachIndexed { i, q ->
                var bi = 0; var bd = Double.MAX_VALUE
                cen.forEachIndexed { j, c -> val d = dist(q, c); if (d < bd) { bd = d; bi = j } }
                if (asg[i] != bi) { asg[i] = bi; moved = true }
            }
            if (!moved && it > 0) break
            val acc = Array(cen.size) { DoubleArray(4) }
            pts.forEachIndexed { i, q -> val s = acc[asg[i]]; s[0] += q.l * q.w; s[1] += q.a * q.w; s[2] += q.b * q.w; s[3] += q.w }
            for (j in cen.indices) { val s = acc[j]; if (s[3] > 0) cen[j] = doubleArrayOf(s[0] / s[3], s[1] / s[3], s[2] / s[3]) }
        }
        val grp = cen.map { Grp(it[0], it[1], it[2]) }
        pts.forEachIndexed { i, q -> val g = grp[asg[i]]; g.w += q.w; g.cw += q.c * q.w }
        var best: Grp? = null
        for (g in grp) {
            if (g.w <= 0) continue
            val c = g.cw / g.w
            val h = (atan2(g.b, g.a) * 180 / PI + 360) % 360
            val skin = if (h > 30 && h < 85 && c < 0.12) 0.4 else 1.0
            g.h = h; g.c = c
            g.s = (g.w / tot) * (c / 0.1).pow(0.8) * (1 - min(0.8, abs(g.l - 0.6) * 1.2)) * skin
            if (best == null || g.s > best.s) best = g
        }
        val b = best ?: return null
        if (b.s < 0.05) return null
        return Pick(b.h, b.c, b.l, grp.filter { it.w > 0 && it.s >= 0 }.sortedByDescending { it.s })
    }

    //        Ton   Hell  Chroma Knopf-Hell Knopf-Ton
    private val CUR = listOf(
        doubleArrayOf(12.0, 0.66, 0.175, 0.56), doubleArrayOf(32.0, 0.70, 0.16, 0.58), doubleArrayOf(55.0, 0.75, 0.14, 0.62), doubleArrayOf(82.0, 0.82, 0.135, 0.77, 78.0),
        doubleArrayOf(152.0, 0.76, 0.15, 0.60), doubleArrayOf(188.0, 0.77, 0.115, 0.60), doubleArrayOf(225.0, 0.76, 0.12, 0.60), doubleArrayOf(255.0, 0.70, 0.15, 0.58),
        doubleArrayOf(280.0, 0.68, 0.15, 0.56), doubleArrayOf(305.0, 0.68, 0.17, 0.56), doubleArrayOf(335.0, 0.70, 0.175, 0.58), doubleArrayOf(358.0, 0.74, 0.14, 0.60),
    )

    // unschön: Oliv/Khaki; Haut, Sand, Holz, Braun; trübes Rot/Weinrot
    private fun ugly(g: Grp) = (g.h >= 88 && g.h < 130) || (g.h >= 25 && g.h < 88 && (g.c < 0.13 || g.l < 0.45)) ||
        ((g.h < 25 || g.h >= 345) && (g.c < 0.11 || g.l < 0.42))

    private fun hueDist(a: Double, b: Double): Double { val d = abs(a - b) % 360; return if (d > 180) 360 - d else d }

    /** Stimmung aus Pixeln – null = farblos (dann gilt die normale Akzentfarbe) */
    fun of(px: List<Px>): MoodColors? {
        val p = pick(px) ?: return null
        val best = p.alts.firstOrNull() ?: return null
        var h: Double; var c: Double; var muted = false
        if (!ugly(best)) { h = best.h; c = best.c } else {
            val alt = p.alts.firstOrNull { it !== best && !ugly(it) && it.c >= 0.06 && it.s >= best.s * 0.55 }
            if (alt != null) { h = alt.h; c = alt.c } else if (best.h >= 88 && best.h < 130) {
                h = if (best.h < 105) 82.0 else 152.0; c = best.c; muted = true                // Oliv → Gold bzw. Smaragd, gedämpft
            } else { h = best.h; c = best.c; muted = true }
        }
        val e = CUR.minBy { hueDist(it[0], h) }
        var k = max(0.45, min(1.0, (if (c > 0) c else 0.1) / 0.13))
        if (muted) k = min(k, 0.6)
        val hh = e[0]; val l = e[1]; val cc = e[2] * (0.42 + 0.5 * k); val fh = if (e.size > 4) e[4] else hh
        // Knopf so hell wie möglich, aber weiße Schrift bleibt gut lesbar (4,5 : 1); Gold bleibt hell und bekommt dunkle Schrift
        var fl = e[3]
        if (fl < 0.7) while (fl > 0.45 && 1.05f / (Palette.oklch(fl, cc, fh).luminance() + 0.05f) < 4.55f) fl -= 0.005
        return MoodColors(
            accent = Palette.oklch(l, cc, hh),
            fill = Palette.oklch(fl, cc, fh),
            text = Palette.oklch(0.87, min(0.045, cc * 0.35), hh),
            button = Palette.oklch(0.30, min(0.05, cc * 0.4), hh),
        )
    }
}
