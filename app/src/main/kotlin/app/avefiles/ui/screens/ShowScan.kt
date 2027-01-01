package app.avefiles.ui.screens

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import java.io.File
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.Canvas as Paper

/** A picture no larger than needed, turned the way the camera held it. */
private fun load(file: File, most: Int = 2000): Bitmap? = runCatching {
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, size)
    var sample = 1
    while (maxOf(size.outWidth, size.outHeight) / sample > most) sample *= 2
    val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("unreadable")
    val turn = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(turn) }, true)
}.getOrNull()

private fun Context.activity(): Activity? = this as? Activity ?: (this as? ContextWrapper)?.baseContext?.activity()

/** Only the chosen pictures. While the screen is pinned, Back does nothing. */
@Composable
internal fun ShowViewer(files: List<File>, close: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.activity() }
    val hint = stringResource(R.string.show_hint)
    LaunchedEffect(Unit) {
        Toast.makeText(context, hint, Toast.LENGTH_LONG).show()
        runCatching { activity?.startLockTask() }
    }
    fun leave() {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (manager.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE) close()
    }
    Dialog(::leave, DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        val pager = rememberPagerState { files.size }
        var zoom by remember { mutableFloatStateOf(1f) }
        var shift by remember { mutableStateOf(Offset.Zero) }
        var playing by remember { mutableStateOf(false) }
        val view = LocalView.current
        DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
        LaunchedEffect(pager.currentPage) { zoom = 1f; shift = Offset.Zero }
        LaunchedEffect(playing, pager.currentPage) {
            if (playing && files.size > 1) { delay(4000); pager.animateScrollToPage((pager.currentPage + 1) % files.size) }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            // Swiping stops while zoomed, so that dragging moves the picture instead.
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = zoom == 1f) { page ->
                val picture by produceState<Bitmap?>(null, page) { value = withContext(Dispatchers.IO) { load(files[page]) } }
                val mine = page == pager.currentPage
                picture?.let {
                    Image(it.asImageBitmap(), null, Modifier.fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { zoom = if (zoom > 1f) 1f else 3f; shift = Offset.Zero; playing = false }) }
                        .then(if (mine && zoom > 1f) Modifier.pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); shift += drag * zoom } } else Modifier)
                        .graphicsLayer {
                            if (mine) { scaleX = zoom; scaleY = zoom; translationX = shift.x; translationY = shift.y }
                        })
                }
            }
            if (files.size > 1) Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${pager.currentPage + 1} / ${files.size}", color = Color.White)
                TextButton({ playing = !playing }) { Text(stringResource(R.string.show_play), color = Color.White.copy(alpha = if (playing) 1f else 0.5f)) }
            }
        }
    }
}

/** One page of the PDF being made, kept as text so that it survives the camera. */
private data class Leaf(val path: String, val turns: Int = 0, val mono: Boolean = false) {
    fun code() = "$turns|$mono|$path"
    companion object {
        fun of(code: String) = code.split('|', limit = 3).let { Leaf(it[2], it[0].toInt(), it[1].toBoolean()) }
    }
}

/** The picture as it will be printed: turned, and in black and white if asked. */
private fun render(leaf: Leaf, most: Int): Bitmap? {
    val source = load(File(leaf.path), most) ?: return null
    val turned = Bitmap.createBitmap(source, 0, 0, source.width, source.height, Matrix().apply { postRotate(leaf.turns * 90f) }, true)
    if (!leaf.mono) return turned
    val out = Bitmap.createBitmap(turned.width, turned.height, Bitmap.Config.ARGB_8888)
    val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
    Paper(out).drawBitmap(turned, 0f, 0f, paint)
    return out
}

