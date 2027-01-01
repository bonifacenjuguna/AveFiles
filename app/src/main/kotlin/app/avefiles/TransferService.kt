package app.avefiles

import android.app.ActivityManager
import android.text.format.Formatter
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.avefiles.core.Transfer
import app.avefiles.core.TransferOutcome
import app.avefiles.core.TransferPlan
import app.avefiles.core.TransferProblem
import app.avefiles.data.TransferStore
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** One direction of a transfer. Two-way sync has two. */
data class TransferLeg(val destination: File, val plan: TransferPlan)

/** The running or last transfer, shared by the service and the screen. */
object TransferRun {
    var active by mutableStateOf(false)
    var paused by mutableStateOf(false)
    var done by mutableStateOf(0L)
    var total by mutableStateOf(0L)
    var name by mutableStateOf("")
    var speed by mutableStateOf(0L)
    var count by mutableStateOf(0)
    var files by mutableStateOf(0)
    var seconds by mutableStateOf(0L)
    var result by mutableStateOf<TransferOutcome?>(null)
    val pause = AtomicBoolean(false)
    val cancel = AtomicBoolean(false)
    internal var legs: List<TransferLeg> = emptyList()
    internal var move = false
    internal var verify = false
    internal var label = ""

    fun start(context: Context, legs: List<TransferLeg>, move: Boolean, verify: Boolean, label: String) {
        if (active) return
        this.legs = legs
        this.move = move
        this.verify = verify
        this.label = label
        total = legs.sumOf { it.plan.bytes }
        done = 0
        name = ""
        speed = 0
        count = 0
        files = legs.sumOf { it.plan.going.size }
        result = null
        paused = false
        pause.set(false)
        cancel.set(false)
        active = true
        runCatching { ContextCompat.startForegroundService(context, Intent(context, TransferService::class.java)) }
            .onFailure { refused() }
    }

    /** Sends chosen files of the last run again. */
    /** Android would not let the run start: say so, and never sit at nought. */
    internal fun refused() {
        result = TransferOutcome(0, 0, emptyList(), cancelled = false, lost = true, touched = emptyList())
        active = false
    }

    fun retry(context: Context, sources: Set<String>) {
        val again = legs.map { it.copy(plan = it.plan.only(sources)) }.filter { it.plan.going.isNotEmpty() }
        if (again.isNotEmpty()) start(context, again, move, verify, label)
    }

    fun pauseFromApp(context: Context) {
        context.startService(Intent(context, TransferService::class.java).setAction(TransferService.PAUSE))
    }

    fun togglePause() {
        paused = !paused
        pause.set(paused)
    }
}

