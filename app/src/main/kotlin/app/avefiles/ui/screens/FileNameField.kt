package app.avefiles.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.text.InputType
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged
import app.avefiles.core.FileNames
import kotlin.math.abs

/**
 * A field for a file or folder name. It is Android's own field, because that one scrolls to
 * both ends while the cursor handle is dragged. A dragged cursor stops before the extension;
 * only a tap goes inside it.
 */
@SuppressLint("AppCompatCustomView", "ViewConstructor", "ClickableViewAccessibility")
private class NameEdit(context: Context) : EditText(context) {
    var folder = false
    var changed: (String) -> Unit = {}
    var done: () -> Unit = {}

    // All false or empty while the parent class is still being built.
    private var ready = false
    private var tapping = false
    private var moved = false
    private var downX = 0f
    private var downY = 0f
    private var lastAt = 0
    private var lastText: String? = null

    fun start(name: String, selectTo: Int) {
        setText(name)
        val end = selectTo.coerceIn(0, name.length)
        setSelection(0, end)
        lastAt = end
        lastText = name
        ready = true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = event.x; downY = event.y; moved = false }
            MotionEvent.ACTION_MOVE -> if (abs(event.x - downX) > slop || abs(event.y - downY) > slop) moved = true
            MotionEvent.ACTION_UP -> tapping = !moved
        }
        val handled = super.onTouchEvent(event)
        tapping = false
        return handled
    }

    override fun onSelectionChanged(start: Int, end: Int) {
        super.onSelectionChanged(start, end)
        if (!ready) return
        val now = text.toString()
        if (start == end) {
            val stop = FileNames.stemLength(now, folder)
            // The cursor crossed into the extension without a tap or typing: hold it at the dot.
            if (!tapping && now == lastText && lastAt <= stop && start > stop) {
                setSelection(stop)
                return
            }
        }
        lastAt = end
        lastText = now
    }
}

@Composable
internal fun FileNameField(
    initial: String,
    selectTo: Int,
    isFolder: Boolean,
    description: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.onSurface.toArgb()
    val accent = colors.primary.toArgb()
    AndroidView(
        modifier = modifier,
        factory = { context ->
            NameEdit(context).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                setSingleLine()
                background = null
                val room = (10 * resources.displayMetrics.density).toInt()
                setPadding(0, room, 0, room)
                textSize = 16f
                folder = isFolder
                start(initial, selectTo)
                doAfterTextChanged { changed(it.toString()) }
                setOnEditorActionListener { _, action, _ ->
                    if (action == EditorInfo.IME_ACTION_DONE) done()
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
            view.folder = isFolder
            view.changed = onChange
            view.done = onDone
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
