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
import app.avefiles.core.Galaxy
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

/** The chosen island that stands for everything too small for one of its own. */
private const val REST = ""

private const val SOLID = 0
private const val HOLLOW = 1
private const val SMALL = 2

/** One dot on its way from where it was to where it belongs. */
private class Star(val fromX: Float, val fromY: Float, val x: Float, val y: Float, val island: Int, val kind: Int) {
    /** Outer dots set off a little later, and all of them swirl on the way. */
    fun at(progress: Float): Offset {
        val own = ((progress - hypot(x, y) * 0.35f) / 0.65f).coerceIn(0f, 1f)
        val ease = own * own * (3 - 2 * own)
        val px = fromX + (x - fromX) * ease
        val py = fromY + (y - fromY) * ease
        val turn = sin(ease * PI.toFloat()) * 0.5f
        return Offset(px * cos(turn) - py * sin(turn), px * sin(turn) + py * cos(turn))
    }
}

/** A slow drift, island by island, far smaller than the water between them. */
private fun bob(island: Int, clock: Float) = Offset(sin(clock * 0.9f + island * 1.7f), cos(clock * 0.7f + island * 2.3f)) * 0.006f

/**
 * A folder as a disc of equal dots: each of its biggest things is an island, as large as the room it takes.
 * Tap an island to pick it and again to fly into it, tap open space to go back, drag to part the dots.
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
    var chosen by remember(path) { mutableStateOf<String?>(null) }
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
    val shares = remember(bodies) { Galaxy.shares(bodies.map { it.size }) }
    val islands = remember(shares) { Galaxy.layout(shares.counts) }
    var stars by remember { mutableStateOf(emptyList<Star>()) }
    var gap by remember { mutableFloatStateOf(0.1f) }
    val arrive = remember { Animatable(1f) }
    LaunchedEffect(islands, measuring) {
        val (dots, between) = islands
        if (dots.isEmpty()) {
            if (!measuring) stars = emptyList()
            return@LaunchedEffect
        }
        // Unchanged places, as when measuring ends, need no second journey.
        if (dots.size == stars.size && dots.indices.all { dots[it].x == stars[it].x && dots[it].y == stars[it].y && dots[it].island == stars[it].island }) {
            arrive.animateTo(1f)
            return@LaunchedEffect
        }
        val now = stars.map { it.at(arrive.value) }
        arrive.snapTo(if (reduced) 1f else 0f)
        stars = dots.mapIndexed { n, dot ->
            // The very first dots gather from a small swirl in the middle.
            val was = now.getOrNull(n) ?: Offset(cos(n * 2.4f), sin(n * 2.4f)) * (0.3f * n / dots.size)
            val kind = if (dot.island >= shares.named) SMALL else if (bodies[dot.island].folder) SOLID else HOLLOW
            Star(was.x, was.y, dot.x, dot.y, dot.island, kind)
        }
        gap = between
        arrive.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
    }

    fun island(picked: String?): Int = if (picked == null) -1 else {
        val at = bodies.indexOfFirst { it.path == picked }
        if (at in 0 until shares.named) at else shares.named
    }
    fun enter(body: Body) {
        // The island's own dots stay on screen, then burst into the whole disc of that folder.
        val at = bodies.indexOf(body)
        val home = stars.filter { it.island == at }.map { it.at(arrive.value) }
        if (home.isNotEmpty()) stars = List(Galaxy.DOTS) { n ->
            val p = home[n % home.size]
            Star(p.x, p.y, p.x, p.y, 0, SOLID)
        }
        path = body.path
    }
    fun pick(body: Body) {
        if (chosen == body.path && body.folder) enter(body) else chosen = body.path
    }
    fun up() {
        if (path != root.path) path = File(path).parent ?: root.path else close()
    }
    fun browse(folder: String) {
        close()
        model.goTo(folder)
    }
    BackHandler { if (chosen != null) chosen = null else up() }

    var clock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reduced) {
        if (!reduced) while (true) withFrameMillis { clock = it % 1_000_000 / 1000f }
    }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val part = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val colors = MaterialTheme.colorScheme
    val total = bodies.sumOf { it.size }
    val percent = remember { NumberFormat.getPercentInstance(Words.locale()) }
    fun bytes(value: Long) = Format.size(value, Words.locale())
    fun volumeName(usb: Boolean, removable: Boolean) =
        if (usb) R.string.otg_drive else if (removable) R.string.storage_removable else R.string.storage_internal
    val rootName = stringResource(volumeName(root.usb, root.removable))
    // Every folder from the drive down to here.
    val trail = generateSequence(path) { if (it == root.path) null else File(it).parent }.toList().asReversed()

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(stringResource(R.string.orbit_title), ::up, back = true) {
            WordButton({ browse(path) }, Glyphs.Folder, stringResource(R.string.orbit_open), words = false)
        }
        if (volumes.size > 1) Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            volumes.forEach { Pick(it.path == root.path, stringResource(volumeName(it.usb, it.removable))) { path = it.path } }
        }
        val scroll = rememberScrollState()
        LaunchedEffect(path, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
        Row(Modifier.horizontalScroll(scroll).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            trail.forEachIndexed { i, step ->
                if (i > 0) Icon(Glyphs.Chevron, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                Text(
                    if (step == root.path) rootName else File(step).name,
                    Modifier.clickable { path = step }.heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.labelLarge, maxLines = 1,
                    color = if (step == path) colors.onBackground else colors.onSurfaceVariant,
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val side = minOf(maxWidth, maxHeight * 0.55f, 440.dp)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                val tap by rememberUpdatedState { at: Offset, middle: Offset, reach: Float, slack: Float ->
                    val near = stars.minByOrNull { (middle + it.at(arrive.value) * reach - at).getDistanceSquared() }
                    val hit = near?.takeIf { (middle + it.at(arrive.value) * reach - at).getDistance() <= slack }?.island
                    when {
                        hit == null -> if (chosen != null) chosen = null else if (path != root.path) up()
                        hit >= shares.named -> chosen = REST
                        else -> bodies.getOrNull(hit)?.let(::pick)
                    }
                    Unit
                }
                Canvas(
                    Modifier.size(side)
                        .pointerInput(Unit) {
                            detectTapGestures { tap(it, Offset(size.width / 2f, size.height / 2f), size.width * 0.47f, 24.dp.toPx()) }
                        }
                        .pointerInput(reduced) {
                            if (!reduced) detectDragGestures(
                                onDragStart = { finger = it; scope.launch { part.snapTo(1f) } },
                                onDragEnd = { scope.launch { part.animateTo(0f, Motion.playful()) } },
                                onDragCancel = { scope.launch { part.animateTo(0f, Motion.playful()) } },
                            ) { change, _ ->
                                change.consume()
                                finger = change.position
                            }
                        },
                ) {
                    val middle = Offset(size.width / 2, size.height / 2)
                    val reach = size.minDimension * 0.47f
                    val dot = gap * reach * 0.36f
                    val picked = island(chosen)
                    val ring = Stroke(1.5.dp.toPx())
                    val parting = 72.dp.toPx()
                    stars.forEach { star ->
                        var at = middle + (star.at(arrive.value) + bob(star.island, clock)) * reach
                        // Dots step out of the way of the finger, gently enough never to collide.
                        val away = at - finger
                        val far = away.getDistance()
                        if (far in 1f..parting) at += away / far * ((parting - far) * 0.25f * part.value)
                        val ink = if (picked < 0 || star.island == picked) colors.onBackground else colors.onBackground.copy(alpha = 0.25f)
                        // Picked dots swell, and settle back while being parted so that they stay apart.
                        val radius = if (star.island == picked) dot * (1.25f - 0.25f * part.value.coerceIn(0f, 1f)) else dot
                        when (star.kind) {
                            SOLID -> drawCircle(ink, radius, at)
                            HOLLOW -> drawCircle(ink, radius - ring.width / 2, at, style = ring)
                            else -> drawCircle(ink, radius * 0.55f, at)
                        }
                    }
                }
                if (measuring) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                // What is picked, or the whole folder when nothing is.
                val body = bodies.firstOrNull { it.path == chosen }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                body != null -> body.name
                                chosen == REST -> stringResource(R.string.orbit_smaller, bodies.size - shares.named)
                                else -> bytes(total)
                            },
                            style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                        )
                        Text(
                            when {
                                body != null -> bytes(body.size)
                                chosen == REST -> bytes(bodies.drop(shares.named).sumOf { it.size })
                                total > 0 -> stringResource(R.string.orbit_scale, bytes(total / Galaxy.DOTS))
                                else -> stringResource(if (measuring) R.string.orbit_scanning else R.string.orbit_empty)
                            },
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        )
                    }
                    if (body?.folder == true) WordButton({ enter(body) }, Glyphs.Chevron, stringResource(R.string.orbit_fly))
                    if (chosen != null) WordButton({ browse(path) }, Glyphs.Folder, stringResource(R.string.orbit_open))
                }
                if (chosen == null && total > 0) Text(
                    stringResource(R.string.orbit_hint),
                    Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                )
                // The same things as a list, for exact figures and for screen readers.
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = dockRoom().dp)) {
                    items(bodies, key = { it.path }) { item ->
                        val share = if (total > 0) item.size.toFloat() / total else 0f
                        val faded = chosen != null && item.path != chosen
                        Row(
                            Modifier.fillMaxWidth().clickable { pick(item) }.heightIn(min = 52.dp)
                                .padding(horizontal = 20.dp, vertical = 6.dp).alpha(if (faded) 0.5f else 1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val ink = colors.onBackground
                            Box(Modifier.size(14.dp).then(if (item.folder) Modifier.background(ink, CircleShape) else Modifier.border(2.dp, ink, CircleShape)))
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                                // How much of this folder it takes.
                                Box(Modifier.padding(top = 4.dp).fillMaxWidth(share.coerceIn(0f, 1f)).height(2.dp).background(ink))
                            }
                            Text(
                                bytes(item.size) + if (total > 0) " · " + percent.format(share.toDouble()) else "",
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
