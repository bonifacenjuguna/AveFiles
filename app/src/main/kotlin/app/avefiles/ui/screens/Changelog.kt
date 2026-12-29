package app.avefiles.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import app.avefiles.core.Fuzzy
import app.avefiles.ui.autoFocus
import kotlinx.coroutines.launch
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import app.avefiles.ui.fastScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.ui.WordButton
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.theme.Motion
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private enum class ChangeKind { ADDED, CHANGED, FIXED, REMOVED }

private class Change(val kind: ChangeKind, val text: String)

private class Release(val version: String, val date: LocalDate?, val tested: Boolean, val changes: List<Change>)

/** Reads the copy of CHANGELOG.md kept in assets. Lines that are not a release or a change are skipped. */
private fun parse(lines: List<String>): List<Release> {
    val heading = Regex("""## \[(\d[^\]]*)](?: - (\d{4}-\d{2}-\d{2}))?""")
    val releases = mutableListOf<Release>()
    var version: String? = null
    var date: LocalDate? = null
    var tested = false
    var section = ChangeKind.CHANGED
    var changes = mutableListOf<Change>()
    fun close() {
        version?.let { releases += Release(it, date, tested, changes) }
        changes = mutableListOf()
        tested = false
        section = ChangeKind.CHANGED
    }
    fun kind(word: String) = ChangeKind.entries.firstOrNull { it.name.equals(word, ignoreCase = true) }
    for (line in lines) {
        val found = heading.find(line)
        if (found != null) {
            close()
            version = found.groupValues[1]
            date = runCatching { LocalDate.parse(found.groupValues[2]) }.getOrNull()
        } else if (line.startsWith("### ")) {
            section = kind(line.drop(4).trim()) ?: ChangeKind.CHANGED
        } else if (line.startsWith("- ")) {
            val body = line.drop(2)
            if (body.startsWith("Checked on")) {
                tested = true
                continue
            }
            val named = kind(body.substringBefore(": ", ""))
            val text = if (named == null) body else body.substringAfter(": ").replaceFirstChar { it.uppercase() }
            changes += Change(named ?: section, text)
        }
    }
    close()
    return releases
}

/** A release as listed. While searching, [hits] are the lines that matched. */
private class Listed(val release: Release, val hits: List<Change>)

/** Every word must be found in the version, the day or a line of the release. */
private fun search(releases: List<Release>, days: Map<LocalDate, String>, words: List<String>): List<Listed> = releases.mapNotNull { r ->
    val day = r.date?.let { days[it] }.orEmpty()
    val all = words.all { typed ->
        val word = typed.removePrefix("v").ifEmpty { typed }
        Fuzzy.ranges(word, r.version).isNotEmpty() || Fuzzy.ranges(typed, day).isNotEmpty() ||
            // "1754" for 1.75.4.
            (word.length >= 3 && word.all { it.isDigit() } && word in r.version.substringBefore('-').replace(".", "")) ||
            r.changes.any { Fuzzy.ranges(typed, it.text).isNotEmpty() }
    }
    if (!all) null else Listed(r, r.changes.filter { c -> words.any { Fuzzy.ranges(it, c.text).isNotEmpty() } })
}

/**
 * A ledger of releases: the day stands in the margin and stays while its releases pass,
 * the versions run beside it, and an open release uses the whole width under them.
 */
