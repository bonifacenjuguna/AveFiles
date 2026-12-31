package app.avefiles.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import app.avefiles.core.Apk
import app.avefiles.core.ApkEntry
import java.io.File

/** One permission an app asks for. [granted] is null where Android gives no plain yes or no. */
class AppPermission(val id: String, val label: String, val sensitive: Boolean, val granted: Boolean?)

enum class ComponentKind { ACTIVITIES, SERVICES, RECEIVERS, PROVIDERS }

/** Everything the app page shows that is read once from Android and from the APK files. */
class AppDetails(
    val id: String,
    val name: String,
    val icon: Bitmap?,
    val version: String,
    val code: Long,
    val system: Boolean,
    val updatedSystem: Boolean,
    val disabled: Boolean,
    val debuggable: Boolean,
    val minSdk: Int?,
    val targetSdk: Int,
    val compileSdk: Int?,
    val installed: Long,
    val updated: Long,
    val installer: String?,
    val uid: Int,
    val openable: Boolean,
    /** The base APK first, then any split parts. */
    val apks: List<File>,
    /** The files of each APK, in the same order. */
    val contents: List<List<ApkEntry>>,
    val abis: List<String>,
    val sha256: List<String>,
    val sha1: List<String>,
    val permissions: List<AppPermission>,
    val components: Map<ComponentKind, List<String>>,
    val size: AppSize?,
    val links: LinkInfo,
) {
    val apkBytes get() = apks.sumOf { it.length() }

    companion object {
        /** Sharp at the page's largest size and good enough to keep as a picture. */
        const val ICON_PX = 512

        /** Null when the app is no longer installed. Call away from the main thread. */
        fun read(context: Context, id: String): AppDetails? {
            val manager = context.packageManager
            // Asked for one at a time: a big app's full answer is too large for Android to send at once.
            fun info(flags: Int): PackageInfo? = runCatching { manager.getPackageInfo(id, flags) }.getOrNull()
            val basic = info(0) ?: return null
            val app = basic.applicationInfo ?: return null
            val apks = (listOf(app.sourceDir) + app.splitSourceDirs.orEmpty()).map(::File)
            val contents = apks.map { runCatching { Apk.entries(it) }.getOrDefault(emptyList()) }
            val certificates = certificates(manager, id)
            return AppDetails(
                id = id,
                name = app.loadLabel(manager).toString(),
                icon = runCatching {
                    val drawable = app.loadIcon(manager)
                    Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).also {
                        drawable.setBounds(0, 0, ICON_PX, ICON_PX)
                        drawable.draw(Canvas(it))
                    }
                }.getOrNull(),
                version = basic.versionName.orEmpty(),
                code = PackageInfoCompat.getLongVersionCode(basic),
                system = app.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                updatedSystem = app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0,
                disabled = !app.enabled,
                debuggable = app.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
                minSdk = app.minSdkVersion.takeIf { it > 0 },
                targetSdk = app.targetSdkVersion,
                compileSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) app.compileSdkVersion.takeIf { it > 0 } else null,
                installed = basic.firstInstallTime,
                updated = basic.lastUpdateTime,
                installer = installer(manager, id),
                uid = app.uid,
                openable = manager.getLaunchIntentForPackage(id) != null,
                apks = apks,
                contents = contents,
                abis = contents.flatMap { Apk.abis(it) }.distinct().sorted(),
                sha256 = certificates.map { Apk.fingerprint(it, "SHA-256") },
                sha1 = certificates.map { Apk.fingerprint(it, "SHA-1") },
                permissions = permissions(manager, info(PackageManager.GET_PERMISSIONS)),
                components = mapOf(
                    ComponentKind.ACTIVITIES to info(PackageManager.GET_ACTIVITIES or PackageManager.MATCH_DISABLED_COMPONENTS)?.activities?.map { it.name },
                    ComponentKind.SERVICES to info(PackageManager.GET_SERVICES or PackageManager.MATCH_DISABLED_COMPONENTS)?.services?.map { it.name },
                    ComponentKind.RECEIVERS to info(PackageManager.GET_RECEIVERS or PackageManager.MATCH_DISABLED_COMPONENTS)?.receivers?.map { it.name },
                    ComponentKind.PROVIDERS to info(PackageManager.GET_PROVIDERS or PackageManager.MATCH_DISABLED_COMPONENTS)?.providers?.map { it.name },
                ).mapValues { it.value.orEmpty().sorted() },
                size = if (AppStats.allowed(context)) AppStats.size(context, id) else null,
                links = LinkReader.read(context, id),
            )
        }

        @Suppress("DEPRECATION")
        private fun certificates(manager: PackageManager, id: String): List<ByteArray> = runCatching {
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.getPackageInfo(id, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
            } else {
                manager.getPackageInfo(id, PackageManager.GET_SIGNATURES).signatures
            }
            signatures.orEmpty().map { it.toByteArray() }
        }.getOrDefault(emptyList())

        @Suppress("DEPRECATION")
        private fun installer(manager: PackageManager, id: String): String? = runCatching {
            val from = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) manager.getInstallSourceInfo(id).installingPackageName
            else manager.getInstallerPackageName(id)
            from?.let { source ->
                runCatching { manager.getApplicationInfo(source, 0).loadLabel(manager).toString() }.getOrDefault(source)
            }
        }.getOrNull()

        @Suppress("DEPRECATION")
        private fun permissions(manager: PackageManager, info: PackageInfo?): List<AppPermission> {
            val flags = info?.requestedPermissionsFlags
            return info?.requestedPermissions.orEmpty().mapIndexed { i, id ->
                val known = runCatching { manager.getPermissionInfo(id, 0) }.getOrNull()
                val sensitive = known != null && known.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE == PermissionInfo.PROTECTION_DANGEROUS
                val label = known?.loadLabel(manager)?.toString()?.takeIf { it != id }
                    ?: id.substringAfterLast('.').replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
                AppPermission(
                    id, label.replaceFirstChar { it.uppercase() }, sensitive,
                    // Only the permissions a person is asked about are reliably marked.
                    if (!sensitive || flags == null) null else flags.getOrElse(i) { 0 } and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0,
                )
            }.sortedWith(compareByDescending<AppPermission> { it.sensitive }.thenByDescending { it.granted == true }.thenBy(app.avefiles.core.Letters.order) { it.label })
        }
    }
}
