package app.avefiles.ui.actions

import app.avefiles.ui.IconAct

import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.ui.theme.LocalReducedMotion
import kotlin.math.*

/** A round black hole opens, takes a few files in and snaps shut, when items are deleted. */
@Composable
fun Swallow(trigger: Int, centre: Boolean = false) {
    if (LocalReducedMotion.current) return
    val time = remember { Animatable(1f) }
    var seen by remember { mutableIntStateOf(trigger) }
    LaunchedEffect(trigger) {
        if (trigger != seen) {
            seen = trigger
            time.snapTo(0f)
            time.animateTo(1f, tween(1100, easing = LinearEasing))
        }
    }
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        if (t >= 1f) return@Canvas
        val origin = Offset(size.width / 2, size.height * if (centre) 0.5f else 0.75f)
        // Opens a touch past its size and settles; at the end it falls shut, faster and faster.
        val open = (t / 0.28f).coerceAtMost(1f) - 1f
        val shut = ((t - 0.74f) / 0.26f).coerceIn(0f, 1f)
        val grow = (1f + 2.4f * open * open * open + 1.4f * open * open) * (1f - shut * shut * shut)
        val hole = size.minDimension * 0.24f * grow
        if (hole <= 0f) return@Canvas
        drawCircle(Color.Black, hole, origin)
        // The thin rim keeps the edge visible on AMOLED Black.
        drawCircle(ink, hole, origin, style = Stroke(2.5.dp.toPx()))
        val wide = size.minDimension * 0.085f
        val tall = wide * 1.25f
        repeat(6) { i ->
            val p = (t - 0.10f - i * 0.04f) / 0.44f
            if (p <= 0f || p >= 1f) return@repeat
            // Slow at first, then pulled hard along a spiral.
            val far = size.minDimension * 0.44f * (1f - p * p)
            val angle = i * PI.toFloat() / 3 + p * p * 3.6f
            val at = origin + Offset(cos(angle), sin(angle)) * far
            rotate(angle * 180f / PI.toFloat() + p * 200f, at) {
                scale(1f - p * 0.85f, at) {
                    // A sheet of paper with its corner cut off.
                    val left = at.x - wide / 2
                    val top = at.y - tall / 2
                    val sheet = Path().apply {
                        moveTo(left, top)
                        lineTo(left + wide * 0.62f, top)
                        lineTo(left + wide, top + wide * 0.38f)
                        lineTo(left + wide, top + tall)
                        lineTo(left, top + tall)
                        close()
                    }
                    drawPath(sheet, ink, alpha = (p * 5f).coerceAtMost(1f))
                }
            }
        }
    }
}

@Composable
fun ClashDialog(model: AveFilesViewModel) {
    val where = model.clash ?: return
    AlertDialog(
        onDismissRequest = model::dismissClash,
        title = { Text(stringResource(R.string.clash_title)) },
        text = { Text(stringResource(R.string.clash_body)) },
        confirmButton = { IconAct({ model.drop(where, false) }, label = stringResource(R.string.keep_both)) },
        dismissButton = { IconAct({ model.drop(where, true) }, label = stringResource(R.string.skip)) },
    )
}
