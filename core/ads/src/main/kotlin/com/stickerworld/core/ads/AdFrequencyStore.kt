package com.stickerworld.core.ads

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remembers per-placement counters and when the last break was shown, so the
 * cadence survives a process restart instead of resetting.
 */
@Singleton
class AdFrequencyStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val preferences = context.getSharedPreferences("ad_frequency", Context.MODE_PRIVATE)

        val lastShownAt: Long
            get() = preferences.getLong(KEY_LAST_SHOWN_AT, 0L)

        fun placementCount(placement: AdPlacement): Int = preferences.getInt(keyFor(placement), 0)

        fun recordPlacement(placement: AdPlacement): Int {
            val next = placementCount(placement) + 1
            preferences.edit().putInt(keyFor(placement), next).apply()
            return next
        }

        fun markShown(now: Long) {
            preferences.edit().putLong(KEY_LAST_SHOWN_AT, now).apply()
        }

        private fun keyFor(placement: AdPlacement): String = "placement_${placement.name.lowercase()}"

        private companion object {
            const val KEY_LAST_SHOWN_AT = "last_shown_at"
        }
    }
