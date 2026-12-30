package app.avefiles.ui.screens

import app.avefiles.Words

import androidx.compose.ui.res.stringResource
import app.avefiles.R
import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.avefiles.ui.icons.Glyphs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal val VideoBlue = Color(0xFF3B82F6)
private val Grey = Color(0xFF8A8A92)

internal enum class Sheet(@androidx.annotation.StringRes val label: Int, val icon: ImageVector, val tint: Color) {
    EDIT(R.string.vt_edit, Glyphs.Scissors, Color(0xFF7C5CFF)), CROSS(R.string.vt_transition, Glyphs.Sparkles, Color(0xFFEC4899)),
    SPEED(R.string.vt_speed, Glyphs.Gauge, Color(0xFFF59E0B)), SOUND(R.string.vt_volume, Glyphs.Volume, Color(0xFF10B981)),
    AUDIO(R.string.vt_music, Glyphs.Audio, Color(0xFF14B8A6)), TEXT(R.string.vt_text, Glyphs.Type, Color(0xFF3B82F6)),
    STICKER(R.string.vt_sticker, Glyphs.Sticker, Color(0xFFF97316)), FILTERS(R.string.vt_filters, Glyphs.Wand, Color(0xFF8B5CF6)),
    ADJUST(R.string.vt_adjust, Glyphs.Sliders, Color(0xFF06B6D4)), EFFECTS(R.string.vt_effects, Glyphs.Image, Color(0xFFEF4444)),
    CANVAS(R.string.vt_canvas, Glyphs.Frame, Color(0xFF64748B)),
}

/** The jobs a tool panel cannot do by itself, because they need a picker, the player or a worker. */
internal class Actions(
    val addMusic: () -> Unit, val addPicture: () -> Unit, val reverse: (Clip) -> Unit,
    val freeze: () -> Unit, val extract: (Clip) -> Unit, val savePicture: () -> Unit, val move: (Clip, Boolean) -> Unit,
    val addTitle: (String, Boolean) -> Unit, val type: (Long) -> Unit,
)

@Composable
private fun Hint(text: String) = Text(text, color = Grey, style = MaterialTheme.typography.labelSmall)

/** A slider whose whole drag is one undo step. */
@Composable
private fun Drag(editor: VideoEditorState, label: String, value: Float, range: ClosedFloatingPointRange<Float>, change: (Float) -> Unit) =
    Slide(label, value, range, { editor.end() }) { editor.begin(); change(it) }

