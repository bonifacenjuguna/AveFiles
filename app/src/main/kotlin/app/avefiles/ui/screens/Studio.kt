package app.avefiles.ui.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import app.avefiles.data.shareFiles

import app.avefiles.Words
import app.avefiles.ui.Fit
import app.avefiles.ui.IconAct
import app.avefiles.ui.WordButton
import androidx.compose.ui.res.stringResource
import app.avefiles.R

import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import app.avefiles.core.FileEntry
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.ui.icons.Glyphs
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** What a shortcut asks the editor to do as soon as it opens. */
internal var startWith = ""

internal fun addRecent(context: Context, kind: String, path: String) {
    val store = context.getSharedPreferences("studio", 0)
    store.edit().putStringSet(kind, store.getStringSet(kind, emptySet()).orEmpty() + path).apply()
}

/** Takes entries off the list only. The files themselves stay. */
private fun forget(context: Context, kind: String, path: String?) {
    val store = context.getSharedPreferences("studio", 0)
    val left = if (path == null) emptySet() else store.getStringSet(kind, emptySet()).orEmpty() - path
    store.edit().putStringSet(kind, left).apply()
}

private fun size(bytes: Long): String {
    val locale = app.avefiles.Words.locale()
    val ru = locale.language == "ru"
    return if (bytes < 1_000_000) "${bytes / 1000} ${if (ru) "КБ" else "KB"}" else "%.1f %s".format(locale, bytes / 1e6, if (ru) "МБ" else "MB")
}

