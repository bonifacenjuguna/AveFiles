package app.avefiles.ui.screens

import app.avefiles.R
import app.avefiles.Words

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.avefiles.ui.icons.Glyphs

/** Solid white on the editors' dark pages; grey when there is nothing to export. */
@Composable
internal fun ExportButton(enabled: Boolean, label: String = Words.of(R.string.w_export), tap: () -> Unit) {
    val fill = if (enabled) Color.White else Color(0xFF2A2A32)
    val ink = if (enabled) Color.Black else Color(0xFF8A8A92)
    Row(
        Modifier.padding(end = 8.dp).clip(CircleShape).background(fill)
            .clickable(enabled = enabled, onClick = tap)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Icon(Glyphs.Save, null, Modifier.size(18.dp), tint = ink)
        Text(label, maxLines = 1, softWrap = false, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