@Composable
private fun CrossCard(cross: Cross, picture: Bitmap?, on: Boolean, p: Float, tap: () -> Unit) {
    Column(Modifier.clickable(onClick = tap), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF7C5CFF))
                .border(2.dp, if (on) VideoBlue else Color.Transparent, RoundedCornerShape(14.dp)),
        ) {
            // A small live rehearsal: your clip leaving, a plain colour arriving.
            if (cross == Cross.BLACK || cross == Cross.WHITE) {
                picture?.let { if (p < 0.5f) drawIntoCanvas { c -> c.nativeCanvas.drawBitmap(it, null, android.graphics.RectF(0f, 0f, size.width, size.height), null) } }
                drawRect((if (cross == Cross.BLACK) Color.Black else Color.White).copy(alpha = 1f - kotlin.math.abs(p - 0.5f) * 2))
            } else picture?.let {
                if (cross != Cross.NONE) drawIntoCanvas { c -> drawLeaving(c.nativeCanvas, it, cross, p, size.width, size.height) }
                else drawIntoCanvas { c -> if (p < 0.5f) c.nativeCanvas.drawBitmap(it, null, android.graphics.RectF(0f, 0f, size.width, size.height), null) }
            }
        }
        Text(cross.label, color = if (on) VideoBlue else Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun ColumnScope.ToolPanel(sheet: Sheet, editor: VideoEditorState, picture: Bitmap?, act: Actions) {
    val project = editor.project
    // Without a tapped clip, the tools work on the one under the playhead.
    val clip = project.clips.firstOrNull { it.id == editor.clip } ?: project.clips.getOrNull(project.indexAt(editor.playhead)) ?: return
    val title = project.titles.firstOrNull { it.id == editor.title }?.let { editor.shown(it) }
    val track = project.tracks.firstOrNull { it.id == editor.track }
    when (sheet) {
        Sheet.EDIT -> {
            Pills {
                Pill(stringResource(R.string.vt_split), icon = Glyphs.Scissors) { editor.split() }
                Pill(stringResource(R.string.vt_push_in), icon = Glyphs.Sparkles) { editor.zoomMove(clip, true) }
                Pill(stringResource(R.string.vt_pull_out), icon = Glyphs.Sparkles) { editor.zoomMove(clip, false) }
                if (clip.keys.isNotEmpty()) Pill(stringResource(R.string.vt_clear_keyframes), icon = Glyphs.Trash) { editor.change(editor.shown(clip).copy(keys = emptyList())) }
                Pill(stringResource(R.string.vt_cut_before_playhead), icon = Glyphs.Scissors) { editor.cut(true) }
                Pill(stringResource(R.string.vt_cut_after_playhead), icon = Glyphs.Scissors) { editor.cut(false) }
                Pill(stringResource(R.string.vt_frame_back), icon = Glyphs.Previous) { editor.scrub(editor.playhead - 33) }
                Pill(stringResource(R.string.vt_frame_forward), icon = Glyphs.Next) { editor.scrub(editor.playhead + 33) }
                if (project.clips.size > 1) {
                    Pill(stringResource(R.string.vt_move_earlier), icon = Glyphs.Back) { editor.shift(clip.id, -1) }
                    Pill(stringResource(R.string.vt_move_later), icon = Glyphs.Chevron) { editor.shift(clip.id, 1) }
                }
                Pill(stringResource(R.string.vt_reset_clip), icon = Glyphs.Undo) {
                    editor.change(clip.copy(speed = 1f, volume = 1f, look = Look.NONE, strength = 1f, values = emptyMap(), turns = 0, mirrored = false, zoom = 1f, panX = 0f, panY = 0f, keys = emptyList()))
                }
                Pill(stringResource(R.string.vt_duplicate), icon = Glyphs.Copy) {
                    val twin = clip.copy(id = editor.newId(), cross = Cross.NONE)
                    editor.change(project.copy(clips = project.clips.toMutableList().apply { add(indexOf(clip) + 1, twin) }))
                }
                if (project.clips.size > 1) Pill(stringResource(R.string.vt_delete), icon = Glyphs.Trash) {
                    editor.change(project.copy(clips = project.clips - clip))
                    editor.select()
                }
            }
            Pills {
                if (!clip.photo) Pill(stringResource(R.string.vt_reverse), clip.reversed, icon = Glyphs.Undo) { act.reverse(clip) }
                Pill(stringResource(R.string.vt_freeze_frame), icon = Glyphs.Pause) { act.freeze() }
                if (clip.photo) Pill(stringResource(R.string.vt_slow_zoom), clip.moving, icon = Glyphs.Sparkles) { act.move(clip, !clip.moving) }
                Pill(stringResource(R.string.vt_rotate), icon = Glyphs.Rotate) { editor.change(clip.copy(turns = (clip.turns + 1) % 4)) }
                Pill(stringResource(R.string.vt_mirror), clip.mirrored, icon = Glyphs.Flip) { editor.change(clip.copy(mirrored = !clip.mirrored)) }
                Pill(stringResource(R.string.vt_reset_framing)) { editor.change(clip.copy(zoom = 1f, panX = 0f, panY = 0f, keys = emptyList())) }
                Pill(stringResource(R.string.vt_save_picture), icon = Glyphs.Save) { act.savePicture() }
            }
            Hint(stringResource(R.string.vt_hold_a_clip_to_reorder_pull_its_ends_to))
        }
        Sheet.CROSS -> {
            val target = project.clips.firstOrNull { it.id == editor.cross } ?: project.clips.drop(1).firstOrNull { it.id == clip.id } ?: project.clips.getOrNull(1)
            if (target == null) Hint(stringResource(R.string.vt_add_a_second_clip_to_use_transitions)) else {
                val loop = rememberInfiniteTransition(label = "cross")
                val p by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "p")
                Hint(stringResource(R.string.vt_between, project.clips.indexOf(target), project.clips.indexOf(target) + 1))
                Pills { Cross.entries.forEach { c -> CrossCard(c, picture, target.cross == c, p) { editor.change(target.copy(cross = c)) } } }
                if (target.cross != Cross.NONE) {
                    Drag(editor, stringResource(R.string.vt_length_value, target.crossMs / 1000f), target.crossMs.toFloat(), 200f..2000f) { editor.live(target.copy(crossMs = it.roundToInt())) }
                    Pills { Pill(stringResource(R.string.vt_use_on_every_cut)) { editor.change(project.copy(clips = project.clips.map { it.copy(cross = target.cross, crossMs = target.crossMs) })) } }
                }
            }
        }
        Sheet.SPEED -> {
            Drag(editor, stringResource(R.string.vt_speed_value, clip.speed), clip.speed, 0.25f..4f) { editor.live(clip.copy(speed = (it * 20).roundToInt() / 20f)) }
            Pills { listOf(0.25f, 0.5f, 1f, 1.5f, 2f, 4f).forEach { Pill("${app.avefiles.Words.number(it)}×", clip.speed == it) { editor.change(clip.copy(speed = it)) } } }
            Pills { Pill(stringResource(R.string.vt_speed_on_all_clips), icon = Glyphs.Copy) { editor.change(project.copy(clips = project.clips.map { it.copy(speed = clip.speed) })) } }
        }
        Sheet.SOUND -> {
            // A silent file has nothing to detach.
            val sound by produceState(false, clip.path) { value = withContext(Dispatchers.IO) { hasSound(clip.path) } }
            Drag(editor, stringResource(R.string.vt_clip_volume), clip.volume, 0f..2f) { editor.live(clip.copy(volume = it)) }
            Pills {
                Pill(stringResource(R.string.vt_mute), clip.volume == 0f) { editor.change(clip.copy(volume = if (clip.volume == 0f) 1f else 0f)) }
                Pill(stringResource(R.string.vt_volume_on_all_clips), icon = Glyphs.Copy) { editor.change(project.copy(clips = project.clips.map { it.copy(volume = clip.volume) })) }
                Pill(stringResource(R.string.vt_mute_all)) { editor.change(project.copy(clips = project.clips.map { it.copy(volume = 0f) })) }
                if (!clip.photo && clip.speed == 1f && clip.volume > 0f && sound) Pill(stringResource(R.string.vt_detach_sound), icon = Glyphs.Audio) { act.extract(clip) }
            }
            Hint(stringResource(R.string.vt_above_100_is_heard_in_the_saved_video))
        }
        Sheet.AUDIO -> {
            Pills {
                Pill(stringResource(R.string.vt_add_music), true, icon = Glyphs.Audio) { act.addMusic() }
                if (track != null) Pill(stringResource(R.string.vt_remove), icon = Glyphs.Trash) { editor.change(project.copy(tracks = project.tracks - track)); editor.select() }
            }
            if (track == null) Hint(stringResource(R.string.vt_tap_a_sound_on_the_timeline_to_trim_move)) else {
                Text(File(track.path).name, color = Color.White, maxLines = 1)
                Drag(editor, stringResource(R.string.vt_volume), track.volume, 0f..2f) { editor.live(track.copy(volume = it)) }
                Drag(editor, stringResource(R.string.vt_starts_in_file_value, track.from / 1000f), track.from.toFloat(), 0f..(track.to - 500).coerceAtLeast(1).toFloat()) { editor.live(track.copy(from = it.toLong())) }
                Drag(editor, stringResource(R.string.vt_ends_in_file_value, track.to / 1000f), track.to.toFloat(), (track.from + 500).coerceAtMost(track.length).toFloat()..track.length.toFloat()) { editor.live(track.copy(to = it.toLong())) }
                Drag(editor, stringResource(R.string.vt_fade_in_value, track.fadeIn / 1000f), track.fadeIn.toFloat(), 0f..5000f) { editor.live(track.copy(fadeIn = it.toInt())) }
                Drag(editor, stringResource(R.string.vt_fade_out_value, track.fadeOut / 1000f), track.fadeOut.toFloat(), 0f..5000f) { editor.live(track.copy(fadeOut = it.toInt())) }
                Pills {
                    Pill(stringResource(R.string.vt_repeat_to_the_end), track.loop) { editor.change(track.copy(loop = !track.loop, until = Long.MAX_VALUE)) }
                    Pill(stringResource(R.string.vt_end_at_playhead)) {
                        if (editor.playhead - track.start >= 500) editor.change(track.endingAt(editor.playhead))
                    }
                    Pill(stringResource(R.string.vt_start_at_playhead)) { editor.change(track.movedTo(editor.playhead.coerceAtMost((project.duration - 200).coerceAtLeast(0)))) }
                }
            }
        }
        Sheet.TEXT, Sheet.STICKER -> {
            if (sheet == Sheet.TEXT) Pills { Pill(stringResource(R.string.vt_add_text), true, icon = Glyphs.Plus) { act.type(0L) } }
            else {
                Pills { Pill(stringResource(R.string.vt_photo_on_top), true, icon = Glyphs.Image) { act.addPicture() } }
                Pills { Stickers.forEach { Text(it, Modifier.clickable { act.addTitle(it, true) }.padding(2.dp), style = MaterialTheme.typography.headlineMedium) } }
            }
            if (title == null) Hint(stringResource(R.string.vt_drag_on_the_video_to_place_pinch_to_size)) else {
                val words = !title.sticker && title.image == null
                Pills {
                    if (words) Pill(stringResource(R.string.vt_edit_words)) { act.type(title.id) }
                    if (title.keys.isNotEmpty()) Pill(stringResource(R.string.vt_clear_keyframes), icon = Glyphs.Trash) { editor.change(title.copy(keys = emptyList())) }
                    Pill(stringResource(R.string.vt_show_from_here)) { if (editor.playhead < title.end - 200) editor.change(title.frontAt(editor.playhead)) }
                    Pill(stringResource(R.string.vt_hide_from_here)) { if (editor.playhead > title.start + 200) editor.change(title.copy(end = editor.playhead)) }
                    Pill(stringResource(R.string.vt_whole_video)) {
                        val whole = if (title.from >= 0) title.copy(start = 0) else title.frontAt(0)
                        editor.change(whole.copy(end = minOf(project.duration, whole.lastMoment())))
                    }
                    Pill(stringResource(R.string.vt_duplicate)) {
                        val twin = title.copy(id = editor.newId(), x = (title.x + 0.05f).coerceAtMost(1f), y = (title.y + 0.05f).coerceAtMost(1f), keys = title.keys.map { it.copy(x = it.x + 0.05f, y = it.y + 0.05f) })
                        editor.change(project.copy(titles = project.titles + twin))
                        editor.select(title = twin.id)
                    }
                    Pill(stringResource(R.string.vt_delete), icon = Glyphs.Trash) { editor.change(project.copy(titles = project.titles.filter { it.id != title.id })); editor.select() }
                }
                Pills { Anim.entries.filter { words || it != Anim.TYPE }.forEach { a -> Pill(a.label, title.anim == a) { editor.change(title.copy(anim = a)) } } }
                Drag(editor, stringResource(R.string.vt_opacity), title.alpha, 0.1f..1f) { editor.live(title.copy(alpha = it)) }
                if (words) {
                    Dots(title.colour) { editor.change(title.copy(colour = it)) }
                    Pills { TextStyle.entries.forEach { s -> Pill(s.label, title.style == s) { editor.change(title.copy(style = s)) } } }
                    Pills { TextFont.entries.forEach { f -> Pill(f.label, title.font == f) { editor.change(title.copy(font = f)) } } }
                }
            }
        }
        Sheet.FILTERS -> {
            if (clip.look != Look.NONE) Drag(editor, stringResource(R.string.vt_strength), clip.strength, 0f..1f) { editor.live(clip.copy(strength = it)) }
            Pills {
                Look.entries.forEach { look ->
                    Column(Modifier.clickable { editor.change(clip.copy(look = look, strength = 1f)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        val tile = Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF26262B))
                            .border(2.dp, if (clip.look == look) VideoBlue else Color.Transparent, RoundedCornerShape(14.dp))
                        if (picture == null) Box(tile) else Image(
                            picture.asImageBitmap(), null, tile, contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(ColorMatrix(tones(PhotoEdit(), look))),
                        )
                        Text(look.label, color = if (clip.look == look) VideoBlue else Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Pills { Pill(stringResource(R.string.vt_apply_to_all_clips)) { editor.change(project.copy(clips = project.clips.map { it.copy(look = clip.look, strength = clip.strength, values = clip.values) })) } }
        }
        Sheet.ADJUST -> {
            var param by remember { mutableStateOf(Param.EXPOSURE) }
            val value = clip.values[param] ?: 0f
            Drag(editor, param.label, value, param.low..param.high) {
                editor.live(clip.copy(values = if (it == 0f) clip.values - param else clip.values + (param to it)))
            }
            Pills { Param.entries.filter { it != Param.VIGNETTE && it != Param.GRAIN }.forEach { Pill(it.label, param == it, it in clip.values) { param = it } } }
            Pills { Pill(Words.of(R.string.m_68_clear, param.label.lowercase(Words.locale())), icon = Glyphs.Close) { editor.change(clip.copy(values = clip.values - param)) } }
        }
        Sheet.EFFECTS -> {
            Drag(editor, stringResource(R.string.vt_vignette), project.vignette, 0f..1f) { editor.project = editor.project.copy(vignette = it) }
            Pills {
                Pill(stringResource(R.string.vt_film_grain), project.grain) { editor.change(project.copy(grain = !project.grain)) }
                Pill(stringResource(R.string.vt_cinema_bars), project.bars) { editor.change(project.copy(bars = !project.bars)) }
                Pill(stringResource(R.string.vt_light_leak), project.leak) { editor.change(project.copy(leak = !project.leak)) }
                Pill(stringResource(R.string.vt_progress_line), project.meter) { editor.change(project.copy(meter = !project.meter)) }
            }
            Hint(stringResource(R.string.vt_effects_cover_the_whole_video))
        }
        Sheet.CANVAS -> {
            Pills {
                listOf(stringResource(R.string.vt_original) to 0f, "9:16" to 9f / 16, "16:9" to 16f / 9, "1:1" to 1f, "4:5" to 0.8f, "4:3" to 4f / 3, "21:9" to 21f / 9)
                    .forEach { (name, r) -> Pill(name, project.ratio == r) { editor.change(project.copy(ratio = r)) } }
            }
            Pills {
                Pill(stringResource(R.string.vt_fit), !project.fill) { editor.change(project.copy(fill = false)) }
                Pill(stringResource(R.string.vt_fill), project.fill) { editor.change(project.copy(fill = true)) }
            }
            Hint(stringResource(R.string.vt_pinch_the_video_to_frame_it_double_tap_t))
        }
    }
}
