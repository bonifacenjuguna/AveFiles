package app.avefiles.ui.actions

import app.avefiles.ui.TagDot
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import app.avefiles.data.TagStore
import app.avefiles.core.SavedSearch
import app.avefiles.ui.TagLine
import app.avefiles.ui.TagDots
import app.avefiles.ui.screens.SearchAges
import app.avefiles.ui.screens.describe
import androidx.compose.material3.LocalContentColor
import app.avefiles.data.isPhoto
import app.avefiles.ui.selectedSize
import app.avefiles.ui.sortHeading

import app.avefiles.ImageTool
import app.avefiles.Words
import app.avefiles.ui.Fit
import app.avefiles.ui.IconAct
import app.avefiles.ui.Pick
import app.avefiles.ui.WordButton
import app.avefiles.ui.screens.DeviceTag
import app.avefiles.core.FileKinds
import app.avefiles.core.Headings

import app.avefiles.ui.autoFocus
import app.avefiles.ui.fastScroll
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import app.avefiles.ui.rememberChoice
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.ui.openFile
import app.avefiles.data.shareFiles
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.screens.Thumb
import app.avefiles.ui.NowPlayingName
import app.avefiles.ui.SelectMark
import app.avefiles.ui.SelectionWash
import app.avefiles.ui.SortButton
import app.avefiles.ui.sortLabel
import app.avefiles.core.Arrange
import app.avefiles.core.SortOrder
import app.avefiles.ui.theme.Motion
import app.avefiles.core.FileEntry
import app.avefiles.core.FileKind
import java.io.File

