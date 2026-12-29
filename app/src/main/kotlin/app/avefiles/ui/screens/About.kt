package app.avefiles.ui.screens

import androidx.core.app.NotificationManagerCompat
import app.avefiles.Words
import app.avefiles.ui.WordButton
import androidx.compose.ui.res.stringResource

import androidx.compose.runtime.mutableStateOf
import app.avefiles.data.AppStats
import app.avefiles.data.StorageAccess
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import android.provider.Settings
import android.net.Uri
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import app.avefiles.R
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.ui.icons.Glyphs

@Composable
internal fun About(close: () -> Unit) {
    val context = LocalContext.current
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            val colors = MaterialTheme.colorScheme
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                WordButton(close, Glyphs.Back, stringResource(R.string.s_0_back))
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painterResource(R.drawable.ic_launcher_foreground), null,
                        Modifier.size(96.dp).clip(RoundedCornerShape(26.dp)).background(Color.White).graphicsLayer { scaleX = 1.3f; scaleY = 1.3f },
                    )
                    Text(stringResource(R.string.ui_avefiles), Modifier.padding(top = 14.dp), style = MaterialTheme.typography.headlineMedium)
                    VersionLine(version.orEmpty())
                    Text(stringResource(R.string.ui_your_files_stay_yours), Modifier.padding(top = 22.dp, bottom = 32.dp), style = MaterialTheme.typography.bodyLarge)
                }
                Column(Modifier.padding(horizontal = 24.dp)) {
                    Text(stringResource(R.string.ui_privacy), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
                    listOf(
                        Triple(Glyphs.Smartphone, Words.of(R.string.m_146_stays_on_your_phone), Words.of(R.string.m_147_avefiles_does_its_work_on_this)),
                        Triple(Glyphs.WifiOff, Words.of(R.string.m_148_no_internet), Words.of(R.string.m_149_the_app_has_no_internet_permis)),
                        Triple(Glyphs.Ban, Words.of(R.string.m_150_no_tracking_no_ads), Words.of(R.string.m_151_there_are_no_analytics_and_no)),
                        Triple(Glyphs.ShieldCheck, Words.of(R.string.m_152_permissions_kept_in_check), Words.of(R.string.m_153_the_project_build_fails_if_a_n)),
                    ).forEachIndexed { i, (icon, heading, body) ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 56.dp), color = colors.outlineVariant)
                        Row(Modifier.padding(vertical = 14.dp)) {
                            Box(Modifier.size(40.dp).background(colors.onSurface.copy(alpha = 0.08f), CircleShape), Alignment.Center) {
                                Icon(icon, null, Modifier.size(20.dp))
                            }
                            Column(Modifier.padding(start = 16.dp)) {
                                Text(heading, style = MaterialTheme.typography.titleSmall)
                                Text(body, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
                PolicyLink()
                // After Privacy, so it is read before anything is allowed or revoked.
                PermissionsLink()
            }
        }
    }
}

/**
 * The secret door to the changelog. It must keep looking like a plain version line:
 * no pill, border, icon, colour or ripple (docs/HANDOFF.md, "The secret version line").
 */