class TransferService : Service() {
    private var worker: Thread? = null
    @Volatile private var timedOut = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCEL) {
            TransferRun.cancel.set(true)
            // An old notification must not leave an idle service behind.
            if (worker == null) stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == PAUSE) {
            if (worker != null) {
                TransferRun.togglePause()
                getSystemService(NotificationManager::class.java).notify(ID, notification(percent()))
            } else {
                stopSelf(startId)
            }
            return START_NOT_STICKY
        }
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, Words.of(R.string.tr_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        getSystemService(NotificationManager::class.java).cancel(DONE_ID)
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        // Android refuses once a day's allowance for long copies is used up.
        if (runCatching { ServiceCompat.startForeground(this, ID, notification(0), type) }.isFailure && worker == null) {
            TransferRun.refused()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        timedOut = false
        if (worker == null) worker = Thread(::work).also { it.start() }
        return START_NOT_STICKY
    }

    private fun work() {
        val awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AveFiles:transfer")
        awake.setReferenceCounted(false)
        awake.acquire(LONGEST)
        val began = SystemClock.elapsedRealtime()
        var sampleAt = began
        var sampleBytes = 0L
        var sent = 0
        var bytes = 0L
        val failed = mutableListOf<Pair<String, TransferProblem>>()
        val touched = mutableListOf<String>()
        val moved = mutableListOf<Pair<String, String>>()
        var cancelled = false
        var lost = false
        var shown = -1
        try {
            for (leg in TransferRun.legs) {
                val before = bytes
                // The drive being read from, such as /storage/1A2B-3C4D: if it goes, the run is lost.
                val origin = leg.plan.going.firstOrNull()?.source?.path?.split('/')?.take(3)?.joinToString("/")
                val outcome = Transfer.run(
                    leg.plan, leg.destination, TransferRun.move, TransferRun.verify,
                    present = {
                        leg.destination.isDirectory && leg.destination.canWrite() && (origin == null || java.io.File(origin).isDirectory)
                    },
                    cancelled = {
                        if (TransferRun.pause.get() && !TransferRun.cancel.get()) {
                            // A paused transfer lets the phone sleep.
                            if (awake.isHeld) awake.release()
                            while (TransferRun.pause.get() && !TransferRun.cancel.get()) Thread.sleep(100)
                            awake.acquire(LONGEST)
                            sampleAt = SystemClock.elapsedRealtime()
                            sampleBytes = TransferRun.done
                        }
                        TransferRun.cancel.get()
                    },
                    onProgress = { at, count, name ->
                        TransferRun.done = before + at
                        TransferRun.count = sent + count
                        val now = SystemClock.elapsedRealtime()
                        if (now - sampleAt >= 1000) {
                            val latest = (TransferRun.done - sampleBytes).coerceAtLeast(0) * 1000 / (now - sampleAt)
                            TransferRun.speed = if (TransferRun.speed == 0L) latest else (TransferRun.speed * 3 + latest) / 4
                            sampleAt = now
                            sampleBytes = TransferRun.done
                        }
                        TransferRun.name = name
                        val percent = percent()
                        if (percent != shown) {
                            shown = percent
                            getSystemService(NotificationManager::class.java).notify(ID, notification(percent))
                        }
                    },
                )
                sent += outcome.sent
                bytes += outcome.bytes
                failed += outcome.failed
                touched += outcome.touched
                moved += outcome.moved
                cancelled = outcome.cancelled
                lost = outcome.lost
                if (cancelled || lost) break
            }
        } catch (e: Exception) {
            // A drive pulled at the wrong moment must end the run, not the app.
            android.util.Log.w("AveFiles", "Transfer stopped", e)
            lost = true
        } finally {
            if (awake.isHeld) awake.release()
            TransferRun.seconds = (SystemClock.elapsedRealtime() - began) / 1000
            touched.chunked(500).forEach { MediaScannerConnection.scanFile(this, it.toTypedArray(), null, null) }
            // History is a nicety: it must not leave the run stuck if it cannot be saved.
            runCatching { TransferStore.saveSpeed(this, TransferRun.label, TransferRun.speed) }
            runCatching { TransferStore.record(this, TransferRun.label, sent, bytes, failed.size) }
            val outcome = TransferOutcome(sent, bytes, failed, cancelled, lost, touched, moved)
            if ((!cancelled || timedOut) && !inFront()) runCatching { announce(sent, bytes, failed.size, lost || timedOut) }
            // Finished on the main thread, so a new run cannot start half way through this one ending.
            Handler(Looper.getMainLooper()).post {
                worker = null
                TransferRun.result = outcome
                TransferRun.active = false
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    /** Android 15 limits how long a data transfer service may run. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        timedOut = true
        TransferRun.cancel.set(true)
        // Android ends the app if the service stays in the foreground after this call.
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun inFront() = ActivityManager.RunningAppProcessInfo()
        .also { ActivityManager.getMyMemoryState(it) }
        .importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

    /** Tells someone who left the app how the run ended. */
    private fun announce(sent: Int, bytes: Long, failed: Int, lost: Boolean) {
        val summary = Words.of(R.string.tr_sent, sent, Formatter.formatFileSize(this, bytes)) +
            if (failed > 0) " · " + Words.of(R.string.tr_failed, failed) else ""
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        getSystemService(NotificationManager::class.java).notify(
            DONE_ID,
            Notes.ended(this, CHANNEL, !lost && failed == 0, Words.of(if (lost) R.string.tr_stopped else R.string.tr_finished), summary, open),
        )
    }

    private fun percent() = if (TransferRun.total > 0) (TransferRun.done * 100 / TransferRun.total).toInt() else 0

    private fun notification(percent: Int): Notification {
        val immutable = PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), immutable)
        val stop = PendingIntent.getService(this, 1, Intent(this, TransferService::class.java).setAction(CANCEL), immutable)
        val pause = PendingIntent.getService(this, 2, Intent(this, TransferService::class.java).setAction(PAUSE), immutable)
        return Notes.progress(
            this, CHANNEL, if (TransferRun.move) R.drawable.note_move else R.drawable.note_copy,
            Words.of(if (TransferRun.paused) R.string.tr_paused else R.string.tr_copying), TransferRun.label, percent, open,
        )
            .addAction(0, Words.of(if (TransferRun.paused) R.string.tr_resume else R.string.tr_pause), pause)
            .addAction(0, Words.of(R.string.tr_cancel), stop)
            .build()
    }

    companion object {
        const val CHANNEL = "transfers"
        const val CANCEL = "app.avefiles.CANCEL_TRANSFER"
        const val PAUSE = "app.avefiles.PAUSE_TRANSFER"
        const val ID = 41
        const val DONE_ID = 42
        const val LONGEST = 6L * 60 * 60 * 1000
    }
}
