package com.linkmind.app

import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asAndroidBitmap
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.URL
import java.util.Locale

private fun parseColor(hex: String) = runCatching { android.graphics.Color.parseColor(hex) }.getOrDefault(0xFF4263EB.toInt())

@Composable
fun HsvPicker(hex: String, onChange: (String) -> Unit, en: Boolean) {
    val initial = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(parseColor(hex), it) } }
    var hue by remember { mutableFloatStateOf(initial[0]) }
    var sat by remember { mutableFloatStateOf(initial[1]) }
    var value by remember { mutableFloatStateOf(initial[2]) }
    var emitted by remember { mutableStateOf(hex) }
    LaunchedEffect(hex) {
        if (!hex.equals(emitted, true)) {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(parseColor(hex), hsv)
            hue = hsv[0]; sat = hsv[1]; value = hsv[2]; emitted = hex
        }
    }
    fun update(h: Float, s: Float, v: Float) {
        hue = h; sat = s; value = v
        emitted = String.format(Locale.ROOT, "#%06X", android.graphics.Color.HSVToColor(floatArrayOf(h % 360f, s, v)) and 0xFFFFFF)
        onChange(emitted)
    }
    val color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue % 360f, sat, value)))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(Modifier.fillMaxWidth().height(52.dp), color = color, shape = RoundedCornerShape(12.dp),
            contentColor = if (color.red * .299f + color.green * .587f + color.blue * .114f > .55f) Color.Black else Color.White) {
            Box(contentAlignment = Alignment.Center) { Text(hex) }
        }
        Text((if (en) "Hue" else "色相") + " ${hue.toInt()}°")
        Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(8.dp)).background(
            Brush.horizontalGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))))
        Slider(hue, { update(it, sat, value) }, valueRange = 0f..359.99f)
        Text((if (en) "Saturation" else "饱和度") + " ${(sat * 100).toInt()}%")
        Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(8.dp)).background(
            Brush.horizontalGradient(listOf(Color.White, Color(android.graphics.Color.HSVToColor(floatArrayOf(hue % 360f, 1f, 1f)))))))
        Slider(sat, { update(hue, it, value) })
        Text((if (en) "Brightness" else "明度") + " ${(value * 100).toInt()}%")
        Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(8.dp)).background(
            Brush.horizontalGradient(listOf(Color.Black, Color(android.graphics.Color.HSVToColor(floatArrayOf(hue % 360f, sat, 1f)))))))
        Slider(value, { update(hue, sat, it) })
    }
}

// Request only the chosen website's origin; avoid sending bookmark paths to external favicon services.
private val faviconCache = LruCache<String, ImageBitmap>(64)
private fun iconOrigin(url:String):String?=runCatching {
    val u=URL(url); require(u.protocol=="https" && u.host.isNotBlank()); URL("https",u.host,u.port,"/favicon.ico").toString()
}.getOrNull()
private fun iconFile(ctx:Context,origin:String):java.io.File {
    val key=java.security.MessageDigest.getInstance("SHA-256").digest(origin.toByteArray()).joinToString(""){"%02x".format(it.toInt() and 255)}
    return java.io.File(java.io.File(ctx.cacheDir,"widget-icons"),"$key.png")
}
internal fun cachedWidgetFavicon(ctx:Context,url:String):Bitmap?{
    val origin=iconOrigin(url)?:return null
    faviconCache.get(origin)?.let{return it.asAndroidBitmap()}
    val f=iconFile(ctx,origin)
    if(!f.isFile)return null
    val bitmap=runCatching{BitmapFactory.decodeFile(f.path)}.getOrNull()?:return null
    faviconCache.put(origin,bitmap.asImageBitmap())
    return bitmap
}
private fun persistWidgetIcon(ctx:Context,origin:String,bitmap:ImageBitmap){
    runCatching{
        val file=iconFile(ctx,origin);val dir=file.parentFile?:return
        dir.mkdirs()
        val temp=java.io.File(dir,file.name+".tmp")
        temp.outputStream().use{bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
        if(!temp.renameTo(file))temp.delete()
        dir.listFiles()?.filter{it.extension=="png"}?.sortedByDescending{it.lastModified()}?.drop(64)?.forEach{it.delete()}
    }
}
private val iconRetryAfter = LruCache<String, Long>(128)
private const val ICON_RETRY_MS = 5 * 60_000L
// The same origin always uses the same lock. At most four fetches can run at once.
private val iconLocks = Array(4) { Mutex() }

private fun fetchWebsiteIcon(origin: String): ImageBitmap? {
    val connection = URL(origin).openConnection() as java.net.HttpURLConnection
    try {
        connection.connectTimeout = 2500
        connection.readTimeout = 2500
        connection.instanceFollowRedirects = false
        if (connection.responseCode !in 200..299) return null
        val bytes = connection.inputStream.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (out.size() + count > 262144) return null
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth !in 1..512 || options.outHeight !in 1..512) return null
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 128) {
            options.inSampleSize *= 2
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    } finally {
        connection.disconnect()
    }
}

@Composable
fun WebsiteIcon(url: String) {
    val context=LocalContext.current.applicationContext
    val origin = remember(url) {iconOrigin(url)}
    val scroll = LocalWallpaperList.current
    var icon by remember(origin) { mutableStateOf(origin?.let { faviconCache.get(it) }) }
    LaunchedEffect(origin, scroll) {
        val key = origin ?: return@LaunchedEffect
        if (icon != null) return@LaunchedEffect
        val lock = iconLocks[Math.floorMod(key.hashCode(), iconLocks.size)]
        lock.withLock {
            faviconCache.get(key)?.let { icon = it; return@withLock }
            if ((iconRetryAfter.get(key) ?: 0L) > SystemClock.elapsedRealtime()) return@withLock
            if (scroll != null && scroll.isScrollInProgress) {
                snapshotFlow { scroll.isScrollInProgress }.first { scrolling -> !scrolling }
            }
            val fetched = withContext(Dispatchers.IO) {
                val cached=cachedWidgetFavicon(context,url)?.asImageBitmap()
                val bitmap = cached ?: try { fetchWebsiteIcon(key) } catch (_: Exception) { null }
                if(bitmap!=null&&cached==null){persistWidgetIcon(context,key,bitmap);WidgetRefresh.request(context)}
                if (bitmap == null) iconRetryAfter.put(key, SystemClock.elapsedRealtime() + ICON_RETRY_MS)
                else faviconCache.put(key, bitmap)
                bitmap
            }
            if(scroll != null && scroll.isScrollInProgress) snapshotFlow { scroll.isScrollInProgress }.first { !it }
            icon = fetched
        }
    }
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
        val bitmap = icon
        if (bitmap != null) Image(bitmap, null, Modifier.size(24.dp))
        else Icon(Icons.Default.Language, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
