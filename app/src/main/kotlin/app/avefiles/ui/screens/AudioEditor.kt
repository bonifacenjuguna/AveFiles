package app.avefiles.ui.screens

import app.avefiles.ui.FlatTab
import app.avefiles.Words
import app.avefiles.ui.IconAct
import app.avefiles.ui.WordButton

import app.avefiles.R
import androidx.compose.ui.res.stringResource
import app.avefiles.ui.RulerBar
import app.avefiles.ui.fastScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaScannerConnection
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.AveFilesViewModel
import app.avefiles.ui.icons.Glyphs
import java.io.File
import app.avefiles.core.OpJournal
import app.avefiles.core.SafeSave
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Accent = Color(0xFF3B82F6)
private val Quiet = Color(0xFF1C1C20)
private val Grey = Color(0xFF8A8A92)
private const val BARS = 160

private fun clock(ms: Long) = "%d:%02d.%d".format(app.avefiles.Words.locale(), ms / 60_000, ms / 1000 % 60, ms / 100 % 10)

@Composable
fun AudioEditorWindow(model: AveFilesViewModel, path: String) {
    var saving by remember { mutableStateOf(false) }
    val close = { if (!saving) model.audioEdit = null }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        AudioEditor(model, File(path), close) { saving = it }
    }
}

