@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.avefiles.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.Size
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.google.common.collect.ImmutableList
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

/** The output size: [short] pixels on the short side, both sides even. */
internal fun frameSize(ratio: Float, short: Int): Pair<Int, Int> {
    fun even(v: Float) = (v.roundToInt() / 2 * 2).coerceAtLeast(2)
    return if (ratio >= 1f) even(short * ratio) to even(short.toFloat()) else even(short.toFloat()) to even(short / ratio)
}

private class Over(
    private val project: Project, width: Int, height: Int,
    private val old: Map<Long, Bitmap>, private val images: Map<String, Bitmap>,
) : BitmapOverlay() {
    private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private var drawn: Any? = null

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val time = presentationTimeUs / 1000
        // Redrawn only when something changes, so long exports stay quick.
        val key: Any = if (alive(project, time) || project.titles.any { it.from >= 0 && time >= it.start && time < it.end }) time else project.titles.filter { time >= it.start && time < it.end }
        if (key != drawn) {
            bitmap.eraseColor(0)
            paintOver(Canvas(bitmap), bitmap.width.toFloat(), bitmap.height.toFloat(), project, time, old, images)
            drawn = key
        }
        return bitmap
    }
}

private fun loudness(volume: Float) = ChannelMixingAudioProcessor().apply {
    // Surround sound too, or one such clip stops the whole export.
    for (channels in 1..8) putChannelMixingMatrix(
        ChannelMixingMatrix(channels, channels, FloatArray(channels * channels) { if (it % (channels + 1) == 0) volume else 0f }),
    )
}

/** The same 4×5 colour matrix the preview uses, in the 4×4 column order the video shader wants. */
private fun shader(m: FloatArray): RgbMatrix {
    val out = floatArrayOf(
        m[0], m[5], m[10], 0f, m[1], m[6], m[11], 0f, m[2], m[7], m[12], 0f,
        m[4] / 255f, m[9] / 255f, m[14] / 255f, 1f,
    )
    return RgbMatrix { _, _ -> out }
}

/**
 * Zoom and pan, as the preview shows them. A filled canvas moves the whole frame before it is
 * cropped, so sliding brings in the cut-off parts instead of black.
 */
private fun framing(clip: Clip, width: Int, height: Int, fill: Boolean): MatrixTransformation = object : MatrixTransformation {
    private var shape = width.toFloat() / height
    private var first = -1L

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        shape = inputWidth.toFloat() / inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun getMatrix(presentationTimeUs: Long): android.graphics.Matrix {
        // Frame times are counted from the clip's first frame, before any speed change.
        if (first < 0) first = presentationTimeUs
        val pose = clip.at(clip.from + (presentationTimeUs - first) / 1000)
        val canvas = width.toFloat() / height
        val across = if (fill) minOf(1f, canvas / shape) else 1f
        val down = if (fill) minOf(1f, shape / canvas) else 1f
        return android.graphics.Matrix().apply {
            postScale(pose.zoom, pose.zoom)
            postTranslate(pose.panX * 2 * across, -pose.panY * 2 * down)
        }
    }
}

