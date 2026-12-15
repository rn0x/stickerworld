package com.stickerworld.core.ads

/**
 * Ad unit ids are build inputs, not code: the app module supplies them so the
 * same ads module can run with Google's test units or the live ones.
 */
data class AdUnits(
    val banner: String,
    val interstitial: String,
    /** Debug devices that must never receive live ads. */
    val testDeviceIds: List<String> = emptyList(),
)
