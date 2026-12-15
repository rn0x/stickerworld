package com.stickerworld.core.media.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import kotlin.math.max

/**
 * Decodes an Ogg Opus file with MediaCodec and streams it to AudioTrack. Used by
 * the sticker preview; supports immediate stop and reports completion.
 */
class OpusFilePlayer {
    private var thread: Thread? = null

    @Volatile
    private var playing = false

    private var audioTrack: AudioTrack? = null

    fun play(
        file: File,
        onFinished: () -> Unit = {},
    ) {
        stop()
        playing = true
        thread =
            Thread({
                runCatching { decodeAndPlay(file) }
                playing = false
                onFinished()
            }, "sticker-sound-player").also { it.start() }
    }

    fun stop() {
        playing = false
        audioTrack?.let { track ->
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
                track.flush()
                track.stop()
            }
            track.release()
        }
        audioTrack = null
        thread?.let { worker -> runCatching { worker.join(1_500) } }
        thread = null
    }

    @Suppress("NestedBlockDepth") // MediaCodec's input/output loop is inherently nested.
    private fun decodeAndPlay(file: File) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                if (candidate.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    trackIndex = index
                    format = candidate
                    break
                }
            }
            if (trackIndex < 0 || format == null) return
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return
            extractor.selectTrack(trackIndex)

            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(format, null, null, 0)
                codec.start()

                val bufferInfo = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                while (!outputDone && playing) {
                    if (!inputDone) {
                        inputDone = queueInput(codec, extractor)
                    }
                    when (val index = codec.dequeueOutputBuffer(bufferInfo, 10_000)) {
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            audioTrack = createTrack(codec.outputFormat)?.also { it.play() }
                        }
                        MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                        else ->
                            if (index >= 0) {
                                writeOutput(codec, index, bufferInfo)
                                codec.releaseOutputBuffer(index, false)
                                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                    outputDone = true
                                }
                            }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun queueInput(
        codec: MediaCodec,
        extractor: MediaExtractor,
    ): Boolean {
        val index = codec.dequeueInputBuffer(10_000)
        if (index < 0) return false
        val buffer = codec.getInputBuffer(index) ?: return false
        val size = extractor.readSampleData(buffer, 0)
        return if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            true
        } else {
            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
            false
        }
    }

    private fun writeOutput(
        codec: MediaCodec,
        index: Int,
        info: MediaCodec.BufferInfo,
    ) {
        if (info.size <= 0) return
        val buffer = codec.getOutputBuffer(index) ?: return
        buffer.position(info.offset)
        buffer.limit(info.offset + info.size)
        val chunk = ByteArray(info.size)
        buffer.get(chunk)
        runCatching { audioTrack?.write(chunk, 0, chunk.size) }
    }

    private fun createTrack(format: MediaFormat): AudioTrack? {
        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val channelMask =
            if (channels == 1) {
                AudioFormat.CHANNEL_OUT_MONO
            } else {
                AudioFormat.CHANNEL_OUT_STEREO
            }
        val minBuffer =
            AudioTrack.getMinBufferSize(
                sampleRate,
                channelMask,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        return runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelMask)
                        .build(),
                )
                .setBufferSizeInBytes(max(minBuffer, 16 * 1024))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()
    }
}
