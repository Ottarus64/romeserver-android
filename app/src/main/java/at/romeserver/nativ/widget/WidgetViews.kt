package at.romeserver.nativ.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import at.romeserver.nativ.R
import at.romeserver.nativ.data.ContinueItem
import at.romeserver.nativ.note.Open
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** ein Titel mit geladenen Bildern und den Farben, in denen er erscheint */
class WidgetTitle(
    val item: ContinueItem, val art: Bitmap?, val still: Bitmap?, val logo: Bitmap?,
    val fill: androidx.compose.ui.graphics.Color, val on: androidx.compose.ui.graphics.Color, val text: androidx.compose.ui.graphics.Color, val ground: androidx.compose.ui.graphics.Color?,
)

/**
 * Aussehen des Widgets: Das Titelbild füllt die Karte, unten läuft es in den dunklen Ton des Titels aus; darauf Logo, „noch
 * 23 min“, Fortschritt und ein Abspielknopf in der Farbe des Titels – dieselbe Sprache wie das Startbild in der App.
 * Vier Formen, Android nimmt die größte, die in die gezogene Fläche passt (auch beim Drehen, ohne neu zu laden).
 */
object WidgetViews {
    fun all(ctx: Context, l: List<WidgetTitle>, user: String?): RemoteViews {
        val bar = bar(ctx, l, user); val small = small(ctx, l, user); val wide = wide(ctx, l, user)
        val m = linkedMapOf(SizeF(110f, 40f) to bar, SizeF(110f, 116f) to small, SizeF(220f, 104f) to wide)
        // zu niedrig wären die beiden kleinen Karten nur Streifen
        if (l.size >= 3) m[SizeF(230f, 284f)] = large(ctx, l, user)
        return RemoteViews(m)
    }

    fun empty(ctx: Context, text: String) = RemoteViews(ctx.packageName, R.layout.widget_empty).apply {
        setTextViewText(R.id.title, text)
        setOnClickPendingIntent(android.R.id.background, Open.app(ctx))
    }

    fun wide(ctx: Context, l: List<WidgetTitle>, user: String?) = hero(ctx, R.layout.widget_wide, l[0], user, 176, 60)
    fun small(ctx: Context, l: List<WidgetTitle>, user: String?) = hero(ctx, R.layout.widget_small, l[0], user, 92, 44)

    fun large(ctx: Context, l: List<WidgetTitle>, user: String?) = hero(ctx, R.layout.widget_large, l[0], user, 176, 60).apply {
        tile(ctx, l[1], user, R.id.tile1, R.id.tile1_art, R.id.tile1_play, R.id.tile1_bar, R.id.tile1_title, R.id.tile1_line)
        tile(ctx, l[2], user, R.id.tile2, R.id.tile2_art, R.id.tile2_play, R.id.tile2_bar, R.id.tile2_title, R.id.tile2_line)
    }

    fun bar(ctx: Context, l: List<WidgetTitle>, user: String?) = RemoteViews(ctx.packageName, R.layout.widget_bar).apply {
        val t = l[0]
        setImageViewBitmap(R.id.art, t.still ?: t.art)
        setTextViewText(R.id.title, t.item.title)
        setTextViewText(R.id.line, t.item.line)
        progress(R.id.bar, t)
        play(ctx, t, user)
        open(ctx, android.R.id.background, t, user)
    }

    private fun hero(ctx: Context, layout: Int, t: WidgetTitle, user: String?, logoW: Int, logoH: Int) = RemoteViews(ctx.packageName, layout).apply {
        setImageViewBitmap(R.id.art, t.art ?: t.still)
        val k = ground(t)
        setImageViewBitmap(R.id.shade, shade(k, vertical = true))
        if (layout != R.layout.widget_small) setImageViewBitmap(R.id.shade_side, shade(k, vertical = false))
        val logo = t.logo?.let { fit(ctx, it, logoW, logoH) }
        if (logo != null) {
            setImageViewBitmap(R.id.logo, logo)
            setContentDescription(R.id.logo, t.item.title)
            setViewVisibility(R.id.logo, View.VISIBLE); setViewVisibility(R.id.title, View.GONE)
        } else {
            setTextViewText(R.id.title, t.item.title)
            setViewVisibility(R.id.logo, View.GONE); setViewVisibility(R.id.title, View.VISIBLE)
        }
        setTextViewText(R.id.line, t.item.line)
        progress(R.id.bar, t)
        play(ctx, t, user)
        open(ctx, android.R.id.background, t, user)
    }

