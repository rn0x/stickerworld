package com.stickerworld.core.ads

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remembers how many value moments the user had and when the last break was
 * shown, so the caps survive a process restart instead of resetting.
 */
@Singleton
class AdFrequencyStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val preferences = context.getSharedPreferences("ad_frequency", Context.MODE_PRIVATE)

        val valueMoments: Int
            get() = preferences.getInt(KEY_VALUE_MOMENTS, 0)

        val lastShownAt: Long
            get() = preferences.getLong(KEY_LAST_SHOWN_AT, 0L)

        fun recordValueMoment(): Int {
            val next = valueMoments + 1
            preferences.edit().putInt(KEY_VALUE_MOMENTS, next).apply()
            return next
        }

        fun markShown(now: Long) {
            preferences.edit().putLong(KEY_LAST_SHOWN_AT, now).apply()
        }

        private companion object {
            const val KEY_VALUE_MOMENTS = "value_moments"
            const val KEY_LAST_SHOWN_AT = "last_shown_at"
        }
    }
