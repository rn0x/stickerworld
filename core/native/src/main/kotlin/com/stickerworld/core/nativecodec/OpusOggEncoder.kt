package com.stickerworld.core.nativecodec

/**
 * Encodes normalized 48 kHz mono PCM to Ogg Opus. The native side writes the
 * Ogg pages, OpusHead and OpusTags headers itself.
 */
object OpusOggEncoder {
    const val SAMPLE_RATE = 48_000
    const val MAX_DURATION_MS = 10_000
    const val DEFAULT_BITRATE = 32_000
    const val MAX_SAMPLES = SAMPLE_RATE * MAX_DURATION_MS / 1000

    /**
     * @return Ogg Opus bytes, or null when the clip is empty, longer than ten
     * seconds or the encoder fails.
     */
    fun encode(
        pcm: ShortArray,
        bitrate: Int = DEFAULT_BITRATE,
        normalize: Boolean = true,
    ): ByteArray? {
        if (pcm.isEmpty() || pcm.size > MAX_SAMPLES) return null
        val samples = if (normalize) PcmNormalizer.normalizePeak(pcm) else pcm
        return NativeCodec.encodeOpusOgg(samples, SAMPLE_RATE, bitrate)
    }
}
