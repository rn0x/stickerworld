package com.stickerworld.core.media

import com.stickerworld.core.nativecodec.OpusOggEncoder
import com.stickerworld.core.nativecodec.PcmNormalizer

/**
 * Encodes decoded PCM into a sticker sound. Ogg Opus is the only container
 * WhatsApp accepts for pack sounds: AAC/M4A files are rejected when the pack is
 * added, so a failed Opus encode is reported instead of falling back.
 */
object StickerSoundEncoder {
    fun encode(pcm: ShortArray): ByteArray? {
        if (pcm.isEmpty() || pcm.size > OpusOggEncoder.MAX_SAMPLES) return null
        val normalized = PcmNormalizer.normalizePeak(pcm)
        return OpusOggEncoder.encode(normalized, bitrate = BITRATE)
    }

    private const val BITRATE = 32_000
}
