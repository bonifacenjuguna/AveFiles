package app.avefiles.ui.screens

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
        HorizontalPager(pager, Modifier.fillMaxSize().background(Color.Black)) { page ->
            val picture by produceState<Bitmap?>(null, page) { value = withContext(Dispatchers.IO) { load(files[page]) } }
            picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
        }
    }
}

/** Photograph pages, drag the corners onto the paper, save one PDF. */
@Composable
internal fun ScanScreen(model: AveFilesViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folder = remember { File(context.cacheDir, "scan").apply { mkdirs() } }
    val shot = remember { File(folder, "shot.jpg") }
    var pages by rememberSaveable { mutableStateOf(listOf<String>()) }
    var taken by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val failed = stringResource(R.string.scan_failed)
    val saved = stringResource(R.string.scan_saved)
    fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken = it }
    BackHandler { close() }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = app.avefiles.ui.actions.dockRoom().dp)) {
        ScreenHeader(stringResource(R.string.scan_title), close, back = true)
        val picture by produceState<Bitmap?>(null, taken) { value = if (taken) withContext(Dispatchers.IO) { load(shot) } else null }
        var corners by remember(picture) { mutableStateOf(listOf(Offset(0.08f, 0.08f), Offset(0.92f, 0.08f), Offset(0.92f, 0.92f), Offset(0.08f, 0.92f))) }
        Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), Alignment.Center) {
            val source = picture
            if (source == null) Text(stringResource(R.string.scan_hint) + " (" + pages.size + ")")
            else Box(Modifier.aspectRatio(source.width.toFloat() / source.height)) {
                Image(source.asImageBitmap(), null, Modifier.fillMaxSize())
                val ink = MaterialTheme.colorScheme.primary
                Canvas(Modifier.fillMaxSize().pointerInput(source) {
                    var held = 0
                    detectDragGestures(onDragStart = { at ->
                        held = corners.indices.minByOrNull { hypot(corners[it].x * size.width - at.x, corners[it].y * size.height - at.y) } ?: 0
                    }) { change, drag ->
                        change.consume()
                        corners = corners.mapIndexed { i, c ->
                            if (i != held) c else Offset((c.x + drag.x / size.width).coerceIn(0f, 1f), (c.y + drag.y / size.height).coerceIn(0f, 1f))
                        }
                    }
                }) {
                    val at = corners.map { Offset(it.x * size.width, it.y * size.height) }
                    at.forEachIndexed { i, p ->
                        drawLine(ink, p, at[(i + 1) % 4], 2.dp.toPx())
                        drawCircle(ink, 10.dp.toPx(), p)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
            val source = picture
            OutlinedButton({
                taken = false
                runCatching { camera.launch(FileProvider.getUriForFile(context, context.packageName + ".files", shot)) }.onFailure { say(failed) }
            }, Modifier.weight(1f), enabled = !busy) { Text(stringResource(R.string.scan_take)) }
            if (source != null) Button({
                busy = true
                scope.launch {
                    val path = withContext(Dispatchers.IO) { runCatching { flatten(source, corners, File(folder, "page" + System.currentTimeMillis() + ".jpg")) }.getOrNull() }
                    if (path != null) { pages = pages + path; taken = false } else say(failed)
                    busy = false
                }
            }, Modifier.weight(1f), enabled = !busy) { Text(stringResource(R.string.scan_keep)) }
            else Button({
                busy = true
                scope.launch {
                    val root = (model.volumes.firstOrNull { !it.removable } ?: model.volumes.firstOrNull())?.path
                    val out = withContext(Dispatchers.IO) { runCatching { write(pages, File(root!!, "Documents")) }.getOrNull() }
                    if (out != null) {
                        say(saved + " " + out.name)
                        pages.forEach { File(it).delete() }
                        shot.delete()
                        pages = emptyList()
                        model.refresh()
                    } else say(failed)
                    busy = false
                }
            }, Modifier.weight(1f), enabled = pages.isNotEmpty() && !busy) { Text(stringResource(R.string.scan_save)) }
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

private fun write(pages: List<String>, folder: File): File {
    folder.mkdirs()
    val out = File(folder, "Scan-" + System.currentTimeMillis() + ".pdf")
    val document = PdfDocument()
    try {
        pages.forEachIndexed { i, path ->
            val picture = checkNotNull(BitmapFactory.decodeFile(path))
            val page = document.startPage(PdfDocument.PageInfo.Builder(picture.width, picture.height, i + 1).create())
            page.canvas.drawBitmap(picture, 0f, 0f, null)
            document.finishPage(page)
        }
        out.outputStream().use { document.writeTo(it) }
    } finally {
        document.close()
    }
    return out
}
