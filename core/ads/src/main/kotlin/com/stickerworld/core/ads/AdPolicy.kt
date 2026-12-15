package com.stickerworld.core.ads

/**
 * Frequency policy for interstitials. A value moment is a finished job the user
 * wanted: export, share, import, pack creation or a confirmed WhatsApp add. The
 * break lands after the win, never before it.
 */
object AdPolicy {
    /** Nothing before the third value moment: the app must feel free first. */
    const val MIN_VALUE_MOMENTS = 3

    /** Google also wants a visible gap between two full-screen ads. */
    const val MIN_INTERVAL_MS = 180_000L

    /** A session should never feel like an ad reel. */
    const val MAX_PER_SESSION = 3

    fun canShow(
        valueMoments: Int,
        lastShownAt: Long,
        now: Long,
        shownThisSession: Int,
    ): Boolean {
        if (valueMoments < MIN_VALUE_MOMENTS) return false
        if (shownThisSession >= MAX_PER_SESSION) return false
        if (lastShownAt <= 0L) return true
        return now - lastShownAt >= MIN_INTERVAL_MS
    }
}
