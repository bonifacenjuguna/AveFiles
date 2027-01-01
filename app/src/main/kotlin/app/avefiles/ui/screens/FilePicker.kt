package app.avefiles.ui.screens

import app.avefiles.ui.FlatTab
import app.avefiles.Words
import app.avefiles.ui.WordButton

import androidx.compose.ui.res.stringResource
import app.avefiles.R
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.ui.icons.Glyphs
import java.io.File

/** Our own browser for choosing files: folders first, then whatever [accept] lets through. */
@Composable
internal fun FilePicker(title: String, multi: Boolean, accept: (File) -> Boolean, close: () -> Unit, start: File = Environment.getExternalStorageDirectory(), open: File? = null, places: List<Pair<File, Boolean>> = emptyList(), here: String? = null, pick: (List<File>) -> Unit) {
    var root by remember { mutableStateOf(places.firstOrNull { open?.path?.startsWith(it.first.path + "/") == true || open == it.first }?.first ?: start) }
    var folder by remember { mutableStateOf(open ?: root) }
    var chosen by remember { mutableStateOf(listOf<File>()) }
    val files = remember(folder) {
        folder.listFiles()?.filter { !it.isHidden && (it.isDirectory || accept(it)) }
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy(app.avefiles.core.Letters.order) { it.name }).orEmpty()
    }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler { if (folder == root) close() else folder = folder.parentFile ?: root }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WordButton(close, Glyphs.Close, stringResource(R.string.s_53_close))
                    Text(if (chosen.isEmpty()) title else Words.count(R.plurals.selected_count, chosen.size), style = MaterialTheme.typography.titleLarge)
                }
                if (places.size > 1) Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    places.forEach { (place, removable) ->
                        FlatTab(root == place, { root = place; folder = place }, { Text(stringResource(if (removable) R.string.s_91_external else R.string.s_92_internal)) })
                    }
                }
                LazyColumn(Modifier.weight(1f)) {
                    if (folder != root) item { ListItem({ Text("..") }, Modifier.clickable { folder = folder.parentFile ?: root }, leadingContent = { Icon(Glyphs.Folder, null) }) }
                    items(files, key = { it.path }) { f ->
                        ListItem(
                            { Text(f.name) },
                            Modifier.clickable {
                                if (f.isDirectory) folder = f
                                else if (!multi) pick(listOf(f))
                                else chosen = if (f in chosen) chosen - f else chosen + f
                            },
                            leadingContent = { if (f.isDirectory) Icon(Glyphs.Folder, null) },
                            trailingContent = { if (f in chosen) Icon(Glyphs.Check, null) },
                        )
                    }
                }
                // Choosing a folder rather than files in it.
                if (here != null) Button({ pick(listOf(folder)) }, Modifier.fillMaxWidth().padding(16.dp).height(52.dp)) { Text(here) }
                if (multi) Button({ pick(chosen) }, Modifier.fillMaxWidth().padding(16.dp).height(52.dp), enabled = chosen.isNotEmpty()) { Text(Words.of(R.string.m_156_add, chosen.size)) }
            }
        }
    }
}
