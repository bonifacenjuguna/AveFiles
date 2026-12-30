package app.avefiles.data

import android.os.Environment
import java.io.File
import java.util.Properties

/** The choices as one small text file in Download, so they outlast a reinstall. */
object SettingsFile {
    private fun file() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "AveFiles-settings.txt")

    fun write(values: Map<String, String>): Boolean = runCatching {
        val saved = Properties()
        values.forEach { (key, value) -> saved.setProperty(key, value) }
        file().apply { parentFile?.mkdirs() }.outputStream().use { saved.store(it, "AveFiles settings") }
    }.isSuccess

    /** When the snapshot was written, or null when there is none. */
    fun savedAt(): Long? = file().takeIf { it.isFile }?.lastModified()

    val name: String get() = file().name

    /** Null when there is no file, or it cannot be read. */
    fun read(): Map<String, String>? = runCatching {
        val saved = Properties()
        file().inputStream().use { saved.load(it) }
        saved.stringPropertyNames().associateWith { saved.getProperty(it) }
    }.getOrNull()
}
