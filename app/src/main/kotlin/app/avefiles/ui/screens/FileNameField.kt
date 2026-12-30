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
import java.lang.ref.WeakReference

/** The name fields made so far; the dead ones are swept as new ones arrive. */
private val fields = mutableListOf<WeakReference<EditText>>()

/**
 * Call before anything removes a name field. A field removed while it still has the focus
 * can close the app, and clearing the focus alone hands it straight back to the same field.
 */
internal fun releaseNameField() {
    fields.mapNotNull { it.get() }.filter { it.hasFocus() }.forEach { field ->
        field.context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
        field.isFocusable = false
        field.clearFocus()
    }
}

/**
 * A field for a file or folder name. It is Android's own field, for its cursor handles;
 * a long name wraps onto more lines.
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
                // A long name wraps instead of scrolling sideways, so every letter can be reached at once.
                setHorizontallyScrolling(false)
                maxLines = 8
                background = null
                val room = (10 * resources.displayMetrics.density).toInt()
                setPadding(0, room, 0, room)
                textSize = 16f
                // Set once: replacing a handle while it is being dragged makes it jump.
                if (Build.VERSION.SDK_INT >= 29) {
                    textCursorDrawable = textCursorDrawable?.mutate()?.apply { setTint(accent) }
                    textSelectHandle?.mutate()?.apply { setTint(accent) }?.let { setTextSelectHandle(it) }
                    textSelectHandleLeft?.mutate()?.apply { setTint(accent) }?.let { setTextSelectHandleLeft(it) }
                    textSelectHandleRight?.mutate()?.apply { setTint(accent) }?.let { setTextSelectHandleRight(it) }
                }
                setText(initial)
                setSelection(0, selectTo.coerceIn(0, initial.length))
                doAfterTextChanged { changed.invoke(it.toString()) }
                setOnEditorActionListener { _, action, _ ->
                    if (action == EditorInfo.IME_ACTION_DONE) done.invoke()
                    action == EditorInfo.IME_ACTION_DONE
                }
                fields.removeAll { it.get() == null }
                fields.add(WeakReference(this))
                requestFocus()
                // A sheet's window needs a moment before it will take the keyboard.
                postDelayed({
                    // Let go in the meantime: leave it that way.
                    if (!isFocusable) return@postDelayed
                    requestFocus()
                    context.getSystemService(InputMethodManager::class.java).showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                }, 200)
            }
        },
        update = { view ->
            view.contentDescription = description
            view.setTextColor(ink)
            view.highlightColor = (accent and 0x00FFFFFF) or 0x55000000
        },
    )
}
