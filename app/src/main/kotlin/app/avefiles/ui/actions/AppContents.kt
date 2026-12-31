package app.avefiles.ui.actions

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.Apk
import app.avefiles.core.ApkNode
import app.avefiles.core.FileKind
import app.avefiles.core.FileKinds
import app.avefiles.core.Letters
import app.avefiles.data.AppDetails
import app.avefiles.data.AppExport
import app.avefiles.data.shareFiles
import app.avefiles.ui.Pick
import app.avefiles.ui.WordButton
import app.avefiles.ui.autoFocus
import app.avefiles.ui.fastScroll
import app.avefiles.ui.icons.Glyphs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The files inside an app's APKs, browsed like folders. Any one can be saved or shared. */
@Composable
internal fun AppContents(app: AppDetails, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var at by rememberSaveable { mutableIntStateOf(0) }
    var folder by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<ApkNode?>(null) }
    val part = at.coerceIn(0, app.apks.lastIndex)
    val entries = app.contents[part]
    val needle = query.orEmpty().trim()
    // Searching looks through every folder and shows each file with its place.
    val rows = remember(entries, folder, needle) {
        if (needle.isEmpty()) Apk.level(entries, folder)
        else entries.filter { Letters.contains(it.path, needle) }.map { ApkNode(it.path, it.path, false, it.size, 1) }
    }
    fun up() {
        when {
            query != null -> query = null
            folder.isNotEmpty() -> folder = folder.substringBeforeLast('/', "")
            else -> close()
        }
    }
    BackHandler { up() }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.heightIn(min = 56.dp).fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                WordButton({ up() }, Glyphs.Back, stringResource(R.string.back))
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.ap_contents), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    Text(
                        if (folder.isEmpty()) app.name else folder,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.StartEllipsis,
                    )
                }
                WordButton({ query = if (query == null) "" else null }, Glyphs.Search, stringResource(R.string.s_43_search))
            }
            query?.let { text ->
                OutlinedTextField(
                    text, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp).autoFocus(), singleLine = true,
                    shape = CircleShape, placeholder = { Text(stringResource(R.string.ap_search_inside)) },
                )
            }
            if (app.apks.size > 1) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    app.apks.forEachIndexed { i, apk ->
                        val label = if (i == 0) stringResource(R.string.ap_base)
                        else apk.name.removePrefix("split_").removePrefix("config.").removeSuffix(".apk")
                        Pick(part == i, label) { at = i; folder = "" }
                    }
                }
            }
            if (rows.isEmpty()) {
                Box(Modifier.fillMaxSize(), Alignment.Center) { Text(stringResource(R.string.s_79_no_matches)) }
                return@Column
            }
            // Each folder keeps its own place, so going back up returns where the person was.
            key(part, folder, needle) {
                val scroll = rememberLazyListState()
                LazyColumn(Modifier.fillMaxSize().fastScroll(scroll), state = scroll, contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(rows, key = { it.path + if (it.isFolder) "/" else "" }) { node ->
                        Row(
                            Modifier.fillMaxWidth().clickable { if (node.isFolder) folder = node.path else picked = node }
                                .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Glyphs.of(if (node.isFolder) FileKind.FOLDER else FileKinds.of(node.name)), null, Modifier.size(28.dp))
                            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                                Text(node.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(
                                        if (node.isFolder) Words.count(R.plurals.file_count, node.files) else null,
                                        Formatter.formatFileSize(context, node.size),
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    picked?.let { node ->
        val apk = app.apks[part]
        ActionCard(
            node.name.substringAfterLast('/'), Formatter.formatFileSize(context, node.size),
            { Icon(Glyphs.of(FileKinds.of(node.name)), null, Modifier.size(36.dp)) },
            listOf(
                Act(Words.of(R.string.ap_save_file), Glyphs.Save) {
                    scope.launch { saidSaved(context, withContext(Dispatchers.IO) { AppExport.saveEntry(context, apk, node.path) }) }
                },
                Act(Words.of(R.string.w_share), Glyphs.Share) {
                    scope.launch {
                        val copy = withContext(Dispatchers.IO) { AppExport.shareEntry(context, apk, node.path) }
                        if (copy == null || !shareFiles(context, listOf(copy.path))) say(context, Words.of(R.string.m_9_could_not_share))
                    }
                },
                Act(Words.of(R.string.copy_label), Glyphs.Clipboard) { copyText(context, node.path) },
            ),
        ) { picked = null }
    }
}
