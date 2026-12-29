package app.avefiles.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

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

/** Every release on a timeline. Only the newest starts open; a tap opens or closes any other. */
@Composable
internal fun Changelog(close: () -> Unit) {
    val context = LocalContext.current
    val releases = remember { parse(context.assets.open("changelog.md").bufferedReader().use { it.readLines() }) }
    var opened by remember { mutableStateOf(setOfNotNull(releases.firstOrNull()?.version)) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val dates = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Words.locale()) }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                WordButton(close, Glyphs.Back, stringResource(R.string.s_0_back))
                Text(stringResource(R.string.cl_title), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineMedium)
                BuildDays(releases) { index -> scope.launch { list.animateScrollToItem(index) } }
                LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 32.dp)) {
                    itemsIndexed(releases, key = { _, r -> r.version }) { i, release ->
                        ReleaseRow(
                            release, release.date?.format(dates).orEmpty(), release.version in opened,
                            newest = i == 0, last = i == releases.lastIndex,
                        ) { opened = if (release.version in opened) opened - release.version else opened + release.version }
                    }
                }
            }
        }
    }
}

/** One bar for each day of work, taller for more releases. A tap jumps to that day. */
@Composable
private fun BuildDays(releases: List<Release>, jump: (Int) -> Unit) {
    val days = remember(releases) { releases.mapNotNull { it.date }.distinct().sorted().takeLast(10) }
    if (days.isEmpty()) return
    val counts = remember(releases) { releases.groupingBy { it.date }.eachCount() }
    val most = days.maxOf { counts[it] ?: 0 }
    val colors = MaterialTheme.colorScheme
    val spoken = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Words.locale()) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        days.forEach { day ->
            val count = counts[day] ?: 0
            val label = "${day.format(spoken)}, $count"
            Column(
                Modifier.weight(1f).clip(CircleShape).clickable { jump(releases.indexOfFirst { it.date == day }) }
                    .semantics(mergeDescendants = true) { contentDescription = label },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("$count", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Box(Modifier.padding(vertical = 4.dp).width(8.dp).height((8 + 40 * count / most).dp).background(colors.primary, CircleShape))
                Text("${day.dayOfMonth}", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

@Composable
private fun ReleaseRow(release: Release, date: String, open: Boolean, newest: Boolean, last: Boolean, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth()
            // The thread joins one release to the next; the newest has a filled knot.
            .drawBehind {
                val x = 30.dp.toPx()
                val y = 26.dp.toPx()
                drawLine(colors.outlineVariant, Offset(x, if (newest) y else 0f), Offset(x, if (last) y else size.height), 2.dp.toPx())
                if (newest) {
                    drawCircle(colors.primary.copy(alpha = 0.22f), 11.dp.toPx(), Offset(x, y))
                    drawCircle(colors.primary, 6.dp.toPx(), Offset(x, y))
                } else drawCircle(if (open) colors.primary else colors.outline, 4.5.dp.toPx(), Offset(x, y))
            }
            .clickable(interactionSource = null, indication = null, onClick = toggle)
            .animateContentSize(Motion.smooth())
            .padding(start = 56.dp, end = 24.dp, top = 14.dp, bottom = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                release.version, Modifier.weight(1f),
                style = if (newest) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
                fontWeight = if (newest) FontWeight.Bold else FontWeight.Medium,
            )
            Text(date, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
        if (open) {
            release.changes.forEach { change ->
                Row(Modifier.padding(top = 10.dp)) {
                    Box(Modifier.size(24.dp).border(1.dp, colors.outlineVariant, CircleShape), Alignment.Center) {
                        val (icon, name) = when (change.kind) {
                            ChangeKind.ADDED -> Glyphs.Plus to R.string.cl_added
                            ChangeKind.CHANGED -> Glyphs.Edit to R.string.cl_changed
                            ChangeKind.FIXED -> Glyphs.Check to R.string.cl_fixed
                            ChangeKind.REMOVED -> Glyphs.Trash to R.string.cl_removed
                        }
                        Icon(icon, stringResource(name), Modifier.size(13.dp))
                    }
                    Text(change.text, Modifier.padding(start = 12.dp, top = 2.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (release.tested) Text(
                stringResource(R.string.cl_tested), Modifier.padding(start = 36.dp, top = 10.dp),
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
            )
        }
    }
}
