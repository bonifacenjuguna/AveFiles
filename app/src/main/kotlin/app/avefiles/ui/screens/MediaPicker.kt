package app.avefiles.ui.screens

import app.avefiles.Words
import app.avefiles.ui.Fit
import app.avefiles.ui.WordButton
import app.avefiles.core.FileKind
import app.avefiles.core.FileKinds
import androidx.compose.ui.res.stringResource
import app.avefiles.R

import app.avefiles.ui.fastScroll
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.FileEntry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun isPicture(path: String) = FileKinds.of(File(path).name) == FileKind.IMAGE

/** Videos and photos, picked together across both tabs and numbered in the order they will play. */
@Composable
internal fun MediaPicker(close: () -> Unit, photosFirst: Boolean = false, needsVideo: Boolean = false, pick: (List<String>) -> Unit) {
    val context = LocalContext.current
    var photos by remember { mutableStateOf(photosFirst) }
    var chosen by remember { mutableStateOf(listOf<String>()) }
    var browsing by remember { mutableStateOf(false) }
    val paths by produceState<List<String>?>(null, photos) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                val column = MediaStore.MediaColumns.DATA
                val from = if (photos) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                context.contentResolver.query(from, arrayOf(column), null, null, "date_modified DESC")?.use {
                    buildList { while (size < 5000 && it.moveToNext()) it.getString(0)?.let(::add) }
                }
            }.getOrNull().orEmpty()
        }
    }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                val shown = siftBar(
                    if (chosen.isEmpty()) stringResource(R.string.s_136_add_to_video) else Words.count(R.plurals.selected_count, chosen.size),
                    paths.orEmpty(), Glyphs.Close, close,
                ) { browsing = true }
                Row(Modifier.fillMaxWidth()) {
                    for ((label, value) in listOf(Words.of(R.string.w_videos) to false, Words.of(R.string.w_photos) to true)) Text(
                        label, Modifier.weight(1f).clickable { photos = value }.padding(14.dp),
                        color = if (photos == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                if (paths?.isEmpty() == true) Text(stringResource(R.string.ui_nothing_found), Modifier.padding(16.dp))
                val grid = rememberLazyGridState()
                LazyVerticalGrid(Fit(3, 140.dp), Modifier.weight(1f).fastScroll(grid), grid) {
                    items(shown.size) { i ->
                        val path = shown[i]
                        Box(Modifier.aspectRatio(1f).padding(1.dp).clickable { chosen = if (path in chosen) chosen - path else chosen + path }) {
                            val file = File(path)
                            Thumb(FileEntry(file.name, path, false, file.length(), file.lastModified(), null), Modifier.fillMaxSize())
                            if (path in chosen) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).background(MaterialTheme.colorScheme.primary, CircleShape), Alignment.Center) {
                                Text("${chosen.indexOf(path) + 1}", color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
                val ready = chosen.isNotEmpty() && (!needsVideo || chosen.any { !isPicture(it) })
                Button({ pick(chosen) }, Modifier.fillMaxWidth().padding(16.dp).height(52.dp), enabled = ready) {
                    Text(if (needsVideo && !ready) stringResource(R.string.s_137_choose_at_least_one_video) else Words.of(R.string.m_156_add, chosen.size))
                }
            }
        }
    }
    if (browsing) FilePicker(
        stringResource(R.string.s_136_add_to_video), true,
        { FileKinds.of(it.name) == if (photos) FileKind.IMAGE else FileKind.VIDEO },
        { browsing = false },
    ) { found ->
        browsing = false
        chosen = (chosen + found.map { it.path }).distinct()
    }
}
