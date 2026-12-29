package app.avefiles

import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat

/** The one look of AveFiles' own notifications: its icons and blue tint on the system's layout. */
object Notes {
    private const val BLUE = 0xFF3B82F6.toInt()

    private fun base(context: Context, channel: String, icon: Int, open: PendingIntent) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(icon)
            .setColor(BLUE)
            .setContentIntent(open)

    /** Work under way, in the system's own layout with AveFiles' icons. */
    fun progress(context: Context, channel: String, icon: Int, title: String, detail: String, percent: Int, open: PendingIntent): NotificationCompat.Builder =
        base(context, channel, icon, open)
            .setContentTitle(title)
            .setContentText(listOf(Words.percent(percent), detail).filter { it.isNotEmpty() }.joinToString(" · "))
            .setProgress(100, percent, false)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)

    /** How something ended. */
    fun ended(context: Context, channel: String, ok: Boolean, title: String, detail: String, open: PendingIntent) =
        base(context, channel, if (ok) R.drawable.note_done else R.drawable.note_stopped, open)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .build()
}
