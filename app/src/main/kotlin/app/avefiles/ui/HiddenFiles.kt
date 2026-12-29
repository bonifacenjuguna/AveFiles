package app.avefiles.ui

import app.avefiles.ui.actions.dockRoom
import app.avefiles.Words
import app.avefiles.ui.WordButton
import androidx.compose.ui.res.stringResource
import app.avefiles.R

import app.avefiles.ui.fastScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.FileKind
import app.avefiles.core.FileKinds
import app.avefiles.core.Hidden
import app.avefiles.core.Trashed
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Secret(val entry: Trashed, val folder: Boolean, val bytes: Long)

/** A full page of hidden items: tick what should come back. */
@Composable
fun HiddenFiles(model: AveFilesViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var round by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    val list by produceState<List<Secret>?>(null, round) {
        value = withContext(Dispatchers.IO) {
            model.volumes.flatMap { Hidden.list(File(it.path)) }.sortedByDescending { it.at }.map { entry ->
                Secret(entry, entry.item.isDirectory, entry.item.walkTopDown().filter { it.isFile }.sumOf { it.length() })
            }
        }
    }
    BackHandler(onBack = close)
    val items = list.orEmpty()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        app.avefiles.ui.screens.ScreenHeader(stringResource(R.string.ui_hidden_files), close, back = true)
        if (items.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            app.avefiles.ui.screens.Summary(
                Formatter.formatFileSize(context, items.sumOf { it.bytes }),
                Words.count(R.plurals.item_count, items.size), Modifier.weight(1f),
            )
            val all = picked.size == items.size
            WordButton({ picked = if (all) emptySet() else items.map { it.entry.box.path }.toSet() }, if (all) Glyphs.Close else Glyphs.SelectAll, if (all) stringResource(R.string.s_18_clear) else stringResource(R.string.s_19_select_all), words = false)
        }
        when {
            list == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            items.isEmpty() -> Column(
                Modifier.fillMaxSize().padding(horizontal = 40.dp),
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(96.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
                    Icon(Glyphs.EyeOff, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Text(stringResource(R.string.ui_nothing_hidden), Modifier.padding(top = 20.dp, bottom = 6.dp), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.ui_choose_hide_on_a_file_or_folder_and_it_w), color = muted, textAlign = TextAlign.Center)
            }
            else -> {
                val scroll = rememberLazyListState()
                LazyColumn(Modifier.weight(1f).fastScroll(scroll), state = scroll) {
                    items(items, key = { it.entry.box.path }) { secret ->
                        val key = secret.entry.box.path
                        val on = key in picked
                        val from = secret.entry.from
                        app.avefiles.ui.screens.FlatRow(
                            { app.avefiles.ui.screens.Mark(Glyphs.of(if (secret.folder) FileKind.FOLDER else FileKinds.of(from.name)), on = secret.folder) },
                            from.name,
                            Words.of(R.string.m_95_from, from.parentFile?.name.orEmpty()) + "\n" +
                                Words.of(R.string.z_hidden, Formatter.formatFileSize(context, secret.bytes), app.avefiles.Words.ago(secret.entry.at)),
                            Modifier.background(if (on) SelectionWash else Color.Transparent)
                                .toggleable(on) { picked = if (it) picked + key else picked - key },
                        ) { SelectMark(on) }
                    }
                }
                // Room below only while the music card is there.
                Button(
                    {
                        val chosen = items.filter { it.entry.box.path in picked }
                        picked = emptySet()
                        chosen.forEach { model.unhide(it.entry) { round++ } }
                    },
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = dockRoom(96, 12).dp, top = 8.dp).heightIn(min = 56.dp),
                    enabled = picked.isNotEmpty(),
                ) {
                    Icon(Glyphs.Eye, null, Modifier.size(20.dp))
                    Text(if (picked.isEmpty()) stringResource(R.string.s_20_select_items_to_unhide) else Words.of(R.string.m_96_unhide, picked.size), Modifier.padding(start = 10.dp))
                }
            }
        }
    }
}
