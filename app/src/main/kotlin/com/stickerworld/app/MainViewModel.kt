package com.stickerworld.app

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stickerworld.core.ads.AdBreakRequests
import com.stickerworld.core.ads.AdUnits
import com.stickerworld.core.ads.AdsConsent
import com.stickerworld.core.ads.AdsController
import com.stickerworld.core.datastore.SettingsRepository
import com.stickerworld.core.datastore.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel
    @Inject
    constructor(
        settingsRepository: SettingsRepository,
        val adsConsent: AdsConsent,
        val adsController: AdsController,
        val adBreakRequests: AdBreakRequests,
        val adUnits: AdUnits,
    ) : ViewModel() {
        val themeMode: StateFlow<ThemeMode> =
            settingsRepository.settings
                .map { it.themeMode }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.Eagerly,
                    initialValue = ThemeMode.DARK,
                )

        private val _adsAllowed = MutableStateFlow(false)

        /** True only after the consent answer allows ad requests. */
        val adsAllowed: StateFlow<Boolean> = _adsAllowed.asStateFlow()

        suspend fun prepareAds(activity: Activity) {
            val allowed = adsConsent.refresh(activity)
            _adsAllowed.value = allowed
            if (allowed) adsController.initialize()
        }

        /** Picks up a consent granted later from the privacy options screen. */
        fun syncAdsPermission() {
            if (_adsAllowed.value) return
            if (!adsConsent.canRequestAds()) return
            _adsAllowed.value = true
            adsController.initialize()
        }
    }
