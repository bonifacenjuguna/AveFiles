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

    class Kept<T : Any> internal constructor(
        internal val key: String, private val default: T, private val allowed: List<T>?,
    ) {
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

        internal val text: String get() = state.value.toString()

        /** Takes a saved word only if it is a choice the app offers. */
        @Suppress("UNCHECKED_CAST")
        internal fun restore(saved: String) {
            val value: Any? = when (default) {
                is Boolean -> saved.toBooleanStrictOrNull()
                is Int -> saved.toIntOrNull()
                is Float -> saved.toFloatOrNull()
                else -> saved
            }
            if (value == null) return
            val typed = value as T
            if (allowed == null || typed in allowed) setValue(null, ::text, typed)
        }

        internal fun reset() {
            state.value = default
            prefs?.edit { remove(key) }
        }
    }

    private fun <T : Any> kept(key: String, default: T, allowed: List<T>? = null) = Kept(key, default, allowed).also { all += it }

    /** The name of the tab the app opens on. */
    var startTab by kept("start_tab", "HOME", listOf("HOME", "BROWSE", "TOOLS"))
    var backTwice by kept("back_twice", false)
    var reopenFolder by kept("reopen_folder", false)
    var showEndings by kept("show_endings", true)
    var rowPreviews by kept("row_previews", true)
    var rowDates by kept("row_dates", true)
    var videoResume by kept("video_resume", true)
    var jumpSeconds by kept("jump_seconds", 10, listOf(5, 10, 15, 30))
    var holdSpeed by kept("hold_speed", 2f, listOf(1.5f, 2f, 3f))
    var lyricsShow by kept("lyrics_show", true)
    var lyricsSize by kept("lyrics_size", 27f)
    var lyricsDown by kept("lyrics_down", false)
    var videoSwipes by kept("video_swipes", true)
    var blockScreenshots by kept("block_screenshots", false)
    /** 0 small, 1 normal, 2 large. */
    var textSize by kept("text_size", 1, listOf(0, 1, 2))
    /** How many times longer than usual a message stays. */
    var messageTime by kept("message_time", 1, listOf(1, 2, 3))
    /** 0 compact, 1 normal, 2 large. */
    var rowSize by kept("row_size", 1, listOf(0, 1, 2))
    var gridColumns by kept("grid_columns", 3, listOf(2, 3, 4))
    var controlsMillis by kept("controls_millis", 3500, listOf(2000, 3500, 8000))
    var keepHistory by kept("keep_history", true)
    var holdMillis by kept("hold_millis", 900, listOf(600, 900, 1500))
    /** Megabytes of saved previews. */
    var previewLimit by kept("preview_limit", 200, listOf(100, 200, 500))

    /** A split app is saved and shared as one .apks holding every part. */
    var appBundle by kept("app_bundle", true)
    /** Where the app page saves things; empty means Download/AveFiles. */
    var appFolder by kept("app_folder", "")

    /** 0 off, 1 weekly, 2 monthly. */
    var backupEvery by kept("backup_every", 0, listOf(0, 1, 2, 3))
    /** Names of the parts left out of a backup and a restore. */
    var backupLeft by kept("backup_left", "")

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

    fun export(): Map<String, String> = all.associate { it.key to it.text }

    fun restore(saved: Map<String, String>) = all.forEach { option -> saved[option.key]?.let(option::restore) }
}
