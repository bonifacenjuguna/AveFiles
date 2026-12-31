package app.avefiles.ui.actions

import app.avefiles.ui.rememberHaptics
import androidx.compose.foundation.layout.heightIn
import app.avefiles.ui.sortHeading

import app.avefiles.Words
import app.avefiles.ui.IconAct
import app.avefiles.ui.WordButton
import app.avefiles.core.FileKind
import app.avefiles.core.Headings
import androidx.compose.ui.res.stringResource
import app.avefiles.R

import androidx.compose.material3.HorizontalDivider
import app.avefiles.ui.autoFocus
import app.avefiles.ui.fastScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import app.avefiles.ui.rememberChoice
import app.avefiles.ui.SelectMark
import app.avefiles.ui.SelectionWash
import app.avefiles.ui.SortButton
import app.avefiles.ui.sortLabel
import app.avefiles.core.Arrange
import app.avefiles.core.SortOrder
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.avefiles.AveFilesViewModel
import app.avefiles.data.AppExport
import app.avefiles.data.Options
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.Motion
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.saveable.rememberSaveable
import app.avefiles.data.AppSize
import app.avefiles.data.AppStats
import app.avefiles.data.shareFiles
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.FileEntry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One row on either page. [id] is the package for an app and the path for an APK file. */
private class Row1(
    val id: String, val name: String, val note: String, val logo: Bitmap?, val bytes: Long,
    val updated: Long, val installed: Long, val system: Boolean = false, val entry: FileEntry? = null,
    val status: String = "", val version: String = "", val size: AppSize? = null, val source: String = "", val split: Boolean = false,
)

/** Sharp on the densest screens, at about 144 kB an app. */
private const val ICON_PX = 192

private fun bitmap(icon: Drawable?): Bitmap? = icon?.let {
    Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).also { b ->
        it.setBounds(0, 0, ICON_PX, ICON_PX)
        it.draw(Canvas(b))
    }
}

private fun loadApps(context: Context): List<Row1> {
    val manager = context.packageManager
    val exact = AppStats.allowed(context)
    return AppStats.installed(context).mapNotNull { info ->
        val app = info.applicationInfo ?: return@mapNotNull null
        val size = if (exact) AppStats.size(context, info.packageName) else null
        val bytes = size?.total ?: File(app.sourceDir).length()
        Row1(
            info.packageName, app.loadLabel(manager).toString(),
            if (size == null) Words.of(R.string.m_51_version, info.versionName.orEmpty()) else Formatter.formatFileSize(context, bytes),
            bitmap(app.loadIcon(manager)), bytes, info.lastUpdateTime, info.firstInstallTime,
            // A system app without a launcher icon is a "system file" the person did not choose.
            system = AppStats.isSystem(info) && manager.getLaunchIntentForPackage(info.packageName) == null,
            version = info.versionName.orEmpty(), size = size, source = app.sourceDir,
            split = !app.splitSourceDirs.isNullOrEmpty(),
        )
    }
}

private fun loadApks(context: Context, files: List<FileEntry>): List<Row1> = files.map { file ->
    val found = AppStats.compare(context, file.path)
    val info = found?.first
    info?.applicationInfo?.let { it.sourceDir = file.path; it.publicSourceDir = file.path }
    val mine = info?.let { PackageInfoCompat.getLongVersionCode(it) }
    val have = found?.second
    val status = when {
        mine == null -> Words.of(R.string.w_unreadable)
        have == null -> Words.of(R.string.m_52_not_installed)
        mine > have -> Words.of(R.string.w_update)
        mine < have -> Words.of(R.string.m_53_older_than_installed)
        else -> Words.of(R.string.w_installed)
    }
    Row1(
        file.path, file.name, "$status · ${Formatter.formatFileSize(context, file.size)}",
        bitmap(info?.applicationInfo?.loadIcon(context.packageManager)), file.size, file.modified, file.modified,
        entry = file, status = status, version = info?.versionName.orEmpty(),
    )
}

// Installed apps have no file type, so those two orders are left out.
private val appSorts = SortOrder.entries.filter { it != SortOrder.TYPE_AZ && it != SortOrder.TYPE_ZA }
private val RECENTLY_INSTALLED: String get() = Words.of(R.string.z_recent)

