package at.romeserver.nativ.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import at.romeserver.nativ.RomeserverApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Hält Downloads am Laufen, wenn die App zu ist (Vordergrund-Dienst „Datenübertragung“) und zeigt den Fortschritt in der
 * Benachrichtigung. Die Arbeit selbst macht [OfflineStore.runQueue]; ist nichts mehr zu tun, beendet sich der Dienst.
 */
class OfflineService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var current: OfflineEntry? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        val n = note(null)
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, n)
        val store = (application as RomeserverApp).graph.offline
        val job = store.runQueue { e -> current = e }
        // Fortschritt in der Benachrichtigung, bis die Warteschlange leer ist
        scope.launch {
            while (isActive && job.isActive) {
                val e = current?.let { c -> store.all.value.firstOrNull { it.id == c.id && it.owner == c.owner } }
                runCatching { nm.notify(ID, note(e)) }
                delay(1_000)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun note(e: OfflineEntry?): Notification {
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val title = e?.let { if (it.series != null) "${it.series} · ${it.title}" else it.title } ?: "Downloads"
        val p = e?.takeIf { it.total > 0 }?.let { (it.progress * 100).toInt() }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(e?.note ?: if (p != null) "$p %" else "Wird geladen …")
            .setProgress(100, p ?: 0, p == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
            .build()
    }

    // Android 15+: Datenübertragung höchstens ein paar Stunden am Stück – dann ordentlich aufhören (geht beim nächsten Öffnen weiter)
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val ID = 4711
    }
}
