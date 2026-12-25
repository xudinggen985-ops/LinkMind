package com.linkmind.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File

internal data class StartupWallpaper(
    val bitmap: ImageBitmap? = null,
    val samples: WallpaperSamples? = null,
    val failed: Boolean = false
)

/** Power-of-two sampling bounds decoding work for older or larger wallpaper files. */
internal fun startupWallpaperSample(width: Int, height: Int, displayMax: Int): Int {
    val target = (displayMax * 1.25f).toInt().coerceIn(1600, 3072)
    var sample = 1
    while (maxOf(width, height) / sample > target) sample *= 2
    return sample
}

/** Must run off the main thread. A valid image and its contrast are one startup snapshot. */
internal fun prepareStartupWallpaper(context: Context): StartupWallpaper {
    val file = File(context.filesDir, "background.jpg")
    if (!file.isFile) return StartupWallpaper()
    return try {
        val bitmap = WallpaperMemory.get(file) ?: run {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return StartupWallpaper(failed = true)
            val metrics = context.resources.displayMetrics
            val sample = startupWallpaperSample(bounds.outWidth, bounds.outHeight,
                maxOf(metrics.widthPixels, metrics.heightPixels))
            val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            })?.asImageBitmap() ?: return StartupWallpaper(failed = true)
            WallpaperMemory.put(file, decoded)
            decoded
        }
        val samples = try { WallpaperSamples(bitmap) } catch (_: Exception) { null }
        StartupWallpaper(bitmap, samples)
    } catch (_: Exception) {
        StartupWallpaper(failed = true)
    } catch (_: OutOfMemoryError) {
        StartupWallpaper(failed = true)
    }
}
