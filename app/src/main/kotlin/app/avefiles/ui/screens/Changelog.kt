package app.avefiles.ui.screens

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

/**
 * A ledger of releases: the day stands in the margin and stays while its releases pass,
 * the versions run beside it. Only the newest starts open; a tap opens or closes any other.
 */
@Composable
internal fun Changelog(close: () -> Unit) {
    val context = LocalContext.current
    val releases = remember { parse(context.assets.open("changelog.md").bufferedReader().use { it.readLines() }) }
    var opened by remember { mutableStateOf(setOfNotNull(releases.firstOrNull()?.version)) }
    val list = rememberLazyListState()
    val top by remember { derivedStateOf { list.firstVisibleItemIndex } }
    var marginHeight by remember { mutableIntStateOf(0) }
    fun startsDay(i: Int) = i == 0 || releases[i].date != releases[i - 1].date
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                WordButton(close, Glyphs.Back, stringResource(R.string.s_0_back))
                Text(stringResource(R.string.cl_title), Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), style = MaterialTheme.typography.headlineMedium)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.fillMaxSize().clipToBounds()) {
                    LazyColumn(Modifier.fillMaxSize().fastScroll(list), state = list, contentPadding = PaddingValues(bottom = 32.dp)) {
                        itemsIndexed(releases, key = { _, r -> r.version }) { i, release ->
                            if (i > 0 && startsDay(i)) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ReleaseRow(
                                release, newest = i == 0, open = release.version in opened,
                                // The pinned copy stands in for the day at the top.
                                dayStart = startsDay(i), showDay = i > top, latest = releases.first().date,
                            ) { opened = if (release.version in opened) opened - release.version else opened + release.version }
                        }
                    }
                    releases.getOrNull(top)?.date?.let { date ->
                        DayMark(
                            date, releases.first().date,
                            // The next day pushes this one out as it arrives.
                            Modifier.offset {
                                val next = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index > top && startsDay(it.index) }
                                IntOffset(0, if (next == null) 0 else minOf(0, next.offset - marginHeight))
                            }.onSizeChanged { marginHeight = it.height }.padding(start = 24.dp, top = ROW_TOP),
                        )
                    }
                }
            }
        }
    }
}

private val ROW_TOP = 16.dp
private val MARGIN = 56.dp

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
private fun ReleaseRow(release: Release, newest: Boolean, open: Boolean, dayStart: Boolean, showDay: Boolean, latest: LocalDate?, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val number = release.version.substringBefore('-')
    val stage = release.version.substringAfter('-', "")
    Row(Modifier.fillMaxWidth().clickable(onClick = toggle).padding(start = 24.dp, end = 32.dp, top = ROW_TOP, bottom = ROW_TOP)) {
        // Hidden rather than removed, so a screen reader still hears each day.
        val date = release.date
        if (date != null && dayStart) DayMark(date, latest, Modifier.alpha(if (showDay) 1f else 0f))
        else Spacer(Modifier.width(MARGIN))
        Column(Modifier.weight(1f).padding(start = 12.dp).animateContentSize(Motion.smooth())) {
            Row {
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
            if (open) {
                release.changes.groupBy { it.kind }.toSortedMap().forEach { (kind, changes) ->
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
                    changes.forEach { Text(it.text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium) }
                }
                if (release.tested) Text(
                    stringResource(R.string.cl_tested), Modifier.padding(top = 18.dp),
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                )
            }
        }
    }
}
