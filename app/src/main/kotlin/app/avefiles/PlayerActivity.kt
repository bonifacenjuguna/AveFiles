package app.avefiles

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.avefiles.ui.actions.PlayerOverlay
import androidx.lifecycle.Lifecycle
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.AveFilesTheme
import app.avefiles.ui.video.VideoScreen

/**
 * The full-screen video player. It sits on top of the app in the same task, so Recents shows
 * AveFiles once; Android moves it out by itself while it is Picture-in-Picture.
 */
class PlayerActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        applyOverrideConfiguration(AppLanguage.override(AppLanguage.tag(newBase)))
    }

    var handedOver = false
        private set
    /** Picture-in-Picture was used, so after an unlock the in-app window should be waiting. */
    private var wasSmall = false
    private var inPictureInPicture by mutableStateOf(false)

    companion object {
        /** The main screen's model, so both screens drive the same player. */
        var shared: AveFilesViewModel? = null
        /** True while the player covers the app, so that this does not count as leaving it. */
        var showing = false
            private set
        var pip = false
            private set
        private var sentAt = 0L
        /** True while the app is being moved behind a new Picture-in-Picture window. */
        val settling get() = android.os.SystemClock.elapsedRealtime() - sentAt < 1500

        /** Moves the app behind the home screen without this counting as coming back to it. */
        fun leaveBehind() {
            sentAt = android.os.SystemClock.elapsedRealtime()
            sendAppBack?.invoke()
        }
        /** Moves the main screen behind the home screen, so Picture-in-Picture never sits over our own app. */
        var sendAppBack: (() -> Unit)? = null
        /** Brings the main window forward when asked from the full screen player. */
        fun sendAppFront(context: android.content.Context) {
            if (showing) context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            )
        }

        /** Android reports the mode late, after the main screen may already have woken. */
        fun enteredPictureInPicture() {
            pip = true
            showing = false
            shared?.lock?.away()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = shared
        if (model == null) {
            end()
            return
        }
        enableEdgeToEdge()
        showing = true
        addOnPictureInPictureModeChangedListener { inPictureInPicture = it.isInPictureInPictureMode }
        addOnPictureInPictureModeChangedListener {
            pip = it.isInPictureInPictureMode
            showing = !pip
            if (pip) {
                wasSmall = true
                model.lock.away()
            }
            else if (lifecycle.currentState != Lifecycle.State.CREATED) {
                // Back to full screen from the small window is coming back to the app.
                model.lock.comeBack()
                if (model.lock.locked) startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            // Leaving the small window while stopped means it was dismissed.
            if (!pip && !model.video.floating && lifecycle.currentState == Lifecycle.State.CREATED) {
                model.video.close()
                end()
            }
        }
        setContent {
            AveFilesTheme(true, true) {
                CompositionLocalProvider(LocalReducedMotion provides model.reduceMotion) {
                    val video = model.video
                    app.avefiles.ui.ScreenGuard()
                    LaunchedEffect(video.current == null, video.floating, model.lock.locked) {
                        if (video.current == null) {
                            // Alone in its task, as after Picture-in-Picture: Back must still lead into the app.
                            if (isTaskRoot && !isInPictureInPictureMode && lifecycle.currentState == Lifecycle.State.RESUMED) showApp()
                            end()
                        } else if (model.lock.locked) {
                            video.hold()
                            if (wasSmall && video.miniWindow) video.floating = true
                            handedOver = true
                            end()
                        } else if (video.floating) {
                            if (isTaskRoot) showApp()
                            handedOver = true
                            end()
                        }
                    }
                    if (!video.floating) {
                        VideoScreen(model)
                        // Too small for questions once it is Picture-in-Picture.
                        if (!inPictureInPicture) {
                            PlayerOverlay(model)
                            // The delete animation, on the screen you deleted from.
                            app.avefiles.ui.actions.Swallow(model.burst, model.burstCentre)
                        }
                    }
                }
            }
        }
    }

    /** Not a "user is leaving" moment, so it must not start Picture-in-Picture. */
    private fun showApp() = startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION))

    /** Only an activity alone in its task may take the task with it. */
    private fun end() = if (isTaskRoot) finishAndRemoveTask() else finish()

    override fun onStart() {
        super.onStart()
        showing = !isInPictureInPictureMode
        if (!isInPictureInPictureMode) shared?.lock?.comeBack()
    }

    override fun onPause() {
        if (isInPictureInPictureMode) enteredPictureInPicture()
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        showing = false
        if (!isFinishing) shared?.lock?.leave()
    }

    override fun onDestroy() {
        // Cleared by the app coming forward: the video carries on in the app's own window.
        // A swipe from Recents also ends the app, which closes the video.
        if (isFinishing && !handedOver) shared?.video?.let { if (it.miniWindow) it.floating = true else it.close() }
        pip = false
        showing = false
        super.onDestroy()
    }
}
