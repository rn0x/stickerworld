package com.stickerworld.core.ads

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AdsModule {
    @Binds
    @Singleton
    abstract fun bindAdsConsent(consent: UmpConsent): AdsConsent

    @Binds
    @Singleton
    abstract fun bindAdsController(controller: AdsControllerImpl): AdsController
}
