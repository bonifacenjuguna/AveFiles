package app.avefiles.ui.screens

import app.avefiles.ui.TagLine
import app.avefiles.AveFilesViewModel
import app.avefiles.ui.screens.DeviceTag
import app.avefiles.core.FolderSizes

import kotlinx.coroutines.isActive
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.R
import app.avefiles.ui.NowPlayingName
import app.avefiles.ui.SelectMark
import app.avefiles.ui.SelectionWash
import app.avefiles.ui.theme.Motion
import app.avefiles.ui.theme.kindTint
import app.avefiles.core.FileEntry
import app.avefiles.core.Format
import app.avefiles.data.Options
import app.avefiles.ui.icons.Glyphs
import androidx.compose.material3.Icon

/**
 * One file or folder. Selected rows lift; a row under the carry stack grows and
 * is outlined; rows being carried fade back.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryRow(
    entry: FileEntry,
    selected: Boolean,
    target: Boolean,
    carried: Boolean,
    onClick: (LayoutCoordinates?) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    playing: Boolean = false,
    size: String? = null,
) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val tint = kindTint(entry.kind)
    val lift by animateFloatAsState(
        targetValue = if (target) 1.04f else if (selected) 0.97f else 1f,
        animationSpec = Motion.playful(),
        label = "lift",
    )

    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = listOf(52.dp, 68.dp, 84.dp)[Options.rowSize.coerceIn(0, 2)])
            .graphicsLayer {
                scaleX = lift
                scaleY = lift
                alpha = if (carried) 0.4f else 1f
            }
            .onGloballyPositioned { coordinates = it }
            .clip(shape)
            .background(if (selected) SelectionWash else if (target) colors.secondaryContainer else Color.Transparent)
            .border(2.dp, if (target) colors.primary else Color.Transparent, shape)
            .combinedClickable(
                hapticFeedbackEnabled = app.avefiles.ui.Haptics.on,
                onClick = { onClick(coordinates?.takeIf { it.isAttached }) },
                onLongClick = onLongClick,
                onLongClickLabel = stringResource(R.string.action_select),
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 8.dp, vertical = if (Options.rowSize == 0) 4.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(listOf(40.dp, 52.dp, 64.dp)[Options.rowSize.coerceIn(0, 2)]).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (Options.rowPreviews) Thumb(entry, Modifier.fillMaxSize())
                else Box(Modifier.fillMaxSize().background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(Glyphs.of(entry.kind), null, tint = tint)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            if (playing) NowPlayingName(shownName(entry), Modifier.fillMaxWidth())
            else Text(shownName(entry), maxLines = 2, overflow = TextOverflow.Ellipsis)
            DeviceTag(entry.path)
            TagLine(entry.path)
            Text(
                listOfNotNull(size, details(entry)).joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
        // The mark's place is always kept, so a name never re-wraps when it is picked.
        Box(Modifier.size(44.dp)) { if (selected) SelectMark(true) }
    }
}

/** The name as lists show it. Renaming always shows the whole of it. */
internal fun shownName(entry: FileEntry): String =
    if (Options.showEndings || entry.isFolder) entry.name
    else entry.name.substringBeforeLast('.').ifEmpty { entry.name }

@Composable
private fun details(entry: FileEntry): String {
    val first = if (!entry.isFolder) {
        Format.size(entry.size, app.avefiles.Words.locale())
    } else {
        when (val count = entry.childCount) {
            null -> stringResource(R.string.restricted)
            0 -> stringResource(R.string.item_count_zero)
            else -> pluralStringResource(R.plurals.item_count, count, count)
        }
    }
    if (entry.modified <= 0L || !Options.rowDates) return first
    val date = remember(entry.modified) { app.avefiles.Words.date(entry.modified) }
    return "$first  ·  $date"
}

/** The folder's size once measured. Null for files, when switched off, and where Android refuses. */
@Composable
internal fun folderSize(model: AveFilesViewModel, entry: FileEntry): String? {
    if (!model.showSizes || !entry.isFolder) return null
    val bytes by androidx.compose.runtime.produceState(model.folderBytes[entry.path], entry.path, model.revision) {
        value = model.folderBytes[entry.path] ?: kotlinx.coroutines.withContext(sizing) {
            FolderSizes.total(java.io.File(entry.path)) { !coroutineContext.isActive }
        }?.also { model.folderBytes[entry.path] = it }
    }
    return bytes?.let { Format.size(it, app.avefiles.Words.locale()) }
}

// Two walks at a time, so scrolling stays smooth.
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private val sizing = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(2)
