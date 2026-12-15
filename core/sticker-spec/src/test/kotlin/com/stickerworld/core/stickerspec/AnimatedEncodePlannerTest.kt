package com.stickerworld.core.stickerspec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimatedEncodePlannerTest {
    @Test
    fun `starts with high quality at full selected duration`() {
        val planner = AnimatedEncodePlanner(startedWithDurationMs = 10_000)

        val first = planner.start()

        assertEquals(10_000L, first.durationMs)
        assertEquals(15, first.fps)
        assertTrue(first.quality >= 80)
        assertEquals(AnimatedEncodePlanner.ENCODER_METHOD, first.method)
    }

    @Test
    fun `duration is clamped to whatsapp ten second limit`() {
        val planner = AnimatedEncodePlanner(startedWithDurationMs = 25_000)

        assertEquals(WhatsAppStickerSpec.MAX_DURATION_MS, planner.fullDurationMs)
        assertEquals(WhatsAppStickerSpec.MAX_DURATION_MS, planner.start().durationMs)
    }

    @Test
    fun `fits accepts only outputs inside the safety budget`() {
        val planner = AnimatedEncodePlanner(startedWithDurationMs = 5_000)
        val limit = (WhatsAppStickerSpec.ANIMATED_MAX_BYTES * AnimatedEncodePlanner.BUDGET_SAFETY).toInt()

        assertTrue(planner.fits(limit))
        assertTrue(!planner.fits(limit + 1))
        assertTrue(!planner.fits(WhatsAppStickerSpec.ANIMATED_MAX_BYTES))
        assertTrue(!planner.fits(0))
    }

    @Test
    fun `oversized output drops quality before frame rate`() {
        val planner = AnimatedEncodePlanner(startedWithDurationMs = 5_000)
        val first = planner.start()

        val next = planner.next(first, actualBytes = (WhatsAppStickerSpec.ANIMATED_MAX_BYTES * 1.1).toInt())

        assertNotNull(next)
        assertEquals(first.fps, next?.fps)
        assertEquals(first.durationMs, next?.durationMs)
        assertTrue((next?.quality ?: 0) < first.quality)
        assertTrue((next?.quality ?: 0) >= AnimatedEncodePlanner.MIN_QUALITY)
    }

    @Test
    fun `large overshoot jumps further down the quality ladder`() {
        val planner = AnimatedEncodePlanner(startedWithDurationMs = 5_000)
        val first = planner.start()

        val smallDrop = planner.next(first, actualBytes = (WhatsAppStickerSpec.ANIMATED_MAX_BYTES * 1.08).toInt())
        val largeDrop = planner.next(first, actualBytes = (WhatsAppStickerSpec.ANIMATED_MAX_BYTES * 3).toInt())

        assertTrue((largeDrop?.quality ?: 0) < (smallDrop?.quality ?: 0))
    }

    @Test
    fun `quality never goes below the floor`() {
        val planner = AnimatedEncodePlanner(startedWithDurationMs = 10_000)
        var profile = planner.start()
        var attempts = 0
        while (attempts < 100) {
            attempts++
            val next = planner.next(profile, actualBytes = (WhatsAppStickerSpec.ANIMATED_MAX_BYTES * 2).toInt())
            if (next == null) break
            profile = next
            assertTrue(profile.quality >= AnimatedEncodePlanner.MIN_QUALITY)
        }
        assertTrue(attempts > 1)
    }

    @Test
    fun `eventually lowers fps and duration instead of failing`() {
        val planner = AnimatedEncodePlanner(startedWithDurationMs = 10_000)
        var profile = planner.start()
        var sawLowerFps = false
        var sawShorterDuration = false
        repeat(80) {
            val next =
                planner.next(profile, actualBytes = (WhatsAppStickerSpec.ANIMATED_MAX_BYTES * 1.5).toInt())
                    ?: return@repeat
            profile = next
            if (profile.fps < 15) sawLowerFps = true
            if (profile.durationMs < 10_000L) sawShorterDuration = true
        }

        assertTrue(sawLowerFps)
        assertTrue(sawShorterDuration)
        assertTrue(profile.durationMs >= AnimatedEncodePlanner.MIN_DURATION_MS)
        assertTrue(profile.durationMs <= WhatsAppStickerSpec.MAX_DURATION_MS)
        assertTrue(profile.fps in 5..15)
    }

    @Test
    fun `returns null when the clip cannot be shortened further`() {
        val planner = AnimatedEncodePlanner(startedWithDurationMs = 800)
        val profile = AnimatedEncodeProfile(quality = 18, fps = 5, durationMs = 800)

        assertNull(planner.next(profile, actualBytes = 2_000_000))
    }
}
