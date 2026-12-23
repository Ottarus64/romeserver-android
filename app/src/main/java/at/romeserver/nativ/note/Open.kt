package at.romeserver.nativ.note

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import at.romeserver.nativ.MainActivity

/** Antippen von Benachrichtigung und Widget: öffnet in der App genau eine Seite (Ziele: data/News.kt, Links) */
object Open {
    const val SCHEME = "romeserver"

    fun intent(ctx: Context, path: String, userId: String?): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(Intent.ACTION_VIEW, Uri.Builder().scheme(SCHEME).authority("app").path(path).apply { userId?.let { appendQueryParameter("u", it) } }.build(), ctx, MainActivity::class.java)
            // läuft die App schon, bekommt die offene Activity das Ziel (onNewIntent) statt einer zweiten
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** nur die App öffnen */
    fun app(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 1, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
    )
}
