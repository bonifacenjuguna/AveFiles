package app.avefiles.ui.screens

import androidx.compose.foundation.selection.toggleable
import app.avefiles.ui.actions.dockRoom
import app.avefiles.Words
import app.avefiles.coreWords
import androidx.compose.ui.res.stringResource
import app.avefiles.R

import android.content.Context
import android.os.Environment
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.ui.IconAct
import app.avefiles.ui.Pick
import app.avefiles.ui.SelectMark
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.*
import java.io.File
import kotlinx.coroutines.*

@Composable
private fun bytes(value: Long) = Formatter.formatFileSize(LocalContext.current, value)

@Composable
fun FolderSizesPage(model: AveFilesViewModel) {
    var volume by remember { mutableStateOf(model.volumes.firstOrNull()?.path) }
    val root = volume ?: return
    var again by remember { mutableIntStateOf(0) }
    var seen by remember { mutableIntStateOf(0) }
    var trail by remember(root) { mutableStateOf(listOf<String>()) }
    // Rescans after anything is deleted or moved; leaving the page stops it.
    val tree by produceState<SizeNode?>(null, root, again, model.revision) {
        value = null
        value = withContext(Dispatchers.IO) {
            val job = this
            FolderSizes.scan(File(root), { !job.isActive }) { seen = it }
        }
    }
    val colors = MaterialTheme.colorScheme
    androidx.activity.compose.BackHandler(enabled = trail.isNotEmpty()) { trail = trail.dropLast(1) }
    var node = tree
    for (path in trail) node = node?.children?.firstOrNull { it.file.path == path } ?: node
    Column(Modifier.fillMaxSize()) {
        if (model.volumes.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            model.volumes.forEach { Pick(root == it.path, if (it.removable) stringResource(R.string.s_91_external) else stringResource(R.string.s_92_internal)) { volume = it.path } }
        }
        val shown = node
        if (shown == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
            Text(Words.of(R.string.m_176_measuring_u2026_files, seen), Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Summary(
                bytes(shown.size),
                "${if (trail.isEmpty()) Words.of(R.string.m_177_all_files) else shown.file.name} · ${Words.count(R.plurals.file_count, shown.files)}",
                Modifier.weight(1f),
            )
            if (trail.isNotEmpty()) IconAct({ trail = trail.dropLast(1) }, label = stringResource(R.string.s_143_up))
            IconAct({ again++ }, label = stringResource(R.string.s_48_refresh))
            IconAct({ model.showInFolder(File(shown.file, ".")) }, label = stringResource(R.string.s_144_open_folder))
        }
        key(shown.file.path) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = dockRoom().dp)) {
                items(shown.children, key = { it.file.path }) { child ->
                    val folder = child.file.isDirectory
                    val share = if (shown.size > 0) child.size.toFloat() / shown.size else 0f
                    FlatRow(
                        { Mark(Glyphs.of(if (folder) FileKind.FOLDER else FileKinds.of(child.file.name)), on = folder) },
                        child.file.name,
                        "${bytes(child.size)} · ${app.avefiles.Words.percent((share * 100).toInt())}" + if (folder) " · " + Words.count(R.plurals.file_count, child.files) else "",
                        Modifier.clickable { if (folder) trail = trail + child.file.path else model.details = child.file.path },
                        below = {
                            Box(Modifier.padding(top = 6.dp).fillMaxWidth(share.coerceIn(0.01f, 1f)).height(4.dp).clip(CircleShape).background(colors.primary))
                        },
                    ) { IconAct({ model.askDelete(setOf(child.file.path)) }, label = stringResource(R.string.s_11_delete)) }
                }
            }
        }
    }
}

private fun lastMoves(context: Context): List<Pair<File, File>> =
    context.getSharedPreferences("organise", 0).getString("moves", "").orEmpty().split('\n')
        .mapNotNull { line -> line.split('\t').takeIf { it.size == 2 }?.let { File(it[0]) to File(it[1]) } }

