@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.avefiles.ui.actions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.avefiles.AveFilesViewModel
import app.avefiles.R
import app.avefiles.Words
import app.avefiles.core.Apk
import app.avefiles.core.ApkPart
import app.avefiles.core.LinkState
import app.avefiles.data.AppDetails
import app.avefiles.data.AppExport
import app.avefiles.data.AppInstall
import app.avefiles.data.AppStats
import app.avefiles.data.ComponentKind
import app.avefiles.data.Options
import app.avefiles.data.shareFiles
import app.avefiles.ui.WordButton
import app.avefiles.ui.accentBlue
import app.avefiles.ui.fastScroll
import app.avefiles.ui.icons.Glyphs
import app.avefiles.ui.screens.FilePicker
import app.avefiles.ui.theme.DeleteRed
import app.avefiles.ui.theme.Motion
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class Loaded(val app: AppDetails?)

/** Rows shown before "Show all". */
private const val FIRST_PERMISSIONS = 5
private const val FIRST_LINKS = 8

/** The colours of the two bars, the same family as the Storage page. */
private val barColours = listOf(Color(0xFF6EA8FE), Color(0xFF5FD0A5), Color(0xFFF6B35C), Color(0xFFB794F6), Color(0xFF8D93A5))

internal fun say(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

internal fun copyText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("AveFiles", text))
    // Android 13 and later show their own note.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) say(context, Words.of(R.string.path_copied))
}

/** A folder as a person would name it, without the phone's own long prefix. */
private fun shortPath(folder: File): String = folder.path.removePrefix(Environment.getExternalStorageDirectory().path + "/")

internal fun saidSaved(context: Context, saved: File?) =
    say(context, if (saved == null) Words.of(R.string.ap_save_failed) else Words.of(R.string.ap_saved, shortPath(saved.parentFile ?: saved)))

