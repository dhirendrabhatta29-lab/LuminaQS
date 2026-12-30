package dev.colorcc.app.ui.components

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

val LocalWallpaperBitmap = staticCompositionLocalOf<ImageBitmap?> { null }
val LocalHasWallpaperAccess = staticCompositionLocalOf { false }

fun hasAllFilesAccess(): Boolean = try {
    Environment.isExternalStorageManager()
} catch (_: Throwable) { false }

fun openAllFilesAccessSettings(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Throwable) {
        try {
            context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {}
    }
}

private fun drawableToScaledBitmap(drawable: Drawable, maxDim: Int = 900): Bitmap? {
    if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
        val src = drawable.bitmap
        val longest = max(src.width, src.height)
        if (longest <= maxDim) return src
        val scale = maxDim.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(src, (src.width * scale).roundToInt().coerceAtLeast(1), (src.height * scale).roundToInt().coerceAtLeast(1), true)
    }
    val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 720
    val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 1280
    val scale = if (max(w, h) > maxDim) maxDim.toFloat() / max(w, h).toFloat() else 1f
    val bmp = Bitmap.createBitmap((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    drawable.setBounds(0, 0, bmp.width, bmp.height)
    drawable.draw(Canvas(bmp))
    return bmp
}

private fun loadWallpaperImage(context: Context): ImageBitmap? = try {
    val wm = WallpaperManager.getInstance(context)
    val dr = try { wm.drawable } catch (_: Throwable) { null } ?: try { wm.fastDrawable } catch (_: Throwable) { null }
    dr?.let { drawableToScaledBitmap(it)?.asImageBitmap() }
} catch (_: Throwable) { null }

@Composable
fun WallpaperBackdropProvider(resumeTick: Int, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var hasAccess by remember { mutableStateOf(hasAllFilesAccess()) }
    var wallpaper by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(resumeTick) {
        val granted = hasAllFilesAccess()
        hasAccess = granted
        wallpaper = withContext(Dispatchers.IO) { if (granted) loadWallpaperImage(context) else null }
    }

    CompositionLocalProvider(LocalHasWallpaperAccess provides hasAccess, LocalWallpaperBitmap provides wallpaper, content = content)
}
