package app.avefiles.ui.actions

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avefiles.Busy
import app.avefiles.OpKind
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.screens.Circle
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A copy, move or delete in progress. Deleting opens a black hole; the others show a small panel. */
@Composable
fun BusyView(busy: Busy, paused: Boolean, onPause: () -> Unit, onCancel: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val percent = Words.percent((busy.fraction * 100).roundToInt())
    if (busy.kind == OpKind.DELETE) {
        Column(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.88f)).pointerInput(Unit) { detectTapGestures { } },
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            BlackHole()
            Text(stringResource(R.string.busy_delete), style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(percent, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = Color.White.copy(alpha = 0.7f))
            Text(stringResource(R.string.keep_open), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.5f))
            Spacer(Modifier.height(28.dp))
            Circle(Glyphs.Close, stringResource(R.string.action_cancel), on = false) { onCancel() }
        }
        return
    }
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Surface(
            Modifier.padding(horizontal = 40.dp).widthIn(max = 360.dp).fillMaxWidth(),
            shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 12.dp,
        ) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp), Alignment.Center) {
                    CircularProgressIndicator(
                        { busy.fraction.coerceIn(0f, 1f) }, Modifier.fillMaxSize(), strokeWidth = 3.dp,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    )
                    Text(percent, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(stringResource(if (busy.kind == OpKind.COPY) R.string.busy_copy else R.string.busy_move), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(stringResource(if (paused) R.string.tr_paused else R.string.keep_open), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
                Circle(Glyphs.Pause.takeUnless { paused } ?: Glyphs.Play, stringResource(if (paused) R.string.resume else R.string.pause), on = false, size = 44) { onPause() }
                Spacer(Modifier.width(6.dp))
                Circle(Glyphs.Close, stringResource(R.string.action_cancel), size = 44) { onCancel() }
            }
        }
    }
}

/** A hole that opens, with a tilted disc of dust turning round it and streaks falling in. */
@Composable
private fun BlackHole() {
    val still = LocalReducedMotion.current
    val open = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, Motion.smooth()) }
    val turn = if (still) 0f else rememberInfiniteTransition(label = "hole").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "turn",
    ).value
    Canvas(Modifier.size(280.dp)) {
        val grown = open.value
        if (grown <= 0f) return@Canvas
        val core = size.minDimension * 0.19f * grown
        // Falling matter: each streak speeds up and curls as it nears the edge.
        repeat(30) {
            val seed = (it * 0.618034f) % 1f
            val t = (turn + seed) % 1f
            fun at(u: Float): Offset {
                val angle = it * 2.4f + u * u * 2.6f
                val far = core + (size.minDimension * 0.5f - core) * (1f - u * u)
                return center + Offset(cos(angle), sin(angle)) * far
            }
            drawLine(Color.White, at((t - 0.07f).coerceAtLeast(0f)), at(t), (1f + 2f * (1f - t)).dp.toPx(), StrokeCap.Round, alpha = 0.6f * t * grown)
        }
        rotate(-16f) {
            dust(core, turn, grown, back = true)
            drawCircle(Color.Black, core)
            drawCircle(Color.White, core + 2.dp.toPx(), style = Stroke(2.5.dp.toPx()), alpha = grown)
            drawCircle(Color.White, core + 8.dp.toPx(), style = Stroke(1.dp.toPx()), alpha = 0.3f * grown)
            dust(core, turn, grown, back = false)
        }
    }
}

/** Half of each ring of dust: the far half goes behind the hole, the near half in front of it. */
private fun DrawScope.dust(core: Float, turn: Float, grown: Float, back: Boolean) {
    if (core <= 0f) return
    listOf(1.45f, 1.75f, 2.1f).forEachIndexed { i, scale ->
        val wide = core * scale
        val tall = wide * 0.3f
        val dash = floatArrayOf((26 - i * 6).dp.toPx(), (10 + i * 4).dp.toPx())
        // The phase moves a whole number of dashes each turn, so the loop has no jump.
        val phase = -turn * (dash[0] + dash[1]) * (6 - i * 2)
        drawArc(
            Color.White, if (back) 180f else 0f, 180f, false,
            Offset(center.x - wide, center.y - tall), Size(wide * 2, tall * 2), alpha = (0.95f - i * 0.28f) * grown,
            style = Stroke((4 - i).dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(dash, phase)),
        )
    }
}
