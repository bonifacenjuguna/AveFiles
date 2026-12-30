package app.avefiles.ui.screens

import app.avefiles.core.SavedSearch
import app.avefiles.data.upright

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import app.avefiles.ui.autoFocus
import java.util.UUID
import app.avefiles.VideoStore
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.FilterQuality
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.ui.SelectMark
import app.avefiles.ui.SelectionWash
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.kindTint
import app.avefiles.core.*
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 4).toInt()) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

internal fun decode(path: String, kind: FileKind, max: Int): Bitmap? = runCatching {
    fun image(read: (BitmapFactory.Options) -> Bitmap?): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read(o)
        o.inSampleSize = 1
        // Keep the short side sharp after cropping; cap very long images.
        while (minOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= max ||
            maxOf(o.outWidth, o.outHeight) / o.inSampleSize > 4096) o.inSampleSize *= 2
        o.inJustDecodeBounds = false
        // Sampling only halves, so finish with a smooth resize: sharp, without wasting memory.
        return read(o)?.let { fitShortSide(it, max) }
    }
    if (kind == FileKind.IMAGE) return@runCatching image { BitmapFactory.decodeFile(path, it) }?.let { upright(path, it) }
    val media = MediaMetadataRetriever()
    try {
        media.setDataSource(path)
        if (kind == FileKind.VIDEO) {
            media.frameAtTime?.let { fitShortSide(it, max) }
        } else {
            media.embeddedPicture?.let { art -> image { BitmapFactory.decodeByteArray(art, 0, art.size, it) } }
        }
    } finally {
        media.release()
    }
}.getOrNull()

/** Sized by the short side, so a cropped square stays sharp. Never enlarges. */
private fun fitShortSide(picture: Bitmap, max: Int): Bitmap {
    val scale = minOf(1f, max.toFloat() / minOf(picture.width, picture.height))
    if (scale == 1f) return picture
    return Bitmap.createScaledBitmap(picture, (picture.width * scale).toInt().coerceAtLeast(1), (picture.height * scale).toInt().coerceAtLeast(1), true)
}

private const val THUMB_PX = 768

private fun thumbKey(entry: FileEntry, max: Int) = "${entry.path}|${entry.modified}|$max|hd2"

private val saves = java.util.concurrent.atomic.AtomicInteger()

