package app.avefiles.ui.screens

import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.storage.StorageManager
import android.os.Build
import android.content.Intent
import app.avefiles.ui.actions.dockRoom
import app.avefiles.ui.theme.DeleteRed
import androidx.compose.material3.ButtonDefaults
import app.avefiles.Words
import app.avefiles.ui.WordButton

import app.avefiles.ui.fastScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import app.avefiles.ui.SelectMark
import app.avefiles.ui.rememberChoice
import android.text.format.Formatter
import app.avefiles.core.FileKinds
import app.avefiles.data.AppStats
import androidx.core.content.pm.PackageInfoCompat
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.Category
import app.avefiles.R
import app.avefiles.StoragePage
import app.avefiles.Tab
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.Candidate
import app.avefiles.core.Care
import app.avefiles.core.FileKind
import app.avefiles.core.Junk
import app.avefiles.core.PhotoMark
import app.avefiles.core.PhotoMatch
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

@Composable
fun StorageScreen(model: AveFilesViewModel) {
    val page = model.storagePage
    val leave = {
        when {
            model.storageFromTools && page == model.toolPage -> model.select(Tab.TOOLS)
            page == null -> model.select(Tab.HOME)
            else -> model.storagePage = null
        }
    }
    // Sheets and pages drawn above this screen register later, so they get Back first.
    BackHandler { if (model.confirmingDelete) model.keepAfterAll() else leave() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            WordButton(leave, Glyphs.Back, stringResource(R.string.back))
            Text(
                stringResource(
                    when (page) {
                        null -> R.string.storage_title
                        StoragePage.DUPLICATES -> R.string.duplicates
                        StoragePage.RECLAIM -> R.string.reclaim
                        StoragePage.CLEAN_UP -> R.string.clean_up
                        StoragePage.SIZES -> R.string.folder_sizes
                        StoragePage.ORGANISE -> R.string.organise
                    },
                ),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = 8.dp).semantics { heading() },
            )
        }
        when (page) {
            null -> Overview(model)
            StoragePage.RECLAIM -> Reclaim(model)
            StoragePage.DUPLICATES -> Duplicates(model)
            StoragePage.CLEAN_UP -> CleanUp(model)
            StoragePage.SIZES -> FolderSizesPage(model)
            StoragePage.ORGANISE -> OrganisePage(model)
        }
    }
}

@Composable
private fun size(bytes: Long): String = Formatter.formatFileSize(LocalContext.current, bytes)

private fun colour(kind: FileKind?) = when (kind) {
    FileKind.AUDIO -> Color(0xFF6EA8FE)
    FileKind.VIDEO -> Color(0xFFB794F6)
    FileKind.ARCHIVE -> Color(0xFFF6B35C)
    FileKind.IMAGE -> Color(0xFF5FD0A5)
    FileKind.DOCUMENT -> Color(0xFFF27D8B)
    FileKind.APP -> Color(0xFFD9C94A)
    else -> Color(0xFF8D93A5)
}

