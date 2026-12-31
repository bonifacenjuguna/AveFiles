package app.avefiles.ui.screens

import app.avefiles.data.TagStore
import app.avefiles.core.TagBook
import app.avefiles.core.Backup
import app.avefiles.backupLeft
import app.avefiles.backUp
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
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.graphics.Color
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
import app.avefiles.data.SettingsFile
import app.avefiles.data.ThemeMode
import app.avefiles.data.VaultStore
import app.avefiles.ui.Haptics
import app.avefiles.ui.IconAct
import app.avefiles.ui.Pick
import app.avefiles.ui.actions.HoldButton
import app.avefiles.ui.actions.ToolSheet
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.Motion
import java.io.File
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A group of settings under a [section] heading: [page] opens in full, the others in a docked window. */
private enum class Group(val title: Int, val icon: ImageVector, val section: Int, val page: Boolean = false) {
    LISTS(R.string.set_lists, Glyphs.Rows, R.string.set_browsing, page = true),
    START(R.string.set_start, Glyphs.Smartphone, R.string.set_browsing),
    PLAYBACK(R.string.opt_playback, Glyphs.PlayLine, R.string.set_browsing, page = true),
    SAFETY(R.string.set_safety, Glyphs.ShieldCheck, R.string.set_privacy),
    STORAGE(R.string.opt_storage, Glyphs.Pie, R.string.set_privacy),
    LOOK(R.string.set_look, Glyphs.Brush, R.string.set_app, page = true),
    SNAPSHOT(R.string.snap, Glyphs.Save, R.string.keep_section, page = true),
    FRESH(R.string.fresh, Glyphs.Sparkles, R.string.keep_section),
}

/** Where search finds each setting. */
private val index = listOf(
    R.string.set_theme to Group.LOOK, R.string.set_amoled to Group.LOOK, R.string.set_follow to Group.LOOK,
    R.string.set_text to Group.LOOK, R.string.drawer_reduce_motion to Group.LOOK, R.string.haptics to Group.LOOK,
    R.string.set_message to Group.LOOK,
    R.string.set_row to Group.LISTS, R.string.set_grid to Group.LISTS, R.string.opt_previews to Group.LISTS,
    R.string.opt_dates to Group.LISTS, R.string.opt_endings to Group.LISTS, R.string.show_hidden to Group.LISTS,
    R.string.opt_resume to Group.PLAYBACK, R.string.opt_jump to Group.PLAYBACK, R.string.opt_hold to Group.PLAYBACK,
    R.string.opt_swipes to Group.PLAYBACK, R.string.set_controls to Group.PLAYBACK, R.string.set_history to Group.PLAYBACK, R.string.lyrics_show to Group.PLAYBACK, R.string.lyrics_down to Group.PLAYBACK,
    R.string.opt_start to Group.START, R.string.opt_reopen to Group.START, R.string.opt_back_twice to Group.START,
    R.string.trash_use to Group.SAFETY, R.string.set_hold to Group.SAFETY, R.string.opt_screens to Group.SAFETY,
    R.string.opt_thumbs to Group.STORAGE, R.string.set_limit to Group.STORAGE,
    R.string.snap to Group.SNAPSHOT, R.string.fresh to Group.FRESH,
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
    var query by rememberSaveable { mutableStateOf("") }
    var wasReset by rememberSaveable { mutableStateOf(false) }
    val choice = AppLanguage.choice(context)
    val reduced = LocalReducedMotion.current
    // Kept out here, so the front page is where it was left when a page closes.
    val hubScroll = rememberScrollState()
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
        app.avefiles.ui.DropKeyboard(listOf(page, sheet, language))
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
                    val scroll = if (shown == null) hubScroll else rememberScrollState()
                    Column(Modifier.verticalScroll(scroll).padding(bottom = 32.dp)) {
                        when (shown) {
                            Group.LOOK -> Look(model)
                            Group.LISTS -> Lists(model)
                            Group.PLAYBACK -> Playback()
                            Group.SNAPSHOT -> BackupPage(model)
                            else -> Hub(model, query, { query = it }, languageLabel(choice), ::open) { language = true }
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
                    Group.START -> Start()
                    Group.SAFETY -> Safety(model) {
                        sheet = null
                        leave()
                        model.vaultPage = VaultPage.RESET
                    }
                    Group.STORAGE -> Saved()
                    Group.FRESH -> Fresh(model) { sheet = null; wasReset = true }
                    else -> Unit
                }
            }
        }
    }
    if (wasReset) Outcome(R.string.set_reset_done, null) { wasReset = false }
    if (language) LanguagePage(choice, { tag -> activity?.let { AppLanguage.choose(it, tag) } }) { language = false }
}