@Composable
internal fun Studio(kind: String, title: String, shortcuts: List<Pair<String, String>>, close: () -> Unit, open: (String?) -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var changes by remember { mutableIntStateOf(0) }
    var clearing by remember { mutableStateOf(false) }
    var order by remember { mutableIntStateOf(0) } // newest, largest, name
    var about by remember { mutableStateOf<File?>(null) }
    changes // Read so the list redraws after a removal.
    val files = context.getSharedPreferences("studio", 0).getStringSet(kind, emptySet()).orEmpty().map { File(it) }.filter { it.exists() }
        .let { all -> when (order) { 1 -> all.sortedByDescending { it.length() }; 2 -> all.sortedWith(compareBy(app.avefiles.core.Letters.order) { it.name }); else -> all.sortedByDescending { it.lastModified() } } }
    // Tools that change many pictures at once keep no history, so they explain themselves instead.
    val steps = when (kind) {
        "resize" -> listOf(Words.of(R.string.m_19_pick_one_photo_or_many), Words.of(R.string.m_20_choose_a_size_format_and_quali), Words.of(R.string.m_21_save_new_copies))
        "pdf" -> listOf(Words.of(R.string.m_22_pick_photos_in_page_order), Words.of(R.string.m_23_choose_how_the_pages_look), Words.of(R.string.m_24_save_them_as_one_pdf))
        "clean" -> listOf(Words.of(R.string.m_25_pick_the_photos_to_share), Words.of(R.string.m_26_location_and_camera_details_ar), Words.of(R.string.m_27_send_the_clean_copies))
        else -> emptyList()
    }
    fun start(path: String?, action: String = "") { startWith = action; open(path) }

    @Composable
    fun More(file: File) = Box {
        var shown by remember { mutableStateOf(false) }
        Text("⋮", Modifier.clip(CircleShape).clickable { shown = true }.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.titleLarge)
        DropdownMenu(shown, { shown = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.ui_open)) }, { shown = false; start(file.path) })
            DropdownMenuItem({ Text(stringResource(R.string.ui_share)) }, { shown = false; shareFiles(context, listOf(file.path)) })
            DropdownMenuItem({ Text(stringResource(R.string.ui_details)) }, { shown = false; about = file })
            DropdownMenuItem({ Text(stringResource(R.string.ui_remove_from_history)) }, { shown = false; forget(context, kind, file.path); changes++ })
        }
    }

    @Composable
    fun Picture(file: File, shape: Modifier) =
        Thumb(FileEntry(file.name, file.path, false, file.length(), file.lastModified(), null), shape)

    fun facts(file: File) = "${size(file.length())} · ${app.avefiles.Words.ago(file.lastModified())}"

    if (clearing) AlertDialog(
        onDismissRequest = { clearing = false },
        title = { Text(stringResource(R.string.ui_clear_all_history)) },
        text = { Text(stringResource(R.string.ui_your_saved_files_stay_on_the_phone)) },
        confirmButton = { IconAct({ forget(context, kind, null); clearing = false; changes++ }, Modifier.width(120.dp), label = stringResource(R.string.s_18_clear), danger = true) },
        dismissButton = { IconAct({ clearing = false }, Modifier.width(120.dp), label = stringResource(R.string.s_22_cancel)) },
    )
    about?.let { file ->
        AlertDialog({ about = null }, { app.avefiles.ui.IconAct({ about = null }, label = stringResource(R.string.ui_close)) }, title = { Text(file.name) },
            text = { Text("${facts(file)}\n${file.extension.uppercase()}\n${file.parent}") })
    }
    if (kind == "clean") {
        Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize()) {
                Page(title, close, Words.of(R.string.m_82_share_photos_without_the_priva), below = 24, actions = {
                    Circle(Glyphs.Plus, stringResource(R.string.ui_import), size = 64) { startWith = ""; open(null) }
                }) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 12.dp)) {
                        steps.zip(listOf(Glyphs.Image, Glyphs.EyeOff, Glyphs.Share)).forEach { (step, icon) ->
                            FlatRow({ Mark(icon) }, step, null)
                        }
                    }
                }
            }
        }
        return
    }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            LazyVerticalGrid(Fit(if (kind == "photo") 3 else 1, if (kind == "photo") 140.dp else 360.dp), Modifier.safeDrawingPadding()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            WordButton(close, Glyphs.Back, stringResource(R.string.s_0_back))
                            Spacer(Modifier.weight(1f))
                            if (files.isNotEmpty()) Box {
                                var shown by remember { mutableStateOf(false) }
                                Text("⋮", Modifier.clip(CircleShape).clickable { shown = true }.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.headlineSmall)
                                DropdownMenu(shown, { shown = false }) {
                                    listOf(Words.of(R.string.m_75_newest_first), Words.of(R.string.m_76_largest_first), Words.of(R.string.m_77_by_name)).forEachIndexed { n, label ->
                                        DropdownMenuItem({ Text(label) }, { order = n; shown = false }, trailingIcon = { if (order == n) Icon(Glyphs.Check, null) })
                                    }
                                    DropdownMenuItem({ Text(stringResource(R.string.ui_clear_history)) }, { shown = false; clearing = true })
                                }
                            }
                        }
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Text(title, style = MaterialTheme.typography.headlineMedium)
                            Text(when (kind) {
                                "photo" -> Words.of(R.string.m_78_your_gallery_of_edits, files.size)
                                "video" -> Words.of(R.string.m_79_cut_layer_and_export)
                                "audio" -> Words.of(R.string.c_tracks, files.size)
                                "resize" -> Words.of(R.string.m_80_smaller_files_any_format)
                                "pdf" -> Words.of(R.string.m_81_photos_into_a_tidy_document)
                                else -> Words.of(R.string.m_82_share_photos_without_the_priva)
                            }, color = colors.primary)
                        }
                        // Photo and audio: one row of the app's black and white circles, no blocks.
                        if (kind == "photo" || kind == "audio") Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp)) {
                            @Composable
                            fun RowScope.act(name: String, icon: androidx.compose.ui.graphics.vector.ImageVector, main: Boolean, click: () -> Unit) =
                                Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                    Circle(icon, name, on = main, size = 60, click = click)
                                    Text(name, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                }
                            act(stringResource(R.string.ui_import), Glyphs.Plus, true) { start(null) }
                            shortcuts.forEach { (name, action) -> act(name, toolIcon(action), false) { start(null, action) } }
                        } else Button({ startWith = ""; open(null) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).height(52.dp)) {
                            Icon(Glyphs.Plus, null)
                            Text(stringResource(R.string.ui_import), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                        }
                        steps.forEachIndexed { n, step ->
                            Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Box(Modifier.size(34.dp).background(colors.primary, CircleShape), androidx.compose.ui.Alignment.Center) { Text("${n + 1}", color = colors.onPrimary) }
                                Text(step, Modifier.padding(start = 14.dp))
                            }
                        }
                        if (steps.isEmpty()) Text(if (files.isEmpty()) stringResource(R.string.s_145_nothing_yet_what_you_save_show) else if (kind == "video") stringResource(R.string.s_146_your_videos) else stringResource(R.string.s_147_recent_work),
                            Modifier.padding(20.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (steps.isEmpty()) itemsIndexed(files, key = { _, f -> f.path }) { n, file ->
                    when {
                        kind == "photo" -> Box(Modifier.aspectRatio(1f).padding(2.dp).clip(RoundedCornerShape(12.dp)).clickable { start(file.path) }) {
                            Picture(file, Modifier.fillMaxSize())
                            Box(Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(4.dp).background(Color(0x99000000), CircleShape)) {
                                CompositionLocalProvider(LocalContentColor provides Color.White) { More(file) }
                            }
                        }
                        // The first video gets a wide poster; the rest are a compact list.
                        kind == "video" && n == 0 -> Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).clickable { start(file.path) }) {
                            Picture(file, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp)))
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).padding(top = 8.dp)) {
                                    Text(file.name, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                                    Text(facts(file), style = MaterialTheme.typography.labelMedium)
                                }
                                More(file)
                            }
                        }
                        else -> Row(Modifier.clickable { start(file.path) }.padding(start = 20.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Picture(file, if (kind == "video") Modifier.size(112.dp, 64.dp).clip(RoundedCornerShape(12.dp)) else Modifier.size(56.dp).clip(CircleShape))
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(file.name, maxLines = 1)
                                Text(facts(file), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            }
                            More(file)
                        }
                    }
                }
            }
        }
    }
}

