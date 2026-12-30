package app.avefiles.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.core.PathText
import app.avefiles.ui.icons.Glyphs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Place(val file: File, val folder: Boolean, val gone: Boolean, val trail: String)

/** Under a search field holding a full path: the place itself, one tap away. */
@Composable
fun PathCard(model: AveFilesViewModel, text: String) {
    val path = PathText.of(text) ?: return
    val internal = stringResource(R.string.storage_internal)
    val card = stringResource(R.string.storage_removable)
    val volumes = model.volumes
    // Null while looking; an empty list means there is no such place.
    val places by produceState<List<Place>?>(null, path, volumes) {
        val place = withContext(Dispatchers.IO) {
            val near = PathText.closest(path, volumes.map { it.path }) { File(it).exists() } ?: return@withContext null
            val volume = volumes.first { near == it.path || near.startsWith(it.path + "/") }
            val steps = near.removePrefix(volume.path).split('/').filter { it.isNotEmpty() }
            val trail = (listOf(if (volume.removable) card else internal) + steps).joinToString(" › ")
            Place(File(near), File(near).isDirectory, near != path, trail)
        }
        value = listOfNotNull(place)
    }
    val found = (places ?: return).firstOrNull()
    if (found == null) {
        FlatRow({ Mark(Glyphs.Search, on = false) }, stringResource(R.string.path_none), path)
        return
    }
    val folder = if (found.folder) found.file.path else found.file.parent.orEmpty()
    val name = when {
        found.gone -> stringResource(R.string.path_gone)
        found.folder -> stringResource(R.string.path_open)
        else -> stringResource(R.string.path_show)
    }
    FlatRow(
        { Mark(if (found.folder) Glyphs.Folder else Glyphs.Document) }, name, found.trail,
        Modifier.clickable { model.goTo(folder) },
        end = { Icon(Glyphs.Chevron, null) },
    )
}