/** A number written the way the chosen language writes it. */
internal fun shortNumber(value: Number): String = NumberFormat.getInstance(Words.locale()).format(value.toDouble())

/** The front page: search, then one row for each group. */
@Composable
private fun Hub(
    model: AveFilesViewModel, query: String, type: (String) -> Unit, language: String,
    open: (Group) -> Unit, openLanguage: () -> Unit,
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
    val (keeping, rest) = Group.entries.partition { it.section == R.string.keep_section }
    val row: @Composable (Group) -> Unit = { group ->
        FlatRow({ Mark(group.icon) }, stringResource(group.title), summary(model, group), Modifier.clickable { open(group) })
    }
    rest.groupBy { it.section }.forEach { (section, groups) ->
        Heading(section)
        groups.forEach { row(it) }
    }
    FlatRow({ Mark(Glyphs.Globe) }, stringResource(R.string.language), language, Modifier.clickable(onClick = openLanguage))
    HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Heading(R.string.keep_section)
    keeping.forEach { row(it) }
}

/** How a group stands now, in a few words. */
@Composable
private fun summary(model: AveFilesViewModel, group: Group): String? = when (group) {
    Group.LOOK -> listOfNotNull(
        stringResource(
            when {
                model.followPhone -> R.string.set_follow
                model.themeMode == ThemeMode.BLACK -> R.string.set_amoled
                model.themeMode == ThemeMode.DARK -> R.string.theme_dark
                else -> R.string.theme_light
            },
        ),
        textNames()[Options.textSize.coerceIn(0, 2)].takeIf { Options.textSize != 1 },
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
    Group.SNAPSHOT -> listOf(stringResource(R.string.snap_body))
    Group.FRESH -> listOf(stringResource(R.string.fresh_body))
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
private fun textNames() = listOf(R.string.set_small, R.string.set_normal, R.string.set_large).map { stringResource(it) }

private fun megabytes(value: Int) = Format.size(value * 1024L * 1024, Words.locale())

/** The two looks drawn as small screens, then how the app reads and feels. */
@Composable
private fun Look(model: AveFilesViewModel) {
    val context = LocalContext.current
    val phoneDark = isSystemInDarkTheme()
    val dark = model.themeMode != ThemeMode.LIGHT
    Heading(R.string.set_theme)
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).selectableGroup(), Arrangement.spacedBy(16.dp)) {
        Screen(R.string.theme_light, !dark, Color(0xFFF2F3F7), Color(0xFFDDE0E8), Color(0xFF17161A)) { model.chooseDark(false) }
        // The dark picture turns black with the switch below, so the choice is seen.
        val back = if (model.amoled) Color.Black else Color(0xFF1E1F28)
        val row = if (model.amoled) Color(0xFF1C1C20) else Color(0xFF353746)
        Screen(R.string.theme_dark, dark, back, row, Color(0xFFD8DAE1)) { model.chooseDark(true) }
    }
    Toggle(R.string.set_amoled, model.amoled, R.string.set_amoled_body) { model.chooseAmoled(it) }
    Toggle(R.string.set_follow, model.followPhone, R.string.set_follow_body) {
        model.chooseFollowPhone(it)
        model.matchPhone(phoneDark)
    }
    val names = textNames()
    Choice(R.string.set_text, names.indices.map { it to names[it] }, Options.textSize) { Options.textSize = it }
    Choice(
        R.string.set_message,
        listOf(1 to stringResource(R.string.set_normal), 2 to stringResource(R.string.set_long), 3 to stringResource(R.string.set_longer)),
        Options.messageTime,
    ) { Options.messageTime = it }
    Heading(R.string.set_feel)
    Toggle(R.string.drawer_reduce_motion, model.reduceMotion) { model.chooseReduceMotion(it) }
    Toggle(R.string.haptics, Haptics.on) {
        Haptics.on = it
        Preferences(context).haptics = it
    }
}

