package app.avefiles.ui.actions

import app.avefiles.ui.IconAct

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.ui.theme.LocalReducedMotion
import kotlin.math.*

/**
 * A black hole tears open, pulls files in along spirals, collapses and sends out one shockwave.
 * Flat strokes and fills only: no gradients and no accent colour.
 */
@Composable
fun Swallow(trigger: Int, centre: Boolean = false) {
    if (LocalReducedMotion.current) return
    val time = remember { Animatable(1f) }
    var seen by remember { mutableIntStateOf(trigger) }
    val haptics = app.avefiles.ui.rememberHaptics()
    LaunchedEffect(trigger) {
        if (trigger != seen) {
            seen = trigger
            time.snapTo(0f)
            time.animateTo(SNAP, tween((LENGTH * SNAP).toInt(), easing = LinearEasing))
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            time.animateTo(1f, tween((LENGTH * (1f - SNAP)).toInt(), easing = LinearEasing))
        }
    }
    // The same dust every time, made once.
    val dust = remember {
        val random = kotlin.random.Random(7)
        List(150) { Grain(random.nextFloat() * TURN, random.nextFloat(), 0.5f + random.nextFloat() * 0.5f) }
    }
    val sheet = remember { Path() }
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surface
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        if (t >= 1f) return@Canvas
        val unit = size.minDimension
        val origin = Offset(size.width / 2, size.height * if (centre) 0.5f else 0.64f)
        // Opens past its size and settles; then draws a breath and falls in on itself.
        val open = (t / 0.22f).coerceAtMost(1f) - 1f
        val shut = ((t - 0.72f) / (SNAP - 0.72f)).coerceIn(0f, 1f)
        val breath = 1f + 0.12f * sin(shut * PI.toFloat()) * (1f - shut)
        val grow = (1f + 2.7f * open * open * open + 1.7f * open * open) * breath * (1f - shut * shut * shut)
        val hole = unit * 0.2f * grow

        // The page dims so the hole has depth, and lights again after the snap.
        val dim = min(t / 0.18f, (1f - t) / 0.2f).coerceIn(0f, 1f)
        drawRect(Color.Black, alpha = 0.6f * dim)

        if (hole > 1f) {
            // A tilted ring of dust, faster near the middle. The far half goes behind the hole.
            fun ring(front: Boolean) = rotate(-14f, origin) {
                dust.forEach { grain ->
                    val orbit = hole * (1.25f + grain.far * 1.25f)
                    val angle = grain.angle + t * 11f / (0.35f + grain.far)
                    if ((sin(angle) > 0f) != front) return@forEach
                    val sweep = 0.34f - grain.far * 0.18f
                    val from = origin + Offset(cos(angle - sweep) * orbit, sin(angle - sweep) * orbit * TILT)
                    val to = origin + Offset(cos(angle) * orbit, sin(angle) * orbit * TILT)
                    drawLine(
                        Color.White, from, to, (2.6f - grain.far * 1.6f).dp.toPx(), StrokeCap.Round,
                        alpha = (grain.light * (1f - grain.far * 0.6f) * dim).coerceIn(0f, 1f),
                    )
                }
            }
            ring(false)
            // Light bent over the top and under the foot of the hole.
            for (k in 0..2) {
                val r = hole * (1.08f + k * 0.09f)
                val box = androidx.compose.ui.geometry.Size(r * 2, r * 2)
                val corner = origin - Offset(r, r)
                val line = Stroke((3f - k).dp.toPx(), cap = StrokeCap.Round)
                drawArc(Color.White, 196f + k * 6f, 148f - k * 12f, false, corner, box, 0.9f - k * 0.28f, line)
                drawArc(Color.White, 35f + k * 8f, 110f - k * 16f, false, corner, box, 0.45f - k * 0.13f, line)
            }
            drawCircle(Color.Black, hole, origin)
            drawCircle(Color.White, hole, origin, alpha = 0.9f, style = Stroke(1.5.dp.toPx()))
            ring(true)
        }

        // Pages, pictures and songs: slow at first, then stretched thin as they are pulled under.
        val wide = unit * 0.11f
        repeat(FILES) { i ->
            val p = (t - 0.08f - i * 0.032f) / 0.36f
            if (p <= 0f || p >= 1f) return@repeat
            fun at(q: Float): Offset {
                val far = unit * (0.62f + (i % 3) * 0.07f) * (1f - q * q)
                val angle = i * 2.4f + q * q * 4.2f
                return origin + Offset(cos(angle), sin(angle)) * far
            }
            val here = at(p)
            val seenAt = (p * 6f).coerceAtMost(1f) * ((1f - p) * 4f).coerceAtMost(1f)
            // A short wake behind each file.
            for (k in 1..6) {
                val a = at((p - k * 0.025f).coerceAtLeast(0f))
                val b = at((p - (k - 1) * 0.025f).coerceAtLeast(0f))
                drawLine(Color.White, a, b, (3.2f - k * 0.45f).dp.toPx(), StrokeCap.Round, alpha = seenAt * (0.4f - k * 0.055f))
            }
            val toward = atan2(origin.y - here.y, origin.x - here.x) * 180f / PI.toFloat()
            val pull = p * p
            // Stretched along the line to the hole, squeezed across it.
            withTransform({
                rotate(toward, here)
                scale((1f + pull * 1.3f) * (1f - pull * 0.6f), (1f - pull * 0.75f) * (1f - p * 0.35f), here)
                rotate(-toward + (i - FILES / 2) * 9f + p * 240f, here)
            }) {
                card(sheet, here, wide, i % 3, ink, paper, seenAt)
            }
        }

        // The snap: a bright point, a ring racing outward and a few sparks.
        val burst = ((t - SNAP) / (1f - SNAP)).coerceIn(0f, 1f)
        if (t >= SNAP && burst < 1f) {
            val ease = 1f - (1f - burst) * (1f - burst) * (1f - burst)
            val fade = 1f - burst
            drawCircle(ink, unit * 0.05f * fade * fade, origin)
            drawCircle(ink, unit * 0.75f * ease, origin, alpha = fade * 0.8f, style = Stroke((5f * fade + 0.5f).dp.toPx()))
            drawCircle(ink, unit * 0.5f * ease, origin, alpha = fade * 0.4f, style = Stroke(1.dp.toPx()))
            repeat(18) { i ->
                val angle = i * TURN / 18 + (i % 2) * 0.15f
                val way = Offset(cos(angle), sin(angle))
                val end = unit * (0.3f + (i % 3) * 0.09f) * ease
                drawLine(ink, origin + way * (end * (0.55f + burst * 0.45f)), origin + way * end, 2.dp.toPx(), StrokeCap.Round, alpha = fade)
            }
        }
    }
}

