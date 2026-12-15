package com.stickerworld.core.media.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.Image
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import java.io.Closeable
import kotlin.math.max
import kotlin.math.min

/**
 * Streams frames from a video. The primary path decodes the video track once
 * with MediaCodec, which is dramatically faster than seeking with
 * MediaMetadataRetriever for every frame. A retriever based fallback keeps
 * unusual files working.
 */
@Suppress("TooGenericExceptionCaught")
class VideoFrameExtractor(
    context: Context,
    private val uri: Uri,
) : Closeable {
    private val appContext = context.applicationContext
    private var descriptor = runCatching { appContext.contentResolver.openAssetFileDescriptor(uri, "r") }.getOrNull()
    private val extractor = MediaExtractor()
    private val videoTrack: Int
    private val trackFormat: MediaFormat
    private val trackMime: String
    private val rotationDegrees: Int

    init {
        val fd = descriptor?.fileDescriptor ?: error("This video cannot be opened")
        extractor.setDataSource(fd)
        var track = -1
        var format: MediaFormat? = null
        for (index in 0 until extractor.trackCount) {
            val candidate = extractor.getTrackFormat(index)
            val mime = candidate.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("video/")) {
                track = index
                format = candidate
                break
            }
        }
        videoTrack = track
        trackFormat = format ?: error("This file has no video track")
        trackMime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
        rotationDegrees =
            if (trackFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                runCatching { trackFormat.getInteger(MediaFormat.KEY_ROTATION) }.getOrDefault(0)
            } else {
                0
            }
    }

    fun durationMs(): Long =
        if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
            trackFormat.getLong(MediaFormat.KEY_DURATION) / 1_000
        } else {
            0L
        }

    fun firstFrame(): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
            retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(1_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (error: Exception) {
            Log.w(LOG_TAG, "firstFrame failed", error)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun forEachFrame(
        frameRate: Int,
        maxDurationMs: Long,
        onFrame: (frame: Bitmap, timestampMs: Long) -> Boolean,
    ) {
        val total = min(durationMs(), maxDurationMs)
        if (total <= 0) return
        val started = android.os.SystemClock.elapsedRealtime()
        val outcome = runCatching { decodeWithCodec(frameRate, total, onFrame) }
        outcome.exceptionOrNull()?.let { error ->
            Log.w(LOG_TAG, "codec path failed", error)
        }
        val emitted = outcome.getOrDefault(-1)
        Log.d(
            LOG_TAG,
            "codec frames=$emitted ${SystemClock.elapsedRealtime() - started}ms " +
                "size=${trackFormat.getInteger(MediaFormat.KEY_WIDTH)}x" +
                trackFormat.getInteger(MediaFormat.KEY_HEIGHT),
        )
        if (emitted <= 0) {
            val fallbackStarted = SystemClock.elapsedRealtime()
            var count = 0
            decodeWithRetriever(frameRate, total) { frame, timestamp ->
                count++
                onFrame(frame, timestamp)
            }
            Log.d(
                LOG_TAG,
                "fallback frames=$count ${SystemClock.elapsedRealtime() - fallbackStarted}ms",
            )
        }
    }

    @Suppress("NestedBlockDepth", "LongMethod") // Codec draining is inherently nested.
    private fun decodeWithCodec(
        frameRate: Int,
        totalMs: Long,
        onFrame: (Bitmap, Long) -> Boolean,
    ): Int {
        var codec: MediaCodec? = null
        try {
            extractor.selectTrack(videoTrack)
            extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val decoder = MediaCodec.createDecoderByType(trackMime)
            codec = decoder
            decoder.configure(trackFormat, null, null, 0)
            decoder.start()

            val intervalUs = 1_000_000L / frameRate
            val endUs = totalMs * 1_000
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var nextTargetUs = 0L
            var emitted = 0

            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val input = decoder.getInputBuffer(inputIndex) ?: error("No input buffer")
                        val sampleSize = extractor.readSampleData(input, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = decoder.dequeueOutputBuffer(info, TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> {
                        if (outputIndex >= 0) {
                            val presentationUs = max(0L, info.presentationTimeUs)
                            val reachedTarget = presentationUs + intervalUs / 2 >= nextTargetUs
                            if (info.size > 0 && reachedTarget && presentationUs < endUs) {
                                val image = runCatching { decoder.getOutputImage(outputIndex) }.getOrNull()
                                val frame =
                                    image?.let { current ->
                                        try {
                                            runCatching { imageToBitmap(current) }
                                                .onFailure { error ->
                                                    Log.w(LOG_TAG, "frame conversion failed", error)
                                                }.getOrNull()
                                        } finally {
                                            current.close()
                                        }
                                    }
                                if (frame != null) {
                                    val timestampMs = nextTargetUs / 1_000
                                    nextTargetUs += intervalUs
                                    emitted++
                                    if (!onFrame(frame, timestampMs)) {
                                        decoder.releaseOutputBuffer(outputIndex, false)
                                        return emitted
                                    }
                                }
                            }
                            decoder.releaseOutputBuffer(outputIndex, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }
            return emitted
        } finally {
            codec?.let { active ->
                runCatching { active.stop() }
                runCatching { active.release() }
            }
        }
    }

    private fun decodeWithRetriever(
        frameRate: Int,
        totalMs: Long,
        onFrame: (Bitmap, Long) -> Boolean,
    ) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            val interval = 1_000L / frameRate
            var timestamp = 0L
            while (timestamp < totalMs) {
                val frame =
                    retriever.getFrameAtTime(
                        timestamp * 1_000,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                    ) ?: break
                if (!onFrame(frame, timestamp)) {
                    frame.recycle()
                    return
                }
                timestamp += interval
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val sourceWidth = image.width
        val sourceHeight = image.height
        val step = max(1, max(sourceWidth, sourceHeight) / MAX_CONVERSION_DIMENSION)
        val width = max(1, sourceWidth / step)
        val height = max(1, sourceHeight / step)

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBytes = copyPlane(yPlane)
        val uBytes = copyPlane(uPlane)
        val vBytes = copyPlane(vPlane)
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        val pixels = IntArray(width * height)
        var index = 0
        var outputRow = 0
        while (outputRow < height) {
            val sourceY = min(outputRow * step, sourceHeight - 1)
            val yLine = sourceY * yRowStride
            val uvLine = (sourceY / 2)
            val uLine = uvLine * uRowStride
            val vLine = uvLine * vRowStride
            var outputColumn = 0
            while (outputColumn < width) {
                val sourceX = min(outputColumn * step, sourceWidth - 1)
                val yValue = yBytes[min(yLine + sourceX * yPixelStride, yBytes.lastIndex)].toInt() and 0xFF
                val uValue = uBytes[min(uLine + (sourceX / 2) * uPixelStride, uBytes.lastIndex)].toInt() and 0xFF
                val vValue = vBytes[min(vLine + (sourceX / 2) * vPixelStride, vBytes.lastIndex)].toInt() and 0xFF

                val c = yValue - 16
                val d = uValue - 128
                val e = vValue - 128
                val r = clamp((298 * c + 409 * e + 128) shr 8)
                val g = clamp((298 * c - 100 * d - 208 * e + 128) shr 8)
                val b = clamp((298 * c + 516 * d + 128) shr 8)
                pixels[index++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                outputColumn++
            }
            outputRow++
        }

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return if (rotationDegrees == 0) bitmap else bitmap.rotate(rotationDegrees)
    }

    private fun copyPlane(plane: Image.Plane): ByteArray {
        val buffer = plane.buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return bytes
    }

    private fun Bitmap.rotate(degrees: Int): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
        if (rotated != this) recycle()
        return rotated
    }

    private fun clamp(value: Int): Int = value.coerceIn(0, 255)

    override fun close() {
        runCatching { extractor.release() }
        runCatching { descriptor?.close() }
        descriptor = null
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
        const val LOG_TAG = "VideoFrames"

        // The sticker canvas is 512 px, so decoding the whole 1080p frame cost
        // time without adding visible detail. Halving it is four times cheaper.
        const val MAX_CONVERSION_DIMENSION = 768
    }
}
