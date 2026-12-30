package app.avefiles.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.AppLanguage
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Tab
import app.avefiles.VaultPage
import app.avefiles.Words
import app.avefiles.core.FileEntry
import app.avefiles.core.Format
import app.avefiles.core.Fuzzy
import app.avefiles.data.Options
import app.avefiles.data.Preferences
import app.avefiles.data.VaultStore
import app.avefiles.ui.Haptics
import app.avefiles.ui.Pick
import app.avefiles.ui.actions.HoldButton
import app.avefiles.ui.actions.ToolSheet
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.Accents
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.Motion
import app.avefiles.ui.theme.isDark
import java.io.File
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A group of settings: [page] opens in full, the others in a window docked at the bottom. */
private enum class Group(val title: Int, val icon: ImageVector, val page: Boolean = false) {
    LOOK(R.string.set_look, Glyphs.Brush),
    LISTS(R.string.set_lists, Glyphs.Rows, page = true),
    PLAYBACK(R.string.opt_playback, Glyphs.PlayLine, page = true),
    START(R.string.set_start, Glyphs.Smartphone),
    SAFETY(R.string.set_safety, Glyphs.ShieldCheck),
    STORAGE(R.string.opt_storage, Glyphs.Pie),
}

/** Where search finds each setting. */
private val index = listOf(
    R.string.set_accent to Group.LOOK, R.string.drawer_reduce_motion to Group.LOOK, R.string.haptics to Group.LOOK,
    R.string.set_message to Group.LOOK,
    R.string.set_row to Group.LISTS, R.string.set_grid to Group.LISTS, R.string.opt_previews to Group.LISTS,
    R.string.opt_dates to Group.LISTS, R.string.opt_endings to Group.LISTS, R.string.show_hidden to Group.LISTS,
    R.string.opt_resume to Group.PLAYBACK, R.string.opt_jump to Group.PLAYBACK, R.string.opt_hold to Group.PLAYBACK,
    R.string.opt_swipes to Group.PLAYBACK, R.string.set_controls to Group.PLAYBACK, R.string.set_history to Group.PLAYBACK,
    R.string.opt_start to Group.START, R.string.opt_reopen to Group.START, R.string.opt_back_twice to Group.START,
    R.string.set_hold to Group.SAFETY, R.string.opt_screens to Group.SAFETY,
    R.string.opt_thumbs to Group.STORAGE, R.string.set_limit to Group.STORAGE,
)

/**
 * Settings: one short page that goes deep. Each row says how things stand, so most
 * can be read without opening. [leave] also shuts what the page was opened from.
 */
@Composable
internal fun SettingsPage(model: AveFilesViewModel, close: () -> Unit, leave: () -> Unit) {
    val context = LocalContext.current
    // Taken outside the dialog, whose context is only a wrapper around the window.
    val activity = LocalActivity.current
    var language by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf<Group?>(null) }
    var sheet by rememberSaveable { mutableStateOf<Group?>(null) }
    var resetting by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val choice = AppLanguage.choice(context)
    val reduced = LocalReducedMotion.current
    fun open(group: Group) {
        if (group.page) page = group else sheet = group
    }
    val back: () -> Unit = {
        when {
            page != null -> page = null
            query.isNotEmpty() -> query = ""
            else -> close()
        }
    }
    Dialog(back, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            AnimatedContent(
                page,
                Modifier.safeDrawingPadding(),
                transitionSpec = {
                    if (reduced) fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade())
                    else {
                        val way = if (targetState != null) 1 else -1
                        (slideInHorizontally(Motion.smooth()) { it / 4 * way } + fadeIn(Motion.smooth())) togetherWith
                            (slideOutHorizontally(Motion.smooth()) { -it / 4 * way } + fadeOut(Motion.quick()))
                    }
                },
                label = "settings",
            ) { shown ->
                Column(Modifier.fillMaxSize()) {
                    ScreenHeader(stringResource(shown?.title ?: R.string.settings), back, back = true)
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                        when (shown) {
                            Group.LISTS -> Lists(model)
                            Group.PLAYBACK -> Playback()
                            else -> Hub(model, query, { query = it }, languageLabel(choice), ::open, { language = true }) { resetting = true }
                        }
                    }
                }
            }
        }
    }
    sheet?.let { group ->
        ToolSheet({ sheet = null }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mark(group.icon)
                    Text(stringResource(group.title), Modifier.padding(start = 16.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                }
                when (group) {
                    Group.LOOK -> Look(model)
                    Group.START -> Start()
                    Group.SAFETY -> Safety(model) {
                        sheet = null
                        leave()
                        model.vaultPage = VaultPage.RESET
                    }
                    Group.STORAGE -> Saved()
                    else -> Unit
                }
            }
        }
    }
    if (resetting) ToolSheet({ resetting = false }) {
        Text(stringResource(R.string.opt_reset), Modifier.padding(8.dp), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.opt_reset_body), Modifier.padding(start = 8.dp, bottom = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        HoldButton(stringResource(R.string.set_reset_hold), Modifier.fillMaxWidth()) {
            resetting = false
            Options.reset()
            model.chooseReduceMotion(false)
            model.chooseShowHidden(false)
            Haptics.on = true
            Preferences(context).haptics = true
        }
    }
    if (language) LanguagePage(choice, { tag -> activity?.let { AppLanguage.choose(it, tag) } }) { language = false }
}

