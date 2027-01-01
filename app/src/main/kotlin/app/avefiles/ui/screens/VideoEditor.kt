@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.avefiles.ui.screens

import app.avefiles.ui.FlatTab
import app.avefiles.Words
import app.avefiles.ui.IconAct
import app.avefiles.ui.WordButton
import androidx.compose.ui.res.stringResource
import app.avefiles.R

import android.graphics.Bitmap
import kotlinx.coroutines.isActive
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CoroutineScope
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import app.avefiles.AveFilesViewModel
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.OpJournal
import app.avefiles.core.SafeSave
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Accent = VideoBlue
private val Ink = Color(0xFF0B0B10)
private val Panel = Color(0xFF15151D)
private val Grey = Color(0xFF8A8A92)

private fun stamp(ms: Long) = "%d:%02d.%d".format(app.avefiles.Words.locale(), ms / 60_000, ms / 1000 % 60, ms / 100 % 10)

@Composable
fun VideoEditorWindow(model: AveFilesViewModel, path: String, close: () -> Unit) {
    var saving by remember { mutableStateOf<Job?>(null) }
    var stopping by remember { mutableStateOf(false) }
    val leave = { if (saving?.isActive == true) stopping = true else close() }
    // Everything being edited lives outside the window, so the app lock can hide it without losing it.
    VideoEditor(model, path, leave, { saving = it }) {
        if (stopping && saving?.isActive == true) AlertDialog(
            onDismissRequest = { stopping = false },
            title = { Text(stringResource(R.string.ui_stop_working)) },
            text = { Text(stringResource(R.string.ui_the_unfinished_file_will_be_removed)) },
            confirmButton = { IconAct({ saving?.cancel(); stopping = false }, label = stringResource(R.string.ed_stop)) },
            dismissButton = { IconAct({ stopping = false }, label = stringResource(R.string.ed_keep_going)) },
        )
    }
}