private fun toolIcon(action: String) = when (action) {
    "compress" -> Glyphs.Resize
    "export" -> Glyphs.Download
    "tags", "text" -> Glyphs.Type
    "ringtone" -> Glyphs.Volume
    "crop" -> Glyphs.Crop
    "adjust", "bass" -> Glyphs.Sliders
    "filters" -> Glyphs.Wand
    "cutout" -> Glyphs.Scissors
    "draw" -> Glyphs.Brush
    "frame" -> Glyphs.Frame
    "slowed" -> Glyphs.Gauge
    "nightcore" -> Glyphs.Sparkles
    "karaoke" -> Glyphs.Audio
    "8d" -> Glyphs.Rotate
    else -> Glyphs.Plus
}

internal class Tags(val title: String, val artist: String, val album: String, val cover: ByteArray?)

private fun box(type: String, vararg parts: ByteArray): ByteArray {
    val size = 8 + parts.sumOf { it.size }
    val out = ByteBuffer.allocate(size).putInt(size).put(type.toByteArray(Charsets.ISO_8859_1))
    parts.forEach { out.put(it) }
    return out.array()
}

/** Writes names and cover into an M4A. The sound is not touched. */
internal fun writeTags(file: File, tags: Tags) = RandomAccessFile(file, "rw").use { f ->
    var at = 0L
    while (at + 8 <= f.length()) {
        f.seek(at)
        val length = f.readInt().toLong() and 0xffffffffL
        val type = f.readInt()
        if (length < 8) break
        if (type == 0x6d6f6f76) { // moov
            val body = ByteArray((length - 8).toInt()).also { f.readFully(it) }
            val kept = mutableListOf<ByteArray>()
            var i = 0
            while (i + 8 <= body.size) {
                val n = ByteBuffer.wrap(body, i, 4).int
                if (n < 8) break
                if (String(body, i + 4, 4) != "udta") kept.add(body.copyOfRange(i, i + n))
                i += n
            }
            fun item(name: String, kind: Int, value: ByteArray) =
                box(name, box("data", ByteBuffer.allocate(8).putInt(kind).array(), value))
            val list = listOf("\u00a9nam" to tags.title, "\u00a9ART" to tags.artist, "\u00a9alb" to tags.album)
                .filter { it.second.isNotBlank() }.map { item(it.first, 1, it.second.toByteArray()) }.toMutableList()
            tags.cover?.let { list.add(item("covr", if (it[0] == 0x89.toByte()) 14 else 13, it)) }
            val handler = box("hdlr", ByteArray(8), "mdirappl".toByteArray(), ByteArray(9))
            val udta = box("udta", box("meta", ByteArray(4), handler, box("ilst", *list.toTypedArray())))
            // The new index goes at the end, so the sound never moves.
            val end = f.length()
            f.seek(end)
            f.write(box("moov", *kept.toTypedArray(), udta))
            f.seek(at + 4)
            f.writeBytes("free")
            break
        }
        at += length
    }
}

/** A picture shrunk to a sensible cover size, as JPEG. Null if it cannot be read. */
internal fun coverBytes(picture: android.graphics.Bitmap): ByteArray {
    val scale = minOf(1f, 1024f / maxOf(picture.width, picture.height))
    val small = android.graphics.Bitmap.createScaledBitmap(picture, (picture.width * scale).toInt().coerceAtLeast(1), (picture.height * scale).toInt().coerceAtLeast(1), true)
    return java.io.ByteArrayOutputStream().also { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
}

internal fun coverBytes(file: File): ByteArray? = runCatching {
    // BitmapFactory, because ImageDecoder needs Android 9 and the app runs on 8.
    val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.path, options)
    options.inSampleSize = maxOf(1, maxOf(options.outWidth, options.outHeight) / 1024)
    options.inJustDecodeBounds = false
    android.graphics.BitmapFactory.decodeFile(file.path, options)?.let { coverBytes(it) }
}.getOrNull()