    private fun RemoteViews.tile(ctx: Context, t: WidgetTitle, user: String?, root: Int, art: Int, play: Int, bar: Int, title: Int, line: Int) {
        setImageViewBitmap(art, t.still ?: t.art)
        setTextViewText(title, t.item.title)
        setTextViewText(line, t.item.line)
        progress(bar, t)
        open(ctx, root, t, user)
        setOnClickPendingIntent(play, Open.intent(ctx, t.item.play, user))
        setContentDescription(play, "${t.item.title} abspielen")
    }

    private fun RemoteViews.open(ctx: Context, id: Int, t: WidgetTitle, user: String?) = setOnClickPendingIntent(id, Open.intent(ctx, t.item.open, user))

    private fun RemoteViews.play(ctx: Context, t: WidgetTitle, user: String?) {
        setColorStateList(R.id.play_bg, "setImageTintList", ColorStateList.valueOf(t.fill.toArgb()))
        setColorStateList(R.id.play_icon, "setImageTintList", ColorStateList.valueOf(t.on.toArgb()))
        setContentDescription(R.id.play, "${t.item.title} abspielen")
        setOnClickPendingIntent(R.id.play, Open.intent(ctx, t.item.play, user))
    }

    private fun RemoteViews.progress(id: Int, t: WidgetTitle) {
        val p = t.item.progress
        // die nächste Folge hat noch keinen Fortschritt: Balken ganz weglassen statt leer zeigen
        setViewVisibility(id, if (p == null) View.GONE else View.VISIBLE)
        if (p != null) {
            setProgressBar(id, 1000, (p * 1000).roundToInt().coerceIn(20, 1000), false)
            setColorStateList(id, "setProgressTintList", ColorStateList.valueOf(t.text.toArgb()))
        }
    }

    /** Grund, in den das Bild ausläuft: der Ton des Titels, sehr dunkel (nie reines Schwarz) */
    private fun ground(t: WidgetTitle): Int {
        val dark = androidx.compose.ui.graphics.Color(0xFF0E0F12)
        return (t.ground?.let { lerp(it, dark, 0.62f) } ?: dark).toArgb()
    }

    /** weicher Verlauf als schmales Bild (wird gestreckt): sanft anlaufend, ohne sichtbare Kante */
    internal fun shade(color: Int, vertical: Boolean): Bitmap {
        val n = 160
        val px = IntArray(n) { i ->
            val t = i / (n - 1f)
            val x = if (vertical) ((t - 0.22f) / 0.78f).coerceIn(0f, 1f) else ((0.72f - t) / 0.72f).coerceIn(0f, 1f)
            val a = x * x * (3 - 2 * x) * if (vertical) 0.96f else 0.5f
            Color.argb((a * 255).roundToInt(), Color.red(color), Color.green(color), Color.blue(color))
        }
        return if (vertical) Bitmap.createBitmap(px, 1, n, Bitmap.Config.ARGB_8888) else Bitmap.createBitmap(px, n, 1, Bitmap.Config.ARGB_8888)
    }

    /**
     * Logo auf gleiche optische Größe bringen: leerer Rand weg, dann nach Fläche statt nach Höhe skalieren (ein breiter Schriftzug
     * und ein hohes Wappen wirken so gleich groß). Fast schwarze Logos werden weiß, sonst verschwänden sie im dunklen Verlauf.
     */
    internal fun fit(ctx: Context, src: Bitmap, maxW: Int, maxH: Int): Bitmap? {
        val d = ctx.resources.displayMetrics.density
        val w = src.width; val h = src.height
        val px = IntArray(w * h).also { src.getPixels(it, 0, w, 0, 0, w, h) }
        val box = Rect(w, h, -1, -1)
        var lum = 0.0; var sum = 0.0
        for (y in 0 until h) for (x in 0 until w) {
            val c = px[y * w + x]; val a = c ushr 24
            if (a < 24) continue
            if (x < box.left) box.left = x; if (x > box.right) box.right = x; if (y < box.top) box.top = y; if (y > box.bottom) box.bottom = y
            lum += a * (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)); sum += a
        }
        if (box.right < box.left || sum == 0.0) return null
        box.right++; box.bottom++
        val bw = box.width().toFloat(); val bh = box.height().toFloat()
        val area = maxW * maxH * 0.62f
        val k = min(min(maxW / bw, maxH / bh), sqrt(area / (bw * bh)))
        val ow = (bw * k * d).roundToInt().coerceAtLeast(1); val oh = (bh * k * d).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        out.density = ctx.resources.displayMetrics.densityDpi
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (lum / sum < 60) p.colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
        // in Halbschritten verkleinern, sonst werden feine Schriften kantig
        var cur = Bitmap.createBitmap(src, box.left, box.top, box.width(), box.height())
        while (cur.width > ow * 2 && cur.height > oh * 2) cur = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
        Canvas(out).drawBitmap(cur, null, Rect(0, 0, ow, oh), p)
        return out
    }
}