@Composable
private fun AudioEditor(model: AveFilesViewModel, file: File, close: () -> Unit, busy: (Boolean) -> Unit) {
    val context = LocalContext.current
    val cancelled = stringResource(R.string.cancelled)
    val cancelledNothing = stringResource(R.string.cancelled_nothing)
    val scope = rememberCoroutineScope()
    var length by remember { mutableStateOf<Long?>(null) }
    var broken by remember { mutableStateOf(false) }
    val peaks = remember { FloatArray(BARS) }
    var drawn by remember { mutableIntStateOf(0) }
    var start by remember { mutableLongStateOf(0L) }
    var end by remember { mutableLongStateOf(0L) }
    var at by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var fx by remember { mutableStateOf(Fx()) }
    val cancel = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var confirm by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("${file.nameWithoutExtension} (${app.avefiles.Words.of(app.avefiles.R.string.name_edited)})") }
    var type by remember { mutableStateOf("m4a") }
    var kbps by remember { mutableIntStateOf(if (startWith == "compress") 96 else 320) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var cover by remember { mutableStateOf<ByteArray?>(null) }
    var picking by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var original by remember { mutableStateOf<MediaPlayer?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    val drafts = remember { context.getSharedPreferences("audio_drafts", android.content.Context.MODE_PRIVATE) }
    DisposableEffect(file) {
        model.player.pause()
        onDispose { if (player !== original) player?.release(); original?.release() }
    }
    LaunchedEffect(file) {
        val ms = withContext(Dispatchers.IO) {
            runCatching {
                val reader = MediaMetadataRetriever()
                try {
                    reader.setDataSource(file.path)
                    title = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
                    artist = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
                    album = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
                    cover = reader.embeddedPicture
                    reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()
                } finally {
                    reader.release()
                }
            }.getOrNull()
        }
        val ready = withContext(Dispatchers.IO) {
            runCatching { MediaPlayer().apply { setDataSource(file.path); prepare() } }.getOrNull()
        }
        if (ms == null || ms <= 0 || ready == null) {
            ready?.release()
            broken = true
            return@LaunchedEffect
        }
        player = ready
        original = ready
        end = ms
        length = ms
        if (startWith == "ringtone") { fx = Fx(normalize = true, fadeIn = 1f, fadeOut = 2f); end = minOf(ms, 30_000L) }
        else if (startWith in listOf("compress", "export", "tags")) exporting = true
        // Put back the trim and effects from an edit that was never saved.
        if (startWith.isEmpty()) drafts.getString(file.path, null)?.split(',')?.let { d ->
            runCatching {
                val kept = Fx(
                    d[2].toFloat(), d[3].toFloat(), d[4].toFloat(), d[5].toFloat(), d[6].toFloat(), d[7].toFloat(), d[8].toFloat(),
                    d[9].toBoolean(), d[10].toBoolean(), d[11].toBoolean(), d[12].toBoolean(), d[13].toBoolean(),
                )
                val from = d[0].toLong()
                val to = d[1].toLong()
                if (from >= 0 && to <= ms && from < to) {
                    fx = kept
                    start = from
                    end = to
                    at = from
                    message = Words.of(R.string.m_11_your_last_unsaved_edit_is_back)
                }
            }
        }
        when (startWith) {
            "slowed" -> fx = Fx(speed = 0.85f, echo = 0.35f, bass = 3f)
            "nightcore" -> fx = Fx(speed = 1.25f, treble = 2f)
            "bass" -> fx = Fx(bass = 9f)
            "karaoke" -> fx = Fx(karaoke = true)
            "8d" -> fx = Fx(spin = true, echo = 0.15f)
        }
        startWith = ""
        // The waveform fills in as the song is read.
        withContext(Dispatchers.IO) {
            var seen = 0
            runCatching {
                decodeAudio(file, 0L, ms * 1000, { !isActive }) { samples, _, _, timeUs ->
                    val i = (timeUs * BARS / (ms * 1000)).toInt().coerceIn(0, BARS - 1)
                    var top = 0
                    for (n in samples.indices step 8) top = maxOf(top, abs(samples[n].toInt()))
                    peaks[i] = maxOf(peaks[i], top / 32768f)
                    if (i > seen) { seen = i; drawn = i }
                }
            }
            drawn = BARS
        }
    }
    LaunchedEffect(length, start, end, fx) {
        val total = length ?: return@LaunchedEffect
        delay(300)
        drafts.edit().apply {
            if (start == 0L && end == total && fx == Fx()) remove(file.path)
            else putString(
                file.path,
                with(fx) { listOf(start, end, volume, fadeIn, fadeOut, speed, bass, treble, echo, karaoke, spin, mono, reverse, normalize).joinToString(",") },
            )
        }.apply()
    }
    LaunchedEffect(playing) {
        val media = player ?: return@LaunchedEffect
        while (playing) {
            val rendered = media !== original
            val passed = (media.currentPosition * if (rendered) fx.speed else 1f).toLong()
            at = if (!rendered) passed else if (fx.reverse) end - passed else start + passed
            if (!media.isPlaying || (!rendered && at >= end)) {
                if (media.isPlaying) media.pause()
                playing = false
                at = start
            }
            delay(30)
        }
    }
    fun stop() {
        player?.takeIf { it.isPlaying }?.pause()
        playing = false
    }
    fun begin(media: MediaPlayer, from: Long) {
        player?.takeIf { it !== original && it !== media }?.release()
        player = media
        media.seekTo(from, MediaPlayer.SEEK_CLOSEST)
        media.start()
        playing = true
    }
    fun toggle() {
        if (playing) return stop()
        model.player.pause()
        val source = original ?: return
        if (fx == Fx()) return begin(source, if (at < start || at >= end - 100) start else at)
        // Effects are rendered first, so what you hear is what gets saved.
        cancel.set(false)
        progress = 0f
        busy(true)
        scope.launch {
            // Normalize needs the loudest point of the whole song.
            while (fx.normalize && drawn < BARS && !cancel.get()) delay(100)
            val made = withContext(Dispatchers.IO) {
                exportAudio(file, start * 1000, end * 1000, fx, peaks.max(), File(context.cacheDir, "preview.m4a"), stop = cancel::get) { progress = it }
            }
            progress = null
            busy(false)
            val media = made?.let { runCatching { MediaPlayer().apply { setDataSource(it.path); prepare() } }.getOrNull() }
            if (media == null) message = if (cancel.get()) cancelled else Words.of(R.string.m_12_could_not_preview) else begin(media, 0L)
        }
    }
    fun set(next: Fx) { if (progress == null) { stop(); fx = next; at = start } }
    fun trim(from: Long, to: Long) {
        val total = length ?: return
        stop()
        start = from.coerceIn(0L, (to - 500).coerceAtLeast(0L))
        end = to.coerceIn(start + 500, maxOf(total, start + 500))
        at = start
    }

    /** Runs [act] once the whole song has been read; a partial waveform would give wrong answers. */
    fun heard(act: () -> Unit) {
        if (drawn >= BARS) act() else scope.launch {
            while (drawn < BARS) delay(100)
            act()
        }
    }

    var notify by remember { mutableStateOf(false) }
    app.avefiles.AskToNotify(notify)

    fun save() {
        exporting = false
        cancel.set(false)
        progress = 0f
        busy(true)
        notify = true
        val id = app.avefiles.Jobs.begin(context, R.string.m_29_saving, media = true) { cancel.set(true) }
        scope.launch {
            var full = false
            while (fx.normalize && drawn < BARS && !cancel.get()) delay(100)
            val saved = withContext(Dispatchers.IO) {
                // A card pulled while saving throws; that is a failed save, not a crash.
                runCatching {
                    val clean = name.replace('/', '_').ifBlank { Words.of(R.string.w_untitled) }
                    val folder = file.parentFile!!
                    val seconds = (end - start) / 1000.0 / fx.speed
                    val perSecond = if (type == "m4a" || type == "mp3") kbps * 125 else 176_400
                    if (folder.usableSpace < seconds * perSecond * 1.1) {
                        full = true
                        null
                    } else SafeSave.publish(folder, "$clean - AveFiles.$type", OpJournal(File(context.filesDir, "operations"))) { part ->
                        val made = exportAudio(file, start * 1000, end * 1000, fx, peaks.max(), part, clean, type, kbps, cancel::get) { progress = it; app.avefiles.Jobs.progress(id, it) }
                        made?.also {
                            val tags = Tags(title, artist, album, cover)
                            runCatching { if (type == "m4a") writeTags(it, tags) else if (type == "mp3") tagMp3(it, tags) }
                        } != null
                    }
                }.getOrNull()
            }
            app.avefiles.Jobs.end(id, if (cancel.get()) null else saved != null)
            progress = null
            busy(false)
            if (saved == null) message = if (full) Words.of(R.string.m_13_not_enough_free_space) else if (cancel.get()) cancelledNothing else Words.of(R.string.m_14_could_not_save_this_song) else {
                drafts.edit().remove(file.path).apply()
                addRecent(context, "audio", saved.path)
                MediaScannerConnection.scanFile(context, arrayOf(saved.path), null, null)
                model.refresh()
                message = Words.of(R.string.m_15_saved_as, saved.name)
            }
        }.invokeOnCompletion { app.avefiles.Jobs.end(id, null) }
    }
    if (picking) Photos({ picking = false }, many = false) { files ->
        picking = false
        scope.launch { withContext(Dispatchers.IO) { coverBytes(files.first()) }?.let { cover = it } ?: run { message = Words.of(R.string.m_16_could_not_read_that_picture) } }
    }
    if (confirm && progress != null) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.ui_stop_working)) },
        text = { Text(stringResource(R.string.ui_the_unfinished_file_will_be_removed)) },
        confirmButton = { IconAct({ cancel.set(true); confirm = false }, label = stringResource(R.string.ed_stop)) },
        dismissButton = { IconAct({ confirm = false }, label = stringResource(R.string.ed_keep_going)) },
    )
    if (exporting) AlertDialog(
        onDismissRequest = { exporting = false },
        title = { Text(stringResource(R.string.ui_save_a_copy)) },
        confirmButton = { IconAct({ save() }, label = stringResource(R.string.ed_save)) },
        dismissButton = { IconAct({ exporting = false }, label = stringResource(R.string.ed_cancel)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.ui_file_name)) }, singleLine = true)
                Chips { listOfNotNull("m4a", "mp3".takeIf { Mp3.ready }, "flac", "wav").forEach { FlatTab(type == it, { type = it }, { Text(it.uppercase()) }) } }
                val seconds = (end - start) / 1000f / fx.speed
                if (type == "m4a" || type == "mp3") {
                    Chips { listOf(64, 96, 128, 192, 256, 320).forEach { FlatTab(kbps == it, { kbps = it }, { Text(app.avefiles.Words.of(app.avefiles.R.string.z_unit_kbps, it.toString())) }) } }
                    Text(Words.of(R.string.x_about_mb, "%.1f".format(app.avefiles.Words.locale(), seconds * kbps / 8000)))
                    OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.ui_title)) }, singleLine = true)
                    OutlinedTextField(artist, { artist = it }, label = { Text(stringResource(R.string.ui_artist)) }, singleLine = true)
                    OutlinedTextField(album, { album = it }, label = { Text(stringResource(R.string.ui_album)) }, singleLine = true)
                    val art = remember(cover) { cover?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
                    art?.let { Image(it, stringResource(R.string.s_104_cover_art), Modifier.padding(top = 8.dp).size(96.dp)) }
                    Row {
                        IconAct({ picking = true }, label = stringResource(R.string.ed_choose_cover))
                        if (cover != null) IconAct({ cover = null }, label = stringResource(R.string.s_105_remove))
                    }
                } else Text(stringResource(R.string.ui_lossless_larger_file_tags_and_cover_are))
            }
        },
    )

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            WordButton({ if (progress != null) confirm = true else close() }, Glyphs.Close, stringResource(R.string.ed_close), tint = Color.White)
            Text(stringResource(R.string.ui_audio_editor), Modifier.weight(1f).padding(start = 8.dp), color = Color.White, style = MaterialTheme.typography.titleLarge)
            ExportButton(enabled = length != null, label = if (progress != null) stringResource(R.string.s_22_cancel) else stringResource(R.string.s_106_export)) {
                if (progress != null) confirm = true else { stop(); message = null; exporting = true }
            }
        }
        val total = length
        if (total == null) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                if (broken) Text(stringResource(R.string.ui_this_file_cannot_be_edited), color = Color.White) else CircularProgressIndicator(color = Accent)
            }
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(file.name, Modifier.padding(vertical = 12.dp), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Canvas(
                Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(16.dp)).background(Quiet).padding(horizontal = 12.dp)
                    .pointerInput(total) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            fun time(x: Float) = (x / size.width * total).toLong().coerceIn(0L, total)
                            val toStart = abs(down.position.x - start.toFloat() / total * size.width)
                            val toEnd = abs(down.position.x - end.toFloat() / total * size.width)
                            val reach = 28.dp.toPx()
                            val which = if (toStart <= reach && toStart <= toEnd) 0 else if (toEnd <= reach) 1 else -1
                            if (which == -1) {
                                // A tap away from the handles moves the playhead.
                                at = time(down.position.x).coerceIn(start, end)
                                if (playing) { if (player === original) player?.seekTo(at, MediaPlayer.SEEK_CLOSEST) else stop() }
                            }
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                change.consume()
                                if (which == 0) trim(time(change.position.x), end)
                                if (which == 1) trim(start, time(change.position.x))
                            }
                        }
                    },
            ) {
                val step = size.width / BARS
                val from = start.toFloat() / total * size.width
                val to = end.toFloat() / total * size.width
                for (i in 0 until BARS) {
                    val x = i * step + step / 2
                    val high = (if (i <= drawn) peaks[i.coerceAtMost(BARS - 1)] else 0f) * size.height * 0.8f + 2.dp.toPx()
                    drawLine(
                        if (x in from..to) Accent else Color(0xFF4A4A52),
                        Offset(x, (size.height - high) / 2), Offset(x, (size.height + high) / 2), step * 0.6f,
                    )
                }
                for (x in listOf(from, to)) {
                    drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                    drawRoundRect(Color.White, Offset(x - 6.dp.toPx(), size.height / 2 - 18.dp.toPx()), Size(12.dp.toPx(), 36.dp.toPx()), CornerRadius(6.dp.toPx()))
                }
                val head = at.toFloat() / total * size.width
                drawLine(Color(0xFFFFD60A), Offset(head, 0f), Offset(head, size.height), 2.dp.toPx())
            }
            Text(Words.of(R.string.x_keeping, clock(end - start), clock(total), clock(((end - start) / fx.speed).toLong())), Modifier.padding(top = 8.dp), color = Grey)
            Box(
                Modifier.padding(vertical = 12.dp).size(54.dp).clip(CircleShape).background(Accent).clickable(enabled = progress == null) { toggle() },
                Alignment.Center,
            ) { Icon(if (playing) Glyphs.Pause else Glyphs.Play, if (playing) stringResource(R.string.ed_pause) else stringResource(R.string.ed_play), Modifier.size(22.dp), tint = Color.White) }
            progress?.let {
                LinearProgressIndicator({ it }, Modifier.fillMaxWidth(), color = Accent)
                Text(stringResource(R.string.ui_working), color = Grey)
                IconAct({ confirm = true }, label = stringResource(R.string.ed_cancel))
            }
            message?.let { Text(it, color = Color.White) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 150.dp), verticalArrangement = Arrangement.Center) {
            when (tab) {
                0 -> {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Nudge(stringResource(R.string.s_107_start), start, { trim(start - 100, end) }) { trim(start + 100, end) }
                        Nudge(stringResource(R.string.s_108_end), end, { trim(start, end - 100) }) { trim(start, end + 100) }
                    }
                    Chips {
                        Chip(stringResource(R.string.ed_cut_silence), Glyphs.Scissors) {
                            heard {
                                val loud = peaks.indices.filter { peaks[it] > 0.03f }
                                if (loud.isNotEmpty()) trim(total * loud.first() / BARS, total * (loud.last() + 1) / BARS)
                            }
                        }
                        Chip(stringResource(R.string.ed_loudest_30s), Glyphs.Sparkles) {
                            heard {
                                val wide = (30_000L * BARS / total).toInt().coerceIn(1, BARS)
                                val best = (0..BARS - wide).maxBy { i -> (i until i + wide).sumOf { peaks[it].toDouble() } }
                                val from = total * best / BARS
                                trim(0, total); trim(from, from + 30_000)
                            }
                        }
                        Chip(stringResource(R.string.ed_start_here), Glyphs.PlayLine) { trim(at, end) }
                        Chip(stringResource(R.string.ed_end_here), Glyphs.NextLine) { trim(start, at) }
                        Chip(stringResource(R.string.ed_whole_song), Glyphs.Repeat) { trim(0, total) }
                        Chip(stringResource(R.string.ed_cover_art), Glyphs.PhotoStudio, cover != null) { picking = true }
                    }
                }
                1 -> Chips {
                    val base = Fx()
                    Chip(stringResource(R.string.ed_original), Glyphs.Undo, fx == base) { set(base) }
                    listOf(
                        stringResource(R.string.ed_slowed_echo) to base.copy(speed = 0.85f, echo = 0.35f, bass = 3f),
                        stringResource(R.string.ed_nightcore) to base.copy(speed = 1.25f, treble = 2f),
                        stringResource(R.string.ed_bass_boost) to base.copy(bass = 9f),
                        stringResource(R.string.ed_8d) to base.copy(spin = true, echo = 0.15f),
                        stringResource(R.string.ed_karaoke) to base.copy(karaoke = true),
                        stringResource(R.string.ed_ringtone) to base.copy(normalize = true, fadeIn = 1f, fadeOut = 2f),
                    ).forEach { (name, preset) -> Chip(name, Glyphs.Wand, fx == preset) { set(preset) } }
                }
                2 -> {
                    Level(stringResource(R.string.s_109_volume), fx.volume, 0.1f..2f) { set(fx.copy(volume = it)) }
                    Level(stringResource(R.string.ed_fade_in_value, fx.fadeIn), fx.fadeIn, 0f..10f) { set(fx.copy(fadeIn = it)) }
                    Level(stringResource(R.string.ed_fade_out_value, fx.fadeOut), fx.fadeOut, 0f..10f) { set(fx.copy(fadeOut = it)) }
                }
                3 -> {
                    Level(stringResource(R.string.ed_speed_pitch_value, fx.speed), fx.speed, 0.5f..2f) { set(fx.copy(speed = it)) }
                    Level(stringResource(R.string.ed_bass_value, fx.bass.toInt()), fx.bass, -12f..12f) { set(fx.copy(bass = it)) }
                    Level(stringResource(R.string.ed_treble_value, fx.treble.toInt()), fx.treble, -12f..12f) { set(fx.copy(treble = it)) }
                }
                else -> {
                    Level(stringResource(R.string.s_110_echo), fx.echo, 0f..0.8f) { set(fx.copy(echo = it)) }
                    Chips {
                        Chip(stringResource(R.string.ed_reduce_vocals), Glyphs.Audio, fx.karaoke) { set(fx.copy(karaoke = !fx.karaoke)) }
                        Chip(stringResource(R.string.ed_8d_spin), Glyphs.Rotate, fx.spin) { set(fx.copy(spin = !fx.spin)) }
                        Chip(stringResource(R.string.ed_reverse), Glyphs.Previous, fx.reverse) { set(fx.copy(reverse = !fx.reverse)) }
                        Chip(stringResource(R.string.ed_max_loudness), Glyphs.Volume, fx.normalize) { set(fx.copy(normalize = !fx.normalize)) }
                        Chip(stringResource(R.string.ed_mono), Glyphs.Flip, fx.mono) { set(fx.copy(mono = !fx.mono)) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.SpaceEvenly) {
            listOf(Words.of(R.string.w_trim) to Glyphs.Scissors, Words.of(R.string.w_presets) to Glyphs.Wand, Words.of(R.string.w_volume) to Glyphs.Volume, Words.of(R.string.w_tune) to Glyphs.Sliders, Words.of(R.string.w_effects) to Glyphs.Sparkles)
                .forEachIndexed { i, (name, icon) ->
                    val ink = if (tab == i) Accent else Color.White
                    Column(Modifier.clickable { tab = i }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, null, Modifier.size(22.dp), tint = ink)
                        Text(name, color = ink, style = MaterialTheme.typography.labelSmall)
                    }
                }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable RowScope.() -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { content() }
}

@Composable
private fun Chip(label: String, icon: ImageVector, on: Boolean = false, tap: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(if (on) Accent else Quiet).clickable(onClick = tap).padding(14.dp, 9.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = Color.White)
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

/** A time with fine steps of a tenth of a second on either side. */
@Composable
private fun Nudge(label: String, ms: Long, less: () -> Unit, more: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Grey, style = MaterialTheme.typography.labelMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(less) { Text("−", color = Color.White, fontSize = 22.sp) }
            Text(clock(ms), color = Color.White, style = MaterialTheme.typography.titleMedium)
            IconButton(more) { Text("+", color = Color.White, fontSize = 22.sp) }
        }
    }
}

@Composable
private fun Level(label: String, value: Float, range: ClosedFloatingPointRange<Float>, change: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(96.dp), color = Color.White, style = MaterialTheme.typography.labelMedium)
        RulerBar(value, change, Modifier.weight(1f), range, ink = Color.White)
    }
}

