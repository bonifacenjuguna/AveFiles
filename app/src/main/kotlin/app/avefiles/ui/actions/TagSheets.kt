@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.avefiles.ui.actions

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.SavedSearch
import app.avefiles.core.Tag
import app.avefiles.core.TagBook
import app.avefiles.core.TagProblem
import app.avefiles.data.TagStore
import app.avefiles.ui.TagColourNames
import app.avefiles.ui.TagDot
import app.avefiles.ui.autoFocus
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.screens.Circle
import app.avefiles.ui.theme.Motion
import java.io.File

/** The tag sheet and the search-naming sheet, shown over whichever screen asked. */
@Composable
fun TagSheets(model: AveFilesViewModel) {
    if (model.lock.locked) return
    model.tagging?.takeIf { it.isNotEmpty() }?.let { TagSheet(model, it) }
    model.savingSearch?.let { draft -> SearchNameSheet(draft) { model.savingSearch = null } }
}

@Composable
private fun Sheet(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.imePadding().padding(horizontal = 20.dp).padding(bottom = 16.dp), content = content)
    }
}

/** Ticks apply at once, so closing the sheet by any route keeps them. */
@Composable
private fun TagSheet(model: AveFilesViewModel, paths: List<String>) {
    val close = { model.tagging = null }
    var making by remember(paths) { mutableStateOf(false) }
    Sheet(close) {
        val book = TagStore.book
        if (making) {
            BackHandler { making = false }
            TagForm(null) { name, colour ->
                val id = TagStore.newId()
                TagStore.change { it.add(id, name, colour).mark(paths, id, true) }
                making = false
            }
            return@Sheet
        }
        Text(stringResource(R.string.tg_tags), style = MaterialTheme.typography.titleMedium)
        Text(
            if (paths.size == 1) File(paths.first()).name else Words.count(R.plurals.item_count, paths.size),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
        )
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            book.tags.forEach { tag ->
                val have = paths.count { tag.id in book.idsOf(it) }
                val state = when (have) {
                    0 -> ToggleableState.Off
                    paths.size -> ToggleableState.On
                    else -> ToggleableState.Indeterminate
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                        // A part-ticked tag is completed first; a full one is removed.
                        .triStateToggleable(state, role = Role.Checkbox) { TagStore.change { it.mark(paths, tag.id, state != ToggleableState.On) } },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TagDot(tag.colour, 24.dp)
                    Text(tag.name, Modifier.weight(1f).padding(horizontal = 16.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TriStateCheckbox(state, null, Modifier.padding(end = 4.dp))
                }
            }
            // The folder's name is often the tag wanted, such as "School" or "Camera".
            val folder = File(paths.first()).parentFile?.name.orEmpty()
            val suggest = book.clean(folder).takeIf {
                book.problem(it) == null && paths.all { path -> File(path).parentFile?.name == folder } && model.volumes.none { v -> v.path == File(paths.first()).parent }
            }
            if (suggest != null) ActionRow(Glyphs.Sparkles, Words.of(R.string.tg_suggest, suggest)) {
                val id = TagStore.newId()
                TagStore.change { it.add(id, suggest, nextColour(it)).mark(paths, id, true) }
            }
            ActionRow(Glyphs.Plus, stringResource(R.string.tg_new)) { making = true }
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), Alignment.Center) {
            Circle(Glyphs.Check, stringResource(R.string.tg_done)) { close() }
        }
    }
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, run: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = run),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        Text(label, Modifier.padding(start = 14.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The colour used least, so new tags stay easy to tell apart. */
private fun nextColour(book: TagBook) = (0 until TagBook.COLOURS).minBy { c -> book.tags.count { it.colour == c } }

/** Name and colour, for a new tag or an existing one. */
@Composable
private fun ColumnScope.TagForm(tag: Tag?, save: (String, Int) -> Unit) {
    var name by remember { mutableStateOf(tag?.name.orEmpty()) }
    var colour by remember { mutableIntStateOf(tag?.colour ?: nextColour(TagStore.book)) }
    val problem = TagStore.book.problem(name, except = tag?.id)
    fun done() { if (problem == null) save(name, colour) }
    Text(stringResource(if (tag == null) R.string.tg_new else R.string.tg_edit), style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        name, { name = it.take(TagBook.MAX_NAME) }, Modifier.fillMaxWidth().padding(vertical = 12.dp).autoFocus(),
        label = { Text(stringResource(R.string.tg_name)) }, singleLine = true,
        isError = problem == TagProblem.TAKEN,
        supportingText = if (problem == TagProblem.TAKEN) { { Text(stringResource(R.string.tg_taken)) } } else null,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { done() }),
    )
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        (0 until TagBook.COLOURS).forEach { c ->
            val label = stringResource(TagColourNames[c])
            Box(
                Modifier.weight(1f).aspectRatio(1f)
                    .selectable(c == colour, role = Role.RadioButton) { colour = c }
                    .semantics { contentDescription = label },
                Alignment.Center,
            ) {
                val chosen = c == colour
                val size by animateDpAsState(if (chosen) 36.dp else 26.dp, Motion.playful(), label = "tag")
                TagDot(c, size)
                // Sits on the body of the tag, clear of its hole.
                if (chosen) Icon(Glyphs.Check, null, Modifier.offset(2.dp, 2.dp).size(18.dp), tint = androidx.compose.ui.graphics.Color.White)
            }
        }
    }
    Box(Modifier.fillMaxWidth().padding(top = 16.dp), Alignment.Center) {
        Circle(Glyphs.Check, stringResource(R.string.tg_done), enabled = problem == null) { done() }
    }
}

/** Editing from the Tags page. */
@Composable
internal fun TagEditSheet(tag: Tag?, close: () -> Unit) {
    Sheet(close) {
        TagForm(tag) { name, colour ->
            val id = tag?.id ?: TagStore.newId()
            TagStore.change { if (tag == null) it.add(id, name, colour) else it.edit(id, name, colour) }
            close()
        }
    }
}

/** Names a search before it is saved, or renames a saved one. */
@Composable
internal fun SearchNameSheet(draft: SavedSearch, close: () -> Unit) {
    val old = TagStore.book.searches.firstOrNull { it.id == draft.id } ?: TagStore.book.saved(draft)
    var name by remember(draft) { mutableStateOf(old?.name ?: draft.name) }
    val valid = TagStore.book.clean(name).isNotEmpty()
    fun done() {
        if (!valid) return
        val id = old?.id ?: TagStore.newId()
        TagStore.change { it.save(draft.copy(id = id, name = name)) }
        close()
    }
    Sheet(close) {
        Text(stringResource(if (old == null) R.string.tg_save else R.string.tg_rename_search), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            name, { name = it.take(TagBook.MAX_NAME) }, Modifier.fillMaxWidth().padding(vertical = 12.dp).autoFocus(),
            label = { Text(stringResource(R.string.tg_saved_name)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { done() }),
        )
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Circle(Glyphs.Check, stringResource(R.string.tg_done), enabled = valid) { done() } }
    }
}
