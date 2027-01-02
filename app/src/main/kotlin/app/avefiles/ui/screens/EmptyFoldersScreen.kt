package app.avefiles.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.EmptyFolders
import app.avefiles.data.StorageVolumes
import app.avefiles.ui.actions.RedCircle
import app.avefiles.ui.icons.Glyphs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun EmptyFoldersScreen(model: AveFilesViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var at by remember { mutableStateOf<String?>("") }
    var skip by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(emptyList<File>()) }
    val found by produceState(emptyList<File>(), tick) {
        at = ""
        value = withContext(Dispatchers.IO) { EmptyFolders.find(StorageVolumes.roots(context)) { at = it } }
        at = null
    }
    fun work(block: () -> Unit) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO + NonCancellable) { block() }
            busy = false; tick++; model.refresh()
        }
    }
    val chosen = found.filter { it.path !in skip }
    Page(Words.of(R.string.junk_empty), close, Words.of(if (gone.isNotEmpty()) R.string.ef_done else R.string.ef_sub), actions = {
        if (gone.isNotEmpty()) Circle(Glyphs.Undo, Words.of(R.string.fr_undo), on = false, enabled = !busy) {
            val back = gone
            gone = emptyList()
            work { back.forEach { it.mkdirs() } }
        }
        RedCircle(Glyphs.Trash, Words.of(R.string.fr_delete)) {
            if (chosen.isNotEmpty() && at == null && !busy) work { gone = EmptyFolders.remove(chosen) }
        }
    }) {
        if (at != null || busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            at?.let { Text(Words.of(R.string.ef_scanning).format(it), Modifier.padding(20.dp, 8.dp), maxLines = 1) }
        }
        LazyColumn {
            item {
                Text("${chosen.size}", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.displayMedium)
                Text(Words.of(R.string.ef_count), Modifier.padding(20.dp, 0.dp, 20.dp, 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider()
            }
            items(found, key = { it.path }) { folder ->
                val on = folder.path !in skip
                fun flip() { skip = if (on) skip + folder.path else skip - folder.path }
                FlatRow({ Mark(Glyphs.FolderSize) }, folder.name, folder.parent?.removePrefix("/storage/emulated/0"),
                    Modifier.animateItem().clickable { flip() }) { Checkbox(on, { flip() }) }
            }
        }
    }
}
