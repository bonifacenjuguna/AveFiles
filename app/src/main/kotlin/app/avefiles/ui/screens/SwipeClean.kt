package app.avefiles.ui.screens

import android.media.MediaScannerConnection
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import app.avefiles.data.openWithAnotherApp
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.Motion
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One decision; [binned] is null when the file was kept. */
private data class Choice(val file: FileEntry, val binned: Trashed?)

/** Held outside the composition, so switching tabs or rotating loses nothing. */
private object Sorting {
    var folder by mutableStateOf<File?>(null)
    var files by mutableStateOf(emptyList<FileEntry>())
    var done by mutableStateOf(emptyList<Choice>())
    var finished by mutableStateOf(false)

    fun reset() { folder = null; files = emptyList(); done = emptyList(); finished = false }
}

private fun size(bytes: Long) = Format.size(bytes, Words.locale())

/** Oldest first: old clutter is the easiest to decide on. */
private fun filesIn(folder: File) = folder.listFiles().orEmpty()
    .filter { it.isFile && !it.isHidden }
    .sortedBy { it.lastModified() }
    .map { FileEntry(it.name, it.path, false, it.length(), it.lastModified()) }

@Composable
internal fun SwipeClean(model: AveFilesViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var from by remember { mutableFloatStateOf(0f) }
    // Set by a swipe or a button (true is Trash): the card flies off first, then the file moves.
    var leaving by remember { mutableStateOf<Boolean?>(null) }

    val index = Sorting.done.size
    val file = Sorting.files.getOrNull(index)
    val binned = Sorting.done.mapNotNull { it.binned }
    val bytes = Sorting.done.filter { it.binned != null }.sumOf { it.file.size }

    fun scan(path: String) = MediaScannerConnection.scanFile(context, arrayOf(path), null, null)

    fun leave() { Sorting.reset(); model.refresh(); close() }

    fun decide(target: FileEntry, trash: Boolean, refused: () -> Unit) {
        if (busy || target != Sorting.files.getOrNull(Sorting.done.size)) return
        busy = true
        failed = false
        // The model's scope: leaving the page must not lose track of a file already moved.
        model.viewModelScope.launch {
            val entry = if (!trash) null else withContext(Dispatchers.IO) {
                model.volumes.firstOrNull { target.path.startsWith(it.path + "/") }
                    ?.let { Trash.put(File(target.path), File(it.path)) }
                    ?.also { TagStore.moved(listOf(target.path to TagStore.stashed(it.box))) }
            }
            if (trash && entry == null) {
                failed = true
                refused()
                leaving = null
            } else {
                from = 0f
                leaving = null
                Sorting.done = Sorting.done + Choice(target, entry)
                if (trash) scan(target.path)
            }
            busy = false
        }
    }

    fun undo() {
        val last = Sorting.done.lastOrNull() ?: return
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            var back = last.file
            val ok = last.binned == null || withContext(Dispatchers.IO) {
                Trash.restore(last.binned)?.also {
                    TagStore.moved(listOf(TagStore.stashed(last.binned.box) to it.path))
                    back = last.file.copy(name = it.name, path = it.path)
                } != null
            }
            if (ok) {
                // The card returns from the side it left by.
                from = if (last.binned != null) -1f else 1f
                Sorting.files = Sorting.files.toMutableList().also { it[Sorting.done.lastIndex] = back }
                Sorting.done = Sorting.done.dropLast(1)
                Sorting.finished = false
                if (last.binned != null) scan(back.path)
            }
            busy = false
        }
    }

    BackHandler { if (Sorting.folder == null) leave() else Sorting.reset() }

    Surface(Modifier.fillMaxSize()) {
        when {
            Sorting.folder == null -> FolderChoice(::leave) { folder, files ->
                Sorting.files = files
                Sorting.folder = folder
            }
            file == null || Sorting.finished -> Page(
                stringResource(R.string.sw_done), ::leave, below = if (model.player.current != null) 96 else 16,
                actions = {
                    if (Sorting.done.isNotEmpty()) Circle(Glyphs.Undo, stringResource(R.string.undo), enabled = !busy) { undo() }
                    Circle(Glyphs.Folder, stringResource(R.string.sw_again)) { Sorting.reset() }
                },
            ) {
                Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    var sure by remember { mutableStateOf(false) }
                    Text(size(bytes), style = MaterialTheme.typography.displayLarge)
                    Text(stringResource(R.string.sw_to_free), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(32.dp))
                    listOf(
                        R.string.sw_checked to Sorting.done.size,
                        R.string.sw_trashed to binned.size,
                        R.string.sw_kept to Sorting.done.size - binned.size,
                    ).forEach { (label, count) -> Text(Words.of(label, count), Modifier.padding(4.dp), style = MaterialTheme.typography.titleMedium) }
                    if (binned.isNotEmpty()) {
                        Spacer(Modifier.height(32.dp))
                        // Two taps, because this cannot be undone.
                        Button({
                            if (!sure) sure = true else {
                                model.purge(binned.map { it.copy(size = it.item.length()) })
                                leave()
                            }
                        }) { Text(stringResource(if (sure) R.string.sw_confirm else R.string.sw_free_now)) }
                    }
                }
            }
            else -> Page(
                Sorting.folder!!.name, { Sorting.reset() }, below = if (model.player.current != null) 96 else 16,
                subtitle = "${Words.of(R.string.sw_position, index + 1, Sorting.files.size)} · ${size(bytes)}",
                actions = {
                    Circle(Glyphs.Trash, stringResource(R.string.drawer_trash), enabled = !busy && leaving == null) { leaving = true }
                    Circle(Glyphs.Undo, stringResource(R.string.undo), on = false, enabled = !busy && leaving == null && index > 0) { undo() }
                    Circle(Glyphs.Check, stringResource(R.string.sw_keep), enabled = !busy && leaving == null) { leaving = false }
                },
            ) {
                LinearProgressIndicator({ index.toFloat() / Sorting.files.size }, Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                // Inset from the edges, so a swipe is not taken for Android's back gesture.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(32.dp, 16.dp)) {
                    val width = constraints.maxWidth.toFloat()
                    key(file.path, index) {
                        val x = remember { Animatable(from * width * 1.4f) }
                        val pull = (x.value / (width * 0.3f)).coerceIn(-1f, 1f)
                        LaunchedEffect(Unit) { x.animateTo(0f, Motion.playful()) }

                        LaunchedEffect(leaving) {
                            val trash = leaving ?: return@LaunchedEffect
                            x.animateTo(if (trash) -width * 1.4f else width * 1.4f, Motion.quick())
                            decide(file, trash) { scope.launch { x.animateTo(0f, Motion.playful()) } }
                        }

                        // The next file waits underneath and rises as this one leaves.
                        Sorting.files.getOrNull(index + 1)?.let { next ->
                            Thumb(next, Modifier.fillMaxSize().graphicsLayer {
                                val away = (abs(x.value) / width).coerceIn(0f, 1f)
                                scaleX = 0.92f + 0.08f * away
                                scaleY = scaleX
                                alpha = away
                            }, max = 1440, fit = ContentScale.Fit)
                        }
                        Column(
                            Modifier.fillMaxSize()
                                .graphicsLayer { translationX = x.value; rotationZ = x.value / width * 8f }
                                .pointerInput(busy || leaving != null) {
                                    if (busy || leaving != null) return@pointerInput
                                    val speed = VelocityTracker()
                                    var armed = false
                                    detectHorizontalDragGestures(
                                        onDragStart = { speed.resetTracking() },
                                        onDragCancel = { scope.launch { x.animateTo(0f, Motion.playful()) } },
                                        onDragEnd = {
                                            val v = speed.calculateVelocity().x
                                            val go = abs(x.value) > width * 0.3f || (abs(v) > 1500f && v * x.value > 0)
                                            if (go) leaving = x.value < 0 else scope.launch { x.animateTo(0f, Motion.playful()) }
                                        },
                                    ) { change, delta ->
                                        change.consume()
                                        speed.addPosition(change.uptimeMillis, change.position.copy(x = x.value + delta))
                                        scope.launch { x.snapTo(x.value + delta) }
                                        val over = abs(x.value) > width * 0.3f
                                        if (over && !armed) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        armed = over
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.weight(1f).fillMaxWidth().clickable { openWithAnotherApp(context, file) }, Alignment.Center) {
                                Thumb(file, Modifier.fillMaxSize(), max = 1440, fit = ContentScale.Fit)
                                Icon(
                                    if (pull < 0) Glyphs.Trash else Glyphs.Check,
                                    stringResource(if (pull < 0) R.string.drawer_trash else R.string.sw_keep),
                                    Modifier.size(96.dp).graphicsLayer { alpha = abs(pull); scaleX = 0.6f + 0.4f * abs(pull); scaleY = scaleX },
                                    tint = if (pull < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(file.name, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            Text("${size(file.size)} · ${Words.date(file.modified)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (failed) Text(stringResource(R.string.sw_failed), Modifier.fillMaxWidth().padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                // Stopping early still shows the result.
                if (index > 0) TextButton({ Sorting.finished = true }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.sw_finish)) }
            }
        }
    }
}

/** Browse to any folder, then start on the files directly in it. */
@Composable
private fun FolderChoice(close: () -> Unit, start: (File, List<FileEntry>) -> Unit) {
    val root = remember { Environment.getExternalStorageDirectory() }
    var folder by remember { mutableStateOf(root) }
    val content by produceState<Pair<List<File>, List<FileEntry>>?>(null, folder) {
        value = null
        value = withContext(Dispatchers.IO) {
            folder.listFiles().orEmpty().filter { it.isDirectory && !it.isHidden }.sortedWith(compareBy(Letters.order) { it.name }) to filesIn(folder)
        }
    }
    fun up() { if (folder == root) close() else folder = folder.parentFile ?: root }
    BackHandler { up() }
    Page(stringResource(R.string.sw_title), ::up, subtitle = if (folder == root) stringResource(R.string.sw_pick) else folder.name, below = 96) {
        LazyColumn(Modifier.weight(1f)) {
            items(content?.first.orEmpty(), key = { it.path }) { f ->
                ListItem({ Text(f.name) }, Modifier.clickable { folder = f }, leadingContent = { Icon(Glyphs.Folder, null) })
            }
        }
        val files = content?.second.orEmpty()
        Button({ start(folder, files) }, Modifier.fillMaxWidth().padding(16.dp).height(52.dp), enabled = files.isNotEmpty()) {
            Text(Words.of(R.string.sw_start, files.size))
        }
    }
}
