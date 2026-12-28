package app.avefiles

import android.app.PendingIntent
import android.content.Context
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat

/** The one look of AveFiles' own notifications: its icons, its blue, a large percentage and a rounded bar. */
object Notes {
    private const val BLUE = 0xFF3B82F6.toInt()

    private fun base(context: Context, channel: String, icon: Int, open: PendingIntent) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(icon)
            .setColor(BLUE)
            .setContentIntent(open)

    /** Work under way. The plain title and progress are set too, for watches and screen readers. */
    fun progress(context: Context, channel: String, icon: Int, title: String, detail: String, percent: Int, open: PendingIntent): NotificationCompat.Builder {
        fun view(layout: Int) = RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.note_title, title)
            setTextViewText(R.id.note_percent, Words.percent(percent))
            setProgressBar(R.id.note_bar, 100, percent, false)
        }
        return base(context, channel, icon, open)
            .setContentTitle(title)
            .setContentText(detail.ifEmpty { Words.percent(percent) })
            .setProgress(100, percent, false)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(view(R.layout.notification_job))
            .setCustomBigContentView(view(R.layout.notification_job_big).apply { setTextViewText(R.id.note_detail, detail) })
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
    }

    /** How something ended. */
    fun ended(context: Context, channel: String, ok: Boolean, title: String, detail: String, open: PendingIntent) =
        base(context, channel, if (ok) R.drawable.note_done else R.drawable.note_stopped, open)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .build()
}
