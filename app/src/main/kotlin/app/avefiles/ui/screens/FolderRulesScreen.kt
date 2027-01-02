package app.avefiles.ui.screens

import app.avefiles.ui.rememberHaptics
import androidx.compose.foundation.layout.Box
import app.avefiles.ui.actions.dockRoom
import app.avefiles.ui.actions.RedCircle
import android.content.Context
import android.os.Environment
import android.media.MediaScannerConnection
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    var seen: Set<String>
        get() = prefs.getStringSet("seen", emptySet()).orEmpty()
        set(value) = prefs.edit().putStringSet("seen", value).apply()

    var onOpen: Boolean
        get() = prefs.getBoolean("open", true)
        set(value) = prefs.edit().putBoolean("open", value).apply()
}

private fun Rule.label() = name.ifBlank { Words.of(R.string.fr_route).format(types.substringBefore(',').uppercase(), to) }

private val root: File get() = Environment.getExternalStorageDirectory()

private val templates = listOf(
    Rule(0, ""),
    Rule(0, "", to = "Pictures", types = "jpg,jpeg,png,webp,heic,gif"),
    Rule(0, "", to = "Movies", types = "mp4,mkv,webm,mov"),
    Rule(0, "", to = "Music", types = "mp3,m4a,flac,ogg,wav"),
    Rule(0, "", to = "Download/Installers", types = "apk", olderDays = 7),
)

private val kinds = listOf(
    Glyphs.Image to "jpg,jpeg,png,webp,heic,gif", Glyphs.Video to "mp4,mkv,webm,mov", Glyphs.Audio to "mp3,m4a,flac,ogg,wav",
    Glyphs.Document to "pdf,doc,docx,xls,xlsx,ppt,pptx,txt", Glyphs.Archive to "zip,rar,7z", Glyphs.App to "apk",
)

private fun iconFor(rule: Rule) =
    kinds.firstOrNull { rule.types.substringBefore(',').trim().lowercase() in it.second.split(',') }?.first ?: Glyphs.Folder

@Composable
internal fun Circle(icon: ImageVector, label: String, on: Boolean = true, enabled: Boolean = true, size: Int = 56, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(size.dp).clip(CircleShape).background(if (on && enabled) colors.onBackground else colors.surfaceVariant)
        .clickable(enabled = enabled, onClick = click), Alignment.Center) {
        Icon(icon, label, tint = if (on && enabled) colors.background else colors.onSurfaceVariant)
    }
}

/** A page with the app's header, flat content and its actions within thumb reach. */
@Composable
internal fun Page(title: String, back: () -> Unit, subtitle: String? = null, below: Int = dockRoom(), tools: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {}, body: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        ScreenHeader(title, back, subtitle, back = true, tools = tools)
        Column(Modifier.weight(1f).fillMaxWidth(), content = body)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 8.dp, 16.dp, below.dp),
            Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), content = actions)
    }
}

/** Tells galleries and players where the files are now. */
private fun rescan(context: Context, moved: List<Pair<File, File>>) {
    if (moved.isNotEmpty()) MediaScannerConnection.scanFile(context, moved.flatMap { listOf(it.first.path, it.second.path) }.toTypedArray(), null, null)
}

