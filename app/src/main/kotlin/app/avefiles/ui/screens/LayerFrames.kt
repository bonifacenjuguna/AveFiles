package app.avefiles.ui.screens

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf

/** Pictures from a video layer. The preview never waits for one; an export always does. */
internal object LayerFrames {
    private val readers = HashMap<String, MediaMetadataRetriever>()
    private val last = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Bitmap>>()
    private val failed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    /** Layers with a picture on its way; one each, so that a second layer is never starved. */
    private val waiting = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    /** Read by the preview while drawing, so that it redraws when a new picture lands. */
    private val version = mutableIntStateOf(0)

    @Synchronized
    fun read(path: String, at: Long): Bitmap? = runCatching {
        val reader = readers.getOrPut(path) { MediaMetadataRetriever().apply { setDataSource(path) } }
        reader.getFrameAtTime(at * 1000, MediaMetadataRetriever.OPTION_CLOSEST)?.let { full ->
            val scale = minOf(1f, 720f / maxOf(full.width, full.height))
            Bitmap.createScaledBitmap(full, (full.width * scale).toInt(), (full.height * scale).toInt(), true)
        }
    }.getOrNull()

    fun get(path: String, at: Long, layer: Long): Bitmap? {
        val slot = "$layer:$path" // two layers of one file keep their own pictures
        val preview = Looper.myLooper() == Looper.getMainLooper()
        val moment = if (preview) at / 100 * 100 else at
        val held = last[slot]
        if (held?.first == moment) return held.second
        if (!preview) return read(path, moment)?.also { last[slot] = moment to it }
        version.intValue
        val wanted = "$slot@$moment"
        if (wanted !in failed && waiting.add(slot)) {
            worker.execute {
                val picture = read(path, moment)
                if (picture != null) last[slot] = moment to picture else failed.add(wanted)
                // Redrawn only for a new picture: redrawing after a failure would ask again for ever.
                android.os.Handler(Looper.getMainLooper()).post { waiting.remove(slot); if (picture != null) version.intValue++ }
            }
        }
        return held?.second
    }

    /** Lets go of the files when the editor closes. */
    fun clear() {
        worker.execute {
            synchronized(this) {
                readers.values.forEach { runCatching { it.release() } }
                readers.clear()
            }
            last.clear()
            failed.clear()
        }
    }
}

private val audible = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

private fun metadata(path: String, key: Int): String? = runCatching {
    val reader = MediaMetadataRetriever()
    try { reader.setDataSource(path); reader.extractMetadata(key) } finally { reader.release() }
}.getOrNull()

internal fun hasSound(path: String) = audible.getOrPut(path) { metadata(path, MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != null }

private val lengths = java.util.concurrent.ConcurrentHashMap<String, Long>()

/** The latest moment a video layer can stay on screen, where its own video runs out. */
internal fun Title.lastMoment(): Long {
    val file = image
    if (from < 0 || file == null) return Long.MAX_VALUE
    val length = lengths.getOrPut(file) { metadata(file, MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L }
    return if (length > 0) start + (length - from).coerceAtLeast(300) else Long.MAX_VALUE
}

/** The project with each layer's own sound added as a track, so preview and export both hear it. */
internal fun Project.withLayerSound() = copy(tracks = tracks + titles.filter {
    it.from >= 0 && it.volume > 0f && it.image != null && hasSound(it.image)
}.map {
    val to = it.from + (it.end - it.start)
    Track(it.id, it.image!!, to, start = it.start, from = it.from, to = to, volume = it.volume, fadeOut = 0, loop = false)
})

/** A layer dropped back on the main strip, after every clip whose middle is before [time]. */
internal fun Project.landed(layer: Title, id: Long, time: Long): Project {
    val path = layer.image ?: return this
    val length = metadata(path, MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return this
    // A clip always keeps some of its file, even from a layer stretched past the end.
    val from = layer.from.coerceIn(0, (length - 200).coerceAtLeast(0))
    val to = (from + (layer.end - layer.start)).coerceIn(minOf(from + 200, length), length)
    val at = clips.indices.count { startOf(it) + clips[it].duration / 2 < time }
    val clip = Clip(id, path, length, from = from, to = to, volume = layer.volume)
    return copy(clips = clips.toMutableList().apply { add(at, clip) }, titles = titles.filter { it.id != layer.id })
}
