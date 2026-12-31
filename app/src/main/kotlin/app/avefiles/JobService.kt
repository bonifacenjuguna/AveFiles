package app.avefiles

import android.Manifest
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps a copy, move, delete, ZIP or extract alive after the app is left.
 * The work stays where it was; this only holds the process and reports on it.
 */
object Jobs {
    private class Job(val title: Int, val media: Boolean, val cancel: () -> Unit) {
        var percent = 0
        val began = SystemClock.elapsedRealtime()
    }

    private val running = LinkedHashMap<Int, Job>()
    private var next = 0
    private var app: Context? = null
    private var service: JobService? = null
    /** Starts Android has not delivered yet. Stopping while one is open closes the app. */
    private var owed = 0

    /** Returns the number to report progress and the end with. */
    @Synchronized
    fun begin(context: Context, title: Int, media: Boolean = false, cancel: () -> Unit): Int {
        val on = context.applicationContext
        app = on
        running[++next] = Job(title, media, cancel)
        // If Android refuses the service, the job still runs, only unprotected.
        // Asked every time, so that the service takes on the type of each new job.
        if (runCatching { ContextCompat.startForegroundService(on, Intent(on, JobService::class.java)) }.isSuccess) owed++
        return next
    }

    @Synchronized
    fun progress(id: Int, fraction: Float) {
        val job = running[id] ?: return
        val percent = (fraction * 100).toInt().coerceIn(0, 100)
        if (percent == job.percent) return
        job.percent = percent
        // Quick jobs never flash a notification: Android holds it back unless it is updated early.
        if (SystemClock.elapsedRealtime() - job.began > QUIET) service?.refresh()
    }

    /** [ok] is null for a cancelled job, which needs no message. Calling twice does nothing. */
    @Synchronized
    fun end(id: Int, ok: Boolean?) {
        val job = running.remove(id) ?: return
        val on = app ?: return
        val long = SystemClock.elapsedRealtime() - job.began > QUIET
        if (ok != null && long && !inFront()) announce(on, job.title, ok)
        if (running.isEmpty()) {
            clear(on)
            // A start still on its way stops the service itself once it has arrived.
            if (owed > 0) return
            service?.let { ServiceCompat.stopForeground(it, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            service?.stopSelf()
            // A job that begins before the service is gone must start it again.
            service = null
        } else {
            service?.refresh()
        }
    }

    /**
     * Takes down the progress notification. One left by a process that died has nothing
     * behind it, so it would sit frozen and its Cancel button would do nothing.
     */
    fun clear(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID)
    }

    /** Video and audio exports are media processing from Android 15; everything else moves data. */
    @Synchronized
    internal fun types(): Int {
        if (Build.VERSION.SDK_INT < 29) return 0
        var types = 0
        running.values.forEach {
            types = types or (if (it.media && Build.VERSION.SDK_INT >= 35) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }
        // An ended job still has to be answered with a type.
        return if (types != 0) types else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    }

    @Synchronized
    internal fun attach(started: JobService?) {
        service = started
    }

    @Synchronized
    internal fun cancelAll() = running.values.toList().forEach { it.cancel() }

    @Synchronized
    internal fun answered() {
        if (owed > 0) owed--
    }

    /** Nothing running and no start on its way. */
    @Synchronized
    internal fun idle() = running.isEmpty() && owed == 0

    @Synchronized
    internal fun notification(context: Context): Notification {
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(TransferService.CHANNEL, Words.of(R.string.tr_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val job = running.values.lastOrNull()
        val stop = PendingIntent.getService(
            context, 3, Intent(context, JobService::class.java).setAction(JobService.CANCEL), PendingIntent.FLAG_IMMUTABLE,
        )
        val percent = job?.percent ?: 0
        return Notes.progress(
            context, TransferService.CHANNEL, icon(job?.title), Words.of(job?.title ?: R.string.tr_channel),
            Words.of(R.string.keep_open).takeIf { job == null }.orEmpty(), percent, open(context),
        ).addAction(0, Words.of(R.string.tr_cancel), stop).build()
    }

    private fun icon(title: Int?) = when (title) {
        R.string.busy_copy -> R.drawable.note_copy
        R.string.busy_move -> R.drawable.note_move
        R.string.busy_delete -> R.drawable.note_delete
        R.string.zip_title -> R.drawable.note_zip
        R.string.ui_extract_here -> R.drawable.note_extract
        R.string.m_29_saving -> R.drawable.note_export
        else -> R.drawable.ic_notification
    }

    private fun open(context: Context) =
        PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun inFront() = ActivityManager.RunningAppProcessInfo()
        .also { ActivityManager.getMyMemoryState(it) }
        .importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

    /** No file names, so nothing private reaches the lock screen. */
    private fun announce(context: Context, title: Int, ok: Boolean) {
        context.getSystemService(NotificationManager::class.java).notify(
            DONE_ID,
            Notes.ended(context, TransferService.CHANNEL, ok, Words.of(title), Words.of(if (ok) R.string.tr_finished else R.string.tr_stopped), open(context)),
        )
    }

    internal const val ID = 43
    private const val DONE_ID = 44
    private const val QUIET = 5_000L
}

class JobService : Service() {
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCEL) {
            Jobs.cancelAll()
            if (Jobs.idle()) {
                Jobs.clear(this)
                stopSelf()
            }
            return START_NOT_STICKY
        }
        // Must be called even when the job has already ended, or Android closes the app.
        // Called directly: older support libraries drop the media processing type.
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(Jobs.ID, Jobs.notification(this), Jobs.types())
            else startForeground(Jobs.ID, Jobs.notification(this))
        }.isSuccess
        // Only a protected service may post updates: any other would outlive the app.
        Jobs.attach(this.takeIf { started })
        Jobs.answered()
        if (!started || Jobs.idle()) {
            stopSelf()
        } else if (awake == null) {
            awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AveFiles:job").apply {
                setReferenceCounted(false)
                acquire(TransferService.LONGEST)
            }
        }
        return START_NOT_STICKY
    }

    fun refresh() {
        getSystemService(NotificationManager::class.java).notify(Jobs.ID, Jobs.notification(this))
    }

    /** Android 15 limits how long this kind of service may run. The job itself carries on. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        Jobs.attach(null)
        awake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        const val CANCEL = "app.avefiles.CANCEL_JOB"
    }
}

/** Asks once a long job starts. The job runs whatever the answer is. */
@Composable
fun AskToNotify(wanted: Boolean) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(wanted) {
        if (wanted && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