private fun compose(
    project: Project, width: Int, height: Int, fps: Int, bed: File?,
    old: Map<Long, Bitmap>, images: Map<String, Bitmap>,
): Composition {
    val items = project.clips.map { clip ->
        val video = mutableListOf<Effect>()
        val audio = mutableListOf<AudioProcessor>()
        if (clip.turns != 0 || clip.mirrored) video += ScaleAndRotateTransformation.Builder()
            .setScale(if (clip.mirrored) -1f else 1f, 1f).setRotationDegrees((360f - clip.turns * 90f) % 360f).build()
        val framed = clip.keys.isNotEmpty() || clip.zoom != 1f || clip.panX != 0f || clip.panY != 0f
        if (framed && project.fill) video += framing(clip, width, height, true)
        video += Presentation.createForWidthAndHeight(
            width, height, if (project.fill) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT,
        )
        if (framed && !project.fill) video += framing(clip, width, height, false)
        if (clip.coloured) video += shader(clip.colours())
        if (clip.speed != 1f) {
            video += SpeedChangeEffect(clip.speed)
            audio += SonicAudioProcessor().apply { setSpeed(clip.speed) }
        }
        if (clip.volume != 1f) audio += loudness(clip.volume)
        if (fps > 0) video += FrameDropEffect.createDefaultFrameDropEffect(fps.toFloat())
        val media = MediaItem.Builder().setUri(android.net.Uri.fromFile(File(clip.path))).setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(clip.from).setEndPositionMs(clip.to).build(),
        ).build()
        EditedMediaItem.Builder(media).setEffects(Effects(audio, video)).build()
    }
    // A clip without sound gets silence, so the others stay in step.
    val sequences = mutableListOf(EditedMediaItemSequence.Builder(items).experimentalSetForceAudioTrack(true).build())
    bed?.let {
        val mixed = EditedMediaItem.Builder(MediaItem.fromUri(android.net.Uri.fromFile(it))).setRemoveVideo(true).build()
        sequences += EditedMediaItemSequence.Builder(listOf(mixed)).build()
    }
    val over = OverlayEffect(ImmutableList.of<TextureOverlay>(Over(project, width, height, old, images)))
    return Composition.Builder(sequences)
        .setEffects(Effects(emptyList(), listOf<Effect>(over)))
        .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
        .build()
}

/** The largest short side and bit rate among the clips, so a saved copy can match what went in. */
internal fun sourceQuality(project: Project): Pair<Int, Int> {
    var side = 0
    var rate = 0
    for (path in project.clips.map { it.path }.distinct()) runCatching {
        val reader = android.media.MediaMetadataRetriever()
        try {
            reader.setDataSource(path)
            fun number(key: Int) = reader.extractMetadata(key)?.toIntOrNull() ?: 0
            side = maxOf(side, minOf(
                number(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH),
                number(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT),
            ))
            rate = maxOf(rate, number(android.media.MediaMetadataRetriever.METADATA_KEY_BITRATE))
        } finally {
            reader.release()
        }
    }
    return side to rate
}

private const val STALLED = 120_000L

/** Writes the project into [into]. Call on the main thread; cancelling the coroutine stops the work. */
internal suspend fun exportVideo(
    context: Context, project: Project, width: Int, height: Int, fps: Int, bitrate: Int,
    into: File, bed: File?, old: Map<Long, Bitmap>, images: Map<String, Bitmap>, progress: (Float) -> Unit,
): String? {
    // Null when it worked, otherwise a short code saying why not.
    val done = CompletableDeferred<String?>()
    val transformer = Transformer.Builder(context)
        .setVideoMimeType(MimeTypes.VIDEO_H264)
        .setAudioMimeType(MimeTypes.AUDIO_AAC)
        .setEncoderFactory(
            DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build())
                .setRequestedAudioEncoderSettings(androidx.media3.transformer.AudioEncoderSettings.Builder().setBitrate(320_000).build())
                .build(),
        )
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) { done.complete(null) }
            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { done.complete(exportException.errorCodeName) }
        })
        .build()
    try {
        transformer.start(compose(project, width, height, fps, bed, old, images), into.path)
        val holder = ProgressHolder()
        var seen = 0 to 0L
        var moved = android.os.SystemClock.elapsedRealtime()
        while (!done.isCompleted) {
            if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) progress(holder.progress / 100f)
            // A stuck encoder reports nothing at all, so give up when neither number moves.
            val now = holder.progress to into.length()
            if (now != seen) {
                seen = now
                moved = android.os.SystemClock.elapsedRealtime()
            } else if (android.os.SystemClock.elapsedRealtime() - moved > STALLED) {
                transformer.cancel()
                return "STALLED"
            }
            delay(200)
        }
        return done.await()
    } catch (e: kotlinx.coroutines.CancellationException) {
        transformer.cancel()
        throw e
    } catch (e: Exception) {
        return e.javaClass.simpleName
    }
}
