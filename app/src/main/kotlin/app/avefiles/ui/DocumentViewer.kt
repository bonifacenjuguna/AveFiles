package app.avefiles.ui

import app.avefiles.Words

import androidx.compose.ui.res.stringResource
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import android.text.format.Formatter
import app.avefiles.data.shareFiles
import app.avefiles.ui.icons.Glyphs
import app.avefiles.core.DocHtml
import app.avefiles.core.FileNames
import kotlinx.coroutines.launch
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.data.openWithAnotherApp
import app.avefiles.core.DocText
import app.avefiles.core.FileKinds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

fun canViewDocument(name: String) = FileKinds.extensionOf(name).let { it == "pdf" || it == "cbz" || it == "md" || it == "markdown" || it in DocText.extensions }

private enum class Tone(val labelId: Int, val paper: String, val ink: String, val tint: FloatArray?) {
    DAY(R.string.w_day, "#ffffff", "#16161a", null),
    SEPIA(R.string.w_sepia, "#f4ecd8", "#3b2f20", floatArrayOf(0.96f, 0f, 0f, 0f, 0f, 0f, 0.92f, 0f, 0f, 0f, 0f, 0f, 0.83f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)),
    NIGHT(R.string.w_night, "#121216", "#d8d8de", floatArrayOf(-0.85f, 0f, 0f, 0f, 235f, 0f, -0.85f, 0f, 0f, 235f, 0f, 0f, -0.85f, 0f, 235f, 0f, 0f, 0f, 1f, 0f));
    val label: String get() = Words.of(labelId)
}

/** The page number and the file's own menu entry, set by whichever page is showing. */
private class ViewerState {
    var position by mutableStateOf<String?>(null)
    var action by mutableStateOf<Pair<String, () -> Unit>?>(null)
}

