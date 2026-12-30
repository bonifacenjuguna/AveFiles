package app.avefiles.ui.screens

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
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.platform.LocalFocusManager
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
    fun submit() {
        if (old.isNotEmpty() && typed.isNotEmpty() && !new.equals(old, ignoreCase = true)) asking = true else onDone(text)
    }
    // A focused field must let go before its row is removed.
    val view = LocalView.current
    val focus = LocalFocusManager.current
    fun cancel() {
        view.findFocus()?.clearFocus()
        focus.clearFocus(force = true)
        view.context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(view.windowToken, 0)
        view.post { onCancel() }
    }
    val colors = MaterialTheme.colorScheme
    val hint = stringResource(R.string.new_folder_hint)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceContainerHigh)
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Glyphs.of(kind), contentDescription = null, tint = kindTint(kind))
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
                modifier = Modifier.weight(1f),
            )
        }
        // Under the name, so the whole of it, ending included, has the full width.
        Row(Modifier.fillMaxWidth(), Arrangement.End, Alignment.CenterVertically) {
            WordButton(::cancel, Glyphs.Close, stringResource(R.string.action_cancel))
            WordButton(::submit, Glyphs.Check, stringResource(R.string.action_confirm), tint = colors.primary, words = false)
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
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = colors.primary,
                modifier = Modifier.padding(start = 66.dp, bottom = 4.dp),
            )
        }
    }
}
