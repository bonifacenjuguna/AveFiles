package app.avefiles

import app.avefiles.R
import app.avefiles.Words

import android.content.Context
import android.net.Uri
import androidx.core.content.IntentCompat
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.content.res.Configuration
import androidx.lifecycle.Lifecycle
import app.avefiles.data.Preferences
import app.avefiles.data.ThemeMode
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.avefiles.ui.AveFilesApp

open class MainActivity : ComponentActivity() {
    private var language = ""

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        language = AppLanguage.tag(newBase)
        applyOverrideConfiguration(AppLanguage.override(language))
    }

    private val model: AveFilesViewModel by viewModels()
    private var smallSince = 0L

    /** The in-app video window left the app as Picture-in-Picture, or came back. */
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            smallSince = SystemClock.elapsedRealtime()
        } else if (lifecycle.currentState == Lifecycle.State.CREATED) {
            model.video.close() // The small window was dismissed.
        } else if (model.lock.enabled && SystemClock.elapsedRealtime() - smallSince >= model.lock.delaySeconds * 1000L) {
            // Coming back opens the whole app, so the app lock still applies.
            model.video.pause()
            model.lock.lockNow()
        }
    }

    override fun onDestroy() {
        // Closing a second window must not cut the player off from the first.
        if (isFinishing && PlayerActivity.shared === model) {
            PlayerActivity.shared = null
            PlayerActivity.sendAppBack = null
        }
        super.onDestroy()
    }

    /** The window in use drives the player, unless another window already has a video open. */
    override fun onResume() {
        super.onResume()
        if (language != AppLanguage.tag(this)) recreate()
        val owner = PlayerActivity.shared
        if (owner == null || owner === model || owner.video.current == null) claimPlayer()
    }

    private fun claimPlayer() {
        PlayerActivity.shared = model
        PlayerActivity.sendAppBack = { moveTaskToBack(true) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent?) {
        Shortcuts.from(intent)?.let { model.shortcut = it }
        if (intent?.action == Intent.ACTION_VIEW) model.incoming = intent.data
        if (intent?.action == Intent.ACTION_SEND) {
            model.shared = listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
        if (intent?.action == Intent.ACTION_SEND_MULTIPLE) {
            model.shared = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        }
        if (intent?.action == PlaybackService.OPEN_PLAYER) Player.get(this).let { if (it.current != null) it.requestOpen() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (PlayerActivity.shared == null) claimPlayer()
        enableEdgeToEdge()
        // The window behind the app follows the chosen theme, not the phone's.
        val back = when (Preferences(this).themeMode) {
            ThemeMode.LIGHT -> 0xFFF2F3F7
            ThemeMode.DARK -> 0xFF1E1F28
            ThemeMode.BLACK -> 0xFF000000
        }
        window.setBackgroundDrawable(ColorDrawable(back.toInt()))
        val coldStart = savedInstanceState == null
        if (coldStart) receive(intent)
        Shortcuts.publish(this)
        setContent { AveFilesApp() }
    }
}

/** Words.of(R.string.m_87_new_window): the same app in a task of its own. MainActivity is single-task and cannot repeat. */
class WindowActivity : MainActivity()
