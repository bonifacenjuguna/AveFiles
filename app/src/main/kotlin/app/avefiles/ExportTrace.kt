package app.avefiles

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File

/** Remembers that a video export was under way, so one that takes the app down can say why. */
object ExportTrace {
    @Volatile private var running = false

    private fun mark(context: Context) = File(context.filesDir, "export-running")

    fun begin(context: Context) {
        running = true
        runCatching { mark(context).writeText("") }
    }

    fun end(context: Context) {
        running = false
        runCatching { mark(context).delete() }
    }

    /** Notes a crash in the app's own code, then lets Android handle it as before. */
    fun watch(context: Context) {
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // No message text: it can hold file names.
            if (running) runCatching { mark(context).writeText(error.javaClass.simpleName) }
            next?.uncaughtException(thread, error)
        }
    }

    /** A short reason if the last export never finished, told once; otherwise null. */
    fun last(context: Context): String? {
        val file = mark(context)
        if (running || !file.exists()) return null
        val since = file.lastModified()
        val noted = runCatching { file.readText() }.getOrDefault("")
        file.delete()
        if (noted.isNotEmpty()) return noted
        if (Build.VERSION.SDK_INT < 30) return "?"
        val exit = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 1).firstOrNull()?.takeIf { it.timestamp >= since }
        return when (exit?.reason) {
            ApplicationExitInfo.REASON_CRASH -> "CRASH"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
            ApplicationExitInfo.REASON_ANR -> "ANR"
            ApplicationExitInfo.REASON_SIGNALED -> "SIGNAL ${exit.status}"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCES"
            null -> "?"
            else -> "EXIT ${exit.reason}"
        }
    }
}
