package app.avefiles.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Environment
import app.avefiles.core.Apk
import app.avefiles.core.FileNames
import java.io.File

/** Keeping things from an app: its APK, its icon, or a file from inside it. */
object AppExport {
    val standardFolder: File
        get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "AveFiles")

    /** The chosen folder, or Download/AveFiles when none was chosen. */
    val folder: File get() = Options.appFolder.takeIf { it.isNotEmpty() }?.let(::File) ?: standardFolder

    private fun stem(name: String, version: String) = Apk.safeName(if (version.isEmpty()) name else "${name}_$version")

    /**
     * A kept copy never replaces a file, and is written under a temporary name first, so a full
     * card or a lost drive leaves no half file behind that looks whole.
     */
    private fun keep(context: Context, name: String, write: (File) -> Unit): File? = runCatching {
        val into = folder
        check(into.isDirectory || into.mkdirs())
        val part = File(into, ".$name.avefiles-part")
        try {
            write(part)
            val target = FileNames.free(into, name, isFolder = false)
            check(part.renameTo(target))
            MediaScannerConnection.scanFile(context, arrayOf(target.path), null, null)
            target
        } finally {
            part.delete()
        }
    }.getOrNull()

    private fun write(apks: List<File>, target: File) {
        if (apks.size == 1) apks.single().copyTo(target, overwrite = true) else Apk.bundle(apks, target)
    }

    /** A split app becomes one .apks when bundling is on; otherwise only its base APK is taken. */
    private fun chosen(apks: List<File>) = if (Options.appBundle) apks else apks.take(1)

    private fun ending(apks: List<File>) = if (apks.size == 1) "apk" else "apks"

    fun saveApk(context: Context, name: String, version: String, apks: List<File>): File? {
        val take = chosen(apks)
        return keep(context, "${stem(name, version)}.${ending(take)}") { write(take, it) }
    }

    /**
     * A private copy to hand to another app. It carries the package name, because two apps named
     * in another script can otherwise end up with the same file name.
     */
    fun shareCopy(context: Context, id: String, name: String, version: String, apks: List<File>): File? = runCatching {
        val take = chosen(apks)
        File(context.externalCacheDir!!, "${stem(name, version)}_$id.${ending(take)}").also { write(take, it) }
    }.getOrNull()

    /** [source] is a package name, or the path of an APK file. */
    fun saveIcon(context: Context, name: String, source: String): File? =
        keep(context, "${Apk.safeName(name)}_icon.png") { part ->
            val manager = context.packageManager
            val app = if (source.startsWith("/")) {
                manager.getPackageArchiveInfo(source, 0)?.applicationInfo?.also { it.sourceDir = source; it.publicSourceDir = source }
            } else {
                manager.getApplicationInfo(source, 0)
            }
            val icon = checkNotNull(AppIcon.load(manager, checkNotNull(app)))
            part.outputStream().use { check(icon.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        }

    fun saveEntry(context: Context, apk: File, path: String): File? =
        keep(context, Apk.safeName(path.substringAfterLast('/'))) { Apk.extract(apk, path, it) }

    fun shareEntry(context: Context, apk: File, path: String): File? = runCatching {
        File(context.externalCacheDir!!, Apk.safeName(path.substringAfterLast('/'))).also { Apk.extract(apk, path, it) }
    }.getOrNull()

    /** The installed APK files of an app, base first. */
    fun apksOf(context: Context, id: String): List<File> = runCatching {
        val app = context.packageManager.getApplicationInfo(id, 0)
        (listOf(app.sourceDir) + app.splitSourceDirs.orEmpty()).map(::File)
    }.getOrDefault(emptyList())

    fun versionOf(context: Context, id: String): String =
        runCatching { context.packageManager.getPackageInfo(id, 0).versionName }.getOrNull().orEmpty()
}