@Composable
private fun RowScope.Screen(title: Int, chosen: Boolean, back: Color, row: Color, ink: Color, choose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).selectable(chosen, role = Role.RadioButton, onClick = choose).padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.fillMaxWidth().height(148.dp)
                .border(if (chosen) 3.dp else 1.dp, if (chosen) colors.primary else colors.outlineVariant, RoundedCornerShape(20.dp))
                .padding(4.dp).background(back, RoundedCornerShape(16.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.fillMaxWidth(0.5f).height(10.dp).background(ink, CircleShape))
            Box(Modifier.fillMaxWidth().height(18.dp).background(row, CircleShape))
            repeat(3) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(16.dp).background(ink, CircleShape))
                    Box(Modifier.padding(start = 8.dp).weight(1f).height(8.dp).background(row, CircleShape))
                }
            }
        }
        Text(stringResource(title), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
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
    Heading(R.string.lyrics)
    Toggle(R.string.lyrics_show, Options.lyricsShow) { Options.lyricsShow = it }
    Toggle(R.string.lyrics_down, Options.lyricsDown) { Options.lyricsDown = it }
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
    Toggle(R.string.trash_use, model.trashOn, if (model.trashOn) null else R.string.trash_off_note) { model.chooseTrash(it, model.trashDays) }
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

/** The groups a snapshot is made of. */
private val parts = listOf(Group.LOOK, Group.LISTS, Group.START, Group.PLAYBACK, Group.SAFETY)

/** When the snapshot was taken, in the person's own date style. */
@Composable
private fun snapshotTime(at: Long): String {
    val context = LocalContext.current
    return android.text.format.DateFormat.getMediumDateFormat(context).format(java.util.Date(at)) + " \u00b7 " +
        android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(at))
}