private fun isInstalled(context: Context, id: String) =
    runCatching { context.packageManager.getPackageInfo(id, 0) }.isSuccess

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppsPage(model: AveFilesViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val pager = rememberPagerState { 2 }
    val apk = pager.currentPage == 1
    var resumed by remember { mutableIntStateOf(0) }
    // Uninstalled apps leave the list at once, before the slower reload finishes.
    var gone by remember { mutableStateOf(emptySet<String>()) }
    var loaded by remember { mutableStateOf<List<Row1>?>(null) }
    LifecycleResumeEffect(Unit) {
        gone = gone + loaded.orEmpty().map { it.id }.filterNot { isInstalled(context, it) }
        resumed++
        onPauseOrDispose { }
    }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                intent.data?.schemeSpecificPart?.let { gone = gone + it }
            }
        }
        val filter = IntentFilter(Intent.ACTION_PACKAGE_REMOVED).apply { addDataScheme("package") }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(resumed) {
        loaded = withContext(Dispatchers.IO) { loadApps(context) }
        gone = gone.filterNot { isInstalled(context, it) }.toSet()
    }
    val apps = loaded?.filterNot { it.id in gone }
    val files = model.collection?.second.orEmpty()
    val apks by produceState<List<Row1>?>(null, files, model.revision, resumed) {
        value = withContext(Dispatchers.IO) { loadApks(context, files.filter { File(it.path).exists() }) }
    }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var query by remember { mutableStateOf<String?>(null) }
    var appSort by rememberChoice("apps_order", 0)
    var apkSort by rememberChoice("apk_order", 0)
    var systemAt by rememberChoice("apps_system", 0)
    val showSystem = systemAt == 1
    // The app whose own page is open, above the list so the list keeps its place.
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    // Kept so the page can still be drawn while it slides away.
    var shownPage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(opened) { opened?.let { shownPage = it } }
    LaunchedEffect(gone) { if (opened in gone) opened = null }
    var card by remember { mutableStateOf<Row1?>(null) }
    var queue by remember { mutableStateOf(emptyList<String>()) }

    // Android confirms one uninstall at a time, so the next waits for the last.
    val uninstaller = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        queue.firstOrNull()?.let { if (!isInstalled(context, it)) gone = gone + it }
        queue = queue.drop(1)
    }
    LaunchedEffect(queue) {
        queue.firstOrNull()?.let { uninstaller.launch(Intent(Intent.ACTION_DELETE, Uri.parse("package:$it"))) }
    }
    LaunchedEffect(apk) { picked = emptySet(); query = null }
    LaunchedEffect(model.confirmingDelete) { if (!model.confirmingDelete) model.clearSelection() }
    BackHandler {
        when {
            model.confirmingDelete -> model.keepAfterAll()
            picked.isNotEmpty() -> picked = emptySet()
            query != null -> query = null
            else -> model.collection = null
        }
    }

    fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun shown(rows: List<Row1>, sort: Int, page: Int) = rows
        .filter { (page == 1 || showSystem || !it.system) && app.avefiles.core.Letters.contains(it.name, query.orEmpty().trim()) }
        .filter { page == 0 || File(it.id).exists() }
        .let { list ->
            val order = if (page == 1) SortOrder.entries.getOrNull(sort) else appSorts.getOrNull(sort)
            if (order == null) list.sortedByDescending { it.installed }
            else list.sortedWith(Arrange.comparator<Row1>(order, { it.name }, { it.updated }, { it.name.substringAfterLast('.') }, { it.bytes }))
        }
    val visible = shown((if (apk) apks else apps).orEmpty(), if (apk) apkSort else appSort, pager.currentPage)
    val chosen = visible.filter { it.id in picked }

    fun share(rows: List<Row1>) = scope.launch {
        val paths = withContext(Dispatchers.IO) {
            rows.mapNotNull {
                if (it.entry != null) it.id
                else AppExport.shareCopy(context, it.id, it.name, it.version, AppExport.apksOf(context, it.id))?.path
            }
        }
        if (!shareFiles(context, paths)) say(Words.of(R.string.m_9_could_not_share))
    }
    fun save(rows: List<Row1>) = scope.launch {
        var last: File? = null
        var failed = false
        withContext(Dispatchers.IO) {
            rows.forEach {
                val saved = AppExport.saveApk(context, it.name, it.version, AppExport.apksOf(context, it.id))
                if (saved == null) failed = true else last = saved
            }
        }
        saidSaved(context, if (failed) null else last)
    }
    Box(Modifier.fillMaxSize()) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.heightIn(min = 56.dp).fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                WordButton({ if (picked.isEmpty()) model.collection = null else picked = emptySet() }, if (picked.isEmpty()) Glyphs.Back else Glyphs.Close, stringResource(R.string.s_0_back))
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(
                        if (picked.isEmpty()) stringResource(R.string.s_42_apps) else Words.count(R.plurals.selected_count, picked.size),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    // App sizes are only real with Usage access; APK files can always be measured.
                    if (picked.isNotEmpty() && (apk || model.usageAllowed)) {
                        val total = (if (apk) apks else apps).orEmpty().filter { it.id in picked }.sumOf { it.bytes }
                        Text(Formatter.formatFileSize(context, total), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (picked.isEmpty()) {
                    WordButton({ query = if (query == null) "" else null }, Glyphs.Search, stringResource(R.string.s_43_search))
                    SortButton(
                        if (apk) SortOrder.entries.map(::sortLabel) else appSorts.map(::sortLabel) + RECENTLY_INSTALLED,
                        if (apk) apkSort else appSort,
                    ) { if (apk) apkSort = it else appSort = it }
                    Menu(Glyphs.More, stringResource(R.string.s_3_more)) { close ->
                        if (!apk) Item(if (showSystem) stringResource(R.string.s_44_hide_system_files) else stringResource(R.string.s_45_show_system_files), close) { systemAt = 1 - systemAt }
                        Item(stringResource(R.string.s_19_select_all), close) { picked = visible.map { it.id }.toSet() }
                        if (apk) {
                            Item(stringResource(R.string.s_46_select_installed), close) { picked = visible.filter { it.status == Words.of(R.string.w_installed) }.map { it.id }.toSet() }
                            Item(stringResource(R.string.s_47_select_older_versions), close) { picked = visible.filter { it.status == Words.of(R.string.m_53_older_than_installed) }.map { it.id }.toSet() }
                        }
                        Item(stringResource(R.string.s_48_refresh), close) { resumed++ }
                    }
                } else {
                    WordButton({ share(chosen) }, Glyphs.Share, stringResource(R.string.s_1_share), words = false)
                    if (!apk) WordButton({ save(chosen) }, Glyphs.Save, stringResource(R.string.m_57_save_apk), words = false)
                    WordButton({
                        if (apk) model.askDelete(picked) else queue = chosen.filter { !it.system }.map { it.id }
                        if (!apk) picked = emptySet()
                    }, Glyphs.Trash, if (apk) stringResource(R.string.s_11_delete) else stringResource(R.string.s_49_uninstall), words = false)
                    WordButton({ picked = visible.map { it.id }.toSet() }, Glyphs.SelectAll, stringResource(R.string.s_19_select_all), words = false)
                }
            }
            query?.let { text ->
                OutlinedTextField(
                    text, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp).autoFocus(), singleLine = true,
                    shape = CircleShape, placeholder = { Text(if (apk) stringResource(R.string.s_50_search_apk_files) else stringResource(R.string.s_51_search_apps)) },
                )
            }
            PrimaryTabRow(pager.currentPage) {
                listOf(Words.of(R.string.w_installed), Words.of(R.string.apk_files)).forEachIndexed { i, label ->
                    Tab(pager.currentPage == i, { scope.launch { pager.animateScrollToPage(i) } }, text = { Text(label) })
                }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                val all = if (page == 1) apks else apps
                if (all == null) {
                    Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                    return@HorizontalPager
                }
                val rows = shown(all, if (page == 1) apkSort else appSort, page)
                val scroll = rememberLazyListState()
                var sortedBy by remember { mutableStateOf(appSort + apkSort * 100) }
                LaunchedEffect(appSort + apkSort * 100) { if (sortedBy != appSort + apkSort * 100) { sortedBy = appSort + apkSort * 100; scroll.scrollToItem(0) } }
                LazyColumn(Modifier.fillMaxSize().fastScroll(scroll), state = scroll, contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (page == 0 && !model.usageAllowed) item {
                        // A flat line at the top, not a card.
                        Column {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.ui_see_real_app_sizes), style = MaterialTheme.typography.titleSmall)
                                    Text(stringResource(R.string.ui_choose_avefiles_allow_usage_access_then_c), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconAct({ AppStats.openSettings(context) }, label = stringResource(R.string.s_52_turn_on))
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    item {
                        Text(
                            Words.count(R.plurals.item_count, rows.size) + if (page == 0 && !model.usageAllowed) "" else " · ${Formatter.formatFileSize(context, rows.sumOf { it.bytes })}",
                            Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val sorting = if (page == 1) SortOrder.entries.getOrNull(apkSort) else appSorts.getOrNull(appSort)
                    // Sizes mean nothing until usage access is allowed.
                    val unknown = (sorting == SortOrder.LARGEST || sorting == SortOrder.SMALLEST) && page == 0 && !model.usageAllowed
                    val groups = Headings.runs(rows) { row ->
                        if (unknown) "" else sortHeading(
                            sorting ?: SortOrder.NEWEST, row.name, row.name.substringAfterLast('.', ""),
                            if (sorting == null) row.installed else row.updated, row.bytes, Words.of(R.string.w_today), Words.of(R.string.w_yesterday),
                        )
                    }
                    groups.forEachIndexed { at, (heading, group) ->
                    if (heading.isNotEmpty()) item(key = "head:$at:$heading") {
                        Text(heading, Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
                    }
                    items(group, key = { it.id }) { row ->
                        val on = row.id in picked
                        fun toggle() { picked = if (on) picked - row.id else picked + row.id }
                        Row(
                            Modifier.fillMaxWidth().combinedClickable(
                                hapticFeedbackEnabled = false,
                                onClick = {
                                    when {
                                        picked.isNotEmpty() -> toggle()
                                        page == 0 -> opened = row.id
                                        else -> model.quick = row.id
                                    }
                                },
                                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); toggle() },
                            ).background(if (on) SelectionWash else Color.Transparent).heightIn(min = 68.dp).padding(start = 16.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            row.logo?.let { Image(it.asImageBitmap(), null, Modifier.size(44.dp)) }
                                ?: Icon(Glyphs.of(FileKind.APP), null, Modifier.size(44.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(row.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(row.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (picked.isNotEmpty()) SelectMark(on)
                            else WordButton({ if (page == 0) card = row else model.quick = row.id }, Glyphs.More, Words.of(R.string.m_54_options_for, row.name))
                        }
                    }
                    }
                }
            }
        }
    }
    card?.let { row ->
        ActionCard(
            row.name, row.note,
            { row.logo?.let { Image(it.asImageBitmap(), null, Modifier.size(44.dp)) } },
            listOfNotNull(
                Act(Words.of(R.string.w_open), Glyphs.OpenOut) {
                    context.packageManager.getLaunchIntentForPackage(row.id)?.let { context.startActivity(it) }
                        ?: say(Words.of(R.string.m_10_this_app_has_no_screen_to_open))
                },
                Act(Words.of(R.string.m_55_app_settings), Glyphs.Gear) { AppStats.openInfo(context, row.id) },
                Act(Words.of(R.string.w_details), Glyphs.Info) { opened = row.id },
                Act(Words.of(R.string.m_56_share_apk), Glyphs.Share) { share(listOf(row)) },
                Act(Words.of(R.string.m_57_save_apk), Glyphs.Save) {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            AppExport.saveApk(context, row.name, row.version, AppExport.apksOf(context, row.id))
                        }
                        if (saved != null && row.split && !Options.appBundle) say(Words.of(R.string.m_59_saved_the_base_apk_only_this_a))
                        else saidSaved(context, saved)
                    }
                },
                Act(Words.of(R.string.m_60_play_store), Glyphs.Store) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${row.id}"))) }
                },
                Act(Words.of(R.string.m_61_copy_package_name), Glyphs.Clipboard) {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("package", row.id))
                },
                if (row.system) null else Act(Words.of(R.string.w_uninstall), Glyphs.Trash) { queue = listOf(row.id) },
            ),
        ) { card = null }
    }
    val still = LocalReducedMotion.current
    AnimatedVisibility(
        opened != null,
        enter = if (still) fadeIn(Motion.fade()) else slideInHorizontally(Motion.smooth()) { it } + fadeIn(Motion.smooth()),
        exit = if (still) fadeOut(Motion.fade()) else slideOutHorizontally(Motion.smooth()) { it } + fadeOut(Motion.quick()),
    ) {
        shownPage?.let { id -> AppPage(model, id, resumed, { opened = null }) { queue = listOf(id) } }
    }
    }
}

@Composable
private fun Menu(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, items: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        WordButton({ open = true }, icon, label)
        DropdownMenu(open, { open = false }) { items { open = false } }
    }
}

@Composable
private fun Item(label: String, close: () -> Unit, act: () -> Unit) =
    DropdownMenuItem({ Text(label) }, { close(); act() })
