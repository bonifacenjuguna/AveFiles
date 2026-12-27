package app.avefiles

import app.avefiles.R
import app.avefiles.Words

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter
import android.widget.RemoteViews

/** Free and used internal space. Reading it needs no permission. */
class StorageWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != REFRESH && intent.action != Intent.ACTION_LOCALE_CHANGED) return
        // App icon shortcuts keep their old words until published again.
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) {
            Shortcuts.publish(context.createConfigurationContext(AppLanguage.override(AppLanguage.tag(context))))
        }
        val manager = AppWidgetManager.getInstance(context)
        onUpdate(context, manager, manager.getAppWidgetIds(ComponentName(context, StorageWidget::class.java)))
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val stats = StatFs(Environment.getExternalStorageDirectory().path)
        val total = stats.totalBytes.coerceAtLeast(1)
        val used = total - stats.availableBytes
        val local = context.createConfigurationContext(AppLanguage.override(AppLanguage.tag(context)))
        fun size(bytes: Long) = Formatter.formatFileSize(local, bytes)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val views = RemoteViews(context.packageName, R.layout.widget_storage).apply {
            setContentDescription(R.id.widget_refresh, Words.of(R.string.s_48_refresh))
            setTextViewText(R.id.widget_free, Words.of(R.string.z_free, size(stats.availableBytes)))
            setTextViewText(R.id.widget_used, Words.of(R.string.z_used, size(used), size(total)))
            setProgressBar(R.id.widget_bar, 1000, (used * 1000 / total).toInt(), false)
            setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).setAction("app.avefiles.SHORTCUT.storage"), flags))
            setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(
                context, 0, Intent(context, StorageWidget::class.java).setAction(REFRESH), flags))
        }
        manager.updateAppWidget(ids, views)
    }

    private companion object {
        const val REFRESH = "app.avefiles.WIDGET_REFRESH"
    }
}
