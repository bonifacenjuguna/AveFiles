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

/**
 * A folder as a drilled core of rock: every item is a layer, thicker the more room it takes.
 * Tap a folder's layer to dig into it.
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

    val layers = bodies.sortedByDescending { it.size }
    val total = layers.sumOf { it.size }
    val ink = MaterialTheme.colorScheme.onBackground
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
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, dockRoom().dp)) {
            items(layers, key = { it.path }) { body ->
                val share = if (total > 0) body.size.toFloat() / total else 0f
                val kind = (body.path.hashCode() and 0x7fffffff) % 3
                Row(
                    Modifier.fillMaxWidth().height((56 + 320 * share * drop.value).dp)
                        .clickable { if (body.folder) path = body.path else browse(path) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(Modifier.width(88.dp).fillMaxHeight().clipToBounds()) {
                        val step = 10.dp.toPx()
                        val line = 1.5.dp.toPx()
                        // Folders are solid rock, loose files are thin sediment.
                        if (body.folder) drawRect(ink.copy(alpha = 0.14f))
                        var y = step / 2
                        var row = 0
                        while (y < size.height) {
                            var x = if (row % 2 == 0) 0f else step / 2
                            while (x < size.width) {
                                when (kind) {
                                    0 -> drawCircle(ink, line, Offset(x, y))
                                    1 -> drawLine(ink, Offset(x, y + 3 * line), Offset(x + 3 * line, y - line), line)
                                    else -> drawLine(ink, Offset(x, y), Offset(x + step / 2, y), line)
                                }
                                x += step
                            }
                            y += step
                            row++
                        }
                        drawLine(ink, Offset(0f, 0f), Offset(size.width, 0f), 3.dp.toPx())
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        Text(body.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(bytes(body.size) + " \u00b7 " + (share * 100).toInt() + "%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
