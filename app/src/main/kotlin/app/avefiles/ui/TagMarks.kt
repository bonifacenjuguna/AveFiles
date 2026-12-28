package app.avefiles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.avefiles.R
import app.avefiles.data.TagStore
import app.avefiles.ui.icons.Glyphs

/** Flat colours that read on light, dark and black. The order matches [TagColourNames]. */
val TagColours = listOf(
    Color(0xFF3B82F6), Color(0xFF14B8A6), Color(0xFF22A35A), Color(0xFFD9A406),
    Color(0xFFEA7317), Color(0xFFE5484D), Color(0xFFE255A1), Color(0xFF8B5CF6),
)

val TagColourNames = listOf(
    R.string.tg_c0, R.string.tg_c1, R.string.tg_c2, R.string.tg_c3,
    R.string.tg_c4, R.string.tg_c5, R.string.tg_c6, R.string.tg_c7,
)

fun tagColour(index: Int) = TagColours[index.coerceIn(0, TagColours.lastIndex)]

@Composable
fun TagDot(colour: Int, size: Dp = 10.dp, modifier: Modifier = Modifier) {
    Icon(Glyphs.TagFilled, null, modifier.size(size), tint = tagColour(colour))
}

/** Under a file's name in a list: a dot and a name for each of its tags. */
@Composable
fun TagLine(path: String) {
    val tags = TagStore.book.of(path)
    if (tags.isEmpty()) return
    Row(Modifier.padding(horizontal = 2.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        // Three names fit a narrow phone; the rest are counted.
        tags.take(3).forEach { tag ->
            Row(Modifier.weight(1f, fill = false), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                TagDot(tag.colour, 12.dp)
                Text(tag.name, color = tagColour(tag.colour), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (tags.size > 3) Text("+${tags.size - 3}", style = MaterialTheme.typography.labelSmall)
    }
}

/** On a tile, where there is no room for names. Screen readers still hear them. */
@Composable
fun TagDots(path: String, modifier: Modifier = Modifier) {
    val tags = TagStore.book.of(path)
    if (tags.isEmpty()) return
    val names = tags.joinToString { it.name }
    // One dark pill keeps every colour readable on any picture.
    Row(
        modifier.semantics { contentDescription = names }.padding(6.dp)
            .background(Color.Black.copy(alpha = 0.55f), CircleShape).padding(horizontal = 5.dp, vertical = 3.dp),
        Arrangement.spacedBy(3.dp),
    ) {
        tags.take(4).forEach { TagDot(it.colour, 12.dp) }
    }
}