/** Folder tabs, date sections, list or zoomable grid, and actions on a selection. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CollectionPage(model: AveFilesViewModel) {
    var last by remember { mutableStateOf<Pair<Int, List<FileEntry>>?>(null) }
    model.collection?.let { last = it }
    fun leave() {
        model.clearSelection()
        model.collection = null
    }
    // Added when the page opens, so it comes before the folders and tools underneath.
    if (model.collection != null) BackHandler {
        if (model.selection.isNotEmpty()) model.clearSelection() else leave()
    }
    AnimatedVisibility(
        model.collection != null,
        enter = scaleIn(Motion.smooth(), 0.85f, TransformOrigin(0.5f, 0.7f)) + fadeIn(Motion.quick()),
        exit = scaleOut(Motion.quick(), 0.9f) + fadeOut(Motion.quick()),
    ) {
        val (title, all) = last ?: return@AnimatedVisibility
        val context = LocalContext.current
        var query by remember(title) { mutableStateOf("") }
        var searching by remember(title) { mutableStateOf(title == R.string.find) }
        var folder by remember(title) { mutableStateOf<String?>(null) }
        // Back closes the search bar first. The Find page is all search, so there it leaves.
        if (searching && title != R.string.find && model.collection != null && model.selection.isEmpty()) {
            BackHandler { searching = false; query = "" }
        }
        // Kept per page, by name because resource numbers change between builds.
        val key = context.resources.getResourceEntryName(title)
        var orderAt by rememberChoice("sort_$key", SortOrder.NEWEST.ordinal)
        val order = SortOrder.entries.getOrElse(orderAt) { SortOrder.NEWEST }
        var columns by rememberChoice("columns_$key", 3)
        var layout by rememberChoice("layout_$key", -1) // -1 automatic, 0 list, 1 tiles

        // Deleted files drop out as soon as the storage changes.
        // Checked off the main thread, so a large library does not stall the page.
        val checked by androidx.compose.runtime.key(title) {
            produceState<Pair<List<FileEntry>, List<FileEntry>>?>(null, all, model.revision) {
                value = all to kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { all.filter { File(it.path).exists() } }
            }
        }
        // Until the check has caught up with a new list, show that list rather than the old, empty one.
        val present = checked?.takeIf { it.first === all }?.second ?: all
        val search = title == R.string.find
        var kind by remember(title) { mutableStateOf<FileKind?>(null) }
        val tagPage = title == R.string.tag_page
        val book = TagStore.book
        var wanted by remember(title) { mutableStateOf(emptySet<Long>()) }
        var days by remember(title) { mutableStateOf(0) }
        var scope by remember(title) { mutableStateOf("") }
        // A tag deleted since it was picked no longer narrows anything.
        val tagged = wanted.filter { book.tag(it) != null }.toSet()
        val asked = SavedSearch(0, "", query.trim(), kind, tagged, scope, days)
        // A saved search fills the page in one go.
        LaunchedEffect(model.pendingSearch, title) {
            val next = model.pendingSearch
            if (search && next != null) {
                query = next.query
                kind = next.kind
                wanted = next.tags
                days = next.days
                scope = next.folder
                searching = true
                folder = null
                model.pendingSearch = null
            }
        }
        // Search stays on its history until something is asked for.
        val idle = search && asked.empty
        val history = remember { context.getSharedPreferences("search", 0) }
        var past by remember { mutableStateOf(history.getString("past", "").orEmpty().split('\n').filter { it.isNotBlank() }) }
        fun keep(list: List<String>) {
            past = list
            history.edit().putString("past", list.joinToString("\n")).apply()
        }
        fun savePast() {
            val text = query.trim()
            if (search && text.isNotEmpty()) keep((listOf(text) + past.filter { !it.equals(text, true) }).take(20))
        }
        // A tag's list drops a file as soon as the tag is taken off it.
        val listed = remember(present, book, tagPage, model.collectionTag) {
            if (tagPage) present.filter { model.collectionTag in book.idsOf(it.path) } else present
        }
        val folders = remember(listed) {
            listed.groupingBy { File(it.path).parent.orEmpty() }.eachCount().entries.sortedByDescending { it.value }
        }
        // If the last file of the chosen folder leaves, show everything again.
        LaunchedEffect(folders) { if (folder != null && folders.none { it.key == folder }) folder = null }
        val entries = remember(listed, folder, asked, order, idle, book) {
            val now = System.currentTimeMillis()
            val kept = if (idle) emptyList() else listed.filter {
                (folder == null || File(it.path).parent == folder) &&
                    if (search) asked.matches(it.path, it.name, it.modified, book.idsOf(it.path), now)
                    else (kind == null || it.kind == kind) && app.avefiles.core.Letters.contains(it.name, query.trim())
            }
            kept.sortedWith(compareBy<FileEntry> { !it.isFolder }.then(Arrange.files(order)))
        }
        var drives by rememberChoice("drive_order", 0) // 0 mixed, 1 internal first, 2 drives first
        fun onDrive(path: String) = app.avefiles.data.StorageVolumes.known.any { it.removable && path.startsWith(it.path + "/") }
        val mixed = listed.any { onDrive(it.path) } && listed.any { !onDrive(it.path) }
        val placed = remember(entries, drives, mixed) {
            if (!mixed || drives == 0) entries else entries.sortedBy { onDrive(it.path) == (drives == 1) }
        }
        val today = stringResource(R.string.today)
        val yesterday = stringResource(R.string.yesterday)
        val sections = remember(placed, order) {
            Headings.runs(placed) {
                sortHeading(order, it.name, it.extension, it.modified, it.size, today, yesterday, it.isFolder)
            }
        }
        val visual = listed.isNotEmpty() && listed.all { it.kind == FileKind.IMAGE || it.kind == FileKind.VIDEO }
        val tiles = layout == 1 || (layout == -1 && (title == R.string.only_images || title == R.string.only_videos))
        val songs = entries.filter { it.kind == FileKind.AUDIO }
        val selecting = model.selection.isNotEmpty()

        fun open(entry: FileEntry) {
            if (!selecting) savePast()
            when {
                selecting -> model.toggle(entry.path)
                entry.isFolder -> model.volumes.firstOrNull { entry.path.startsWith(it.path) }?.let {
                    leave()
                    model.browse(it.path, entry.path)
                }
                else -> model.openFile(entry, entries)
            }
        }

        // The Surface also stops touches reaching the screen underneath.
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    WordButton({ if (selecting) model.clearSelection() else leave() }, if (selecting) Glyphs.Close else Glyphs.Back, stringResource(if (selecting) R.string.action_cancel else R.string.back))
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(
                            if (selecting) pluralStringResource(R.plurals.selected_count, model.selection.size, model.selection.size)
                            else model.collectionTag?.takeIf { tagPage }?.let { book.tag(it)?.name } ?: stringResource(title),
                            style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (selecting) Text(
                            selectedSize(model.selection.toSet()),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                        )
                        if (!selecting && entries.isNotEmpty()) Text(
                            "${Words.count(R.plurals.item_count, entries.size)} · ${Formatter.formatFileSize(context, entries.sumOf { it.size })}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (!selecting) {
                        WordButton({ searching = !searching; query = "" }, Glyphs.Search, stringResource(R.string.find))
                        SortButton(SortOrder.entries.map(::sortLabel), order.ordinal) { orderAt = it }
                        var options by remember { mutableStateOf(false) }
                        Box {
                            WordButton({ options = true }, Glyphs.More, stringResource(R.string.s_3_more))
                            DropdownMenu(options, { options = false }) {
                                DropdownMenuItem(
                                    { Text(stringResource(if (tiles) R.string.view_list else R.string.view_grid)) },
                                    { options = false; layout = if (tiles) 0 else 1 },
                                    leadingIcon = { Icon(if (tiles) Glyphs.Rows else Glyphs.Grid, null) },
                                )
                                DropdownMenuItem(
                                    { Text(stringResource(R.string.action_select_all)) },
                                    { options = false; entries.forEach { if (it.path !in model.selection) model.toggle(it.path) } },
                                    leadingIcon = { Icon(Glyphs.SelectAll, null) },
                                )
                            }
                        }
                    }
                    if (selecting) {
                        val chosen = entries.filter { it.path in model.selection }
                        val music = chosen.filter { it.kind == FileKind.AUDIO }
                        var more by remember { mutableStateOf(false) }
                        WordButton({ entries.forEach { if (it.path !in model.selection) model.toggle(it.path) } }, Glyphs.SelectAll, stringResource(R.string.action_select_all), words = false)
                        Box {
                            WordButton({ more = true }, Glyphs.More, stringResource(R.string.info))
                            DropdownMenu(more, { more = false }) {
                                @Composable
                                fun item(label: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, act: () -> Unit) =
                                    DropdownMenuItem({ Text(stringResource(label)) }, { more = false; act() }, leadingIcon = { Icon(icon, null, tint = if (icon === Glyphs.StarFilled) Glyphs.LikedBlue else LocalContentColor.current) })
                                val liked = chosen.isNotEmpty() && chosen.all { it.path in model.favorites }
                                item(if (liked) R.string.starred else R.string.favorite_short, if (liked) Glyphs.StarFilled else Glyphs.Star) {
                                    // All liked already: the same button takes the like away.
                                    chosen.filter { liked || it.path !in model.favorites }.forEach { model.toggleFavorite(it.path) }
                                    model.clearSelection()
                                }
                                if (music.isNotEmpty()) {
                                    item(R.string.play, Glyphs.Play) { model.clearSelection(); model.player.play(music, 0) }
                                    item(R.string.add_to_playlist, Glyphs.Playlist) { model.clearSelection(); model.audioPage = AudioPage.AddTo(music.map { it.path }) }
                                    item(R.string.play_next, Glyphs.Plus) { model.clearSelection(); model.player.playNext(music) }
                                    if (music.size > 1) item(R.string.shuffle, Glyphs.Shuffle) { model.clearSelection(); model.player.play(music.shuffled(), 0) }
                                }
                                item(R.string.tg_tags, Glyphs.Tag) { model.tagging = chosen.map { it.path } }
                                if (chosen.isNotEmpty() && chosen.all { isPhoto(it.path) }) {
                                    listOf(Triple(Words.of(R.string.m_111_resize_convert), Glyphs.Resize, ImageTool.RESIZE), Triple(Words.of(R.string.m_112_make_pdf), Glyphs.Document, ImageTool.PDF), Triple(Words.of(R.string.m_113_remove_details), Glyphs.Wand, ImageTool.CLEAN)).forEach { (label, icon, tool) ->
                                        DropdownMenuItem({ Text(label) }, { more = false; model.openImages(tool, chosen.map { it.path }) }, leadingIcon = { Icon(icon, null, tint = if (icon === Glyphs.StarFilled) Glyphs.LikedBlue else LocalContentColor.current) })
                                    }
                                }
                                if (chosen.size == 2) DropdownMenuItem({ Text(stringResource(R.string.ui_compare)) }, { more = false; model.compare(chosen.map { it.path }) }, leadingIcon = { Icon(Glyphs.Copy, null) })
                                if (chosen.size == 1) item(R.string.info, Glyphs.Info) { model.details = chosen.first().path }
                                if (chosen.size == 1 && chosen.first().kind == FileKind.IMAGE) item(R.string.set_as, Glyphs.Image) { model.clearSelection(); model.setAs = chosen.first().path }
                                if (chosen.size == 1 && FileKinds.of(chosen.first().path) == FileKind.AUDIO) item(R.string.set_as, Glyphs.Bell) { model.setAs = chosen.first().path }
                                item(R.string.move_to_vault, Glyphs.Lock) { model.moveToVault(chosen.map { it.path }) }
                            }
                        }
                    }
                }
                AnimatedVisibility(searching) {
                    OutlinedTextField(
                        query, { query = it }, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).autoFocus(), singleLine = true,
                        shape = androidx.compose.foundation.shape.CircleShape, placeholder = { Text(stringResource(R.string.search_hint)) },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { savePast() }),
                    )
                }
                if (searching) app.avefiles.ui.screens.PathCard(model, query)
                // Albums as small prints.
                if (folders.size > 1 && !idle) LazyRow(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(listOf<String?>(null) + folders.map { it.key }) { path ->
                        Column(Modifier.width(60.dp).clickable { folder = path }, horizontalAlignment = Alignment.CenterHorizontally) {
                            listed.firstOrNull { path == null || File(it.path).parent == path }?.let {
                                Thumb(it, Modifier.size(52.dp).border(if (folder == path) 3.dp else 0.dp, if (folder == path) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(10.dp)).padding(3.dp).clip(RoundedCornerShape(8.dp)))
                            }
                            Text(path?.let { File(it).name } ?: stringResource(R.string.all), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                val films = entries.filter { it.kind == FileKind.VIDEO }
                // Downloads is a folder of files, not something to play through.
                val downloads = title == R.string.place_downloads
                // Pages holding several types get one row of filters instead of stacked play buttons.
                val mixed = search || (listed.any { it.kind == FileKind.AUDIO } && listed.any { it.kind == FileKind.VIDEO })
                if (mixed) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        FileKind.IMAGE to R.string.only_images, FileKind.VIDEO to R.string.only_videos, FileKind.AUDIO to R.string.only_audio,
                        FileKind.DOCUMENT to R.string.only_docs, FileKind.APP to R.string.apps, FileKind.ARCHIVE to R.string.archives,
                    ).forEach { (type, label) ->
                        Pick(kind == type, stringResource(label), Glyphs.of(type)) { kind = if (kind == type) null else type; folder = null }
                    }
                }
                if (search) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!idle) {
                        val saved = book.saved(asked)
                        Pick(saved != null, saved?.name ?: stringResource(R.string.tg_save), Glyphs.Save) {
                            savePast()
                            model.savingSearch = asked.copy(name = query.trim().ifEmpty { describe(asked) })
                        }
                    }
                    Box {
                        var ages by remember { mutableStateOf(false) }
                        Pick(days != 0, stringResource((SearchAges.firstOrNull { it.first == days } ?: SearchAges.first()).second), Glyphs.History) { ages = true }
                        DropdownMenu(ages, { ages = false }) {
                            SearchAges.forEach { (value, label) -> DropdownMenuItem({ Text(stringResource(label)) }, { ages = false; days = value }) }
                        }
                    }
                    if (scope.isNotEmpty()) Pick(true, Words.of(R.string.tg_in, File(scope).name), Glyphs.Close) { scope = "" }
                    book.tags.forEach { tag ->
                        val on = tag.id in tagged
                        TagPick(on, tag.name, tag.colour) { wanted = if (on) tagged - tag.id else tagged + tag.id }
                    }
                }
                if (idle && book.searches.isNotEmpty()) {
                    Text(stringResource(R.string.tg_searches), Modifier.padding(start = 20.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        book.searches.forEach { Pick(false, it.name, Glyphs.Search) { model.pendingSearch = it } }
                    }
                }
                if (idle) Text(stringResource(R.string.tg_hint), Modifier.padding(horizontal = 20.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!mixed && !downloads && songs.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ model.player.play(songs, 0) }, enabled = !selecting) { Text(stringResource(R.string.play_all)) }
                    OutlinedButton({ model.audioPage = AudioPage.Playlists }, enabled = !selecting) { Text(stringResource(R.string.playlists)) }
                    OutlinedButton({ model.audioPage = AudioPage.History }, enabled = !selecting) { Text(stringResource(R.string.history)) }
                }
                if (!mixed && !downloads && films.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ model.video.open(films, 0) }, enabled = !selecting) { Text(stringResource(R.string.play_all)) }
                    OutlinedButton({ model.video.open(films.shuffled(), 0) }, enabled = !selecting) { Text(stringResource(R.string.shuffle)) }
                    OutlinedButton({ model.audioPage = AudioPage.Watching }, enabled = !selecting) { Text(stringResource(R.string.continue_watching)) }
                }
                if (idle && past.isNotEmpty()) Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.history), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconAct({ keep(emptyList()) }, label = stringResource(R.string.clear_history))
                }
                if (idle) androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(past, key = { it }) { text ->
                        Row(Modifier.fillMaxWidth().clickable { query = text }.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(text, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            WordButton({ keep(past - text) }, Glyphs.Close, stringResource(R.string.remove_label))
                        }
                    }
                }
                if (model.pageLoading && !idle) LinearProgressIndicator(Modifier.fillMaxWidth())
                else if (entries.isEmpty() && !idle) Text(stringResource(R.string.nothing_yet), Modifier.padding(16.dp))

                val grid = rememberLazyGridState()
                var sortedBy by remember { mutableStateOf(order) }
                LaunchedEffect(order) { if (sortedBy != order) { sortedBy = order; grid.scrollToItem(0) } }
                val playing = model.player.current?.path
                // Headings are items too, so they count towards the song's place.
                val playingAt = remember(sections, playing) {
                    var before = 0
                    var found = -1
                    for ((heading, files) in sections) {
                        if (heading.isNotEmpty()) before++
                        val at = files.indexOfFirst { it.path == playing }
                        if (at >= 0) { found = before + at; break }
                        before += files.size
                    }
                    found
                }
                app.avefiles.ui.FollowPlaying(grid, model.playerFull, playingAt)
                LazyVerticalGrid(
                    Fit(if (tiles) columns else 1, if (tiles) (390 / columns).dp else 360.dp),
                    state = grid,
                    // Pinch to change how many tiles fit across.
                    modifier = Modifier.weight(1f).fastScroll(grid, if (model.player.current != null) 180.dp else 0.dp).pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var zoom = 1f
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.size > 1) {
                                    zoom *= event.calculateZoom()
                                    if (zoom > 1.25f || zoom < 0.8f) {
                                        columns = (columns + if (zoom > 1f) -1 else 1).coerceIn(2, 5)
                                        zoom = 1f
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (mixed) item(key = "drives", span = { GridItemSpan(maxLineSpan) }) {
                        Row {
                            val label = listOf(R.string.drives_mixed, R.string.drives_internal, R.string.drives_first)[drives.coerceIn(0, 2)]
                            WordButton({ drives = (drives + 1) % 3 }, Glyphs.Down, stringResource(label))
                        }
                    }
                    sections.forEachIndexed { at, (heading, files) ->
                        if (heading.isNotEmpty()) item(key = "h:$at:$heading", span = { GridItemSpan(maxLineSpan) }) {
                            Row(Modifier.animateItem().padding(start = 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(heading, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                WordButton({
                                    val missing = files.filter { it.path !in model.selection }
                                    (if (missing.isEmpty()) files else missing).forEach { model.toggle(it.path) }
                                }, Glyphs.SelectAll, stringResource(R.string.action_select_all), words = false)
                            }
                        }
                        items(files, key = { it.path }) { entry ->
                            val selected = entry.path in model.selection
                            val size = Formatter.formatShortFileSize(context, entry.size)
                            val press = Modifier.animateItem().combinedClickable(
                                hapticFeedbackEnabled = app.avefiles.ui.Haptics.on,
                                onClick = { open(entry) }, onLongClick = { model.toggle(entry.path) },
                            )
                            if (tiles) {
                                Box(press.aspectRatio(1f).clip(RoundedCornerShape(if (selected) 32.dp else 14.dp))) {
                                    Thumb(entry, Modifier.fillMaxSize())
                                    TagDots(entry.path, Modifier.align(Alignment.TopStart))
                                    if (onDrive(entry.path)) Box(Modifier.align(Alignment.BottomStart).padding(4.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(6.dp))) {
                                        DeviceTag(entry.path)
                                    }
                                    Text(
                                        size,
                                        Modifier.align(Alignment.TopEnd).padding(6.dp)
                                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                        color = Color.White, style = MaterialTheme.typography.labelSmall,
                                    )
                                    if (selected) Box(Modifier.fillMaxSize().background(SelectionWash))
                                    if (selecting) SelectMark(selected, Modifier.align(Alignment.BottomEnd))
                                }
                            } else {
                                Row(
                                    press.clip(RoundedCornerShape(24.dp))
                                        .background(if (selected) SelectionWash else Color.Transparent)
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Thumb(entry, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                        if (entry.path == model.player.current?.path) NowPlayingName(entry.name, Modifier.fillMaxWidth())
                                        else Text(entry.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                                        DeviceTag(entry.path)
                                        TagLine(entry.path)
                                        Text(
                                            "$size, ${app.avefiles.Words.ago(entry.modified)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (selecting) {
                                        SelectMark(selected)
                                    } else {
                                        Box {
                                            var more by remember { mutableStateOf(false) }
                                            WordButton({ more = true }, Glyphs.More, stringResource(R.string.info))
                                            DropdownMenu(more, { more = false }) {
                                                @Composable
                                                fun item(label: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, act: () -> Unit) =
                                                    DropdownMenuItem({ Text(stringResource(label)) }, { more = false; act() }, leadingIcon = { Icon(icon, null, tint = if (icon === Glyphs.StarFilled) Glyphs.LikedBlue else LocalContentColor.current) })
                                                item(R.string.action_rename, Glyphs.Rename) { model.startNaming(entry.path) }
                                                item(R.string.zip_short, Glyphs.Archive) { model.zipping = listOf(entry.path) }
                                                item(R.string.info, Glyphs.Info) { model.details = entry.path }
                                                item(R.string.tg_tags, Glyphs.Tag) { model.tagging = listOf(entry.path) }
                                                if (entry.kind == FileKind.IMAGE) item(R.string.set_as, Glyphs.Image) { model.setAs = entry.path }
                                                if (FileKinds.of(entry.path) == FileKind.AUDIO) item(R.string.set_as, Glyphs.Bell) { model.setAs = entry.path }
                                                if (FileKinds.of(entry.name) == FileKind.AUDIO) item(R.string.edit_audio, Glyphs.Scissors) { model.audioEdit = entry.path }
                                                if (FileKinds.of(entry.name) == FileKind.VIDEO) item(R.string.open_in_editor, Glyphs.Edit) { model.videoEdit = entry.path }
                                                item(R.string.share, Glyphs.Share) { shareFiles(context, listOf(entry.path)) }
                                                item(if (entry.path in model.favorites) R.string.starred else R.string.favorite_short, if (entry.path in model.favorites) Glyphs.StarFilled else Glyphs.Star) { model.toggleFavorite(entry.path) }
                                                item(R.string.move_to_vault, Glyphs.Lock) { model.moveToVault(listOf(entry.path)) }
                                                item(R.string.delete_label, Glyphs.Trash) { model.toggle(entry.path); model.askDelete() }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // The same bar as Browse, held clear of the music card.
                if (selecting) {
                    val chosen = entries.filter { it.path in model.selection }
                    val paths = chosen.map { it.path }
                    fun carry(move: Boolean) {
                        val first = paths.firstOrNull() ?: return
                        val root = model.volumes.firstOrNull { first.startsWith(it.path) } ?: return
                        model.collection = null
                        model.browse(root.path, File(first).parent ?: root.path)
                        paths.forEach { model.toggle(it) }
                        model.startCarry(move)
                    }
                    SelectionBar(
                        canRename = paths.isNotEmpty(),
                        canShare = chosen.none { it.isFolder },
                        onCopy = { carry(false) },
                        onMove = { carry(true) },
                        onRename = { if (paths.size == 1) model.startNaming(paths.first()) else model.renaming = paths.sorted() },
                        onShare = { if (!shareFiles(context, paths)) model.show(R.string.problem_failed) },
                        onDelete = model::askDelete,
                        onZip = { model.zipping = paths.sorted() },
                        modifier = Modifier.padding(bottom = dockRoom(96, 0).dp),
                    )
                }
                Spacer(Modifier.navigationBarsPadding())
            }
        }
    }
}

/** A filter chip that leads with the tag itself. */
@Composable
private fun TagPick(chosen: Boolean, label: String, colour: Int, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(vertical = 3.dp).clip(CircleShape)
            .background(if (chosen) colors.primary else colors.onSurface.copy(alpha = 0.08f))
            .selectable(chosen, role = Role.Checkbox, onClick = click)
            .heightIn(min = 36.dp).padding(horizontal = 14.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        TagDot(colour, 18.dp, Modifier.padding(end = 8.dp))
        Text(label, color = if (chosen) colors.onPrimary else colors.onSurface, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge)
    }
}
