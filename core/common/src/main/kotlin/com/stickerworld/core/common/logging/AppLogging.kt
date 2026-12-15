package com.stickerworld.core.common.logging

import timber.log.Timber

object AppLogging {
    /**
     * Debug builds log to logcat; release builds stay silent so no file paths
     * or user content ever reach the system log.
     */
    fun plant(isDebuggable: Boolean) {
        if (isDebuggable) {
            Timber.plant(Timber.DebugTree())
        }
    }
}
