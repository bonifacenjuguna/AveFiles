package app.avefiles.ui.actions

import androidx.compose.ui.text.style.TextAlign
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.R
import app.avefiles.ui.icons.Glyphs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private class Facts(val bytes: Long, val files: Int, val recent: Int, val folders: Boolean)

/** The body of every "are you sure": what goes, how big it is, and what happens to it. */
@Composable
fun DeleteSummary(title: String, paths: List<String>, note: String, warning: Boolean) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    // Folders are measured off the main thread.
    // One walk gives the size and what is worth knowing before saying yes.
    val facts by produceState<Facts?>(null, paths) {
        value = withContext(Dispatchers.IO) {
            var bytes = 0L
            var files = 0
            var recent = 0
            val since = System.currentTimeMillis() - 86_400_000L
            paths.forEach { path ->
                File(path).walkTopDown().onEach { ensureActive() }.filter { it.isFile }.forEach {
                    bytes += it.length()
                    files++
                    if (it.lastModified() > since) recent++
                }
            }
            Facts(bytes, files, recent, paths.any { File(it).isDirectory })
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(44.dp).background(colors.onSurface.copy(alpha = 0.08f), CircleShape), Alignment.Center) {
            Icon(Glyphs.Trash, null, Modifier.size(22.dp), tint = colors.onSurface)
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        // One line says what goes; the size sits with it.
        val first = File(paths.firstOrNull().orEmpty()).name
        val rest = if (paths.size > 1) " " + stringResource(R.string.and_more, paths.size - 1) else ""
        Row(
            Modifier.background(colors.onSurface.copy(alpha = 0.07f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(first, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.MiddleEllipsis, style = MaterialTheme.typography.labelMedium)
            Text(
                rest + "  " + (facts?.let { Formatter.formatFileSize(context, it.bytes) } ?: "…"),
                maxLines = 1, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
            )
        }
        facts?.let {
            if (it.folders) Text(
                if (it.files == 0) stringResource(R.string.sm_empty) else stringResource(R.string.sm_inside, it.files),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurface,
            )
            if (it.recent > 0) Text(stringResource(R.string.sm_recent, it.recent), style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
        }
        Text(note, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = if (warning) colors.onSurface else colors.onSurfaceVariant)
    }
}
