@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.aveonix.app.ui.actions
import androidx.compose.ui.res.stringResource
import com.aveonix.app.R

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.aveonix.app.AveonixViewModel
import com.aveonix.app.ImageTool
import com.aveonix.app.data.*
import com.aveonix.app.ui.SeekBar
import com.aveonix.app.ui.icons.Glyphs
import com.aveonix.app.ui.screens.Photos
import com.aveonix.app.ui.screens.Thumb
import com.aveonix.core.FileNames
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.*

private class Outcome(val made: List<File>, val failed: List<String>, val before: Long, val stopped: Boolean)

/** One sheet for the three picture tools: the pictures, the choices, then progress and the result. */
@Composable
fun ImageSheet(model: AveonixViewModel, tool: ImageTool, paths: List<String>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember(tool, paths) { mutableStateOf(paths.map(::File)) }
    var rule by remember { mutableStateOf(PictureRule()) }
    var pdf by remember { mutableStateOf(PdfRule()) }
    var job by remember { mutableStateOf<Job?>(null) }
    var at by remember { mutableIntStateOf(0) }
    var outcome by remember(tool, paths) { mutableStateOf<Outcome?>(null) }
    var adding by remember { mutableStateOf(false) }
    val running = job != null
    val busy = rememberUpdatedState(running)
    val colors = MaterialTheme.colorScheme
    fun size(bytes: Long) = Formatter.formatFileSize(context, bytes)
    val close = { if (!busy.value) model.imageTool = null }

    val view = LocalView.current
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }

    fun start() {
        job = scope.launch {
            val source = files
            val made = mutableListOf<File>()
            val failed = mutableListOf<String>()
            var stopped = false
            try {
                withContext(Dispatchers.IO) {
                    if (tool == ImageTool.PDF) {
                        try {
                            savePdf(context, source, pdf) { at = it; isActive }?.let(made::add)
                        } catch (e: Exception) {
                            failed += "PDF: ${e.message ?: com.aveonix.app.Words.of(com.aveonix.app.R.string.z_nosave)}"
                        } catch (_: OutOfMemoryError) {
                            failed += com.aveonix.app.Words.of(com.aveonix.app.R.string.pdf_memory)
                        }
                    } else source.forEachIndexed { i, file ->
                        ensureActive()
                        at = i
                        try {
                            made += if (tool == ImageTool.CLEAN) saveClean(file) else saveConverted(file, rule)
                        } catch (_: Exception) {
                            failed += file.name
                        } catch (_: OutOfMemoryError) {
                            failed += file.name
                        }
                    }
                }
            } catch (e: CancellationException) {
                stopped = true
                throw e
            } finally {
                // Whatever was finished before Cancel is still listed and can be undone.
                outcome = Outcome(made.toList(), failed, source.sumOf { it.length() }, stopped)
                job = null
                model.filesMade(made.map { it.path })
            }
        }
    }

    ToolSheet(close, locked = { busy.value }) {
        val count = files.size
        val pictures = com.aveonix.app.Words.of(com.aveonix.app.R.string.c_pictures, count)
        Text(
            when (tool) { ImageTool.RESIZE -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_111_resize_convert); ImageTool.PDF -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_120_images_to_pdf); ImageTool.CLEAN -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_113_remove_details) },
            style = MaterialTheme.typography.titleLarge,
        )
        val done = outcome
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
            Text("$pictures · ${size(files.sumOf { it.length() })}", color = colors.primary)
            if (done == null) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(files, key = { _, f -> f.path }) { i, file ->
                    Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Thumb(model.entry(file), Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)))
                        if (tool == ImageTool.PDF) Text(com.aveonix.app.Words.of(com.aveonix.app.R.string.m_121_page, i + 1), style = MaterialTheme.typography.labelSmall)
                        Row {
                            if (tool == ImageTool.PDF) com.aveonix.app.ui.WordButton({ files = files.toMutableList().also { it.add(i - 1, it.removeAt(i)) } }, Glyphs.Back, stringResource(R.string.s_63_move_earlier), modifier = Modifier.size(36.dp), enabled = i > 0 && !running)
                            com.aveonix.app.ui.WordButton({ files = files - file }, Glyphs.Close, stringResource(R.string.s_64_leave_out), modifier = Modifier.size(36.dp), enabled = count > 1 && !running)
                        }
                    }
                }
                item { com.aveonix.app.ui.WordButton({ adding = true }, Glyphs.Plus, stringResource(R.string.s_65_add_pictures), modifier = Modifier.size(72.dp), enabled = !running) }
            }
            when {
                done != null -> {
                    val after = done.made.sumOf { it.length() }
                    Text(
                        when { done.stopped -> com.aveonix.app.Words.of(com.aveonix.app.R.string.w_stopped); done.made.isEmpty() -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_122_nothing_was_saved); else -> com.aveonix.app.Words.of(com.aveonix.app.R.string.x_saved_files, done.made.size) },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    if (done.made.isNotEmpty()) {
                        Text(com.aveonix.app.Words.of(com.aveonix.app.R.string.z_before, size(done.before), size(after)), color = colors.onSurfaceVariant)
                        Text(com.aveonix.app.Words.of(com.aveonix.app.R.string.m_123_in_originals_are_unchanged, done.made.first().parent), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    done.failed.forEach { Text(com.aveonix.app.Words.of(com.aveonix.app.R.string.m_124_couldn_u2019t_do, it), color = colors.error) }
                }
                tool == ImageTool.RESIZE -> {
                    Picks(com.aveonix.app.Words.of(com.aveonix.app.R.string.w_format), listOf(PictureFormat.KEEP to com.aveonix.app.Words.of(com.aveonix.app.R.string.w_keep), PictureFormat.JPG to "JPG", PictureFormat.PNG to "PNG", PictureFormat.WEBP to "WebP"), rule.format) { rule = rule.copy(format = it) }
                    Picks(com.aveonix.app.Words.of(com.aveonix.app.R.string.w_scale), listOf(100 to "100%", 75 to "75%", 50 to "50%", 25 to "25%"), rule.percent) { rule = rule.copy(percent = it) }
                    Picks(com.aveonix.app.Words.of(com.aveonix.app.R.string.m_125_max_side), listOf(0 to com.aveonix.app.Words.of(com.aveonix.app.R.string.w_any), 3840 to "3840", 1920 to "1920", 1280 to "1280", 800 to "800"), rule.longest) { rule = rule.copy(longest = it) }
                    if (rule.format != PictureFormat.PNG) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.ui_quality), Modifier.width(76.dp))
                        SeekBar(rule.quality.toFloat(), { rule = rule.copy(quality = it.roundToInt()) }, Modifier.weight(1f), 30f..100f)
                        Text("${rule.quality}%", Modifier.padding(start = 10.dp))
                    }
                    // A real trial on the first picture, after the finger rests.
                    val trial by produceState(com.aveonix.app.Words.of(com.aveonix.app.R.string.m_126_working_out_the_size_u2026), rule, files.first()) {
                        value = com.aveonix.app.Words.of(com.aveonix.app.R.string.m_126_working_out_the_size_u2026)
                        delay(350)
                        value = withContext(Dispatchers.IO) {
                            try {
                                com.aveonix.app.Words.of(com.aveonix.app.R.string.m_127_first_picture_u2192, size(files.first().length()), size(convert(files.first(), rule).first.size.toLong()))
                            } catch (_: Exception) { com.aveonix.app.Words.of(com.aveonix.app.R.string.m_128_can_u2019t_preview_the_first_p) } catch (_: OutOfMemoryError) { com.aveonix.app.Words.of(com.aveonix.app.R.string.m_129_too_large_to_preview) }
                        }
                    }
                    Text(trial, color = colors.onSurfaceVariant)
                    Text(stringResource(R.string.ui_new_copies_carry_no_location_or_camera_d), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                tool == ImageTool.PDF -> {
                    Field(pdf.name, stringResource(R.string.s_66_file_name)) { pdf = pdf.copy(name = it) }
                    Picks(com.aveonix.app.Words.of(com.aveonix.app.R.string.w_page), listOf(PagePaper.A4 to "A4", PagePaper.LETTER to com.aveonix.app.Words.of(com.aveonix.app.R.string.w_letter), PagePaper.PICTURE to com.aveonix.app.Words.of(com.aveonix.app.R.string.m_130_fit_picture)), pdf.paper) { pdf = pdf.copy(paper = it) }
                    Picks(com.aveonix.app.Words.of(com.aveonix.app.R.string.w_margin), listOf(0 to com.aveonix.app.Words.of(com.aveonix.app.R.string.w_none), 18 to com.aveonix.app.Words.of(com.aveonix.app.R.string.w_small), 54 to com.aveonix.app.Words.of(com.aveonix.app.R.string.w_wide)), pdf.margin) { pdf = pdf.copy(margin = it) }
                    Picks(com.aveonix.app.Words.of(com.aveonix.app.R.string.w_detail), listOf(1240 to com.aveonix.app.Words.of(com.aveonix.app.R.string.w_small), 2480 to com.aveonix.app.Words.of(com.aveonix.app.R.string.w_sharp), 0 to com.aveonix.app.Words.of(com.aveonix.app.R.string.w_full)), pdf.longest) { pdf = pdf.copy(longest = it) }
                }
                else -> {
                    val found by produceState<List<Pair<String, List<String>>>?>(null, files) {
                        value = withContext(Dispatchers.IO) { files.map { it.name to hiddenDetails(it) } }
                    }
                    val located = found?.count { "location" in it.second } ?: 0
                    Text(if (found == null) stringResource(R.string.s_67_looking_u2026) else if (located > 0) com.aveonix.app.Words.of(com.aveonix.app.R.string.z_located, located) else stringResource(R.string.s_68_no_locations_found))
                    found?.take(30)?.forEach { (name, details) ->
                        Text("$name: ${details.joinToString().ifEmpty { "nothing obvious" }}", maxLines = 2, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Text(stringResource(R.string.ui_jpg_png_and_webp_picture_quality_is_unto), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        if (running) {
            Text("${at + 1} / $count", Modifier.padding(top = 8.dp))
            LinearProgressIndicator({ (at + 1f) / count }, Modifier.fillMaxWidth().padding(vertical = 6.dp))
            com.aveonix.app.ui.IconAct({ job?.cancel() }, Modifier.align(Alignment.End), label = stringResource(R.string.s_22_cancel))
        } else if (done != null) {
            Row(Modifier.fillMaxWidth(), Arrangement.End) {
                if (done.made.isNotEmpty()) {
                    com.aveonix.app.ui.IconAct({
                        done.made.forEach { it.delete() }
                        model.filesMade(done.made.map { it.path })
                        outcome = null
                    }, label = stringResource(R.string.s_24_undo))
                    com.aveonix.app.ui.IconAct({ shareFiles(context, done.made.map { it.path }) }, label = stringResource(R.string.s_1_share))
                    com.aveonix.app.ui.IconAct({ model.showInFolder(done.made.first()) }, label = stringResource(R.string.s_69_show))
                }
                com.aveonix.app.ui.IconAct(close, label = stringResource(R.string.s_23_done))
            }
        } else Button(
            ::start, Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp),
            enabled = tool != ImageTool.PDF || FileNames.problem(pdf.name.trim()) == null,
        ) { Text(when (tool) { ImageTool.RESIZE -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_131_save, pictures); ImageTool.PDF -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_112_make_pdf); ImageTool.CLEAN -> com.aveonix.app.Words.of(com.aveonix.app.R.string.m_132_save_clean_copies) }) }
    }
    if (adding) Photos({ adding = false }) { more -> adding = false; files = (files + more).distinct() }
}
