package com.stickerworld.core.ads

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ViewModels request a break after a value moment; the activity that owns the
 * window decides whether it is actually shown.
 */
@Singleton
class AdBreakRequests
    @Inject
    constructor(
        private val frequency: AdFrequencyStore,
    ) {
        private val _requests = MutableSharedFlow<AdPlacement>(extraBufferCapacity = 1)
        val requests: SharedFlow<AdPlacement> = _requests.asSharedFlow()

        /**
         * The moment is counted even when no window can show a break yet, so an
         * import from a file manager still counts towards the third moment.
         */
        fun request(placement: AdPlacement) {
            frequency.recordValueMoment()
            _requests.tryEmit(placement)
        }
    }
