package com.stickerworld.core.ads

import android.app.Activity

interface AdsController {
    /** Starts the SDK and warms the first interstitial. Safe to call twice. */
    fun initialize()

    /** Records a value moment and shows a capped interstitial when allowed. */
    suspend fun maybeShowInterstitial(activity: Activity): Boolean
}
