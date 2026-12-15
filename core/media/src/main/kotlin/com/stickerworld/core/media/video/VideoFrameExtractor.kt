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
import android.os.Build
import android.os.SystemClock
import android.util.Log
import java.io.Closeable
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Streams frames from a video with accurate colour conversion (BT.601/709/2020,
 * limited/full range), crop-rect aware anti-aliased downscaling, rotation and
 * arbitrary trim start. The primary path decodes the track once with
 * MediaCodec; a retriever fallback keeps unusual files working.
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
    private val trackWidth: Int
    private val trackHeight: Int
    private val rotationDegrees: Int
    private var converter: YuvConverter
    private var previewRetriever: MediaMetadataRetriever? = null
    private var pixelBuffer = IntArray(0)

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
        trackWidth = trackFormat.getInteger(MediaFormat.KEY_WIDTH)
        trackHeight = trackFormat.getInteger(MediaFormat.KEY_HEIGHT)
        rotationDegrees =
            if (trackFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                runCatching { trackFormat.getInteger(MediaFormat.KEY_ROTATION) }.getOrDefault(0)
            } else {
                0
            }
        converter = YuvConverter.forFormat(trackFormat, fallback = null)
    }

    fun durationMs(): Long =
        if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
            trackFormat.getLong(MediaFormat.KEY_DURATION) / 1_000
        } else {
            0L
        }

    fun firstFrame(): Bitmap? = previewFrameAt(0L, maxSize = 512)

    /**
     * Returns one preview frame near [timeMs] scaled to [maxSize]. Used by the
     * editor scrubber/playback loop; call from an IO dispatcher.
     */
    fun previewFrameAt(
        timeMs: Long,
        maxSize: Int = 512,
    ): Bitmap? {
        val retriever =
            previewRetriever ?: run {
                val created = MediaMetadataRetriever()
                val ready =
                    runCatching { created.setDataSource(appContext, uri) }
                        .onFailure { error ->
                            Log.w(LOG_TAG, "preview data source failed", error)
                            runCatching { created.release() }
                        }.isSuccess
                if (!ready) return null
                previewRetriever = created
                created
            }
        return try {
            val timeUs = timeMs.coerceAtLeast(0L) * 1_000L
            val frame =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        maxSize,
                        maxSize,
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                }
            frame?.let { orientedForPreview(it) }?.let { fitForPreview(it, maxSize) }
        } catch (error: Exception) {
            Log.w(LOG_TAG, "preview frame failed", error)
            null
        }
    }

    /**
     * Some platform versions return preview frames already rotated by the
     * rotation metadata while others return the coded orientation. Compare the
     * frame orientation with the coded track dimensions so preview matches the
     * encoder either way.
     */
    private fun orientedForPreview(frame: Bitmap): Bitmap {
        if (rotationDegrees % 180 == 0) return frame
        val codedLandscape = trackWidth > trackHeight
        val frameLandscape = frame.width > frame.height
        if (codedLandscape == frameLandscape) {
            return frame.rotate(rotationDegrees)
        }
        return frame
    }

    private fun fitForPreview(
        frame: Bitmap,
        maxSize: Int,
    ): Bitmap {
        val longest = max(frame.width, frame.height)
        if (longest <= maxSize) return frame
        val scale = maxSize.toFloat() / longest
        val width = max(1, (frame.width * scale).roundToInt())
        val height = max(1, (frame.height * scale).roundToInt())
        val scaled = Bitmap.createScaledBitmap(frame, width, height, true)
        if (scaled !== frame) frame.recycle()
        return scaled
    }

    fun forEachFrame(
        frameRate: Int,
        maxDurationMs: Long,
        startMs: Long = 0L,
        onFrame: (frame: Bitmap, timestampMs: Long) -> Boolean,
    ) {
        val duration = durationMs()
        if (duration <= 0L) return
        val safeStart = startMs.coerceIn(0L, max(0L, duration - 1L))
        val total = min(duration - safeStart, maxDurationMs)
        if (total <= 0L) return

        val started = SystemClock.elapsedRealtime()
        val emitted =
            try {
                decodeWithCodec(frameRate, total, safeStart, onFrame)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(LOG_TAG, "codec path failed", error)
                -1
            }
        Log.d(
            LOG_TAG,
            "codec frames=$emitted ${SystemClock.elapsedRealtime() - started}ms " +
                "start=$safeStart total=$total size=${trackFormat.getInteger(MediaFormat.KEY_WIDTH)}x" +
                trackFormat.getInteger(MediaFormat.KEY_HEIGHT),
        )
        if (emitted <= 0) {
            val fallbackStarted = SystemClock.elapsedRealtime()
            var count = 0
            decodeWithRetriever(frameRate, total, safeStart) { frame, timestamp ->
                count++
                onFrame(frame, timestamp)
            }
            Log.d(LOG_TAG, "fallback frames=$count ${SystemClock.elapsedRealtime() - fallbackStarted}ms")
        }
    }

    @Suppress("NestedBlockDepth", "LongMethod", "CyclomaticComplexMethod")
    private fun decodeWithCodec(
        frameRate: Int,
        totalMs: Long,
        startMs: Long,
        onFrame: (Bitmap, Long) -> Boolean,
    ): Int {
        var codec: MediaCodec? = null
        try {
            extractor.selectTrack(videoTrack)
            val startUs = startMs * 1_000L
            val endUs = startUs + totalMs * 1_000L
            extractor.seekTo(
                startUs,
                if (startMs <= 0L) {
                    MediaExtractor.SEEK_TO_CLOSEST_SYNC
                } else {
                    MediaExtractor.SEEK_TO_PREVIOUS_SYNC
                },
            )
            val decoder = MediaCodec.createDecoderByType(trackMime)
            codec = decoder
            decoder.configure(trackFormat, null, null, 0)
            decoder.start()

            val intervalUs = 1_000_000L / frameRate
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastGrid = -1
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
                            val sampleTime = extractor.sampleTime
                            if (sampleTime >= endUs) {
                                decoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    0,
                                    0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    sampleSize,
                                    sampleTime.coerceAtLeast(0L),
                                    0,
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                when (val outputIndex = decoder.dequeueOutputBuffer(info, TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        converter = YuvConverter.forFormat(decoder.outputFormat, converter)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> {
                        if (outputIndex >= 0) {
                            val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            var stopRequested = false
                            if (info.size > 0) {
                                val relativeUs = info.presentationTimeUs - startUs
                                val grid =
                                    if (relativeUs >= -intervalUs / 2 && relativeUs < totalMs * 1_000L) {
                                        ((relativeUs + intervalUs / 2).coerceAtLeast(0L) / intervalUs).toInt()
                                    } else {
                                        -1
                                    }
                                if (grid > lastGrid) {
                                    val image = runCatching { decoder.getOutputImage(outputIndex) }.getOrNull()
                                    val frame =
                                        image?.let { current ->
                                            try {
                                                runCatching { imageToBitmap(current) }
                                                    .onFailure {
                                                            error ->
                                                        Log.w(LOG_TAG, "frame conversion failed", error)
                                                    }
                                                    .getOrNull()
                                            } finally {
                                                current.close()
                                            }
                                        }
                                    if (frame != null) {
                                        val timestampUs = grid * intervalUs
                                        lastGrid = grid
                                        emitted++
                                        if (!onFrame(frame, timestampUs / 1_000L)) {
                                            stopRequested = true
                                        }
                                    }
                                }
                            }
                            decoder.releaseOutputBuffer(outputIndex, false)
                            if (stopRequested) return emitted
                            if (eos) outputDone = true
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
        startMs: Long,
        onFrame: (Bitmap, Long) -> Boolean,
    ) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            val intervalUs = 1_000_000L / frameRate
            val startUs = startMs * 1_000L
            val totalUs = totalMs * 1_000L
            var grid = 0
            while (grid * intervalUs < totalUs) {
                val timestampUs = startUs + grid * intervalUs
                val frame =
                    retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST) ?: break
                if (!onFrame(frame, grid * intervalUs / 1_000L)) {
                    frame.recycle()
                    return
                }
                grid++
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod") // YUV plane conversion plus crop/box filtering.
    private fun imageToBitmap(image: Image): Bitmap {
        val crop = image.cropRect
        val bufferWidth = image.width
        val bufferHeight = image.height
        val cropLeft = if (crop.width() > 0) crop.left else 0
        val cropTop = if (crop.height() > 0) crop.top else 0
        val sourceWidth = if (crop.width() > 0) crop.width() else bufferWidth
        val sourceHeight = if (crop.height() > 0) crop.height() else bufferHeight
        val longest = max(sourceWidth, sourceHeight)
        val step = max(1, (longest + MAX_CONVERSION_DIMENSION - 1) / MAX_CONVERSION_DIMENSION)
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

        val activeConverter = converter
        val yTable = activeConverter.yTable
        val rV = activeConverter.rV
        val gU = activeConverter.gU
        val gV = activeConverter.gV
        val bU = activeConverter.bU
        val lastCropX = cropLeft + sourceWidth - 1
        val lastCropY = cropTop + sourceHeight - 1
        val maxChromaX = max(0, bufferWidth / 2 - 1)
        val maxChromaY = max(0, bufferHeight / 2 - 1)
        val box = step > 1
        val boxOffset = (step - 1).coerceAtLeast(1)
        val chromaStep = step / 2
        val pixels =
            if (pixelBuffer.size >= width * height) {
                pixelBuffer
            } else {
                IntArray(
                    width * height,
                ).also { pixelBuffer = it }
            }
        var index = 0
        var outputRow = 0
        while (outputRow < height) {
            val sourceY = min(cropTop + outputRow * step, lastCropY)
            val sampleY2 = if (box) min(sourceY + boxOffset, lastCropY) else sourceY
            val yLine1 = sourceY * yRowStride
            val yLine2 = sampleY2 * yRowStride
            val chromaY = min((sourceY + chromaStep) / 2, maxChromaY)
            val uLine = chromaY * uRowStride
            val vLine = chromaY * vRowStride
            var outputColumn = 0
            while (outputColumn < width) {
                val sourceX = min(cropLeft + outputColumn * step, lastCropX)
                val yIndex1 = yLine1 + sourceX * yPixelStride
                val yValue: Int
                if (box) {
                    val sampleX2 = min(sourceX + boxOffset, lastCropX)
                    val sum =
                        (yBytes[yIndex1].toInt() and 0xFF) +
                            (yBytes[yLine1 + sampleX2 * yPixelStride].toInt() and 0xFF) +
                            (yBytes[yLine2 + sourceX * yPixelStride].toInt() and 0xFF) +
                            (yBytes[yLine2 + sampleX2 * yPixelStride].toInt() and 0xFF)
                    yValue = sum shr 2
                } else {
                    yValue = yBytes[yIndex1].toInt() and 0xFF
                }
                var chromaX = sourceX shr 1
                if (chromaX > maxChromaX) chromaX = maxChromaX
                val uValue = uBytes[uLine + chromaX * uPixelStride].toInt() and 0xFF
                val vValue = vBytes[vLine + chromaX * vPixelStride].toInt() and 0xFF
                val yTerm = yTable[yValue]
                val rRaw = (yTerm + rV[vValue]) shr 10
                val gRaw = (yTerm + gU[uValue] + gV[vValue]) shr 10
                val bRaw = (yTerm + bU[uValue]) shr 10
                val r =
                    if (rRaw < 0) {
                        0
                    } else if (rRaw > 255) {
                        255
                    } else {
                        rRaw
                    }
                val g =
                    if (gRaw < 0) {
                        0
                    } else if (gRaw > 255) {
                        255
                    } else {
                        gRaw
                    }
                val b =
                    if (bRaw < 0) {
                        0
                    } else if (bRaw > 255) {
                        255
                    } else {
                        bRaw
                    }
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
        if (rotated !== this) recycle()
        return rotated
    }

    override fun close() {
        runCatching { extractor.release() }
        runCatching { descriptor?.close() }
        descriptor = null
        previewRetriever?.let { runCatching { it.release() } }
        previewRetriever = null
    }

    private enum class ColorStandard {
        BT601,
        BT709,
        BT2020,
    }

    private class YuvConverter private constructor(
        val fullRange: Boolean,
        val standard: ColorStandard,
    ) {
        private val yOffset = if (fullRange) 0.0 else 16.0
        private val yScale = if (fullRange) 1.0 else 255.0 / 219.0
        private val cScale = if (fullRange) 1.0 else 255.0 / 224.0
        private val kr =
            when (standard) {
                ColorStandard.BT601 -> 1.402
                ColorStandard.BT709 -> 1.5748
                ColorStandard.BT2020 -> 1.4746
            }
        private val kb =
            when (standard) {
                ColorStandard.BT601 -> 1.772
                ColorStandard.BT709 -> 1.8556
                ColorStandard.BT2020 -> 1.8814
            }
        private val kgU =
            when (standard) {
                ColorStandard.BT601 -> 0.344136
                ColorStandard.BT709 -> 0.1873
                ColorStandard.BT2020 -> 0.16455
            }
        private val kgV =
            when (standard) {
                ColorStandard.BT601 -> 0.714136
                ColorStandard.BT709 -> 0.4681
                ColorStandard.BT2020 -> 0.57135
            }

        val yTable = IntArray(256) { value -> (((value - yOffset) * yScale) * FIXED_SCALE).roundToInt() }
        val rV = IntArray(256) { value -> (((value - 128) * cScale * kr) * FIXED_SCALE).roundToInt() }
        val gU = IntArray(256) { value -> (((value - 128) * cScale * -kgU) * FIXED_SCALE).roundToInt() }
        val gV = IntArray(256) { value -> (((value - 128) * cScale * -kgV) * FIXED_SCALE).roundToInt() }
        val bU = IntArray(256) { value -> (((value - 128) * cScale * kb) * FIXED_SCALE).roundToInt() }

        companion object {
            private const val FIXED_SCALE = 1024.0

            fun forFormat(
                format: MediaFormat,
                fallback: YuvConverter?,
            ): YuvConverter {
                val width =
                    if (format.containsKey(MediaFormat.KEY_WIDTH)) format.getInteger(MediaFormat.KEY_WIDTH) else 0
                val height =
                    if (format.containsKey(MediaFormat.KEY_HEIGHT)) format.getInteger(MediaFormat.KEY_HEIGHT) else 0
                val standard =
                    if (format.containsKey(MediaFormat.KEY_COLOR_STANDARD)) {
                        when (format.getInteger(MediaFormat.KEY_COLOR_STANDARD)) {
                            MediaFormat.COLOR_STANDARD_BT709 -> ColorStandard.BT709
                            MediaFormat.COLOR_STANDARD_BT601_PAL,
                            MediaFormat.COLOR_STANDARD_BT601_NTSC,
                            -> ColorStandard.BT601
                            MediaFormat.COLOR_STANDARD_BT2020 -> ColorStandard.BT2020
                            else -> fallback?.standard ?: defaultStandard(width, height)
                        }
                    } else {
                        fallback?.standard ?: defaultStandard(width, height)
                    }
                val fullRange =
                    if (format.containsKey(MediaFormat.KEY_COLOR_RANGE)) {
                        when (format.getInteger(MediaFormat.KEY_COLOR_RANGE)) {
                            MediaFormat.COLOR_RANGE_FULL -> true
                            MediaFormat.COLOR_RANGE_LIMITED -> false
                            else -> fallback?.fullRange ?: false
                        }
                    } else {
                        fallback?.fullRange ?: false
                    }
                return YuvConverter(fullRange, standard)
            }

            private fun defaultStandard(
                width: Int,
                height: Int,
            ): ColorStandard = if (max(width, height) >= 720) ColorStandard.BT709 else ColorStandard.BT601
        }
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
        const val LOG_TAG = "VideoFrames"

        // Keep ~2x supersampling for the 512 px sticker canvas so the final
        // bilinear scale stays smooth without decoding 4K frames at full size.
        const val MAX_CONVERSION_DIMENSION = 1024
    }
}
