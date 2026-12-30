package app.avefiles

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Where each video was left, what was watched, and the viewing choices that should stick. */
class VideoStore private constructor(context: Context) {
    val prefs = context.getSharedPreferences("video", Context.MODE_PRIVATE)

    /** Changes when progress changes, so thumbnails redraw their bars. */
    var version by mutableIntStateOf(0)
        private set
    var history by mutableStateOf(prefs.getString("history", "").orEmpty().split('\n').filter { it.isNotEmpty() })
        private set

    fun position(path: String) = prefs.getInt("at:$path", 0)
    fun fraction(path: String) = prefs.getFloat("done:$path", 0f)

    fun save(path: String, at: Int, length: Int) {
        if (length <= 0) return
        val done = at.toFloat() / length
        prefs.edit {
            // The first seconds and the credits are not worth resuming.
            if (at < 5_000 || done > 0.95f) remove("at:$path") else putInt("at:$path", at)
            if (at < 5_000) remove("done:$path") else putFloat("done:$path", done.coerceAtMost(1f))
        }
        version++
    }

    /** Resume points and history follow a renamed video. */
    fun moved(now: (String) -> String) {
        val all = prefs.all
        val moving = all.mapNotNull { (key, value) ->
            val mark = if (key.startsWith("at:")) "at:" else if (key.startsWith("done:")) "done:" else return@mapNotNull null
            val path = key.removePrefix(mark)
            val next = now(path)
            if (next == path) null else Triple(key, mark + next, value)
        }
        prefs.edit {
            // All old keys go first: in a swap or a renumbering, one new key is another's old one.
            moving.forEach { (old, _, _) -> remove(old) }
            moving.forEach { (_, key, value) ->
                if (value is Int) putInt(key, value) else if (value is Float) putFloat(key, value)
            }
        }
        val past = history.map(now)
        if (past != history) keep(past)
        version++
    }

    fun watched(path: String) {
        if (app.avefiles.data.Options.keepHistory) keep((listOf(path) + (history - path)).take(100))
    }
    fun clearHistory() = keep(emptyList())

    private fun keep(list: List<String>) {
        history = list
        prefs.edit { putString("history", list.joinToString("\n")) }
    }

    companion object {
        private var instance: VideoStore? = null
        fun get(context: Context) = instance ?: VideoStore(context.applicationContext).also { instance = it }
    }
}
