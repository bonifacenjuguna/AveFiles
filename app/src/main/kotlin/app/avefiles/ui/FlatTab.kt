package app.avefiles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** One choice in a row: plain words, with a thin line under the chosen one. No box. */
@Composable
fun FlatTab(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.width(IntrinsicSize.Max).selectable(selected, onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(color = if (selected) colors.onSurface else colors.onSurfaceVariant)) { label() }
        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(2.dp).background(if (selected) colors.onSurface else Color.Transparent))
    }
}
