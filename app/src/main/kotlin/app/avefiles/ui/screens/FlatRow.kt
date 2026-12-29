package app.avefiles.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The tool's black and white circle. */
@Composable
internal fun Mark(icon: ImageVector, on: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(44.dp).background(if (on) colors.onBackground else colors.surfaceVariant, CircleShape), Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (on) colors.background else colors.onSurfaceVariant)
    }
}

/** A flat row: the mark, a large name with its detail, and what can be done. No lines and no boxes. */
@Composable
internal fun FlatRow(
    mark: @Composable () -> Unit, name: String, detail: String?, modifier: Modifier = Modifier,
    below: @Composable ColumnScope.() -> Unit = {}, end: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        mark()
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            below()
        }
        end()
    }
}

/** The page's one large figure and what it counts. */
@Composable
internal fun Summary(big: String, line: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(big, style = MaterialTheme.typography.displayMedium)
        Text(line, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