/** A desk for pages: gather, order, straighten, then save one PDF. */
@Composable
internal fun ScanScreen(model: AveFilesViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folder = remember { File(context.cacheDir, "scan").apply { mkdirs() } }
    val shot = remember { File(folder, "shot.jpg") }
    var codes by rememberSaveable { mutableStateOf(listOf<String>()) }
    var at by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    var a4 by rememberSaveable { mutableStateOf(true) }
    var picking by remember { mutableStateOf(false) }
    var cropping by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val pages = codes.map { Leaf.of(it) }
    val here = pages.getOrNull(at)
    val failed = stringResource(R.string.scan_failed)
    val saved = stringResource(R.string.scan_saved)
    fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    fun set(list: List<Leaf>, index: Int) {
        codes = list.map { it.code() }
        at = index.coerceIn(0, (list.size - 1).coerceAtLeast(0))
    }
    fun change(leaf: Leaf) = set(pages.toMutableList().also { it[at] = leaf }, at)
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) {
            val kept = File(folder, "shot" + System.currentTimeMillis() + ".jpg")
            if (shot.renameTo(kept)) { set(pages + Leaf(kept.path), pages.size); cropping = true } else say(failed)
        }
    }
    if (picking) Photos({ picking = false }) { chosen -> picking = false; set(pages + chosen.map { Leaf(it.path) }, pages.size) }
    BackHandler { if (cropping) cropping = false else close() }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = app.avefiles.ui.actions.dockRoom().dp)) {
        ScreenHeader(stringResource(R.string.pdf_title), close, back = true)
        val picture by produceState<Bitmap?>(null, here, cropping) {
            value = null
            value = here?.let { withContext(Dispatchers.IO) { render(it, if (cropping) 2000 else 1200) } }
        }
        var corners by remember(picture) { mutableStateOf(listOf(Offset(0.08f, 0.08f), Offset(0.92f, 0.08f), Offset(0.92f, 0.92f), Offset(0.08f, 0.92f))) }
        Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), Alignment.Center) {
            val source = picture
            if (here == null) Text(stringResource(R.string.pdf_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else if (source == null) CircularProgressIndicator()
            else Box(Modifier.aspectRatio(source.width.toFloat() / source.height)) {
                Image(source.asImageBitmap(), null, Modifier.fillMaxSize())
                val ink = MaterialTheme.colorScheme.primary
                if (cropping) Canvas(Modifier.fillMaxSize().pointerInput(source) {
                    var held = 0
                    detectDragGestures(onDragStart = { p ->
                        held = corners.indices.minByOrNull { hypot(corners[it].x * size.width - p.x, corners[it].y * size.height - p.y) } ?: 0
                    }) { move, drag ->
                        move.consume()
                        corners = corners.mapIndexed { i, c ->
                            if (i != held) c else Offset((c.x + drag.x / size.width).coerceIn(0f, 1f), (c.y + drag.y / size.height).coerceIn(0f, 1f))
                        }
                    }
                }) {
                    val points = corners.map { Offset(it.x * size.width, it.y * size.height) }
                    points.forEachIndexed { i, p ->
                        drawLine(ink, p, points[(i + 1) % 4], 2.dp.toPx())
                        drawCircle(ink, 10.dp.toPx(), p)
                    }
                }
            }
        }
        if (cropping) {
            Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.SpaceBetween) {
                TextButton({ cropping = false }) { Text(stringResource(R.string.action_cancel)) }
                Button({
                    val source = picture ?: return@Button
                    busy = true
                    scope.launch {
                        val out = File(folder, "page" + System.currentTimeMillis() + ".jpg")
                        val path = withContext(Dispatchers.IO) { runCatching { flatten(source, corners, out) }.getOrNull() }
                        // Turning is already in the new picture; black and white stays a choice.
                        if (path != null) change(Leaf(path, 0, here?.mono == true)) else say(failed)
                        cropping = false
                        busy = false
                    }
                }, enabled = !busy && picture != null) { Text(stringResource(R.string.scan_keep)) }
            }
        } else {
            if (here != null) {
                // The strip of pages, in the order they will be saved.
                LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(pages) { i, leaf ->
                        val small by produceState<Bitmap?>(null, leaf) { value = withContext(Dispatchers.IO) { render(leaf, 160) } }
                        Column(Modifier.width(52.dp).clickable { at = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(52.dp), Alignment.Center) { small?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) } }
                            Text("${i + 1}", style = if (i == at) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
                    TextButton({ set(pages.toMutableList().also { it.add(at - 1, it.removeAt(at)) }, at - 1) }, enabled = at > 0) { Text(stringResource(R.string.pdf_earlier)) }
                    TextButton({ change(here.copy(turns = (here.turns + 1) % 4)) }) { Text(stringResource(R.string.viewer_rotate)) }
                    TextButton({ cropping = true }) { Text(stringResource(R.string.pdf_corners)) }
                    TextButton({ change(here.copy(mono = !here.mono)) }) { Text(stringResource(R.string.pdf_mono)) }
                    TextButton({ set(pages.filterIndexed { i, _ -> i != at }, at) }) { Text(stringResource(R.string.ui_delete)) }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextField(name, { name = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text(stringResource(R.string.pdf_name)) },
                        colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent))
                    Text(stringResource(R.string.pdf_a4), Modifier.padding(horizontal = 8.dp))
                    Switch(a4, { a4 = it })
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ picking = true }, Modifier.weight(1f), enabled = !busy) { Text(stringResource(R.string.pdf_add)) }
                OutlinedButton({
                    runCatching { camera.launch(FileProvider.getUriForFile(context, context.packageName + ".files", shot)) }.onFailure { say(failed) }
                }, Modifier.weight(1f), enabled = !busy) { Text(stringResource(R.string.scan_take)) }
                if (here != null) Button({
                    busy = true
                    scope.launch {
                        val root = (model.volumes.firstOrNull { !it.removable } ?: model.volumes.firstOrNull())?.path
                        val out = withContext(Dispatchers.IO) { runCatching { write(pages, File(root!!, "Documents"), name, a4) }.getOrNull() }
                        // The pages stay on the desk, so a second copy can be made differently.
                        if (out != null) { say(saved + " " + out.name); model.refresh() } else say(failed)
                        busy = false
                    }
                }, Modifier.weight(1f), enabled = !busy) { Text(stringResource(R.string.scan_save)) }
            }
        }
    }
}