private fun load(cacheDir: File, entry: FileEntry, max: Int): Bitmap? {
    if (entry.kind != FileKind.IMAGE && entry.kind != FileKind.VIDEO && entry.kind != FileKind.AUDIO) return null
    val key = thumbKey(entry, max)
    // Saved on the phone, so the next launch shows pictures without decoding the originals.
    val folder = File(cacheDir, "thumbs")
    val saved = File(folder, UUID.nameUUIDFromBytes(key.toByteArray()).toString())
    return (BitmapFactory.decodeFile(saved.path)?.also {
        // The time of last use, which decides what goes when the cache is full.
        saved.setLastModified(System.currentTimeMillis())
    } ?: decode(entry.path, entry.kind, max)?.also { made ->
        runCatching {
            folder.mkdirs()
            saved.outputStream().use {
                // Near lossless, so a saved preview looks like the original.
                made.compress(if (made.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)
            }
            // A long scroll through a big gallery is tidied as it goes, not only at the next start.
            if (saves.incrementAndGet() % 300 == 0) app.avefiles.CacheJanitor.tidy(app.avefiles.Words.app)
        }
    })?.also { cache.put(key, it) }
}

/** Reads a picture into memory before it is on screen. */
internal suspend fun preload(cacheDir: File, entry: FileEntry, max: Int) {
    if (cache.get(thumbKey(entry, max)) == null) withContext(Dispatchers.IO) { load(cacheDir, entry, max) }
}

/** A thumbnail where the file has one, otherwise its glyph. */
@Composable
fun Thumb(entry: FileEntry, modifier: Modifier, max: Int = THUMB_PX, fit: ContentScale = ContentScale.Crop, badge: Boolean = true, plain: Boolean = false) {
    val tint = kindTint(entry.kind)
    val key = thumbKey(entry, max)
    val cacheDir = LocalContext.current.cacheDir
    val picture by produceState(cache.get(key), key) {
        value = cache.get(key) ?: withContext(Dispatchers.IO) { load(cacheDir, entry, max) }
    }
    val bare = plain && picture != null
    Box(modifier.background(if (bare) Color.Transparent else tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        val shown = picture
        if (shown == null) {
            Icon(Glyphs.of(entry.kind), null, tint = tint)
        } else {
            Image(shown.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = fit, filterQuality = FilterQuality.High)
            if (badge && entry.kind == FileKind.VIDEO && fit == ContentScale.Crop) PlayBadge()
        }
        // How far this video has been watched.
        if (entry.kind == FileKind.VIDEO && fit == ContentScale.Crop) {
            val store = VideoStore.get(LocalContext.current)
            val done = remember(entry.path, store.version) { store.fraction(entry.path) }
            if (done > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(done).height(3.dp).background(MaterialTheme.colorScheme.primary))
        }
    }
}

/** A small round play mark that says "video" and scales with the thumbnail. */
@Composable
private fun PlayBadge() {
    Canvas(Modifier.fillMaxSize()) {
        val r = minOf(size.minDimension * 0.2f, 18.dp.toPx())
        drawCircle(Color.Black.copy(alpha = 0.55f), r)
        drawCircle(Color.White.copy(alpha = 0.9f), r, style = Stroke(1.dp.toPx()))
        // Nudged right, so the triangle looks centred.
        val play = Path().apply {
            moveTo(center.x - r * 0.28f, center.y - r * 0.45f)
            lineTo(center.x + r * 0.5f, center.y)
            lineTo(center.x - r * 0.28f, center.y + r * 0.45f)
            close()
        }
        drawPath(play, Color.White)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GridCell(entry: FileEntry, selected: Boolean, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit, note: String? = null) {
    Column(modifier.padding(3.dp).combinedClickable(hapticFeedbackEnabled = app.avefiles.ui.Haptics.on, onClick = onClick, onLongClick = onLongClick)) {
        Box(contentAlignment = Alignment.Center) {
            Thumb(entry, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(if (selected) 40.dp else 10.dp)))
            app.avefiles.ui.TagDots(entry.path, Modifier.align(Alignment.TopStart))
            if (selected) Box(Modifier.matchParentSize().background(SelectionWash, RoundedCornerShape(40.dp))) {
                SelectMark(true, Modifier.align(Alignment.TopEnd))
            }
        }
        Text(shownName(entry), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
    }
}

@Composable
fun FindBar(model: AveFilesViewModel) {
    Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
        OutlinedTextField(
            model.query, model::search, Modifier.fillMaxWidth().autoFocus(), singleLine = true,
            shape = androidx.compose.foundation.shape.CircleShape,
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = if (model.query.isNotEmpty()) null else {
                { PasteButton(model::search) }
            },
            trailingIcon = model.query.trim().takeIf { it.isNotEmpty() && PathText.of(it) == null && model.smart(it).terms.isEmpty() }?.let { text ->
                {
                    IconButton({ model.savingSearch = SavedSearch(0, text, query = text, folder = model.stack?.current?.path.orEmpty()) }) {
                        Icon(Glyphs.Save, stringResource(R.string.tg_save))
                    }
                }
            },
        )
        PathCard(model, model.query)
        val terms = if (PathText.of(model.query) != null) emptyList() else model.smart(model.query).terms
        if (terms.isNotEmpty()) Text(
            terms.joinToString(" · "), Modifier.padding(start = 16.dp, top = 6.dp),
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Reads the clipboard only when tapped. */
@Composable
fun PasteButton(paste: (String) -> Unit) {
    val context = LocalContext.current
    IconButton({
        val clip = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
        clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(paste)
    }) {
        Icon(Glyphs.Paste, stringResource(R.string.paste))
    }
}
