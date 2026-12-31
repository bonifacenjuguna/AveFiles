package app.avefiles.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.Body
import app.avefiles.core.Format
import app.avefiles.core.Orbit
import app.avefiles.ui.Pick
import app.avefiles.ui.WordButton
import app.avefiles.ui.actions.dockRoom
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.Motion
import java.io.File
import java.text.NumberFormat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.PaddingValues

import kotlin.math.sqrt

private const val STARS = 900

/**
 * A folder as a spiral galaxy: every item is a stretch of the arms, as long as the room it takes,
 * the biggest at the core. Drag to spin, tap stars to pick, tap again to fly in.
 */
@Composable
internal fun OrbitScreen(model: AveFilesViewModel, close: () -> Unit) {
    val volumes = model.volumes
    val first = volumes.firstOrNull { !it.removable } ?: volumes.firstOrNull()
    var path by rememberSaveable { mutableStateOf(first?.path.orEmpty()) }
    val root = volumes.firstOrNull { path == it.path || path.startsWith(it.path + "/") } ?: first ?: return close()
    if (path != root.path && !path.startsWith(root.path + "/")) path = root.path

    val orbit = remember(model.revision) { Orbit() }
    var bodies by remember(path) { mutableStateOf(emptyList<Body>()) }
    var measuring by remember(path) { mutableStateOf(true) }
    LaunchedEffect(path, orbit) {
        measuring = true
        val result = withContext(Dispatchers.IO) {
            val job = coroutineContext[Job]!!
            orbit.look(File(path), { !job.isActive }) { if (job.isActive) bodies = it }
        }
        bodies = result
        measuring = false
    }
    val reduced = LocalReducedMotion.current
    val drop = remember(path) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(path) { drop.animateTo(1f, tween(500, easing = FastOutSlowInEasing)) }
    fun up() { if (path != root.path) path = File(path).parent ?: root.path else close() }
    fun browse(folder: String) { close(); model.goTo(folder) }
    BackHandler { up() }
    fun bytes(value: Long) = Format.size(value, Words.locale())
    fun volumeName(usb: Boolean, removable: Boolean) =
        if (usb) R.string.otg_drive else if (removable) R.string.storage_removable else R.string.storage_internal

    val things = bodies.filter { it.size > 0 }.sortedByDescending { it.size }
    val total = things.sumOf { it.size }
    // Which item each star belongs to, counting outwards from the core.
    val owner = remember(things) {
        var i = 0
        var sum = things.firstOrNull()?.size ?: 0L
        IntArray(if (total > 0) STARS else 0) { n ->
            while (i < things.lastIndex && (n + 0.5) / STARS * total > sum) sum += things[++i].size
            i
        }
    }
    var chosen by remember(path) { mutableStateOf<String?>(null) }
    var spin by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reduced) {
        var last = 0L
        while (!reduced) withFrameNanos { now ->
            if (last != 0L) spin += (now - last) / 1e9f * 0.08f
            last = now
        }
    }
    fun pick(body: Body) {
        if (chosen != body.path) chosen = body.path else if (body.folder) path = body.path else browse(path)
    }
    fun place(n: Int, width: Float, height: Float): Offset {
        val far = sqrt((n + 0.5f) / STARS)
        // Two arms, with a fixed scatter so that they look like dust and not like wire.
        val angle = far * 9f + (n % 2) * PI.toFloat() + sin(n * 12.9f) * 0.35f + spin
        val reach = (far + sin(n * 78.2f) * 0.05f) * width * 0.47f
        return Offset(width / 2 + cos(angle) * reach, height / 2 + sin(angle) * reach * 0.62f)
    }
    val tap by rememberUpdatedState { at: Offset, width: Float, height: Float, slack: Float ->
        val wide = minOf(width, height / 0.66f)
        val shift = Offset((width - wide) / 2, 0f)
        val near = owner.indices.minByOrNull { (place(it, wide, height) + shift - at).getDistanceSquared() }
        if (near != null && (place(near, wide, height) + shift - at).getDistance() <= slack) pick(things[owner[near]])
        else if (chosen != null) chosen = null else if (path != root.path) up()
        Unit
    }
    val ink = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.orbit_title), ::up, back = true) {
            WordButton({ browse(path) }, Glyphs.Folder, stringResource(R.string.orbit_open), words = false)
        }
        if (volumes.size > 1) Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            volumes.forEach { Pick(it.path == root.path, stringResource(volumeName(it.usb, it.removable))) { path = it.path } }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(if (path == root.path) stringResource(volumeName(root.usb, root.removable)) else File(path).name, style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    measuring -> stringResource(R.string.orbit_scanning)
                    total == 0L -> stringResource(R.string.orbit_empty)
                    else -> bytes(total) + " \u00b7 " + stringResource(R.string.orbit_hint)
                },
                style = MaterialTheme.typography.bodySmall, color = muted,
            )
        }
        Canvas(
            Modifier.fillMaxWidth().weight(1f).clipToBounds()
                .pointerInput(Unit) { detectTapGestures { tap(it, size.width.toFloat(), size.height.toFloat(), 24.dp.toPx()) } }
                .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); spin += drag.x / size.width * 4f } },
        ) {
            // Flying in grows the new galaxy out of its core.
            val width = minOf(size.width, size.height / 0.66f)
            val middle = Offset(size.width / 2, size.height / 2)
            owner.forEachIndexed { n, item ->
                val at = middle + (place(n, width, size.height) - Offset(width / 2, size.height / 2)) * (0.15f + 0.85f * drop.value)
                val lit = chosen == null || things[item].path == chosen
                // Neighbouring items differ in star size, so their borders can be seen.
                val radius = (if (item % 2 == 0) 2.6.dp else 1.5.dp).toPx()
                drawCircle(ink.copy(alpha = if (lit) 1f else 0.18f), if (chosen != null && lit) radius * 1.4f else radius, at)
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(0.7f), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, dockRoom().dp)) {
            items(things, key = { it.path }) { body ->
                Row(Modifier.fillMaxWidth().clickable { pick(body) }.padding(vertical = 12.dp)) {
                    Text(body.name, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.titleSmall, color = if (chosen == null || chosen == body.path) ink else muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(bytes(body.size) + " \u00b7 " + (body.size * 100 / total) + "%", style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
    }
}
