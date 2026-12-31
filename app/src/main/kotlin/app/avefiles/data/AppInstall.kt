package app.avefiles.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import app.avefiles.InstallReceiver
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.FileEntry
import app.avefiles.core.FileKinds
import java.io.File
import java.util.zip.ZipFile
import kotlin.concurrent.thread

object AppInstall {
    /** An .apk goes to Android's installer; the parts of an .apks are handed over together. */
    fun install(context: Context, file: File) {
        val owner = context.applicationContext
        if (FileKinds.extensionOf(file.name) != "apks") {
            if (!openWithAnotherApp(context, FileEntry(file.name, file.path, false, file.length(), file.lastModified(), null))) {
                say(owner, R.string.no_app_for_file)
            }
            return
        }
        thread {
            runCatching { session(owner, file) }.onFailure { say(owner, R.string.ap_install_failed) }
        }
    }

    fun say(context: Context, text: Int) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, Words.of(text), Toast.LENGTH_LONG).show() }
    }

    private fun session(context: Context, bundle: File) {
        val installer = context.packageManager.packageInstaller
        ZipFile(bundle).use { zip ->
            val parts = zip.entries().asSequence().filter { !it.isDirectory && it.name.endsWith(".apk") }.toList()
            check(parts.isNotEmpty())
            val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
            try {
                installer.openSession(id).use { session ->
                    parts.forEachIndexed { i, part ->
                        session.openWrite("part$i.apk", 0, part.size).use { out ->
                            zip.getInputStream(part).use { it.copyTo(out) }
                            session.fsync(out)
                        }
                    }
                    // Android adds its answer to the intent, so it has to be changeable.
                    val changeable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    val answer = PendingIntent.getBroadcast(
                        context, id, Intent(context, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or changeable,
                    )
                    session.commit(answer.intentSender)
                }
            } catch (e: Throwable) {
                runCatching { installer.abandonSession(id) }
                throw e
            }
        }
    }
}
