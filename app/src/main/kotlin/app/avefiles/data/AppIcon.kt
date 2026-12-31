package app.avefiles.data

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.VectorDrawable
import android.util.DisplayMetrics
import kotlin.math.max

/** An app's icon from its densest resources, not the copy sized for this screen. */
object AppIcon {
    /** Drawn icons have no pixel size of their own, so this is how large they are kept. */
    private const val DRAWN_PX = 1024
    private const val LIMIT_PX = 2048

    private fun drawable(manager: PackageManager, app: ApplicationInfo): Drawable = runCatching {
        if (app.icon == 0) null
        else manager.getResourcesForApplication(app).getDrawableForDensity(app.icon, DisplayMetrics.DENSITY_XXXHIGH, null)
    }.getOrNull() ?: app.loadIcon(manager)

    private fun size(icon: Drawable): Int = when (icon) {
        is BitmapDrawable -> max(icon.bitmap.width, icon.bitmap.height)
        // A layer is half as large again as the part of it that shows.
        is AdaptiveIconDrawable -> listOfNotNull(icon.background, icon.foreground).maxOfOrNull { layer ->
            when (layer) {
                is BitmapDrawable -> max(layer.bitmap.width, layer.bitmap.height) * 2 / 3
                is ColorDrawable -> 0
                else -> DRAWN_PX
            }
        }?.takeIf { it > 0 } ?: DRAWN_PX
        is VectorDrawable -> DRAWN_PX
        else -> icon.intrinsicWidth.takeIf { it > 0 } ?: DRAWN_PX
    }

    /** At [px] pixels, or at the icon's own size when [px] is null. */
    fun load(manager: PackageManager, app: ApplicationInfo, px: Int? = null): Bitmap? = runCatching {
        val icon = drawable(manager, app)
        val side = px ?: size(icon).coerceAtMost(LIMIT_PX)
        Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also {
            icon.setBounds(0, 0, side, side)
            icon.draw(Canvas(it))
        }
    }.getOrNull()
}