@Composable
internal fun Changelog(close: () -> Unit) {
    val context = LocalContext.current
    val releases = remember { parse(context.assets.open("changelog.md").bufferedReader().use { it.readLines() }) }
    var opened by remember { mutableStateOf(setOfNotNull(releases.firstOrNull()?.version)) }
    var query by remember { mutableStateOf<String?>(null) }
    val words = Fuzzy.tokens(query.orEmpty())
    // Days can be searched by number, short month or full month.
    val days = remember {
        val long = DateTimeFormatter.ofPattern("d MMM MMMM yyyy", Words.locale())
        releases.mapNotNull { it.date }.distinct().associateWith { long.format(it) }
    }
    val shown = remember(words) { if (words.isEmpty()) releases.map { Listed(it, emptyList()) } else search(releases, days, words) }
    // Results have their own place, so closing the search returns to where the reader was.
    val browse = rememberLazyListState()
    val results = rememberLazyListState()
    val list = if (words.isEmpty()) browse else results
    LaunchedEffect(words) { results.scrollToItem(0) }
    fun startsDay(i: Int) = i == 0 || shown[i].release.date != shown[i - 1].release.date
    fun closeSearch() { query = null }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            BackHandler(enabled = query != null) { closeSearch() }
            Column(Modifier.safeDrawingPadding()) {
                WordButton(close, Glyphs.Back, stringResource(R.string.s_0_back))
                SearchTitle(query, { query = it }, ::closeSearch)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (shown.isEmpty()) Text(
                    stringResource(R.string.ui_nothing_found), Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else Ledger(shown, list, words, opened, releases.first().date, ::startsDay) { version ->
                    opened = if (version in opened) opened - version else opened + version
                }
            }
        }
    }
}

