package com.stickerworld.core.media.audio

import android.content.ContentResolver
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Decodes any platform-supported audio file to 48 kHz mono 16-bit PCM, trimming
 * it to ten seconds and downmixing multi-channel sources.
 */
@Suppress("TooGenericExceptionCaught")
class AudioFileDecoder(
    private val contentResolver: ContentResolver,
) {
    private val maxSamples = TARGET_SAMPLE_RATE * 10
    private var lastOutputFormat: MediaFormat? = null
    private var firstOutputPtsUs: Long? = null

    fun decodeToPcm(
        uri: Uri,
        maxDurationMs: Int = 10_000,
        startMs: Int = 0,
    ): ShortArray? {
        val descriptor = contentResolver.openAssetFileDescriptor(uri, "r") ?: return null
        descriptor.use { afd ->
            val extractor = MediaExtractor()
            return try {
                runCatching {
                    extractor.setDataSource(afd.fileDescriptor)
                    lastOutputFormat = null
                    firstOutputPtsUs = null
                    decodeSelectedTrack(extractor, maxDurationMs, startMs.coerceAtLeast(0))
                }.getOrNull()
            } finally {
                runCatching { extractor.release() }
            }
        }
    }

    private fun decodeSelectedTrack(
        extractor: MediaExtractor,
        maxDurationMs: Int,
        startMs: Int,
    ): ShortArray? {
        val track = findAudioTrack(extractor) ?: return null
        extractor.selectTrack(track.index)
        if (startMs > 0) {
            extractor.seekTo(startMs * 1_000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        }
        val pcmBytes = decodePcm(extractor, track.format, track.mime, maxDurationMs, startMs) ?: return null
        val pcm = toMono48k(pcmBytes, track.format, lastOutputFormat) ?: return null
        val startOffsetSamples =
            if (startMs > 0) {
                val firstPts = firstOutputPtsUs ?: 0L
                ((startMs * 1_000L - firstPts).coerceAtLeast(0L) * TARGET_SAMPLE_RATE / 1_000_000L).toInt()
            } else {
                0
            }
        val drop = startOffsetSamples.coerceIn(0, pcm.size)
        val remaining = pcm.size - drop
        val budget = maxDurationMs.coerceIn(0, 10_000) * TARGET_SAMPLE_RATE / 1_000
        val take = minOf(remaining, budget)
        if (drop == 0 && take == pcm.size) return pcm
        return pcm.copyOfRange(drop, drop + take)
    }

    private fun findAudioTrack(extractor: MediaExtractor): AudioTrack? {
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                return AudioTrack(index = index, format = format, mime = mime)
            }
        }
        return null
    }

    private fun decodePcm(
        extractor: MediaExtractor,
        format: MediaFormat,
        mime: String,
        maxDurationMs: Int,
        startMs: Int,
    ): ByteArray? {
        val codec = runCatching { MediaCodec.createDecoderByType(mime) }.getOrNull() ?: return null
        val output = ByteArrayOutputStream()
        try {
            return runCatching {
                codec.configure(format, null, null, 0)
                codec.start()
                val bufferInfo = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                while (!outputDone) {
                    if (!inputDone) {
                        inputDone = queueInput(codec, extractor)
                    }
                    val outputIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    outputDone = drainOutput(codec, outputIndex, bufferInfo, output, maxDurationMs, startMs)
                }
                output.toByteArray()
            }.getOrNull()
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }

    private fun queueInput(
        codec: MediaCodec,
        extractor: MediaExtractor,
    ): Boolean {
        val index = codec.dequeueInputBuffer(TIMEOUT_US)
        if (index < 0) return false
        val buffer = codec.getInputBuffer(index) ?: return false
        val sampleSize = extractor.readSampleData(buffer, 0)
        return if (sampleSize < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            true
        } else {
            codec.queueInputBuffer(index, 0, sampleSize, extractor.sampleTime, 0)
            extractor.advance()
            false
        }
    }

    private fun drainOutput(
        codec: MediaCodec,
        outputIndex: Int,
        bufferInfo: MediaCodec.BufferInfo,
        output: ByteArrayOutputStream,
        maxDurationMs: Int,
        startMs: Int,
    ): Boolean {
        when (outputIndex) {
            MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                lastOutputFormat = codec.outputFormat
                return false
            }
            MediaCodec.INFO_TRY_AGAIN_LATER -> return false
        }
        if (outputIndex < 0) return false

        val buffer = codec.getOutputBuffer(outputIndex)
        if (buffer != null && bufferInfo.size > 0) {
            if (firstOutputPtsUs == null) firstOutputPtsUs = bufferInfo.presentationTimeUs
            buffer.position(bufferInfo.offset)
            buffer.limit(bufferInfo.offset + bufferInfo.size)
            val chunk = ByteArray(bufferInfo.size)
            buffer.get(chunk)
            output.write(chunk)
        }
        codec.releaseOutputBuffer(outputIndex, false)

        val finished = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
        val pastLimit = bufferInfo.presentationTimeUs / 1000 > startMs + maxDurationMs + 1_000
        return finished || pastLimit
    }

    private fun toMono48k(
        bytes: ByteArray,
        inputFormat: MediaFormat,
        outputFormat: MediaFormat?,
    ): ShortArray? {
        if (bytes.isEmpty()) return null
        val format = outputFormat ?: inputFormat
        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = max(1, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
        val pcmEncoding =
            if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                android.media.AudioFormat.ENCODING_PCM_16BIT
            }

        val samples: ShortArray =
            if (pcmEncoding == android.media.AudioFormat.ENCODING_PCM_FLOAT) {
                val floats = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                ShortArray(floats.remaining()) { index ->
                    (floats.get(index).coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort()
                }
            } else {
                val shorts = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                ShortArray(shorts.remaining()) { index -> shorts.get(index) }
            }

        if (channels > 1) {
            return resample(downmix(samples, channels), sampleRate)
        }
        return resample(samples, sampleRate)
    }

    private fun downmix(
        samples: ShortArray,
        channels: Int,
    ): ShortArray {
        val frames = samples.size / channels
        val mono = ShortArray(frames)
        for (frame in 0 until frames) {
            var sum = 0
            for (channel in 0 until channels) {
                sum += samples[frame * channels + channel]
            }
            mono[frame] = (sum / channels).toShort()
        }
        return mono
    }

    private fun resample(
        samples: ShortArray,
        sourceRate: Int,
    ): ShortArray {
        val ratio = TARGET_SAMPLE_RATE.toDouble() / sourceRate
        val outputLength = minOf((samples.size * ratio).roundToInt(), maxSamples)
        if (outputLength <= 0) return ShortArray(0)
        if (sourceRate == TARGET_SAMPLE_RATE) return samples.copyOf(outputLength)

        val output = ShortArray(outputLength)
        for (index in 0 until outputLength) {
            val position = index / ratio
            val left = position.toInt().coerceIn(0, samples.lastIndex)
            val right = (left + 1).coerceAtMost(samples.lastIndex)
            val fraction = position - left
            output[index] =
                (samples[left] * (1 - fraction) + samples[right] * fraction)
                    .roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
        }
        return output
    }

    private data class AudioTrack(
        val index: Int,
        val format: MediaFormat,
        val mime: String,
    )

    private companion object {
        const val TARGET_SAMPLE_RATE = 48_000
        const val TIMEOUT_US = 10_000L
    }
}
