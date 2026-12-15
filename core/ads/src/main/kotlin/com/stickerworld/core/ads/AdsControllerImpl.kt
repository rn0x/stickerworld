package com.stickerworld.core.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdsControllerImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val units: AdUnits,
        private val consent: AdsConsent,
        private val frequency: AdFrequencyStore,
    ) : AdsController {
        private val mutex = Mutex()
        private var initialized = false
        private var loading = false
        private var interstitial: InterstitialAd? = null
        private var shownThisSession = 0

        override fun initialize() {
            if (initialized) return
            initialized = true
            runCatching {
                // G keeps the inventory family-safe, matching the Play declaration.
                val requestConfiguration =
                    RequestConfiguration
                        .Builder()
                        .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_G)
                        .apply {
                            if (units.testDeviceIds.isNotEmpty()) setTestDeviceIds(units.testDeviceIds)
                        }.build()
                MobileAds.setRequestConfiguration(requestConfiguration)
                MobileAds.initialize(context) { preload() }
            }.onFailure { error ->
                // A device without Google Play services must still run the app.
                initialized = false
                Timber.w(error, "AdMob initialization failed")
            }
        }

        override suspend fun maybeShowInterstitial(activity: Activity): Boolean =
            mutex.withLock {
                if (!consent.canRequestAds()) return@withLock false

                val now = System.currentTimeMillis()
                if (!AdPolicy.canShow(frequency.valueMoments, frequency.lastShownAt, now, shownThisSession)) {
                    return@withLock false
                }

                val ad = interstitial
                if (ad == null) {
                    preload()
                    return@withLock false
                }

                interstitial = null
                shownThisSession++
                frequency.markShown(now)
                val shown =
                    runCatching { ad.show(activity) }
                        .onFailure { error -> Timber.w(error, "Interstitial could not be shown") }
                        .isSuccess
                if (!shown) preload()
                shown
            }

        private fun preload() {
            if (loading || interstitial != null) return
            if (!consent.canRequestAds()) return
            loading = true
            runCatching {
                InterstitialAd.load(
                    context,
                    units.interstitial,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            loading = false
                            interstitial = ad
                            ad.fullScreenContentCallback =
                                object : FullScreenContentCallback() {
                                    override fun onAdDismissedFullScreenContent() {
                                        interstitial = null
                                        preload()
                                    }

                                    override fun onAdFailedToShowFullScreenContent(
                                        error: com.google.android.gms.ads.AdError,
                                    ) {
                                        interstitial = null
                                        preload()
                                    }
                                }
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            loading = false
                            interstitial = null
                            Timber.d("Interstitial load failed: %s", error.code)
                        }
                    },
                )
            }.onFailure { error ->
                loading = false
                Timber.w(error, "Interstitial load threw")
            }
        }
    }
