package app.avefiles

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import app.avefiles.core.Cue
import app.avefiles.core.FileEntry
import app.avefiles.core.FileKind
import app.avefiles.core.StallWatch
import app.avefiles.core.Subtitles
import java.io.File

enum class Frame(val label: Int) {
    FIT(R.string.frame_fit), FILL(R.string.frame_fill), STRETCH(R.string.frame_stretch),
    WIDE(R.string.frame_wide), CLASSIC(R.string.frame_classic), ORIGINAL(R.string.frame_original)
}

val SUBTITLE_TYPES = setOf("srt", "vtt", "ass", "ssa", "smi", "sami", "ttml", "dfxp", "sub", "sbv", "lrc")

data class Track(val index: Int, val language: String)

/** The video being watched. It outlives the screen's shape: full, floating and Picture-in-Picture share it. */
class VideoSession(private val context: Context, private val player: Player) {
    private val store = VideoStore.get(context)

    var queue by mutableStateOf(emptyList<FileEntry>())
        private set
    var index by mutableIntStateOf(0)
        private set
    val current get() = queue.getOrNull(index)

    var playing by mutableStateOf(false)
        private set
    var ready by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var ended by mutableStateOf(false)
        private set
    var position by mutableIntStateOf(0)
        private set
    var duration by mutableIntStateOf(0)
        private set
    var width by mutableIntStateOf(16)
        private set
    var height by mutableIntStateOf(9)
        private set
    var resumedFrom by mutableIntStateOf(0)

    var speed by mutableFloatStateOf(store.prefs.getFloat("speed", 1f))
        private set
    private var boosted = false

    var audioTracks by mutableStateOf(emptyList<Track>())
        private set
    var audioTrack by mutableIntStateOf(-1)
        private set
    var textTracks by mutableStateOf(emptyList<Track>())
        private set
    var textTrack by mutableIntStateOf(-1)
        private set
    var subtitleFiles by mutableStateOf(emptyList<File>())
        private set
    var subtitleFile by mutableStateOf<File?>(null)
        private set
    private var cues = emptyList<Cue>()
    private var embedded by mutableStateOf("")
    /** Positive values show subtitles later. */
    var delay by mutableIntStateOf(0)
    var textSize by mutableIntStateOf(store.prefs.getInt("text_size", 18))
        private set
    /** 0 none, 1 black, 2 white. */
    var textBack by mutableIntStateOf(store.prefs.getInt("sub_back", if (store.prefs.getBoolean("text_back", true)) 1 else 0))
        private set
    var textX by mutableFloatStateOf(store.prefs.getFloat("sub_x", 0f))
        private set
    var textUp by mutableFloatStateOf(store.prefs.getFloat("sub_up", 0f))
        private set
    var dubName by mutableStateOf<String?>(null)
        private set
    private var dubUri: android.net.Uri? = null
    private var dub: MediaPlayer? = null
    private var dubReady = false
    var audioDelay by mutableIntStateOf(0)
        private set
    var muted by mutableStateOf(false)
        private set
    val subtitle get() = if (subtitleFile != null) Subtitles.textAt(cues, (position - delay).toLong()) else embedded

    var frame by mutableStateOf(Frame.entries[store.prefs.getInt("frame", 0).coerceIn(0, Frame.entries.lastIndex)])
        private set
    var zoom by mutableFloatStateOf(1f)
    var panX by mutableFloatStateOf(0f)
    var panY by mutableFloatStateOf(0f)
    var turn by mutableIntStateOf(0)

    /** Off hides Picture-in-Picture and the in-app window, for every video. */
    var miniWindow by mutableStateOf(store.prefs.getBoolean("mini_window", true))
        private set
    fun chooseMiniWindow(on: Boolean) {
        miniWindow = on
        store.prefs.edit { putBoolean("mini_window", on) }
    }
    var floating by mutableStateOf(false)
    var floatScale by mutableFloatStateOf(0.66f)
    var floatX by mutableFloatStateOf(1f)
    var floatY by mutableFloatStateOf(0.78f)

