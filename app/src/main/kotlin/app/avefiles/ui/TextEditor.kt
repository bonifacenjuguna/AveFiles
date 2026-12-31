package app.avefiles.ui

import androidx.activity.compose.BackHandler
import app.avefiles.Words
import app.avefiles.coreWords
import androidx.compose.ui.res.stringResource
import app.avefiles.R

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.avefiles.AveFilesViewModel
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.FileKinds
import app.avefiles.core.FileNames
import app.avefiles.core.TextEdit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MOST_EDIT = 300_000L

/** One file being edited. Held by the view model so turning the phone keeps the work. */
class TextSession(val path: String, text: String, private val bom: Boolean, private val crlf: Boolean, var stamp: Long) {
    var value by mutableStateOf(TextFieldValue(text))
    var saved by mutableStateOf(text)
    var past by mutableStateOf(listOf<TextFieldValue>())
    var future by mutableStateOf(listOf<TextFieldValue>())
    var leaving by mutableStateOf(false)
    private var last = 0L
    val dirty get() = value.text != saved

    fun change(next: TextFieldValue, group: Boolean = true) {
        if (next.text != value.text) {
            val now = System.currentTimeMillis()
            // Quick typing undoes as one step.
            if (!group || past.isEmpty() || now - last > 800) past = (past + value).takeLast(100)
            last = if (group) now else 0
            future = emptyList()
        }
        value = next
    }

    fun undo() { past.lastOrNull()?.let { future = future + value; value = it; past = past.dropLast(1); last = 0 } }
    fun redo() { future.lastOrNull()?.let { past = past + value; value = it; future = future.dropLast(1); last = 0 } }

    fun onDisk() = (if (bom) "\uFEFF" else "") + (if (crlf) value.text.replace("\n", "\r\n") else value.text)

    companion object {
        fun open(file: File): TextSession? {
            if (file.length() > MOST_EDIT) return null
            val stamp = file.lastModified()
            val raw = TextEdit.decode(file.readBytes()) ?: return null
            val body = raw.removePrefix("\uFEFF")
            return TextSession(file.path, body.replace("\r\n", "\n"), body.length < raw.length, "\r\n" in body, stamp)
        }
    }
}

