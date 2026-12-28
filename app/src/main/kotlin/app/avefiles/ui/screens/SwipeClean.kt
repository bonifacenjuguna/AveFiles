package app.avefiles.ui.screens

import app.avefiles.ui.actions.RedButton
import android.media.MediaScannerConnection
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.FileEntry
import app.avefiles.core.Format
import app.avefiles.core.Letters
import app.avefiles.core.Trash
import app.avefiles.core.Trashed
import app.avefiles.data.TagStore
import app.avefiles.ui.openFile
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.Motion
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Act { TRASH, KEEP, LATER }

/** One decision; [binned] is set only for [Act.TRASH]. */
private data class Decision(val file: FileEntry, val act: Act, val binned: Trashed? = null)

private val LocalPlayerShown = compositionLocalOf { false }

private val orders = listOf(R.string.w_oldest_first, R.string.w_largest_first, R.string.w_newest_first)

/** Changes when the file does, so an edited file is asked about again. */
private fun mark(file: FileEntry) = "${file.path}|${file.size}|${file.modified}"

/** Held outside the composition, so switching tabs or rotating loses nothing. */
private object Sorting {
    var folder by mutableStateOf<File?>(null)
    var files by mutableStateOf(emptyList<FileEntry>())
    var done by mutableStateOf(emptyList<Decision>())
    var finished by mutableStateOf(false)

    /** Set once the person asked to delete for good; [freed] follows when it is done. */
    var purging by mutableStateOf(false)
    var freed by mutableStateOf<Long?>(null)
    var order by mutableIntStateOf(0)
    var browse by mutableStateOf<File?>(null)

    fun reset() { folder = null; files = emptyList(); done = emptyList(); finished = false; purging = false; freed = null }
}

private fun sizeText(bytes: Long) = Format.size(bytes, Words.locale())

private fun filesIn(folder: File) = folder.listFiles().orEmpty()
    .filter { it.isFile && !it.isHidden }
    .map { FileEntry(it.name, it.path, false, it.length(), it.lastModified()) }

