package app.avefiles.ui.screens

import app.avefiles.ui.rememberHaptics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import app.avefiles.data.isPhoto
import app.avefiles.ui.iconFor
import app.avefiles.ui.selectedSize

import app.avefiles.ImageTool
import app.avefiles.Words
import app.avefiles.ui.Fit
import app.avefiles.ui.WordButton
import app.avefiles.core.FileKinds

import app.avefiles.ui.fastScroll
import android.content.Intent
import app.avefiles.WindowActivity
import androidx.compose.material3.DropdownMenu
import app.avefiles.ui.SortButton
import app.avefiles.ui.sortLabel
import app.avefiles.core.SortOrder
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.DropdownMenuItem
import app.avefiles.Tab
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.grid.items
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.Editing
import app.avefiles.R
import app.avefiles.ui.openFile
import app.avefiles.data.shareFiles
import app.avefiles.ui.actions.CarryDock
import app.avefiles.ui.actions.SelectionBar
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.Motion
import app.avefiles.core.FileEntry
import app.avefiles.core.FileKind
import app.avefiles.core.FileNames
import app.avefiles.core.FolderResult
import app.avefiles.core.FolderStack
import app.avefiles.core.ReadProblem
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun BrowseScreen(model: AveFilesViewModel, backEnabled: Boolean) {
    val stack = model.stack ?: return
    val reduced = LocalReducedMotion.current
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val selecting = model.selection.isNotEmpty()
    val carry = model.carry
    val editing = model.editing

    // Folder rows report where they are, so the carry stack can find them.
    val targets = remember { mutableMapOf<String, LayoutCoordinates>() }
    var hovered by remember { mutableStateOf<String?>(null) }
    var dockBounds by remember { mutableStateOf(Rect.Zero) }

    // The sheet follows the back gesture and springs home if the finger returns.
    val back = remember { Animatable(0f) }
    var backPath by remember { mutableStateOf<String?>(null) }
    PredictiveBackHandler(enabled = backEnabled && stack.canGoUp && !selecting && editing == null) { events ->
        back.snapTo(0f)
        backPath = stack.current.path
        try {
            events.collect { back.snapTo(it.progress) }
            model.up()
        } catch (cancelled: CancellationException) {
            scope.launch { back.animateTo(0f, Motion.quick()) }
            throw cancelled
        }
    }
    // The leaving sheet keeps its size while it folds; reset only if it is opened again.
    LaunchedEffect(stack.current.path) {
        if (stack.current.path == backPath) {
            backPath = null
            back.snapTo(0f)
        }
    }
    BackHandler(enabled = backEnabled && (selecting || editing != null)) {
        when {
            model.confirmingDelete -> model.keepAfterAll()
            editing != null -> model.stopEditing()
            else -> model.clearSelection()
        }
    }
    BackHandler(enabled = backEnabled && carry != null && !stack.canGoUp && !selecting && editing == null) {
        model.cancelCarry()
    }

    fun openFile(entry: FileEntry) {
        val all = (model.listings[stack.current.path] as? FolderResult.Success)?.entries.orEmpty()
        model.openFile(entry, model.shown(all))
    }

    Preview(model)

    var finding by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    if (finding && backEnabled && !selecting && editing == null) BackHandler { finding = false; model.search("") }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            if (selecting) {
                SelectionHeader(model)
            } else {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    WordButton({ if (stack.canGoUp) model.up() else model.select(Tab.HOME) }, Glyphs.Back, stringResource(R.string.back))
                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                        // A storage root keeps its short name big; "Storage" moves to the small line.
                        val volume = model.volumes.firstOrNull { it.path == stack.current.path }
                        val title = when {
                            volume == null -> folderName(model, stack.current.path)
                            volume.usb -> "OTG"
                            volume.removable -> Words.of(R.string.w_external)
                            else -> Words.of(R.string.w_internal)
                        }
                        val counts = summary(model, stack.current.path)
                        val below = if (volume == null) counts else listOfNotNull(Words.of(R.string.w_storage), counts).joinToString(" · ")
                        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        below?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    WordButton({ finding = !finding; model.search("") }, Glyphs.Search, stringResource(R.string.find))
                    SortButton(SortOrder.entries.map(::sortLabel), model.sort.ordinal) { model.sort = SortOrder.entries[it] }
                    Box {
                        WordButton({ more = true }, Glyphs.More, stringResource(R.string.menu_more))
                        DropdownMenu(more, { more = false }) {
                            DropdownMenuItem(
                                { Text(stringResource(if (model.grid) R.string.view_list else R.string.view_grid)) },
                                { more = false; model.grid = !model.grid }, leadingIcon = { iconFor(stringResource(if (model.grid) R.string.view_list else R.string.view_grid))?.let { Icon(it, null) } })
                            val here = stack.current.path
                            val drive = model.volumes.firstOrNull { it.removable && (here == it.path || here.startsWith(it.path + "/")) }
                            val phone = model.volumes.firstOrNull { !it.removable }
                            if (drive != null && phone != null) {
                                DropdownMenuItem({ Text(stringResource(R.string.tr_to_drive)) }, {
                                    more = false
                                    model.transfer = app.avefiles.data.TransferSpec(phone.path, drive.path)
                                }, leadingIcon = { Icon(Glyphs.Transfer, null) })
                                DropdownMenuItem({ Text(stringResource(R.string.tr_from_here)) }, {
                                    more = false
                                    val folder = here.removePrefix(drive.path).trim('/')
                                    model.transfer = app.avefiles.data.TransferSpec(drive.path, phone.path, folders = if (folder.isEmpty()) emptySet() else setOf(folder))
                                }, leadingIcon = { Icon(Glyphs.Transfer, null) })
                            }
                            DropdownMenuItem({ Text(stringResource(R.string.new_folder)) }, { more = false; model.startNewFolder() }, leadingIcon = { Icon(Glyphs.NewFolder, null) })
                            DropdownMenuItem({ Text(stringResource(R.string.menu_select_all)) }, { more = false; model.selectAll() }, leadingIcon = { iconFor(stringResource(R.string.menu_select_all))?.let { Icon(it, null) } })
                            DropdownMenuItem({ Text(stringResource(R.string.info)) }, { more = false; model.details = stack.current.path }, leadingIcon = { iconFor(stringResource(R.string.info))?.let { Icon(it, null) } })
                            DropdownMenuItem(
                                { Text(stringResource(if (model.showHidden) R.string.menu_hide_hidden else R.string.menu_show_hidden)) },
                                { more = false; model.chooseShowHidden(!model.showHidden) }, leadingIcon = { Icon(if (model.showHidden) Glyphs.Eye else Glyphs.EyeOff, null) })
                            DropdownMenuItem(
                                { Text(stringResource(if (model.showSizes) R.string.menu_hide_sizes else R.string.menu_show_sizes)) },
                                { more = false; model.chooseShowSizes(!model.showSizes) }, leadingIcon = { Icon(Glyphs.FolderSize, null) })
                            DropdownMenuItem({ Text(stringResource(R.string.menu_new_window)) }, {
                                more = false
                                context.startActivity(
                                    Intent(context, WindowActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
                                )
                            }, leadingIcon = { Icon(Glyphs.NewWindow, null) })
                        }
                    }
                }
            }
            // The path and the find bar stay where they are, so selecting moves nothing.
            Box {
                Breadcrumbs(model, stack)
                // Out of use while selecting: leaving the folder would strand the selection.
                if (selecting) Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f)).pointerInput(Unit) { detectTapGestures { } })
            }
            if (finding) FindBar(model)
            AnimatedContent(
                targetState = stack,
                contentKey = { it.current.path },
                transitionSpec = { unfold(initialState, targetState, reduced) },
                label = "folders",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { shown ->
                val path = shown.current.path
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = if (path == backPath && !reduced) back.value else 0f
                            scaleX = 1f - 0.12f * p
                            scaleY = 1f - 0.12f * p
                            transformOrigin = TransformOrigin(shown.current.originX, shown.current.originY)
                            shape = RoundedCornerShape((32 * p).dp)
                            clip = p > 0f
                        }
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    FolderSheet(
                        model = model,
                        path = path,
                        canGoUp = shown.canGoUp,
                        targets = targets,
                        hovered = hovered,
                        onOpenFolder = { entry, x, y -> model.openFolder(entry.path, x, y) },
                        onOpenFile = ::openFile,
                    )
                }
            }
        }

        if (selecting) {
            val chosen = model.selection.toList()
            // From the listing already in memory, not the disk: Select all can mean hundreds.
            val shown = (model.listings[stack.current.path] as? FolderResult.Success)?.entries.orEmpty()
            val hasFolder = shown.any { it.isFolder && it.path in model.selection }
            SelectionBar(
                canRename = true,
                onZip = { model.zipping = chosen.sorted() },
                canShare = !hasFolder,
                onCopy = { model.startCarry(move = false) },
                onMove = { model.startCarry(move = true) },
                onRename = { if (chosen.size == 1) model.startRename() else model.renaming = chosen.sorted() },
                onShare = { if (!shareFiles(context, chosen)) model.show(R.string.share_failed) },
                onDelete = model::askDelete,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
            )
        } else if (carry != null && editing == null) {
            CarryDock(
                carry = carry,
                onDrag = { finger ->
                    // Never drop into a row hidden behind the dock.
                    val found = if (dockBounds.contains(finger)) {
                        null
                    } else {
                        targets.entries.firstOrNull {
                            it.key !in carry.paths && it.value.isAttached && it.value.boundsInRoot().contains(finger)
                        }?.key
                    }
                    if (found != hovered) {
                        hovered = found
                        if (found != null) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
                onRelease = {
                    hovered?.let(model::drop)
                    hovered = null
                },
                onPlaced = { dockBounds = it },
                onNewFolder = model::startNewFolder,
                onCancel = model::cancelCarry,
                onDrop = { model.drop(stack.current.path) },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
            )
        }
    }
}

