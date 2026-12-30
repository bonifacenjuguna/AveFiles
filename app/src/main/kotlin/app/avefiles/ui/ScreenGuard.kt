package app.avefiles.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import app.avefiles.data.Options

/** Keeps this window out of screenshots and the recent apps preview while that is switched on. */
@Composable
fun ScreenGuard() {
    val window = LocalActivity.current?.window ?: return
    val on = Options.blockScreenshots
    DisposableEffect(window, on) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // Cleared only if it was set here, so the vault's own block is left alone.
        onDispose { if (on) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