/** Flat rows and dividers; no cards. */
@Composable
private fun Overview(model: AveFilesViewModel) {
    LaunchedEffect(model.volumes, model.revision) { model.countCategories() }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val shown = Category.entries.filter { it != Category.DOWNLOADS }.sortedByDescending { model.sizes[it] ?: 0L }
    val listed = shown.sumOf { model.sizes[it] ?: 0L }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        model.volumes.forEach { volume ->
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(size(volume.free), style = MaterialTheme.typography.displayMedium)
                    Text(
                        stringResource(if (volume.removable) R.string.free_on_card else R.string.free_of, size(volume.total)),
                        color = muted,
                    )
                }
                Button({ model.select(Tab.BROWSE); model.browse(volume.path) }) { Text(stringResource(R.string.tab_browse)) }
            }
        }
        Button(
            { model.storagePage = StoragePage.RECLAIM },
            Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(min = 56.dp),
        ) {
            Icon(Glyphs.Trash, null)
            Text(stringResource(R.string.reclaim), Modifier.padding(start = 10.dp))
        }
        Text(stringResource(R.string.your_files, size(listed)), color = muted, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
        Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape), Arrangement.spacedBy(2.dp)) {
            shown.forEach {
                val bytes = model.sizes[it] ?: 0L
                if (bytes > 0) {
                    val share = (bytes.toFloat() / listed).coerceAtLeast(0.01f)
                    Box(Modifier.weight(share).fillMaxHeight().background(colour(it.kind)))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        shown.forEach {
            Line({ model.openCategory(it) }) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(colour(it.kind)))
                Text(if (it == Category.APPS) Words.of(R.string.apk_files) else stringResource(it.title), Modifier.weight(1f))
                Text(size(model.sizes[it] ?: 0L), color = muted)
            }
        }
        val context = LocalContext.current
        val used = model.volumes.sumOf { it.total - it.free }
        val apps = model.appBytes
        if (apps == null) {
            Line({ model.openCategory(Category.APPS) }) {
                Text(stringResource(R.string.ui_installed_apps), Modifier.weight(1f))
                Text(if (model.usageAllowed) stringResource(R.string.s_138_measuring) else stringResource(R.string.s_139_set_up_in_apps), color = MaterialTheme.colorScheme.primary)
            }
        } else {
            Line({ model.openCategory(Category.APPS) }) {
                Text(stringResource(R.string.ui_installed_apps_and_data), Modifier.weight(1f))
                Text(size(apps), color = muted)
            }
        }
        // Android does not show what is in here, so a tap says why.
        Line({ model.show(R.string.storage_system_locked) }) {
            Text(if (apps == null) stringResource(R.string.s_140_apps_system_and_other) else stringResource(R.string.s_141_system_and_other), Modifier.weight(1f))
            Text(size((used - listed - (apps ?: 0L)).coerceAtLeast(0L)), color = muted)
        }
        Spacer(Modifier.height(20.dp))
        Line({ model.storagePage = StoragePage.DUPLICATES }) {
            Icon(Glyphs.Copy, null)
            Text(stringResource(R.string.duplicates), Modifier.weight(1f))
        }
        Line({ model.storagePage = StoragePage.CLEAN_UP }) {
            Icon(Glyphs.Trash, null)
            Text(stringResource(R.string.clean_up), Modifier.weight(1f))
        }
        listOf(Triple(StoragePage.SIZES, R.string.folder_sizes, Glyphs.Folder), Triple(StoragePage.ORGANISE, R.string.organise, Glyphs.Sort)).forEach { (page, title, icon) ->
            Line({ model.storagePage = page }) {
                Icon(icon, null)
                Text(stringResource(title), Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(dockRoom().dp))
    }
}

@Composable
private fun Line(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically, content,
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** One row of a result list, under [heading] when it starts a group. */
private data class Found(val item: Candidate, val heading: String?, val note: String, val preselected: Boolean, val group: String? = null, val original: Boolean = false)

@Composable
private fun Duplicates(model: AveFilesViewModel) {
    var mode by rememberChoice("duplicates_mode", 0)
    val similar = mode == 1
    // Flat text tabs with a line under the chosen one: no boxes.
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        listOf(Words.of(R.string.m_157_exact_copies), Words.of(R.string.m_158_similar_photos)).forEachIndexed { i, label ->
            val on = mode == i
            Column(
                Modifier.weight(1f).selectable(on, role = Role.Tab) { mode = i }.padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    label, Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.titleSmall,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(Modifier.fillMaxWidth().height(if (on) 3.dp else 1.dp).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
            }
        }
    }
    val store = File(LocalContext.current.cacheDir, "photo_marks")
    // A fresh list per mode, so ticks never carry across.
    key(similar) {
        if (similar) {
            Results(model, stringResource(R.string.s_142_no_similar_photos)) { roots, cancelled -> similarPhotos(store, roots, cancelled) }
        } else {
            Results(model, stringResource(R.string.no_duplicates)) { roots, cancelled ->
                val exact = Care.duplicates(roots, cancelled)
                val taken = exact.flatMap { g -> (g.copies + g.original).map { it.path } }.toSet()
                exact.flatMap { group ->
                    val set = group.original.path
                    val heading = Words.of(R.string.dup_identical, group.copies.size + 1)
                    listOf(Found(group.original, heading, Words.of(R.string.dup_original) + "  ·  " + set, false, set, true)) +
                        group.copies.map { Found(it, null, it.path, true, set) }
                } + Care.lookAlikes(roots, taken, cancelled).flatMap { group ->
                    val set = group.original.path
                    val heading = Words.of(R.string.dup_same_name, group.copies.size + 1)
                    // Different content is possible, so nothing here is ticked for the owner.
                    listOf(Found(group.original, heading, set, false, set)) +
                        group.copies.map { Found(it, null, it.path, false, set) }
                }
            }
        }
    }
}

/** Reads a small copy of the picture and describes it. */
private fun fingerprint(file: File): PhotoMark? = runCatching {
    val side = PhotoMatch.SIDE
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= side) sample *= 2
    val full = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })!!
    val pixels = IntArray(side * side)
    Bitmap.createScaledBitmap(full, side, side, true).getPixels(pixels, 0, side, 0, 0, side, side)
    PhotoMatch.mark(pixels, bounds.outWidth, bounds.outHeight)
}.getOrNull()

