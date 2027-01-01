package app.avefiles.ui.lock

import app.avefiles.ui.FlatTab
import app.avefiles.Words
import app.avefiles.ui.WordButton
import androidx.compose.ui.res.stringResource
import app.avefiles.R

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import app.avefiles.ui.SelectMark
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.screens.Thumb
import app.avefiles.core.FileEntry
import app.avefiles.core.FileKind
import app.avefiles.core.FileKinds
import app.avefiles.core.NaturalOrder
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Choose files to hide without leaving the vault. With a [kind], only those files are offered. */
@Composable
internal fun VaultPicker(model: AveFilesViewModel, kind: FileKind?, close: () -> Unit) {
    // Inside a category the files are already sorted, so they are only to be chosen.
    var browsing by remember { mutableStateOf(false) }
    if (kind != null && !browsing) SortedPicker(model, kind, { browsing = true }, close)
    else FolderPicker(model, kind, if (kind == null) close else ({ browsing = false }))
}

@Composable
private fun SortedPicker(model: AveFilesViewModel, kind: FileKind, browse: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var album by remember { mutableStateOf<String?>(null) }
    val all by produceState<List<FileEntry>?>(null, kind) { value = model.filesOf(kind) }
    val albums = remember(all) { all.orEmpty().groupingBy { File(it.path).parent.orEmpty() }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val shown = remember(all, album) { all.orEmpty().filter { album == null || File(it.path).parent == album } }
    BackHandler(onBack = close)
    fun toggle(path: String) {
        picked = if (path in picked) picked - path else picked + path
    }
    Column(Modifier.fillMaxSize()) {
        VaultBar(stringResource(R.string.s_78_add_files), close, null) {
            val every = shown.map { it.path }
            // A second tap lets them all go again.
            WordButton({ picked = if (picked.containsAll(every)) picked - every.toSet() else picked + every }, Glyphs.SelectAll, stringResource(R.string.s_19_select_all), words = false)
            WordButton(browse, Glyphs.Folder, stringResource(R.string.tab_browse), words = false)
        }
        if (albums.size > 1) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf<String?>(null) + albums) { path ->
                FlatTab(album == path, { album = path }, { Text(path?.let { File(it).name } ?: stringResource(R.string.all)) })
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val visual = kind == FileKind.IMAGE || kind == FileKind.VIDEO
            when {
                all == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                shown.isEmpty() -> Text(stringResource(R.string.ui_nothing_to_add_here), Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
                visual -> LazyVerticalGrid(GridCells.Adaptive(110.dp), contentPadding = PaddingValues(4.dp)) {
                    items(shown.size, key = { shown[it].path }) { i ->
                        val entry = shown[i]
                        val on = entry.path in picked
                        Box(Modifier.padding(2.dp).aspectRatio(1f).clip(RoundedCornerShape(if (on) 32.dp else 8.dp)).clickable { toggle(entry.path) }) {
                            Thumb(entry, Modifier.fillMaxSize())
                            SelectMark(on, Modifier.align(Alignment.BottomEnd))
                        }
                    }
                }
                else -> LazyColumn {
                    items(shown, key = { it.path }) { entry ->
                        Row(
                            Modifier.fillMaxWidth().clickable { toggle(entry.path) }.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Thumb(entry, Modifier.size(46.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(entry.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                                Text(
                                    Formatter.formatShortFileSize(context, entry.size),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Checkbox(entry.path in picked, { toggle(entry.path) })
                        }
                    }
                }
            }
        }
        Button(
            {
                model.moveToVault(picked.toList())
                close()
            },
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).height(54.dp),
            enabled = picked.isNotEmpty(),
        ) { Text(if (picked.isEmpty()) stringResource(R.string.s_93_choose_files) else Words.of(R.string.m_144_move_to_vault, picked.size)) }
    }
}

@Composable
private fun FolderPicker(model: AveFilesViewModel, kind: FileKind?, close: () -> Unit) {
    val context = LocalContext.current
    val roots = model.volumes
    var folder by remember { mutableStateOf(roots.firstOrNull()?.path) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    val entries by produceState<List<FileEntry>?>(null, folder) {
        value = null
        val at = folder ?: return@produceState
        value = withContext(Dispatchers.IO) {
            File(at).listFiles().orEmpty()
                .filter { !it.name.startsWith(".") && (it.isDirectory || kind == null || FileKinds.of(it.name) == kind) }
                .map { model.entry(it) }
                .sortedWith { a, b ->
                    if (a.isFolder != b.isFolder) { if (a.isFolder) -1 else 1 } else NaturalOrder.compare(a.name, b.name)
                }
        }
    }
    fun up() {
        val at = folder
        if (at == null || roots.any { it.path == at }) close() else folder = File(at).parent
    }
    BackHandler(onBack = ::up)

    // With a kind chosen, a folder is a way through; otherwise it can be hidden whole.
    fun selectable(entry: FileEntry) = !entry.isFolder || kind == null

    Column(Modifier.fillMaxSize()) {
        VaultBar(stringResource(R.string.s_78_add_files), ::up, folder) {
            WordButton({ picked = picked + entries.orEmpty().filter(::selectable).map { it.path } }, Glyphs.SelectAll, stringResource(R.string.s_19_select_all), words = false)
            WordButton(close, Glyphs.Close, stringResource(R.string.s_53_close))
        }
        if (roots.size > 1) Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            roots.forEach { volume ->
                FlatTab(folder?.startsWith(volume.path) == true, { folder = volume.path }, { Text(if (volume.removable) stringResource(R.string.s_91_external) else stringResource(R.string.s_92_internal)) })
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val list = entries
            if (list == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
            else if (list.isEmpty()) Text(stringResource(R.string.ui_nothing_to_add_here), Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else LazyColumn {
                items(list, key = { it.path }) { entry ->
                    fun toggle() {
                        picked = if (entry.path in picked) picked - entry.path else picked + entry.path
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable { if (entry.isFolder) folder = entry.path else toggle() }
                            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Thumb(entry, Modifier.size(46.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(entry.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                            if (!entry.isFolder) Text(
                                Formatter.formatShortFileSize(context, entry.size),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (selectable(entry)) Checkbox(entry.path in picked, { toggle() })
                    }
                }
            }
        }
        Button(
            {
                model.moveToVault(picked.toList())
                close()
            },
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).height(54.dp),
            enabled = picked.isNotEmpty(),
        ) { Text(if (picked.isEmpty()) stringResource(R.string.s_93_choose_files) else Words.of(R.string.m_144_move_to_vault, picked.size)) }
    }
}
