package com.aveonix.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.aveonix.app.data.ThemeMode
import kotlin.math.hypot
import kotlin.math.max

/**
 * Holds a picture of the old theme over the new one and cuts it away from where the finger was:
 * a sunrise for Light, a moonrise for Dark, lights out for Black.
 */
@Composable
fun ThemeReveal(mode: ThemeMode, content: @Composable (ThemeMode) -> Unit) {
    var shown by remember { mutableStateOf(mode) }
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    var tap by remember { mutableStateOf<Offset?>(null) }
    val progress = remember { Animatable(0f) }
    val layer = rememberGraphicsLayer()
    val reduced = LocalReducedMotion.current

    LaunchedEffect(mode) {
        if (mode != shown) {
            old = if (reduced) null else runCatching { layer.toImageBitmap() }.getOrNull()
            progress.snapTo(0f)
            shown = mode
            if (old != null) progress.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
        }
        old = null
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.firstOrNull { it.pressed }?.let { tap = it.position }
                    }
                }
            }
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
                val picture = old ?: return@drawWithContent
                val from = tap ?: center
                val far = hypot(max(from.x, size.width - from.x), max(from.y, size.height - from.y))
                when (shown) {
                    ThemeMode.LIGHT -> sunrise(picture, from, far * progress.value, progress.value)
                    ThemeMode.DARK -> moonrise(picture, from, far * progress.value, progress.value)
                    ThemeMode.BLACK -> lightsOut(picture, from, far * (1f - progress.value), progress.value)
                }
            },
    ) { content(shown) }
}

private fun circle(at: Offset, radius: Float) = Path().apply { addOval(Rect(at, radius)) }

private fun DrawScope.sunrise(old: ImageBitmap, from: Offset, radius: Float, p: Float) {
    clipPath(circle(from, radius), ClipOp.Difference) { drawImage(old) }
    val fade = 1f - p
    drawCircle(Color(0xFFFFB547), radius, from, alpha = fade * 0.25f, style = Stroke(36.dp.toPx()))
    drawCircle(Color(0xFFFFD58A), radius, from, alpha = fade * 0.8f, style = Stroke(6.dp.toPx()))
}

private fun DrawScope.moonrise(old: ImageBitmap, from: Offset, radius: Float, p: Float) {
    val disc = circle(from, radius)
    clipPath(disc, ClipOp.Difference) { drawImage(old) }
    // The crescent is the sliver of the disc that leads toward the middle of the screen.
    val toward = center - from
    val step = toward / toward.getDistance().coerceAtLeast(1f) * 28.dp.toPx()
    val crescent = Path.combine(PathOperation.Difference, disc, circle(from - step, radius))
    drawPath(crescent, Color(0xFFC9D4FF), alpha = (1f - p) * 0.7f)
}

private fun DrawScope.lightsOut(old: ImageBitmap, from: Offset, radius: Float, p: Float) {
    clipPath(circle(from, radius)) { drawImage(old) }
    drawCircle(Color.Black, radius, from, alpha = 0.5f * (1f - p), style = Stroke(24.dp.toPx()))
    // One last glint as the light goes.
    if (p > 0.7f) {
        val glint = 1f - kotlin.math.abs((p - 0.85f) / 0.15f)
        drawCircle(Color.White, 10.dp.toPx() * glint, from, alpha = glint.coerceIn(0f, 1f))
    }
}
