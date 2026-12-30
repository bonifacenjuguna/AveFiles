package app.avefiles.ui.lock

import app.avefiles.PlayerActivity

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.ui.icons.Glyphs

/** Sits last in the app, so its window covers the screen and any open dialog. */
@Composable
fun LockGate(model: AveFilesViewModel) {
    val lock = model.lock
    val activity = LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (activity?.isChangingConfigurations != true && !PlayerActivity.showing && !PlayerActivity.pip) lock.leave() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (!PlayerActivity.settling) lock.comeBack() }
    if (!lock.locked) return

    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }
    var interrupted by remember { mutableIntStateOf(0) }
    // Android cancels its own prompt if the screen is still changing, as when leaving Picture-in-Picture: ask again.
    val unlock = rememberPhoneUnlock(onInterrupted = { asking = false; if (interrupted++ < 2) asked = false }) { passed ->
        asking = false
        if (passed) lock.open()
    }
    fun ask() {
        if (asking) return
        asking = true
        unlock()
    }
    // Ask once per visit; the button asks again. Some phones stop the app while their unlock screen is up.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (!asking) asked = false }
    Dialog(
        onDismissRequest = { activity?.moveTaskToBack(true) },
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Ask only once this window is really in front, then without waiting for a tap.
        val front = LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(front, asked) {
            if (!front || asked) return@LaunchedEffect
            delay(150)
            // With the phone's own lock removed there is nothing left to ask for.
            if (!phoneIsSecured(context)) lock.choose(false)
            else {
                asked = true
                ask()
            }
        }
        val colors = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(120.dp).clip(CircleShape).background(colors.primaryContainer), Alignment.Center) {
                    Icon(Glyphs.Lock, null, Modifier.size(52.dp), tint = colors.onPrimaryContainer)
                }
                Text(stringResource(R.string.lock_title), Modifier.padding(top = 24.dp), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.weight(1f))
                // Music keeps playing behind the lock, so it can be paused from here.
                if (model.player.current != null) Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(24.dp))
                        .background(colors.surfaceContainerHigh).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton({ model.player.toggle() }, Modifier.size(36.dp)) {
                        Icon(
                            if (model.player.playing) Glyphs.Pause else Glyphs.Play,
                            stringResource(if (model.player.playing) R.string.pause else R.string.play),
                        )
                    }
                    Text(model.player.title, Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(::ask, Modifier.fillMaxWidth().height(60.dp)) {
                    Icon(Glyphs.Fingerprint, null)
                    Text(stringResource(R.string.lock_unlock), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