/** Fingerprints are remembered, so a second scan only reads new or changed photos. */
private class MarkCache(private val store: File) {
    private val old: Map<String, PhotoMark> = runCatching {
        store.readLines().mapNotNull { line ->
            runCatching {
                val p = line.split('\t')
                p[0] + "\t" + p[1] + "\t" + p[2] to PhotoMark(
                    p[3].toLong(), p[4].toLong(), p[5].toInt(), p[6].toInt(), p[7].toInt(), p[8].toFloat(), p[9].toFloat(), p[10].toLong(),
                )
            }.getOrNull()
        }.toMap()
    }.getOrDefault(emptyMap())
    private val seen = StringBuilder()

    fun mark(file: File): PhotoMark? {
        val key = "${file.path}\t${file.length()}\t${file.lastModified()}"
        val m = old[key] ?: fingerprint(file) ?: return null
        with(m) { seen.append(listOf(key, edges, shapes, red, green, blue, aspect, sharpness, pixels).joinToString("\t")).append('\n') }
        return m
    }

    fun save() {
        runCatching { store.writeText(seen.toString()) }
    }
}

/** Nothing is ticked: alike is not identical, so the person chooses. The best is kept. */
private fun similarPhotos(store: File, roots: List<File>, cancelled: () -> Boolean): List<Found> {
    val cache = MarkCache(store)
    val photos = roots.asSequence().flatMap { root ->
        root.walkTopDown().onEnter {
            !cancelled() && (it == root || (!it.name.startsWith('.') && !(it.name in setOf("data", "obb") && it.parentFile?.name == "Android")))
        }
    }.filter { it.isFile && FileKinds.of(it.name) == FileKind.IMAGE && it.length() > 20_000 }
        .distinctBy { it.path }
        .mapNotNull { file -> if (cancelled()) null else cache.mark(file)?.let { file to it } }
        .toList()
    if (!cancelled()) cache.save()
    return PhotoMatch.groups(photos, cancelled).flatMap { group ->
        val (best, bestMark) = group.first()
        val top = Found(
            Candidate(best.path, best.length(), best.lastModified()), Words.of(R.string.dup_alike, group.size),
            Words.of(R.string.dup_best) + "  ·  " + best.path, false, best.path, true,
        )
        listOf(top) + group.drop(1).map { (file, mark) ->
            val softer = if (mark.sharpness < bestMark.sharpness * 0.6f) Words.of(R.string.m_159_blurrier) else ""
            val lower = if (mark.pixels < bestMark.pixels * 0.8) Words.of(R.string.m_160_lower_resolution) else ""
            Found(Candidate(file.path, file.length(), file.lastModified()), null, softer + lower + file.path, true, best.path)
        }
    }
}

