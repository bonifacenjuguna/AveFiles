package app.avefiles.ui.screens

import app.avefiles.ui.rememberHaptics
import app.avefiles.ui.actions.dockRoom
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView
import android.Manifest
import android.os.BatteryManager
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

private const val REVIEW = 300
/** Space left free on the destination. */
private const val RESERVE = 32L * 1024 * 1024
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
            Transfer.important(chosen), from, to,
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
private fun Line(
    title: String, detail: String? = null, ticked: Boolean = false, onClick: (() -> Unit)? = null,
    used: Float? = null, mark: ImageVector? = null, pick: Boolean = false, end: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        if (mark != null) Icon(mark, null, Modifier.size(24.dp), tint = colors.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            // Tabular figures keep changing numbers from shifting sideways.
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"))
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = colors.onSurfaceVariant)
            if (used != null) LinearProgressIndicator({ used }, Modifier.fillMaxWidth().padding(top = 8.dp).height(4.dp))
        }
        // A choice shows an empty ring until it is picked, so it reads as something to tap.
        if (pick || ticked) Box(
            Modifier.size(26.dp).then(
                if (ticked) Modifier.background(colors.onSurface, CircleShape) else Modifier.border(1.5.dp, colors.outline, CircleShape),
            ),
            Alignment.Center,
        ) {
            if (ticked) Icon(Glyphs.Check, null, Modifier.size(16.dp), tint = colors.background)
        }
        end()
    }
}

@Composable
private fun Head(text: String) = Text(
    text, Modifier.padding(start = 20.dp, top = 24.dp, bottom = 6.dp),
    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

private fun mark(volume: Volume) = if (!volume.removable) Glyphs.Smartphone else if (volume.usb) Glyphs.Usb else Glyphs.SdCard

/** One end of the transfer, large enough to read at a glance. Tapping it picks the next drive. */
@Composable
private fun End(heading: String, volume: Volume, free: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).background(colors.onSurface, CircleShape), Alignment.Center) {
            Icon(mark(volume), null, tint = colors.background)
        }
        Column(Modifier.weight(1f).padding(start = 18.dp)) {
            Text(heading, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(label(volume), style = MaterialTheme.typography.headlineSmall)
            Text(free, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = colors.onSurfaceVariant)
            LinearProgressIndicator({ volume.usedFraction }, Modifier.fillMaxWidth().padding(top = 8.dp).height(4.dp))
        }
    }
}

