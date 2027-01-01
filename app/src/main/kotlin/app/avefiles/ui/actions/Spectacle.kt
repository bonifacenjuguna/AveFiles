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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.ui.theme.LocalReducedMotion
import kotlin.math.*

/**
 * A black hole that reaches for what was deleted: its edge stretches into an arm, takes each file,
 * reels it in and ripples as it swallows. Flat fills only: no rings, gradients or accent colour.
 */
/** The last one played, so that the screen behind does not play it again. */
private var shownBurst = 0

@Composable
fun Swallow(trigger: Int, centre: Boolean = false) {
    if (LocalReducedMotion.current) return
    val time = remember { Animatable(1f) }
    var seen by remember { mutableIntStateOf(trigger) }
    val haptics = app.avefiles.ui.rememberHaptics()
    LaunchedEffect(trigger) {
        if (trigger != seen && trigger != shownBurst) {
            shownBurst = trigger
            seen = trigger
            time.snapTo(0f)
            time.animateTo(SNAP, tween((LENGTH * SNAP).toInt(), easing = LinearEasing))
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            time.animateTo(1f, tween((LENGTH * (1f - SNAP)).toInt(), easing = LinearEasing))
        }
    }
    val sheet = remember { Path() }
    val lip = remember { Path() }
    val body = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        if (t >= 1f) return@Canvas
        val unit = size.minDimension
        val origin = Offset(size.width / 2, size.height * if (centre) 0.5f else 0.62f)
        val dim = min(t / 0.15f, (1f - t) / 0.18f).coerceIn(0f, 1f)
        drawRect(Color.Black, alpha = 0.6f * dim)

        // Opens past its size and settles; at the end it flattens and blinks shut.
        val open = (t / 0.16f).coerceAtMost(1f) - 1f
        val shut = ((t - 0.70f) / (SNAP - 0.70f)).coerceIn(0f, 1f)
        val grow = (1f + 2.7f * open * open * open + 1.7f * open * open) * (1f - shut * shut * shut)
        fun from(i: Int) = -PI.toFloat() / 2 + i * TURN / FILES + 0.35f
        fun away(i: Int) = unit * (0.36f + 0.05f * (i % 2))
        fun progress(i: Int) = (t - 0.10f - i * 0.055f) / 0.27f
        fun smooth(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        fun between(a: Float, b: Float) = atan2(sin(a - b), cos(a - b))
        // Each swallow leaves the hole a touch bigger.
        var fed = 0f
        repeat(FILES) { fed += smooth((progress(it) - 0.85f) / 0.15f) }
        val hole = unit * (0.15f + 0.006f * fed) * grow
        // How far the arm toward file i is out: quick to reach, slower to reel back.
        fun arm(i: Int): Float {
            val p = progress(i)
            return if (p <= 0f || p >= 1f) 0f else if (p < 0.4f) smooth(p / 0.4f) else 1f - smooth((p - 0.4f) / 0.6f)
        }
        fun edge(angle: Float): Float {
            var wave = 1f
            repeat(FILES) { i ->
                val age = (t - (0.10f + i * 0.055f + 0.27f)) / 0.14f
                if (age > 0f && age < 1f) for (side in -1..1 step 2) {
                    // A ripple runs round the edge from where the file went in.
                    val near = between(between(angle, from(i)), side * age * PI.toFloat()) / 0.35f
                    wave += 0.09f * (1f - age) * exp(-near * near)
                }
            }
            var radius = hole * wave
            repeat(FILES) { i ->
                val out = arm(i)
                if (out > 0f) {
                    val near = between(angle, from(i)) / (0.13f + 0.25f * (1f - out))
                    radius += max(0f, away(i) - hole) * out * exp(-near * near)
                }
            }
            return radius
        }

        if (hole > 2f) {
            // The white lip sits a little lower than the black, which gives the hole its depth.
            fun trace(path: Path, extra: Float, drop: Float) {
                path.reset()
                repeat(EDGE) { n ->
                    val angle = n * TURN / EDGE
                    val r = edge(angle) + extra
                    val x = origin.x + cos(angle) * r
                    val y = origin.y + sin(angle) * r + drop
                    if (n == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
            val thick = 3.dp.toPx()
            trace(lip, thick, 2.dp.toPx())
            trace(body, 0f, 0f)
            fun hands(extra: Float, colour: Color) = repeat(FILES) { i ->
                val out = arm(i)
                if (out > 0f) drawCircle(colour, unit * 0.022f * out + extra, origin + Offset(cos(from(i)), sin(from(i))) * edge(from(i)))
            }
            val squash = sin(shut * PI.toFloat())
            scale(1f + 0.6f * squash, 1f - 0.7f * squash, origin) {
                drawPath(lip, Color.White)
                hands(thick, Color.White)
                drawPath(body, Color.Black)
                hands(0f, Color.Black)
            }
        }

        // Pages, pictures and songs wait where they are, then ride the arm in and tumble under.
        repeat(FILES) { i ->
            val q = smooth((progress(i) - 0.4f) / 0.6f)
            val seenAt = ((t - i * 0.008f) / 0.08f).coerceIn(0f, 1f) * (1f - smooth((q - 0.75f) / 0.25f))
            if (seenAt <= 0f) return@repeat
            val here = origin + Offset(cos(from(i)), sin(from(i))) * (away(i) * (1f - q))
            rotate(q * if (i % 2 == 0) 120f else -120f, here) {
                card(sheet, here, unit * 0.095f * (1f - q * 0.8f), i % 3, Color.White, Color.Black, seenAt)
            }
        }

        // After the blink, one drop for each file flicks out and fades.
        val burst = ((t - SNAP) / (1f - SNAP)).coerceIn(0f, 1f)
        if (t >= SNAP) {
            val ease = 1f - (1f - burst) * (1f - burst) * (1f - burst)
            repeat(FILES) { i ->
                drawCircle(Color.White, unit * 0.016f * (1f - burst), origin + Offset(cos(from(i)), sin(from(i))) * (unit * 0.2f * ease))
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

private const val LENGTH = 1900
private const val SNAP = 0.82f
private const val FILES = 7
private const val EDGE = 180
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