@Composable
private fun CleanUp(model: AveFilesViewModel) {
    val titles = mapOf(
        Junk.TEMPORARY to stringResource(R.string.junk_temporary),
        Junk.EMPTY_FOLDERS to stringResource(R.string.junk_empty),
        Junk.APK to stringResource(R.string.junk_apk),
        Junk.ARCHIVES to Words.of(R.string.m_162_zips_already_fully_extracted),
        Junk.EMPTY_FILES to Words.of(R.string.m_163_empty_files),
        Junk.SENT_MEDIA to Words.of(R.string.m_164_whatsapp_media_you_sent),
        Junk.VOICE_NOTES to Words.of(R.string.m_165_voice_notes_older_than_90_days),
        Junk.RECORDINGS to Words.of(R.string.m_166_screen_recordings_older_than_9),
        Junk.OLD_SCREENSHOTS to Words.of(R.string.m_167_screenshots_older_than_90_days),
        Junk.OLD_DOWNLOADS to Words.of(R.string.m_168_downloads_older_than_90_days),
        Junk.LARGE to stringResource(R.string.junk_large),
    )
    val context = LocalContext.current
    // Android lets a file manager ask for this; it shows its own question and does the clearing.
    val cache = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    if (Build.VERSION.SDK_INT >= 30) Column(Modifier.padding(horizontal = 20.dp)) {
        Line({ runCatching { cache.launch(Intent(StorageManager.ACTION_CLEAR_APP_CACHE)) }.onFailure { model.show(R.string.problem_failed) } }) {
            Icon(Glyphs.Trash, null)
            Text(stringResource(R.string.clear_app_cache), Modifier.weight(1f))
        }
    }
    Results(model, stringResource(R.string.nothing_to_clean)) { roots, cancelled ->
        Care.junk(roots, System.currentTimeMillis(), cancelled).flatMap { (kind, items) ->
            // Only what is certainly safe starts ticked.
            val safe = kind == Junk.TEMPORARY || kind == Junk.EMPTY_FOLDERS || kind == Junk.ARCHIVES
            items.mapIndexed { i, item ->
                // An installer whose app is already on the phone, same or newer, is safe to drop.
                val have = if (kind == Junk.APK) AppStats.compare(context, item.path) else null
                val done = have?.second?.let { it >= PackageInfoCompat.getLongVersionCode(have.first) } == true
                val note = if (done) Words.of(R.string.m_169_already_installed, item.path) else item.path
                Found(item, if (i == 0) titles.getValue(kind) else null, note, safe || done)
            }
        }
    }
}

/** Everything that is safe to remove, in one list, already ticked. */
@Composable
private fun Reclaim(model: AveFilesViewModel) {
    val context = LocalContext.current
    Results(model, stringResource(R.string.nothing_to_clean)) { roots, cancelled ->
        val copies = Care.duplicates(roots, cancelled).flatMap { group ->
            group.copies.map { it to Words.of(R.string.m_170_same_as, group.original.path) }
        }
        val junk = Care.junk(roots, System.currentTimeMillis(), cancelled)
        val temporary = listOf(Junk.TEMPORARY, Junk.EMPTY_FOLDERS).flatMap { junk[it].orEmpty() }.map { it to it.path }
        val zips = junk[Junk.ARCHIVES].orEmpty().map { it to Words.of(R.string.m_171_already_extracted, it.path) }
        val installers = junk[Junk.APK].orEmpty().filter { item ->
            val found = AppStats.compare(context, item.path)
            found?.second?.let { it >= PackageInfoCompat.getLongVersionCode(found.first) } == true
        }.map { it to Words.of(R.string.m_172_already_installed, it.path) }
        val used = mutableSetOf<String>()
        listOf(
            Words.of(R.string.m_173_extra_copies) to copies,
            Words.of(R.string.w_leftovers) to temporary,
            Words.of(R.string.m_174_extracted_zips) to zips,
            Words.of(R.string.m_175_installers_you_no_longer_need) to installers,
        ).flatMap { (title, items) ->
            // A file can match two rules but is listed once.
            items.filter { used.add(it.first.path) }
                .mapIndexed { i, (item, note) -> Found(item, if (i == 0) title else null, note, true) }
        }
    }
}