@Composable
fun FolderRulesScreen(model: AveFilesViewModel, close: () -> Unit) {
    val context = LocalContext.current
    val store = remember { RuleStore(context) }
    val scope = rememberCoroutineScope()
    var rules by remember { mutableStateOf(store.rules()) }
    var editing by remember { mutableStateOf<Rule?>(null) }
    var reviewing by remember { mutableStateOf(false) }
    var section by remember { mutableIntStateOf(0) }
    val tabs: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            listOf(R.string.vf_title, R.string.vf_rules, R.string.fr_templates).forEachIndexed { at, label ->
                app.avefiles.ui.FlatTab(section == at, { section = at }) { Text(Words.of(label)) }
            }
        }
    }
    var last by remember { mutableStateOf(store.last()) }
    var onOpen by remember { mutableStateOf(store.onOpen) }
    var note by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val plan by produceState(emptyList<Planned>(), rules, tick) { value = withContext(Dispatchers.IO) { FolderRules.plan(root, rules) } }
    // Templates that would move something on this phone come first.
    val ideas by produceState(emptyMap<Rule, Int>(), tick) { value = withContext(Dispatchers.IO) { templates.associateWith { FolderRules.plan(root, listOf(it)).size } } }
    fun keep(next: List<Rule>) { rules = next; store.save(next) }
    BackHandler { when { editing != null -> editing = null; reviewing -> reviewing = false; else -> close() } }

    var held by remember { mutableStateOf<Rule?>(null) }
    editing?.let { held = it }
    val page = if (editing != null) 1 else if (reviewing) 2 else 0
    AnimatedContent(page, transitionSpec = {
        val way = if (targetState > initialState) 1 else -1
        slideInHorizontally { it * way } togetherWith slideOutHorizontally { -it * way }
    }, label = "rules") { shown ->
        when (shown) {
            1 -> held?.let { rule ->
                RuleEditor(rule, rules, { editing = null },
                    copy = { keep(rules + it.copy(id = System.currentTimeMillis())); editing = null },
                    delete = { keep(rules.filter { it.id != rule.id }); editing = null },
                    save = { saved ->
                        keep(if (rules.any { it.id == saved.id }) rules.map { if (it.id == saved.id) saved else it } else rules + saved)
                        editing = null
                    })
            }
            2 -> Review(plan, { reviewing = false }, follow = model::follow) { moved ->
                reviewing = false; last = store.last(); tick++
                note = Words.of(R.string.fr_moved).format(moved); model.refresh()
            }
            else -> if (section == 0) VersionsScreen(model, close, tabs) else Page(Words.of(R.string.fr_title), close, note ?: Words.of(R.string.fr_match).format(plan.size), actions = {
                if (last.isNotEmpty()) Circle(Glyphs.Undo, Words.of(R.string.fr_undo), on = false) {
                    val moves = last
                    last = emptyList()
                    scope.launch {
                        val back = withContext(Dispatchers.IO + NonCancellable) {
                            val returned = mutableListOf<Pair<String, String>>()
                            FolderRules.undo(moves) { from, to -> returned += from.path to to.path }
                                .also { store.remember(moves - it.toSet()); rescan(context, it); withContext(Dispatchers.Main) { model.follow(returned) } }
                        }
                        last = store.last(); tick++
                        note = Words.of(R.string.fr_restored).format(back.size, moves.size); model.refresh()
                    }
                }
                Circle(Glyphs.Play, Words.of(R.string.fr_run), enabled = plan.isNotEmpty()) { reviewing = true }
                Circle(Glyphs.Plus, Words.of(R.string.fr_new)) { editing = Rule(System.currentTimeMillis(), "") }
            }) {
                val waiting = plan.groupingBy { it.rule.id }.eachCount()
                tabs()
                LazyColumn {
                    if (section == 1) items(rules, key = { it.id }) { rule ->
                        val at = rules.indexOf(rule)
                        FlatRow(
                            { Box(Modifier.clip(CircleShape).clickable { editing = rule }) { Mark(iconFor(rule), rule.on) } },
                            rule.label(),
                            Words.of(R.string.fr_route).format(rule.from, rule.to) + " · " + Words.of(R.string.fr_waiting).format(waiting[rule.id] ?: 0),
                            Modifier.animateItem().clickable { editing = rule },
                        ) {
                            if (at > 0) IconButton({ keep(rules.toMutableList().also { it.add(at - 1, it.removeAt(at)) }) }) {
                                Icon(Glyphs.Back, Words.of(R.string.fr_up), Modifier.rotate(90f))
                            }
                            Switch(rule.on, { on -> keep(rules.map { if (it.id == rule.id) it.copy(on = on) else it }) })
                        }
                    }
                    if (section == 1) item {
                        FlatRow({ Mark(Glyphs.Eye, onOpen) }, Words.of(R.string.fr_open), Words.of(R.string.fr_open_sub)) {
                            Switch(onOpen, { onOpen = it; store.onOpen = it })
                        }
                    }
                    if (section == 2) items(templates.filter { t -> rules.none { it.from == t.from && it.to == t.to && it.types == t.types } }.sortedByDescending { ideas[it] ?: 0 }) { t ->
                        val count = ideas[t] ?: 0
                        FlatRow(
                            { Mark(iconFor(t)) }, t.label(), if (count > 0) Words.of(R.string.fr_waiting).format(count) else null,
                            Modifier.clickable { editing = t.copy(id = System.currentTimeMillis()) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleEditor(start: Rule, rules: List<Rule>, close: () -> Unit, copy: (Rule) -> Unit, delete: () -> Unit, save: (Rule) -> Unit) {
    var rule by remember { mutableStateOf(start) }
    val exists = rules.any { it.id == start.id }
    val matches by produceState(emptyList<Planned>(), rule) {
        value = withContext(Dispatchers.IO) { FolderRules.plan(root, listOf(rule.copy(on = true))) }
    }
    var browsing by remember { mutableStateOf("") }
    val from = FolderRules.inside(root, rule.from)
    val to = FolderRules.inside(root, rule.to)
    val valid = from != null && to != null && from != to
    BackHandler(enabled = browsing.isNotEmpty()) { browsing = "" }
    if (browsing.isEmpty()) Page(Words.of(if (exists) R.string.fr_edit else R.string.fr_new), close, actions = {
        if (exists) RedCircle(Glyphs.Trash, Words.of(R.string.fr_delete), delete)
        if (exists) Circle(Glyphs.Copy, Words.of(R.string.fr_duplicate), on = false, enabled = valid) { copy(rule) }
        Circle(Glyphs.Check, Words.of(R.string.fr_save), enabled = valid && (!exists || rule != start)) { save(rule) }
    }) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun field(label: String, value: String, browse: String? = null, change: (String) -> Unit) =
                OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (label == Words.of(R.string.fr_size) || label == Words.of(R.string.fr_days)) KeyboardType.Number else KeyboardType.Text),
                    trailingIcon = browse?.let { key -> { IconButton({ browsing = key }) { Icon(Glyphs.Folder, Words.of(R.string.fr_browse)) } } })
            field(Words.of(R.string.fr_name), rule.name) { rule = rule.copy(name = it) }
            field(Words.of(R.string.fr_from), rule.from, "from") { rule = rule.copy(from = it) }
            field(Words.of(R.string.fr_to), rule.to, "to") { rule = rule.copy(to = it) }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                kinds.forEach { (icon, types) ->
                    val all = types.split(',')
                    val have = rule.types.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    val on = have.containsAll(all)
                    Circle(icon, types, on = on, size = 44) {
                        rule = rule.copy(types = (if (on) have - all.toSet() else (have + all).distinct()).joinToString(","))
                    }
                }
            }
            field(Words.of(R.string.fr_types), rule.types) { rule = rule.copy(types = it) }
            field(Words.of(R.string.fr_contains), rule.contains) { rule = rule.copy(contains = it) }
            field(Words.of(R.string.fr_size), rule.minMb.takeIf { it > 0 }?.toString().orEmpty()) { rule = rule.copy(minMb = it.toIntOrNull() ?: 0) }
            field(Words.of(R.string.fr_days), rule.olderDays.takeIf { it > 0 }?.toString().orEmpty()) { rule = rule.copy(olderDays = it.toIntOrNull() ?: 0) }
            Text(if (valid) Words.of(R.string.fr_match).format(matches.size) else Words.of(R.string.fr_invalid))
            if (valid) {
                matches.take(5).forEach { Text(it.file.name, maxLines = 1, style = MaterialTheme.typography.bodySmall) }
                if (to?.isDirectory == false) Text(Words.of(R.string.fr_create), color = MaterialTheme.colorScheme.primary)
                if (FolderRules.loops(rule, rules)) Text(Words.of(R.string.fr_loop), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    else {
        var path by remember { mutableStateOf("") }
        BackHandler(enabled = path.isNotEmpty()) { path = path.substringBeforeLast('/', "") }
        val folders = remember(path) { File(root, path).listFiles().orEmpty().filter { it.isDirectory && !it.isHidden }.sortedBy { it.name.lowercase() } }
        Page(path.ifEmpty { Words.of(R.string.fr_phone) }, { if (path.isEmpty()) browsing = "" else path = path.substringBeforeLast('/', "") }, actions = {
            Circle(Glyphs.Check, Words.of(R.string.fr_choose), enabled = path.isNotEmpty()) {
                rule = if (browsing == "from") rule.copy(from = path) else rule.copy(to = path)
                browsing = ""
            }
        }) {
            LazyColumn {
                items(folders) { folder ->
                    ListItem({ Text(folder.name) }, Modifier.clickable { path = folder.relativeTo(root).path },
                        leadingContent = { Icon(Glyphs.Folder, null) })
                }
            }
        }
    }
}

@Composable
private fun Review(plan: List<Planned>, close: () -> Unit, below: Int = dockRoom(), follow: (List<Pair<String, String>>) -> Unit, done: (Int) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var skipped by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf(false) }
    val shown = remember { plan }
    val haptics = rememberHaptics()
    var same by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(Unit) {
        same = withContext(Dispatchers.IO) {
            shown.filter { runCatching { FolderRules.same(it.file, File(it.folder, it.file.name)) }.getOrDefault(false) }.map { it.file.path }.toSet()
        }
        skipped = skipped + same
    }
    val chosen = shown.filter { it.file.path !in skipped }
    BackHandler(enabled = busy) {}
    Page(Words.of(R.string.fr_count).format(chosen.size, shown.size), { if (!busy) close() }, below = below, actions = {
        Circle(Glyphs.Copy, Words.of(R.string.fr_all), on = skipped.isEmpty(), enabled = !busy) {
            skipped = if (skipped.isEmpty()) shown.map { it.file.path }.toSet() else emptySet()
        }
        Circle(Glyphs.Check, Words.of(R.string.fr_move), enabled = chosen.isNotEmpty() && !busy) {
            busy = true
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch {
                val moved = withContext(Dispatchers.IO + NonCancellable) {
                    FolderRules.run(chosen).also { if (it.isNotEmpty()) RuleStore(context).remember(it); rescan(context, it) }
                }
                follow(moved.map { it.first.path to it.second.path })
                done(moved.size)
            }
        }
    }) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn {
            items(shown, key = { it.file.path }) { move ->
                val path = move.file.path
                val clash = File(move.folder, move.file.name).exists()
                fun flip() { if (!busy) skipped = if (path in skipped) skipped - path else skipped + path }
                ListItem({ Text(move.file.name) }, Modifier.clickable { flip() },
                    supportingContent = {
                        Text(Format.size(move.file.length(), Words.locale()) + " · " + move.rule.to + if (path in same) " · " + Words.of(R.string.fr_same) else if (clash) " · " + Words.of(R.string.fr_clash) else "")
                    },
                    leadingContent = { Icon(iconFor(move.rule), null) },
                    trailingContent = { Checkbox(path !in skipped, { flip() }) })
                HorizontalDivider()
            }
        }
    }
}

/** Once per launch: offer what the rules would move. Nothing moves without a tap. */
@Composable
fun RulesOnOpen(model: AveFilesViewModel) {
    val here = LocalContext.current.applicationContext
    LaunchedEffect(Unit) { app.avefiles.data.VersionWatch.schedule(here) }
    val context = LocalContext.current
    var checked by rememberSaveable { mutableStateOf(false) }
    var plan by remember { mutableStateOf(emptyList<Planned>()) }
    LaunchedEffect(Unit) {
        val store = RuleStore(context)
        if (!checked && store.onOpen) plan = withContext(Dispatchers.IO) {
            FolderRules.plan(root, store.rules()).takeIf { found -> found.any { it.file.path !in store.seen } }.orEmpty()
        }
        checked = true
    }
    val dismiss = { RuleStore(context).seen = plan.map { it.file.path }.toSet(); plan = emptyList() }
    if (plan.isNotEmpty()) Dialog(dismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) { Review(plan, dismiss, below = 16, follow = model::follow) { plan = emptyList(); model.refresh() } }
    }
}
