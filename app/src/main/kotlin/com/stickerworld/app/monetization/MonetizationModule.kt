package com.stickerworld.app.monetization

import com.stickerworld.app.BuildConfig
import com.stickerworld.core.ads.AdUnits
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Wires the build-time ad unit ids into the ads module. */
@Module
@InstallIn(SingletonComponent::class)
object MonetizationModule {
    @Provides
    @Singleton
    fun provideAdUnits(): AdUnits =
        AdUnits(
            banner = BuildConfig.ADMOB_BANNER_ID,
            interstitial = BuildConfig.ADMOB_INTERSTITIAL_ID,
        )
}