@Composable
internal fun SwipeClean(model: AveFilesViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var from by remember { mutableStateOf(Offset.Zero) }
    var width by remember { mutableFloatStateOf(1f) }
    val calm = LocalReducedMotion.current
    val kept = remember { context.getSharedPreferences("swipe", 0) }
    fun keptMarks() = kept.getStringSet("kept", null).orEmpty()
    fun setKept(file: FileEntry, on: Boolean) =
        kept.edit().putStringSet("kept", if (on) keptMarks() + mark(file) else keptMarks() - mark(file)).apply()
    // Set by a swipe or a button: the card flies off first, then the decision is made.
    var leaving by remember { mutableStateOf<Act?>(null) }

    val index = Sorting.done.size
    val file = Sorting.files.getOrNull(index)
    val binned = Sorting.done.mapNotNull { it.binned }
    val bytes = Sorting.done.filter { it.binned != null }.sumOf { it.file.size }

    fun scan(path: String) = MediaScannerConnection.scanFile(context, arrayOf(path), null, null)

    fun leave() { Sorting.reset(); model.refresh(); close() }

    fun decide(target: FileEntry, act: Act, refused: () -> Unit) {
        if (busy || target != Sorting.files.getOrNull(Sorting.done.size)) return
        busy = true
        failed = false
        // The model's scope: leaving the page must not lose track of a file already moved.
        val session = Sorting.folder
        model.viewModelScope.launch {
            val there = File(target.path).exists()
            val entry = if (act != Act.TRASH || !there) null else withContext(Dispatchers.IO) {
                model.volumes.firstOrNull { target.path.startsWith(it.path + "/") }
                    ?.let { Trash.put(File(target.path), File(it.path)) }
                    ?.also { TagStore.moved(listOf(target.path to TagStore.stashed(it.box))) }
            }
            from = Offset.Zero
            when {
                Sorting.folder != session -> Unit
                // Removed by another app meanwhile: move on without counting it.
                !there -> Sorting.files = Sorting.files - target
                act == Act.TRASH && entry == null -> { failed = true; refused() }
                else -> {
                    if (act == Act.KEEP) setKept(target, true)
                    if (act == Act.LATER) Sorting.files = Sorting.files + target
                    Sorting.done = Sorting.done + Decision(target, act, entry)
                    if (act == Act.TRASH) scan(target.path)
                }
            }
            leaving = null
            busy = false
        }
    }

    fun undo() {
        val last = Sorting.done.lastOrNull() ?: return
        if (busy || leaving != null) return
        busy = true
        failed = false
        model.viewModelScope.launch {
            var back = last.file
            val ok = last.binned == null || withContext(Dispatchers.IO) {
                Trash.restore(last.binned)?.also {
                    TagStore.moved(listOf(TagStore.stashed(last.binned.box) to it.path))
                    back = last.file.copy(name = it.name, path = it.path)
                } != null
            }
            if (ok && Sorting.done.lastOrNull() === last) {
                // The card returns from the side it left by.
                from = when (last.act) { Act.TRASH -> Offset(-1f, 0f); Act.KEEP -> Offset(1f, 0f); Act.LATER -> Offset(0f, -1f) }
                if (last.act == Act.KEEP) setKept(last.file, false)
                val files = Sorting.files.toMutableList()
                if (last.act == Act.LATER) {
                    val queued = files.indexOfLast { it.path == last.file.path }
                    if (queued > Sorting.done.lastIndex) files.removeAt(queued)
                }
                files[Sorting.done.lastIndex] = back
                Sorting.files = files
                Sorting.done = Sorting.done.dropLast(1)
                Sorting.finished = false
                if (last.binned != null) scan(back.path)
            }
            busy = false
        }
    }

    // A file deleted or renamed in the viewer leaves the queue.
    LaunchedEffect(model.revision) {
        if (busy) return@LaunchedEffect
        val seen = Sorting.done.size
        Sorting.files = Sorting.files.take(seen) + Sorting.files.drop(seen).filter { File(it.path).exists() }
    }

    // Announced here, so the Trash page does not report it again later.
    LaunchedEffect(model.trashDone) {
        val result = model.trashDone ?: return@LaunchedEffect
        if (Sorting.purging) {
            Sorting.freed = result.bytes
            model.trashDone = null
        }
    }

    BackHandler { if (Sorting.folder == null) leave() else Sorting.reset() }

    Surface(Modifier.fillMaxSize()) {
        val stage = if (Sorting.folder == null) 0 else if (file == null || Sorting.finished) 2 else 1
        AnimatedContent(stage, transitionSpec = {
            val way = if (targetState > initialState) 1 else -1
            if (calm) fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade())
            else (slideInHorizontally(Motion.smooth()) { it * way / 3 } + fadeIn(Motion.fade())) togetherWith
                (slideOutHorizontally(Motion.smooth()) { -it * way / 3 } + fadeOut(Motion.fade()))
        }, label = "stage") { shownStage ->
        when (shownStage) {
            0 -> CompositionLocalProvider(LocalPlayerShown provides (model.player.current != null)) {
                FolderChoice(::leave, ::keptMarks, { kept.edit().remove("kept").apply() }) { folder, files ->
                    Sorting.files = files
                    Sorting.folder = folder
                }
            }
            2 -> Page(
                stringResource(R.string.sw_done), ::leave, below = if (model.player.current != null) 96 else 16,
                actions = {
                    if (Sorting.done.isNotEmpty() && !Sorting.purging) Circle(Glyphs.Undo, stringResource(R.string.undo), enabled = !busy) { undo() }
                    Circle(Glyphs.Folder, stringResource(R.string.sw_again)) { Sorting.reset() }
                },
            ) {
                Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    val count = remember { Animatable(0f) }
                    LaunchedEffect(bytes) { if (calm) count.snapTo(bytes.toFloat()) else count.animateTo(bytes.toFloat(), Motion.smooth()) }
                    Text(sizeText(Sorting.freed ?: if (count.isRunning) count.value.toLong() else bytes), style = MaterialTheme.typography.displayLarge)
                    Text(stringResource(if (Sorting.freed != null) R.string.sw_freed else R.string.sw_to_free), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(32.dp))
                    listOf(
                        R.string.sw_checked to Sorting.done.count { it.act != Act.LATER },
                        R.string.sw_trashed to binned.size,
                        R.string.sw_kept to Sorting.done.count { it.act == Act.KEEP },
                    ).forEach { (label, count) -> Text(Words.of(label, count), Modifier.padding(4.dp), style = MaterialTheme.typography.titleMedium) }
                    if (binned.isNotEmpty() && !Sorting.purging) {
                        Spacer(Modifier.height(32.dp))
                        RedButton(stringResource(R.string.trash_forever), Modifier.fillMaxWidth()) {
                            if (model.busy == null && !Sorting.purging) {
                                Sorting.purging = true
                                model.purge(binned.map { it.copy(size = it.item.length()) })
                            }
                        }
                    }
                }
            }
            else -> if (file != null) {
                val view = LocalView.current
                DisposableEffect(Unit) {
                    view.keepScreenOn = true
                    onDispose { view.keepScreenOn = false }
                }
                val offset = remember(file.path, index) { Animatable(from * (width * 1.4f), Offset.VectorConverter) }
                LaunchedEffect(offset) { if (calm) offset.snapTo(Offset.Zero) else offset.animateTo(Offset.Zero, Motion.playful()) }
                // The next few pictures are decoded ahead, so each one is there the moment it is uncovered.
                val cacheDir = context.cacheDir
                LaunchedEffect(index, Sorting.files) {
                    Sorting.files.drop(index + 1).take(4).forEach { preload(cacheDir, it, 1440) }
                }
                fun choose(act: Act) { if (!busy && leaving == null) leaving = act }
                fun settle() = scope.launch { offset.animateTo(Offset.Zero, Motion.playful()) }
                val line = width * 0.3f
                val progress by animateFloatAsState(index.toFloat() / Sorting.files.size, Motion.smooth(), label = "progress")
                val trashLabel = stringResource(R.string.drawer_trash)
                val keepLabel = stringResource(R.string.sw_keep)
                val skipLabel = stringResource(R.string.skip)

                /** A button swells as the card is pulled towards its choice. */
                @Composable
                fun Choose(act: Act, icon: ImageVector, label: String, pull: () -> Float) {
                    Box(Modifier.graphicsLayer { scaleX = 1f + 0.25f * pull().coerceIn(0f, 1f); scaleY = scaleX }) {
                        Circle(icon, label, enabled = !busy && leaving == null) { choose(act) }
                    }
                }

                Page(
                    if (Sorting.folder == Environment.getExternalStorageDirectory()) stringResource(R.string.storage_internal) else Sorting.folder?.name.orEmpty(),
                    { Sorting.reset() }, below = if (model.player.current != null) 96 else 16,
                    subtitle = "${Words.of(R.string.sw_position, index + 1, Sorting.files.size)} · ${sizeText(bytes)}",
                    actions = {
                        Choose(Act.TRASH, Glyphs.Trash, trashLabel) { -offset.value.x / line }
                        Circle(Glyphs.Undo, stringResource(R.string.undo), on = false, enabled = !busy && leaving == null && index > 0) { undo() }
                        Choose(Act.LATER, Glyphs.Skip, skipLabel) { -offset.value.y / line }
                        Choose(Act.KEEP, Glyphs.Check, keepLabel) { offset.value.x / line }
                    },
                ) {
                    LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                    // Inset from the edges, so a swipe is not taken for Android's back gesture.
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(16.dp, 8.dp)) {
                        val wide = constraints.maxWidth.toFloat()
                        SideEffect { width = wide }
                        LaunchedEffect(offset, leaving) {
                            val act = leaving ?: return@LaunchedEffect
                            val away = when (act) {
                                Act.TRASH -> Offset(-wide * 1.4f, offset.value.y)
                                Act.KEEP -> Offset(wide * 1.4f, offset.value.y)
                                Act.LATER -> Offset(0f, -constraints.maxHeight * 1.3f)
                            }
                            if (!calm) offset.animateTo(away, tween(150, easing = FastOutLinearInEasing))
                            decide(file, act) { settle() }
                        }
                        // The next file waits underneath and rises as this one leaves.
                        Sorting.files.getOrNull(index + 1)?.let { next ->
                            // Keyed, so a card never shows the picture of the one before.
                            key(next.path) {
                                Thumb(next, Modifier.fillMaxSize().graphicsLayer {
                                    val away = (offset.value.getDistance() / wide * 2f).coerceIn(0f, 1f)
                                    scaleX = 0.94f + 0.06f * away
                                    scaleY = scaleX
                                    alpha = away
                                }, max = 1440, fit = ContentScale.Fit, plain = true)
                            }
                        }
                        // Held near the bottom, a card tilts the other way, as paper does.
                        var lean by remember(offset) { mutableFloatStateOf(1f) }
                        Column(
                            Modifier.fillMaxSize()
                                .graphicsLayer {
                                    translationX = offset.value.x
                                    translationY = offset.value.y
                                    rotationZ = lean * offset.value.x / wide * 8f
                                }
                                .pointerInput(offset, wide) {
                                    val speed = VelocityTracker()
                                    var at = Offset.Zero
                                    var armed: Act? = null
                                    fun aim(): Act? = when {
                                        -at.y > wide * 0.3f && -at.y > abs(at.x) -> Act.LATER
                                        at.x < -wide * 0.3f -> Act.TRASH
                                        at.x > wide * 0.3f -> Act.KEEP
                                        else -> null
                                    }
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            speed.resetTracking()
                                            at = offset.value
                                            armed = null
                                            lean = if (start.y > size.height / 2) -1f else 1f
                                        },
                                        onDragCancel = { settle() },
                                        onDragEnd = {
                                            val v = speed.calculateVelocity()
                                            val flung = when {
                                                -v.y > 1500f && -at.y > abs(at.x) -> Act.LATER
                                                abs(v.x) > 1500f && v.x * at.x > 0 -> if (v.x < 0) Act.TRASH else Act.KEEP
                                                else -> null
                                            }
                                            val act = aim() ?: flung
                                            if (act != null) choose(act) else settle()
                                        },
                                    ) { change, delta ->
                                        if (busy || leaving != null) return@detectDragGestures
                                        change.consume()
                                        // Downwards has no meaning, so it resists.
                                        at += Offset(delta.x, if (at.y + delta.y > 0) delta.y * 0.2f else delta.y)
                                        speed.addPosition(change.uptimeMillis, at)
                                        val to = at
                                        scope.launch { offset.snapTo(to) }
                                        val now = aim()
                                        if (now != null && now != armed) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        armed = now
                                    }
                                }
                                .semantics {
                                    customActions = listOf(trashLabel to Act.TRASH, keepLabel to Act.KEEP, skipLabel to Act.LATER)
                                        .map { (label, act) -> CustomAccessibilityAction(label) { choose(act); true } }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.weight(1f).fillMaxWidth().clickable { model.openFile(file) }, Alignment.Center) {
                                key(file.path) { Thumb(file, Modifier.fillMaxSize(), max = 1440, fit = ContentScale.Fit, plain = true) }
                                val x = offset.value.x / line
                                val up = -offset.value.y / line
                                val skipping = up > abs(x)
                                val strength = (if (skipping) up else abs(x)).coerceIn(0f, 1f)
                                Icon(
                                    if (skipping) Glyphs.Skip else if (x < 0) Glyphs.Trash else Glyphs.Check, null,
                                    Modifier.size(96.dp).graphicsLayer { alpha = strength; scaleX = 0.6f + 0.4f * strength; scaleY = scaleX },
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(file.name, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                            Text("${sizeText(file.size)} · ${Words.date(file.modified)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (failed) Text(stringResource(R.string.sw_failed), Modifier.fillMaxWidth().padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                    // Stopping early still shows the result.
                    if (index > 0) TextButton({ Sorting.finished = true }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.sw_finish)) }
                }
            }
        }
        }
    }
}

