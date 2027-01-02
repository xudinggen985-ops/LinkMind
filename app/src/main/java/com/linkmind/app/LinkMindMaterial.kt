package com.linkmind.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal val LinkMindPanelShape = RoundedCornerShape(16.dp)
internal val LinkMindShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(10.dp),
    medium = LinkMindPanelShape, large = LinkMindPanelShape, extraLarge = RoundedCornerShape(22.dp)
)

/** A single, restrained palette used by the home feed, settings and dialogs. */
internal fun linkMindScheme(dark: Boolean, accent: Color): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    fun neutral(light: Long, night: Long, tint: Float = .035f): Color =
        lerp(Color(if (dark) night else light), accent, tint)
    val background = neutral(0xFFF2F3F5, 0xFF17191D)
    val surface = neutral(0xFFFAFAFB, 0xFF22252A)
    val card = neutral(0xFFF7F7F8, 0xFF292D34)
    val variant = neutral(0xFFE9EBEF, 0xFF343941)
    val ink = if (dark) Color(0xFFF3F4F6) else Color(0xFF20232A)
    val secondaryInk = if (dark) Color(0xFFB9BEC8) else Color(0xFF5C626D)
    val accentInk = if (accent.luminance() > .179f) Color.Black else Color.White
    return base.copy(
        primary = accent, onPrimary = accentInk, primaryContainer = accent, onPrimaryContainer = accentInk,
        secondary = accent, secondaryContainer = lerp(card, accent, if (dark) .22f else .13f),
        onSecondaryContainer = ink, background = background, onBackground = ink,
        surface = surface, onSurface = ink, surfaceVariant = variant, onSurfaceVariant = secondaryInk,
        surfaceContainer = card, surfaceContainerLowest = background, surfaceContainerLow = surface,
        surfaceContainerHigh = variant, surfaceContainerHighest = neutral(0xFFDDE0E5, 0xFF40454D),
        surfaceTint = accent, outline = neutral(0xFF9297A1, 0xFF858B96, .05f),
        outlineVariant = neutral(0xFFDBDDE1, 0xFF3D424A, .03f)
    )
}

/** Blend the configured protection into one fill, rather than adding layers or text shadows per row. */
internal fun homePanelFill(scheme: ColorScheme, wallpaper: Boolean, opacity: Float,
    protection: String, strength: Float, shade: Float): Color {
    if (!wallpaper) return scheme.surfaceContainer
    val alpha = opacity.coerceIn(0f, 1f)
    val base = scheme.surfaceContainer.copy(alpha = alpha)
    val boost = when (protection) {
        "outline" -> strength * .20f
        "shade" -> shade
        "both" -> 1f - (1f - strength * .20f) * (1f - shade)
        else -> 0f
    }.coerceIn(0f, 1f)
    return scheme.surface.copy(alpha = (1f - alpha) * boost).compositeOver(base)
}

internal val LocalPanelMaterial = staticCompositionLocalOf { "matte" }

/** Cached optical surface: gradient fill and narrow edge, without framebuffer or live blur. */
private fun Modifier.lightGlass(tint:Color, dark:Boolean):Modifier=drawWithCache {
    val radius=16.dp.toPx().coerceAtMost(size.minDimension/2)
    val top=lerp(tint,Color.White.copy(alpha=tint.alpha),if(dark).05f else .12f)
    val bottom=lerp(tint,Color(if(dark)0xff080f1d else 0xff839ab8).copy(alpha=tint.alpha),if(dark).13f else .07f)
    val fill=Brush.verticalGradient(listOf(top,tint,bottom))
    val rim=Brush.linearGradient(listOf(Color.White.copy(alpha=if(dark).16f else .34f),Color.White.copy(alpha=.08f),Color(if(dark)0xff85a5cb else 0xff667b97).copy(alpha=if(dark).13f else .17f)),start=Offset.Zero,end=Offset(size.width,size.height))
    val line=.55.dp.toPx()
    onDrawBehind {
        drawRoundRect(fill,cornerRadius=CornerRadius(radius))
        if(size.width>line&&size.height>line)drawRoundRect(rim,topLeft=Offset(line/2,line/2),size=Size(size.width-line,size.height-line),cornerRadius=CornerRadius((radius-line/2).coerceAtLeast(0f)),style=Stroke(line))
    }
}
/** Fast, static background. No layout-coordinate sampling or live blur. */
@Composable
internal fun MattePanel(
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable BoxScope.() -> Unit
) {
    val dark=MaterialTheme.colorScheme.surface.luminance()<.35f
    val surface=when(LocalPanelMaterial.current){
        "glass"->modifier.lightGlass(tint,dark)
        "paper"->modifier.background(lerp(tint,Color(if(dark)0xff302b27 else 0xfff0e5d0).copy(alpha=tint.alpha),.26f),LinkMindPanelShape)
        else->modifier.background(tint,LinkMindPanelShape)
    }
    Box(surface,content=content)
}

/**
 * Pre-render the optional wallpaper blur once on a worker thread. A bounded
 * software bitmap plus separable running-sum box filter avoids live effects
 * during gestures. The original remains untouched for backups and crop editing.
 */
internal fun staticWallpaper(source: ImageBitmap, blurDp: Float): ImageBitmap {
    if (blurDp <= 0.1f) return source
    val original = source.asAndroidBitmap()
    val scale = minOf(1f, 640f / maxOf(original.width, original.height))
    val width = (original.width * scale).roundToInt().coerceAtLeast(1)
    val height = (original.height * scale).roundToInt().coerceAtLeast(1)
    val small = Bitmap.createScaledBitmap(original, width, height, true)
    val pixels = IntArray(width * height)
    small.getPixels(pixels, 0, width, 0, 0, width, height)
    if (small !== original) small.recycle()
    val radius = (blurDp * .65f).roundToInt().coerceIn(1, 24)
    val temp = IntArray(pixels.size)
    fun filter(input: IntArray, output: IntArray, horizontal: Boolean) {
        val lines = if (horizontal) height else width
        val length = if (horizontal) width else height
        val window = 2 * radius + 1
        for (line in 0 until lines) {
            fun index(position: Int): Int {
                val p = position.coerceIn(0, length - 1)
                return if (horizontal) line * width + p else p * width + line
            }
            var a = 0; var r = 0; var g = 0; var b = 0
            fun accumulate(pixel: Int, sign: Int) {
                a += sign * (pixel ushr 24)
                r += sign * ((pixel ushr 16) and 255)
                g += sign * ((pixel ushr 8) and 255)
                b += sign * (pixel and 255)
            }
            for (offset in -radius..radius) accumulate(input[index(offset)], 1)
            for (p in 0 until length) {
                output[index(p)] = ((a / window) shl 24) or ((r / window) shl 16) or
                    ((g / window) shl 8) or (b / window)
                accumulate(input[index(p - radius)], -1)
                accumulate(input[index(p + radius + 1)], 1)
            }
        }
    }
    // Two separable passes produce a soft, stationary background.
    filter(pixels, temp, true)
    filter(temp, pixels, false)
    filter(pixels, temp, true)
    filter(temp, pixels, false)
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}
