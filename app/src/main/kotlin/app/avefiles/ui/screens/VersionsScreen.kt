package app.avefiles.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.data.VersionWatch
import app.avefiles.ui.FlatField
import app.avefiles.ui.FlatTab
import app.avefiles.ui.icons.Glyphs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun VersionsScreen(model: AveFilesViewModel, close: () -> Unit, tabs: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var at by remember { mutableStateOf<String?>("") }
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf<String?>(null) }
    var largest by remember { mutableStateOf(true) }
    var asking by remember { mutableStateOf(false) }
    var skip by remember { mutableStateOf(emptySet<String>()) }
    var open by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf<(() -> Unit)?>(null) }
    val families by produceState(emptyList<app.avefiles.core.Versions.Family>(), tick) {
        at = ""
        value = withContext(Dispatchers.IO) { VersionWatch.scan(context) { name, n -> at = "$name · $n" } }
        at = null
    }
    fun work(block: () -> Unit) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO + NonCancellable) { block() }
            busy = false; tick++; model.refresh()
        }
    }
    fun going(f: app.avefiles.core.Versions.Family) = f.older.filter { it.path !in skip }
    fun size(bytes: Long) = android.text.format.Formatter.formatShortFileSize(context, bytes)
    val shown = families.filter { (type == null || it.key.endsWith(".$type")) && it.name.contains(query.trim(), ignoreCase = true) }
        .let { list -> if (largest) list.sortedByDescending { f -> going(f).sumOf { it.length() } } else list.sortedBy { it.name.lowercase() } }
    // Only what is on screen is acted on.
    val files = shown.sumOf { going(it).size }
    val bytes = shown.sumOf { f -> going(f).sumOf { it.length() } }
    Page(Words.of(R.string.vf_title), close, Words.of(if (undo != null) R.string.vf_done else R.string.vf_sub), actions = {
        undo?.let { back -> Circle(Glyphs.Undo, Words.of(R.string.fr_undo), on = false, enabled = !busy) { undo = null; work(back) } }
        Circle(Glyphs.Play, Words.of(R.string.fr_run), enabled = shown.isNotEmpty() && at == null && !busy) { asking = true }
    }) {
        tabs()
        if (at != null || busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            at?.let { Text(Words.of(R.string.vx_scanning).format(it), Modifier.padding(20.dp, 8.dp), maxLines = 1, style = MaterialTheme.typography.bodySmall) }
        }
        LazyColumn {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text(size(bytes), style = MaterialTheme.typography.displayMedium)
                    Text(Words.of(R.string.vx_space).format(files.toString(), shown.size.toString()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlatField(query, { query = it }, Words.of(R.string.vx_find), Modifier.fillMaxWidth().padding(top = 12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        FlatTab(type == null, { type = null }) { Text(Words.of(R.string.all)) }
                        families.map { it.key.substringAfterLast('.') }.distinct().sorted().forEach { t ->
                            FlatTab(type == t, { type = t }) { Text(t.uppercase()) }
                        }
                    }
                    Row {
                        FlatTab(largest, { largest = true }) { Text(Words.of(R.string.vx_largest)) }
                        FlatTab(!largest, { largest = false }) { Text(Words.of(R.string.vx_name)) }
                    }
                }
                HorizontalDivider()
            }
            items(shown, key = { it.key }) { family ->
                Column(Modifier.animateItem()) {
                    val old = going(family).sumOf { it.length() }
                    FlatRow({ Mark(Glyphs.Archive) }, family.name,
                        family.latest[0].name + "\n" + size(old) + " · " + family.latest[0].parentFile?.path?.removePrefix("/storage/emulated/0/").orEmpty(),
                        Modifier.clickable { open = if (open == family.key) null else family.key })
                    // This family's share of everything that can be freed.
                    LinearProgressIndicator({ if (bytes > 0) old.toFloat() / bytes else 0f }, Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(2.dp))
                    AnimatedVisibility(open == family.key) {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Text(Words.of(R.string.vf_count), style = MaterialTheme.typography.labelLarge)
                            Row {
                                listOf(1, 2, 3, 5, 10).forEach { n ->
                                    FlatTab(VersionWatch.keep(context, family.key) == n, { VersionWatch.setKeep(context, family.key, n); tick++ }) { Text("$n") }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                var auto by remember { mutableStateOf(VersionWatch.auto(context, family.key)) }
                                Text(Words.of(R.string.vf_auto), Modifier.weight(1f))
                                Switch(auto, { auto = it; VersionWatch.setAuto(context, family.key, it) })
                            }
                            (family.latest + family.older + family.differing).forEach { file ->
                                val what = when (file) {
                                    in family.older -> R.string.vf_trash
                                    in family.latest -> R.string.vf_keep
                                    else -> R.string.vf_differs
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(file.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(Words.of(what) + " · " + size(file.length()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (file !in family.differing) Checkbox(file.path !in skip, { on -> skip = if (on) skip - file.path else skip + file.path })
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        text = { Text(Words.of(R.string.vx_confirm).format(files.toString(), size(bytes))) },
        confirmButton = { TextButton({ asking = false; val list = shown; work { undo = VersionWatch.tidy(context, list, skip) } }) { Text(Words.of(R.string.fr_run)) } },
        dismissButton = { TextButton({ asking = false }) { Text(Words.of(R.string.action_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 0.dp,
    )
}
