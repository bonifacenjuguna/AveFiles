package app.avefiles.data

import android.os.Environment
import java.io.File
import java.util.Properties

/** The choices as one small .avf file in Download, so they outlast a reinstall. */
object SettingsFile {
    private fun inDownload(name: String) = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name)

    private fun file() = inDownload("AveFiles-backup.avf")

    /** The newest backup: the .avf, or else the .txt that 1.76.5 and earlier wrote. */
    private fun latest() = file().takeIf { it.isFile } ?: inDownload("AveFiles-settings.txt")

    fun write(values: Map<String, String>): Boolean = runCatching {
        val saved = Properties()
        values.forEach { (key, value) -> saved.setProperty(key, value) }
        file().apply { parentFile?.mkdirs() }.outputStream().use { saved.store(it, "AveFiles settings") }
    }.isSuccess

    /** When the backup was written, or null when there is none. */
    fun savedAt(): Long? = latest().takeIf { it.isFile }?.lastModified()

    val name: String get() = latest().name

    /** Null when there is no file, or it cannot be read. */
    fun read(): Map<String, String>? = runCatching {
        val saved = Properties()
        latest().inputStream().use { saved.load(it) }
        saved.stringPropertyNames().associateWith { saved.getProperty(it) }
    }.getOrNull()
}
