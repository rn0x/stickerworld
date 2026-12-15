package com.stickerworld.core.nativecodec

import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmNormalizerTest {
    @Test
    fun `quiet clips are not amplified`() {
        val pcm = shortArrayOf(100, -200, 3000)
        assertSame(pcm, PcmNormalizer.normalizePeak(pcm))
    }

    @Test
    fun `silence is returned untouched`() {
        val pcm = ShortArray(16)
        assertSame(pcm, PcmNormalizer.normalizePeak(pcm))
    }

    @Test
    fun `clipping peaks are attenuated to minus one dbfs`() {
        val pcm = shortArrayOf(Short.MAX_VALUE, (-Short.MAX_VALUE).toShort(), 0)

        val normalized = PcmNormalizer.normalizePeak(pcm)

        val peak = normalized.maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue(peak <= (Short.MAX_VALUE * 0.892f).toInt())
        assertTrue(peak >= (Short.MAX_VALUE * 0.889f).toInt())
        assertTrue(normalized[0] > 0)
        assertTrue(normalized[1] < 0)
        assertTrue(normalized[2] == 0.toShort())
    }
}
