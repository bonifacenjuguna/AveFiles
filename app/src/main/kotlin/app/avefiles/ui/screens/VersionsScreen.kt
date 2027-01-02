package app.avefiles.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
    var skip by remember { mutableStateOf(emptySet<String>()) }
    var open by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf<(() -> Unit)?>(null) }
    val families by produceState(emptyList<app.avefiles.core.Versions.Family>(), tick) {
        value = withContext(Dispatchers.IO) { VersionWatch.scan(context) }
    }
    fun work(block: () -> Unit) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO + NonCancellable) { block() }
            busy = false; tick++; model.refresh()
        }
    }
    Page(Words.of(R.string.fr_title), close, Words.of(if (undo != null) R.string.vf_done else R.string.vf_sub), actions = {
        undo?.let { back -> Circle(Glyphs.Undo, Words.of(R.string.fr_undo), on = false, enabled = !busy) { undo = null; work(back) } }
        Circle(Glyphs.Play, Words.of(R.string.fr_run), enabled = families.isNotEmpty() && !busy) {
            work { undo = VersionWatch.tidy(families, skip) }
        }
    }) {
        tabs()
        LazyColumn {
            items(families, key = { it.key }) { family ->
                Column(Modifier.animateItem()) {
                    val going = family.older.count { it.path !in skip }
                    FlatRow({ Mark(Glyphs.Archive) }, family.name,
                        Words.of(R.string.vf_line).format(family.latest[0].name, going.toString()),
                        Modifier.clickable { open = if (open == family.key) null else family.key })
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
                                        Text(Words.of(what), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
}
