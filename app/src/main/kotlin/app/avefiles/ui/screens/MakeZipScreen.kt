package app.avefiles.ui.screens

import app.avefiles.ui.rememberHaptics
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.avefiles.ui.FlatField
import app.avefiles.ui.Pick
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.FileNames
import app.avefiles.core.FileOps
import app.avefiles.core.OpJournal
import app.avefiles.core.ZipMaker
import app.avefiles.data.shareFiles
import app.avefiles.ui.icons.Glyphs
import java.io.File
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun strength(p: String): Float {
    val kinds = listOf(p.any { it.isLowerCase() }, p.any { it.isUpperCase() }, p.any { it.isDigit() }, p.any { !it.isLetterOrDigit() }).count { it }
    return (p.length.coerceAtMost(16) / 16f * 0.6f + kinds * 0.1f).coerceAtMost(1f)
}

@Composable
fun MakeZipScreen(model: AveFilesViewModel, paths: List<String>, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf(paths.map(::File)) }
    val first = remember { File(paths.first()) }
    var name by remember {
        // Several files that share a start, such as Trip 01 and Trip 02, name the ZIP after it.
        val shared = paths.map { File(it).nameWithoutExtension }.reduce { a, b -> a.commonPrefixWith(b) }.trimEnd { !it.isLetter() }
        mutableStateOf(if (paths.size == 1) first.nameWithoutExtension else shared.takeIf { it.length >= 3 } ?: first.parentFile?.name ?: Words.of(R.string.zip_default))
    }
    val downloads = remember { File(Environment.getExternalStorageDirectory(), "Download") }
    var folder by remember { mutableStateOf(first.parentFile ?: downloads) }
    val prefs = remember { context.getSharedPreferences("avefiles_zip", Context.MODE_PRIVATE) }
    var level by remember { mutableIntStateOf(prefs.getInt("level", 6)) }
    var hidden by remember { mutableStateOf(prefs.getBoolean("hidden", false)) }
    var job by remember { mutableStateOf<Job?>(null) }
    val view = LocalView.current
    val haptics = rememberHaptics()
    DisposableEffect(job != null) {
        view.keepScreenOn = job != null
        onDispose { view.keepScreenOn = false }
    }
    var locked by remember { mutableStateOf(false) }
    var pass by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var current by remember { mutableStateOf("") }
    var made by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val entries by produceState<List<ZipMaker.Entry>?>(null, chosen, hidden) {
        value = null
        value = withContext(Dispatchers.IO) { ZipMaker.collect(chosen, hidden) }
    }
    val total = remember(entries) { entries.orEmpty().sumOf { if (it.file.isFile) it.file.length() else 0L } }
    val files = entries.orEmpty().count { it.file.isFile }
    fun size(bytes: Long) = Formatter.formatFileSize(context, bytes)
    val ready = job == null && !entries.isNullOrEmpty() && name.isNotBlank() && '/' !in name && (!locked || (pass.isNotEmpty() && pass == again))

    fun create() {
        val list = entries ?: return
        error = null
        progress = 0f
        prefs.edit().putInt("level", level).putBoolean("hidden", hidden).apply()
        if (level == 0 && total > folder.usableSpace) {
            error = Words.of(R.string.zip_space)
            return
        }
        // Cancel in the notification stops the same coroutine as Cancel on screen.
        var running: Job? = null
        val id = app.avefiles.Jobs.begin(context, R.string.zip_title) { running?.cancel() }
        running = scope.launch {
            var ok: Boolean? = null
            try {
                val result = withContext(Dispatchers.IO) {
                    // Journaled under the usual spare name, so a killed app cleans it up next time.
                    val journal = OpJournal(File(context.filesDir, "operations"))
                    journal.begin(folder.path)
                    val part = FileNames.free(folder, FileOps.PART, isFolder = false)
                    try {
                        val ok = ZipMaker.write(part, list, level, if (locked) pass.toCharArray() else null, { !isActive }) { done, file ->
                            val now = done.toFloat() / total.coerceAtLeast(1)
                            if (now - progress >= 0.01f) { progress = now; current = file; app.avefiles.Jobs.progress(id, now) }
                        }
                        val target = FileNames.free(folder, "${name.trim()}.zip", isFolder = false)
                        target.takeIf { ok && part.renameTo(it) } ?: error("zip")
                    } finally {
                        part.delete()
                        journal.end(folder.path)
                    }
                }
                made = result
                ok = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                MediaScannerConnection.scanFile(context, arrayOf(result.path), null, null)
                model.clearSelection()
                model.refresh()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: ZipMaker.TooBig) {
                error = Words.of(R.string.zip_big)
                ok = false
            } catch (e: Exception) {
                error = Words.of(R.string.zip_failed)
                ok = false
            } finally {
                app.avefiles.Jobs.end(id, ok)
                job = null
            }
        }
        job = running
        running?.invokeOnCompletion { app.avefiles.Jobs.end(id, null) }
    }

    app.avefiles.AskToNotify(job != null)

    Dialog({ if (job == null) close() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            BackHandler { if (job == null) close() else job?.cancel() }
            val result = made
            Page(Words.of(if (result == null) R.string.zip_title else R.string.zip_done), { job?.cancel(); close() },
                Words.of(R.string.zip_items).format(files, size(total)), below = 16, actions = {
                    when {
                        result != null -> {
                            Circle(Glyphs.Eye, Words.of(R.string.m_108_view_contents), on = false) { model.archive = result.path; close() }
                            Circle(Glyphs.Share, Words.of(R.string.w_share), on = false) { shareFiles(context, listOf(result.path)) }
                            Circle(Glyphs.Check, Words.of(R.string.fr_close)) { close() }
                        }
                        job != null -> Circle(Glyphs.Close, Words.of(R.string.zip_cancel)) { job?.cancel() }
                        else -> Circle(Glyphs.Archive, Words.of(R.string.zip_title), enabled = ready) { create() }
                    }
                }) {
                if (result != null) {
                    val saved = if (total > 0) ((total - result.length()) * 100 / total).toInt().coerceAtLeast(0) else 0
                    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        Icon(Glyphs.Archive, null, Modifier.size(72.dp))
                        Text(result.name, Modifier.padding(top = 20.dp), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                        Text(Words.of(R.string.zip_saved).format(size(result.length()), saved), textAlign = TextAlign.Center)
                        Text(result.parent.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                } else if (job != null) {
                    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        Box(Modifier.size(220.dp), Alignment.Center) {
                            CircularProgressIndicator(
                                { progress.coerceIn(0f, 1f) }, Modifier.fillMaxSize(), strokeWidth = 8.dp,
                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                            )
                            Text(Words.percent((progress * 100).toInt().coerceIn(0, 100)), style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"))
                        }
                        Text(current, Modifier.padding(top = 24.dp), maxLines = 1, overflow = TextOverflow.MiddleEllipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        val wanted = "${name.trim()}.zip"
                        val taken = name.isNotBlank() && '/' !in name && File(folder, wanted).exists()
                        FlatField(
                            name, { name = it }, Words.of(R.string.zip_name), Modifier.fillMaxWidth(), suffix = ".zip",
                            note = if (taken) Words.of(R.string.zip_exists).format(FileNames.free(folder, wanted, isFolder = false).name) else null,
                        )
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                    item { Label(Words.of(R.string.zip_where)) }
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                            listOfNotNull(first.parentFile, downloads).distinct().forEach { place ->
                                Pick(folder == place, place.name, Glyphs.Folder) { folder = place }
                            }
                        }
                    }
                    item {
                        Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                            listOf(0 to R.string.zip_store, 6 to R.string.zip_normal, 9 to R.string.zip_best).forEach { (value, label) ->
                                Pick(level == value, Words.of(label)) { level = value }
                            }
                        }
                    }
                    item { Toggle(Words.of(R.string.zip_hidden), null, hidden) { hidden = it } }
                    item { Toggle(Words.of(R.string.zip_protect), Words.of(R.string.zip_note), locked) { locked = it } }
                    if (locked) item {
                        val look = if (visible) VisualTransformation.None else PasswordVisualTransformation()
                        val keys = KeyboardOptions(keyboardType = KeyboardType.Password)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FlatField(
                                pass, { pass = it }, Words.of(R.string.zip_pass), Modifier.fillMaxWidth(), look = look, keys = keys,
                                trailing = { IconButton({ visible = !visible }) { Icon(if (visible) Glyphs.EyeOff else Glyphs.Eye, Words.of(R.string.zip_show)) } },
                            )
                            LinearProgressIndicator({ strength(pass) }, Modifier.fillMaxWidth(),
                                color = if (strength(pass) < 0.5f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            val differs = again.isNotEmpty() && again != pass
                            FlatField(
                                again, { again = it }, Words.of(R.string.zip_again), Modifier.fillMaxWidth(), look = look, keys = keys,
                                isError = differs, note = if (differs) Words.of(R.string.zip_mismatch) else null,
                            )
                            TextButton({
                                val letters = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789-_!@#"
                                val random = SecureRandom()
                                pass = String(CharArray(16) { letters[random.nextInt(letters.length)] })
                                again = pass
                                visible = true
                                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("ZIP", pass))
                            }) {
                                Icon(Glyphs.Copy, null, Modifier.padding(end = 8.dp).size(18.dp))
                                Text(Words.of(R.string.zip_suggest))
                            }
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                    items(chosen, key = { it.path }) { item ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (item.isDirectory) Glyphs.Folder else Glyphs.Document, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(item.name, Modifier.weight(1f).padding(horizontal = 16.dp), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                            if (chosen.size > 1) IconButton({ chosen = chosen - item }) { Icon(Glyphs.Close, Words.of(R.string.zip_remove)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) =
    Text(text, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Toggle(title: String, note: String?, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { change(!on) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, change)
    }
}