/** Stretches the four corners out to a flat page. */
private fun flatten(source: Bitmap, corners: List<Offset>, out: File): String {
    val from = corners.flatMap { listOf(it.x * source.width, it.y * source.height) }.toFloatArray()
    fun side(a: Int, b: Int) = hypot(from[a * 2] - from[b * 2], from[a * 2 + 1] - from[b * 2 + 1])
    val width = maxOf(side(0, 1), side(3, 2)).toInt().coerceAtLeast(1)
    val height = maxOf(side(0, 3), side(1, 2)).toInt().coerceAtLeast(1)
    val w = width.toFloat()
    val h = height.toFloat()
    val matrix = Matrix()
    check(matrix.setPolyToPoly(from, 0, floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, 4))
    val page = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Paper(page).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
    out.outputStream().use { check(page.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
    return out.path
}

private fun write(pages: List<Leaf>, folder: File, title: String, a4: Boolean): File {
    folder.mkdirs()
    val base = title.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_").take(80).trimStart('.').ifEmpty { "Scan-" + System.currentTimeMillis() }
    // Never over a file that is already there.
    val out = generateSequence(0) { it + 1 }.map { File(folder, if (it == 0) "$base - AveFiles.pdf" else "$base - AveFiles ($it).pdf") }.first { !it.exists() }
    val document = PdfDocument()
    try {
        pages.forEachIndexed { i, leaf ->
            val picture = checkNotNull(render(leaf, 2000))
            val wide = picture.width > picture.height
            val width = if (!a4) picture.width else if (wide) 842 else 595
            val height = if (!a4) picture.height else if (wide) 595 else 842
            val page = document.startPage(PdfDocument.PageInfo.Builder(width, height, i + 1).create())
            val scale = minOf(width.toFloat() / picture.width, height.toFloat() / picture.height)
            val place = Matrix().apply {
                postScale(scale, scale)
                postTranslate((width - picture.width * scale) / 2, (height - picture.height * scale) / 2)
            }
            page.canvas.drawBitmap(picture, place, Paint(Paint.FILTER_BITMAP_FLAG))
            document.finishPage(page)
        }
        out.outputStream().use { document.writeTo(it) }
    } catch (e: Exception) {
        out.delete()
        throw e
    } finally {
        document.close()
    }
    return out
}