/** A number written the way the chosen language writes it. */
internal fun shortNumber(value: Number): String = NumberFormat.getInstance(Words.locale()).format(value.toDouble())

/** The front page: search, then one row for each group. */
@Composable
private fun Hub(
    model: AveFilesViewModel, query: String, type: (String) -> Unit, language: String,
    open: (Group) -> Unit, openLanguage: () -> Unit, reset: () -> Unit,
) {
    OutlinedTextField(
        query, type, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text(stringResource(R.string.set_search)) }, leadingIcon = { Icon(Glyphs.Search, null) },
        singleLine = true, shape = CircleShape,
    )
    val words = Fuzzy.tokens(query)
    if (words.isNotEmpty()) {
        val all = index.map { (label, group) -> Triple(stringResource(label), stringResource(group.title), group) }
        val found = all.filter { (label, place, _) -> words.all { Fuzzy.ranges(it, "$label $place").isNotEmpty() } }
        val own = stringResource(R.string.language)
        val tongue = words.all { Fuzzy.ranges(it, own).isNotEmpty() }
        if (tongue) FlatRow({ Mark(Glyphs.Globe) }, own, language, Modifier.clickable(onClick = openLanguage))
        found.forEach { (label, place, group) ->
            FlatRow({ Mark(group.icon) }, label, place, Modifier.clickable { open(group) })
        }
        if (found.isEmpty() && !tongue) Text(stringResource(R.string.set_none), Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
        return
    }
    Group.entries.forEach { group ->
        FlatRow({ Mark(group.icon) }, stringResource(group.title), summary(model, group), Modifier.clickable { open(group) })
    }
    FlatRow({ Mark(Glyphs.Globe) }, stringResource(R.string.language), language, Modifier.clickable(onClick = openLanguage))
    HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Line(R.string.opt_reset, stringResource(R.string.opt_reset_body), click = reset)
}

/** How a group stands now, in a few words. */
@Composable
private fun summary(model: AveFilesViewModel, group: Group): String? = when (group) {
    Group.LOOK -> listOfNotNull(
        accentNames()[Options.accent.coerceIn(0, Accents.lastIndex)],
        stringResource(R.string.drawer_reduce_motion).takeIf { model.reduceMotion },
        stringResource(R.string.haptics).takeIf { Haptics.on },
    )
    Group.LISTS -> listOfNotNull(
        rowNames()[Options.rowSize.coerceIn(0, 2)],
        stringResource(R.string.show_hidden).takeIf { model.showHidden },
    )
    Group.PLAYBACK -> listOf(Words.of(R.string.z_unit_seconds, shortNumber(Options.jumpSeconds)), shortNumber(Options.holdSpeed) + "x")
    Group.START -> listOfNotNull(tabs().firstOrNull { it.first == Options.startTab }?.second, stringResource(R.string.opt_back_twice).takeIf { Options.backTwice })
    Group.SAFETY -> listOfNotNull(
        stringResource(R.string.set_hold) + ": " + holds().firstOrNull { it.first == Options.holdMillis }?.second.orEmpty(),
        stringResource(R.string.opt_screens).takeIf { Options.blockScreenshots },
    )
    Group.STORAGE -> listOf(stringResource(R.string.set_limit) + ": " + megabytes(Options.previewLimit))
}.joinToString(" · ")

