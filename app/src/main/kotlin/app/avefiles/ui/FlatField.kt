package app.avefiles.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.VisualTransformation

/** A text field that is only words over a line: no box and no fill. */
@Composable
fun FlatField(
    value: String, change: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    isError: Boolean = false, note: String? = null, suffix: String? = null,
    look: VisualTransformation = VisualTransformation.None,
    keys: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable () -> Unit)? = null,
) {
    TextField(
        value, change, modifier, singleLine = true, label = { Text(label) }, isError = isError,
        suffix = suffix?.let { { Text(it) } }, supportingText = note?.let { { Text(it) } },
        visualTransformation = look, keyboardOptions = keys, keyboardActions = actions, trailingIcon = trailing,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent,
        ),
    )
}
