package app.avefiles.ui.screens

import androidx.compose.foundation.gestures.detectTapGestures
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
import android.media.ExifInterface
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import app.avefiles.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