@Composable
private fun tabs() = listOf(
    Tab.HOME.name to stringResource(R.string.tab_home),
    Tab.BROWSE.name to stringResource(R.string.tab_browse),
    Tab.TOOLS.name to stringResource(R.string.tab_tools),
)

@Composable
private fun holds() = listOf(
    600 to stringResource(R.string.set_quick),
    900 to stringResource(R.string.set_normal),
    1500 to stringResource(R.string.set_slow),
)

@Composable
private fun rowNames() = listOf(R.string.set_compact, R.string.set_normal, R.string.set_large).map { stringResource(it) }

@Composable
private fun accentNames() = listOf(
    R.string.set_default, R.string.set_blue, R.string.set_green, R.string.set_rose, R.string.set_violet, R.string.set_amber,
).map { stringResource(it) }

private fun megabytes(value: Int) = Format.size(value * 1024L * 1024, Words.locale())

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Look(model: AveFilesViewModel) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val dark = isDark(model.themeMode)
    Text(stringResource(R.string.set_accent), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleSmall)
    // Each colour is shown as it will look in the theme in use.
    val names = accentNames()
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Accents.forEachIndexed { i, pair ->
            val chosen = Options.accent == i
            val dot = pair?.let { if (dark) it.second else it.first } ?: colors.onSurface
            Column(
                Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).selectable(chosen, role = Role.RadioButton) { Options.accent = i }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(44.dp).border(2.dp, if (chosen) colors.onSurface else colors.outlineVariant, CircleShape).padding(5.dp).background(dot, CircleShape))
                Text(names[i], style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
    Choice(
        R.string.set_message,
        listOf(1 to stringResource(R.string.set_normal), 2 to stringResource(R.string.set_long), 3 to stringResource(R.string.set_longer)),
        Options.messageTime,
    ) { Options.messageTime = it }
    Toggle(R.string.drawer_reduce_motion, model.reduceMotion) { model.chooseReduceMotion(it) }
    Toggle(R.string.haptics, Haptics.on) {
        Haptics.on = it
        Preferences(context).haptics = it
    }
}

/** A page with the rows themselves on top, so every choice is seen as it is made. */
@Composable
private fun Lists(model: AveFilesViewModel) {
    val colors = MaterialTheme.colorScheme
    val folder = stringResource(R.string.set_sample_folder)
    val photo = stringResource(R.string.set_sample_photo) + ".jpg"
    val now = remember { System.currentTimeMillis() }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(24.dp)).padding(8.dp),
    ) {
        listOf(
            FileEntry(folder, "sample/$folder", true, 0L, now, 12),
            FileEntry(photo, "sample/$photo", false, 2_400_000L, now, null),
        ).forEach { EntryRow(it, selected = false, target = false, carried = false, onClick = {}, onLongClick = {}) }
        Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(6.dp)) {
            repeat(Options.gridColumns.coerceIn(2, 4)) {
                Box(Modifier.weight(1f).height(44.dp).background(colors.surfaceContainerHigh, RoundedCornerShape(10.dp)))
            }
        }
    }
    val names = rowNames()
    Choice(R.string.set_row, names.indices.map { it to names[it] }, Options.rowSize) { Options.rowSize = it }
    Choice(R.string.set_grid, listOf(2, 3, 4).map { it to shortNumber(it) }, Options.gridColumns) { Options.gridColumns = it }
    Toggle(R.string.opt_previews, Options.rowPreviews, R.string.opt_previews_body) { Options.rowPreviews = it }
    Toggle(R.string.opt_dates, Options.rowDates) { Options.rowDates = it }
    Toggle(R.string.opt_endings, Options.showEndings, R.string.opt_endings_body) { Options.showEndings = it }
    Toggle(R.string.show_hidden, model.showHidden) { model.chooseShowHidden(it) }
}

