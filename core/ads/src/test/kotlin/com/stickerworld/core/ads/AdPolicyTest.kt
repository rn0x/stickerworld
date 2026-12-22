package com.stickerworld.core.ads

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdPolicyTest {
    @Test
    fun `first export is free and every second export qualifies`() {
        assertFalse(AdPolicy.shouldRequest(AdPlacement.EXPORT, 1))
        assertTrue(AdPolicy.shouldRequest(AdPlacement.EXPORT, 2))
        assertFalse(AdPolicy.shouldRequest(AdPlacement.EXPORT, 3))
        assertTrue(AdPolicy.shouldRequest(AdPlacement.EXPORT, 4))
    }

    @Test
    fun `sticker conversion qualifies on every fifth save`() {
        for (count in 1..4) {
            assertFalse(AdPolicy.shouldRequest(AdPlacement.STICKER_SAVE, count))
        }
        assertTrue(AdPolicy.shouldRequest(AdPlacement.STICKER_SAVE, 5))
        assertFalse(AdPolicy.shouldRequest(AdPlacement.STICKER_SAVE, 9))
        assertTrue(AdPolicy.shouldRequest(AdPlacement.STICKER_SAVE, 10))
    }

    @Test
    fun `confirmed whatsapp add qualifies each time`() {
        assertTrue(AdPolicy.shouldRequest(AdPlacement.ADD_TO_WHATSAPP, 1))
        assertTrue(AdPolicy.shouldRequest(AdPlacement.ADD_TO_WHATSAPP, 2))
    }

    @Test
    fun `share import and pack creation qualify every second success`() {
        val placements = listOf(AdPlacement.SHARE, AdPlacement.IMPORT, AdPlacement.CREATE_PACK)
        for (placement in placements) {
            assertFalse(AdPolicy.shouldRequest(placement, 1))
            assertTrue(AdPolicy.shouldRequest(placement, 2))
        }
    }

    @Test
    fun `zero or negative counts never qualify`() {
        assertFalse(AdPolicy.shouldRequest(AdPlacement.EXPORT, 0))
        assertFalse(AdPolicy.shouldRequest(AdPlacement.STICKER_SAVE, -1))
    }

    @Test
    fun `a break respects the thirty second gap`() {
        val now = 1_000_000L
        assertFalse(
            AdPolicy.canShow(
                lastShownAt = now - 29_999L,
                now = now,
                shownThisSession = 0,
            ),
        )
        assertTrue(
            AdPolicy.canShow(
                lastShownAt = now - AdPolicy.MIN_INTERVAL_MS,
                now = now,
                shownThisSession = 0,
            ),
        )
    }

    @Test
    fun `the first break has no gap`() {
        assertTrue(AdPolicy.canShow(lastShownAt = 0L, now = 10_000L, shownThisSession = 0))
    }

    @Test
    fun `a session stops at four breaks`() {
        assertTrue(
            AdPolicy.canShow(
                lastShownAt = 0L,
                now = 10_000L,
                shownThisSession = AdPolicy.MAX_PER_SESSION - 1,
            ),
        )
        assertFalse(
            AdPolicy.canShow(
                lastShownAt = 0L,
                now = 10_000L,
                shownThisSession = AdPolicy.MAX_PER_SESSION,
            ),
        )
    }
}