@Composable
private fun VideoEditor(
    model: AveFilesViewModel, path: String, close: () -> Unit, saving: (Job) -> Unit, over: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val editor = remember { VideoEditorState() }
    var ready by remember { mutableStateOf(false) }
    var broken by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<Project?>(null) }
    var shape by remember { mutableFloatStateOf(16f / 9) } // of the first clip's file
    var sheet by remember { mutableStateOf(Sheet.EDIT) }
    var adding by remember { mutableStateOf("") } // "video" or "music" while choosing a file
    var typing by remember { mutableStateOf<Long?>(null) } // 0 is a new text
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var coverAt by remember { mutableStateOf<Long?>(null) } // a moment of the finished video
    var coverImage by remember { mutableStateOf<ByteArray?>(null) } // or an imported picture
    var pickingCover by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val frames = remember { mutableStateMapOf<String, List<Pair<Long, Bitmap>>>() }
    val player = remember { ExoPlayer.Builder(context).build() }
    var busy by remember { mutableStateOf("") }
    var big by remember { mutableStateOf(false) }
    val old = remember { mutableStateMapOf<Long, Bitmap>() }
    val images = remember { mutableStateMapOf<String, Bitmap>() }
    val project = editor.project
    val journal = remember { OpJournal(File(context.filesDir, "operations")) }

    var exported by remember { mutableStateOf<Project?>(null) } // saved as a video, so no draft is owed
    fun keep() {
        val now = editor.project
        if (ready && draft == null && now != exported && (editor.past.isNotEmpty() || editor.future.isNotEmpty())) VideoDrafts.save(context, path, now)
    }
    DisposableEffect(Unit) {
        model.player.pause()
        onDispose {
            // A change made just before closing is not lost.
            keep()
            player.release()
            LayerFrames.clear()
        }
    }
    LifecycleStartEffect(Unit) { onStopOrDispose { editor.playing = false } }
    LaunchedEffect(path) {
        val info = withContext(Dispatchers.IO) { probe(path) }
        if (info == null) broken = true else {
            shape = info.width.toFloat() / info.height
            editor.project = Project(listOf(Clip(1, path, info.length)))
            draft = withContext(Dispatchers.IO) { VideoDrafts.load(context, path) }
            ready = true
            addRecent(context, "video", path)
            withContext(Dispatchers.IO) { VideoDrafts.sweep(context) }
        }
    }
    // Kept a moment after each change, until the video is saved.
    LaunchedEffect(project) {
        delay(600)
        keep()
    }
    // Small pictures for the timeline, about forty from each file.
    val files = project.clips.map { it.path }.distinct()
    val read = remember { java.util.concurrent.ConcurrentHashMap.newKeySet<String>() }
    LaunchedEffect(files) {
        for (file in files) if (file !in read) withContext(Dispatchers.IO) {
            val reader = MediaMetadataRetriever()
            runCatching {
                reader.setDataSource(file)
                val length = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                val step = maxOf(1000L, length / 40)
                var list = emptyList<Pair<Long, Bitmap>>()
                var at = 0L
                while (at < length) {
                    ensureActive()
                    reader.getFrameAtTime(at * 1000)?.let {
                        val s = 160f / maxOf(it.width, it.height)
                        list = list + (at to Bitmap.createScaledBitmap(it, (it.width * s).toInt().coerceAtLeast(1), (it.height * s).toInt().coerceAtLeast(1), true))
                        frames[file] = list
                    }
                    at += step
                }
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) { reader.release(); throw it } }
            read.add(file)
            reader.release()
        }
    }

    // Each moving transition carries away the last picture of the clip before it.
    val first = project.clips.firstOrNull()
    var measured by remember { mutableStateOf<Pair<String, Float>?>(null) }
    LaunchedEffect(first?.path) {
        val file = first?.path ?: return@LaunchedEffect
        withContext(Dispatchers.IO) { probe(file) }?.let { measured = file to it.width.toFloat() / it.height }
    }
    val upright = measured?.takeIf { it.first == first?.path }?.second ?: shape
    // A first clip turned on its side turns an "Original" canvas with it.
    val original = if ((first?.turns ?: 0) % 2 == 1) 1f / upright else upright
    val canvasShape = if (project.ratio > 0) project.ratio else original
    val leaving = project.clips.indices.drop(1)
        .filter { project.clips[it].cross.let { c -> c != Cross.NONE && c != Cross.BLACK && c != Cross.WHITE } }
        .map { project.clips[it].id to project.clips[it - 1].copy(id = 0, cross = Cross.NONE) }
    // Only the latest few are kept: every trim of the clip before makes a new one.
    val made = remember {
        object : LinkedHashMap<Any, Bitmap>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, Bitmap>) = size > 16
        }
    }
    LaunchedEffect(leaving, canvasShape, project.fill) {
        delay(250)
        val (w, h) = frameSize(canvasShape, 480)
        for ((id, before) in leaving) {
            val key = listOf(before, w, h, project.fill)
            val picture = made[key] ?: withContext(Dispatchers.IO) { lastPicture(before, w, h, project.fill) } ?: continue
            made[key] = picture
            old[id] = picture
        }
    }
    val pictures = project.titles.mapNotNull { it.image }.distinct()
    LaunchedEffect(pictures) {
        for (file in pictures) if (file !in images) withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file) ?: LayerFrames.read(file, 0) }?.let { images[file] = it }
    }

    // The preview plays the same cuts that will be saved.
    val cuts = project.clips.map { Triple(it.path, it.from, it.to) }
    var picture by remember { mutableStateOf(VideoSize.UNKNOWN) }
    var loaded by remember { mutableStateOf(emptyList<Triple<String, Long, Long>>()) }
    fun tune() {
        val c = editor.project.clips.getOrNull(player.currentMediaItemIndex) ?: return
        player.setPlaybackSpeed(c.speed)
        player.volume = c.volume.coerceAtMost(1f)
    }
    fun seek(time: Long) {
        val p = editor.project
        val i = p.indexAt(time)
        val c = p.clips.getOrNull(i) ?: return
        if (i < player.mediaItemCount) player.seekTo(i, ((time - p.startOf(i)) * c.speed).toLong().coerceIn(0, (c.to - c.from - 1).coerceAtLeast(0)))
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) { picture = videoSize }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = tune()
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) editor.playing = false }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(cuts, ready) {
        if (!ready) return@LaunchedEffect
        delay(if (loaded.isEmpty()) 0 else 120)
        player.setMediaItems(project.clips.map {
            MediaItem.Builder().setUri(android.net.Uri.fromFile(File(it.path)))
                .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(it.from).setEndPositionMs(it.to).build()).build()
        })
        player.prepare()
        loaded = cuts
        seek(editor.playhead)
        tune()
    }
    // A new speed changes which frame the playhead is on.
    LaunchedEffect(project.clips.map { it.speed to it.volume }) {
        if (!editor.playing && loaded == cuts) seek(editor.playhead)
        tune()
    }
    val songs = remember { HashMap<Long, Pair<String, ExoPlayer>>() }
    LaunchedEffect(project.withLayerSound().tracks.map { it.id to it.path }) {
        val wanted = project.withLayerSound().tracks.associate { it.id to it.path }
        songs.keys.filter { songs[it]?.first != wanted[it] }.forEach { songs.remove(it)?.second?.release() }
        wanted.forEach { (id, file) ->
            if (id !in songs) songs[id] = file to ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(File(file))))
                prepare()
            }
        }
    }
    /** Keeps every sound in step with the playhead. */
    fun sing() {
        val p = editor.project.withLayerSound()
        val time = editor.playhead
        p.tracks.forEach { t ->
            val voice = songs[t.id]?.second ?: return@forEach
            val inside = editor.playing && time >= t.start && time < t.end(p.duration)
            if (!inside) voice.pause() else {
                val at = t.from + (time - t.start) % t.part
                voice.volume = t.gain(time, p.duration).coerceAtMost(1f)
                // A sound still loading is left alone: seeking again would restart the load for ever.
                val adrift = voice.playbackState != Player.STATE_BUFFERING && abs(voice.currentPosition - at) > 300
                if (!voice.playWhenReady || adrift) voice.seekTo(at)
                voice.play()
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            songs.values.forEach { it.second.release() }
        }
    }
    LaunchedEffect(editor.playhead, editor.playing) { if (!editor.playing && loaded == cuts) seek(editor.playhead) }
    LaunchedEffect(editor.playing) {
        if (!editor.playing) {
            player.pause()
            sing()
            return@LaunchedEffect
        }
        if (editor.playhead >= editor.project.duration - 50) editor.playhead = 0
        seek(editor.playhead)
        tune()
        player.play()
        while (editor.playing) {
            val p = editor.project
            val i = player.currentMediaItemIndex
            // Just after an edit the player still holds the old cuts; its position means nothing yet.
            if (loaded == p.clips.map { Triple(it.path, it.from, it.to) }) p.clips.getOrNull(i)?.let { editor.playhead = (p.startOf(i) + (player.currentPosition / it.speed).toLong()).coerceIn(0, p.duration) }
            sing()
            delay(30)
        }
    }

    fun addTitle(text: String, sticker: Boolean) {
        val p = editor.project
        val start = editor.playhead.coerceAtMost((p.duration - 1000).coerceAtLeast(0))
        val t = Title(editor.newId(), text, sticker, start, minOf(p.duration, start + 3000))
        editor.change(p.copy(titles = p.titles + t))
        editor.select(title = t.id)
    }

    /** Runs slow work behind the progress screen; one job at a time. */
    var notify by remember { mutableStateOf(false) }
    app.avefiles.AskToNotify(notify)

    fun work(label: String, failure: Int = R.string.problem_failed, job: suspend CoroutineScope.() -> Unit) {
        if (progress != null) return
        editor.playing = false
        busy = label
        progress = 0f
        message = null
        saving(scope.launch {
            try {
                job()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                // A full drive, too little memory or a missing codec must end this job, not the app.
                message = "${Words.of(failure)} (${e.javaClass.simpleName})"
            } finally {
                progress = null
            }
        })
    }

    fun save(name: String, short: Int, fps: Int, bitrate: Int) {
        exporting = false
        val done = editor.project
        val heard = done.withLayerSound()
        val (w, h) = frameSize(canvasShape, short)
        notify = true
        work(Words.of(R.string.m_28_preparing), R.string.m_32_could_not_save_this_video) {
            val self = coroutineContext[kotlinx.coroutines.Job]!!
            val id = app.avefiles.Jobs.begin(context, R.string.m_29_saving, media = true) { self.cancel() }
            var ok = false
            app.avefiles.ExportTrace.begin(context)
            val temp = File(context.cacheDir, "video-export.mp4")
            val bed = File(context.cacheDir, "video-bed.wav")
            val folder = File(path).parentFile!!
            try {
                temp.delete()
                val need = done.duration / 1000 * (bitrate + 320_000L) / 8
                val sound = if (heard.tracks.isEmpty()) 0L else done.duration * 193
                // Room is needed twice for a moment: the working copy and the saved one.
                if (folder.usableSpace < need * 1.2 || context.cacheDir.usableSpace < need * 1.2 + sound) {
                    message = Words.of(R.string.m_13_not_enough_free_space)
                    return@work
                }
                val before = HashMap<Long, Bitmap>()
                val drawn = HashMap<String, Bitmap>()
                val mixed = withContext(Dispatchers.IO) {
                    for (i in 1 until done.clips.size) if (done.clips[i].cross.let { it != Cross.NONE && it != Cross.BLACK && it != Cross.WHITE }) {
                        lastPicture(done.clips[i - 1], w, h, done.fill)?.let { before[done.clips[i].id] = it }
                    }
                    done.titles.mapNotNull { it.image }.forEach { file -> (BitmapFactory.decodeFile(file) ?: LayerFrames.read(file, 0))?.let { drawn[file] = it } }
                    heard.tracks.isEmpty() || mixTracks(heard, bed) { !isActive }
                }
                busy = Words.of(R.string.m_29_saving)
                if (!mixed) message = Words.of(R.string.m_30_could_not_mix_the_sound)
                else {
                    val why = exportVideo(context, done, w, h, fps, bitrate, temp, bed.takeIf { heard.tracks.isNotEmpty() }, before, drawn) { progress = it; app.avefiles.Jobs.progress(id, it) }
                    if (why != null) {
                        message = "${Words.of(R.string.m_31_this_phone_could_not_save_that)} ($why)"
                    } else {
                    val saved = withContext(Dispatchers.IO) {
                        // Memory cards and drives refuse these characters in a name.
                        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { Words.of(R.string.w_untitled) }
                        SafeSave.publish(folder, "$safe - AveFiles.mp4", journal) { part ->
                            temp.inputStream().use { from -> part.outputStream().use { from.copyTo(it) } }
                            // Taken from the export, so the cover has the text and filters too.
                            runCatching {
                                val picture = coverImage ?: coverAt?.let { at ->
                                    val reader = android.media.MediaMetadataRetriever()
                                    try {
                                        reader.setDataSource(part.path)
                                        reader.getFrameAtTime(at * 1000, android.media.MediaMetadataRetriever.OPTION_CLOSEST)?.let { coverBytes(it) }
                                    } finally { reader.release() }
                                }
                                picture?.let { writeTags(part, Tags("", "", "", it)) }
                            }
                            true
                        }
                    }
                    if (saved == null) message = Words.of(R.string.m_32_could_not_save_this_video) else {
                        exported = done
                        VideoDrafts.delete(context, path)
                        addRecent(context, "video", saved.path)
                        MediaScannerConnection.scanFile(context, arrayOf(saved.path), null, null)
                        model.refresh()
                        ok = true
                        message = Words.of(R.string.m_15_saved_as, saved.name)
                    }
                    }
                }
            } finally {
                app.avefiles.ExportTrace.end(context)
                temp.delete()
                bed.delete()
                app.avefiles.Jobs.end(id, if (self.isCancelled) null else ok)
            }
        }
    }

    LaunchedEffect(Unit) {
        app.avefiles.ExportTrace.last(context)?.let { message = Words.of(R.string.export_died, it) }
    }

    fun replace(next: Clip) {
        editor.change(next)
        editor.select(clip = next.id)
    }

    fun addMedia(all: List<String>) = work(Words.of(R.string.m_33_adding)) {
        val base = editor.newId()
        val added = mutableListOf<Clip>()
        all.forEachIndexed { i, path ->
            withContext(Dispatchers.IO) {
                if (isPicture(path)) readPhoto(context, android.net.Uri.fromFile(File(path)))?.let { photo ->
                    val copy = File(madeFolder(context), "source-${System.nanoTime()}.jpg")
                    copy.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 100, it) }
                    photoClip(context, photo, false, base + i, copy.path) { !isActive }
                } else probe(path)?.let { Clip(base + i, path, it.length) }
            }?.let(added::add)
            progress = (i + 1f) / all.size
        }
        if (added.isNotEmpty()) {
            editor.change(editor.project.copy(clips = editor.project.clips + added))
            editor.select(clip = added.first().id)
        }
        if (added.size < all.size) message = Words.of(R.string.z_noread, all.size - added.size)
    }
    // Waits until any saved draft has been answered, so it is not overwritten.
    LaunchedEffect(ready, draft) {
        if (ready && draft == null && model.videoExtra.isNotEmpty()) {
            val more = model.videoExtra
            model.videoExtra = emptyList()
            addMedia(more)
        }
    }

    val addPicture = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    readPhoto(context, uri, 2160)?.let { photo ->
                        File(madeFolder(context), "layer-${System.nanoTime()}.png").also { into -> into.outputStream().use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                    }
                }.getOrNull()
            }
            if (file == null) message = Words.of(R.string.m_34_that_picture_cannot_be_read) else {
                val p = editor.project
                val start = editor.playhead.coerceAtMost((p.duration - 1000).coerceAtLeast(0))
                val t = Title(editor.newId(), Words.of(R.string.w_photo), true, start, minOf(p.duration, start + 3000), size = 0.2f, image = file.path)
                editor.change(p.copy(titles = p.titles + t))
                editor.select(title = t.id)
            }
        }
    }
    val actions = Actions(
        addMusic = { adding = "music" },
        addPicture = { addPicture.launch("image/*") },
        reverse = { c ->
            val origin = c.origin
            if (origin != null) scope.launch {
                val info = withContext(Dispatchers.IO) { probe(origin) }
                if (info == null) message = Words.of(R.string.m_35_the_original_is_gone)
                else {
                    // The reversed file runs the original backwards, so a trim made on it is mirrored too.
                    val scale = (c.originTo - c.originFrom).toDouble() / c.length.coerceAtLeast(1)
                    fun place(at: Long) = c.originTo - (at * scale).toLong()
                    val from = place(c.to).coerceIn(0, (info.length - 200).coerceAtLeast(0))
                    val to = place(c.from).coerceIn(minOf(from + 200, info.length), info.length)
                    replace(c.copy(path = origin, length = info.length, from = from, to = to, keys = turnedRound(c.keys, ::place), origin = null, originFrom = 0, originTo = 0))
                }
            } else if (c.to - c.from > 60_000) message = Words.of(R.string.m_36_reverse_works_on_clips_up_to_6)
            else work(Words.of(R.string.m_37_reversing)) {
                val next = withContext(Dispatchers.IO) { reverseClip(context, c, { !isActive }) { progress = it } }
                if (next == null) message = Words.of(R.string.m_38_could_not_reverse_this_clip) else {
                    val scale = next.length.toDouble() / (c.to - c.from).coerceAtLeast(1)
                    replace(next.copy(keys = turnedRound(c.keys) { ((c.to - it) * scale).toLong() }))
                }
            }
        },
        freeze = {
            val p = editor.project
            val i = p.indexAt(editor.playhead)
            val c = p.clips.getOrNull(i)
            if (c != null) work(Words.of(R.string.m_39_freezing)) {
                val at = (c.from + ((editor.playhead - p.startOf(i)) * c.speed).toLong()).coerceIn(c.from, maxOf(c.from, c.to - 30))
                val id = editor.newId()
                val next = withContext(Dispatchers.IO) {
                    frameOf(c.path, at)?.let { frame ->
                        val copy = File(madeFolder(context), "source-${System.nanoTime()}.jpg")
                        copy.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 100, it) }
                        photoClip(context, frame, false, id, copy.path) { !isActive }
                    }
                }
                if (next == null) message = Words.of(R.string.m_40_could_not_freeze_this_frame) else {
                    val pose = c.at(at)
                    val held = next.copy(
                        to = 1500, turns = c.turns, mirrored = c.mirrored, look = c.look,
                        strength = c.strength, values = c.values, zoom = pose.zoom, panX = pose.panX, panY = pose.panY,
                    )
                    val clips = p.clips.toMutableList()
                    when {
                        // The clip is cut here and the held frame goes between the halves.
                        at - c.from >= 200 && c.to - at >= 200 -> {
                            clips[i] = c.copy(to = at)
                            clips.add(i + 1, held)
                            clips.add(i + 2, c.copy(id = id + 1, from = at, cross = Cross.NONE))
                        }
                        // Held before the clip, the frame takes over the way in.
                        at - c.from <= c.to - at -> {
                            clips[i] = c.copy(cross = Cross.NONE)
                            clips.add(i, held.copy(cross = c.cross, crossMs = c.crossMs))
                        }
                        else -> clips.add(i + 1, held)
                    }
                    editor.change(p.copy(clips = clips))
                    editor.select(clip = held.id)
                }
            }
        },
        extract = { c ->
            val p = editor.project
            val start = p.startOf(p.clips.indexOfFirst { it.id == c.id })
            val track = Track(editor.newId(), c.path, c.length, start, c.from, c.to, c.volume, 0, 0, loop = false)
            editor.change(p.copy(tracks = p.tracks + track, clips = p.clips.map { if (it.id == c.id) it.copy(volume = 0f) else it }))
            editor.select(track = track.id)
        },
        savePicture = {
            val p = editor.project
            val time = editor.playhead
            val i = p.indexAt(time)
            val c = p.clips.getOrNull(i)
            if (c != null) work(Words.of(R.string.m_41_saving_picture)) {
                val saved = withContext(Dispatchers.IO) {
                    val (w, h) = frameSize(canvasShape, 1080)
                    val at = c.from + ((time - p.startOf(i)) * c.speed).toLong()
                    lastPicture(c.copy(to = at + 60), w, h, p.fill)?.let { picture ->
                        paintOver(android.graphics.Canvas(picture), w.toFloat(), h.toFloat(), p, time, old.toMap(), images.toMap())
                        SafeSave.publish(File(path).parentFile!!, "${File(path).nameWithoutExtension} (${app.avefiles.Words.of(app.avefiles.R.string.name_picture)}) - AveFiles.jpg", journal) { part ->
                            part.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 100, it) }
                        }
                    }
                }
                if (saved == null) message = Words.of(R.string.m_42_could_not_save_the_picture) else {
                    MediaScannerConnection.scanFile(context, arrayOf(saved.path), null, null)
                    model.refresh()
                    message = Words.of(R.string.m_15_saved_as, saved.name)
                }
            }
        },
        move = { c, moving ->
            val origin = c.origin
            if (origin != null) work(Words.of(R.string.m_43_updating_photo)) {
                val next = withContext(Dispatchers.IO) {
                    BitmapFactory.decodeFile(origin)?.let { photoClip(context, it, moving, c.id, origin) { !isActive } }
                }
                if (next == null) message = Words.of(R.string.m_44_could_not_update_this_photo)
                else {
                    val to = if (moving) next.to else (c.to - c.from).coerceIn(200, next.length)
                    replace(c.copy(path = next.path, length = next.length, from = 0, to = to, moving = moving))
                }
            }
        },
        addTitle = { text, sticker -> addTitle(text, sticker) },
        type = { typing = it },
    )

    // Locked, the window goes and the lock screen shows; the work behind it carries on.
    if (!model.lock.locked) Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val view = LocalView.current
    DisposableEffect(progress != null) {
        view.keepScreenOn = progress != null
        onDispose { view.keepScreenOn = false }
    }
    // A window shown again after the lock has a new, empty video surface.
    LaunchedEffect(Unit) { if (ready && !editor.playing && loaded == cuts) seek(editor.playhead) }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Ink).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            WordButton(close, Glyphs.Close, stringResource(R.string.ed_close), tint = Color.White)
            WordButton({ editor.undo() }, Glyphs.Undo, stringResource(R.string.ed_undo), enabled = editor.past.isNotEmpty(), tint = if (editor.past.isEmpty()) Grey else Color.White)
            WordButton({ editor.redo() }, Glyphs.Redo, stringResource(R.string.ed_redo), enabled = editor.future.isNotEmpty(), tint = if (editor.future.isEmpty()) Grey else Color.White)
            Spacer(Modifier.weight(1f))
            ExportButton(enabled = ready && progress == null) { editor.playing = false; exporting = true }
        }
        if (!ready) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                if (broken) Text(stringResource(R.string.ui_this_file_cannot_be_edited), color = Color.White) else CircularProgressIndicator(color = Accent)
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                VideoStage(editor, player, picture, canvasShape, old, images) { typing = it }
            }
            message?.let { Text(it, Modifier.fillMaxWidth().clickable { message = null }.padding(horizontal = 16.dp, vertical = 4.dp), color = Color.White) }
            // Appears once the selection moves: step between keys and choose the motion.
            editor.easeHere()?.let { key ->
                Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
                    WordButton({ editor.jumpKey(false) }, Glyphs.Previous, stringResource(R.string.ed_previous_keyframe), tint = Color.White)
                    WordButton({ editor.nextEase() }, Glyphs.Gauge, key.ease.label, Modifier.padding(horizontal = 24.dp), tint = Color.White)
                    WordButton({ editor.jumpKey(true) }, Glyphs.Next, stringResource(R.string.ed_next_keyframe), tint = Color.White)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${stamp(editor.playhead)}\n${stamp(project.duration)}", Modifier.weight(1f).padding(start = 8.dp), color = Grey, style = MaterialTheme.typography.labelSmall)
                WordButton({ editor.scrub(0) }, Glyphs.Previous, stringResource(R.string.ed_go_to_the_start), tint = Color.White)
                Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White).clickable { editor.playing = !editor.playing }, Alignment.Center) {
                    Icon(if (editor.playing) Glyphs.Pause else Glyphs.Play, if (editor.playing) stringResource(R.string.ed_pause) else stringResource(R.string.ed_play), Modifier.size(20.dp), tint = Color.Black)
                }
                WordButton({ editor.scrub(project.duration) }, Glyphs.NextLine, stringResource(R.string.ed_go_to_the_end), tint = Color.White, words = false)
                Row(Modifier.weight(1f), Arrangement.End) {
                    val on = editor.onKey()
                    WordButton({ editor.toggleKeyHere() }, if (on) Glyphs.DiamondFilled else Glyphs.Diamond, if (on) stringResource(R.string.s_105_remove) else stringResource(R.string.s_156_keyframe), tint = if (on) Accent else Color.White)
                    WordButton({ big = !big }, Glyphs.Frame, if (big) stringResource(R.string.ed_show_the_tools) else stringResource(R.string.ed_bigger_preview), tint = if (big) Accent else Color.White)
                }
            }
            if (!big) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
                    AddButton(stringResource(R.string.ed_video), Glyphs.Video) { adding = "video" }
                    AddButton(stringResource(R.string.ed_photos), Glyphs.Image) { adding = "photos" }
                    AddButton(stringResource(R.string.ed_music), Glyphs.Audio) { adding = "music" }
                }
                Timeline(editor, frames)
                val at = project.clips.getOrNull(project.indexAt(editor.playhead))
                val current = project.clips.firstOrNull { it.id == editor.clip } ?: at
                val thumb = current?.let { c -> frames[c.path]?.minByOrNull { abs(it.first - c.from) }?.second }
                Column(
                    Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(Panel)
                        .verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                    Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally,
                ) { ToolPanel(sheet, editor, thumb, actions) }
                Row(Modifier.fillMaxWidth().background(Panel).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
                    Sheet.entries.forEach {
                        val on = sheet == it
                        Column(Modifier.width(66.dp).clickable { sheet = it }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(46.dp, 32.dp).clip(CircleShape).background(if (on) Accent else Color.Transparent), Alignment.Center) {
                                Icon(it.icon, null, Modifier.size(22.dp), tint = Color.White)
                            }
                            Text(stringResource(it.label), color = if (on) Accent else Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    // Covers the whole editor: an edit made while a job runs would be lost or land in the wrong place.
    progress?.let {
        Column(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)).pointerInput(Unit) { detectTapGestures { } },
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator({ it }, color = Accent)
            Text("$busy ${app.avefiles.Words.percent((it * 100).roundToInt())}", Modifier.padding(12.dp), color = Color.White)
            IconAct(close, label = stringResource(R.string.ed_cancel))
        }
    }
    }

    // Picking a text on the video or the timeline brings up its tools.
    LaunchedEffect(editor.title) {
        editor.project.titles.firstOrNull { it.id == editor.title }?.let { sheet = if (it.sticker) Sheet.STICKER else Sheet.TEXT }
    }
    LaunchedEffect(editor.track) { if (editor.track != null) sheet = Sheet.AUDIO }
    LaunchedEffect(editor.cross) { if (editor.cross != null) sheet = Sheet.CROSS }

    if (adding == "video" || adding == "photos") MediaPicker({ adding = "" }, photosFirst = adding == "photos") { all ->
        adding = ""
        addMedia(all)
    }
    if (adding == "music") Songs({ adding = "" }) { picked ->
        adding = ""
        scope.launch {
            val length = withContext(Dispatchers.IO) { soundLength(picked) }
            if (length < 500) message = Words.of(R.string.m_45_that_song_cannot_be_read) else {
                val p = editor.project
                val track = Track(editor.newId(), picked, length, editor.playhead.coerceAtMost((p.duration - 200).coerceAtLeast(0)))
                editor.change(p.copy(tracks = p.tracks + track))
                editor.select(track = track.id)
            }
        }
    }
    draft?.let { found ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.ui_continue_your_last_edit)) },
            confirmButton = { IconAct({ editor.project = found; draft = null }, label = stringResource(R.string.ed_continue)) },
            dismissButton = { IconAct({ VideoDrafts.delete(context, path); draft = null }, label = stringResource(R.string.ed_start_over)) },
        )
    }
    typing?.let { id ->
        var text by remember(id) { mutableStateOf(editor.project.titles.firstOrNull { it.id == id }?.text.orEmpty()) }
        AlertDialog(
            onDismissRequest = { typing = null },
            text = { OutlinedTextField(text, { text = it.take(160) }, maxLines = 4) },
            confirmButton = {
                IconAct({
                    typing = null
                    if (text.isNotBlank()) {
                        val old = editor.project.titles.firstOrNull { it.id == id }
                        if (old == null) addTitle(text.trim(), false) else editor.change(old.copy(text = text.trim()))
                    }
                }, label = stringResource(R.string.s_23_done))
            },
        )
    }
    if (pickingCover) Photos({ pickingCover = false }, many = false) { files ->
        pickingCover = false
        scope.launch { withContext(Dispatchers.IO) { coverBytes(files.first()) }?.let { coverImage = it; coverAt = null } ?: run { message = Words.of(R.string.m_16_could_not_read_that_picture) } }
    }
    if (exporting) {
        var name by remember { mutableStateOf("${File(path).nameWithoutExtension} (${app.avefiles.Words.of(app.avefiles.R.string.name_edited)})") }
        val compress = startWith == "compress"
        val source = remember { sourceQuality(editor.project) }
        // Starts at the first size that loses nothing of the sharpest clip.
        var short by remember { mutableIntStateOf(if (compress) 480 else listOf(480, 720, 1080, 1440, 2160).firstOrNull { it >= source.first } ?: 2160) }
        var fps by remember { mutableIntStateOf(0) }
        var quality by remember { mutableIntStateOf(if (compress) 1 else 2) }
        // Bits for each pixel of a 30 fps picture.
        val (w, h) = frameSize(canvasShape, short)
        val picked = (w * h * 30 * listOf(0.06f, 0.11f, 0.2f)[quality]).toInt().coerceAtLeast(500_000)
        // Best never goes under what the clips themselves carry.
        val bitrate = if (quality == 2) maxOf(picked, source.second) else picked
        AlertDialog(
            onDismissRequest = { exporting = false },
            title = { Text(stringResource(R.string.ui_save_a_copy)) },
            confirmButton = { IconAct({ save(name, short, fps, bitrate) }, label = stringResource(R.string.ed_save)) },
            dismissButton = { IconAct({ exporting = false }, label = stringResource(R.string.ed_cancel)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.ui_file_name)) }, singleLine = true)
                    Text(stringResource(R.string.ui_resolution), Modifier.padding(top = 10.dp))
                    Choices(listOf(480 to "480p", 720 to "720p", 1080 to "1080p", 1440 to "1440p", 2160 to "4K"), short) { short = it }
                    Text(stringResource(R.string.ui_frame_rate))
                    Choices(listOf(0 to stringResource(R.string.ed_original), 24 to "24", 30 to "30"), fps) { fps = it }
                    Text(stringResource(R.string.ui_quality))
                    Choices(listOf(0 to stringResource(R.string.ed_small_file), 1 to stringResource(R.string.ed_balanced), 2 to stringResource(R.string.ed_best)), quality) { quality = it }
                    Text(stringResource(R.string.ui_cover), Modifier.padding(top = 10.dp))
                    Choices(listOf(0 to stringResource(R.string.ed_auto), 1 to stringResource(R.string.ed_this_frame), 2 to stringResource(R.string.ed_import)), if (coverImage != null) 2 else if (coverAt != null) 1 else 0) {
                        if (it == 2) pickingCover = true else { coverImage = null; coverAt = if (it == 1) editor.playhead else null }
                    }
                    Text("$w × $h · ${Words.of(R.string.x_about_mb, "%.0f".format(app.avefiles.Words.locale(), project.duration / 1000f * (bitrate + 320_000) / 8e6f))} · MP4")
                }
            },
        )
    }
    over()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(all: List<Pair<Int, String>>, chosen: Int, pick: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        all.forEach { (value, label) -> FlatTab(chosen == value, { pick(value) }, { Text(label) }) }
    }
}

