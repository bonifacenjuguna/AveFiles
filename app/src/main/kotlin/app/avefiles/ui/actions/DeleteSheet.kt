package app.avefiles.ui.actions

import androidx.activity.compose.BackHandler
import app.avefiles.ui.rememberHaptics
import app.avefiles.ui.theme.DeleteRed
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


/** A floating sheet: it asks and shows what goes. */
@Composable
fun DeleteSheet(model: AveFilesViewModel) {
    var paths by remember { mutableStateOf(emptyList<String>()) }
    if (model.confirmingDelete) paths = model.selection.toList()
    // Back answers the question on top, not the page behind it.
    if (model.confirmingDelete) BackHandler { model.keepAfterAll() }

    AnimatedVisibility(model.confirmingDelete, enter = fadeIn(Motion.quick()), exit = fadeOut(Motion.quick())) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .pointerInput(Unit) { detectTapGestures { model.keepAfterAll() } },
        )
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            model.confirmingDelete,
            enter = slideInVertically(Motion.smooth()) { it },
            exit = slideOutVertically(Motion.smooth()) { it },
        ) {
            Surface(
                // Swallows taps so that touching the card does not close it.
                modifier = Modifier.navigationBarsPadding().padding(12.dp).widthIn(max = 640.dp).fillMaxWidth()
                    .pointerInput(Unit) { detectTapGestures { } },
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 16.dp,
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    DeleteSummary(
                        pluralStringResource(if (model.trashOn) R.plurals.delete_title else R.plurals.delete_forever_title, paths.size, paths.size),
                        paths,
                        stringResource(if (model.trashOn) R.string.delete_body else R.string.delete_forever_body),
                        !model.trashOn,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            model::keepAfterAll, Modifier.weight(1f).heightIn(min = 52.dp),
                            // Quiet, so it is not mistaken for the red button beside it.
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), contentColor = MaterialTheme.colorScheme.onSurface),
                        ) {
                            Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                        RedButton(stringResource(R.string.w_delete), Modifier.weight(1f), model::delete)
                    }
                }
            }
        }
    }
}

/** Runs [onDone] after a held press. Letting go early does nothing; a screen reader activates it directly. */
@Composable
private fun Modifier.holdToRun(label: String, fill: Animatable<Float, AnimationVector1D>, onDone: () -> Unit): Modifier {
    val done by rememberUpdatedState(onDone)
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    return pointerInput(Unit) {
        detectTapGestures(
            onPress = {
                // Chosen in Settings.
                val millis = app.avefiles.data.Options.holdMillis
                // Timed with delay, so turning animations off cannot make it instant.
                val timer = scope.launch {
                    delay(millis.toLong())
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    done()
                }
                val filling = scope.launch { fill.animateTo(1f, tween(millis, easing = LinearEasing)) }
                tryAwaitRelease()
                timer.cancel()
                filling.cancel()
                scope.launch { fill.animateTo(0f, Motion.quick()) }
            },
        )
    }.semantics(mergeDescendants = true) {
        role = Role.Button
        onClick(label) {
            done()
            true
        }
    }
}

/** White at rest; red sweeps across while pressed. */
@Composable
fun HoldButton(label: String, modifier: Modifier, onDone: () -> Unit) {
    val fill = remember { Animatable(0f) }
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(Color.White)
            .drawBehind { drawRect(DeleteRed, size = Size(size.width * fill.value, size.height)) }
            // Keeps the white shape visible on light menus and sheets.
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape)
            .holdToRun(label, fill, onDone),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleMedium, color = if (fill.value > 0.5f) Color.White else Color.Black, maxLines = 1)
    }
}

/** The one look of a button that deletes: solid red, one tap. */
@Composable
fun RedButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick, modifier.heightIn(min = 52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = DeleteRed, contentColor = Color.White),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

/** The round form, for an icon among other actions. */
@Composable
fun RedCircle(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(56.dp).clip(CircleShape).background(DeleteRed).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White)
    }
}
