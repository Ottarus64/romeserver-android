package at.romeserver.nativ.note

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.R
import at.romeserver.nativ.data.News
import at.romeserver.nativ.data.NewsKind
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap

/** Zeigt, was [at.romeserver.nativ.data.NewsRepo] als neu gemeldet hat: ein Kanal je Art, damit man auch in Android selbst wählen kann */
object Notes {
    private const val TAG = "rs-news"
    const val ACCENT = 0xFFD97757.toInt()

    private fun channel(k: NewsKind) = when (k) { NewsKind.DA -> "da"; NewsKind.FOLGE -> "folge"; NewsKind.ANTRAG -> "antrag" }

    private fun channels(nm: NotificationManager) = nm.createNotificationChannels(listOf(
        NotificationChannel("da", "Deine Anfragen", NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel("folge", "Neue Folgen", NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel("antrag", "Anfragen von anderen", NotificationManager.IMPORTANCE_DEFAULT),
    ))

    fun allowed(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            ctx.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() != false

    suspend fun check(ctx: Context, graph: AppGraph) {
        val (news, waiting) = graph.news.check() ?: return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        // anderswo schon entschieden → die Meldung hat sich erledigt
        if (waiting != null) nm.activeNotifications.filter { it.tag?.startsWith("$TAG:antrag-") == true && it.tag.substringAfterLast('-').toIntOrNull() !in waiting }.forEach { nm.cancel(it.tag, it.id) }
        if (news.isEmpty() || !allowed(ctx)) return
        channels(nm)
        val user = graph.sessions.session.value?.userId
        news.groupBy { it.kind }.forEach { (kind, all) ->
            // bei vielen auf einmal (ganze Staffeln, Urlaub vorbei) nur einmal klingeln
            all.take(6).forEachIndexed { i, n -> nm.notify("$TAG:${n.key}", 1, build(ctx, n, user, load(ctx, n.image, 256), load(ctx, n.wide, 960), silent = i > 0)) }
            val shown = nm.activeNotifications.count { it.tag?.startsWith(TAG) == true && it.notification.channelId == channel(kind) && it.id == 1 }
            if (shown > 1) nm.notify("$TAG:$kind", 2, summary(ctx, kind, all, shown))
        }
    }

    internal fun build(ctx: Context, n: News, user: String?, small: Bitmap?, wide: Bitmap?, silent: Boolean = false): android.app.Notification {
        val b = NotificationCompat.Builder(ctx, channel(n.kind))
            .setSmallIcon(R.drawable.ic_note).setColor(ACCENT)
            .setContentTitle(n.title).setContentText(n.text)
            .setContentIntent(Open.intent(ctx, n.open, user)).setAutoCancel(true)
            .setGroup(channel(n.kind)).setSilent(silent)
            .setCategory(if (n.kind == NewsKind.ANTRAG) NotificationCompat.CATEGORY_SOCIAL else NotificationCompat.CATEGORY_RECOMMENDATION)
        if (n.kind == NewsKind.FOLGE) b.setSubText("Neue Folge")
        (small ?: wide)?.let { b.setLargeIcon(square(it)) }
        if (wide != null) b.setStyle(NotificationCompat.BigPictureStyle().bigPicture(wide).bigLargeIcon(null as Bitmap?).setSummaryText(n.text))
        n.play?.let { b.addAction(0, "Abspielen", Open.intent(ctx, it, user)) }
        n.requestId?.let { id ->
            b.addAction(NotificationCompat.Action.Builder(0, "Genehmigen", PendingIntent.getBroadcast(
                ctx, id, Intent(ctx, NoteReceiver::class.java).setAction("genehmigen").putExtra("id", id).putExtra("titel", n.title).putExtra("u", user),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )).setAuthenticationRequired(true).build())
        }
        return b.build()
    }

    private fun summary(ctx: Context, kind: NewsKind, l: List<News>, count: Int) = NotificationCompat.Builder(ctx, channel(kind))
        .setSmallIcon(R.drawable.ic_note).setColor(ACCENT).setGroup(channel(kind)).setGroupSummary(true).setSilent(true).setAutoCancel(true)
        .setContentTitle(when (kind) { NewsKind.DA -> "$count Anfragen sind da"; NewsKind.FOLGE -> "$count neue Folgen"; NewsKind.ANTRAG -> "$count Anfragen warten" })
        .setContentText(l.joinToString(", ") { if (kind == NewsKind.FOLGE) it.title else it.title.removeSuffix(" ist da") })
        .setContentIntent(if (kind == NewsKind.FOLGE) Open.app(ctx) else Open.intent(ctx, "anfragen", null))
        .build()

    /** nach „Genehmigen“: kurz bestätigen, dann verschwindet die Meldung von selbst */
    fun answered(ctx: Context, id: Int, title: String, ok: Boolean) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        channels(nm)
        nm.notify("$TAG:antrag-$id", 1, NotificationCompat.Builder(ctx, "antrag").setSmallIcon(R.drawable.ic_note).setColor(ACCENT).setSilent(true).setAutoCancel(true)
            .setContentTitle(title).setContentText(if (ok) "Genehmigt" else "Genehmigen hat nicht geklappt, der Server antwortet nicht")
            .setContentIntent(Open.intent(ctx, "anfragen", null)).apply { if (ok) setTimeoutAfter(4_000) }.build())
    }

    /** anderes Konto: Meldungen des bisherigen wegräumen */
    fun clear(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.activeNotifications.filter { it.tag?.startsWith(TAG) == true }.forEach { nm.cancel(it.tag, it.id) }
    }

    /** Bild für System-Oberflächen (Benachrichtigung, Widget): als normales Bitmap, höchstens [w] breit */
    suspend fun load(ctx: Context, url: String?, w: Int): Bitmap? {
        if (url == null) return null
        return runCatching {
            val req = ImageRequest.Builder(ctx).data(url).size(coil3.size.Size(w, coil3.size.Dimension.Undefined)).allowHardware(false).build()
            SingletonImageLoader.get(ctx).execute(req).image?.toBitmap()?.let { b -> if (b.width <= w) b else Bitmap.createScaledBitmap(b, w, b.height * w / b.width, true) }
        }.getOrNull()
    }

    /** Ausschnitt für das kleine Bild rechts: beim Poster der obere Teil (dort sind die Gesichter) */
    private fun square(b: Bitmap): Bitmap {
        val s = minOf(b.width, b.height)
        return Bitmap.createBitmap(b, (b.width - s) / 2, if (b.height > b.width) (b.height - s) / 5 else 0, s, s)
    }
}