/** Making a backup and bringing it back, on one page. */
@Composable
private fun BackupPage(model: AveFilesViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val phoneDark = isSystemInDarkTheme()
    val left = backupLeft()
    var restoring by rememberSaveable { mutableStateOf<Boolean?>(null) } // True for the previous one.
    var result by rememberSaveable { mutableStateOf<Int?>(null) }
    var source by rememberSaveable { mutableStateOf("") }
    // Zero means there is none; null means still looking.
    var at by remember { mutableStateOf<Long?>(null) }
    var older by remember { mutableStateOf<Long?>(null) }
    suspend fun look() {
        at = withContext(Dispatchers.IO) { SettingsFile.savedAt() ?: 0L }
        older = withContext(Dispatchers.IO) { SettingsFile.savedAt(previous = true) }
    }
    LaunchedEffect(Unit) { look() }
    fun take() {
        scope.launch {
            val done = model.backUp(context)
            look()
            result = if (done) R.string.snap_done else R.string.set_failed
        }
    }
    fun bringBack(previous: Boolean) {
        scope.launch {
            val all = withContext(Dispatchers.IO) { SettingsFile.read(previous) }
            if (all == null) {
                result = R.string.snap_none
                return@launch
            }
            val saved = Backup.chosen(all, backupLeft())
            Options.restore(saved)
            fun flag(key: String) = saved[key]?.toBooleanStrictOrNull()
            flag("amoled")?.let { model.chooseAmoled(it) }
            flag("dark")?.let { model.chooseDark(it) }
            flag("follow_phone")?.let {
                model.chooseFollowPhone(it)
                model.matchPhone(phoneDark)
            }
            flag("haptics")?.let {
                Haptics.on = it
                Preferences(context).haptics = it
            }
            flag("reduce_motion")?.let { model.chooseReduceMotion(it) }
            flag("show_hidden")?.let { model.chooseShowHidden(it) }
            saved["x.playlists"]?.let { model.player.library.merge(it) }
            saved["x.liked"]?.let { model.addFavorites(it.split('\n').filter(String::isNotEmpty)) }
            saved["x.tags"]?.let { text ->
                runCatching { TagBook.decode(text) }.getOrNull()?.let { book -> TagStore.change { Backup.merge(it, book) } }
            }
            source = SettingsFile.nameOf(previous)
            result = R.string.rewind_done
        }
    }
    val found = at ?: return
    FlatRow(
        { Mark(Glyphs.History, on = found != 0L) },
        stringResource(if (found == 0L) R.string.snap_none else R.string.snap_last),
        if (found == 0L) null else snapshotTime(found) + "\n" + SettingsFile.name,
    )
    val wide = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp).heightIn(min = 52.dp)
    Button({ take() }, wide, enabled = left.size < Backup.Part.entries.size) {
        Icon(Glyphs.Save, null, Modifier.size(20.dp))
        Text(stringResource(R.string.snap_take), Modifier.padding(start = 8.dp))
    }
    OutlinedButton({ restoring = false }, wide, enabled = found != 0L && left.size < Backup.Part.entries.size) {
        Icon(Glyphs.History, null, Modifier.size(20.dp))
        Text(stringResource(R.string.rewind_act), Modifier.padding(start = 8.dp))
    }
    older?.let { time ->
        FlatRow(
            { Mark(Glyphs.History) }, stringResource(R.string.snap_previous), snapshotTime(time),
            Modifier.clickable(enabled = left.size < Backup.Part.entries.size) { restoring = true },
        )
    }
    Text(stringResource(R.string.backup_about), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Heading(R.string.snap_parts)
    Backup.Part.entries.forEach { part ->
        val on = part !in left
        val (title, icon) = when (part) {
            Backup.Part.LOOK -> Group.LOOK.title to Group.LOOK.icon
            Backup.Part.LISTS -> Group.LISTS.title to Group.LISTS.icon
            Backup.Part.START -> Group.START.title to Group.START.icon
            Backup.Part.PLAYBACK -> Group.PLAYBACK.title to Group.PLAYBACK.icon
            Backup.Part.SAFETY -> Group.SAFETY.title to Group.SAFETY.icon
            Backup.Part.PLAYLISTS -> R.string.playlists to Glyphs.Playlist
            Backup.Part.LIKED -> R.string.drawer_favorites to Glyphs.Star
            Backup.Part.TAGS -> R.string.tg_tags to Glyphs.Tag
        }
        FlatRow(
            { Mark(icon, on) }, stringResource(title), null,
            Modifier.toggleable(on, role = Role.Switch) { keep -> Options.backupLeft = (if (keep) left - part else left + part).joinToString(",") { it.name } },
            end = { Switch(checked = on, onCheckedChange = null) },
        )
    }
    Choice(
        R.string.snap_auto,
        listOf(0 to stringResource(R.string.snap_off), 1 to stringResource(R.string.snap_weekly), 2 to stringResource(R.string.snap_monthly)),
        Options.backupEvery,
    ) { Options.backupEvery = it }
    Text(stringResource(R.string.snap_auto_hint), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    restoring?.let { previous ->
        AlertDialog(
            onDismissRequest = { restoring = null },
            title = { Text(stringResource(R.string.rewind_ask)) },
            text = { Text(stringResource(R.string.rewind_ask_body)) },
            confirmButton = { IconAct({ restoring = null; bringBack(previous) }, label = stringResource(R.string.rewind_act), icon = Glyphs.History) },
            dismissButton = { IconAct({ restoring = null }, label = stringResource(R.string.action_cancel)) },
        )
    }
    result?.let { said ->
        val detail = when (said) {
            R.string.snap_done -> stringResource(R.string.snap_where, SettingsFile.name) + "\n" + stringResource(R.string.backup_holds)
            R.string.rewind_done -> stringResource(R.string.backup_from, source)
            else -> null
        }
        Outcome(said, detail) { result = null }
    }
}

/** What happened, in a docked window with its mark. */
@Composable
private fun Outcome(title: Int, detail: String?, close: () -> Unit) = ToolSheet(close) {
    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Mark(if (title == R.string.snap_done || title == R.string.rewind_done || title == R.string.set_reset_done) Glyphs.Check else Glyphs.Close)
        Text(stringResource(title), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleLarge)
        if (detail != null) Text(detail, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(close, Modifier.fillMaxWidth().padding(top = 20.dp)) { Text(stringResource(R.string.snap_close)) }
    }
}

/** Says what goes and what stays before the held press. */
@Composable
private fun Fresh(model: AveFilesViewModel, done: () -> Unit) {
    val context = LocalContext.current
    Heading(R.string.fresh_goes)
    Text(parts.map { stringResource(it.title) }.joinToString(" \u00b7 "), Modifier.padding(horizontal = 24.dp))
    Heading(R.string.fresh_stays)
    Text(stringResource(R.string.fresh_files), Modifier.padding(horizontal = 24.dp))
    HoldButton(stringResource(R.string.set_reset_hold), Modifier.fillMaxWidth().padding(top = 20.dp)) {
        done()
        Options.reset()
        model.chooseReduceMotion(false)
        model.chooseShowHidden(false)
        model.chooseAmoled(false)
        model.chooseTrash(true, 30)
        Haptics.on = true
        Preferences(context).haptics = true
    }
}
