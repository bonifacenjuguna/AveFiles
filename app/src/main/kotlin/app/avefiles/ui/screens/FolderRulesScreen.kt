package app.avefiles.ui.screens

import android.content.Context
import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.*
import app.avefiles.ui.icons.Glyphs
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

private class RuleStore(context: Context) {
    private val prefs = context.getSharedPreferences("avefiles_rules", Context.MODE_PRIVATE)
    private fun array(key: String) = runCatching { JSONArray(prefs.getString(key, "[]")) }.getOrDefault(JSONArray())

    fun rules(): List<Rule> = array("rules").let { a ->
        List(a.length()) { i ->
            a.getJSONObject(i).run {
                Rule(getLong("id"), getString("name"), getString("from"), getString("to"), getString("types"),
                    getString("contains"), getInt("min"), getInt("days"), getBoolean("on"))
            }
        }
    }

    fun save(rules: List<Rule>) = prefs.edit().putString("rules", JSONArray(rules.map {
        JSONObject().put("id", it.id).put("name", it.name).put("from", it.from).put("to", it.to).put("types", it.types)
            .put("contains", it.contains).put("min", it.minMb).put("days", it.olderDays).put("on", it.on)
    }).toString()).apply()

    fun last(): List<Pair<File, File>> = array("last").let { a ->
        List(a.length()) { i -> a.getJSONArray(i).let { File(it.getString(0)) to File(it.getString(1)) } }
    }

    fun remember(done: List<Pair<File, File>>) =
        prefs.edit().putString("last", JSONArray(done.map { JSONArray().put(it.first.path).put(it.second.path) }).toString()).apply()

    var onOpen: Boolean
        get() = prefs.getBoolean("open", true)
        set(value) = prefs.edit().putBoolean("open", value).apply()
}

private val root: File get() = Environment.getExternalStorageDirectory()

private val templates = listOf(
    Rule(0, ""),
    Rule(0, "", to = "Pictures", types = "jpg,jpeg,png,webp,heic,gif"),
    Rule(0, "", to = "Movies", types = "mp4,mkv,webm,mov"),
    Rule(0, "", to = "Music", types = "mp3,m4a,flac,ogg,wav"),
    Rule(0, "", to = "Download/Installers", types = "apk", olderDays = 7),
)

@Composable
private fun Window(title: String, close: () -> Unit, actions: @Composable RowScope.() -> Unit, body: @Composable ColumnScope.() -> Unit) {
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(close) { Icon(Glyphs.Close, Words.of(R.string.fr_close)) }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    actions()
                }
                body()
            }
        }
    }
}

@Composable
fun FolderRulesScreen(model: AveFilesViewModel, close: () -> Unit) {
    val store = RuleStore(LocalContext.current)
    var rules by remember { mutableStateOf(store.rules()) }
    var editing by remember { mutableStateOf<Rule?>(null) }
    var review by remember { mutableStateOf<List<Planned>?>(null) }
    var last by remember { mutableStateOf(store.last()) }
    var onOpen by remember { mutableStateOf(store.onOpen) }
    var note by remember { mutableStateOf("") }
    fun keep(next: List<Rule>) { rules = next; store.save(next) }

    Window(Words.of(R.string.fr_title), close, {
        if (last.isNotEmpty()) IconButton({
            note = Words.of(R.string.fr_restored).format(FolderRules.undo(last), last.size)
            last = emptyList(); store.remember(last); model.refresh()
        }) { Icon(Glyphs.Undo, Words.of(R.string.fr_undo)) }
        IconButton({
            val plan = FolderRules.plan(root, rules)
            if (plan.isEmpty()) note = Words.of(R.string.fr_none) else review = plan
        }) { Icon(Glyphs.Play, Words.of(R.string.fr_run)) }
        IconButton({ editing = Rule(System.currentTimeMillis(), "") }) { Icon(Glyphs.Plus, Words.of(R.string.fr_new)) }
    }) {
        ListItem({ Text(Words.of(R.string.fr_open)) }, supportingContent = { Text(Words.of(R.string.fr_open_sub)) },
            trailingContent = { Switch(onOpen, { onOpen = it; store.onOpen = it }) })
        if (note.isNotEmpty()) Text(note, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.primary)
        LazyColumn(Modifier.weight(1f)) {
            val waiting = FolderRules.plan(root, rules).groupingBy { it.rule.id }.eachCount()
            items(rules, key = { it.id }) { rule ->
                val at = rules.indexOf(rule)
                ListItem(
                    { Text(rule.name) }, Modifier.clickable { editing = rule },
                    supportingContent = { Text(Words.of(R.string.fr_route).format(rule.from, rule.to) + " · " + Words.of(R.string.fr_waiting).format(waiting[rule.id] ?: 0)) },
                    leadingContent = { Switch(rule.on, { on -> keep(rules.map { if (it.id == rule.id) it.copy(on = on) else it }) }) },
                    trailingContent = {
                        if (at > 0) IconButton({ keep(rules.toMutableList().also { it.add(at - 1, it.removeAt(at)) }) }) {
                            Icon(Glyphs.Sort, Words.of(R.string.fr_up))
                        }
                    },
                )
            }
            item { Text(Words.of(R.string.fr_templates), Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp), color = MaterialTheme.colorScheme.primary) }
            items(templates) { t ->
                ListItem({ Text(Words.of(R.string.fr_route).format(t.types.substringBefore(',').uppercase(), t.to)) }, Modifier.clickable { editing = t.copy(id = System.currentTimeMillis(), name = Words.of(R.string.fr_route).format(t.types.substringBefore(',').uppercase(), t.to)) },
                    leadingContent = { Icon(Glyphs.Folder, null) })
            }
        }
    }
    editing?.let { rule ->
        RuleEditor(rule, rules.any { it.id == rule.id }, { editing = null },
            delete = { keep(rules.filter { it.id != rule.id }); editing = null },
            save = { saved ->
                keep(if (rules.any { it.id == saved.id }) rules.map { if (it.id == saved.id) saved else it } else rules + saved)
                editing = null
            })
    }
    review?.let { plan -> Review(plan, { review = null }) { done -> review = null; last = done; note = Words.of(R.string.fr_moved).format(done.size); model.refresh() } }
}

