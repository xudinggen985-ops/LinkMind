package com.linkmind.app

import android.graphics.BitmapFactory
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
@Composable
fun WebsiteIcon(url: String) {
    val origin = remember(url) {
        runCatching {
            val u = URL(url)
            require(u.protocol == "https" && u.host.isNotBlank())
            URL("https", u.host, u.port, "/favicon.ico").toString()
        }.getOrNull()
    }
    val icon by produceState<ImageBitmap?>(null, origin) {
        value = origin?.let { key -> faviconCache.get(key) ?: withContext(Dispatchers.IO) {
            kotlinx.coroutines.delay(90)
            pickIcon(key) { endpoint->runCatching {
                val conn = URL(endpoint).openConnection() as java.net.HttpURLConnection
                try {
                    conn.connectTimeout = 2500; conn.readTimeout = 2500; conn.instanceFollowRedirects = false
                    val bytes = conn.inputStream.use { stream ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(4096)
                        while (true) { val n = stream.read(buf); if (n < 0) break; if (out.size() + n > 262144) error("Icon too large"); out.write(buf, 0, n) }
                        out.toByteArray()
                    }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    if (bounds.outWidth !in 1..512 || bounds.outHeight !in 1..512) null
                    else BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{
                        while(maxOf(bounds.outWidth,bounds.outHeight)/inSampleSize>144)inSampleSize*=2
                    })?.asImageBitmap()
                } finally { conn.disconnect() }
            }.getOrNull() }
        }?.also { faviconCache.put(key, it) } }
    }
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
        val bitmap = icon
        if (bitmap != null) Image(bitmap, null, Modifier.size(24.dp))
        else Icon(Icons.Default.Language, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
