package com.stickerworld.core.nativecodec

import android.graphics.Bitmap
import java.io.Closeable

/**
 * Streaming animated WebP encoder. Frames are added one at a time so the whole
 * animation never has to sit in memory as a list of bitmaps.
 */
class WebpAnimationEncoder private constructor(
    private var handle: Long,
) : Closeable {
    private var assembled = false

    fun addFrame(
        bitmap: Bitmap,
        timestampMs: Int,
    ): Boolean {
        check(!assembled) { "Encoder has already been assembled" }
        val current = handle
        if (current == 0L) return false
        return NativeCodec.addAnimFrame(current, bitmap, timestampMs)
    }

    fun assemble(): ByteArray? {
        val current = handle
        if (current == 0L || assembled) return null
        assembled = true
        return NativeCodec.assembleAnimEncoder(current)
    }

    override fun close() {
        val current = handle
        handle = 0L
        if (current != 0L) {
            NativeCodec.releaseAnimEncoder(current)
        }
    }

    companion object {
        fun create(
            width: Int,
            height: Int,
            loopCount: Int = 0,
            minimizeSize: Boolean = true,
            quality: Int = 80,
            method: Int = 4,
        ): WebpAnimationEncoder? {
            val handle =
                NativeCodec.createAnimEncoder(
                    width = width,
                    height = height,
                    loopCount = loopCount,
                    minimizeSize = minimizeSize,
                    quality = quality,
                    method = method,
                )
            return if (handle == 0L) null else WebpAnimationEncoder(handle)
        }
    }
}