/** A file with its corner cut off, marked as text, picture or music. */
private fun DrawScope.card(sheet: Path, at: Offset, wide: Float, kind: Int, ink: Color, paper: Color, alpha: Float) {
    val tall = wide * 1.28f
    val left = at.x - wide / 2
    val top = at.y - tall / 2
    sheet.reset()
    sheet.moveTo(left, top)
    sheet.lineTo(left + wide * 0.64f, top)
    sheet.lineTo(left + wide, top + wide * 0.36f)
    sheet.lineTo(left + wide, top + tall)
    sheet.lineTo(left, top + tall)
    sheet.close()
    drawPath(sheet, ink, alpha)
    // An outline in the page's colour keeps files apart from the dust behind them.
    drawPath(sheet, paper, alpha, Stroke(1.dp.toPx()))
    fun spot(x: Float, y: Float) = Offset(left + wide * x, top + tall * y)
    val line = wide * 0.08f
    when (kind) {
        0 -> for (row in 0..2) drawLine(paper, spot(0.2f, 0.46f + row * 0.16f), spot(if (row == 2) 0.58f else 0.8f, 0.46f + row * 0.16f), line, StrokeCap.Round, alpha = alpha)
        1 -> {
            drawCircle(paper, wide * 0.09f, spot(0.3f, 0.42f), alpha)
            drawLine(paper, spot(0.18f, 0.8f), spot(0.46f, 0.57f), line, StrokeCap.Round, alpha = alpha)
            drawLine(paper, spot(0.46f, 0.57f), spot(0.62f, 0.72f), line, StrokeCap.Round, alpha = alpha)
            drawLine(paper, spot(0.62f, 0.72f), spot(0.84f, 0.55f), line, StrokeCap.Round, alpha = alpha)
        }
        else -> {
            drawCircle(paper, wide * 0.12f, spot(0.4f, 0.74f), alpha)
            drawLine(paper, spot(0.52f, 0.74f), spot(0.52f, 0.42f), line, StrokeCap.Round, alpha = alpha)
            drawLine(paper, spot(0.52f, 0.42f), spot(0.72f, 0.49f), line, StrokeCap.Round, alpha = alpha)
        }
    }
}

private class Grain(val angle: Float, val far: Float, val light: Float)

private const val LENGTH = 1900
private const val SNAP = 0.8f
private const val TILT = 0.3f
private const val FILES = 11
private const val TURN = (2 * PI).toFloat()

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