/** Scans, lists with tick boxes, and hands the ticked paths to the usual delete sheet. */
@Composable
private fun Results(model: AveFilesViewModel, empty: String, scan: (List<File>, () -> Boolean) -> List<Found>) {
    var found by remember { mutableStateOf<List<Found>?>(null) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    // Set after a tick that would have left nothing of a set.
    var held by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Coming back to the app must not throw results away: only what is gone is taken off the list.
    LaunchedEffect(model.revision) {
        val before = found ?: return@LaunchedEffect
        val left = withContext(Dispatchers.IO) { before.filter { File(it.item.path).exists() } }
        found = left
        picked = picked.intersect(left.map { it.item.path }.toSet())
    }
    LaunchedEffect(model.volumes.map { it.path }) {
        found = null
        val roots = model.volumes.map { File(it.path) }
        val result = withContext(Dispatchers.IO) { scan(roots) { !isActive } }
        found = result
        picked = result.filter { it.preselected }.map { it.item.path }.toSet()
    }
    // A cancelled delete must not leave files selected for another screen.
    LaunchedEffect(model.confirmingDelete) { if (!model.confirmingDelete) model.clearSelection() }

    val list = found
    if (list == null) {
        Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Text(stringResource(R.string.scanning), color = muted, modifier = Modifier.padding(16.dp))
        }
        return
    }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Text(empty, color = muted) }
        return
    }
    val bytes = list.filter { it.item.path in picked }.sumOf { it.item.size }
    Text(size(bytes), style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(horizontal = 20.dp))
    Text(
        stringResource(if (model.trashOn) R.string.selected_to_trash else R.string.selected_forever),
        color = muted, modifier = Modifier.padding(horizontal = 20.dp),
    )
    Column {
        val scroll = rememberLazyListState()
        LazyColumn(Modifier.weight(1f).fastScroll(scroll), state = scroll) {
            items(list, key = { it.item.path }) { row ->
                row.heading?.let {
                    Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 4.dp))
                }
                val on = row.item.path in picked
                Row(
                    Modifier.fillMaxWidth().toggleable(on) { tick ->
                        held = tick && row.group != null && list.none { it.group == row.group && it.item.path != row.item.path && it.item.path !in picked }
                        if (!held) picked = if (tick) picked + row.item.path else picked - row.item.path
                    }
                        .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    if (FileKinds.of(File(row.item.path).name) == FileKind.IMAGE) Thumb(row.item.path)
                    Column(Modifier.weight(1f)) {
                        Text(File(row.item.path).name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(shortNote(row.note, model), style = MaterialTheme.typography.bodySmall, color = if (row.original) MaterialTheme.colorScheme.primary else muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text(size(row.item.size), color = muted)
                    SelectMark(on)
                }
                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        if (held) Text(stringResource(R.string.dup_keep_one), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        Button(
            onClick = { model.askDelete(picked) },
            enabled = picked.isNotEmpty() && model.busy == null,
            colors = ButtonDefaults.buttonColors(containerColor = DeleteRed, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.delete_selected, picked.size)) }
    }
}

/** Storage roots by their short names, so that the telling end of a path fits. */
private fun shortNote(note: String, model: AveFilesViewModel): String =
    model.volumes.fold(note) { text, volume ->
        text.replace(volume.path + "/", (if (volume.usb) "OTG" else if (volume.removable) Words.of(R.string.w_external) else Words.of(R.string.w_internal)) + "/")
    }

/** A small look at a picture, so that it can be judged before it is ticked. */
@Composable
private fun Thumb(path: String) {
    val picture by produceState<Bitmap?>(null, path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                var sample = 1
                while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 320) sample *= 2
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
