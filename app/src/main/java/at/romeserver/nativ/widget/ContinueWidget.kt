package at.romeserver.nativ.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import at.romeserver.nativ.AppGraph
import at.romeserver.nativ.RomeserverApp
import at.romeserver.nativ.data.ContinueItem
import at.romeserver.nativ.data.MoodMode
import at.romeserver.nativ.note.CheckJob
import at.romeserver.nativ.note.Notes
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer

/** Widget „Weiter ansehen“ auf dem Startbildschirm (Aussehen: [WidgetViews]) */
class ContinueWidget : AppWidgetProvider() {
    // neu hingelegt, Handy neu gestartet, App aktualisiert: zuerst das Gemerkte zeigen, dann frisch holen
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val app = ctx.applicationContext as RomeserverApp
        val done = goAsync()
        app.graph.scope.launch {
            withTimeoutOrNull(9_000) { runCatching { Widget.refresh(app, app.graph, first = true) } }
            CheckJob.plan(app, app.graph)
            done.finish()
        }
    }

    override fun onDisabled(ctx: Context) { val app = ctx.applicationContext as RomeserverApp; CheckJob.plan(app, app.graph) }
}

object Widget {
    private val lock = Mutex()
    private val list = ListSerializer(ContinueItem.serializer())
    private fun name(ctx: Context) = ComponentName(ctx, ContinueWidget::class.java)

    fun placed(ctx: Context): Boolean = runCatching { AppWidgetManager.getInstance(ctx).getAppWidgetIds(name(ctx)).isNotEmpty() }.getOrDefault(false)

    /** Inhalt neu holen und zeichnen; ohne Verbindung bleibt stehen, was zuletzt da war */
    suspend fun refresh(ctx: Context, graph: AppGraph, first: Boolean = false) = lock.withLock {
        val m = AppWidgetManager.getInstance(ctx) ?: return@withLock
        val here = placed(ctx)
        val preview = previewDue(graph)
        if (!here && !preview) return@withLock
        val s = graph.sessions.session.value
        if (s == null) { if (here) m.updateAppWidget(name(ctx), WidgetViews.empty(ctx, "Zum Anmelden öffnen")); return@withLock }
        val key = "widget@${s.server}|${s.userId}"
        val old = graph.prefs.getString(key, null)?.let { runCatching { graph.rs.json.decodeFromString(list, it) }.getOrNull() }
        if (first && here && old != null) m.updateAppWidget(name(ctx), views(ctx, graph, old, s.userId))
        val hid = graph.hide.state.value
        val now = runCatching { graph.repo.continueItems(s) { k, c -> graph.hide.hidden(hid, k, c) } }.getOrElse {
            if (first && here && old == null) m.updateAppWidget(name(ctx), WidgetViews.empty(ctx, "Server nicht erreichbar"))
            return@withLock
        }
        val v = views(ctx, graph, now, s.userId)
        if (here) m.updateAppWidget(name(ctx), v)
        graph.prefs.edit().putString(key, graph.rs.json.encodeToString(list, now)).apply()
        // Android 15+: in der Widget-Auswahl gleich die eigenen Titel zeigen
        if (preview && now.isNotEmpty() && android.os.Build.VERSION.SDK_INT >= 35) runCatching {
            m.setWidgetPreview(name(ctx), android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, single(ctx, graph, now, s.userId))
            graph.prefs.edit().putLong("widget-vorschau", System.currentTimeMillis()).apply()
        }
    }

    private fun previewDue(graph: AppGraph) = android.os.Build.VERSION.SDK_INT >= 35 && System.currentTimeMillis() - graph.prefs.getLong("widget-vorschau", 0L) > 2 * 86_400_000L

    private suspend fun views(ctx: Context, graph: AppGraph, l: List<ContinueItem>, user: String): android.widget.RemoteViews =
        if (l.isEmpty()) WidgetViews.empty(ctx, "Gerade nichts angefangen") else WidgetViews.all(ctx, load(ctx, graph, l), user)

    private suspend fun single(ctx: Context, graph: AppGraph, l: List<ContinueItem>, user: String) = WidgetViews.wide(ctx, load(ctx, graph, l.take(1)), user)

    private suspend fun load(ctx: Context, graph: AppGraph, l: List<ContinueItem>): List<WidgetTitle> {
        val look = graph.look.look.value
        val accent = at.romeserver.nativ.design.Palette.accent(look.accent)
        return l.take(3).mapIndexed { i, x ->
            val mood = if (i > 0 || look.mood == MoodMode.AUS) null else runCatching { graph.look.moodOf(x.moodId, x.art, null) }.getOrNull()
            WidgetTitle(
                x, art = if (i == 0) Notes.load(ctx, x.art, 1080) else null, still = Notes.load(ctx, x.still ?: x.art, 480), logo = if (i == 0) Notes.load(ctx, x.logo, 640) else null,
                fill = mood?.fill ?: accent.fill, on = mood?.on ?: accent.on, text = mood?.text ?: accent.text, ground = mood?.button,
            )
        }
    }
}
