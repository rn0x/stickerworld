package com.stickerworld.core.media.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max

/**
 * Records 48 kHz mono PCM for at most ten seconds. The caller checks the
 * microphone permission before calling [start].
 */
@Suppress("TooGenericExceptionCaught")
class PcmRecorder(
    private val maxSamples: Int = 480_000,
) {
    private val samples = ShortArray(maxSamples)
    private val running = AtomicBoolean(false)

    @Volatile
    private var recorded = 0

    @Volatile
    private var lastAmplitude = 0f

    @Volatile
    var failure: Throwable? = null
        private set

    private var worker: Thread? = null

    @SuppressLint("MissingPermission") // Callers request RECORD_AUDIO before start().
    fun start(): Boolean {
        if (running.get()) return true
        val minBuffer =
            AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        if (minBuffer <= 0) {
            failure = IllegalStateException("Unsupported audio configuration")
            return false
        }

        val recorder =
            try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    max(minBuffer * 2, 8_192),
                )
            } catch (denied: SecurityException) {
                failure = denied
                return false
            } catch (error: Exception) {
                failure = error
                return false
            }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            failure = IllegalStateException("Microphone is not available")
            return false
        }

        failure = null
        recorded = 0
        lastAmplitude = 0f
        running.set(true)
        worker =
            Thread({
                val buffer = ShortArray(2_048)
                try {
                    recorder.startRecording()
                    while (running.get() && recorded < maxSamples) {
                        val read = recorder.read(buffer, 0, buffer.size)
                        if (read > 0) {
                            val count = minOf(read, maxSamples - recorded)
                            System.arraycopy(buffer, 0, samples, recorded, count)
                            recorded += count
                            var peak = 0
                            for (index in 0 until count) {
                                peak = max(peak, abs(buffer[index].toInt()))
                            }
                            lastAmplitude = peak / Short.MAX_VALUE.toFloat()
                        } else if (read < 0) {
                            break
                        }
                    }
                } catch (error: Exception) {
                    failure = error
                } finally {
                    runCatching { recorder.stop() }
                    recorder.release()
                }
            }, "sticker-audio-recorder")
        worker?.start()
        return true
    }

    fun stop(): ShortArray {
        running.set(false)
        worker?.let { thread ->
            runCatching { thread.join(3_000) }
        }
        worker = null
        return samples.copyOf(recorded)
    }

    fun cancel() {
        running.set(false)
        worker?.let { thread ->
            thread.interrupt()
            runCatching { thread.join(1_000) }
        }
        worker = null
    }

    fun elapsedMs(): Long = recorded * 1_000L / SAMPLE_RATE

    fun amplitude(): Float = lastAmplitude

    private companion object {
        const val SAMPLE_RATE = 48_000
    }
}