    var autoNext by mutableStateOf(store.prefs.getBoolean("auto_next", true))
        private set
    var repeatOne by mutableStateOf(store.prefs.getBoolean("repeat_one", false))
        private set
    fun chooseRepeat(on: Boolean) {
        repeatOne = on
        store.prefs.edit { putBoolean("repeat_one", on) }
    }
    var loopStart by mutableIntStateOf(-1)
        private set
    var loopEnd by mutableIntStateOf(-1)
        private set
    var sleepMinutes by mutableIntStateOf(0)
        private set

    private var media: MediaPlayer? = null
    private var surface: Surface? = null
    private var seekingTo = -1
    private var resumeAt = 0
    private var nextSeek = -1
    private var saved = 0L
    private val main = Handler(Looper.getMainLooper())

    // Self-healing: what the person wants, and how often this video has been rebuilt.
    private var wanted = true
    /** Set when deleting from the player: the next video then starts by itself. */
    var startNext = false
    private var repairs = 0
    private var healthySince = 0L
    private val stall = StallWatch()
    private val repair = Runnable { rebuild() }
    private val moveOn = Runnable { skip(1) }
    private val sleep = Runnable { sleepMinutes = 0; pause() }
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { if (it < 0) pause() }
        .build()
    private val session = MediaSession(context, "AveFilesVideo").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() = play()
            override fun onPause() = pause()
            override fun onSkipToNext() = skip(1)
            override fun onSkipToPrevious() = skip(-1)
            override fun onSeekTo(pos: Long) = seek(pos.toInt())
        })
    }

    init {
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = pause()
        }, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun open(list: List<FileEntry>, at: Int) {
        val chosen = list.getOrNull(at) ?: return
        if (chosen.path == current?.path && media != null && !failed) {
            queue = list.filter { it.kind == FileKind.VIDEO }
            index = queue.indexOfFirst { it.path == chosen.path }.coerceAtLeast(0)
            floating = false
            play()
            return
        }
        remember()
        player.pause()
        queue = list.filter { it.kind == FileKind.VIDEO }
        index = queue.indexOfFirst { it.path == chosen.path }.coerceAtLeast(0)
        floating = false
        fresh()
    }

    fun jump(at: Int) {
        remember()
        index = at
        fresh()
    }

    /** Takes deleted files out of the queue; the next video carries on if the current one went. */
    fun drop(gone: (String) -> Boolean) {
        val video = current ?: return
        val left = queue.filterNot { gone(it.path) }
        if (left.size == queue.size) return
        if (left.isEmpty()) return close()
        val next = queue.drop(index).firstOrNull { !gone(it.path) } ?: left.first()
        // The old place is not remembered for a file that has just gone.
        queue = left
        index = left.indexOf(next)
        if (next != video) { if (startNext) fresh() else freshKeepingPause() }
        startNext = false
    }

    fun skip(step: Int) {
        if (queue.size < 2) return
        jump((index + step).mod(queue.size))
    }

    /** A deleted video hands over to the next one without starting a paused player. */
    private fun freshKeepingPause() {
        val play = wanted
        fresh()
        if (!play) wanted = false
    }

    private fun fresh() {
        resumeAt = 0
        wanted = true
        repairs = 0
        load()
    }

    /** A broken or frozen player is replaced, keeping the place and the settings. */
    private fun heal() {
        remember()
        ready = false
        playing = false
        main.removeCallbacks(repair)
        if (repairs < 2) {
            repairs++
            main.postDelayed(repair, 500L * repairs)
        } else {
            // This file cannot be played: say so, then carry on with the list.
            failed = true
            if (autoNext && index < queue.lastIndex) main.postDelayed(moveOn, 4_000)
        }
    }

    private fun rebuild() {
        val keptDelay = delay
        val keptZoom = zoom
        val keptTurn = turn
        val keptX = panX
        val keptY = panY
        val start = loopStart
        val end = loopEnd
        val words = subtitleFile
        val wasMuted = muted
        if (position > 0) resumeAt = position
        val voice = dubUri
        val voiceName = dubName
        val voiceDelay = audioDelay
        load()
        audioDelay = voiceDelay
        if (voice != null && voiceName != null) useDub(voice, voiceName)
        delay = keptDelay
        zoom = keptZoom
        turn = keptTurn
        panX = keptX
        panY = keptY
        loopStart = start
        loopEnd = end
        // Subtitles that were switched off stay off.
        if (words != null) useSubtitle(words) else subtitlesOff()
        muted = wasMuted
        resumedFrom = 0
    }

    private fun load() {
        release()
        val entry = current ?: return
        dropDub()
        audioDelay = 0
        muted = false
        failed = false
        ended = false
        position = 0
        duration = 0
        resumedFrom = 0
        delay = 0
        zoom = 1f
        panX = 0f
        panY = 0f
        turn = 0
        loopStart = -1
        loopEnd = -1
        findSubtitles(entry)
        store.watched(entry.path)
        val next = MediaPlayer()
        media = next
        next.setAudioAttributes(attributes)
        // The same session as music, so the equalizer, bass and extra volume apply to videos too.
        next.audioSessionId = player.sessionId
        player.sound.apply()
        next.setSurface(surface)
        next.setOnVideoSizeChangedListener { _, w, h ->
            if (w > 0 && h > 0) {
                width = w
                height = h
            }
        }
        next.setOnPreparedListener {
            ready = true
            volume()
            duration = it.duration.coerceAtLeast(0)
            readTracks(it)
            val left = if (resumeAt > 0) resumeAt else if (app.avefiles.data.Options.videoResume) store.position(entry.path) else 0
            resumeAt = 0
            if (left in 1 until duration) {
                seek(left)
                if (repairs == 0) resumedFrom = left
            }
            if (wanted) play()
        }
        next.setOnSeekCompleteListener {
            seekingTo = -1
            // Only the newest request matters while a finger is scrubbing.
            if (nextSeek >= 0) {
                val to = nextSeek
                nextSeek = -1
                seek(to)
            } else publish()
        }
        next.setOnTimedTextListener { _, text -> embedded = text?.text.orEmpty() }
        next.setOnCompletionListener {
            if (repeatOne) {
                seek(0)
                play()
            } else {
                playing = false
                ended = true
                syncDub()
                position = duration
                store.save(entry.path, duration, duration)
                publish()
            }
        }
        next.setOnErrorListener { _, _, _ ->
            heal()
            true
        }
        runCatching {
            next.setDataSource(entry.path)
            next.prepareAsync()
        }.onFailure { failed = true }
    }

    private fun readTracks(m: MediaPlayer) {
        val info = runCatching { m.trackInfo }.getOrNull() ?: return
        fun of(type: Int) = info.indices.filter { info[it].trackType == type }.map { Track(it, info[it].language.orEmpty()) }
        audioTracks = of(MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO)
        textTracks = of(MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT)
        audioTrack = runCatching { m.getSelectedTrack(MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) }.getOrDefault(-1)
    }

    fun chooseAudio(track: Int) {
        val m = media ?: return
        dropDub()
        runCatching {
            m.selectTrack(track)
            audioTrack = track
            seek(position)
        }
    }

    private fun findSubtitles(entry: FileEntry) {
        val file = File(entry.path)
        val base = file.nameWithoutExtension
        subtitleFiles = file.parentFile?.listFiles { f -> f.isFile && f.extension.lowercase() in SUBTITLE_TYPES }
            ?.sortedBy { it.name.lowercase() }.orEmpty()
        subtitleFile = null
        cues = emptyList()
        embedded = ""
        textTrack = -1
        subtitleFiles.firstOrNull { it.nameWithoutExtension == base || it.name.startsWith("$base.") }?.let(::useSubtitle)
    }

    fun useSubtitle(file: File) {
        dropEmbedded()
        val parsed = runCatching {
            // A .sub beside a video may be picture subtitles of hundreds of megabytes.
            require(file.length() <= 5_000_000)
            val bytes = file.readBytes()
            Subtitles.parse(Subtitles.decode(bytes))
        }.getOrDefault(emptyList())
        cues = parsed
        subtitleFile = file.takeIf { parsed.isNotEmpty() }
    }

    fun importSubtitle(file: File): Boolean {
        useSubtitle(file)
        val ok = subtitleFile == file
        if (ok && file !in subtitleFiles) subtitleFiles = subtitleFiles + file
        return ok
    }

    fun useTextTrack(track: Int) {
        dropEmbedded()
        subtitleFile = null
        runCatching {
            media?.selectTrack(track)
            textTrack = track
        }
    }

    fun subtitlesOff() {
        dropEmbedded()
        subtitleFile = null
    }

    private fun dropEmbedded() {
        if (textTrack >= 0) runCatching { media?.deselectTrack(textTrack) }
        textTrack = -1
        embedded = ""
    }

    fun style(size: Int = textSize, back: Int = textBack, x: Float = textX, up: Float = textUp) {
        textSize = size
        textBack = back
        textX = x
        textUp = up
        store.prefs.edit { putInt("text_size", size).putInt("sub_back", back).putFloat("sub_x", x).putFloat("sub_up", up) }
    }

    fun resetSubtitleStyle() {
        delay = 0
        style(18, 1, 0f, 0f)
    }

    private fun volume() {
        val v = if (muted || dubUri != null) 0f else 1f
        runCatching { media?.setVolume(v, v) }
        val d = if (muted) 0f else 1f
        runCatching { dub?.setVolume(d, d) }
    }

    fun mute(on: Boolean) {
        muted = on
        volume()
    }

    fun shiftAudio(to: Int) {
        audioDelay = to
        syncDub(true)
    }

    fun useDub(uri: android.net.Uri, name: String) {
        dropDub()
        val next = MediaPlayer()
        dub = next
        dubUri = uri
        dubName = name
        next.setAudioAttributes(attributes)
        next.audioSessionId = player.sessionId
        next.setOnPreparedListener {
            dubReady = true
            volume()
            syncDub(true)
        }
        next.setOnErrorListener { _, _, _ ->
            dropDub()
            android.widget.Toast.makeText(context, Words.of(R.string.audio_bad), android.widget.Toast.LENGTH_SHORT).show()
            true
        }
        runCatching {
            next.setDataSource(context, uri)
            next.prepareAsync()
        }.onFailure { dropDub() }
    }

    fun dropDub() {
        dub?.release()
        dub = null
        dubUri = null
        dubName = null
        dubReady = false
        volume()
    }

    /** Keeps imported audio beside the picture. [jump] re-seeks; otherwise only real drift does. */
    private fun syncDub(jump: Boolean = false) {
        val d = dub ?: return
        if (!dubReady) return
        runCatching {
            val at = position - audioDelay
            val inside = at >= 0 && at < d.duration
            val rate = if (boosted) app.avefiles.data.Options.holdSpeed else speed
            if (inside && (jump || kotlin.math.abs(d.currentPosition - at) > 300)) d.seekTo(at.toLong(), MediaPlayer.SEEK_CLOSEST)
            if (inside && playing && !ended) {
                if (!d.isPlaying || d.playbackParams.speed != rate) {
                    d.playbackParams = d.playbackParams.setSpeed(rate)
                    d.start()
                }
            } else if (d.isPlaying) d.pause()
        }
    }

    fun chooseFrame(value: Frame) {
        frame = value
        resetPosition()
        store.prefs.edit { putInt("frame", value.ordinal) }
    }

    fun resetPosition() {
        zoom = 1f
        panX = 0f
        panY = 0f
    }

    fun chooseAutoNext(value: Boolean) {
        autoNext = value
        store.prefs.edit { putBoolean("auto_next", value) }
    }

    fun play() {
        wanted = true
        val m = media ?: return
        if (!ready || audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        if (ended) {
            ended = false
            m.seekTo(0L, MediaPlayer.SEEK_CLOSEST)
        }
        runCatching { m.playbackParams = m.playbackParams.setSpeed(if (boosted) app.avefiles.data.Options.holdSpeed else speed) }
        m.start()
        playing = true
        syncDub(true)
        publish()
    }

    fun pause() {
        wanted = false
        if (ready && playing) runCatching { media?.pause() }
        playing = false
        syncDub()
        remember()
        publish()
    }

    fun toggle() = if (playing) pause() else play()

    /** Paused only because the app locked; [resumeHeld] carries on after the unlock. */
    private var held = false

    fun hold() {
        if (playing) {
            held = true
            pause()
        }
    }

    fun resumeHeld() {
        if (held) {
            held = false
            play()
        }
    }

    fun seek(to: Int) {
        val m = media ?: return
        if (!ready) return
        val target = to.coerceIn(0, duration)
        position = target
        ended = false
        syncDub(true)
        if (seekingTo >= 0) {
            nextSeek = target
            return
        }
        seekingTo = target
        m.seekTo(target.toLong(), MediaPlayer.SEEK_CLOSEST)
    }

    fun seekBy(ms: Int) = seek(position + ms)

    fun changeSpeed(value: Float) {
        speed = value.coerceIn(0.25f, 3f)
        store.prefs.edit { putFloat("speed", speed) }
        if (playing) play()
    }

    /** The speed chosen in Settings for as long as a finger is held down. */
    fun boost(on: Boolean) {
        if (boosted == on) return
        boosted = on
        if (playing) play()
    }

    /** First call marks the start of a repeated section, the second its end, the third clears it. */
    fun markLoop() {
        when {
            loopStart < 0 -> loopStart = position
            loopEnd < 0 && position > loopStart + 500 -> loopEnd = position
            else -> {
                loopStart = -1
                loopEnd = -1
            }
        }
    }

    fun nextSleep() {
        sleepMinutes = when (sleepMinutes) { 0 -> 15; 15 -> 30; 30 -> 60; else -> 0 }
        main.removeCallbacks(sleep)
        if (sleepMinutes > 0) main.postDelayed(sleep, sleepMinutes * 60_000L)
    }

    /** Called a few times a second while the video is on screen. */
    fun tick() {
        val m = media ?: return
        if (!ready || ended) return
        val now = android.os.SystemClock.elapsedRealtime()
        val actual = runCatching { m.currentPosition }.getOrDefault(position)
        if (stall.stalled(actual, playing, now)) return heal()
        // Ten good seconds earn back the repair attempts.
        if (!playing) healthySince = now else if (repairs > 0 && now - healthySince > 10_000) repairs = 0
        if (seekingTo >= 0) return
        position = actual
        syncDub()
        if (loopEnd > 0 && position >= loopEnd) seek(loopStart)
        if (playing && now - saved > 5_000) {
            saved = now
            remember()
        }
    }

    /** Lets go of a surface only if it is still the one in use. */
    fun detach(old: Surface?) {
        if (surface === old) attach(null)
    }

    /*
     * One picture buffer lives through the in-app window and full screen, as it does for
     * Picture-in-Picture: the player never changes surface, so it has no reason to jump.
     */
    private var picture: android.graphics.SurfaceTexture? = null
    private var pictureOn: android.view.TextureView? = null
    private var pictureNext: android.view.TextureView? = null

    fun show(view: android.view.TextureView, fresh: android.graphics.SurfaceTexture) {
        val kept = picture
        when {
            kept == null -> { picture = fresh; pictureOn = view; attach(Surface(fresh)) }
            pictureOn == null -> take(view, kept)
            else -> pictureNext = view // The old view has not gone yet.
        }
    }

    private fun take(view: android.view.TextureView, kept: android.graphics.SurfaceTexture) {
        pictureOn = view
        if (view.surfaceTexture !== kept) view.setSurfaceTexture(kept)
        // A paused player has to be asked to draw again.
        if (ready && media?.isPlaying == false) seek(position)
    }

    /** True when the view may release its buffer. */
    fun hide(view: android.view.TextureView, buffer: android.graphics.SurfaceTexture): Boolean {
        if (pictureNext === view) pictureNext = null
        if (pictureOn === view) {
            pictureOn = null
            main.post { val next = pictureNext; val kept = picture; pictureNext = null; if (next != null && kept != null && pictureOn == null) take(next, kept) }
            // Nobody took it over: the app has gone to the background.
            main.postDelayed({ if (pictureOn == null) drop() }, 1500)
        }
        return buffer !== picture
    }

    private fun drop() {
        val kept = picture ?: return
        val old = surface
        picture = null
        attach(null)
        old?.release()
        kept.release()
    }

    fun attach(new: Surface?) {
        // Changing surface makes Android jump back to the last key frame, often many seconds.
        // So note the exact place first and return to it afterwards.
        val m = media
        val at = when {
            m == null || !ready -> -1
            seekingTo >= 0 -> position
            else -> runCatching { m.currentPosition }.getOrDefault(position)
        }
        surface = new
        runCatching { m?.setSurface(new) }
        // The seek also makes a paused video draw on its new surface.
        if (at >= 0 && (!ended || new != null)) seek(at)
    }

    private fun remember() {
        val entry = current ?: return
        if (ready && !ended) store.save(entry.path, position, duration)
    }

    private fun publish() {
        val entry = current ?: return
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, entry.name.substringBeforeLast('.'))
                .putLong(MediaMetadata.METADATA_KEY_DURATION, duration.toLong())
                .build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO,
                )
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, position.toLong(), if (playing) speed else 0f)
                .build(),
        )
        session.isActive = true
    }

    private var grabber: Pair<String, MediaMetadataRetriever>? = null
    private val grabbing = Any()

    /** A small still for the seek bar. Slow, so call it off the main thread. */
    fun still(path: String, at: Int): Bitmap? = synchronized(grabbing) {
        runCatching {
            val tool = grabber?.takeIf { it.first == path }?.second ?: MediaMetadataRetriever().also {
                grabber?.second?.release()
                grabber = null
                runCatching { it.setDataSource(path) }.onFailure { error -> it.release(); throw error }
                grabber = path to it
            }
            tool.getFrameAtTime(at * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                Bitmap.createScaledBitmap(it, 720, (720f * it.height / it.width).toInt().coerceAtLeast(1), true)
            }
        }.getOrNull()
    }

    /** Files deleted while open drop out of the queue. */
    /** Keeps the queue on videos that were renamed or moved, before they count as missing. */
    fun renamed(now: (FileEntry) -> FileEntry) {
        if (queue.isNotEmpty()) queue = queue.map(now)
    }

    fun dropMissing() {
        val now = current ?: return
        val left = queue.filter { File(it.path).isFile }
        if (left.size == queue.size) return
        if (left.isEmpty()) return close()
        val gone = !File(now.path).isFile
        val at = index
        queue = left
        index = if (gone) at.coerceAtMost(left.lastIndex) else left.indexOfFirst { it.path == now.path }
        if (gone) freshKeepingPause()
    }

    private fun release() {
        main.removeCallbacks(repair)
        main.removeCallbacks(moveOn)
        healthySince = android.os.SystemClock.elapsedRealtime()
        ready = false
        playing = false
        seekingTo = -1
        nextSeek = -1
        boosted = false
        audioTracks = emptyList()
        textTracks = emptyList()
        media?.release()
        media = null
        dub?.release()
        dub = null
        dubReady = false
    }

    fun close() {
        held = false
        remember()
        release()
        main.removeCallbacks(sleep)
        sleepMinutes = 0
        audio.abandonAudioFocusRequest(focus)
        session.isActive = false
        queue = emptyList()
        floating = false
        // The views still showing it let go by themselves.
        picture = null
        pictureOn = null
        pictureNext = null
        surface = null
        // Off the main thread: a still may be in the middle of being read.
        kotlin.concurrent.thread {
            synchronized(grabbing) {
                grabber?.second?.release()
                grabber = null
            }
        }
    }
}
