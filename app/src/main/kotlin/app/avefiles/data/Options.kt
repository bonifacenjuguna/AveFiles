package app.avefiles.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import kotlin.reflect.KProperty

/** The choices added with the Settings page. Each is Compose state, so what reads it redraws at once. */
object Options {
    private var prefs: SharedPreferences? = null
    private val all = mutableListOf<Kept<*>>()

    class Kept<T : Any> internal constructor(private val key: String, private val default: T) {
        private val state = mutableStateOf(default)

        operator fun getValue(owner: Any?, property: KProperty<*>): T = state.value

        operator fun setValue(owner: Any?, property: KProperty<*>, value: T) {
            state.value = value
            prefs?.edit {
                when (val v: Any = value) {
                    is Boolean -> putBoolean(key, v)
                    is Int -> putInt(key, v)
                    is Float -> putFloat(key, v)
                    is String -> putString(key, v)
                }
            }
        }

        @Suppress("UNCHECKED_CAST")
        internal fun read(saved: Map<String, *>) {
            val value = saved[key]
            state.value = if (value != null && value::class == default::class) value as T else default
        }

        internal fun reset() {
            state.value = default
            prefs?.edit { remove(key) }
        }
    }

    private fun <T : Any> kept(key: String, default: T) = Kept(key, default).also { all += it }

    /** The name of the tab the app opens on. */
    var startTab by kept("start_tab", "HOME")
    var backTwice by kept("back_twice", false)
    var reopenFolder by kept("reopen_folder", false)
    var showEndings by kept("show_endings", true)
    var rowPreviews by kept("row_previews", true)
    var rowDates by kept("row_dates", true)
    var videoResume by kept("video_resume", true)
    var jumpSeconds by kept("jump_seconds", 10)
    var holdSpeed by kept("hold_speed", 2f)
    var videoSwipes by kept("video_swipes", true)
    var blockScreenshots by kept("block_screenshots", false)

    /** Where Browse was last. Not a choice, so a reset leaves it. */
    var lastFolder: String
        get() = prefs?.getString("last_folder", "").orEmpty()
        set(value) {
            prefs?.edit { putString("last_folder", value) }
        }

    /** Read once, when the app starts. */
    fun load(context: Context) {
        val saved = context.getSharedPreferences("options", Context.MODE_PRIVATE)
        prefs = saved
        val values = saved.all
        all.forEach { it.read(values) }
    }

    fun reset() = all.forEach { it.reset() }
}