@Composable
private fun SelectionHeader(model: AveFilesViewModel) {
    val count = model.selection.size
    var more by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WordButton(model::clearSelection, Glyphs.Close, stringResource(R.string.action_cancel))
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text(pluralStringResource(R.plurals.selected_count, count, count), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(selectedSize(model.selection.toSet()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        WordButton(model::selectAll, Glyphs.SelectAll, stringResource(R.string.action_select_all), words = false)
        Box {
            WordButton({ more = true }, Glyphs.More, stringResource(R.string.menu_more))
            DropdownMenu(more, { more = false }) {
                model.selection.singleOrNull()?.let { path ->
                    DropdownMenuItem({ Text(stringResource(R.string.details)) }, { more = false; model.details = path }, leadingIcon = { iconFor(stringResource(R.string.details))?.let { Icon(it, null) } })
                    if (FileKinds.of(java.io.File(path).name) == FileKind.AUDIO) {
                        DropdownMenuItem({ Text(stringResource(R.string.edit_audio)) }, { more = false; model.clearSelection(); model.audioEdit = path }, leadingIcon = { iconFor(stringResource(R.string.edit_audio))?.let { Icon(it, null) } })
                    }
                    if (FileKinds.of(java.io.File(path).name) == FileKind.VIDEO) {
                        DropdownMenuItem({ Text(stringResource(R.string.open_in_editor)) }, { more = false; model.clearSelection(); model.videoEdit = path }, leadingIcon = { iconFor(stringResource(R.string.open_in_editor))?.let { Icon(it, null) } })
                    }
                }
                model.selection.singleOrNull()?.takeIf { FileKinds.of(java.io.File(it).name) == FileKind.IMAGE }?.let { path ->
                    DropdownMenuItem({ Text(stringResource(R.string.set_as)) }, { more = false; model.clearSelection(); model.setAs = path }, leadingIcon = { Icon(Glyphs.Image, null) })
                }
                if (count > 1) DropdownMenuItem({ Text(stringResource(R.string.batch_rename)) }, { more = false; model.renaming = model.selection.sorted() }, leadingIcon = { iconFor(stringResource(R.string.batch_rename))?.let { Icon(it, null) } })
                if (model.selection.all { isPhoto(it) && java.io.File(it).isFile }) {
                    listOf(Words.of(R.string.m_111_resize_convert) to ImageTool.RESIZE, Words.of(R.string.m_112_make_pdf) to ImageTool.PDF, Words.of(R.string.m_113_remove_details) to ImageTool.CLEAN).forEach { (label, tool) ->
                        DropdownMenuItem({ Text(label) }, { more = false; model.openImages(tool, model.selection.sorted()) }, leadingIcon = { iconFor(label)?.let { Icon(it, null) } })
                    }
                }
                if (count == 2 && model.selection.all { java.io.File(it).isFile }) {
                    DropdownMenuItem({ Text(stringResource(R.string.ui_compare)) }, { more = false; model.compare(model.selection) }, leadingIcon = { iconFor(Words.of(R.string.w_compare))?.let { Icon(it, null) } })
                }
                DropdownMenuItem({ Text(stringResource(R.string.tg_tags)) }, { more = false; model.tagging = model.selection.sorted() }, leadingIcon = { Icon(Glyphs.Tag, null) })
                DropdownMenuItem({ Text(stringResource(R.string.hide)) }, { more = false; model.hideFiles(model.selection.toList()) }, leadingIcon = { iconFor(stringResource(R.string.hide))?.let { Icon(it, null) } })
                DropdownMenuItem({ Text(stringResource(R.string.move_to_vault)) }, { more = false; model.moveToVault(model.selection.toList()) }, leadingIcon = { iconFor(stringResource(R.string.move_to_vault))?.let { Icon(it, null) } })
            }
        }
    }
}

/** "12 folders · 4 files", or nothing while loading. */
@Composable
private fun summary(model: AveFilesViewModel, path: String): String? {
    val entries = (model.listings[path] as? FolderResult.Success)?.entries ?: return null
    val folders = entries.count { it.isFolder }
    val files = entries.size - folders
    val bytes = entries.sumOf { it.size }
    val total = if (bytes > 0) " · " + android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, bytes) else ""
    return stringResource(
        R.string.folder_summary,
        pluralStringResource(R.plurals.folder_count, folders, folders),
        pluralStringResource(R.plurals.file_count, files, files),
    ) + total
}

/** Opening grows the sheet out of the tapped row; going back folds it into the same row. */
private fun unfold(from: FolderStack, to: FolderStack, reduced: Boolean): ContentTransform {
    if (reduced) return fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade())
    val forward = to.depth > from.depth
    val level = if (forward) to.current else from.current
    val origin = TransformOrigin(level.originX, level.originY)
    val transform = if (forward) {
        (scaleIn(Motion.smooth(), initialScale = 0.7f, transformOrigin = origin) + fadeIn(Motion.quick())) togetherWith
            fadeOut(Motion.smooth())
    } else {
        fadeIn(Motion.smooth()) togetherWith
            (scaleOut(Motion.smooth(), targetScale = 0.7f, transformOrigin = origin) + fadeOut(Motion.smooth()))
    }
    transform.targetContentZIndex = to.depth.toFloat()
    return transform
}