private fun saveMoves(context: Context, moves: List<Pair<File, File>>) = context.getSharedPreferences("organise", 0).edit()
    .putString("moves", moves.joinToString("\n") { "${it.first.path}\t${it.second.path}" }).apply()

@Composable
fun OrganisePage(model: AveFilesViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val downloads = remember { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }
    var last by remember { mutableStateOf(lastMoves(context)) }
    var skipped by remember { mutableStateOf(setOf("Other")) }
    var open by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    val plan by produceState<Map<String, List<File>>?>(null, model.revision, busy) {
        value = withContext(Dispatchers.IO) { Organise.plan(downloads) }
    }
    val colors = MaterialTheme.colorScheme
    val chosen = plan.orEmpty().filterKeys { it !in skipped }
    val count = chosen.values.sumOf { it.size }
    // Finishes even if the page is left, so the undo record always matches what moved.
    fun run(work: () -> String) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO + NonCancellable) { said = work() }
            busy = false
            model.filesMade(last.flatMap { listOf(it.first.path, it.second.path) })
        }
    }
    Column(Modifier.fillMaxSize()) {
        Summary(bytes(chosen.values.sumOf { files -> files.sumOf { it.length() } }), Words.count(R.plurals.file_count, count))
        val pad = Modifier.padding(horizontal = 20.dp)
        Text(stringResource(R.string.ui_sorts_loose_files_in_downloads_into_fold), pad, color = colors.onSurfaceVariant)
        said?.let { Text(it, pad.padding(top = 8.dp), color = colors.primary) }
        if (plan == null || busy) LinearProgressIndicator(pad.fillMaxWidth().padding(top = 8.dp))
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            plan?.forEach { (name, files) ->
                item(key = name) {
                    val on = name !in skipped
                    FlatRow(
                        { Mark(Glyphs.of(FileKinds.of(files.firstOrNull()?.name.orEmpty())), on) },
                        coreWords(name),
                        Words.count(R.plurals.file_count, files.size) + " · " + bytes(files.sumOf { it.length() }),
                        Modifier.clickable { open = if (open == name) null else name },
                    ) {
                        Box(Modifier.clip(CircleShape).toggleable(on, enabled = !busy) { skipped = if (it) skipped - name else skipped + name }.padding(12.dp)) {
                            SelectMark(on)
                        }
                    }
                }
                if (open == name) items(files, key = { it.path }) {
                    Text(it.name, Modifier.fillMaxWidth().padding(start = 80.dp, end = 20.dp, top = 6.dp, bottom = 6.dp), maxLines = 1, overflow = TextOverflow.MiddleEllipsis, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (plan?.isEmpty() == true) item { Text(stringResource(R.string.ui_nothing_loose_to_sort), Modifier.padding(20.dp)) }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = dockRoom().dp), Arrangement.spacedBy(12.dp)) {
            if (last.isNotEmpty()) androidx.compose.material3.FilledTonalButton({
                run {
                    val returned = mutableListOf<Pair<String, String>>()
                    val back = Organise.undo(last) { from, to -> returned += from.path to to.path }
                    model.follow(returned)
                    val text = Words.of(R.string.m_179_put_back_of, back, last.size)
                    saveMoves(context, emptyList())
                    last = emptyList()
                    text
                }
            }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = !busy) { Text(stringResource(R.string.s_24_undo)) }
            Button({
                run {
                    val moved = Organise.move(downloads, chosen)
                    model.follow(moved.map { it.first.path to it.second.path })
                    if (moved.isNotEmpty()) { saveMoves(context, moved); last = moved }
                    Words.of(R.string.m_180_moved, moved.size) + if (moved.size < count) Words.of(R.string.z_failed, count - moved.size) else ""
                }
            }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = count > 0 && !busy) { Text(Words.count(R.plurals.move_files, count)) }
        }
    }
}
