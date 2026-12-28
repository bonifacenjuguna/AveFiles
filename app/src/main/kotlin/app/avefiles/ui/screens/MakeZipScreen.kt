package app.avefiles.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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
    val haptics = LocalHapticFeedback.current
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
                    val part = FileNames.free(folder, ".${name.trim()}.zip.part", isFolder = false)
                    try {
                        val ok = ZipMaker.write(part, list, level, if (locked) pass.toCharArray() else null, { !isActive }) { done, file ->
                            val now = done.toFloat() / total.coerceAtLeast(1)
                            if (now - progress >= 0.01f) { progress = now; current = file; app.avefiles.Jobs.progress(id, now) }
                        }
                        val target = FileNames.free(folder, "${name.trim()}.zip", isFolder = false)
                        target.takeIf { ok && part.renameTo(it) } ?: error("zip")
                    } finally {
                        part.delete()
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
                    ListItem({ Text(result.name) }, supportingContent = { Text(Words.of(R.string.zip_saved).format(size(result.length()), saved) + "\n" + result.parent) },
                        leadingContent = { Icon(Glyphs.Archive, null) })
                } else if (job != null) {
                    LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(16.dp))
                    ListItem({ Text(java.text.NumberFormat.getPercentInstance(Words.locale()).format(progress.toDouble().coerceAtMost(1.0))) }, supportingContent = { Text(current, maxLines = 1) })
                } else LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    item {
                        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(Words.of(R.string.zip_name)) }, suffix = { Text(".zip") }, singleLine = true)
                        val wanted = "${name.trim()}.zip"
                        if (name.isNotBlank() && '/' !in name && File(folder, wanted).exists())
                            Text(Words.of(R.string.zip_exists).format(FileNames.free(folder, wanted, isFolder = false).name), color = MaterialTheme.colorScheme.primary)
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                    item { Text(Words.of(R.string.zip_where), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                    items(listOfNotNull(first.parentFile, downloads).distinct()) { place ->
                        ListItem({ Text(place.name) }, Modifier.clickable { folder = place }, leadingContent = { RadioButton(folder == place, { folder = place }) })
                    }
                    item { HorizontalDivider() }
                    items(listOf(0 to R.string.zip_store, 6 to R.string.zip_normal, 9 to R.string.zip_best)) { (value, label) ->
                        ListItem({ Text(Words.of(label)) }, Modifier.clickable { level = value }, leadingContent = { RadioButton(level == value, { level = value }) })
                    }
                    item {
                        HorizontalDivider()
                        ListItem({ Text(Words.of(R.string.zip_hidden)) }, trailingContent = { Switch(hidden, { hidden = it }) })
                        ListItem({ Text(Words.of(R.string.zip_protect)) }, supportingContent = { Text(Words.of(R.string.zip_note)) },
                            trailingContent = { Switch(locked, { locked = it }) })
                        if (locked) {
                            val look = if (visible) VisualTransformation.None else PasswordVisualTransformation()
                            val keys = KeyboardOptions(keyboardType = KeyboardType.Password)
                            OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text(Words.of(R.string.zip_pass)) },
                                singleLine = true, visualTransformation = look, keyboardOptions = keys,
                                trailingIcon = { IconButton({ visible = !visible }) { Icon(if (visible) Glyphs.EyeOff else Glyphs.Eye, Words.of(R.string.zip_show)) } })
                            LinearProgressIndicator({ strength(pass) }, Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                color = if (strength(pass) < 0.5f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            OutlinedTextField(again, { again = it }, Modifier.fillMaxWidth(), label = { Text(Words.of(R.string.zip_again)) },
                                singleLine = true, visualTransformation = look, keyboardOptions = keys, isError = again.isNotEmpty() && again != pass,
                                supportingText = { if (again.isNotEmpty() && again != pass) Text(Words.of(R.string.zip_mismatch)) })
                            ListItem({ Text(Words.of(R.string.zip_suggest)) }, Modifier.clickable {
                                val letters = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789-_!@#"
                                val random = SecureRandom()
                                pass = String(CharArray(16) { letters[random.nextInt(letters.length)] })
                                again = pass
                                visible = true
                                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("ZIP", pass))
                            }, leadingContent = { Icon(Glyphs.Copy, null) })
                        }
                        HorizontalDivider()
                    }
                    items(chosen, key = { it.path }) { item ->
                        ListItem({ Text(item.name, maxLines = 1) },
                            leadingContent = { Icon(if (item.isDirectory) Glyphs.Folder else Glyphs.Document, null) },
                            trailingContent = { if (chosen.size > 1) IconButton({ chosen = chosen - item }) { Icon(Glyphs.Close, Words.of(R.string.zip_remove)) } })
                    }
                }
            }
        }
    }
}