@Composable
internal fun TransferScreen(model: AveFilesViewModel, preset: TransferSpec, close: () -> Unit) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatFileSize(context, bytes)
    val volumes = model.volumes
    val haptics = rememberHaptics()
    val view = LocalView.current
    // The screen stays on only while progress is being watched.
    DisposableEffect(TransferRun.active, TransferRun.paused) {
        view.keepScreenOn = TransferRun.active && !TransferRun.paused
        onDispose { view.keepScreenOn = false }
    }
    // One tap on the wrist when a run seen here ends, not when an old result is reopened.
    var watched by remember { mutableStateOf(false) }
    LaunchedEffect(TransferRun.active) {
        if (TransferRun.active) watched = true
        else if (watched) { watched = false; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    val phone = volumes.firstOrNull { !it.removable }
    val drives = volumes.filter { it.removable }
    var page by remember { mutableStateOf(if (preset.from.isEmpty()) Page.HOME else Page.CHOOSE) }
    var fromPath by remember { mutableStateOf(preset.from) }
    var toPath by remember { mutableStateOf(preset.to) }
    var spec by remember { mutableStateOf(preset) }
    var suggested by remember { mutableStateOf(listOf<Pair<Int, TransferSpec>>()) }
    var legs by remember { mutableStateOf<List<TransferLeg>?>(null) }
    var routines by remember { mutableStateOf(TransferStore.routines(context)) }
    var picking by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf(false) }
    var excluded by remember { mutableStateOf(setOf<String>()) }
    var fresh by remember { mutableStateOf(mapOf<TransferSpec, Int>()) }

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
        review = false
        excluded = emptySet()
        page = Page.CHECK
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun start() {
        TransferStore.remember(context, spec)
        val ready = legs?.map { leg -> leg.copy(plan = leg.plan.without(excluded)) } ?: return
        if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        TransferRun.start(context.applicationContext, ready, spec.move && !spec.sync, spec.verify, title(spec))
    }

    val back: () -> Unit = {
        if (TransferRun.result != null) {
            TransferRun.result = null
            page = Page.HOME
        } else if (page == Page.HOME || TransferRun.active || page == Page.CHOOSE && preset.from.isNotEmpty()) {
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
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = dockRoom().dp),
                Arrangement.spacedBy(12.dp), content = content,
            )

        if (TransferRun.active) {
            val part = if (TransferRun.total > 0) TransferRun.done.toFloat() / TransferRun.total else 0f
            Column(scroll) {
                val smooth by animateFloatAsState(part, label = "transfer")
                Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 24.dp).size(220.dp), Alignment.Center) {
                    CircularProgressIndicator(
                        { smooth }, Modifier.fillMaxSize(), strokeWidth = 8.dp,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Words.percent((part * 100).toInt()), style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"))
                        Text(Words.of(if (TransferRun.paused) R.string.tr_paused else R.string.tr_copying), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Line(TransferRun.name, Words.of(R.string.tr_progress, size(TransferRun.done), size(TransferRun.total)))
                Line(Words.of(R.string.tr_count, TransferRun.count, TransferRun.files))
                val speed = TransferRun.speed
                if (speed > 0 && !TransferRun.paused) {
                    val left = (TransferRun.total - TransferRun.done).coerceAtLeast(0) / speed
                    Line(Words.of(R.string.tr_left, DateUtils.formatElapsedTime(left)), Words.of(R.string.tr_speed, size(speed)))
                }
            }
            Buttons {
                OutlinedButton({ TransferRun.cancel.set(true) }, Modifier.weight(1f)) { Text(Words.of(R.string.tr_cancel)) }
                Button({ TransferRun.pauseFromApp(context.applicationContext) }, Modifier.weight(1f)) { Text(Words.of(if (TransferRun.paused) R.string.tr_resume else R.string.tr_pause)) }
            }
        } else if (result != null) {
            Column(scroll) {
                val good = !result.cancelled && !result.lost && result.failed.isEmpty()
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(88.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape), Alignment.Center) {
                        Icon(if (good) Glyphs.Check else Glyphs.Info, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.background)
                    }
                    Text(Words.of(if (result.cancelled) R.string.tr_stopped else R.string.tr_finished), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineSmall)
                }
                if (result.lost) Line(Words.of(R.string.tr_lost))
                Line(Words.of(R.string.tr_sent, result.sent, size(result.bytes)))
                if (result.failed.isNotEmpty()) Line(Words.of(R.string.tr_failed, result.failed.size))
                Line(Words.of(R.string.tr_took, DateUtils.formatElapsedTime(TransferRun.seconds)))
                result.failed.take(50).forEach { (path, reason) ->
                    val why = when (reason) {
                        TransferProblem.MISSING -> R.string.tr_r_missing
                        TransferProblem.SPACE -> R.string.tr_r_space
                        TransferProblem.VERIFY -> R.string.tr_r_verify
                        TransferProblem.KEPT -> R.string.tr_r_kept
                        TransferProblem.WRITE -> R.string.tr_r_write
                    }
                    Line(File(path).name, Words.of(why)) {
                        // A kept original was copied already, so sending it again would double it.
                        if (reason != TransferProblem.KEPT) TextButton({ TransferRun.retry(context.applicationContext, setOf(path)) }) { Text(Words.of(R.string.tr_retry)) }
                    }
                }
                Line(Words.of(R.string.tr_eject))
            }
            Buttons {
                val again = result.failed.filter { it.second != TransferProblem.KEPT }.map { it.first }.toSet()
                if (again.isNotEmpty() && !result.lost) {
                    OutlinedButton({ TransferRun.retry(context.applicationContext, again) }, Modifier.weight(1f)) { Text(Words.of(R.string.tr_retry_failed)) }
                } else {
                    OutlinedButton({ TransferRun.result = null; check(spec) }, Modifier.weight(1f), enabled = spec.from.isNotEmpty()) { Text(Words.of(R.string.tr_again)) }
                }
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
            // How much each routine would send now. Reads only.
            LaunchedEffect(routines, volumes.map { it.path }) {
                fresh = emptyMap()
                withContext(Dispatchers.IO) {
                    val job = currentCoroutineContext()
                    routines.filter { named(it.from) != null && named(it.to) != null }.forEach { routine ->
                        val count = build(routine) { !job.isActive }.sumOf { it.plan.going.size }
                        if (job.isActive) fresh = fresh + (routine to count)
                    }
                }
            }
            val drive = to?.takeIf { it.removable } ?: drives.firstOrNull()
            LaunchedEffect(phone?.path, drive?.path, result) {
                suggested = emptyList()
                if (phone != null && drive != null) withContext(Dispatchers.IO) {
                    val job = currentCoroutineContext()
                    listOf(setOf(FileKind.IMAGE.name, FileKind.VIDEO.name), setOf(FileKind.AUDIO.name)).forEach { kinds ->
                        val idea = TransferSpec(phone.path, drive.path, kinds)
                        val count = build(idea) { !job.isActive }.sumOf { it.plan.going.size }
                        if (job.isActive && count > 0) suggested = suggested + (count to idea)
                    }
                }
            }
            Column(scroll) {
                from?.let { End(Words.of(R.string.tr_from), it, Words.of(R.string.tr_free, size(it.free))) { fromPath = next(it, null) } }
                val target = to
                if (target == null) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Glyphs.Usb, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
                        Text(Words.of(R.string.tr_none), Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                } else {
                    Row(Modifier.padding(start = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                        Circle(Glyphs.Sort, Words.of(R.string.tr_swap), on = false, size = 44) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val old = from?.path.orEmpty()
                            fromPath = target.path
                            toPath = old
                        }
                        Text(Words.of(R.string.tr_swap), Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    End(Words.of(R.string.tr_to), target, Words.of(R.string.tr_free, size(target.free))) { toPath = next(target, from) }
                }
                if (suggested.isNotEmpty()) Head(Words.of(R.string.tr_suggested))
                suggested.forEach { (count, idea) ->
                    val text = if (FileKind.AUDIO.name in idea.kinds) R.string.tr_new_music else R.string.tr_new_media
                    Line(Words.of(text, count), title(idea), onClick = { check(idea) }, mark = Glyphs.Sparkles)
                }
                if (routines.isNotEmpty()) Head(Words.of(R.string.tr_routines))
                routines.forEach { routine ->
                    val here = named(routine.from) != null && named(routine.to) != null
                    Line(title(routine), if (here) fresh[routine]?.let { Words.of(R.string.tr_new, it) } else Words.of(R.string.tr_none), onClick = { if (here) check(routine) }, mark = Glyphs.Repeat) {
                        TextButton({ routines = routines - routine; TransferStore.saveRoutines(context, routines) }) { Text(Words.of(R.string.tr_remove)) }
                    }
                }
                Head(Words.of(R.string.tr_more))
                Line(Words.of(R.string.tr_free_up), Words.of(R.string.tr_free_up_sub), mark = Glyphs.Sparkles, onClick = {
                    val drive = to?.takeIf { it.removable } ?: drives.firstOrNull()
                    if (phone != null && drive != null) check(TransferSpec(phone.path, drive.path, move = true, freeUp = true))
                })
                Line(Words.of(R.string.tr_history), onClick = { page = Page.HISTORY }, mark = Glyphs.History)
            }
            if (to != null) Buttons {
                val ready = from != null
                OutlinedButton({ spec = TransferStore.last(context, from!!.path, to!!.path).copy(sync = true, files = emptySet()); page = Page.CHOOSE }, Modifier.weight(1f), enabled = ready) { Text(Words.of(R.string.tr_sync)) }
                Button({ spec = TransferStore.last(context, from!!.path, to!!.path); page = Page.CHOOSE }, Modifier.weight(1f), enabled = ready) { Text(Words.of(R.string.tr_choose)) }
            }
        } else if (page == Page.CHOOSE) {
            val tops = remember(spec.from) {
                File(spec.from).listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") && it.name != "Android" }?.map { it.name }?.sorted().orEmpty()
            }
            val totals by produceState(emptyMap<String, Pair<Int, Long>>(), spec.from) {
                value = withContext(Dispatchers.IO) {
                    val job = currentCoroutineContext()
                    Transfer.files(listOf(File(spec.from))) { !job.isActive }
                        .groupBy { FileKinds.of(it.name).name }
                        .mapValues { (_, found) -> found.size to found.sumOf { it.length() } }
                }
            }
            fun Set<String>.flip(value: String) = if (value in this) this - value else this + value
            Column(scroll) {
                if (spec.sync) Line(Words.of(R.string.tr_sync_note))
                Head(Words.of(R.string.tr_what))
                listOf(FileKind.AUDIO to R.string.tr_music, FileKind.VIDEO to R.string.tr_videos, FileKind.IMAGE to R.string.tr_photos, FileKind.DOCUMENT to R.string.tr_documents).forEach { (kind, name) ->
                    Line(mark = Glyphs.of(kind), pick = true, title = Words.of(name), detail = totals[kind.name]?.let { "${it.first} · ${size(it.second)}" }, ticked = kind.name in spec.kinds, onClick = { spec = spec.copy(kinds = spec.kinds.flip(kind.name)) })
                }
                if (!spec.sync) Line(Words.of(R.string.tr_files), spec.files.size.takeIf { it > 0 }?.toString(), onClick = { picking = true })
                if (!spec.sync) {
                    Head(Words.of(R.string.tr_options))
                    Line(Words.of(R.string.tr_move), Words.of(R.string.tr_move_sub), spec.move, { spec = spec.copy(move = !spec.move) }, pick = true)
                    Line(Words.of(R.string.tr_dates), ticked = spec.dates, onClick = { spec = spec.copy(dates = !spec.dates) }, pick = true)
                }
                Line(Words.of(R.string.tr_verify), Words.of(R.string.tr_verify_sub), spec.verify, { spec = spec.copy(verify = !spec.verify) }, pick = true)
                val folders = (spec.folders + tops).distinct()
                if (folders.isNotEmpty()) Head(Words.of(R.string.tr_folders))
                folders.forEach { Line(it, ticked = it in spec.folders, onClick = { spec = spec.copy(folders = spec.folders.flip(it)) }, mark = Glyphs.Folder, pick = true) }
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
                        val plan = leg.plan.without(excluded)
                        if (spec.sync) Head("→ " + (named(leg.destination.path) ?: leg.destination.name))
                        val usual = TransferStore.speed(context, title(spec))
                        if (usual > 0 && plan.bytes / usual > 0) Line(Words.of(R.string.tr_estimate, DateUtils.formatElapsedTime(plan.bytes / usual)))
                        if (plan.going.size > 1) Line(Words.of(R.string.tr_order))
                        Line(Words.of(R.string.tr_new, plan.count(TransferKind.NEW)))
                        Line(Words.of(R.string.tr_duplicates, plan.count(TransferKind.DUPLICATE)))
                        Line(Words.of(R.string.tr_clashes, plan.count(TransferKind.CLASH)))
                        listOf(TransferKind.TOO_BIG to R.string.tr_too_big, TransferKind.BAD_NAME to R.string.tr_bad_name).forEach { (kind, text) ->
                            val left = plan.items.filter { it.kind == kind }
                            if (left.isNotEmpty()) Line(Words.of(text, left.size), left.take(5).joinToString { it.source.name })
                        }
                        val free = leg.destination.usableSpace
                        Line(Words.of(R.string.tr_to_send, size(plan.bytes)), Words.of(R.string.tr_free, size(free)))
                        val room = (free - RESERVE).coerceAtLeast(0)
                        if (plan.bytes > room) {
                            fits = false
                            Line(Words.of(R.string.tr_no_space, size(plan.bytes - room)))
                            Line(Words.of(R.string.tr_fit), Words.of(R.string.tr_fit_sub), onClick = { excluded = excluded + plan.overflow(room) })
                        }
                    }
                    if (ready.all { it.plan.without(excluded).going.isEmpty() }) Line(Words.of(R.string.tr_nothing))
                    val listed = ready.flatMap { leg -> leg.plan.going.map { leg.destination to it } }
                    if (listed.isNotEmpty()) {
                        Line(Words.of(R.string.tr_review), Words.of(R.string.tr_review_sub), onClick = { review = !review })
                    }
                    if (review) listed.take(REVIEW).forEach { (destination, item) ->
                        val path = item.source.path
                        Line(
                            item.source.name, "→ " + (named(destination.path) ?: destination.name) + " · " + size(item.size),
                            ticked = path !in excluded, onClick = { excluded = if (path in excluded) excluded - path else excluded + path }, pick = true,
                        )
                    }
                    if (review && listed.size > REVIEW) Line("+" + (listed.size - REVIEW))
                }
                val battery = context.getSystemService(BatteryManager::class.java)
                if (!battery.isCharging && battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) in 1..19) Line(Words.of(R.string.tr_battery))
                val saved = spec in routines
                Line(Words.of(R.string.tr_save), ticked = saved, pick = true, onClick = {
                    routines = if (saved) routines - spec else routines + spec
                    TransferStore.saveRoutines(context, routines)
                })
            }
            Buttons {
                OutlinedButton(back, Modifier.weight(1f)) { Text(Words.of(R.string.tr_back)) }
                Button(::start, Modifier.weight(1f), enabled = fits && ready?.any { it.plan.without(excluded).going.isNotEmpty() } == true) { Text(Words.of(R.string.tr_start)) }
            }
        }
    }
    if (picking) FilePicker(Words.of(R.string.tr_files), true, { it.path.startsWith(spec.from + "/") }, { picking = false }, File(spec.from)) { chosen ->
        picking = false
        spec = spec.copy(files = chosen.map { it.path }.toSet())
    }
}
