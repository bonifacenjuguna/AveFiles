package app.avefiles.ui.screens

import android.Manifest
import android.os.Build
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.TransferLeg
import app.avefiles.TransferRun
import app.avefiles.Words
import app.avefiles.core.FileKind
import app.avefiles.core.FileKinds
import app.avefiles.core.Transfer
import app.avefiles.core.TransferKind
import app.avefiles.core.TransferLayout
import app.avefiles.core.TransferProblem
import app.avefiles.data.TransferSpec
import app.avefiles.data.TransferStore
import app.avefiles.data.Volume
import app.avefiles.ui.icons.Glyphs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private enum class Page { HOME, CHOOSE, CHECK, HISTORY }

private const val LARGE = 100L * 1024 * 1024
private const val OLD = 90L * 24 * 60 * 60 * 1000

private fun label(volume: Volume) = Words.of(if (!volume.removable) R.string.tr_phone else if (volume.usb) R.string.otg_drive else R.string.m_65_memory_card)

/** Reads the drives and works out every direction. Writes nothing. */
private fun build(spec: TransferSpec, cancelled: () -> Boolean): List<TransferLeg> {
    fun leg(from: File, to: File): TransferLeg {
        val all = Transfer.files(listOf(from), cancelled)
        val old = System.currentTimeMillis() - OLD
        val chosen = if (spec.freeUp) {
            all.filter { it.length() >= LARGE || FileKinds.of(it.name) == FileKind.VIDEO && it.lastModified() < old }
        } else {
            val byKind = all.filter { FileKinds.of(it.name).name in spec.kinds }
            val byFolder = Transfer.files(spec.folders.map { File(from, it) }.filter { it.isDirectory }, cancelled)
            val byHand = spec.files.map(::File).filter { it.isFile && it.path.startsWith(from.path + "/") }
            (byKind + byFolder + byHand).distinctBy { it.path }
        }
        val plan = Transfer.plan(
            chosen, from, to,
            layout = if (spec.dates && !spec.sync) TransferLayout.DATE else TransferLayout.KEEP,
            limit = if (TransferStore.isFat32(to.path)) Transfer.FAT_LIMIT else null,
            strictNames = to.path != android.os.Environment.getExternalStorageDirectory().path,
            cancelled = cancelled,
        )
        return TransferLeg(to, plan)
    }
    val from = File(spec.from)
    val to = File(spec.to)
    return if (spec.sync) listOf(leg(from, to), leg(to, from)) else listOf(leg(from, to))
}

@Composable
private fun Line(title: String, detail: String? = null, ticked: Boolean = false, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (ticked) Icon(Glyphs.Check, null, tint = colors.primary)
        end()
    }
    HorizontalDivider(Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun Head(text: String) = Text(
    text, Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp),
    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
)

