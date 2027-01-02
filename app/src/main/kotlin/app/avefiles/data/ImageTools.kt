package app.avefiles.data

import app.avefiles.R
import app.avefiles.Words

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import app.avefiles.core.FileKinds
import app.avefiles.core.FileNames
import app.avefiles.core.MetadataStrip
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

enum class PictureFormat { KEEP, JPG, PNG, WEBP }
/** [longest] caps the longer side in pixels and [percent] scales; pictures are never enlarged. */
data class PictureRule(val format: PictureFormat = PictureFormat.KEEP, val percent: Int = 100, val longest: Int = 0, val quality: Int = 85)

private val photoTypes = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif")
fun isPhoto(path: String) = FileKinds.extensionOf(File(path).name) in photoTypes

private fun turnOf(file: File) = runCatching { ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)

/** Camera photos are often stored sideways with a note to turn them. */
fun upright(path: String, bitmap: Bitmap): Bitmap {
    val turn = turnOf(File(path))
    if (turn !in 2..8) return bitmap
    val matrix = Matrix().apply {
        if (turn == 2 || turn == 4) postScale(if (turn == 2) -1f else 1f, if (turn == 4) -1f else 1f)
        postRotate(when (turn) { 3 -> 180f; 5, 6 -> 90f; 7, 8 -> 270f; else -> 0f })
        if (turn == 5 || turn == 7) postScale(-1f, 1f)
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

/** What a clean copy would remove, in plain words. */
fun hiddenDetails(file: File): List<String> = runCatching {
    val exif = ExifInterface(file.path)
    listOfNotNull(
        "location".takeIf { exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE) != null || MetadataStrip.hasLocation(file.readBytes()) },
        exif.getAttribute(ExifInterface.TAG_MODEL)?.let { Words.of(R.string.z_camera, it) },
        exif.getAttribute(ExifInterface.TAG_DATETIME)?.let { Words.of(R.string.z_taken) },
    )
}.getOrDefault(emptyList())

/** Upright and no bigger than asked, read at reduced size first so large photos fit in memory. */
private fun load(file: File, percent: Int, longest: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val side = max(bounds.outWidth, bounds.outHeight)
    check(side > 0) { Words.of(R.string.m_93_not_a_readable_picture) }
    var target = (side * percent / 100).coerceAtLeast(1)
    if (longest > 0) target = minOf(target, longest)
    var sample = 1
    while (side / (sample * 2) >= target) sample *= 2
    val raw = checkNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }))
    val scale = minOf(1f, target.toFloat() / max(raw.width, raw.height))
    val matrix = Matrix().apply {
        postScale(scale, scale)
        when (turnOf(file)) {
            2 -> postScale(-1f, 1f)
            3 -> postRotate(180f)
            4 -> postScale(1f, -1f)
            5 -> { postRotate(90f); postScale(-1f, 1f) }
            6 -> postRotate(90f)
            7 -> { postRotate(270f); postScale(-1f, 1f) }
            8 -> postRotate(270f)
        }
    }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also { if (it !== raw) raw.recycle() }
}

private fun encode(bitmap: Bitmap, type: String, quality: Int): ByteArray {
    @Suppress("DEPRECATION")
    val format = when (type) {
        "png" -> Bitmap.CompressFormat.PNG
        "webp" -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        else -> Bitmap.CompressFormat.JPEG
    }
    var picture = bitmap
    if (format == Bitmap.CompressFormat.JPEG && bitmap.hasAlpha()) {
        // JPG has no see-through, so it goes on white instead of black.
        picture = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(picture).apply { drawColor(Color.WHITE); drawBitmap(bitmap, 0f, 0f, null) }
    }
    return ByteArrayOutputStream().also { check(picture.compress(format, quality, it)) }.toByteArray()
}

private fun typeFor(file: File, format: PictureFormat): String {
    if (format != PictureFormat.KEEP) return format.name.lowercase()
    val old = FileKinds.extensionOf(file.name)
    return if (old == "png" || old == "webp") old else "jpg"
}

/** The new bytes and type, without saving, so the sheet can show the size in advance. */
fun convert(file: File, rule: PictureRule): Pair<ByteArray, String> {
    val bitmap = load(file, rule.percent, rule.longest)
    val type = typeFor(file, rule.format)
    return encode(bitmap, type, rule.quality).also { bitmap.recycle() } to type
}

/** Written under a spare name first, so a stopped job never leaves half a file. Nothing is overwritten. */
private fun save(folder: File, name: String, write: (File) -> Unit): File {
    val part = File.createTempFile(".avefiles", ".part", folder)
    try {
        write(part)
        val target = FileNames.free(folder, name, isFolder = false)
        check(part.renameTo(target))
        return target
    } finally {
        part.delete()
    }
}

fun saveConverted(file: File, rule: PictureRule): File {
    val (bytes, type) = convert(file, rule)
    return save(file.parentFile!!, "${file.nameWithoutExtension} (${app.avefiles.Words.of(app.avefiles.R.string.name_new)}).$type") { it.writeBytes(bytes) }
}

fun saveClean(file: File): File {
    val clean = checkNotNull(MetadataStrip.strip(file.readBytes(), turnOf(file))) { Words.of(R.string.m_94_only_jpg_png_and_webp) }
    // Never hand out a copy as clean while it still says where it was taken.
    check(!MetadataStrip.hasLocation(clean))
    return save(file.parentFile!!, "${file.nameWithoutExtension} (${app.avefiles.Words.of(app.avefiles.R.string.name_clean)}).${file.extension}") { it.writeBytes(clean) }
}
