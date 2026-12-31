package app.avefiles.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import app.avefiles.ui.accentBlue
import app.avefiles.ui.actions.dockRoom
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.Motion
import java.io.File
import java.text.NumberFormat
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

/** Seven planets never touch; everything smaller joins the belt. */
private const val PLANETS = 7

/** Where a planet is now. Rings are spaced and angles spread so that the system turns as one. */
private fun place(i: Int, share: Float, size: Size, spin: Float, born: Float): Pair<Offset, Float> {
    val half = size.minDimension / 2
    val inner = half * 0.46f
    val ring = (inner + i * (half * 0.86f - inner) / (PLANETS - 1)) * born
    val angle = Math.toRadians((-90f + i * 154f + spin - (1 - born) * 120f).toDouble())
    val at = Offset(size.width / 2 + ring * cos(angle).toFloat(), size.height / 2 + ring * sin(angle).toFloat())
    return at to half * (0.055f + 0.09f * sqrt(share)) * born.coerceAtLeast(0f)
}

/**
 * Storage as a small solar system. The folder is the sun and its biggest things circle it,
 * sized by the room they take. Tap a folder to fly in, the sun to fly out, drag to spin.
 */
@Composable
internal fun OrbitScreen(model: AveFilesViewModel, close: () -> Unit) {
    val volumes = model.volumes
    val first = volumes.firstOrNull { !it.removable } ?: volumes.firstOrNull()
    var path by rememberSaveable { mutableStateOf(first?.path.orEmpty()) }
    // A pulled drive sends the view back to the phone.
    val root = volumes.firstOrNull { path == it.path || path.startsWith(it.path + "/") } ?: first ?: return close()
    if (path != root.path && !path.startsWith(root.path + "/")) path = root.path

    val orbit = remember(model.revision) { Orbit() }
    var bodies by remember(path) { mutableStateOf(emptyList<Body>()) }
    var measuring by remember(path) { mutableStateOf(true) }
    var chosen by remember(path) { mutableStateOf<Body?>(null) }
    LaunchedEffect(path, orbit) {
        measuring = true
        val result = withContext(Dispatchers.IO) {
            val job = coroutineContext[Job]!!
            orbit.look(File(path), { !job.isActive }) { if (job.isActive) bodies = it }
        }
        bodies = result
        measuring = false
    }

    fun up() {
        if (path != root.path) path = File(path).parent ?: root.path else close()
    }
    fun act(body: Body) {
        if (body.folder) path = body.path else chosen = body
    }
    fun browse(folder: String) {
        close()
        model.goTo(folder)
    }
    BackHandler { up() }

    val reduced = LocalReducedMotion.current
    val born = remember(path) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(born) { born.animateTo(1f, Motion.playful()) }
    val spin = remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(reduced, held) {
        if (reduced || held) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) withFrameMillis {
            spin.floatValue += (it - last) * 0.004f
            last = it
        }
    }

    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val blue = accentBlue()
    val total = bodies.sumOf { it.size }
    val planets = bodies.take(PLANETS).filter { it.size > 0 }
    val rest = bodies.size - planets.size
    val percent = remember { NumberFormat.getPercentInstance(Words.locale()) }
    fun bytes(value: Long) = Format.size(value, Words.locale())
    fun volumeName(usb: Boolean, removable: Boolean) =
        if (usb) R.string.otg_drive else if (removable) R.string.storage_removable else R.string.storage_internal
    val title = if (path == root.path) stringResource(volumeName(root.usb, root.removable)) else File(path).name

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(stringResource(R.string.orbit_title), ::up, back = true) {
            WordButton({ browse(path) }, Glyphs.Folder, stringResource(R.string.orbit_open), words = false)
        }
        if (volumes.size > 1) Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            volumes.forEach { Pick(it.path == root.path, stringResource(volumeName(it.usb, it.removable))) { path = it.path } }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val side = minOf(maxWidth, maxHeight * 0.6f, 440.dp)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                val tap by rememberUpdatedState { at: Offset, size: Size, slack: Float ->
                    val largest = planets.firstOrNull()?.size?.toFloat() ?: 1f
                    val hit = planets.withIndex().map { (i, body) ->
                        val (centre, radius) = place(i, body.size / largest, size, spin.floatValue, born.value)
                        Triple(body, (centre - at).getDistance(), maxOf(radius, slack))
                    }.filter { it.second <= it.third }.minByOrNull { it.second }
                    if (hit != null) act(hit.first)
                    else if ((at - Offset(size.width / 2, size.height / 2)).getDistance() <= size.minDimension * 0.15f && path != root.path) up()
                    Unit
                }
                Box(Modifier.size(side), Alignment.Center) {
                    Canvas(
                        Modifier.fillMaxSize()
                            .pointerInput(Unit) { detectTapGestures { tap(it, Size(size.width.toFloat(), size.height.toFloat()), 24.dp.toPx()) } }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { held = true },
                                    onDragEnd = { held = false },
                                    onDragCancel = { held = false },
                                ) { change, _ ->
                                    change.consume()
                                    fun angle(p: Offset) = Math.toDegrees(atan2(p.y - size.height / 2f, p.x - size.width / 2f).toDouble()).toFloat()
                                    // The short way round, also across the half-turn seam.
                                    val turn = (angle(change.position) - angle(change.previousPosition) + 540f) % 360f - 180f
                                    spin.floatValue += turn
                                }
                            },
                    ) {
                        val half = size.minDimension / 2
                        val centre = Offset(size.width / 2, size.height / 2)
                        val largest = planets.firstOrNull()?.size?.toFloat() ?: 1f
                        // The belt: one speck for each smaller thing, as far as they fit.
                        repeat(rest.coerceAtMost(90)) { n ->
                            val angle = Math.toRadians((n * 137.508f + spin.floatValue * 0.5f).toDouble())
                            val far = half * (0.955f + (n % 3) * 0.018f) * born.value
                            drawCircle(colors.onSurfaceVariant.copy(alpha = 0.6f), 1.6.dp.toPx(), centre + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * far)
                        }
                        planets.forEachIndexed { i, body ->
                            val (at, radius) = place(i, body.size / largest, size, spin.floatValue, born.value)
                            val ring = (at - centre).getDistance()
                            val ink = if (body == chosen) blue else colors.onBackground
                            drawCircle(colors.outlineVariant, ring, centre, style = Stroke(1.dp.toPx()))
                            // A short trail behind each planet.
                            val angle = Math.toDegrees(atan2(at.y - centre.y, at.x - centre.x).toDouble()).toFloat()
                            drawArc(
                                ink.copy(alpha = 0.35f), angle - 34f, 34f, false, centre - Offset(ring, ring), Size(ring * 2, ring * 2),
                                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
                            )
                            drawCircle(colors.background, radius, at)
                            // Folders are solid worlds; files are hollow ones.
                            if (body.folder) drawCircle(ink, radius, at)
                            else drawCircle(ink, radius - 1.5.dp.toPx(), at, style = Stroke(3.dp.toPx()))
                        }
                    }
                    Column(
                        Modifier.size(side * 0.3f).background(colors.background, CircleShape).border(3.dp, blue, CircleShape).padding(8.dp),
                        Arrangement.Center, Alignment.CenterHorizontally,
                    ) {
                        Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        Text(bytes(total), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    }
                }
                if (measuring) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                val file = chosen
                if (file != null) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, color = blue)
                        Text(bytes(file.size), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    WordButton({ browse(path) }, Glyphs.Folder, stringResource(R.string.orbit_open))
                } else Text(
                    stringResource(if (measuring) R.string.orbit_scanning else if (bodies.isEmpty()) R.string.orbit_empty else R.string.orbit_hint),
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                )
                // The same things as a list, for exact figures and for screen readers.
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = dockRoom().dp)) {
                    items(bodies, key = { it.path }) { body ->
                        Row(
                            Modifier.fillMaxWidth().clickable { act(body) }.heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val ink = if (body == chosen) blue else colors.onBackground
                            Box(Modifier.size(14.dp).then(if (body.folder) Modifier.background(ink, CircleShape) else Modifier.border(2.dp, ink, CircleShape)))
                            Text(body.name, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.MiddleEllipsis, color = ink)
                            Text(
                                bytes(body.size) + if (total > 0) " · " + percent.format(body.size.toDouble() / total) else "",
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
