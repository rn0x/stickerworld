package com.stickerworld.feature.editor

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Decodes a source image at a bounded size for editing. Keeps peak memory low
 * by never decoding the full-resolution camera file.
 */
internal fun decodeBitmap(
    context: Context,
    uri: Uri,
    maxSize: Int = 1024,
): Bitmap? =
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodeWithImageDecoder(context.contentResolver, uri, maxSize)
        } else {
            decodeWithBitmapFactory(context.contentResolver, uri, maxSize)
        }
    }.getOrNull()

@RequiresApi(Build.VERSION_CODES.P)
private fun decodeWithImageDecoder(
    resolver: ContentResolver,
    uri: Uri,
    maxSize: Int,
): Bitmap {
    val source = ImageDecoder.createSource(resolver, uri)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val shortestSide = min(info.size.width, info.size.height)
        if (shortestSide > maxSize) {
            val scale = maxSize.toFloat() / shortestSide
            decoder.setTargetSize(
                (info.size.width * scale).roundToInt().coerceAtLeast(1),
                (info.size.height * scale).roundToInt().coerceAtLeast(1),
            )
        }
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}

private fun decodeWithBitmapFactory(
    resolver: ContentResolver,
    uri: Uri,
    maxSize: Int,
): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        return null
    }

    var sampleSize = 1
    while (min(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= maxSize) {
        sampleSize *= 2
    }

    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, options)
    }
}
