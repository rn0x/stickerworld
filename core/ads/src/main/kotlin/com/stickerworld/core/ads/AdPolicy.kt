package com.stickerworld.core.ads

/**
 * Per-placement cadence plus global guardrails for interstitials. Each placement
 * counts only finished jobs; the break lands after the win, never before it.
 */
object AdPolicy {
    /** Export, share, import and pack creation qualify on every second success. */
    const val PACK_ACTION_CADENCE = 2

    /** Sticker conversion qualifies on every fifth successful save. */
    const val STICKER_SAVE_CADENCE = 5

    /** A confirmed WhatsApp add qualifies every time, bounded by the global gap. */
    const val ADD_TO_WHATSAPP_CADENCE = 1

    /** Minimum gap between two shown interstitials, including the ad itself. */
    const val MIN_INTERVAL_MS = 30_000L

    /** A session should never feel like an ad reel. */
    const val MAX_PER_SESSION = 4

    fun cadenceFor(placement: AdPlacement): Int =
        when (placement) {
            AdPlacement.EXPORT,
            AdPlacement.SHARE,
            AdPlacement.IMPORT,
            AdPlacement.CREATE_PACK,
            -> PACK_ACTION_CADENCE
            AdPlacement.ADD_TO_WHATSAPP -> ADD_TO_WHATSAPP_CADENCE
            AdPlacement.STICKER_SAVE -> STICKER_SAVE_CADENCE
        }

    /** True when this placement's counter just reached its cadence. */
    fun shouldRequest(
        placement: AdPlacement,
        placementCount: Int,
    ): Boolean {
        if (placementCount <= 0) return false
        return placementCount % cadenceFor(placement) == 0
    }

    fun canShow(
        lastShownAt: Long,
        now: Long,
        shownThisSession: Int,
    ): Boolean {
        if (shownThisSession >= MAX_PER_SESSION) return false
        if (lastShownAt <= 0L) return true
        return now - lastShownAt >= MIN_INTERVAL_MS
    }
}