/** Every song on the phone, newest first, with a search box. */
@Composable
internal fun Songs(close: () -> Unit, video: Boolean = false, pick: (String) -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val paths by produceState<List<String>?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                val column = MediaStore.Audio.Media.DATA
                context.contentResolver.query(if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(column), null, null, "date_modified DESC")?.use {
                    buildList { while (it.moveToNext()) it.getString(0)?.let(::add) }
                }
            }.getOrNull().orEmpty()
        }
    }
    var browsing by remember { mutableStateOf(false) }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                val sifted = siftBar(
                    if (video) stringResource(R.string.ed_choose_a_video) else stringResource(R.string.ed_choose_a_song),
                    paths.orEmpty(), Glyphs.Back, close,
                ) { browsing = true }
                // A pasted address is read for the name at its end. Near misses only when nothing matches.
                val typed = query.trim().trimEnd('/').substringAfterLast('/')
                val shown = sifted.filter { app.avefiles.core.Letters.contains(File(it).name, typed) }
                    .ifEmpty { sifted.filter { app.avefiles.core.Fuzzy.close(typed, File(it).name) } }
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text(stringResource(R.string.ui_search)) }, leadingIcon = { Icon(Glyphs.Search, null) }, singleLine = true, shape = CircleShape,
                )
                if (paths != null && shown.isEmpty()) Text(stringResource(R.string.ui_nothing_found), Modifier.padding(20.dp))
                val scroll = rememberLazyListState()
                LazyColumn(Modifier.fastScroll(scroll), state = scroll) {
                    items(shown, key = { it }) { path ->
                        Row(
                            Modifier.fillMaxWidth().clickable { pick(path) }.padding(horizontal = 20.dp, vertical = 14.dp),
                            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                        ) {
                            Icon(if (video) Glyphs.Video else Glyphs.Audio, null, tint = MaterialTheme.colorScheme.primary)
                            Text(File(path).name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                        }
                    }
                }
            }
        }
    }
    if (browsing) FilePicker(
        if (video) stringResource(R.string.ed_choose_a_video) else stringResource(R.string.ed_choose_a_song), false,
        { app.avefiles.core.FileKinds.of(it.name) == if (video) app.avefiles.core.FileKind.VIDEO else app.avefiles.core.FileKind.AUDIO },
        { browsing = false },
    ) { found ->
        browsing = false
        found.firstOrNull()?.let { pick(it.path) }
    }
}
