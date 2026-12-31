package app.avefiles.data

import android.os.Environment
import java.io.File
import java.util.Properties

/** The choices as one small .avf file in Download, so they outlast a reinstall. */
object SettingsFile {
    private fun inDownload(name: String) = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name)

    private fun file() = inDownload("AveFiles-backup.avf")

    private fun before() = inDownload("AveFiles-backup-previous.avf")

    /** The newest backup: the .avf, or else the .txt that 1.76.5 and earlier wrote. */
    private fun latest() = file().takeIf { it.isFile } ?: inDownload("AveFiles-settings.txt")

    private fun pick(previous: Boolean) = if (previous) before() else latest()

    /** Written aside first, so a failure leaves the old backup whole. The old one is then kept. */
    fun write(values: Map<String, String>): Boolean = runCatching {
        val saved = Properties()
        values.forEach { (key, value) -> saved.setProperty(key, value) }
        val next = inDownload("AveFiles-backup.tmp").apply { parentFile?.mkdirs() }
        next.outputStream().use { saved.store(it, "AveFiles backup") }
        if (file().isFile) file().copyTo(before(), overwrite = true)
        check(next.renameTo(file()))
    }.isSuccess

    /** When the backup was written, or null when there is none. */
    fun savedAt(previous: Boolean = false): Long? = pick(previous).takeIf { it.isFile }?.lastModified()

    val name: String get() = latest().name

    fun nameOf(previous: Boolean): String = pick(previous).name

    /** Null when there is no file, or it cannot be read. */
    fun read(previous: Boolean = false): Map<String, String>? = runCatching {
        val saved = Properties()
        pick(previous).inputStream().use { saved.load(it) }
        saved.stringPropertyNames().associateWith { saved.getProperty(it) }.takeIf { it.isNotEmpty() }
    }.getOrNull()
}
