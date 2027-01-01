package app.avefiles.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.HorizontalDivider
import androidx.activity.compose.BackHandler
import app.avefiles.ui.actions.dockRoom
import app.avefiles.Words
import app.avefiles.ui.Fit
import app.avefiles.ui.WordButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.AveFilesViewModel
import app.avefiles.ImageTool
import app.avefiles.R
import app.avefiles.StoragePage
import app.avefiles.Tab
import app.avefiles.ui.HiddenFiles
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.FileEntry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Icon

/**
 * The top of every picker: a title that opens the shelf of folders, a sort button and a browse button.
 * Gives back [paths], newest first as they arrive, narrowed to the folder and in the order chosen.
 */
@Composable
internal fun siftBar(title: String, paths: List<String>, leave: ImageVector, close: () -> Unit, browse: () -> Unit): List<String> {
    var open by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var order by rememberSaveable { mutableStateOf(0) }
    var wanted by rememberSaveable { mutableStateOf<String?>(null) }
    val folders = remember(paths) { paths.groupBy { it.substringBeforeLast('/') } }
    // A folder with nothing of this kind falls back to everything.
    val folder = wanted?.takeIf { it in folders }
    val internal = stringResource(R.string.storage_internal)
    fun named(path: String) = if (path.endsWith("/emulated/0")) internal else path.substringAfterLast('/')
    val colors = MaterialTheme.colorScheme

    Row(verticalAlignment = Alignment.CenterVertically) {
        WordButton(close, leave, stringResource(R.string.s_53_close))
        Column(Modifier.weight(1f).clickable { open = !open }.padding(vertical = 6.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(folder?.let(::named) ?: stringResource(R.string.all), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                Icon(Glyphs.Down, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
            }
        }
        Box {
            WordButton({ sorting = true }, Glyphs.Sort, stringResource(R.string.s_74_sort), words = false)
            DropdownMenu(sorting, { sorting = false }) {
                listOf(R.string.w_newest_first, R.string.w_oldest_first, R.string.w_name, R.string.w_largest_first).forEachIndexed { i, label ->
                    DropdownMenuItem(
                        { Text(stringResource(label), color = if (i == order) colors.onSurface else colors.onSurfaceVariant) },
                        { order = i; sorting = false },
                    )
                }
            }
        }
        WordButton(browse, Glyphs.Folder, stringResource(R.string.tab_browse), words = false)
    }
    // The shelf slides out from under the title that was tapped.
    AnimatedVisibility(open, enter = expandVertically(), exit = shrinkVertically()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(listOf<String?>(null) + folders.keys.toList()) { key ->
                val inside = if (key == null) paths else folders.getValue(key)
                Column(Modifier.width(72.dp).clickable { wanted = key; open = false }) {
                    Box(Modifier.size(72.dp).clip(RoundedCornerShape(16.dp))) {
                        inside.firstOrNull()?.let {
                            val file = File(it)
                            Thumb(FileEntry(file.name, it, false, file.length(), file.lastModified(), null), Modifier.fillMaxSize())
                        }
                    }
                    Text(key?.let(::named) ?: stringResource(R.string.all), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${inside.size}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    // The chosen folder is marked by a line under it.
                    if (key == folder) HorizontalDivider(thickness = 2.dp, color = colors.onSurface)
                }
            }
        }
    }
    return remember(paths, folder, order) {
        val inside = if (folder == null) paths else folders.getValue(folder)
        when (order) {
            1 -> inside.asReversed()
            2 -> inside.sortedWith(compareBy(app.avefiles.core.Letters.order) { it.substringAfterLast('/') })
            3 -> inside.sortedByDescending { File(it).length() }
            else -> inside
        }
    }
}
