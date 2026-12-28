package app.avefiles.ui.screens

import app.avefiles.Words

import androidx.compose.ui.res.stringResource
import app.avefiles.R
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.avefiles.AveFilesViewModel
import app.avefiles.data.StorageVolumes
import app.avefiles.data.Volume
import app.avefiles.ui.icons.Glyphs
import kotlinx.coroutines.delay

private var notice by mutableStateOf<String?>(null)
private fun title(volume: Volume) = if (volume.usb) Words.of(R.string.otg_drive) else Words.of(R.string.m_65_memory_card)
private fun icon(volume: Volume) = if (volume.usb) Glyphs.Usb else Glyphs.SdCard

/** Reads storage again when a drive or card comes or goes. */
@Composable
fun WatchStorage(model: AveFilesViewModel) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) = model.refresh()
        }
        val filter = IntentFilter().apply {
            listOf(Intent.ACTION_MEDIA_MOUNTED, Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_REMOVED, Intent.ACTION_MEDIA_BAD_REMOVAL, Intent.ACTION_MEDIA_EJECT).forEach(::addAction)
            addDataScheme("file")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    var before by remember { mutableStateOf(emptyList<Volume>()) }
    val now = model.volumes.filter { it.removable }
    LaunchedEffect(now.map { it.path }) {
        val added = now.filter { n -> before.none { it.path == n.path } }
        val gone = before.filter { b -> now.none { it.path == b.path } }
        before = now
        notice = gone.firstOrNull()?.let { Words.of(R.string.z_disc, title(it)) } ?: added.firstOrNull()?.let { Words.of(R.string.m_17_connected_to, title(it)) }
    }
    LaunchedEffect(notice) { if (notice != null) { delay(6000); notice = null } }
}

/** Drives and cards on Home, two to a row under the category tiles. A tap opens one. */
@Composable
internal fun DeviceCards(model: AveFilesViewModel) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val devices = model.volumes.filter { it.removable }
    devices.chunked(2).forEach { pair ->
        // Both tiles take the height of the taller one, so wrapped text never unbalances the row.
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
            pair.forEach { volume ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainerLow)
                        .clickable { model.browse(volume.path) }.padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon(volume), null, tint = colors.primary)
                        Column(Modifier.padding(start = 18.dp)) {
                            Text(title(volume), style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text(
                                Formatter.formatFileSize(context, volume.free), style = MaterialTheme.typography.bodySmall,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = colors.onSurfaceVariant,
                            )
                        }
                    }
                    LinearProgressIndicator({ volume.usedFraction }, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp).height(3.dp))
                    // Uses the whole tile width, so the total is never cut short.
                    Text(Words.of(R.string.free_of, Formatter.formatFileSize(context, volume.total)), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    // Connection messages are sentences, so they get the full width instead of a tile.
    notice?.let { Text(it, color = colors.primary, style = MaterialTheme.typography.labelMedium) }
}

/** Marks a file in a list that lives on a drive or card. */
@Composable
internal fun DeviceTag(path: String) {
    val volume = StorageVolumes.known.firstOrNull { it.removable && path.startsWith(it.path + "/") } ?: return
    Row(Modifier.padding(horizontal = 2.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Icon(icon(volume), title(volume), Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
        Text(if (volume.usb) "OTG" else stringResource(R.string.s_111_card), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}
