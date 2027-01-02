package app.avefiles.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import app.avefiles.core.Trash
import app.avefiles.core.Versions
import java.io.File
import kotlin.concurrent.thread

/** Version families in Downloads: what they are, tidying them, and doing so when a new one arrives. */
class VersionWatch : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        thread {
            runCatching { tidy(scan(this).filter { auto(this, it.key) }, emptySet()) }
            jobFinished(params, false)
            schedule(this)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val ID = 7301
        private fun prefs(context: Context) = context.getSharedPreferences("versions", Context.MODE_PRIVATE)
        fun keep(context: Context, key: String) = prefs(context).getInt("keep:$key", 3)
        fun setKeep(context: Context, key: String, count: Int) = prefs(context).edit().putInt("keep:$key", count).apply()
        fun auto(context: Context, key: String) = prefs(context).getBoolean("auto:$key", false)
        fun setAuto(context: Context, key: String, on: Boolean) {
            prefs(context).edit().putBoolean("auto:$key", on).apply()
            schedule(context)
        }

        /** Waits for Downloads to be quiet for a minute, so that a file still arriving is left alone. */
        fun schedule(context: Context) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (prefs(context).all.none { it.key.startsWith("auto:") && it.value == true }) return jobs.cancel(ID)
            if (jobs.getPendingJob(ID) != null) return
            jobs.schedule(JobInfo.Builder(ID, ComponentName(context, VersionWatch::class.java))
                .addTriggerContentUri(JobInfo.TriggerContentUri(MediaStore.Files.getContentUri("external"), JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                .setTriggerContentUpdateDelay(60_000).build())
        }

        private fun downloads() = File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS)

        fun scan(context: Context): List<Versions.Family> {
            val top = downloads()
            val files = top.listFiles().orEmpty().flatMap { if (it.isDirectory) it.listFiles().orEmpty().toList() else listOf(it) }
            // A file in a subfolder counts only in its own family folder, so projects are left alone.
            return Versions.families(files.filter {
                it.isFile && (it.parentFile == top || Versions.read(it.name)?.family.equals(it.parentFile?.name, ignoreCase = true))
            }) { keep(context, it) }
        }

        /** Returns how to put everything back. */
        fun tidy(families: List<Versions.Family>, skip: Set<String>): () -> Unit {
            val root = Environment.getExternalStorageDirectory()
            val moved = mutableListOf<Pair<File, File>>()
            val trashed = families.flatMap { family ->
                val home = File(downloads(), family.name)
                val gone = family.older.filter { it.path !in skip }.mapNotNull { Trash.put(it, root) }
                home.mkdirs()
                family.latest.filter { it.path !in skip }.forEach { file ->
                    val to = File(home, file.name)
                    if (!to.exists() && file.renameTo(to)) moved += file to to
                }
                gone
            }
            return {
                moved.forEach { (from, to) -> if (!from.exists()) to.renameTo(from) }
                trashed.forEach { Trash.restore(it) }
            }
        }
    }
}