@Composable
internal fun TransferScreen(model: AveFilesViewModel, close: () -> Unit) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatFileSize(context, bytes)
    val volumes = model.volumes
    val phone = volumes.firstOrNull { !it.removable }
    val drives = volumes.filter { it.removable }
    var page by remember { mutableStateOf(Page.HOME) }
    var fromPath by remember { mutableStateOf("") }
    var toPath by remember { mutableStateOf("") }
    var spec by remember { mutableStateOf(TransferSpec("", "")) }
    var legs by remember { mutableStateOf<List<TransferLeg>?>(null) }
    var routines by remember { mutableStateOf(TransferStore.routines(context)) }
    var picking by remember { mutableStateOf(false) }

    val from = volumes.firstOrNull { it.path == fromPath } ?: phone
    val to = volumes.firstOrNull { it.path == toPath && it.path != from?.path } ?: volumes.firstOrNull { it.path != from?.path }
    fun next(current: Volume?, other: Volume?): String {
        val choices = volumes.filter { it.path != other?.path }
        return choices.getOrNull((choices.indexOfFirst { it.path == current?.path } + 1) % choices.size.coerceAtLeast(1))?.path.orEmpty()
    }
    fun named(path: String) = volumes.firstOrNull { it.path == path }?.let(::label)
    fun title(spec: TransferSpec) = (named(spec.from) ?: File(spec.from).name) + (if (spec.sync) " ⇄ " else " → ") + (named(spec.to) ?: File(spec.to).name)
    fun check(next: TransferSpec) {
        spec = next
        legs = null
        page = Page.CHECK
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun start() {
        val ready = legs ?: return
        if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        TransferRun.start(context.applicationContext, ready, spec.move && !spec.sync, spec.verify, title(spec))
    }

    val back: () -> Unit = {
        if (TransferRun.result != null) {
            TransferRun.result = null
            page = Page.HOME
        } else if (page == Page.HOME || TransferRun.active) {
            close()
        } else {
            page = if (page == Page.CHECK && !spec.freeUp) Page.CHOOSE else Page.HOME
        }
    }
    BackHandler(onBack = back)

    val result = TransferRun.result
    LaunchedEffect(result) {
        if (result != null) {
            model.followTransfer(result.moved)
            model.refresh()
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(Words.of(R.string.tr_title), back, back = true)
        val scroll = Modifier.weight(1f).verticalScroll(rememberScrollState())
        @Composable
        fun Buttons(content: @Composable RowScope.() -> Unit) =
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp), Arrangement.spacedBy(12.dp), content = content)

        if (TransferRun.active) {
            val part = if (TransferRun.total > 0) TransferRun.done.toFloat() / TransferRun.total else 0f
            Column(scroll) {
                Head(Words.of(R.string.tr_copying))
                Text("${(part * 100).toInt()}%", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.displayLarge)
                LinearProgressIndicator({ part }, Modifier.fillMaxWidth().padding(20.dp).height(3.dp))
                Line(TransferRun.name, Words.of(R.string.tr_progress, size(TransferRun.done), size(TransferRun.total)))
            }
            Buttons {
                OutlinedButton({ TransferRun.cancel.set(true) }, Modifier.weight(1f)) { Text(Words.of(R.string.tr_cancel)) }
                Button({ TransferRun.togglePause() }, Modifier.weight(1f)) { Text(Words.of(if (TransferRun.paused) R.string.tr_resume else R.string.tr_pause)) }
            }
        } else if (result != null) {
            Column(scroll) {
                Head(Words.of(if (result.cancelled) R.string.tr_stopped else R.string.tr_finished))
                if (result.lost) Line(Words.of(R.string.tr_lost))
                Line(Words.of(R.string.tr_sent, result.sent, size(result.bytes)))
                Line(Words.of(R.string.tr_failed, result.failed.size))
                result.failed.take(50).forEach { (path, reason) ->
                    val why = when (reason) {
                        TransferProblem.MISSING -> R.string.tr_r_missing
                        TransferProblem.SPACE -> R.string.tr_r_space
                        TransferProblem.VERIFY -> R.string.tr_r_verify
                        TransferProblem.KEPT -> R.string.tr_r_kept
                        TransferProblem.WRITE -> R.string.tr_r_write
                    }
                    Line(File(path).name, Words.of(why))
                }
                Line(Words.of(R.string.tr_eject))
            }
            Buttons {
                OutlinedButton({ TransferRun.result = null; check(spec) }, Modifier.weight(1f), enabled = spec.from.isNotEmpty()) { Text(Words.of(R.string.tr_again)) }
                Button({ TransferRun.result = null; page = Page.HOME }, Modifier.weight(1f)) { Text(Words.of(R.string.tr_done)) }
            }
        } else if (page == Page.HISTORY) {
            val history = remember { TransferStore.history(context) }
            Column(scroll) {
                if (history.isEmpty()) Line(Words.of(R.string.tr_no_history))
                history.forEach {
                    val whenText = DateUtils.formatDateTime(context, it.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
                    Line(it.label, "$whenText · " + Words.of(R.string.tr_sent, it.sent, size(it.bytes)) + " · " + Words.of(R.string.tr_failed, it.failed))
                }
            }
        } else if (page == Page.HOME) {
            Column(scroll) {
                if (drives.isEmpty()) Line(Words.of(R.string.tr_none))
                Head(Words.of(R.string.tr_from))
                from?.let { Line(label(it), Words.of(R.string.tr_free, size(it.free)), onClick = { fromPath = next(it, null) }) }
                TextButton({ val old = from?.path.orEmpty(); fromPath = to?.path.orEmpty(); toPath = old }, Modifier.align(Alignment.CenterHorizontally), enabled = drives.isNotEmpty()) {
                    Text(Words.of(R.string.tr_swap))
                }
                Head(Words.of(R.string.tr_to))
                to?.let { Line(label(it), Words.of(R.string.tr_free, size(it.free)), onClick = { toPath = next(it, from) }) }
                if (routines.isNotEmpty()) Head(Words.of(R.string.tr_routines))
                routines.forEach { routine ->
                    val here = named(routine.from) != null && named(routine.to) != null
                    val detail = routine.kinds.size + routine.folders.size + routine.files.size
                    Line(title(routine), if (here) detail.takeIf { it > 0 }?.toString() else Words.of(R.string.tr_none), onClick = { if (here) check(routine) }) {
                        TextButton({ routines = routines - routine; TransferStore.saveRoutines(context, routines) }) { Text(Words.of(R.string.tr_remove)) }
                    }
                }
                Head(Words.of(R.string.tr_more))
                Line(Words.of(R.string.tr_free_up), Words.of(R.string.tr_free_up_sub), onClick = {
                    val drive = to?.takeIf { it.removable } ?: drives.firstOrNull()
                    if (phone != null && drive != null) check(TransferSpec(phone.path, drive.path, move = true, freeUp = true))
                })
                Line(Words.of(R.string.tr_history), onClick = { page = Page.HISTORY })
            }
            Buttons {
                val ready = from != null && to != null
                OutlinedButton({ spec = TransferSpec(from!!.path, to!!.path, sync = true); page = Page.CHOOSE }, Modifier.weight(1f), enabled = ready) { Text(Words.of(R.string.tr_sync)) }
                Button({ spec = TransferSpec(from!!.path, to!!.path); page = Page.CHOOSE }, Modifier.weight(1f), enabled = ready) { Text(Words.of(R.string.tr_choose)) }
            }
        } else if (page == Page.CHOOSE) {
            val tops = remember(spec.from) {
                File(spec.from).listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") && it.name != "Android" }?.map { it.name }?.sorted().orEmpty()
            }
            fun Set<String>.flip(value: String) = if (value in this) this - value else this + value
            Column(scroll) {
                if (spec.sync) Line(Words.of(R.string.tr_sync_note))
                Head(Words.of(R.string.tr_what))
                listOf(FileKind.AUDIO to R.string.tr_music, FileKind.VIDEO to R.string.tr_videos, FileKind.IMAGE to R.string.tr_photos, FileKind.DOCUMENT to R.string.tr_documents).forEach { (kind, name) ->
                    Line(Words.of(name), ticked = kind.name in spec.kinds, onClick = { spec = spec.copy(kinds = spec.kinds.flip(kind.name)) })
                }
                if (!spec.sync) Line(Words.of(R.string.tr_files), spec.files.size.takeIf { it > 0 }?.toString(), onClick = { picking = true })
                if (!spec.sync) {
                    Head(Words.of(R.string.tr_options))
                    Line(Words.of(R.string.tr_move), Words.of(R.string.tr_move_sub), spec.move, { spec = spec.copy(move = !spec.move) })
                    Line(Words.of(R.string.tr_dates), ticked = spec.dates, onClick = { spec = spec.copy(dates = !spec.dates) })
                }
                Line(Words.of(R.string.tr_verify), Words.of(R.string.tr_verify_sub), spec.verify, { spec = spec.copy(verify = !spec.verify) })
                if (tops.isNotEmpty()) Head(Words.of(R.string.tr_folders))
                tops.forEach { Line(it, ticked = it in spec.folders, onClick = { spec = spec.copy(folders = spec.folders.flip(it)) }) }
            }
            Buttons {
                Button({ check(spec) }, Modifier.weight(1f), enabled = spec.kinds.isNotEmpty() || spec.folders.isNotEmpty() || spec.files.isNotEmpty()) { Text(Words.of(R.string.tr_check)) }
            }
        } else {
            LaunchedEffect(spec) {
                legs = withContext(Dispatchers.IO) {
                    val job = currentCoroutineContext()
                    build(spec) { !job.isActive }
                }
            }
            val ready = legs
            var fits = true
            Column(scroll) {
                Head(title(spec))
                if (ready == null) {
                    Line(Words.of(R.string.tr_checking))
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp))
                } else {
                    ready.forEach { leg ->
                        val plan = leg.plan
                        if (spec.sync) Head("→ " + (named(leg.destination.path) ?: leg.destination.name))
                        Line(Words.of(R.string.tr_new, plan.count(TransferKind.NEW)))
                        Line(Words.of(R.string.tr_duplicates, plan.count(TransferKind.DUPLICATE)))
                        Line(Words.of(R.string.tr_clashes, plan.count(TransferKind.CLASH)))
                        listOf(TransferKind.TOO_BIG to R.string.tr_too_big, TransferKind.BAD_NAME to R.string.tr_bad_name).forEach { (kind, text) ->
                            val left = plan.items.filter { it.kind == kind }
                            if (left.isNotEmpty()) Line(Words.of(text, left.size), left.take(5).joinToString { it.source.name })
                        }
                        val free = leg.destination.usableSpace
                        Line(Words.of(R.string.tr_to_send, size(plan.bytes)), Words.of(R.string.tr_free, size(free)))
                        if (plan.bytes > free) {
                            fits = false
                            Line(Words.of(R.string.tr_no_space, size(plan.bytes - free)))
                        }
                    }
                    if (ready.all { it.plan.going.isEmpty() }) Line(Words.of(R.string.tr_nothing))
                }
                val saved = spec in routines
                Line(Words.of(R.string.tr_save), ticked = saved, onClick = {
                    routines = if (saved) routines - spec else routines + spec
                    TransferStore.saveRoutines(context, routines)
                })
            }
            Buttons {
                OutlinedButton(back, Modifier.weight(1f)) { Text(Words.of(R.string.tr_back)) }
                Button(::start, Modifier.weight(1f), enabled = fits && ready?.any { it.plan.going.isNotEmpty() } == true) { Text(Words.of(R.string.tr_start)) }
            }
        }
    }
    if (picking) FilePicker(Words.of(R.string.tr_files), true, { it.path.startsWith(spec.from + "/") }, { picking = false }, File(spec.from)) { chosen ->
        picking = false
        spec = spec.copy(files = chosen.map { it.path }.toSet())
    }
}
