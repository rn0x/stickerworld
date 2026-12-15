package com.stickerworld.core.ads

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdPolicyTest {
    @Test
    fun `no break before the third value moment`() {
        assertFalse(AdPolicy.canShow(valueMoments = 2, lastShownAt = 0L, now = 10_000L, shownThisSession = 0))
        assertTrue(AdPolicy.canShow(valueMoments = 3, lastShownAt = 0L, now = 10_000L, shownThisSession = 0))
    }

    @Test
    fun `a break respects the three minute gap`() {
        val now = 1_000_000L
        assertFalse(
            AdPolicy.canShow(
                valueMoments = 5,
                lastShownAt = now - 60_000L,
                now = now,
                shownThisSession = 0,
            ),
        )
        assertTrue(
            AdPolicy.canShow(
                valueMoments = 5,
                lastShownAt = now - AdPolicy.MIN_INTERVAL_MS,
                now = now,
                shownThisSession = 0,
            ),
        )
    }

    @Test
    fun `a session stops at three breaks`() {
        assertFalse(
            AdPolicy.canShow(
                valueMoments = 9,
                lastShownAt = 0L,
                now = 10_000L,
                shownThisSession = AdPolicy.MAX_PER_SESSION,
            ),
        )
    }
}