@Composable
private fun Playback() {
    Heading(R.string.only_videos)
    Toggle(R.string.opt_resume, Options.videoResume, R.string.opt_resume_body) { Options.videoResume = it }
    Choice(R.string.opt_hold, listOf(1.5f, 2f, 3f).map { it to shortNumber(it) + "x" }, Options.holdSpeed) { Options.holdSpeed = it }
    Choice(
        R.string.set_controls,
        listOf(2000, 3500, 8000).map { it to Words.of(R.string.z_unit_seconds, shortNumber(it / 1000.0)) },
        Options.controlsMillis,
    ) { Options.controlsMillis = it }
    Toggle(R.string.opt_swipes, Options.videoSwipes, R.string.opt_swipes_body) { Options.videoSwipes = it }
    Heading(R.string.set_both)
    Choice(
        R.string.opt_jump,
        listOf(5, 10, 15, 30).map { it to Words.of(R.string.z_unit_seconds, shortNumber(it)) },
        Options.jumpSeconds,
    ) { Options.jumpSeconds = it }
    Toggle(R.string.set_history, Options.keepHistory, R.string.set_history_body) { Options.keepHistory = it }
}

@Composable
private fun Start() {
    Choice(R.string.opt_start, tabs(), Options.startTab) { Options.startTab = it }
    Toggle(R.string.opt_reopen, Options.reopenFolder, R.string.opt_reopen_body) { Options.reopenFolder = it }
    Toggle(R.string.opt_back_twice, Options.backTwice) { Options.backTwice = it }
}

@Composable
private fun Safety(model: AveFilesViewModel, resetVault: () -> Unit) {
    val context = LocalContext.current
    var held by remember { mutableStateOf(false) }
    Choice(R.string.set_hold, holds(), Options.holdMillis) {
        Options.holdMillis = it
        held = false
    }
    // The real button, so the time can be felt. It deletes nothing.
    HoldButton(stringResource(if (held) R.string.set_hold_done else R.string.set_hold_try), Modifier.fillMaxWidth().padding(horizontal = 24.dp)) { held = true }
    Toggle(R.string.opt_screens, Options.blockScreenshots, R.string.opt_screens_body) { Options.blockScreenshots = it }
    // Deliberately found only here, and only once a vault exists.
    if (VaultStore(context).exists && model.vault.job == null) Line(R.string.s_157_reset_vault, click = resetVault)
}

/** The pictures AveFiles keeps so lists open quickly. They are made again when needed. */
@Composable
private fun Saved() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folder = remember { File(context.cacheDir, "thumbs") }
    var cleared by remember { mutableIntStateOf(0) }
    val bytes by produceState<Long?>(null, cleared) {
        value = withContext(Dispatchers.IO) { folder.listFiles().orEmpty().sumOf { it.length() } }
    }
    Line(R.string.opt_thumbs, bytes?.let { Format.size(it, Words.locale()) }, stringResource(R.string.opt_thumbs_clear)) {
        scope.launch {
            withContext(Dispatchers.IO) { folder.listFiles().orEmpty().forEach { it.delete() } }
            cleared++
        }
    }
    Choice(R.string.set_limit, listOf(100, 200, 500).map { it to megabytes(it) }, Options.previewLimit) { Options.previewLimit = it }
}

@Composable
private fun Heading(title: Int) {
    Text(
        stringResource(title), Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun RowScope.Label(title: Int, detail: String?) {
    Column(Modifier.weight(1f).padding(end = 16.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Line(title: Int, detail: String? = null, value: String? = null, click: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = click).heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, detail)
        if (value != null) Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Toggle(title: Int, on: Boolean, detail: Int? = null, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, detail?.let { stringResource(it) })
        Switch(checked = on, onCheckedChange = null)
    }
}

/** A title with its pills under it; they wrap onto a new line when the words are long. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(title: Int, items: List<Pair<T, String>>, chosen: T, choose: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        FlowRow(Modifier.padding(top = 6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { (value, label) -> Pick(value == chosen, label) { choose(value) } }
        }
    }
}