/** Browse to any folder, then start on the files directly in it. */
@Composable
private fun FolderChoice(close: () -> Unit, keptMarks: () -> Set<String>, forget: () -> Unit, start: (File, List<FileEntry>) -> Unit) {
    val root = remember { Environment.getExternalStorageDirectory() }
    var folder by remember { mutableStateOf(Sorting.browse ?: root) }
    var forgot by remember { mutableIntStateOf(0) }
    SideEffect { Sorting.browse = folder }
    val content by produceState<Pair<List<File>, List<FileEntry>>?>(null, folder) {
        value = null
        value = withContext(Dispatchers.IO) {
            folder.listFiles().orEmpty().filter { it.isDirectory && !it.isHidden }.sortedWith(compareBy(Letters.order) { it.name }) to filesIn(folder)
        }
    }
    fun up() { if (folder == root) close() else folder = folder.parentFile ?: root }
    BackHandler { up() }
    // Room is kept only for the music pill; with nothing playing the button sits at the bottom.
    val below = if (LocalPlayerShown.current) 80 else 0
    Page(stringResource(R.string.sw_title), ::up, subtitle = if (folder == root) stringResource(R.string.sw_pick) else folder.name, below = below) {
        if (content == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(content?.first.orEmpty(), key = { it.path }) { f ->
                ListItem({ Text(f.name) }, Modifier.clickable { folder = f }, leadingContent = { Icon(Glyphs.Folder, null) })
            }
        }
        val all = content?.second.orEmpty()
        val marks = remember(all, forgot) { keptMarks() }
        val files = remember(all, marks, Sorting.order) {
            val fresh = all.filter { mark(it) !in marks }
            when (Sorting.order) {
                1 -> fresh.sortedByDescending { it.size }
                2 -> fresh.sortedByDescending { it.modified }
                else -> fresh.sortedBy { it.modified }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            orders.forEachIndexed { i, label ->
                TextButton({ Sorting.order = i }) {
                    Text(stringResource(label), color = if (Sorting.order == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (all.size > files.size) TextButton({ forget(); forgot++ }, Modifier.align(Alignment.CenterHorizontally)) {
            Text(Words.of(R.string.sw_show_kept, all.size - files.size))
        }
        Button({ start(folder, files) }, Modifier.fillMaxWidth().padding(16.dp).height(52.dp), enabled = files.isNotEmpty()) {
            Text(Words.of(R.string.sw_start, files.size))
        }
    }
}
