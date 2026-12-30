package app.avefiles.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.avefiles.core.Format
import app.avefiles.data.Options
import app.avefiles.data.Preferences
import app.avefiles.data.VaultStore
import app.avefiles.ui.Haptics
import app.avefiles.ui.Pick
import app.avefiles.ui.WordButton
import app.avefiles.ui.icons.Glyphs
import java.io.File
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Every setting on a page of its own. [leave] also shuts what the page was opened from. */
@Composable
internal fun SettingsPage(model: AveFilesViewModel, close: () -> Unit, leave: () -> Unit) {
    val context = LocalContext.current
    // Taken outside the dialog, whose context is only a wrapper around the window.
    val activity = LocalActivity.current
    var language by rememberSaveable { mutableStateOf(false) }
    val choice = AppLanguage.choice(context)
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                WordButton(close, Glyphs.Back, stringResource(R.string.s_0_back))
                Text(
                    stringResource(R.string.settings),
                    Modifier.padding(horizontal = 24.dp).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )

                Section(R.string.opt_general, first = true)
                Line(R.string.language, value = languageLabel(choice)) { language = true }
                Choice(
                    R.string.opt_start,
                    listOf(
                        Tab.HOME.name to stringResource(R.string.tab_home),
                        Tab.BROWSE.name to stringResource(R.string.tab_browse),
                        Tab.TOOLS.name to stringResource(R.string.tab_tools),
                    ),
                    Options.startTab,
                ) { Options.startTab = it }
                Toggle(R.string.opt_back_twice, Options.backTwice) { Options.backTwice = it }
                Toggle(R.string.drawer_reduce_motion, model.reduceMotion) { model.chooseReduceMotion(it) }
                Toggle(R.string.haptics, Haptics.on) {
                    Haptics.on = it
                    Preferences(context).haptics = it
                }

                Section(R.string.tab_browse)
                Toggle(R.string.show_hidden, model.showHidden) { model.chooseShowHidden(it) }
                Toggle(R.string.opt_reopen, Options.reopenFolder, R.string.opt_reopen_body) { Options.reopenFolder = it }
                Toggle(R.string.opt_endings, Options.showEndings, R.string.opt_endings_body) { Options.showEndings = it }
                Toggle(R.string.opt_previews, Options.rowPreviews, R.string.opt_previews_body) { Options.rowPreviews = it }
                Toggle(R.string.opt_dates, Options.rowDates) { Options.rowDates = it }

                Section(R.string.opt_playback)
                Toggle(R.string.opt_resume, Options.videoResume, R.string.opt_resume_body) { Options.videoResume = it }
                Choice(
                    R.string.opt_jump,
                    listOf(5, 10, 15, 30).map { it to Words.of(R.string.z_unit_seconds, shortNumber(it)) },
                    Options.jumpSeconds,
                ) { Options.jumpSeconds = it }
                Choice(R.string.opt_hold, listOf(1.5f, 2f, 3f).map { it to shortNumber(it) + "x" }, Options.holdSpeed) { Options.holdSpeed = it }
                Toggle(R.string.opt_swipes, Options.videoSwipes, R.string.opt_swipes_body) { Options.videoSwipes = it }

                Section(R.string.ui_privacy)
                Toggle(R.string.opt_screens, Options.blockScreenshots, R.string.opt_screens_body) { Options.blockScreenshots = it }
                // Deliberately found only here, and only once a vault exists.
                if (VaultStore(context).exists && model.vault.job == null) Line(R.string.s_157_reset_vault) {
                    leave()
                    model.vaultPage = VaultPage.RESET
                }

                Section(R.string.opt_storage)
                SavedPreviews()

                HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Reset(model)
                Spacer(Modifier.height(32.dp))
            }
        }
    }
    if (language) LanguagePage(choice, { tag -> activity?.let { AppLanguage.choose(it, tag) } }) { language = false }
}

/** A number written the way the chosen language writes it. */
internal fun shortNumber(value: Number): String = NumberFormat.getInstance(Words.locale()).format(value.toDouble())

@Composable
private fun Section(title: Int, first: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    if (!first) HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = colors.outlineVariant)
    Text(
        stringResource(title),
        Modifier.padding(start = 24.dp, end = 24.dp, top = if (first) 20.dp else 12.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant,
    )
}

@Composable
private fun RowScope.Label(title: String, detail: String?) {
    Column(Modifier.weight(1f).padding(end = 16.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Line(title: Int, detail: String? = null, value: String? = null, click: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = click).heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(stringResource(title), detail)
        if (value != null) Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Toggle(title: Int, on: Boolean, detail: Int? = null, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(stringResource(title), detail?.let { stringResource(it) })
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

/** The pictures AveFiles keeps so lists open quickly. They are made again when needed. */
@Composable
private fun SavedPreviews() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folder = remember { File(context.cacheDir, "thumbs") }
    var cleared by remember { mutableIntStateOf(0) }
    val bytes by produceState<Long?>(null, cleared) {
        value = withContext(Dispatchers.IO) { folder.listFiles().orEmpty().sumOf { it.length() } }
    }
    Line(
        R.string.opt_thumbs,
        detail = bytes?.let { Format.size(it, Words.locale()) },
        value = stringResource(R.string.opt_thumbs_clear),
    ) {
        scope.launch {
            withContext(Dispatchers.IO) { folder.listFiles().orEmpty().forEach { it.delete() } }
            cleared++
        }
    }
}

/** Asks for a second tap, so one slip changes nothing. */
@Composable
private fun Reset(model: AveFilesViewModel) {
    val context = LocalContext.current
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(sure) {
        if (sure) {
            delay(4000)
            sure = false
        }
    }
    Line(R.string.opt_reset, detail = stringResource(if (sure) R.string.opt_reset_sure else R.string.opt_reset_body)) {
        if (!sure) sure = true
        else {
            sure = false
            Options.reset()
            model.chooseReduceMotion(false)
            model.chooseShowHidden(false)
            Haptics.on = true
            Preferences(context).haptics = true
        }
    }
}
