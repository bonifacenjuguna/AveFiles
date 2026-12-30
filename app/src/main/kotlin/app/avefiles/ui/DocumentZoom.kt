package app.avefiles.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs

private const val MOST = 5f

private fun held(to: Offset, size: IntSize, at: Float): Offset {
    val x = size.width * (at - 1f) / 2f
    val y = size.height * (at - 1f) / 2f
    return Offset(to.x.coerceIn(-x, x), to.y.coerceIn(-y, y))
}

/**
 * Pinch or double-tap to zoom a page or a list of pages. [scrolls] is true when the content scrolls
 * up and down by itself: it keeps doing so while zoomed. Without it, a sideways swipe at the edge of
 * a zoomed page is left to the pager. A new [key] starts unzoomed.
 */
@Composable
internal fun Modifier.documentZoom(key: Any?, scrolls: Boolean = true, onTap: () -> Unit = {}): Modifier {
    var zoom by remember(key) { mutableFloatStateOf(1f) }
    var shift by remember(key) { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val tap by rememberUpdatedState(onTap)
    // What the list cannot scroll at its first and last page moves the zoomed view instead.
    val ends = remember(key) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (zoom <= 1f) return Offset.Zero
                val moved = held(shift + Offset(0f, available.y * zoom), box, zoom)
                val used = (moved.y - shift.y) / zoom
                shift = moved
                return Offset(0f, used)
            }
        }
    }
    return this
        .clipToBounds()
        .pointerInput(key) {
            detectTapGestures(
                onTap = { tap() },
                onDoubleTap = { at ->
                    box = size
                    val next = if (zoom > 1f) 1f else 2.5f
                    val from = at - Offset(size.width / 2f, size.height / 2f)
                    shift = held(from * (1f - next), size, next)
                    zoom = next
                },
            )
        }
        .pointerInput(key, scrolls) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                box = size
                var pinched = false
                var sideways: Boolean? = null
                var travelled = Offset.Zero
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } > 1) pinched = true
                    val pan = event.calculatePan()
                    travelled += pan
                    if (sideways == null && travelled.getDistance() > viewConfiguration.touchSlop) {
                        sideways = abs(travelled.x) > abs(travelled.y)
                    }
                    var take = false
                    if (pinched) {
                        val next = (zoom * event.calculateZoom()).coerceIn(1f, MOST)
                        val centre = event.calculateCentroid()
                        val from = if (centre == Offset.Unspecified) Offset.Zero else centre - Offset(size.width / 2f, size.height / 2f)
                        shift = held((shift - from) * (next / zoom) + from + pan, size, next)
                        zoom = next
                        take = true
                    } else if (zoom > 1f && sideways != null) {
                        if (scrolls && sideways == false) {
                            // The list takes the up and down part, with its usual fling.
                            shift = held(shift + Offset(pan.x, 0f), size, zoom)
                        } else {
                            val moved = held(shift + pan, size, zoom)
                            take = scrolls || moved.x != shift.x || sideways == false
                            shift = moved
                        }
                    }
                    if (take) event.changes.forEach { if (it.positionChanged()) it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
        .nestedScroll(ends)
        .graphicsLayer {
            scaleX = zoom
            scaleY = zoom
            translationX = shift.x
            translationY = shift.y
        }
}