@Composable
fun DocumentViewer(model: AveFilesViewModel) {
    val path = model.document ?: return
    val context = LocalContext.current
    val saved = remember { context.getSharedPreferences("reader", 0) }
    var swipe by remember { mutableStateOf(saved.getBoolean("swipe", false)) }
    var tone by remember { mutableStateOf(Tone.entries[saved.getInt("tone", 0).coerceIn(0, 2)]) }
    val editor = model.editor?.takeIf { it.path == path }
    fun closeEditor() { model.editor = null }
    // Back with unsaved work asks first.
    Dialog({ if (editor == null) model.document = null else if (editor.dirty) editor.leaving = true else closeEditor() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // A new file starts with its bar showing.
        var bars by remember(path) { mutableStateOf(true) }
        var source by remember(path) { mutableStateOf(false) }
        var menu by remember { mutableStateOf(false) }
        val state = remember(path) { ViewerState() }
        val toggle = remember(path) { { bars = !bars } }
        val file = File(path)
        val extension = FileKinds.extensionOf(path)
        val markdown = extension == "md" || extension == "markdown"
        val paged = extension == "pdf" || extension == "cbz" || extension in DocText.extensions
        val scope = rememberCoroutineScope()
        // Files lent by another app are temporary copies, so editing them would lose the work.
        val editable = (markdown || FileKinds.isText(file.name)) && !path.startsWith(context.cacheDir.path)
        fun edit() {
            scope.launch {
                val opened = withContext(Dispatchers.IO) { runCatching { TextSession.open(file) }.getOrNull() }
                if (opened != null) model.editor = opened
                else Toast.makeText(context, Words.of(R.string.m_0_only_utf_8_text_up_to_300_kb_c), Toast.LENGTH_LONG).show()
            }
        }
        Immersive(!bars && editor == null)
        Surface(Modifier.fillMaxSize()) {
            if (editor != null) {
                Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) { TextEditor(model, editor, ::closeEditor) }
            } else Column(
                Modifier.windowInsetsPadding(if (bars) WindowInsets.safeDrawing else WindowInsets.displayCutout),
            ) {
                AnimatedVisibility(bars) {
                    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        BarIcon(Glyphs.Back, stringResource(R.string.s_0_back)) { model.document = null }
                        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                            Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                            state.position?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        BarIcon(Glyphs.Share, stringResource(R.string.s_1_share)) {
                            if (!shareFiles(context, listOf(path))) model.show(R.string.share_failed)
                        }
                        if (editable) BarIcon(Glyphs.Edit, stringResource(R.string.s_2_edit)) { edit() }
                        if (paged || markdown) {
                            BarIcon(if (tone == Tone.NIGHT) Glyphs.Moon else if (tone == Tone.SEPIA) Glyphs.Light else Glyphs.Sun, stringResource(R.string.page_colour, tone.label)) {
                                tone = Tone.entries[(tone.ordinal + 1) % 3]
                                saved.edit().putInt("tone", tone.ordinal).apply()
                            }
                        }
                        Box {
                            BarIcon(Glyphs.More, stringResource(R.string.s_3_more)) { menu = true }
                            DropdownMenu(menu, { menu = false }) {
                                fun pick(act: () -> Unit) = { menu = false; act() }
                                MenuRow(stringResource(R.string.s_4_open_with), Glyphs.OpenOut, pick {
                                    if (!openWithAnotherApp(context, model.entry(file))) model.show(R.string.no_app_for_file)
                                })
                                val liked = path in model.favorites
                                MenuRow(stringResource(if (liked) R.string.starred else R.string.favorite), if (liked) Glyphs.StarFilled else Glyphs.Star, pick { model.toggleFavorite(path) })
                                if (paged) MenuRow(if (swipe) stringResource(R.string.s_5_scroll_pages) else stringResource(R.string.s_6_swipe_pages), if (swipe) Glyphs.Rows else Glyphs.Chevron, pick {
                                    swipe = !swipe
                                    saved.edit().putBoolean("swipe", swipe).apply()
                                })
                                if (markdown) MenuRow(if (source) stringResource(R.string.s_7_show_preview) else stringResource(R.string.s_8_show_source), if (source) Glyphs.Eye else Glyphs.Code, pick { source = !source })
                                state.action?.let { (label, act) -> MenuRow(label, Glyphs.Lock, pick(act)) }
                                MenuRow(stringResource(R.string.s_9_details), Glyphs.Info, pick { model.details = path })
                                if (!path.startsWith(context.cacheDir.path)) MenuRow(stringResource(R.string.tg_tags), Glyphs.Tag, pick { model.tagging = listOf(path) })
                                // A file another app lent us is only a temporary copy here.
                                if (!path.startsWith(context.cacheDir.path)) {
                                    MenuRow(stringResource(R.string.action_rename), Glyphs.Rename, pick { model.startNaming(path) })
                                    MenuRow(stringResource(R.string.zip_short), Glyphs.Archive, pick { model.zipping = listOf(path) })
                                    MenuRow(stringResource(R.string.s_10_move_to_vault), Glyphs.Lock, pick { model.document = null; model.moveToVault(listOf(path)) })
                                    MenuRow(stringResource(R.string.s_11_delete), Glyphs.Trash, pick { model.document = null; model.askDelete(setOf(path)) })
                                }
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Column(Modifier.fillMaxSize()) {
                        when {
                            extension == "pdf" -> Pdf(model, path, swipe, tone, state, toggle)
                            markdown -> MarkdownPage(model, path, tone.paper, tone.ink, source, toggle)
                            extension == "cbz" -> Comic(path, swipe, tone, state, toggle)
                            extension in DocText.extensions -> Office(path, swipe, tone, toggle)
                            else -> Other(path, toggle)
                        }
                    }
                }
            }
        }
    }
}

private const val MOST_TEXT = 1_000_000

/** Plain text, whatever it is called. Anything else gets its name and size, never another app. */
@Composable
private fun Other(path: String, onTap: () -> Unit) {
    val read by produceState<Result<List<String>?>?>(null, path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                File(path).reader().use { reader ->
                    val buffer = CharArray(MOST_TEXT)
                    var size = 0
                    while (size < buffer.size) {
                        val n = reader.read(buffer, size, buffer.size - size)
                        if (n < 0) break
                        size += n
                    }
                    val text = String(buffer, 0, size)
                    // Zero bytes or many unreadable characters mean it is not text.
                    val start = text.take(4_000)
                    val odd = start.count { it == '\uFFFD' || (it < ' ' && it !in "\n\r\t\u000C") }
                    if (!FileKinds.isText(File(path).name) && (start.contains('\u0000') || odd > start.length / 20)) null
                    else text.lines()
                }
            }
        }
    }
    val result = read ?: return LinearProgressIndicator(Modifier.fillMaxWidth())
    val lines = result.getOrNull()
    if (result.isFailure) return Problem()
    if (lines == null) {
        val file = File(path)
        Column(
            Modifier.fillMaxSize().onStillTap(onTap).padding(32.dp),
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            Icon(Glyphs.of(FileKinds.of(file.name)), null, Modifier.size(72.dp))
            Text(file.name, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                Words.of(R.string.z_nopreview, Formatter.formatFileSize(LocalContext.current, file.length())),
                Modifier.padding(top = 8.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val list = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().pageScroll(list).documentZoom(path, onTap = onTap), state = list, contentPadding = PaddingValues(12.dp)) {
        items(lines) { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun Problem() = Text(stringResource(R.string.s_12_can_u2019t_show_this_file_it_m), Modifier.padding(16.dp))

@Composable
private fun Office(path: String, swipe: Boolean, tone: Tone, onTap: () -> Unit) {
    val read by produceState<Result<List<String>>?>(null, path) {
        value = withContext(Dispatchers.IO) { runCatching { DocHtml.pages(File(path)) } }
    }
    val pages = read?.getOrNull()
    when {
        read == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        pages.isNullOrEmpty() -> Problem()
        swipe -> {
            val pager = rememberPagerState { pages.size }
            HorizontalPager(pager, Modifier.fillMaxSize()) { Web(pages[it], tone, onTap) }
        }
        else -> Web(pages.joinToString("<hr>"), tone, onTap)
    }
}


/** Scripts, files and the network are all off: the page only draws. Pinch to zoom. */
@Composable
private fun Web(body: String, tone: Tone, onTap: () -> Unit) {
    val html = "<meta name=viewport content='width=device-width'><style>body{margin:12px;background:${tone.paper};color:${tone.ink};overflow-wrap:anywhere}" +
        "table{border-collapse:collapse}td,th{border:1px solid #8886;padding:4px 6px}.sheet{white-space:nowrap}" +
        ".slide{position:relative;width:100%;overflow:hidden;border:1px solid #8886}</style>$body"
    WebPage(
        onTap,
        {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
        },
    ) { if (it.tag != html) { it.tag = html; it.loadDataWithBaseURL(null, html, "text/html", "utf-8", null) } }
}

private fun renderer(file: File) = PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))

/** Saves a copy of [source], unlocked with [old] and then locked with [new] if one is given. */
private fun rewrite(context: Context, source: File, old: String, new: String?, target: File) {
    PDFBoxResourceLoader.init(context.applicationContext)
    PDDocument.load(source, old, MemoryUsageSetting.setupTempFileOnly()).use { pdf ->
        pdf.isAllSecurityToBeRemoved = new == null
        if (new != null) {
            pdf.protect(StandardProtectionPolicy(new, new, AccessPermission()).apply {
                encryptionKeyLength = 256
                setPreferAES(true)
            })
        }
        pdf.save(target)
    }
}

@Composable
private fun Pdf(model: AveFilesViewModel, path: String, swipe: Boolean, tone: Tone, state: ViewerState, onTap: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = File(path)
    var password by remember(path) { mutableStateOf("") }
    var opened by remember(path) { mutableStateOf(runCatching { renderer(source) }.getOrNull()) }
    var wrong by remember(path) { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val pdf = opened
    if (pdf == null) {
        PasswordField(if (wrong) stringResource(R.string.s_13_wrong_password_or_a_damaged_fi) else stringResource(R.string.s_14_this_pdf_needs_a_password), stringResource(R.string.s_15_unlock)) { typed ->
            scope.launch {
                opened = withContext(Dispatchers.IO) {
                    var plain: File? = null
                    // The unlocked copy is removed at once; the open file stays readable until closed.
                    runCatching {
                        val copy = File.createTempFile("unlocked", ".pdf", context.cacheDir).also { plain = it }
                        rewrite(context, source, typed, null, copy)
                        renderer(copy)
                    }.getOrNull().also { plain?.delete() }
                }
                password = typed
                wrong = opened == null
            }
        }
        return
    }
    val lock = remember(pdf) { Any() }
    var closed by remember(pdf) { mutableStateOf(false) }
    DisposableEffect(pdf) { onDispose { synchronized(lock) { closed = true; pdf.close() } } }
    fun copy(new: String?, label: String) {
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                val target = FileNames.free(source.parentFile!!, "${source.nameWithoutExtension} ($label) - AveFiles.pdf", false)
                runCatching { rewrite(context, source, password, new, target) }.onFailure { target.delete() }.isSuccess
            }
            Toast.makeText(context, if (saved) Words.of(R.string.m_1_saved_a_copy_beside_the_origin) else Words.of(R.string.m_2_could_not_save_the_copy), Toast.LENGTH_LONG).show()
            if (saved) model.refresh()
        }
    }
    DisposableEffect(password) {
        state.action = if (password.isEmpty()) Words.of(R.string.m_46_set_password) to { asking = !asking }
        else Words.of(R.string.m_47_save_without_password) to { copy(null, app.avefiles.Words.of(app.avefiles.R.string.name_unlocked)) }
        onDispose { state.action = null }
    }
    if (asking) PasswordField(stringResource(R.string.s_16_new_password_for_a_copy), stringResource(R.string.s_17_lock)) { asking = false; copy(it, app.avefiles.Words.of(app.avefiles.R.string.name_locked)) }
    Pages(pdf.pageCount, path, swipe, tone, state, onTap) { index ->
        synchronized(lock) {
            if (closed) return@synchronized null
            pdf.openPage(index).use { page ->
                // Sharp enough to zoom; very long pages are narrowed instead of squashed.
                val width = minOf(2400L, 5120L * page.width / page.height.coerceAtLeast(1)).toInt().coerceAtLeast(1)
                val height = (width.toLong() * page.height / page.width).toInt().coerceIn(1, 5120)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(Color.WHITE)
                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    }
}

@Composable
private fun PasswordField(title: String, action: String, done: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(Modifier.padding(16.dp)) {
        OutlinedTextField(text, { text = it }, label = { Text(title) }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        Button({ done(text) }, enabled = text.isNotEmpty()) { Text(action) }
    }
}

@Composable
private fun Comic(path: String, swipe: Boolean, tone: Tone, state: ViewerState, onTap: () -> Unit) {
    val names = remember(path) {
        runCatching {
            app.avefiles.core.Zips.open(File(path)).use { zip ->
                zip.entries().asSequence().map { it.name }
                    .filter { FileKinds.extensionOf(it) in setOf("jpg", "jpeg", "png", "webp", "gif") }.sorted().toList()
            }
        }.getOrDefault(emptyList())
    }
    if (names.isEmpty()) return Problem()
    Pages(names.size, path, swipe, tone, state, onTap) { index ->
        app.avefiles.core.Zips.open(File(path)).use { zip ->
            fun open() = zip.getInputStream(zip.getEntry(names[index]))
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, options) }
            options.inSampleSize = 1
            while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 4096) options.inSampleSize *= 2
            options.inJustDecodeBounds = false
            open().use { BitmapFactory.decodeStream(it, null, options) }
        }
    }
}

/** Scroll or swipe, with a page counter. Reopens where the person left off. */
@Composable
private fun Pages(count: Int, key: String, swipe: Boolean, tone: Tone, state: ViewerState, onTap: () -> Unit, load: (Int) -> Bitmap?) {
    val context = LocalContext.current
    val saved = remember { context.getSharedPreferences("reader", 0) }
    var at by remember(key) { mutableIntStateOf(saved.getInt("at:${key.hashCode()}", 0).coerceIn(0, maxOf(count - 1, 0))) }
    val sheet: @Composable (Int) -> Unit = { index ->
        val page by produceState<Bitmap?>(null, key, index) {
            value = withContext(Dispatchers.IO) { runCatching { load(index) }.getOrNull() }
        }
        val shown = page
        if (shown == null) Box(Modifier.fillMaxWidth().height(400.dp))
        else Image(
            shown.asImageBitmap(), Words.of(R.string.m_48_page, index + 1), Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth,
            colorFilter = tone.tint?.let { ColorFilter.colorMatrix(ColorMatrix(it)) },
        )
    }
    fun keep(index: Int) {
        at = index
        saved.edit().putInt("at:${key.hashCode()}", index).apply()
    }
    SideEffect { state.position = "${at + 1} / $count" }
    if (swipe) {
        val pager = rememberPagerState(at) { count }
        LaunchedEffect(pager.settledPage) { keep(pager.settledPage) }
        HorizontalPager(pager, Modifier.fillMaxSize()) {
            // Each page starts unzoomed once it has been swiped away.
            Box(Modifier.fillMaxSize().documentZoom(pager.settledPage == it, scrolls = false, onTap = onTap), Alignment.Center) { sheet(it) }
        }
    } else {
        val list = rememberLazyListState(at)
        LaunchedEffect(list.firstVisibleItemIndex) { keep(list.firstVisibleItemIndex) }
        LazyColumn(Modifier.fillMaxSize().pageScroll(list).documentZoom(key, onTap = onTap), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) { items(count) { sheet(it) } }
    }
}
