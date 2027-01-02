package app.avefiles.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.WordButton

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.avefiles.R
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.kindTint
import app.avefiles.core.FileKind
import app.avefiles.core.FileKinds
import app.avefiles.core.FileNames
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.TextButton

/** A name typed exactly where the file is, or where the new folder will appear. */
@Composable
fun NameRow(
    kind: FileKind,
    initial: String,
    selectTo: Int,
    error: String?,
    onChange: () -> Unit,
    onDone: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var text by rememberSaveable(initial) { mutableStateOf(initial) }
    // True while asking whether the new ending is really wanted.
    var asking by rememberSaveable(initial) { mutableStateOf(false) }
    val folder = kind == FileKind.FOLDER
    val old = initial.substring(FileNames.stemLength(initial, folder))
    val typed = text.trim()
    val new = typed.substring(FileNames.stemLength(typed, folder))
    // Only what can never work is refused while typing; the rest is still judged on saving.
    val slash = '/' in typed
    val bytes = typed.toByteArray().size
    val valid = typed.isNotEmpty() && typed != "." && typed != ".." && !slash && bytes <= 255
    val line = remember { Animatable(0f) }
    val reduced = LocalReducedMotion.current
    LaunchedEffect(Unit) { if (reduced) line.snapTo(1f) else line.animateTo(1f, tween(350, easing = FastOutSlowInEasing)) }
    // A focused field must let go before its row is removed.
    val view = LocalView.current
    fun cancel() {
        releaseNameField()
        view.post { onCancel() }
    }
    fun submit() {
        if (!valid) return
        // The same name is no change: close as Cancel does. A new item starts empty.
        if (initial.isNotEmpty() && typed == initial) return cancel()
        if (old.isNotEmpty() && typed.isNotEmpty() && !new.equals(old, ignoreCase = true)) asking = true else onDone(text)
    }
    val colors = MaterialTheme.colorScheme
    val hint = stringResource(R.string.new_folder_hint)

    // No holder at all: the name is written in place, on a line that draws itself under it.
    val wrong = error != null || slash || bytes > 255
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The icon follows the ending as it is typed.
            val shown = if (folder) kind else FileKinds.of(typed)
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                Icon(Glyphs.of(shown), contentDescription = null, tint = kindTint(shown))
            }
            Spacer(Modifier.width(14.dp))
            FileNameField(
                initial = text,
                selectTo = selectTo,
                description = hint,
                onChange = {
                    if (it != text) {
                        text = it
                        asking = false
                        onChange()
                    }
                },
                onDone = ::submit,
                modifier = Modifier.weight(1f).drawBehind {
                    val end = size.width * line.value
                    drawLine(if (wrong) colors.error else colors.onSurface, Offset(0f, size.height), Offset(end, size.height), (if (wrong) 2.dp else 1.dp).toPx(), StrokeCap.Round)
                },
            )
        }
        val note = when {
            error != null -> error
            slash -> stringResource(R.string.name_slash)
            typed.startsWith(".") -> stringResource(R.string.name_hidden)
            else -> null
        }
        Row(Modifier.fillMaxWidth().padding(start = 66.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(top = 6.dp)) {
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = if (wrong) colors.error else colors.onSurfaceVariant)
                // The count shows only when the limit is near.
                if (bytes > 200) Text("$bytes / 255", style = MaterialTheme.typography.labelSmall, color = if (bytes > 255) colors.error else colors.onSurfaceVariant)
            }
            if (initial.isNotEmpty() && text != initial) TextButton({ text = initial; asking = false; onChange() }) {
                androidx.compose.material3.Icon(Glyphs.Undo, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.name_restore))
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.End, Alignment.CenterVertically) {
            WordButton(::cancel, Glyphs.Close, stringResource(R.string.action_cancel))
            WordButton(::submit, Glyphs.Check, stringResource(R.string.action_confirm), enabled = valid, tint = colors.primary, words = false)
        }
        if (asking) {
            Column(Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(R.string.ext_change_title), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (new.isEmpty()) stringResource(R.string.ext_remove_body, old) else stringResource(R.string.ext_change_body, old, new),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), Arrangement.End) {
                    TextButton({
                        // A known file type replaces the old one; anything else was part of the name.
                        val base = if (FileKinds.of(typed) == FileKind.OTHER) typed.trimEnd('.') else typed.substring(0, typed.length - new.length)
                        asking = false
                        onDone(base + old)
                    }) { Text(stringResource(R.string.ext_keep, old)) }
                    TextButton({ asking = false; onDone(text) }) {
                        Text(if (new.isEmpty()) stringResource(R.string.ext_remove) else stringResource(R.string.ext_use, new))
                    }
                }
            }
        }
    }
}
