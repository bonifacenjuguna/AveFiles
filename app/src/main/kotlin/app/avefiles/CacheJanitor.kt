package app.avefiles

import android.content.Context
import app.avefiles.core.CacheLimit
import app.avefiles.data.Options
import java.io.File
import java.util.concurrent.Executors

/** Tidies the app's cache off the main thread. Only places the app itself writes are named here. */
object CacheJanitor {
    private val worker = Executors.newSingleThreadExecutor()

    fun tidy(context: Context) {
        val app = context.applicationContext
        worker.execute {
            runCatching {
                val cache = app.cacheDir
                val remembered = File(cache, "thumbs").listFiles().orEmpty().toList()
                val working = listOf("video-export.mp4", "video-bed.wav", "reverse.mp4", "reverse.m4a", "preview.m4a").map { File(cache, it) } +
                    File(cache, "incoming").listFiles().orEmpty() +
                    cache.listFiles { file -> file.name.startsWith("unlocked") }.orEmpty() +
                    // Copies of apps made for sharing; these can be hundreds of megabytes each.
                    app.externalCacheDir?.listFiles { file -> file.name.endsWith(".apk") }.orEmpty()
                CacheLimit.trim(remembered, working.filter { it.isFile }, CacheLimit.limit(cache.usableSpace, Options.previewLimit * 1024L * 1024), System.currentTimeMillis())
            }
        }
    }
}