@Composable
fun TextEditor(model: AveFilesViewModel, session: TextSession, close: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("reader", 0) }
    var wrap by remember { mutableStateOf(prefs.getBoolean("wrap", true)) }
    var numbers by remember { mutableStateOf(prefs.getBoolean("numbers", true)) }
    var size by remember { mutableIntStateOf(prefs.getInt("textSize", 14)) }
    var finding by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var going by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var jump by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val down = rememberScrollState()
    val across = rememberScrollState()
    val scope = rememberCoroutineScope()
    val text = session.value.text
    val found = remember(text, query, finding) { if (finding) TextEdit.matches(text, query) else emptyList() }
    var current by remember(query) { mutableIntStateOf(0) }
    val file = File(session.path)
    val json = FileKinds.extensionOf(session.path) == "json"

    fun say(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    fun save(copy: Boolean, then: () -> Unit = {}) {
        if (busy) return
        if (!copy && file.lastModified() != session.stamp) return say(Words.of(R.string.m_3_this_file_changed_elsewhere_sa))
        busy = true
        val snapshot = session.value.text
        val out = session.onDisk()
        scope.launch {
            val target = withContext(Dispatchers.IO) {
                runCatching {
                    // A name with no extension must not end in a dot.
                    val cut = FileNames.stemLength(file.name, false)
                    val to = if (!copy) file else FileNames.free(file.parentFile!!, "${file.name.substring(0, cut)} (${app.avefiles.Words.of(app.avefiles.R.string.name_copy)})${file.name.substring(cut)}", false)
                    TextEdit.safeWrite(to, out)
                    to
                }.getOrNull()
            }
            busy = false
            if (target == null) return@launch say(Words.of(R.string.m_4_could_not_save_the_original_is))
            // A copy leaves the original unsaved, so only a real save clears the warning.
            if (!copy) { session.saved = snapshot; session.stamp = target.lastModified() }
            say(if (copy) Words.of(R.string.m_5_saved, target.name) else Words.of(R.string.m_6_saved))
            model.refresh()
            then()
        }
    }

    fun show(at: Int, length: Int) {
        session.value = session.value.copy(selection = TextRange(at, at + length))
        jump = at
    }

    fun step(by: Int) {
        if (found.isEmpty()) return
        current = (current + by + found.size) % found.size
        show(found[current], query.length)
    }

    fun replace(all: Boolean) {
        if (found.isEmpty()) return
        val next = if (all) text.replace(query, replacement, ignoreCase = true)
        else found[current.coerceAtMost(found.lastIndex)].let { text.replaceRange(it, it + query.length, replacement) }
        session.change(TextFieldValue(next, TextRange(session.value.selection.start.coerceAtMost(next.length))), group = false)
    }

    LaunchedEffect(jump, layout) {
        val at = jump ?: return@LaunchedEffect
        val l = layout ?: return@LaunchedEffect
        val safe = at.coerceAtMost(l.layoutInput.text.length)
        down.animateScrollTo((l.getLineTop(l.getLineForOffset(safe)) - 100).toInt().coerceAtLeast(0))
        if (!wrap) across.animateScrollTo((l.getHorizontalPosition(safe, true) - 100).toInt().coerceAtLeast(0))
        jump = null
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            BarIcon(Glyphs.Back, stringResource(R.string.s_0_back)) { if (session.dirty) session.leaving = true else close() }
            Text(
                (if (session.dirty) "\u2022 " else "") + file.name,
                Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
            )
            BarIcon(Glyphs.Undo, stringResource(R.string.s_24_undo)) { session.undo() }
            BarIcon(Glyphs.Redo, stringResource(R.string.s_25_redo)) { session.redo() }
            BarIcon(Glyphs.Search, stringResource(R.string.s_26_find_and_replace)) { finding = !finding }
            BarIcon(Glyphs.Save, stringResource(R.string.s_27_save)) { if (session.dirty) save(false) }
            Box {
                BarIcon(Glyphs.More, stringResource(R.string.s_3_more)) { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    fun pick(act: () -> Unit) = { menu = false; act() }
                    MenuRow(stringResource(R.string.s_28_save_a_copy), Glyphs.Copy, pick { save(true) })
                    MenuRow(stringResource(R.string.s_29_go_to_line), Glyphs.Down, pick { going = "" })
                    MenuRow(if (wrap) stringResource(R.string.s_30_turn_wrap_off) else stringResource(R.string.s_31_wrap_lines), Glyphs.Rows, pick { wrap = !wrap; prefs.edit().putBoolean("wrap", wrap).apply() })
                    MenuRow(if (numbers) stringResource(R.string.s_32_hide_line_numbers) else stringResource(R.string.s_33_line_numbers), if (numbers) Glyphs.EyeOff else Glyphs.Eye, pick { numbers = !numbers; prefs.edit().putBoolean("numbers", numbers).apply() })
                    MenuRow(Words.of(R.string.m_49_text_size, size), Glyphs.Resize, pick { size = if (size >= 22) 10 else size + 2; prefs.edit().putInt("textSize", size).apply() })
                    if (json) MenuRow(stringResource(R.string.s_34_check_and_format_json), Glyphs.Code, pick {
                        TextEdit.formatJson(text).fold(
                            { session.change(TextFieldValue(it), group = false); say(Words.of(R.string.m_7_valid_json_formatted)) },
                            { say(it.message?.let { m -> coreWords(m) } ?: Words.of(R.string.m_8_not_valid_json)) },
                        )
                    })
                }
            }
        }
        if (finding) {
            BackHandler { finding = false }
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(query, { query = it }, Modifier.weight(1f), placeholder = { Text(stringResource(R.string.ui_find)) }, singleLine = true,
                    suffix = { Text(if (found.isEmpty()) "0" else "${current.coerceAtMost(found.lastIndex) + 1}/${found.size}") })
                BarIcon(Glyphs.Previous, stringResource(R.string.s_35_previous_match)) { step(-1) }
                BarIcon(Glyphs.Next, stringResource(R.string.s_36_next_match)) { step(1) }
            }
            Row(Modifier.padding(start = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(replacement, { replacement = it }, Modifier.weight(1f), placeholder = { Text(stringResource(R.string.ui_replace_with)) }, singleLine = true)
                BarIcon(Glyphs.Check, stringResource(R.string.s_37_replace_this_match), words = true) { replace(false) }
                BarIcon(Glyphs.SelectAll, stringResource(R.string.s_38_replace_all), words = true) { replace(true) }
            }
        }
        val style = TextStyle(MaterialTheme.colorScheme.onSurface, size.sp, fontFamily = FontFamily.Monospace)
        val faint = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
        val mark = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
        val measurer = rememberTextMeasurer()
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val height = constraints.maxHeight
            val tall = maxHeight - 16.dp
            val digits = text.count { it == '\n' }.plus(1).toString().length
            val gutter = with(LocalDensity.current) { measurer.measure("0".repeat(digits), faint).size.width.toDp() } + 12.dp
            Row(Modifier.fillMaxSize().verticalScroll(down).padding(8.dp)) {
                if (numbers) Box(Modifier.width(gutter).drawBehind {
                    val l = layout ?: return@drawBehind
                    val body = l.layoutInput.text
                    var number = 0
                    for (row in 0 until l.lineCount) {
                        val start = l.getLineStart(row)
                        if (start > 0 && body[start - 1] != '\n') continue
                        number++
                        val top = l.getLineTop(row)
                        if (top > down.value + height) break
                        if (l.getLineBottom(row) >= down.value) drawText(measurer.measure(number.toString(), faint), topLeft = androidx.compose.ui.geometry.Offset(0f, top))
                    }
                })
                Box(if (wrap) Modifier.weight(1f) else Modifier.weight(1f).horizontalScroll(across)) {
                    BasicTextField(
                        session.value, { session.change(it) },
                        (if (wrap) Modifier.fillMaxWidth() else Modifier).heightIn(min = tall).drawBehind {
                            val l = layout ?: return@drawBehind
                            val at = found.getOrNull(current) ?: return@drawBehind
                            if (at + query.length <= l.layoutInput.text.length) drawPath(l.getPathForRange(at, at + query.length), mark)
                        },
                        textStyle = style, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        onTextLayout = { layout = it },
                    )
                }
            }
        }
    }

    going?.let { typed ->
        fun go() { typed.toIntOrNull()?.let { show(TextEdit.lineStart(text, it), 0) }; going = null }
        AlertDialog(
            { going = null },
            confirmButton = { IconAct({ go() }, label = stringResource(R.string.s_39_go), icon = Glyphs.Check) },
            dismissButton = { IconAct({ going = null }, label = stringResource(R.string.s_22_cancel)) },
            title = { Text(stringResource(R.string.ui_go_to_line)) },
            text = { OutlinedTextField(typed, { going = it.filter(Char::isDigit) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)) },
        )
    }
    if (session.leaving) AlertDialog(
        { session.leaving = false },
        confirmButton = { IconAct({ session.leaving = false; save(false, close) }, label = stringResource(R.string.s_27_save)) },
        dismissButton = {
            Row {
                IconAct({ close() }, label = stringResource(R.string.s_40_discard), icon = Glyphs.Trash)
                IconAct({ session.leaving = false }, label = stringResource(R.string.s_41_keep_editing), icon = Glyphs.Edit)
            }
        },
        title = { Text(stringResource(R.string.ui_unsaved_changes)) },
        text = { Text(Words.of(R.string.m_50_save_changes_to, file.name)) },
    )
}