@Composable
private fun VersionLine(version: String) {
    var open by remember { mutableStateOf(false) }
    Text(
        Words.of(R.string.m_145_version, version),
        Modifier.clickable(interactionSource = null, indication = null) { open = true }.padding(horizontal = 16.dp, vertical = 2.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
    if (open) Changelog { open = false }
}

/**
 * What AveFiles has been allowed, each a tap from the system switch that takes it back.
 * Android does not let an app flip these itself.
 */
@Composable
private fun AccessSwitches() {
    val context = LocalContext.current
    var seen by remember { mutableIntStateOf(0) }
    // Read again on return from Settings.
    LifecycleResumeEffect(Unit) {
        seen++
        onPauseOrDispose { }
    }
    val files = remember(seen) { StorageAccess.isGranted(context) }
    val usage = remember(seen) { AppStats.allowed(context) }
    val installs = remember(seen) { context.packageManager.canRequestPackageInstalls() }
    val notices = remember(seen) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val system = remember(seen) { Settings.System.canWrite(context) }
    fun open(action: String) {
        runCatching { context.startActivity(Intent(action, Uri.fromParts("package", context.packageName, null))) }
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 24.dp)) {
        Text(stringResource(R.string.ui_your_access), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
        listOf(
            Triple(Words.of(R.string.w_files), files) {
                if (StorageAccess.usesSettingsScreen) StorageAccess.openAllFilesSettings(context)
                else StorageAccess.openAppDetails(context)
            },
            Triple(Words.of(R.string.m_154_app_sizes), usage) { AppStats.openSettings(context) },
            Triple(Words.of(R.string.m_155_installing_apps), installs) { open(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) },
            Triple(Words.of(R.string.m_156_notifications), notices) {
                runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                Unit
            },
            Triple(Words.of(R.string.m_157_system_settings), system) { open(Settings.ACTION_MANAGE_WRITE_SETTINGS) },
        ).forEach { (name, on, change) ->
            Row(Modifier.fillMaxWidth().clickable(onClick = change).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                // A lit dot for allowed, a hollow one for not.
                Box(
                    Modifier.size(12.dp).then(
                        if (on) Modifier.background(Color(0xFF22C55E), CircleShape)
                        else Modifier.border(1.5.dp, colors.outline, CircleShape),
                    ),
                )
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    Text(if (on) stringResource(R.string.s_98_allowed) else stringResource(R.string.s_99_not_allowed), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Text(if (on) stringResource(R.string.s_100_revoke) else stringResource(R.string.s_101_allow), color = colors.primary, fontWeight = FontWeight.Bold)
            }
        }
        Text(stringResource(R.string.ui_these_open_androids_settings_android_may), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/** A pill that opens every permission on a page of its own. */
@Composable
private fun PermissionsLink() {
    var open by remember { mutableStateOf(false) }
    Text(
        stringResource(R.string.perm_title),
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 32.dp).clip(CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable { open = true }.padding(vertical = 14.dp),
        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
    if (open) Dialog({ open = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                WordButton({ open = false }, Glyphs.Back, stringResource(R.string.s_0_back))
                Text(stringResource(R.string.perm_title), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineSmall)
                AccessSwitches()
                InstallPermissions()
            }
        }
    }
}

/** The rest of the manifest: granted on install, with no switch to take back. Keep in step with it. */
@Composable
private fun InstallPermissions() {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
        Text(stringResource(R.string.perm_always), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
        listOf(
            R.string.perm_background to R.string.perm_background_body,
            R.string.perm_awake to R.string.perm_awake_body,
            R.string.perm_apps to R.string.perm_apps_body,
            R.string.perm_uninstall to R.string.perm_uninstall_body,
            R.string.perm_fingerprint to R.string.perm_fingerprint_body,
        ).forEachIndexed { i, (name, body) ->
            if (i > 0) HorizontalDivider(color = colors.outlineVariant)
            Column(Modifier.padding(vertical = 14.dp)) {
                Text(stringResource(name), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(body), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        Text(stringResource(R.string.perm_always_note), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/** Opens the full policy, kept inside the app because AveFiles has no internet. */
@Composable
private fun PolicyLink() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val ink = MaterialTheme.colorScheme.onBackground
    Text(
        stringResource(R.string.s_102_read_the_privacy_policy),
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).clip(CircleShape)
            .background(ink).clickable { open = true }.padding(vertical = 14.dp),
        color = MaterialTheme.colorScheme.background, style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
    if (open) Dialog({ open = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            val lines = remember { 
                val own = "privacy-${app.avefiles.AppLanguage.assetCode(app.avefiles.Words.locale())}.txt"
                val name = if (own in context.assets.list("").orEmpty()) own else "privacy.txt"
                context.assets.open(name).bufferedReader().use { it.readLines() }
             }
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                WordButton({ open = false }, Glyphs.Back, stringResource(R.string.s_0_back))
                Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
                    Text(stringResource(R.string.ui_privacy_policy), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.headlineSmall)
                    lines.forEach {
                        if (it.startsWith("## ")) Text(it.drop(3), Modifier.padding(top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
                        else if (it.isNotEmpty()) Text(it, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
