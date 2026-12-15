package com.stickerworld.core.media.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Movie
import android.net.Uri
import java.io.Closeable

/**
 * Decodes GIF frames through android.graphics.Movie. Used only while building an
 * animated sticker; the app never ships a GIF at runtime.
 */
class GifFrameExtractor(
    context: Context,
    uri: Uri,
) : Closeable {
    private val movie: Movie? =
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { Movie.decodeStream(it) }
        }.getOrNull()

    val width: Int get() = movie?.width() ?: 0
    val height: Int get() = movie?.height() ?: 0

    fun durationMs(): Long = movie?.duration()?.toLong()?.takeIf { it > 0 } ?: 0L

    fun firstFrame(): Bitmap? = frameAt(0)

    fun frameAt(timeMs: Long): Bitmap? {
        val animation = movie ?: return null
        val frameWidth = animation.width()
        val frameHeight = animation.height()
        if (frameWidth <= 0 || frameHeight <= 0) return null
        val bitmap = Bitmap.createBitmap(frameWidth, frameHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        animation.setTime(timeMs.toInt())
        animation.draw(canvas, 0f, 0f)
        return bitmap
    }

    override fun close() = Unit
}
