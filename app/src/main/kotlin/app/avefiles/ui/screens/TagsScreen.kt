package app.avefiles.ui.screens

import app.avefiles.ui.actions.dockRoom
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import app.avefiles.ui.actions.RedButton
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.FileKind
import app.avefiles.core.SavedSearch
import app.avefiles.core.Tag
import app.avefiles.data.TagStore
import app.avefiles.ui.TagDot
import app.avefiles.ui.WordButton
import app.avefiles.ui.actions.SearchNameSheet
import app.avefiles.ui.actions.TagEditSheet
import app.avefiles.ui.icons.Glyphs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The choices for "changed within", in days; 0 is any time. */
val SearchAges = listOf(0 to R.string.tg_any_time, 7 to R.string.tg_days_7, 30 to R.string.tg_days_30, 365 to R.string.tg_days_365)

private fun kindName(kind: FileKind) = when (kind) {
    FileKind.IMAGE -> R.string.only_images
    FileKind.VIDEO -> R.string.only_videos
    FileKind.AUDIO -> R.string.only_audio
    FileKind.DOCUMENT -> R.string.only_docs
    FileKind.APP -> R.string.apps
    FileKind.ARCHIVE -> R.string.archives
    FileKind.FOLDER -> R.string.w_folder
    FileKind.OTHER -> R.string.others
}

/** What a search asks for, in words: "report · Documents · Work · Last 30 days". */
fun describe(search: SavedSearch): String = listOfNotNull(
    search.query.trim().takeIf { it.isNotEmpty() },
    search.kind?.let { Words.of(kindName(it)) },
    *TagStore.book.tags.filter { it.id in search.tags }.map { it.name }.toTypedArray(),
    SearchAges.firstOrNull { it.first == search.days && it.first != 0 }?.let { Words.of(it.second) },
    search.folder.takeIf { it.isNotEmpty() }?.let { Words.of(R.string.tg_in, File(it).name) },
).joinToString(" · ")

/** Every tag and saved search. Opening either lists its files over this page. */
@Composable
fun TagsScreen(model: AveFilesViewModel) {
    // A result list opened from here takes Back first.
    BackHandler(enabled = model.collection == null) { model.tagsOpen = false }
    val book = TagStore.book
    var editing by remember { mutableStateOf<Tag?>(null) }
    var making by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<SavedSearch?>(null) }
    // Counted against the disk, so files in the Trash or on an unplugged card are left out.
    val counts by produceState(emptyMap<Long, Int>(), book.files, model.revision) {
        value = withContext(Dispatchers.IO) {
            val here = book.files.filterKeys { File(it).exists() }.values
            book.tags.associate { tag -> tag.id to here.count { tag.id in it } }
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Page(
            stringResource(R.string.tg_title), { model.tagsOpen = false },
            below = dockRoom(),
            actions = { Circle(Glyphs.Plus, stringResource(R.string.tg_new)) { making = true } },
        ) {
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "tags") { Heading(stringResource(R.string.tg_tags)) }
                if (book.tags.isEmpty()) item(key = "no-tags") { Hint(Glyphs.Tag, stringResource(R.string.tg_none)) }
                items(book.tags, key = { "t${it.id}" }) { tag ->
                    val count = Words.count(R.plurals.item_count, counts[tag.id] ?: 0)
                    Entry(
                        { TagDot(tag.colour, 34.dp) }, tag.name, count,
                        Modifier.animateItem().clickable { model.openTag(tag.id) },
                    ) {
                        RowMenu(
                            stringResource(R.string.tg_edit), { editing = tag },
                            stringResource(R.string.tg_delete), stringResource(R.string.tg_keep),
                        ) { TagStore.change { it.delete(tag.id) } }
                    }
                }
                item(key = "searches") { Heading(stringResource(R.string.tg_searches)) }
                if (book.searches.isEmpty()) item(key = "no-searches") { Hint(Glyphs.Search, stringResource(R.string.tg_no_searches)) }
                items(book.searches, key = { "s${it.id}" }) { search ->
                    Entry(
                        { Icon(Glyphs.Search, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        search.name, describe(search),
                        Modifier.animateItem().clickable { model.runSearch(search) },
                    ) {
                        RowMenu(
                            stringResource(R.string.tg_rename_search), { renaming = search },
                            stringResource(R.string.tg_delete_search), null,
                        ) { TagStore.change { it.drop(search.id) } }
                    }
                }
            }
        }
    }
    if (making) TagEditSheet(null) { making = false }
    editing?.let { tag -> TagEditSheet(tag) { editing = null } }
    renaming?.let { search -> SearchNameSheet(search) { renaming = null } }
}

@Composable
private fun Heading(text: String) {
    Text(
        text, Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** An empty section: its own mark, then what to do. */
@Composable
private fun Hint(icon: ImageVector, text: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A flat row: the mark, a large name with its detail, and the menu. No lines and no boxes. */
@Composable
private fun Entry(mark: @Composable () -> Unit, name: String, detail: String, modifier: Modifier, menu: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp), Alignment.Center) { mark() }
        Column(Modifier.weight(1f).padding(horizontal = 18.dp)) {
            Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        menu()
    }
}

/** Edit or delete. */
@Composable
private fun RowMenu(edit: String, onEdit: () -> Unit, delete: String, note: String?, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        WordButton({ open = true }, Glyphs.More, stringResource(R.string.menu_more), words = false)
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(edit) }, { open = false; onEdit() }, leadingIcon = { Icon(Glyphs.Edit, null) })
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RedButton(delete, Modifier.fillMaxWidth()) { open = false; onDelete() }
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
