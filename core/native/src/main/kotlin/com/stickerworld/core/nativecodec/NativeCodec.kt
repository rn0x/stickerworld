package com.stickerworld.core.nativecodec

import android.graphics.Bitmap

/**
 * Thin JNI surface over libwebp and libopus. All methods return null/false on
 * failure so callers can surface a human-readable error.
 */
object NativeCodec {
    init {
        System.loadLibrary("sticker_codec")
    }

    external fun encodeStaticWebp(
        bitmap: Bitmap,
        quality: Int,
        lossless: Boolean,
    ): ByteArray?

    external fun getWebpInfo(data: ByteArray): IntArray?

    external fun decodeStaticToBitmap(
        data: ByteArray,
        bitmap: Bitmap,
    ): Boolean

    external fun createAnimEncoder(
        width: Int,
        height: Int,
        loopCount: Int,
        minimizeSize: Boolean,
        quality: Int,
        method: Int,
    ): Long

    external fun addAnimFrame(
        handle: Long,
        bitmap: Bitmap,
        timestampMs: Int,
    ): Boolean

    external fun assembleAnimEncoder(handle: Long): ByteArray?

    external fun releaseAnimEncoder(handle: Long)

    external fun decodeAnimFrame(
        data: ByteArray,
        frameIndex: Int,
        bitmap: Bitmap,
    ): Int

    external fun encodeOpusOgg(
        pcm: ShortArray,
        sampleRate: Int,
        bitrate: Int,
    ): ByteArray?

    fun readInfo(data: ByteArray): WebpInfo? {
        val values = getWebpInfo(data) ?: return null
        if (values.size < 6) return null
        return WebpInfo(
            width = values[0],
            height = values[1],
            frameCount = values[2],
            loopCount = values[3],
            durationMs = values[4],
            minFrameDurationMs = values[5],
        )
    }
}

data class WebpInfo(
    val width: Int,
    val height: Int,
    val frameCount: Int,
    val loopCount: Int,
    val durationMs: Int,
    val minFrameDurationMs: Int,
) {
    val isAnimated: Boolean get() = frameCount > 1
}
