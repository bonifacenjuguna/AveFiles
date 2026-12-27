package app.avefiles.ui

import app.avefiles.Words
import app.avefiles.ui.IconAct
import androidx.compose.ui.res.stringResource
import app.avefiles.R

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.FileKind
import app.avefiles.core.FileKinds
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What was shared to AveFiles: keep a copy, or just look at it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareIn(model: AveFilesViewModel) {
    val uris = model.shared
    if (uris.isEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember(uris) { mutableStateOf(false) }
    var result by remember(uris) { mutableStateOf<String?>(null) }
    ModalBottomSheet({ if (!busy) model.shared = emptyList() }) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
        ) {
            Text(Words.of(R.string.c_shared, Words.count(R.plurals.file_count, uris.size)), style = MaterialTheme.typography.titleMedium)
            result?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (busy) CircularProgressIndicator()
            if (result == null) Button(
                {
                    busy = true
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) { uris.count { save(context, it) } }
                        busy = false
                        result = Words.of(R.string.m_107_saved_of_to_the_avefiles_folder, saved, uris.size)
                        model.refresh()
                    }
                },
                Modifier.fillMaxWidth(), enabled = !busy,
            ) {
                Icon(Glyphs.Download, null, Modifier.padding(end = 8.dp).size(18.dp))
                Text(stringResource(R.string.ui_save_a_copy))
            }
            if (uris.size == 1) FilledTonalButton(
                { model.incoming = uris.single(); model.shared = emptyList() },
                Modifier.fillMaxWidth(), enabled = !busy,
            ) {
                Icon(Glyphs.Eye, null, Modifier.padding(end = 8.dp).size(18.dp))
                Text(stringResource(R.string.ui_open))
            }
            IconAct({ model.shared = emptyList() }, enabled = !busy, label = if (result == null) stringResource(R.string.s_22_cancel) else stringResource(R.string.s_23_done))
        }
    }
}

/** Never overwrites, and leaves nothing half written behind. */
private fun save(context: Context, uri: Uri): Boolean {
    var made: File? = null
    return runCatching {
        // Only content from other apps; a file path could point back into our own private storage.
        require(uri.scheme == "content")
        val given = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        val name = File(given ?: uri.lastPathSegment ?: app.avefiles.Words.of(app.avefiles.R.string.name_shared)).name.trimStart('.').ifBlank { app.avefiles.Words.of(app.avefiles.R.string.name_shared) }
        val place = when (FileKinds.of(name)) {
            FileKind.IMAGE -> Environment.DIRECTORY_PICTURES
            FileKind.VIDEO -> Environment.DIRECTORY_MOVIES
            FileKind.AUDIO -> Environment.DIRECTORY_MUSIC
            FileKind.DOCUMENT -> Environment.DIRECTORY_DOCUMENTS
            else -> Environment.DIRECTORY_DOWNLOADS
        }
        @Suppress("DEPRECATION")
        val folder = File(Environment.getExternalStoragePublicDirectory(place), "AveFiles").apply { mkdirs() }
        val stem = name.substringBeforeLast('.', name)
        val end = if ('.' in name) "." + name.substringAfterLast('.') else ""
        var file = File(folder, name)
        var n = 2
        while (!file.createNewFile()) file = File(folder, "$stem ($n)$end").also { n++ }
        made = file
        context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
        MediaScannerConnection.scanFile(context, arrayOf(file.path), null, null)
        true
    }.getOrElse { made?.delete(); false }
}
