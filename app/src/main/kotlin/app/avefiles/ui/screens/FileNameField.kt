package app.avefiles.ui.screens

import android.os.Build
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged

/**
 * A field for a file or folder name. It is Android's own field, because that one scrolls to
 * both ends while the cursor handle is dragged.
 */
@Composable
internal fun FileNameField(
    initial: String,
    selectTo: Int,
    description: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.onSurface.toArgb()
    val accent = colors.primary.toArgb()
    // The field outlives a recomposition, so it must call the newest callbacks.
    val changed by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            EditText(context).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                setSingleLine()
                background = null
                val room = (10 * resources.displayMetrics.density).toInt()
                setPadding(0, room, 0, room)
                textSize = 16f
                setText(initial)
                setSelection(0, selectTo.coerceIn(0, initial.length))
                doAfterTextChanged { changed.invoke(it.toString()) }
                setOnEditorActionListener { _, action, _ ->
                    if (action == EditorInfo.IME_ACTION_DONE) done.invoke()
                    action == EditorInfo.IME_ACTION_DONE
                }
                requestFocus()
                // A sheet's window needs a moment before it will take the keyboard.
                postDelayed({
                    requestFocus()
                    context.getSystemService(InputMethodManager::class.java).showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                }, 200)
            }
        },
        update = { view ->
            view.contentDescription = description
            view.setTextColor(ink)
            view.highlightColor = (accent and 0x00FFFFFF) or 0x55000000
            if (Build.VERSION.SDK_INT >= 29) {
                view.textCursorDrawable = view.textCursorDrawable?.mutate()?.apply { setTint(accent) }
                view.textSelectHandle?.mutate()?.apply { setTint(accent) }?.let { view.setTextSelectHandle(it) }
                view.textSelectHandleLeft?.mutate()?.apply { setTint(accent) }?.let { view.setTextSelectHandleLeft(it) }
                view.textSelectHandleRight?.mutate()?.apply { setTint(accent) }?.let { view.setTextSelectHandleRight(it) }
            }
        },
    )
}