/** One app: what it is, what can be done with it, and what is inside it. */
@Composable
internal fun AppPage(model: AveFilesViewModel, id: String, resumed: Int, close: () -> Unit, uninstall: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val loaded by produceState<Loaded?>(null, id, resumed) {
        value = withContext(Dispatchers.IO) { Loaded(AppDetails.read(context, id)) }
    }
    var browsing by rememberSaveable(id) { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var allPermissions by rememberSaveable(id) { mutableStateOf(false) }
    var allLinks by rememberSaveable(id) { mutableStateOf(false) }
    var openPart by rememberSaveable(id) { mutableStateOf<ComponentKind?>(null) }
    var verdict by remember(id) { mutableStateOf<Boolean?>(null) }
    var checksum by rememberSaveable(id) { mutableStateOf<String?>(null) }
    var working by remember(id) { mutableStateOf<String?>(null) }
    val scroll = rememberLazyListState()
    val scrolled by remember { derivedStateOf { scroll.firstVisibleItemIndex > 0 } }
    BackHandler(onBack = close)
    app.avefiles.ui.DropKeyboard()

    /** Runs one slow job at a time, with its circle turning meanwhile. */
    fun work(name: String, job: () -> File?, then: (File?) -> Unit) {
        if (working != null) return
        working = name
        scope.launch {
            val result = withContext(Dispatchers.IO) { job() }
            working = null
            then(result)
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
            val app = loaded?.app
            Row(Modifier.heightIn(min = 56.dp).fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                WordButton(close, Glyphs.Back, stringResource(R.string.back))
                // The name arrives in the bar once the large one has scrolled away.
                val there by animateFloatAsState(if (scrolled) 1f else 0f, Motion.quick(), label = "title")
                Text(
                    app?.name.orEmpty(), Modifier.weight(1f).padding(horizontal = 8.dp).alpha(there),
                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                WordButton({
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${app?.id ?: id}"))) }
                        .onFailure { say(context, Words.of(R.string.no_app_for_file)) }
                }, Glyphs.Store, stringResource(R.string.m_60_play_store), words = false)
            }
            if (app == null) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    if (loaded == null) CircularProgressIndicator() else Text(stringResource(R.string.ap_gone))
                }
                return@Column
            }
            fun bytes(n: Long) = Formatter.formatFileSize(context, n)
            LazyColumn(Modifier.fillMaxSize().fastScroll(scroll), state = scroll, contentPadding = PaddingValues(bottom = 32.dp)) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        app.icon?.let { Image(it.asImageBitmap(), null, Modifier.size(104.dp)) }
                            ?: Icon(Glyphs.App, null, Modifier.size(104.dp))
                        Text(
                            app.name, Modifier.padding(top = 14.dp).semantics { heading() },
                            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                        )
                        Text(
                            app.id, Modifier.clip(CircleShape).clickable { copyText(context, app.id) }.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                        )
                        Text(
                            listOfNotNull(app.version.ifEmpty { null }, bytes(app.apkBytes)).joinToString(" · "),
                            style = MaterialTheme.typography.titleSmall, color = accentBlue(), textAlign = TextAlign.Center,
                        )
                        val marks = listOfNotNull(
                            if (app.system) stringResource(R.string.ap_system_app) else null,
                            if (app.apks.size > 1) stringResource(R.string.ap_parts, app.apks.size.toString()) else null,
                            if (app.disabled) stringResource(R.string.ap_disabled) else null,
                            if (app.debuggable) stringResource(R.string.ap_debuggable) else null,
                        )
                        if (marks.isNotEmpty()) Text(
                            marks.joinToString(" · "), Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                        )
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp)) {
                        fun saveIcon() = work("icon", { AppExport.saveIcon(context, app.name, if (app.file) id else app.id) }) { saidSaved(context, it) }
                        fun share() = work("share", { AppExport.shareCopy(context, app.id, app.name, app.version, app.apks) }) { copy ->
                            if (copy == null || !shareFiles(context, listOf(copy.path))) say(context, Words.of(R.string.m_9_could_not_share))
                        }
                        if (app.file) Row {
                            Circle(Glyphs.Download, stringResource(R.string.w_install)) { AppInstall.install(context, app.apks.first()) }
                            Circle(Glyphs.Share, stringResource(R.string.w_share)) {
                                if (!shareFiles(context, listOf(id))) say(context, Words.of(R.string.m_9_could_not_share))
                            }
                            Circle(Glyphs.Image, stringResource(R.string.ap_save_icon), enabled = app.icon != null, busy = working == "icon") { saveIcon() }
                        } else {
                            Row {
                                Circle(Glyphs.OpenOut, stringResource(R.string.w_open), enabled = app.openable) {
                                    context.packageManager.getLaunchIntentForPackage(app.id)?.let { context.startActivity(it) }
                                }
                                Circle(Glyphs.Save, stringResource(R.string.m_57_save_apk), busy = working == "save") {
                                    work("save", { AppExport.saveApk(context, app.name, app.version, app.apks) }) { saved ->
                                        if (saved != null && app.apks.size > 1 && !Options.appBundle) say(context, Words.of(R.string.m_59_saved_the_base_apk_only_this_a))
                                        else saidSaved(context, saved)
                                    }
                                }
                                Circle(Glyphs.Share, stringResource(R.string.w_share), busy = working == "share") { share() }
                            }
                            Row {
                                Circle(Glyphs.Image, stringResource(R.string.ap_save_icon), enabled = app.icon != null, busy = working == "icon") { saveIcon() }
                                Circle(Glyphs.Gear, stringResource(R.string.m_55_app_settings)) { AppStats.openInfo(context, app.id) }
                                Circle(Glyphs.Trash, stringResource(R.string.w_uninstall), enabled = !app.system, danger = true, click = uninstall)
                            }
                        }
                    }
                }

                if (app.file) {
                    section(R.string.ap_compare)
                    item {
                        val have = app.installedCopy
                        Column {
                            if (have == null) Muted(stringResource(R.string.m_52_not_installed))
                            else {
                                Muted(stringResource(when {
                                    app.code > have.code -> R.string.w_update
                                    app.code < have.code -> R.string.m_53_older_than_installed
                                    else -> R.string.ap_same_version
                                }))
                                Fact(stringResource(R.string.w_installed), "${have.version} (${have.code}) · ${bytes(have.bytes)}")
                                Fact(stringResource(R.string.ap_this_file), "${app.version} (${app.code}) · ${bytes(app.apkBytes)}")
                                have.sameSigner?.let { Muted(stringResource(if (it) R.string.ap_signer_same else R.string.ap_signer_differs)) }
                                if (have.added.isNotEmpty()) Fact(stringResource(R.string.ap_new_permissions), have.added.joinToString("\n") { it.substringAfterLast('.') })
                                if (have.removed.isNotEmpty()) Fact(stringResource(R.string.ap_gone_permissions), have.removed.joinToString("\n") { it.substringAfterLast('.') })
                            }
                        }
                    }
                }

                if (!app.file) {
                section(R.string.w_storage)
                item {
                    val size = app.size
                    if (size == null) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.ui_see_real_app_sizes), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    stringResource(R.string.ui_choose_avefiles_allow_usage_access_then_c),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton({ AppStats.openSettings(context) }) { Text(stringResource(R.string.s_52_turn_on)) }
                        }
                    } else {
                        // Android counts the cache inside the data, so it is taken out to be shown once.
                        Bar(
                            bytes(size.total),
                            listOf(
                                stringResource(R.string.set_app) to size.app,
                                stringResource(R.string.ap_data) to (size.data - size.cache).coerceAtLeast(0),
                                stringResource(R.string.ap_cache) to size.cache,
                            ),
                        )
                    }
                }
                }

                section(R.string.ap_about)
                item {
                    Column {
                        Fact(
                            stringResource(R.string.info_type),
                            stringResource(if (app.file) R.string.ap_this_file else if (app.updatedSystem) R.string.ap_updated_system else if (app.system) R.string.ap_system_app else R.string.ap_user_app),
                        )
                        Fact(stringResource(R.string.ap_version), app.version.ifEmpty { "-" })
                        Fact(stringResource(R.string.ap_version_code), app.code.toString())
                        app.minSdk?.let { Fact(stringResource(R.string.ap_min), androidName(it)) }
                        Fact(stringResource(R.string.ap_target), androidName(app.targetSdk))
                        app.compileSdk?.let { Fact(stringResource(R.string.ap_compile), androidName(it)) }
                        if (!app.file) Fact(stringResource(R.string.w_installed), Words.date(app.installed))
                        Fact(stringResource(R.string.ap_updated), Words.date(app.updated))
                        if (!app.file) Fact(stringResource(R.string.ap_installer), app.installer ?: stringResource(R.string.ap_unknown))
                        Fact(stringResource(R.string.ap_abi), app.abis.joinToString("\n").ifEmpty { stringResource(R.string.ap_any_abi) })
                        if (!app.file) Fact(stringResource(R.string.ap_uid), app.uid.toString())
                        Fact(stringResource(R.string.ap_path), app.apks.first().path)
                    }
                }

                if (!app.file) {
                val links = app.links
                section(
                    R.string.ap_links,
                    if (links.web.isEmpty() || links.web.any { it.state == LinkState.UNKNOWN }) null
                    else Words.of(R.string.ap_links_count, links.web.count { it.state == LinkState.VERIFIED }.toString(), links.web.size.toString()),
                )
                item {
                    Column {
                        if (links.web.isEmpty()) Muted(stringResource(R.string.ap_links_none))
                        else if (links.allowed == false) Muted(stringResource(R.string.ap_links_off))
                        else if (links.web.any { it.state == LinkState.UNKNOWN }) Muted(stringResource(R.string.ap_links_unknown))
                    }
                }
                items(if (allLinks) links.web else links.web.take(FIRST_LINKS)) { link ->
                    Row(
                        Modifier.fillMaxWidth().clickable { copyText(context, link.host) }.padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val verified = link.state == LinkState.VERIFIED
                        Icon(
                            if (verified) Glyphs.ShieldCheck else Glyphs.Globe, null, Modifier.size(20.dp),
                            tint = if (verified) accentBlue() else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(link.host, Modifier.weight(1f).padding(horizontal = 14.dp))
                        val word = when (link.state) {
                            LinkState.VERIFIED -> R.string.ap_link_verified
                            LinkState.CHOSEN -> R.string.ap_link_chosen
                            LinkState.UNVERIFIED -> R.string.ap_link_unverified
                            LinkState.UNKNOWN -> null
                        }
                        if (word != null) Text(
                            stringResource(word), style = MaterialTheme.typography.labelMedium,
                            color = if (verified) accentBlue() else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    Column {
                        if (links.web.size > FIRST_LINKS) {
                            TextButton({ allLinks = !allLinks }, Modifier.padding(horizontal = 8.dp)) {
                                Text(stringResource(if (allLinks) R.string.ap_show_less else R.string.ap_show_all))
                            }
                        }
                        if (links.schemes.isNotEmpty()) {
                            Fact(stringResource(R.string.ap_link_types), links.schemes.joinToString("\n") { "$it://" })
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable { openLinkSettings(context, app.id) }.heightIn(min = 52.dp).padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Glyphs.Gear, null, Modifier.size(22.dp))
                            Text(stringResource(R.string.ap_links_settings), Modifier.weight(1f).padding(start = 18.dp))
                            Icon(Glyphs.Chevron, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                }

                section(R.string.ap_signature)
                item {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        app.sha256.forEach { Print("SHA-256", it) }
                        app.sha1.forEach { Print("SHA-1", it) }
                        TextButton(
                            {
                                val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
                                val pasted = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (pasted.isBlank()) say(context, Words.of(R.string.ap_no_print))
                                else verdict = (app.sha256 + app.sha1 + listOfNotNull(checksum)).any { Apk.matches(pasted, it) }
                            },
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Icon(Glyphs.ShieldCheck, null, Modifier.size(18.dp))
                            Text(stringResource(R.string.ap_check_print), Modifier.padding(start = 8.dp))
                        }
                        verdict?.let {
                            Text(
                                stringResource(if (it) R.string.ap_print_same else R.string.ap_print_differs),
                                color = if (it) accentBlue() else DeleteRed, style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        val sum = checksum
                        if (sum != null) Print(stringResource(R.string.ap_checksum), sum)
                        else TextButton(
                            {
                                if (working == null) {
                                    working = "sum"
                                    scope.launch {
                                        checksum = withContext(Dispatchers.IO) { runCatching { Apk.checksum(app.apks.first()) }.getOrNull() }
                                        working = null
                                    }
                                }
                            },
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            if (working == "sum") CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(Glyphs.Code, null, Modifier.size(18.dp))
                            Text(stringResource(R.string.ap_checksum_run), Modifier.padding(start = 8.dp))
                        }
                    }
                }

                section(R.string.perm_title, app.permissions.size.toString())
                item {
                    Column {
                        if (app.permissions.isEmpty()) Muted(stringResource(R.string.ap_no_permissions))
                        app.permissions.take(if (allPermissions) Int.MAX_VALUE else FIRST_PERMISSIONS).forEach { permission ->
                            Row(
                                Modifier.fillMaxWidth().clickable { copyText(context, permission.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(permission.label)
                                    Text(permission.id, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                permission.granted?.let {
                                    Text(
                                        stringResource(if (it) R.string.s_98_allowed else R.string.s_99_not_allowed),
                                        Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelMedium,
                                        color = if (it) accentBlue() else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (app.permissions.size > FIRST_PERMISSIONS) {
                            TextButton({ allPermissions = !allPermissions }, Modifier.padding(horizontal = 8.dp)) {
                                Text(stringResource(if (allPermissions) R.string.ap_show_less else R.string.ap_show_all))
                            }
                        }
                    }
                }

                section(R.string.ap_components)
                ComponentKind.entries.forEach { kind ->
                    val names = app.components[kind].orEmpty()
                    val open = openPart == kind
                    item {
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = names.isNotEmpty()) { openPart = if (open) null else kind }
                                .heightIn(min = 48.dp).padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(
                                    when (kind) {
                                        ComponentKind.ACTIVITIES -> R.string.ap_activities
                                        ComponentKind.SERVICES -> R.string.ap_services
                                        ComponentKind.RECEIVERS -> R.string.ap_receivers
                                        ComponentKind.PROVIDERS -> R.string.ap_providers
                                    },
                                ),
                                Modifier.weight(1f),
                            )
                            Text(names.size.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(
                                Glyphs.Down, null,
                                Modifier.padding(start = 12.dp).size(18.dp).graphicsLayer { rotationZ = if (open) 180f else 0f }
                                    .alpha(if (names.isEmpty()) 0f else 1f),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    // A big app has hundreds of these, so only the ones on screen are drawn.
                    if (open) items(names) { name ->
                        Text(
                            name.removePrefix(app.id),
                            Modifier.fillMaxWidth().clickable { copyText(context, name) }.padding(start = 32.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
                            style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                section(R.string.ap_contents, Words.count(R.plurals.file_count, app.contents.sumOf { it.size }))
                item {
                    Column {
                        val parts = remember(app) { Apk.parts(app.contents.flatten()) }
                        Bar(
                            null,
                            parts.map { (part, size) ->
                                stringResource(
                                    when (part) {
                                        ApkPart.CODE -> R.string.ap_code
                                        ApkPart.NATIVE -> R.string.ap_native
                                        ApkPart.RESOURCES -> R.string.ap_resources
                                        ApkPart.ASSETS -> R.string.ap_assets
                                        ApkPart.OTHER -> R.string.w_other
                                    },
                                ) to size
                            },
                        )
                        Row(
                            Modifier.fillMaxWidth().clickable { browsing = true }.heightIn(min = 52.dp).padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Glyphs.Archive, null, Modifier.size(22.dp))
                            Text(stringResource(R.string.ap_browse), Modifier.weight(1f).padding(start = 18.dp))
                            Icon(Glyphs.Chevron, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                if (!app.file) {
                section(R.string.ap_saving)
                item {
                    Column {
                        val bundle = Options.appBundle
                        Row(
                            Modifier.fillMaxWidth().toggleable(bundle, role = Role.Switch) { Options.appBundle = it }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(stringResource(R.string.ap_bundle))
                                Text(
                                    stringResource(if (bundle) R.string.ap_bundle_note else R.string.ap_base_only),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(bundle, null)
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable { choosing = true }.padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.ap_folder))
                                Text(
                                    shortPath(AppExport.folder),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Glyphs.Folder, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (Options.appFolder.isNotEmpty()) {
                            TextButton({ Options.appFolder = "" }, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.ap_default_folder)) }
                        }
                    }
                }
                }
            }
        }
    }

    val app = loaded?.app
    AnimatedVisibility(browsing && app != null, enter = fadeIn(Motion.quick()), exit = fadeOut(Motion.quick())) {
        if (app != null) AppContents(app) { browsing = false }
    }
    if (choosing) {
        FilePicker(
            stringResource(R.string.ap_folder), false, { false }, { choosing = false },
            open = AppExport.folder.takeIf { it.isDirectory }, places = model.volumes.map { File(it.path) to it.removable },
            here = stringResource(R.string.ap_choose_folder),
        ) {
            Options.appFolder = it.first().path
            choosing = false
        }
    }
}

/** Android's own "Open by default" page, or the app's settings before Android 12. */
private fun openLinkSettings(context: Context, id: String) {
    val opened = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && runCatching {
        context.startActivity(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:$id")))
    }.isSuccess
    if (!opened) AppStats.openInfo(context, id)
}

/** "API 26 · Android 8.0". Versions newer than this list show their number alone. */
private fun androidName(api: Int): String {
    val names = mapOf(
        21 to "5.0", 22 to "5.1", 23 to "6.0", 24 to "7.0", 25 to "7.1", 26 to "8.0", 27 to "8.1", 28 to "9",
        29 to "10", 30 to "11", 31 to "12", 32 to "12L", 33 to "13", 34 to "14", 35 to "15", 36 to "16",
    )
    return names[api]?.let { "API $api · Android $it" } ?: "API $api"
}

/** A tool's black and white circle with its word underneath. */
@Composable
private fun RowScope.Circle(
    icon: ImageVector, label: String, enabled: Boolean = true, busy: Boolean = false, danger: Boolean = false, click: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.weight(1f).alpha(if (enabled) 1f else 0.38f).clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = click).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).background(if (danger) DeleteRed else colors.onBackground, CircleShape), Alignment.Center) {
            val ink = if (danger) Color.White else colors.background
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = ink, strokeWidth = 2.dp)
            else Icon(icon, null, tint = ink)
        }
        Text(label, Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

/** A thin divider and a small heading, with an optional count at the far end. No cards. */
private fun androidx.compose.foundation.lazy.LazyListScope.section(title: Int, end: String? = null) = item {
    Column {
        HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (end != null) Text(end, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Muted(text: String) =
    Text(text, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A name and its value on one line. A tap copies the value. */
@Composable
private fun Fact(label: String, value: String) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().clickable { copyText(context, value) }.padding(horizontal = 20.dp, vertical = 9.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f).padding(start = 16.dp), textAlign = TextAlign.End)
    }
}

@Composable
private fun Print(kind: String, value: String) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().clickable { copyText(context, value) }.padding(vertical = 6.dp)) {
        Text(kind, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
    }
}

/** A total, one flat bar split by share, and what each colour stands for. */
@Composable
private fun Bar(total: String?, parts: List<Pair<String, Long>>) {
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        if (total != null) Text(total, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.headlineMedium)
        Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
            parts.forEachIndexed { i, part ->
                if (part.second > 0) Box(Modifier.weight(part.second.toFloat()).fillMaxHeight().background(barColours[i % barColours.size]))
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(4.dp)) {
            parts.forEachIndexed { i, (name, size) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(barColours[i % barColours.size], CircleShape))
                    Text(
                        "$name · ${Formatter.formatFileSize(context, size)}", Modifier.padding(start = 6.dp),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
