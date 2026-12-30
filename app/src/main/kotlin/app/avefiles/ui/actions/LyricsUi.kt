package app.avefiles.ui.actions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import app.avefiles.Words
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.screens.shortNumber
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
    val at = (lyrics.held ?: live).coerceAtLeast(0)
    // Plain over the player; artwork still shows faintly through.
    BoxWithConstraints(modifier.background(colors.background.copy(alpha = if (player.art == null) 1f else 0.9f))) {
        val rows = rememberLazyListState(at)
        LaunchedEffect(at, down, maxHeight) { if (still) rows.scrollToItem(at) else rows.animateScrollToItem(at) }
        LazyColumn(
            Modifier.fillMaxSize(),
            state = rows,
            reverseLayout = down,
            userScrollEnabled = false,
            contentPadding = PaddingValues(vertical = maxHeight * 0.38f),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(lines) { i, line ->
                val away = kotlin.math.abs(i - at)
                val speed = if (still) 0 else 350
                val shade by animateFloatAsState(when (away) { 0 -> 1f; 1 -> 0.5f; 2 -> 0.25f; else -> 0.1f }, tween(speed), label = "shade")
                val size by animateFloatAsState(if (away == 0) 1f else 0.74f, tween(speed), label = "size")
                Text(
                    line.text.ifEmpty { "\u2022  \u2022  \u2022" },
                    Modifier.fillMaxWidth().graphicsLayer { alpha = shade; scaleX = size; scaleY = size },
                    color = colors.onBackground,
                    fontSize = 27.sp,
                    lineHeight = 33.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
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
        ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                @Composable
                fun row(label: Int, icon: ImageVector, tint: Color = LocalContentColor.current, act: () -> Unit) =
                    Row(Modifier.fillMaxWidth().clickable(onClick = act).heightIn(min = 56.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = tint)
                        Text(stringResource(label), Modifier.padding(start = 20.dp), color = tint)
                    }
                Text(stringResource(R.string.lyrics), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineSmall)
                Text(player.title, Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                note?.let { Text(stringResource(it), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.primary) }
                val timed = Lyrics.timed(lyrics.lines)
                if (lyrics.lines.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        @Composable
                        fun RowScope.big(label: Int, icon: ImageVector, act: () -> Unit) =
                            FilledTonalButton(act, Modifier.weight(1f).heightIn(min = 64.dp), shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(8.dp)) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(icon, null)
                                    Text(stringResource(label), textAlign = TextAlign.Center)
                                }
                            }
                        big(if (Options.lyricsShow) R.string.lyrics_hide else R.string.lyrics_show, if (Options.lyricsShow) Glyphs.EyeOff else Glyphs.Eye) { Options.lyricsShow = !Options.lyricsShow; close() }
                        if (timed) big(if (lyrics.held == null) R.string.lyrics_hold else R.string.lyrics_follow, if (lyrics.held == null) Glyphs.Pause else Glyphs.Play) {
                            lyrics.held = if (lyrics.held == null) lyrics.lines.indexOfLast { it.at <= player.position } else null
                            close()
                        }
                    }
                    if (timed) Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.lyrics_timing), Modifier.weight(1f))
                        val half = Words.of(R.string.z_unit_seconds, shortNumber(0.5))
                        for ((sign, ms, label) in listOf(Triple("\u2212", -500, R.string.lyrics_earlier), Triple("+", 500, R.string.lyrics_later))) {
                            val said = stringResource(label)
                            OutlinedButton({ lyrics.shift(ms) }, Modifier.semantics { contentDescription = said }) { Text(sign + half) }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                }
                row(R.string.lyrics_add, Glyphs.Plus) { pick.launch(arrayOf("*/*")) }
                if (lyrics.lines.isNotEmpty()) {
                    row(R.string.lyrics_sync, Glyphs.History) { player.seek(0); lyrics.held = null; lyrics.syncing = 0 }
                    row(R.string.lyrics_save, Glyphs.Save) { note = if (lyrics.saveBeside()) R.string.lyrics_saved else R.string.lyrics_not_saved }
                    row(R.string.lyrics_delete, Glyphs.Trash, MaterialTheme.colorScheme.error) { lyrics.delete(); close() }
                }
            }
        }
    }
}
