package com.stickerworld.core.nativecodec

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Peak normalization for 48 kHz mono PCM. Only attenuates: quiet clips are left
 * untouched instead of being amplified into noise.
 */
object PcmNormalizer {
    private const val TARGET_PEAK = Short.MAX_VALUE * 0.891f // -1 dBFS

    fun normalizePeak(pcm: ShortArray): ShortArray {
        var peak = 0
        for (sample in pcm) {
            val magnitude = abs(sample.toInt())
            if (magnitude > peak) peak = magnitude
        }
        if (peak == 0 || peak <= TARGET_PEAK) return pcm

        val gain = TARGET_PEAK / peak
        return ShortArray(pcm.size) { index ->
            (pcm[index] * gain)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }
}
