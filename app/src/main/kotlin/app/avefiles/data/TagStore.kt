package app.avefiles.data

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.avefiles.core.TagBook
import java.io.File
import java.util.concurrent.Executors

/**
 * The one copy of tags and saved searches, shared by every window of the app.
 * Screens read [book] and redraw when it changes. Writes are safe from any thread.
 */
object TagStore {
    var book by mutableStateOf(TagBook())
        private set
    private var file: AtomicFile? = null
    private val writer = Executors.newSingleThreadExecutor()
    private var lastId = 0L

    @Synchronized
    fun load(context: Context) {
        if (file != null) return
        val store = AtomicFile(File(context.applicationContext.filesDir, "tags.txt"))
        file = store
        book = runCatching { TagBook.decode(store.readFully().decodeToString()) }.getOrDefault(TagBook())
    }

    @Synchronized
    fun change(edit: (TagBook) -> TagBook) {
        val next = edit(book)
        if (next == book) return
        book = next
        val store = file ?: return
        writer.execute {
            // Replaced in one step, so a crash leaves either the old list or the new one.
            var out: java.io.FileOutputStream? = null
            runCatching {
                out = store.startWrite()
                out!!.write(next.encode().encodeToByteArray())
                store.finishWrite(out)
            }.onFailure { out?.let(store::failWrite) }
        }
    }

    @Synchronized
    fun newId(): Long = maxOf(System.currentTimeMillis(), lastId + 1).also { lastId = it }

    fun moved(moves: List<Pair<String, String>>) = change { it.moved(moves) }

    fun forget(gone: Collection<String>) = change { it.forget(gone) }

    /** Trash and Hidden disguise names, so tags wait under the box instead of the file. */
    fun stashed(box: File): String = "${box.path}/kept"
}
