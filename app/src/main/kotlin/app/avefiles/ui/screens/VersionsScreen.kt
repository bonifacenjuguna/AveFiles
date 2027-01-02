package app.avefiles.ui.screens

import android.os.Environment
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Switch
import androidx.compose.runtime.*
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.Trash
import app.avefiles.core.Versions
import app.avefiles.ui.icons.Glyphs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Downloads by family: the latest three are filed together, older ones go to Trash. */
@Composable
internal fun VersionsScreen(model: AveFilesViewModel, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val root = remember { Environment.getExternalStorageDirectory() }
    var tick by remember { mutableIntStateOf(0) }
    var skipped by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf<(() -> Unit)?>(null) }
    val families by produceState(emptyList<Versions.Family>(), tick) {
        value = withContext(Dispatchers.IO) {
            val downloads = File(root, Environment.DIRECTORY_DOWNLOADS)
            // Loose files, and those already filed one folder down.
            val files = downloads.listFiles().orEmpty().flatMap { if (it.isDirectory) it.listFiles().orEmpty().toList() else listOf(it) }
            // A file in a subfolder counts only in its own family folder, so projects are left alone.
            Versions.families(files.filter { file ->
                file.isFile && (file.parentFile == downloads || Versions.read(file.name)?.family.equals(file.parentFile?.name, ignoreCase = true))
            })
        }
    }
    val chosen = families.filter { it.name + it.latest[0].extension !in skipped }
    Page(Words.of(R.string.vf_title), close, Words.of(if (undo != null) R.string.vf_done else R.string.vf_sub), actions = {
        undo?.let { back -> Circle(Glyphs.Undo, Words.of(R.string.fr_undo), on = false) { back() } }
        Circle(Glyphs.Play, Words.of(R.string.fr_run), enabled = chosen.isNotEmpty() && !busy) {
            busy = true
            scope.launch {
                withContext(Dispatchers.IO + NonCancellable) {
                    val moved = mutableListOf<Pair<File, File>>()
                    val trashed = chosen.flatMap { family ->
                        val home = File(File(root, Environment.DIRECTORY_DOWNLOADS), family.name)
                        val gone = family.older.mapNotNull { Trash.put(it, root) }
                        home.mkdirs()
                        family.latest.forEach { file ->
                            val to = File(home, file.name)
                            if (!to.exists() && file.renameTo(to)) moved += file to to
                        }
                        gone
                    }
                    withContext(Dispatchers.Main) {
                        undo = {
                            moved.forEach { (from, to) -> if (!from.exists()) to.renameTo(from) }
                            trashed.forEach { Trash.restore(it) }
                            undo = null; tick++; model.refresh()
                        }
                        busy = false; tick++; model.refresh()
                    }
                }
            }
        }
    }) {
        LazyColumn {
            items(families, key = { it.name + it.latest[0].extension }) { family ->
                val key = family.name + family.latest[0].extension
                var line = Words.of(R.string.vf_line).format(family.latest[0].name, family.older.size.toString())
                if (family.differing.isNotEmpty()) line += " · " + Words.of(R.string.vf_differ).format(family.differing.size.toString())
                FlatRow({ Mark(Glyphs.Archive) }, family.name, line) {
                    Switch(key !in skipped, { on -> skipped = if (on) skipped - key else skipped + key })
                }
            }
        }
    }
}
