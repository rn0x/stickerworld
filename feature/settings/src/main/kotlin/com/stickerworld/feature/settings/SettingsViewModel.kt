package com.stickerworld.feature.settings

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stickerworld.core.ads.AdsConsent
import com.stickerworld.core.datastore.AppLocale
import com.stickerworld.core.datastore.SettingsRepository
import com.stickerworld.core.datastore.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val settingsRepository: SettingsRepository,
        private val adsConsent: AdsConsent,
    ) : ViewModel() {
        val themeMode: StateFlow<ThemeMode> =
            settingsRepository.settings
                .map { it.themeMode }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
                    initialValue = ThemeMode.DARK,
                )

        private val _languageTag = MutableStateFlow(AppLocale.currentTag(context))
        val languageTag: StateFlow<String> = _languageTag.asStateFlow()

        fun setThemeMode(mode: ThemeMode) {
            viewModelScope.launch {
                settingsRepository.setThemeMode(mode)
            }
        }

        fun setLanguage(tag: String) {
            AppLocale.setTag(context, tag)
            _languageTag.value = tag
        }

        /** Only the regions whose privacy message requires a permanent entry. */
        fun privacyOptionsRequired(): Boolean = adsConsent.privacyOptionsRequired()

        fun showPrivacyOptions(activity: Activity) {
            adsConsent.showPrivacyOptions(activity) { }
        }
    }
