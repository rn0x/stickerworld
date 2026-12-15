package com.stickerworld.core.ads

import android.app.Activity

/**
 * Google's consent platform (UMP). Ads must never be requested before the user
 * has been asked, and a refusal is a valid answer, not an error.
 */
interface AdsConsent {
    fun canRequestAds(): Boolean

    /** True only where the privacy message requires a persistent options entry. */
    fun privacyOptionsRequired(): Boolean

    /** Shows the consent form when needed; returns whether ads may be requested. */
    suspend fun refresh(activity: Activity): Boolean

    fun showPrivacyOptions(
        activity: Activity,
        onFinished: (Boolean) -> Unit,
    )
}