/**
 * The picture as it will be saved. One finger drags a text or a zoomed picture, two fingers pinch
 * to size (and turn a text), a tap plays or picks, a double tap resets the framing.
 */
@Composable
private fun VideoStage(
    editor: VideoEditorState, player: ExoPlayer, video: VideoSize, ratio: Float,
    old: Map<Long, Bitmap>, images: Map<String, Bitmap>, edit: (Long) -> Unit,
) {
    var comparing by remember { mutableStateOf(false) }
    val project = editor.project
    val clip = project.clips.getOrNull(project.indexAt(editor.playhead)) ?: return
    val time = editor.playhead
    var lastTap by remember { mutableLongStateOf(0L) }
    val pictures by rememberUpdatedState(images)
    BoxWithConstraints(Modifier.padding(8.dp).aspectRatio(ratio).clipToBounds().background(Color(0xFF050506))) {
        val wide = constraints.maxWidth.toFloat()
        val tall = constraints.maxHeight.toFloat()
        val source = if (video.height > 0) video.width * video.pixelWidthHeightRatio / video.height else ratio
        val sideways = clip.turns % 2 == 1
        val shown = if (sideways) 1f / source else source
        // Fit keeps the whole picture, fill covers the canvas.
        val byWidth = (shown > wide / tall) != project.fill
        val w = if (byWidth) wide else tall * shown
        val h = if (byWidth) wide / shown else tall
        // The gesture below outlives a change of canvas, so it reads the sizes as they are now.
        val sizes by rememberUpdatedState(floatArrayOf(w / wide, h / tall))
        val density = LocalDensity.current
        val frame = with(density) { Modifier.requiredSize((if (sideways) h else w).toDp(), (if (sideways) w else h).toDp()) }
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val pose = editor.shown(clip)
                scaleX = pose.zoom
                scaleY = pose.zoom
                translationX = pose.panX * wide
                translationY = pose.panY * tall
            },
            Alignment.Center,
        ) {
            AndroidView(
                { TextureView(it).also(player::setVideoTextureView) },
                frame.graphicsLayer {
                    rotationZ = clip.turns * 90f
                    // Mirroring happens before turning, the same order as the saved file.
                    scaleX = if (clip.mirrored) -1f else 1f
                },
                update = { view ->
                    view.setLayerPaint(android.graphics.Paint().apply {
                        if (clip.coloured && !comparing) colorFilter = android.graphics.ColorMatrixColorFilter(clip.colours())
                    })
                },
                onRelease = { player.clearVideoTextureView(it) },
            )
        }
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun visible() = editor.project.titles.filter { editor.playhead >= it.start && editor.playhead < it.end }.map { editor.shown(it) }
                    val hit = visible().lastOrNull { t ->
                        val half = t.size * size.width * if (t.image != null) 1f else maxOf(1f, t.text.lines().maxOf { it.length } * 0.3f)
                        // A tall picture can be taken anywhere on it.
                        val tallness = t.image?.let { pictures[it] }?.let { it.height.toFloat() / it.width } ?: 1f
                        abs(down.position.x - t.x * size.width) < half &&
                            abs(down.position.y - t.y * size.height) < maxOf(t.size * size.width * maxOf(1f, tallness), 32.dp.toPx())
                    }
                    val wasChosen = hit != null && hit.id == editor.title
                    if (hit != null) editor.select(title = hit.id)
                    var moved = false
                    var travelled = Offset.Zero
                    var stretched = 0f
                    var fingers = 1
                    // Holding still shows the picture without its filter.
                    if (hit == null) {
                        val early = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent()
                                fingers = maxOf(fingers, event.changes.count { it.pressed })
                                if (fingers > 1 || event.changes.none { it.pressed }) break
                                if ((event.changes[0].position - down.position).getDistance() > viewConfiguration.touchSlop) break
                            }
                            true
                        }
                        if (early == null) {
                            comparing = true
                            try {
                                while (awaitPointerEvent().changes.any { it.pressed }) Unit
                            } finally {
                                comparing = false
                            }
                            return@awaitEachGesture
                        }
                    }
                    // A quick tap may already have lifted while waiting above.
                    var held = currentEvent.changes.any { it.pressed }
                    editor.begin()
                    try {
                    while (held) {
                        val event = awaitPointerEvent()
                        fingers = maxOf(fingers, event.changes.count { it.pressed })
                        if (event.changes.none { it.pressed }) break
                        val pan = event.calculatePan()
                        val grow = event.calculateZoom()
                        val spin = event.calculateRotation()
                        travelled += pan
                        stretched += abs(grow - 1f) + abs(spin) / 100f
                        if (travelled.getDistance() > viewConfiguration.touchSlop || stretched > 0.06f) moved = true
                        if (!moved) continue
                        val now = editor.project
                        val text = now.titles.firstOrNull { it.id == editor.title && (hit != null || visible().any { v -> v.id == it.id }) }?.let { editor.shown(it) }
                        val dx = pan.x / size.width
                        val dy = pan.y / size.height
                        if (text != null) {
                            editor.live(
                                text.copy(
                                    x = (text.x + dx).coerceIn(0f, 1f), y = (text.y + dy).coerceIn(0f, 1f),
                                    size = (text.size * grow).coerceIn(0.02f, 0.8f), angle = text.angle + spin,
                                ),
                            )
                        } else now.clips.getOrNull(now.indexAt(editor.playhead))?.let { editor.shown(it) }?.let { c ->
                            val zoom = (c.zoom * grow).coerceIn(1f, 6f)
                            // Only what hangs over the canvas can be slid into view; no black edge is pulled in.
                            val across = ((sizes[0] * zoom - 1f) / 2).coerceAtLeast(0f)
                            val down = ((sizes[1] * zoom - 1f) / 2).coerceAtLeast(0f)
                            editor.live(c.copy(zoom = zoom, panX = (c.panX + dx).coerceIn(-across, across), panY = (c.panY + dy).coerceIn(-down, down)))
                        }
                        event.changes.forEach { it.consume() }
                    }
                    } finally {
                        // Also when the gesture is broken off, or the next change would join this one.
                        editor.end()
                    }
                    if (moved) return@awaitEachGesture
                    // Two fingers tapped together undo, three redo.
                    if (fingers >= 2) {
                        if (fingers == 2) editor.undo() else editor.redo()
                        return@awaitEachGesture
                    }
                    val again = down.uptimeMillis - lastTap < viewConfiguration.doubleTapTimeoutMillis
                    lastTap = down.uptimeMillis
                    when {
                        hit != null -> if (wasChosen && !hit.sticker) edit(hit.id)
                        again -> editor.project.let { p ->
                            p.clips.getOrNull(p.indexAt(editor.playhead))?.let { editor.change(it.copy(zoom = 1f, panX = 0f, panY = 0f)) }
                            editor.playing = !editor.playing
                        }
                        else -> {
                            editor.select()
                            editor.playing = !editor.playing
                        }
                    }
                }
            },
        ) {
            drawIntoCanvas {
                if (!comparing) paintOver(it.nativeCanvas, this.size.width, this.size.height, project, time, old, images)
            }
            project.titles.firstOrNull { it.id == editor.title && time >= it.start && time < it.end }?.let {
                drawCircle(Accent, 5.dp.toPx(), Offset(it.x * this.size.width, it.y * this.size.height + it.size * this.size.width))
            }
        }
    }
}


@Composable
private fun RowScope.AddButton(label: String, icon: ImageVector, tap: () -> Unit) {
    Row(
        Modifier.weight(1f).clip(CircleShape).background(Panel).clickable(onClick = tap).padding(vertical = 8.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        Icon(Glyphs.Plus, null, Modifier.size(14.dp), tint = Accent)
        Icon(icon, null, Modifier.padding(horizontal = 4.dp).size(16.dp), tint = Color.White)
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}
