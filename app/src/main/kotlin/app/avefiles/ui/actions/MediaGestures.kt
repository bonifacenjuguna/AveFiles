package app.avefiles.ui.actions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.Motion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.graphics.Shadow
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/*
 * Shared by the audio player, and meant for the video player too.
 * Video: left half of onVertical = brightness, right half = volume,
 * both shown by one LevelPill in the middle. Double tap = 10 seconds.
 */
fun Modifier.mediaGestures(
    onSide: (next: Boolean) -> Unit,
    onVertical: (change: Float, leftHalf: Boolean) -> Unit,
    onDoubleTap: (forward: Boolean) -> Unit,
) = pointerInput(Unit) {
    var last = 0L
    var side = false
    detectTapGestures(onTap = {
        val now = android.os.SystemClock.uptimeMillis()
        val forward = it.x > size.width / 2
        if (now - last < 600 && forward == side) onDoubleTap(forward)
        last = now
        side = forward
    })
}.pointerInput(Unit) {
    var x = 0f
    var y = 0f
    var left = false
    var side = false
    detectDragGestures(
        onDragStart = { x = 0f; y = 0f; left = it.x < size.width / 2; side = it.x < size.width * 0.4f || it.x > size.width * 0.6f },
        onDragEnd = { if (abs(x) > abs(y) && abs(x) > size.width / 5) onSide(x < 0) },
    ) { change, drag ->
        change.consume()
        x += drag.x
        y += drag.y
        if (side && abs(y) > 11.dp.toPx() && abs(y) > abs(x) * 1.15f) onVertical(-drag.y / size.height * 1.0f, left)
    }
}

val VolumeBlue = Color(0xFF0A6CFF)
val BrightnessYellow = Color(0xFFFFC629)
private val BoostGreen = Color(0xFF22C55E)

/**
 * The one level pill, for light and volume alike. [level] is a percentage: light ends at 100,
 * volume at [most]. Fill, number and colour all follow one animated value, so they cannot drift apart.
 */
@Composable
fun LevelPill(visible: Boolean, level: Float, most: Float, light: Boolean, modifier: Modifier) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
        val full = if (light) 100f else most
        val fraction by animateFloatAsState((level / full).coerceIn(0f, 1f), Motion.quick(), label = "level")
        val percent = (fraction * full).roundToInt()
        val boosted = !light && percent > 100
        val color by animateColorAsState(
            if (light) BrightnessYellow else if (boosted) BoostGreen else VolumeBlue, Motion.quick(), label = "colour",
        )
        // A fixed width, so the pill stays put while the reading grows from 9% to 200%.
        Column(Modifier.width(88.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                app.avefiles.Words.percent(percent), color = Color.White, maxLines = 1, softWrap = false,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontFeatureSettings = "tnum",
                    shadow = Shadow(if (boosted) BoostGreen else Color.Black, blurRadius = 16f),
                ),
            )
            // The same dark track over video and artwork, in every theme.
            Box(Modifier.size(46.dp, 170.dp).clip(RoundedCornerShape(23.dp)).background(Color.Black.copy(alpha = 0.45f)), Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(fraction).background(color))
                Crossfade(light, Modifier.padding(bottom = 14.dp), Motion.fade(), label = "icon") { sun ->
                    Icon(if (sun) Glyphs.Sun else Glyphs.Volume, null, Modifier.size(24.dp), tint = if (sun && fraction > 0.2f) Color.Black else Color.White)
                }
            }
        }
    }
}
