package com.aveonix.app.ui

import androidx.compose.ui.res.stringResource
import com.aveonix.app.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.aveonix.app.ui.theme.Motion
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aveonix.app.ui.icons.Glyphs
import com.aveonix.app.ui.theme.LocalReducedMotion
import com.aveonix.core.SortOrder
import kotlinx.coroutines.delay

/** The one accent: what is playing, what is chosen. */
@Composable
fun accentBlue(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF6EA8FF) else Color(0xFF1667D9)

/** Blue-grey laid behind or over anything that is selected. */
val SelectionWash = Color(0xFF7D97C2).copy(alpha = 0.26f)

/** Sits at the far end of a row, never on the logo. */
@Composable
fun SelectMark(on: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val pop by animateFloatAsState(if (on) 1f else 0.9f, Motion.playful(), label = "tick")
    Box(
        modifier.padding(12.dp).size(24.dp)
            .graphicsLayer { scaleX = pop; scaleY = pop }
            .background(if (on) colors.primary else colors.surfaceContainerHigh.copy(alpha = 0.7f), shape)
            .border(1.5.dp, if (on) colors.primary else colors.onSurfaceVariant, shape),
        Alignment.Center,
    ) {
        if (on) Icon(Glyphs.Check, null, Modifier.size(16.dp), tint = colors.onPrimary)
    }
}

/** The name of the song that is playing: blue, gliding slowly from left to right. */
@Composable
fun NowPlayingName(text: String, modifier: Modifier = Modifier) {
    val still = LocalReducedMotion.current
    val blue = accentBlue()
    val style = LocalTextStyle.current.copy(fontWeight = FontWeight.SemiBold)
    if (still) {
        Text(text, modifier, color = blue, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.clipToBounds()) {
        val width = remember(text, style) { measurer.measure(text, style, softWrap = false, maxLines = 1).size.width }
        val gap = with(density) { 56.dp.roundToPx() }
        val period = maxOf(constraints.maxWidth, width + gap)
        val millis = (period / with(density) { 28.dp.toPx() } * 1000).toInt()
        val shift = remember(text, period) { Animatable(0f) }
        LaunchedEffect(shift) {
            delay(1200)
            shift.animateTo(period.toFloat(), infiniteRepeatable(tween(millis, easing = LinearEasing)))
        }
        // Two copies one period apart, so the name re-enters as it leaves.
        listOf(0, -period).forEach { start ->
            Text(
                text,
                Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                    .graphicsLayer { translationX = start + shift.value }
                    .then(if (start == 0) Modifier else Modifier.clearAndSetSemantics { }),
                color = blue, style = style, maxLines = 1, softWrap = false,
            )
        }
    }
}

fun sortLabel(order: SortOrder) = when (order) {
    SortOrder.NAME_AZ -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_98_file_name_a_to_z)
    SortOrder.NAME_ZA -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_99_file_name_z_to_a)
    SortOrder.NEWEST -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_100_modified_newest_first)
    SortOrder.OLDEST -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_101_modified_oldest_first)
    SortOrder.TYPE_AZ -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_102_type_a_to_z)
    SortOrder.TYPE_ZA -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_103_type_z_to_a)
    SortOrder.LARGEST -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_104_size_largest_first)
    SortOrder.SMALLEST -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_105_size_smallest_first)
}

/** The arrows button and its com.aveonix.app.Words.of(com.aveonix.app.R.string.m_106_sort_by) list; the one in use is blue. */
@Composable
fun SortButton(labels: List<String>, chosen: Int, pick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        com.aveonix.app.ui.WordButton({ open = true }, Glyphs.Sort, stringResource(R.string.s_21_sort_by), words = false)
        DropdownMenu(open, { open = false }) {
            Text(
                com.aveonix.app.Words.of(com.aveonix.app.R.string.c_sort_by), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            labels.forEachIndexed { i, label ->
                DropdownMenuItem(
                    { Text(label, color = if (i == chosen) accentBlue() else MaterialTheme.colorScheme.onSurface) },
                    { open = false; pick(i) },
                )
            }
        }
    }
}

/** The icon that stands for a command; its words are still read out by screen readers. */
fun iconFor(label: String): ImageVector? {
    val l = label.lowercase()
    fun has(vararg words: String) = words.any { it in l }
    return when {
        has("select all", "全选") -> Glyphs.SelectAll
        has("cancel", "close", "not now", "stop", "取消", "关闭", "暂不", "停止") -> Glyphs.Close
        has("done", "select", "完成", "选择") -> Glyphs.Check
        has("undo", "reset", "start over", "撤销", "重置", "重新开始") -> Glyphs.Undo
        has("clear", "delete", "remove", "清除", "删除", "移除") -> Glyphs.Trash
        has("save", "保存") -> Glyphs.Save
        has("share", "分享") -> Glyphs.Share
        has("open folder", "show in", "打开文件夹", "所在文件夹") || l == "show" -> Glyphs.Browse
        has("pause", "暂停") -> Glyphs.Pause
        has("continue", "keep going", "keep editing", "resume", "继续") -> Glyphs.Play
        has("keep both", "compare", "保留两", "比较") -> Glyphs.Copy
        has("skip", "跳过") -> Glyphs.Next
        has("rename", "重命名") -> Glyphs.Rename
        has("rotate", "refresh", "旋转", "刷新") -> Glyphs.Rotate
        has("turn on", "settings", "开启", "设置") -> Glyphs.Gear
        has("cover", "resize") -> if (has("resize")) Glyphs.Resize else Glyphs.Image
        has("create", "new", "创建", "新建") -> Glyphs.Plus
        has("up") && l.length == 2 -> Glyphs.Back
        has("pdf") -> Glyphs.Document
        has("details", "info", "详情", "信息") -> Glyphs.Info
        has("vault", "保险") -> Glyphs.Lock
        has("hide", "hidden", "隐藏") -> Glyphs.EyeOff
        has("playlist", "播放列表") -> Glyphs.Playlist
        has("list", "列表") -> Glyphs.Rows
        has("grid", "网格") -> Glyphs.Grid
        has("audio", "音频") -> Glyphs.Audio
        has("editor", "编辑器") -> Glyphs.Edit
        else -> null
    }
}

/** A command as its icon with its word underneath; anything without a fitting icon is words only. */
@Composable
fun IconAct(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = iconFor(label),
) {
    TextButton(onClick, modifier, enabled, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
        androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            if (icon != null) Icon(icon, null)
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
