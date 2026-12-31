package app.avefiles

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import app.avefiles.data.AppInstall

/** Hears how an .apks install is going. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val ask = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                runCatching { context.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { AppInstall.say(context, R.string.ap_install_failed) }
            }
            PackageInstaller.STATUS_SUCCESS -> AppInstall.say(context, R.string.ap_install_done)
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> AppInstall.say(context, R.string.ap_install_failed)
        }
    }
}
