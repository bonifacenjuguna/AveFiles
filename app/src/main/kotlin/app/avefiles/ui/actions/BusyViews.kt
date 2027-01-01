package app.avefiles.ui.actions

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avefiles.Busy
import app.avefiles.OpKind
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.screens.Circle
import kotlin.math.roundToInt

/** A copy, move or delete in progress, as a small panel. */
@Composable
fun BusyView(busy: Busy, paused: Boolean, onPause: () -> Unit, onCancel: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val ring by animateFloatAsState(busy.fraction.coerceIn(0f, 1f), tween(250), label = "ring")
    val percent = Words.percent((ring * 100).roundToInt())
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Surface(
            Modifier.padding(horizontal = 40.dp).widthIn(max = 360.dp).fillMaxWidth(),
            shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 12.dp,
        ) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp), Alignment.Center) {
                    CircularProgressIndicator(
                        { ring }, Modifier.fillMaxSize(), strokeWidth = 3.dp,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    )
                    Text(percent, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(stringResource(if (busy.label != 0) busy.label else when (busy.kind) { OpKind.COPY -> R.string.busy_copy; OpKind.MOVE -> R.string.busy_move; OpKind.DELETE -> R.string.busy_delete }), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(stringResource(if (paused) R.string.tr_paused else R.string.keep_open), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
                if (busy.kind != OpKind.DELETE) {
                    Circle(Glyphs.Pause.takeUnless { paused } ?: Glyphs.Play, stringResource(if (paused) R.string.resume else R.string.pause), on = false, size = 44) { onPause() }
                    Spacer(Modifier.width(6.dp))
                }
                Circle(Glyphs.Close, stringResource(R.string.action_cancel), size = 44) { onCancel() }
            }
        }
    }
}