/** The page name with a search button, which turns into a search pill. */
@Composable
private fun SearchTitle(query: String?, type: (String) -> Unit, close: () -> Unit) {
    val focus = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(start = 24.dp, end = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (query == null) {
            Text(stringResource(R.string.cl_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            WordButton({ type("") }, Glyphs.Search, stringResource(R.string.find), words = false)
        } else OutlinedTextField(
            query, type, Modifier.weight(1f).padding(end = 12.dp).autoFocus(), singleLine = true, shape = CircleShape,
            placeholder = { Text(stringResource(R.string.find)) },
            leadingIcon = { Icon(Glyphs.Search, null, Modifier.size(20.dp)) },
            trailingIcon = { IconButton(close) { Icon(Glyphs.Close, stringResource(R.string.close), Modifier.size(20.dp)) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )
    }
}

@Composable
private fun Ledger(
    shown: List<Listed>, list: LazyListState, words: List<String>, opened: Set<String>, latest: LocalDate?,
    startsDay: (Int) -> Boolean, toggle: (String) -> Unit,
) {
    val top by remember(list) { derivedStateOf { list.firstVisibleItemIndex } }
    val header = with(LocalDensity.current) { HEADER.roundToPx() }
    // True once the top release's own version line has gone and only its notes are left.
    val deep by remember(list) { derivedStateOf { list.firstVisibleItemScrollOffset > header } }
    var marginHeight by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    fun isOpen(found: Listed) = found.release.version in opened || found.hits.isNotEmpty()
    // The index can be one step behind while the results change.
    val first = shown.getOrNull(top) ?: shown.last()
    Box(Modifier.fillMaxSize().clipToBounds()) {
        LazyColumn(Modifier.fillMaxSize().fastScroll(list), state = list, contentPadding = PaddingValues(bottom = 32.dp)) {
            itemsIndexed(shown, key = { _, f -> f.release.version }) { i, found ->
                if (i > 0 && startsDay(i)) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.outlineVariant)
                val full = found.release.version in opened
                ReleaseRow(
                    found.release, newest = words.isEmpty() && i == 0, open = full,
                    lines = if (full) found.release.changes else found.hits, words = words,
                    // The pinned copy stands in for the day at the top, unless that release is open.
                    dayStart = startsDay(i), showDay = i > top || isOpen(found), latest = latest,
                ) { toggle(found.release.version) }
            }
        }
        val date = first.release.date
        if (date != null && !isOpen(first)) DayMark(
            date, latest,
            // The next day, or the next open release's notes, push the day out of the way.
            Modifier.offset {
                val next = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index > top && it.index < shown.size && (startsDay(it.index) || isOpen(shown[it.index])) }
                val edge = next?.let { it.offset + if (startsDay(it.index)) 0 else header }
                IntOffset(0, if (edge == null) 0 else minOf(0, edge - marginHeight))
            }.onSizeChanged { marginHeight = it.height }.padding(start = 24.dp, top = ROW_TOP),
        )
        // Deep inside long notes, a slim line says whose they are. A tap returns to the top of them.
        if (isOpen(first) && deep) Surface(Modifier.fillMaxWidth().clickable { scope.launch { list.animateScrollToItem(top) } }) {
            Column {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(first.release.version, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val brief = remember { DateTimeFormatter.ofPattern("d MMM", Words.locale()) }
                    Text(date?.let(brief::format).orEmpty(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

private val ROW_TOP = 16.dp
private val MARGIN = 56.dp
// How tall a release is when closed.
private val HEADER = 64.dp

/** The day, large, with its month under it, and the year once it differs from the newest. */
@Composable
private fun DayMark(date: LocalDate, latest: LocalDate?, modifier: Modifier) {
    val month = remember(date) { DateTimeFormatter.ofPattern("LLL", Words.locale()).format(date) }
    Column(modifier.width(MARGIN)) {
        Text("${date.dayOfMonth}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Light)
        val soft = MaterialTheme.colorScheme.onSurfaceVariant
        Text(month, style = MaterialTheme.typography.labelMedium, color = soft)
        if (date.year != latest?.year) Text("${date.year}", style = MaterialTheme.typography.labelSmall, color = soft)
    }
}

@Composable
private fun ReleaseRow(
    release: Release, newest: Boolean, open: Boolean, lines: List<Change>, words: List<String>,
    dayStart: Boolean, showDay: Boolean, latest: LocalDate?, toggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val number = release.version.substringBefore('-')
    val stage = release.version.substringAfter('-', "")
    Column(
        Modifier.fillMaxWidth().clickable(onClick = toggle).animateContentSize(Motion.smooth())
            // The extra room on the right is the scroll handle's.
            .padding(start = 24.dp, end = 32.dp, top = ROW_TOP, bottom = ROW_TOP),
    ) {
        Row {
            // Hidden rather than removed, so the row keeps its height and is still read out.
            val date = release.date
            if (date != null && dayStart) DayMark(date, latest, Modifier.alpha(if (showDay) 1f else 0f))
            else Spacer(Modifier.width(MARGIN))
            Row(Modifier.padding(start = 12.dp)) {
                Text(
                    number, Modifier.alignByBaseline(),
                    style = if (newest) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge,
                    fontWeight = if (newest || open) FontWeight.Bold else FontWeight.Normal,
                )
                if (stage.isNotEmpty()) Text(
                    stage, Modifier.alignByBaseline().padding(start = 6.dp),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant,
                )
            }
        }
        // Notes start at the left edge and run the whole width.
        lines.groupBy { it.kind }.toSortedMap().forEach { (kind, changes) ->
            val (icon, name) = when (kind) {
                ChangeKind.ADDED -> Glyphs.Plus to R.string.cl_added
                ChangeKind.CHANGED -> Glyphs.Edit to R.string.cl_changed
                ChangeKind.FIXED -> Glyphs.Check to R.string.cl_fixed
                ChangeKind.REMOVED -> Glyphs.Trash to R.string.cl_removed
            }
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(16.dp), tint = colors.primary)
                Text(stringResource(name), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall, color = colors.primary)
            }
            changes.forEach { Text(marked(it.text, words, colors.primary), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium) }
        }
        if (open && release.tested) Text(
            stringResource(R.string.cl_tested), Modifier.padding(top = 18.dp),
            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
        )
    }
}

/** The searched words stand out in the line. */
private fun marked(text: String, words: List<String>, colour: Color) = buildAnnotatedString {
    append(text)
    words.forEach { word ->
        Fuzzy.ranges(word, text).forEach { addStyle(SpanStyle(color = colour, fontWeight = FontWeight.Bold), it.first, it.last + 1) }
    }
}
