package app.avefiles.ui.screens

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import app.avefiles.ui.rememberHaptics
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
    // The field outlives a recomposition, so it must call the newest callbacks.
    val changed by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val haptics = rememberHaptics()
    val tick by rememberUpdatedState({ haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) })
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
                    val dp = resources.displayMetrics.density
                    textCursorDrawable = GradientDrawable().apply {
                        setColor(ink)
                        cornerRadius = 2 * dp
                        setSize((2.5f * dp).toInt(), 0)
                    }
                    // Android pins each handle to the text at its own point across its width.
                    setTextSelectHandle(Ring(ink, dp, 0.5f))
                    setTextSelectHandleLeft(Ring(ink, dp, 0.75f))
                    setTextSelectHandleRight(Ring(ink, dp, 0.25f))
                }
                hint = description
                setHintTextColor((ink and 0x00FFFFFF) or 0x66000000)
                setText(initial)
                setSelection(0, selectTo.coerceIn(0, initial.length))
                doAfterTextChanged { changed.invoke(it.toString()) }
                setOnEditorActionListener { _, action, _ ->
                    if (action == EditorInfo.IME_ACTION_DONE) done.invoke()
                    action == EditorInfo.IME_ACTION_DONE
                }
                // A light tick for each letter the cursor passes; typing makes none.
                var length = initial.length
                setAccessibilityDelegate(object : View.AccessibilityDelegate() {
                    override fun sendAccessibilityEvent(host: View, eventType: Int) {
                        super.sendAccessibilityEvent(host, eventType)
                        if (eventType != AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) return
                        if (text.length == length && hasFocus()) tick.invoke()
                        length = text.length
                    }
                })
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
            // The old name was put back from outside the field.
            if (view.text.toString() != initial) {
                view.setText(initial)
                view.setSelection(initial.length)
            }
            view.highlightColor = (ink and 0x00FFFFFF) or 0x33000000
        },
    )
}

/** A thin stem ending in an open ring, drawn large enough around to be easy to catch. */
private class Ring(ink: Int, private val dp: Float, private val pin: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        style = Paint.Style.STROKE
        strokeWidth = 2 * dp
        strokeCap = Paint.Cap.ROUND
    }

    override fun draw(canvas: Canvas) {
        val x = bounds.left + bounds.width() * pin
        val top = bounds.top.toFloat()
        canvas.drawLine(x, top, x, top + 8 * dp, paint)
        canvas.drawCircle(x, top + 16 * dp, 7 * dp, paint)
    }

    override fun getIntrinsicWidth() = (40 * dp).toInt()
    override fun getIntrinsicHeight() = (40 * dp).toInt()
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
