package app.avefiles.ui

import androidx.compose.foundation.isSystemInDarkTheme
import app.avefiles.data.ThemeMode
import app.avefiles.data.Options
import app.avefiles.R
import kotlinx.coroutines.delay
import app.avefiles.ui.screens.StorageScreen
import app.avefiles.ui.screens.VideoEditorWindow
import app.avefiles.ui.screens.WatchStorage
import app.avefiles.ui.theme.ThemeReveal

import app.avefiles.ui.lock.LockGate
import android.Manifest
import android.graphics.Color as AndroidColor
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import app.avefiles.AveFilesViewModel
import app.avefiles.Tab
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import app.avefiles.backUpIfDue
import app.avefiles.data.StorageAccess
import app.avefiles.ui.actions.OperationOverlay
import app.avefiles.ui.screens.AccessScreen
import app.avefiles.ui.screens.BrowseScreen
import app.avefiles.ui.screens.HomeScreen
import app.avefiles.ui.screens.ToolsScreen
import app.avefiles.ui.screens.AudioEditorWindow
import app.avefiles.ui.shell.DeckDrawer
import app.avefiles.ui.shell.DrawerContent
import app.avefiles.ui.theme.AveFilesTheme
import app.avefiles.ui.theme.LocalReducedMotion
import app.avefiles.ui.theme.Motion
import app.avefiles.ui.theme.isDark

@Composable
fun AveFilesApp(model: AveFilesViewModel = viewModel()) {
    val context = LocalContext.current
    val dark = isDark(model.themeMode)
    val systemAnimationsOff = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    val activity = LocalActivity.current as? ComponentActivity
    SideEffect {
        val bars = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        activity?.enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }

    val phoneDark = isSystemInDarkTheme()
    LaunchedEffect(model.followPhone, phoneDark) { model.matchPhone(phoneDark) }

    LifecycleResumeEffect(Unit) {
        model.refresh()
        onPauseOrDispose { }
    }

    CompositionLocalProvider(LocalReducedMotion provides (model.reduceMotion || systemAnimationsOff)) {
        ThemeReveal(model.themeMode) { shown ->
            AveFilesTheme(isDark(shown), shown == ThemeMode.BLACK) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    val granted = model.hasAccess
                    if (granted == true || (granted == false && model.skippedAccess)) Shell(model)
                    if (granted == true) {
                        LaunchedEffect(model.shortcut, model.volumes) { model.runShortcut() }
                        // A file from another app waits until the app is unlocked.
                        if (!model.lock.locked) Incoming(model)
                        if (!model.lock.locked) ShareIn(model)
                        if (!model.lock.locked) app.avefiles.ui.screens.RulesOnOpen(model)
                    }
                    if (granted == false && (!model.skippedAccess || model.askingAccess)) {
                        BackHandler(enabled = model.askingAccess) { model.askingAccess = false }
                        AccessScreen(model.askedForAccess, rememberAccessRequest(model)) { model.accessLater() }
                    }

                    // Opening anything from a search puts the keyboard away.
                    DropKeyboard(
                        listOf(
                            model.tab, model.stack?.current?.path, model.preview, model.document, model.details,
                            model.apkPage, model.archive, model.vaultPage, model.transfer, model.tagsOpen,
                            model.audioPage, model.video.current?.path,
                            // The Find page raises its own keyboard.
                            model.collection?.first?.takeIf { it != R.string.find },
                        ),
                    )
                    if (granted == true && !model.lock.locked) {
                        val scope = rememberCoroutineScope()
                        // Checked on every return, as the app can stay in memory for weeks.
                        LifecycleResumeEffect(Unit) {
                            scope.launch { model.backUpIfDue(context) }
                            onPauseOrDispose { }
                        }
                    }
                    WatchStorage(model)
                    if (!model.lock.locked) model.audioEdit?.let { AudioEditorWindow(model, it) }
                    // Not gated on the lock here: the editor hides its own window and keeps the work.
                    model.videoEdit?.let {
                        key(it) { VideoEditorWindow(model, it) { model.videoExtra = emptyList(); model.videoEdit = null } }
                    }

                    ScreenGuard()
                    LockGate(model)
                }
            }
        }
    }
}

/** Opens whichever system page or dialog grants file access on this Android version. */
@Composable
internal fun rememberAccessRequest(model: AveFilesViewModel): () -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val legacyRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        model.refresh()
    }
    return {
        val blocked = model.askedForAccess &&
            activity?.shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE) == false
        model.onAccessRequested()
        if (StorageAccess.usesSettingsScreen) {
            StorageAccess.openAllFilesSettings(context)
        } else if (blocked) {
            StorageAccess.openAppDetails(context)
        } else {
            legacyRequest.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
}

@Composable
private fun Shell(model: AveFilesViewModel) {
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    val reduced = LocalReducedMotion.current
    val small = app.avefiles.ui.video.rememberPictureInPicture(LocalActivity.current as? ComponentActivity)
    LaunchedEffect(small) { if (small) drawerOpen = false }
    LaunchedEffect(model.lock.locked) { if (!model.lock.locked) model.video.resumeHeld() }

    // Registered in order of priority: the last enabled handler wins.
    // The first Back on Home only warns; for two seconds the next one is left to Android.
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(leaving) {
        if (leaving) {
            delay(2000)
            leaving = false
        }
    }
    BackHandler(enabled = Options.backTwice && model.tab == Tab.HOME && !leaving) {
        leaving = true
        model.show(R.string.opt_back_again)
    }
    BackHandler(enabled = model.tab != Tab.HOME) { model.select(Tab.HOME) }

    DeckDrawer(
        open = drawerOpen,
        onClose = { drawerOpen = false },
        drawer = { progress ->
            DrawerContent(
                model = model,
                progress = progress,
                onClose = { drawerOpen = false },
            )
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            AnimatedContent(
                targetState = model.tab,
                transitionSpec = {
                    if (reduced) {
                        fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade())
                    } else {
                        val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (slideInHorizontally(Motion.smooth()) { it / 4 * direction } + fadeIn(Motion.smooth())) togetherWith
                            (slideOutHorizontally(Motion.smooth()) { -it / 4 * direction } + fadeOut(Motion.quick()))
                    }
                },
                label = "tabs",
            ) { tab ->
                when (tab) {
                    Tab.HOME -> HomeScreen(model, onMenu = { drawerOpen = true })
                    Tab.BROWSE -> BrowseScreen(model, backEnabled = !drawerOpen)
                    Tab.STORAGE -> StorageScreen(model)
                    Tab.TOOLS -> ToolsScreen(model, onMenu = { drawerOpen = true })
                }
            }

            val inTask = model.tab == Tab.BROWSE &&
                (model.selection.isNotEmpty() || model.carry != null || model.editing != null)

            OperationOverlay(model, raised = inTask)
        }
    }
}