@Composable
private fun folderName(model: AveFilesViewModel, path: String): String {
    val volume = model.volumes.firstOrNull { it.path == path }
    return when {
        volume == null -> File(path).name
        volume.usb -> Words.of(R.string.otg_drive)
        volume.removable -> stringResource(R.string.storage_removable)
        else -> stringResource(R.string.storage_internal)
    }
}

@Composable
private fun Breadcrumbs(model: AveFilesViewModel, stack: FolderStack) {
    if (!stack.canGoUp) return
    val state = rememberLazyListState()
    LaunchedEffect(stack.depth) { state.animateScrollToItem(stack.depth - 1) }
    LazyRow(state = state, verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(stack.levels) { index, level ->
            TextButton(onClick = { model.jumpTo(index) }, enabled = index < stack.depth - 1) {
                Text(folderName(model, level.path), maxLines = 1)
            }
        }
    }
}

@Composable
private fun FolderSheet(
    model: AveFilesViewModel,
    path: String,
    canGoUp: Boolean,
    targets: MutableMap<String, LayoutCoordinates>,
    hovered: String?,
    onOpenFolder: (FileEntry, Float, Float) -> Unit,
    onOpenFile: (FileEntry) -> Unit,
) {
    // Where this sheet sits, so a tapped row can be located inside it.
    var sheet by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val haptics = rememberHaptics()
    val editing = model.editing.takeIf { model.stack?.current?.path == path }
    val error = model.editError?.let { stringResource(it) }

    Box(Modifier.fillMaxSize().onGloballyPositioned { sheet = it }) {
        when (val result = model.listings[path]) {
            null -> Placeholders()
            is FolderResult.Failure -> Message(
                title = File(path).name,
                body = stringResource(
                    when (result.problem) {
                        ReadProblem.MISSING -> R.string.error_missing
                        ReadProblem.NOT_A_FOLDER -> R.string.error_not_folder
                        ReadProblem.NO_ACCESS -> R.string.error_no_access
                    },
                ),
                action = stringResource(if (canGoUp) R.string.error_go_up else R.string.error_retry),
                onAction = { if (canGoUp) model.up() else model.load(path) },
            )

            is FolderResult.Success ->
                if (result.entries.isEmpty() && editing != Editing.NewFolder) {
                    Message(
                        title = stringResource(R.string.folder_empty_title),
                        body = stringResource(R.string.folder_empty_body),
                        action = if (model.carry == null) stringResource(R.string.new_folder) else null,
                        onAction = model::startNewFolder,
                    )
                } else {
                    val entries = model.shown(result.entries)
                    val list = model.scrollState(path)
                    var seenTurn by rememberSaveable { mutableStateOf(model.sortTurn) }
                    LaunchedEffect(model.sortTurn) { if (seenTurn != model.sortTurn) { seenTurn = model.sortTurn; list.scrollToItem(0) } }
                    // Bring the name being typed into view.
                    LaunchedEffect(editing) {
                        val index = when (editing) {
                            Editing.NewFolder -> 0
                            is Editing.Rename -> entries.indexOfFirst { it.path == editing.path }
                            null -> -1
                        }
                        if (index >= 0) list.animateScrollToItem(index)
                    }
                    val playing = model.player.current?.path
                    app.avefiles.ui.FollowPlaying(list, model.playerFull, remember(entries, playing) { entries.indexOfFirst { it.path == playing } })
                    LazyVerticalGrid(
                        columns = Fit(
                            if (model.grid) app.avefiles.data.Options.gridColumns else 1,
                            if (!model.grid) 360.dp else when (app.avefiles.data.Options.gridColumns) { 2 -> 200.dp; 4 -> 104.dp; else -> 140.dp },
                        ),
                        state = list,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                        modifier = Modifier.fillMaxSize().fastScroll(list),
                    ) {
                        if (editing == Editing.NewFolder) {
                            item(key = "new-folder-${model.editSession}", span = { GridItemSpan(maxLineSpan) }) {
                                key(model.editSession) {
                                    NameRow(
                                        kind = FileKind.FOLDER,
                                        initial = "",
                                        selectTo = 0,
                                        error = error,
                                        onChange = model::nameChanged,
                                        onDone = model::commitName,
                                        onCancel = model::stopEditing,
                                    )
                                }
                            }
                        }
                        // One unbroken list: Browse sorts but never splits into headed groups.
                        items(entries, key = { it.path }) { entry ->
                            if (model.grid && !(editing is Editing.Rename && editing.path == entry.path)) {
                                GridCell(
                                    entry, entry.path in model.selection, Modifier.animateItem(),
                                    onClick = {
                                        if (model.selection.isNotEmpty()) model.toggle(entry.path)
                                        else if (entry.isFolder) onOpenFolder(entry, 0.5f, 0.5f)
                                        else if (model.carry == null) onOpenFile(entry)
                                    },
                                    onLongClick = { if (model.carry == null) model.toggle(entry.path) },
                                    note = folderSize(model, entry),
                                )
                                return@items
                            }
                            if (editing is Editing.Rename && editing.path == entry.path) {
                                key(model.editSession) {
                                    NameRow(
                                        kind = entry.kind,
                                        initial = entry.name,
                                        selectTo = FileNames.stemLength(entry.name, entry.isFolder),
                                        error = error,
                                        onChange = model::nameChanged,
                                        onDone = model::commitName,
                                        onCancel = model::stopEditing,
                                    )
                                }
                                return@items
                            }
                            if (entry.isFolder) {
                                DisposableEffect(entry.path) { onDispose { targets.remove(entry.path) } }
                            }
                            EntryRow(
                                entry = entry,
                                size = folderSize(model, entry),
                                selected = entry.path in model.selection,
                                playing = model.player.current?.path == entry.path,
                                target = hovered == entry.path,
                                carried = model.carry?.paths?.contains(entry.path) == true,
                                modifier = Modifier
                                    .animateItem()
                                    .onGloballyPositioned {
                                        if (entry.isFolder) targets[entry.path] = it
                                    },
                                onLongClick = {
                                    if (model.carry == null) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        model.toggle(entry.path)
                                    }
                                },
                                onClick = { row ->
                                    val parent = sheet?.boundsInRoot()
                                    if (model.selection.isNotEmpty()) {
                                        model.toggle(entry.path)
                                    } else if (!entry.isFolder) {
                                        if (model.carry == null) onOpenFile(entry)
                                    } else if (parent == null || row == null || parent.height <= 0f) {
                                        onOpenFolder(entry, 0.5f, 0.5f)
                                    } else {
                                        val tapped = row.boundsInRoot().center
                                        onOpenFolder(
                                            entry,
                                            (tapped.x - parent.left) / parent.width,
                                            (tapped.y - parent.top) / parent.height,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
        }
    }
}

/** Loading rows in the final layout, replaced in place by the real ones. */
@Composable
private fun Placeholders() {
    val block = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(Modifier.fillMaxSize().padding(ListPadding)) {
        repeat(7) { index ->
            Row(Modifier.fillMaxWidth().height(68.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(block))
                Spacer(Modifier.width(14.dp))
                Box(
                    Modifier
                        .fillMaxWidth(if (index % 2 == 0) 0.7f else 0.5f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(block),
                )
            }
        }
    }
}
