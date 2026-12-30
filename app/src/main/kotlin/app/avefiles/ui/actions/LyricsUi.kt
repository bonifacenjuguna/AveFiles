package app.avefiles.ui.actions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.Player
import app.avefiles.R
import app.avefiles.core.LyricLine
import app.avefiles.core.Lyrics
import app.avefiles.data.Options
import app.avefiles.ui.theme.LocalReducedMotion
import kotlinx.coroutines.delay
import java.io.File

/** The words of one song, kept inside the app so the song itself is never changed. */
class SongLyrics(private val own: File, private val song: File) {
    var lines by mutableStateOf(read())
        private set
    var held by mutableStateOf<Int?>(null)
    /** The next line to stamp while syncing by tapping, or -1. */
    var syncing by mutableIntStateOf(-1)

    private val beside get() = File(song.parentFile, song.nameWithoutExtension + ".lrc")

    private fun read(): List<LyricLine> = runCatching {
        val file = if (own.isFile) own else beside
        if (file.isFile && file.length() < LIMIT) Lyrics.parse(file.readText()) else emptyList()
    }.getOrDefault(emptyList())

    fun keep(new: List<LyricLine>) {
        lines = new
        runCatching { own.parentFile?.mkdirs(); own.writeText(Lyrics.write(new)) }
    }

    /** An empty file of our own also hides a lyrics file lying beside the song. */
    fun delete() { keep(emptyList()); held = null; syncing = -1 }

    fun shift(ms: Int) = keep(lines.map { if (it.at < 0) it else it.copy(at = (it.at + ms).coerceAtLeast(0)) })

    fun tap(position: Int) {
        val i = syncing
        if (i !in lines.indices) return
        val new = lines.mapIndexed { n, line -> if (n == i) line.copy(at = position) else line }
        syncing = if (i == new.lastIndex) -1 else i + 1
        if (syncing < 0) keep(new) else lines = new
    }

    /** Never writes over a file that is already there. */
    fun saveBeside(): Boolean = runCatching { !beside.exists() && run { beside.writeText(Lyrics.write(lines)); true } }.getOrDefault(false)

    companion object { const val LIMIT = 512 * 1024 }
}

@Composable
fun rememberLyrics(path: String): SongLyrics {
    val context = LocalContext.current
    return remember(path) {
        val name = java.security.MessageDigest.getInstance("SHA-1").digest(path.toByteArray()).joinToString("") { "%02x".format(it) }
        SongLyrics(File(context.filesDir, "lyrics/$name.lrc"), File(path))
    }
}

/** Lies over the cover and takes no touches, so the gestures underneath keep working. */
@Composable
fun LyricsOverlay(lyrics: SongLyrics, player: Player, modifier: Modifier) {
    val lines = lyrics.lines
    if (lines.isEmpty() || !Options.lyricsShow || lyrics.syncing >= 0) return
    val now by produceState(player.position, player) { while (true) { value = player.position; delay(100) } }
    val timed = Lyrics.timed(lines)
    val live = if (timed) lines.indexOfLast { it.at <= now }
    else (now.toLong() * lines.size / player.duration.coerceAtLeast(1)).toInt().coerceAtMost(lines.lastIndex)
    val down = Options.lyricsDown
    val still = LocalReducedMotion.current
    val colors = MaterialTheme.colorScheme
    Box(modifier.background(colors.background.copy(alpha = 0.86f), RoundedCornerShape(28.dp)).padding(16.dp), Alignment.Center) {
        AnimatedContent(
            lyrics.held ?: live,
            transitionSpec = {
                val way = if (still) 0 else if (down) -1 else 1
                (slideInVertically(tween(450)) { way * it / 5 } + fadeIn(tween(450))) togetherWith
                    (slideOutVertically(tween(450)) { -way * it / 5 } + fadeOut(tween(250)))
            },
            label = "lyrics",
        ) { at ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (step in if (down) listOf(2, 1, 0, -1, -2) else listOf(-2, -1, 0, 1, 2)) {
                    val line = lines.getOrNull(at + step)
                    Text(
                        // A rest in the song shows as dots; past either end the space stays.
                        line?.text?.ifEmpty { "..." } ?: " ",
                        Modifier.fillMaxWidth(),
                        color = colors.onBackground.copy(alpha = when (step) { 0 -> 1f; -1, 1 -> 0.45f; else -> 0.18f }),
                        style = if (step == 0) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                        fontWeight = if (step == 0) FontWeight.Bold else null,
                        textAlign = TextAlign.Center,
                        maxLines = if (step == 0) 3 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsPanel(lyrics: SongLyrics, player: Player, open: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    var note by remember(open) { mutableStateOf<Int?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val found = runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                val buffer = ByteArray(SongLyrics.LIMIT)
                var size = 0
                while (size < buffer.size) { val n = input.read(buffer, size, buffer.size - size); if (n < 0) break; size += n }
                val wide = size > 1 && (buffer[0] == (-1).toByte() || buffer[0] == (-2).toByte())
                val text = String(buffer, 0, size, if (wide) Charsets.UTF_16 else Charsets.UTF_8)
                // A binary file picked by mistake has zero bytes.
                if ('\u0000' in text) emptyList() else Lyrics.parse(text)
            }
        }.getOrDefault(emptyList())
        if (found.isEmpty()) note = R.string.lyrics_bad
        else { lyrics.keep(found); lyrics.held = null; lyrics.syncing = -1; Options.lyricsShow = true; close() }
    }

    if (lyrics.syncing >= 0) {
        ModalBottomSheet({ lyrics.syncing = -1; lyrics.keep(lyrics.lines) }) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.lyrics_tap_hint))
                Text(lyrics.lines.getOrNull(lyrics.syncing)?.text.orEmpty(), Modifier.padding(24.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Button({ lyrics.tap(player.position) }, Modifier.fillMaxWidth().height(72.dp)) { Text(stringResource(R.string.lyrics_tap)) }
            }
        }
    } else if (open) {
        ModalBottomSheet(close) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                @Composable fun row(label: Int, act: () -> Unit) =
                    Text(stringResource(label), Modifier.fillMaxWidth().clickable(onClick = act).padding(horizontal = 24.dp, vertical = 16.dp))
                note?.let { Text(stringResource(it), Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.primary) }
                row(R.string.lyrics_add) { pick.launch(arrayOf("*/*")) }
                if (lyrics.lines.isNotEmpty()) {
                    row(if (Options.lyricsShow) R.string.lyrics_hide else R.string.lyrics_show) { Options.lyricsShow = !Options.lyricsShow; close() }
                    if (Lyrics.timed(lyrics.lines)) {
                        row(if (lyrics.held == null) R.string.lyrics_hold else R.string.lyrics_follow) {
                            lyrics.held = if (lyrics.held == null) lyrics.lines.indexOfLast { it.at <= player.position } else null
                            close()
                        }
                        row(R.string.lyrics_earlier) { lyrics.shift(-500) }
                        row(R.string.lyrics_later) { lyrics.shift(500) }
                    }
                    row(R.string.lyrics_sync) { player.seek(0); lyrics.held = null; lyrics.syncing = 0 }
                    row(R.string.lyrics_save) { note = if (lyrics.saveBeside()) R.string.lyrics_saved else R.string.lyrics_not_saved }
                    row(R.string.lyrics_delete) { lyrics.delete(); close() }
                }
            }
        }
    }
}
