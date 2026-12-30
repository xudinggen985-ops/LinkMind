package com.linkmind.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Decode only the selected URI, with bounded memory; never upload the image. */
private fun decodeOcrImage(context: Context, uri: Uri): Pair<Bitmap, Int> {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val width = info.size.width
            val height = info.size.height
            val factor = minOf(1.0, 6144.0 / maxOf(width, height),
                kotlin.math.sqrt(12_000_000.0 / (width.toDouble() * height)))
            if (factor < 1.0) decoder.setTargetSize((width * factor).toInt().coerceAtLeast(1),
                (height * factor).toInt().coerceAtLeast(1))
        }
        return bitmap to 0 // ImageDecoder applies EXIF rotation.
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    require(options.outWidth > 0 && options.outHeight > 0) { "Invalid image" }
    var sample = 1
    while (maxOf(options.outWidth, options.outHeight) / sample > 6144 ||
        (options.outWidth.toLong() / sample) * (options.outHeight / sample) > 12_000_000) sample *= 2
    val rotation = runCatching {
        resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }
    }.getOrNull() ?: 0
    options.inJustDecodeBounds = false
    options.inSampleSize = sample
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: error("Cannot read image")
    return bitmap to rotation
}

/** Bundled Latin recognition is available without Play Services or a model download. */
internal suspend fun recognizeImageUrls(context: Context, uri: Uri): List<String> =
    withContext(Dispatchers.IO) {
        val (bitmap, rotation) = decodeOcrImage(context, uri)
        suspendCancellableCoroutine<List<String>> { continuation ->
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                recognizer.process(InputImage.fromBitmap(bitmap, rotation)).addOnCompleteListener { task ->
                    try {
                        if (continuation.isActive) {
                            if (task.isSuccessful) continuation.resume(extractImageUrls(task.result.text))
                            else continuation.resumeWithException(task.exception ?: IllegalStateException("Recognition canceled"))
                        }
                    } catch (error: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                    } finally {
                        recognizer.close()
                        bitmap.recycle()
                    }
                }
            } catch (error: Exception) {
                recognizer.close()
                bitmap.recycle()
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
    }