@Composable
private fun RuleEditor(start: Rule, exists: Boolean, close: () -> Unit, delete: () -> Unit, save: (Rule) -> Unit) {
    var rule by remember { mutableStateOf(start) }
    var browsing by remember { mutableStateOf("") }
    val from = FolderRules.inside(root, rule.from)
    val to = FolderRules.inside(root, rule.to)
    val valid = rule.name.isNotBlank() && from != null && to != null && from != to
    Window(if (exists) Words.of(R.string.fr_edit) else Words.of(R.string.fr_new), close, {
        if (exists) IconButton(delete) { Icon(Glyphs.Trash, Words.of(R.string.fr_delete)) }
        IconButton({ save(rule) }, enabled = valid) { Icon(Glyphs.Check, Words.of(R.string.fr_save)) }
    }) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun field(label: String, value: String, browse: String? = null, change: (String) -> Unit) =
                OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
                    trailingIcon = browse?.let { key -> { IconButton({ browsing = key }) { Icon(Glyphs.Folder, Words.of(R.string.fr_browse)) } } })
            field(Words.of(R.string.fr_name), rule.name) { rule = rule.copy(name = it) }
            field(Words.of(R.string.fr_from), rule.from, "from") { rule = rule.copy(from = it) }
            field(Words.of(R.string.fr_to), rule.to, "to") { rule = rule.copy(to = it) }
            field(Words.of(R.string.fr_types), rule.types) { rule = rule.copy(types = it) }
            field(Words.of(R.string.fr_contains), rule.contains) { rule = rule.copy(contains = it) }
            field(Words.of(R.string.fr_size), rule.minMb.takeIf { it > 0 }?.toString().orEmpty()) { rule = rule.copy(minMb = it.toIntOrNull() ?: 0) }
            field(Words.of(R.string.fr_days), rule.olderDays.takeIf { it > 0 }?.toString().orEmpty()) { rule = rule.copy(olderDays = it.toIntOrNull() ?: 0) }
            Text(if (valid) Words.of(R.string.fr_match).format(FolderRules.plan(root, listOf(rule.copy(on = true))).size) else Words.of(R.string.fr_invalid))
        }
    }
    if (browsing.isNotEmpty()) {
        var path by remember { mutableStateOf("") }
        val here = File(root, path)
        Window(path.ifEmpty { Words.of(R.string.fr_phone) }, { browsing = "" }, {
            if (path.isNotEmpty()) IconButton({
                rule = if (browsing == "from") rule.copy(from = path) else rule.copy(to = path)
                browsing = ""
            }) { Icon(Glyphs.Check, Words.of(R.string.fr_choose)) }
        }) {
            LazyColumn {
                if (path.isNotEmpty()) item { ListItem({ Text("..") }, Modifier.clickable { path = path.substringBeforeLast('/', "") }) }
                items(here.listFiles().orEmpty().filter { it.isDirectory && !it.isHidden }.sortedBy { it.name.lowercase() }) { folder ->
                    ListItem({ Text(folder.name) }, Modifier.clickable { path = folder.relativeTo(root).path },
                        leadingContent = { Icon(Glyphs.Folder, null) })
                }
            }
        }
    }
}

@Composable
private fun Review(plan: List<Planned>, close: () -> Unit, done: (List<Pair<File, File>>) -> Unit) {
    val store = RuleStore(LocalContext.current)
    var skipped by remember { mutableStateOf(emptySet<String>()) }
    val chosen = plan.filter { it.file.path !in skipped }
    Window(Words.of(R.string.fr_count).format(chosen.size, plan.size), close, {
        IconButton({
            val moved = FolderRules.run(chosen)
            if (moved.isNotEmpty()) store.remember(moved)
            done(moved)
        }, enabled = chosen.isNotEmpty()) { Icon(Glyphs.Check, Words.of(R.string.fr_move)) }
    }) {
        LazyColumn {
            items(plan, key = { it.file.path }) { move ->
                val path = move.file.path
                val clash = File(move.folder, move.file.name).exists()
                fun flip() { skipped = if (path in skipped) skipped - path else skipped + path }
                ListItem({ Text(move.file.name) }, Modifier.clickable { flip() },
                    supportingContent = { Text("${move.rule.name} · ${move.rule.to}" + if (clash) " · " + Words.of(R.string.fr_clash) else "") },
                    trailingContent = { Checkbox(path !in skipped, { flip() }) })
            }
        }
    }
}

/** Once per launch: offer what the rules would move. Nothing moves without a tap. */
@Composable
fun RulesOnOpen(model: AveFilesViewModel) {
    val store = RuleStore(LocalContext.current)
    var checked by rememberSaveable { mutableStateOf(false) }
    var plan by remember { mutableStateOf(emptyList<Planned>()) }
    LaunchedEffect(Unit) {
        if (!checked && store.onOpen) plan = FolderRules.plan(root, store.rules())
        checked = true
    }
    if (plan.isNotEmpty()) Review(plan, { plan = emptyList() }) { plan = emptyList(); model.refresh() }
}
