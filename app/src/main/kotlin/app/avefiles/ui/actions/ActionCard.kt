@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.avefiles.ui.actions

import app.avefiles.Words
import app.avefiles.ui.WordButton

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.res.stringResource
import app.avefiles.R
import app.avefiles.core.ZipItem
import app.avefiles.core.Zips
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.text.format.Formatter
import app.avefiles.AveFilesViewModel
import app.avefiles.Tab
import app.avefiles.data.openWithAnotherApp
import app.avefiles.data.shareFiles
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.FileKind
import app.avefiles.core.FileKinds
import java.io.File

/** One line of an action sheet. */
class Act(val label: String, val icon: ImageVector, val run: () -> Unit = {})

/** A compact list docked to the bottom: what the thing is, then what can be done with it. */
@Composable
fun ActionCard(title: String, subtitle: String, lead: @Composable () -> Unit, actions: List<Act>, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                lead()
                Column(Modifier.padding(start = 14.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            actions.forEach { act ->
                Row(
                    Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp))
                        .clickable { onDismiss(); act.run() }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(act.icon, null, Modifier.size(20.dp))
                    Text(act.label, Modifier.padding(start = 18.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                }
            }
        }
    }
}

/** The sheet for archives and APK files, wherever they are tapped. */
@Composable
fun FileCard(model: AveFilesViewModel) {
    model.archive?.let { ArchivePage(model, it) }
    model.extractChoosing?.let { zip ->
        app.avefiles.ui.screens.FilePicker(
            stringResource(R.string.extract_to), false, { false }, { model.extractChoosing = null },
            open = File(zip).parentFile, places = model.volumes.map { File(it.path) to it.removable }, here = stringResource(R.string.extract_into),
        ) { model.extractChoosing = null; model.extract(zip, into = it.first()) }
    }
    model.unlocking?.let { app.avefiles.ui.screens.UnlockZip(model, it) }
    model.zipping?.let { app.avefiles.ui.screens.MakeZipScreen(model, it) { model.zipping = null } }
    model.apkPage?.let { apk ->
        Dialog({ model.apkPage = null }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            AppPage(model, apk, 0, { model.apkPage = null }) {}
        }
    }
    val path = model.quick ?: return
    val context = LocalContext.current
    val file = File(path)
    val apk = FileKinds.of(file.name) == FileKind.APP
    val zip = FileKinds.extensionOf(file.name) in listOf("zip", "rar")
    val close = { model.quick = null }
    fun open() {
        if (!openWithAnotherApp(context, model.entry(file))) model.show(R.string.no_app_for_file)
    }
    val first = if (apk) listOfNotNull(
        Act(Words.of(R.string.w_install), Glyphs.Download) { app.avefiles.data.AppInstall.install(context, file) },
        if (FileKinds.extensionOf(file.name) == "apk") Act(Words.of(R.string.tool_app_details), Glyphs.Info) { model.apkPage = path } else null,
    )
    else listOf(
        Act(Words.of(R.string.m_108_view_contents), Glyphs.Eye) { if (zip) model.archive = path else model.show(R.string.zip_only) },
        Act(Words.of(if (model.besideBrowse(path)) R.string.m_109_extract_here else R.string.ui_extract_here), Glyphs.Extract) { if (zip) model.extract(path) else model.show(R.string.zip_only) },
        Act(Words.of(R.string.extract_to), Glyphs.Folder) { if (zip) { close(); model.extractChoosing = path } else model.show(R.string.zip_only) },
        Act(Words.of(R.string.m_97_open_with), Glyphs.OpenOut) { open() },
    )
    val rest = listOf(
        Act(Words.of(R.string.zip_title), Glyphs.Archive) { close(); model.zipping = listOf(path) },
        Act(Words.of(R.string.action_rename), Glyphs.Rename) { close(); model.startNaming(path) },
        Act(Words.of(R.string.w_info), Glyphs.Info) { model.details = path },
        Act(Words.of(R.string.tg_tags), Glyphs.Tag) { model.tagging = listOf(path) },
        Act(Words.of(R.string.w_share), Glyphs.Share) { shareFiles(context, listOf(path)) },
        Act(Words.of(R.string.m_110_show_in_folder), Glyphs.Browse) {
            val root = model.volumes.firstOrNull { path.startsWith(it.path) }
            if (root != null) {
                model.collection = null
                model.select(Tab.BROWSE)
                model.browse(root.path, file.parent ?: root.path)
            }
        },
        Act(stringResource(R.string.move_to_vault), Glyphs.Lock) { model.moveToVault(listOf(path)) },
        Act(stringResource(R.string.hide), Glyphs.EyeOff) { close(); model.hideFiles(listOf(path)) },
        Act(Words.of(R.string.w_delete), Glyphs.Trash) { model.askDelete(setOf(path)) },
    )
    val size = Formatter.formatFileSize(context, file.length())
    if (apk) {
        ActionCard(file.name, size, { Icon(Glyphs.of(FileKinds.of(file.name)), null, Modifier.size(36.dp)) }, first + rest, close)
    } else {
        ArchiveActions(file.name, size, first + rest, close)
    }
}

/** An archive's own page: what it is, then what can be done with it, flat. */
@Composable
private fun ArchiveActions(title: String, size: String, actions: List<Act>, close: () -> Unit) {
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.padding(horizontal = 4.dp)) { WordButton(close, Glyphs.Back, stringResource(R.string.back)) }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Glyphs.Archive, null, Modifier.size(72.dp))
                        Text(title, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        Text(size, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    actions.forEach { act ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { close(); act.run() }.padding(horizontal = 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(act.icon, null, Modifier.size(22.dp))
                            Text(act.label, Modifier.padding(start = 20.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

/** What is inside a ZIP, without unpacking it. */
@Composable
private fun ArchivePage(model: AveFilesViewModel, path: String) {
    val context = LocalContext.current
    val read by produceState<Result<List<ZipItem>>?>(null, path) {
        value = withContext(Dispatchers.IO) { runCatching { if (app.avefiles.data.Rar.handles(path)) app.avefiles.data.Rar.list(File(path)) else Zips.list(File(path)) } }
    }
    Dialog({ model.archive = null }, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    WordButton({ model.archive = null }, Glyphs.Back, stringResource(R.string.back))
                    Text(File(path).name, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val list = read?.getOrNull()
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        read == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        list == null -> Text(stringResource(R.string.extract_failed), Modifier.padding(16.dp))
                        else -> LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                            items(list) { item ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Glyphs.of(if (item.isFolder) FileKind.FOLDER else FileKinds.of(item.name)), null, Modifier.size(24.dp))
                                    Column(Modifier.padding(start = 14.dp)) {
                                        Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        if (!item.isFolder) Text(Formatter.formatFileSize(context, item.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                Button(
                    { model.archive = null; model.extract(path) },
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).height(52.dp), enabled = list != null,
                ) { Text(stringResource(if (model.besideBrowse(path)) R.string.m_109_extract_here else R.string.ui_extract_here)) }
                TextButton(
                    { model.archive = null; model.extractChoosing = path },
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), enabled = list != null,
                ) { Text(stringResource(R.string.extract_to)) }
            }
        }
    }
}
