package com.stickerworld.core.ads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ViewModels report finished jobs; the activity that owns the window decides
 * when a qualified break is actually shown.
 */
@Singleton
class AdBreakRequests
    @Inject
    constructor(
        private val frequency: AdFrequencyStore,
    ) {
        /** A qualified break waiting for a foreground window. */
        data class AdBreak(
            val placement: AdPlacement,
            val id: Long,
        )

        private val nextId = AtomicLong(1L)
        private val _pending = MutableStateFlow<AdBreak?>(null)
        val pending: StateFlow<AdBreak?> = _pending.asStateFlow()

        private var deferred: AdPlacement? = null

        /** Counts a safe-screen job and publishes a break when its cadence hits. */
        fun request(placement: AdPlacement) {
            if (qualifies(placement)) {
                _pending.value = AdBreak(placement, nextId.getAndIncrement())
            }
        }

        /**
         * Counts a job finished on an editor-like screen where ads are forbidden.
         * The pack screen releases it after the editor closes.
         */
        fun recordDeferred(placement: AdPlacement) {
            if (qualifies(placement)) deferred = placement
        }

        fun releaseDeferred() {
            val placement = deferred ?: return
            deferred = null
            _pending.value = AdBreak(placement, nextId.getAndIncrement())
        }

        fun consume(id: Long) {
            _pending.update { current -> if (current?.id == id) null else current }
        }

        private fun qualifies(placement: AdPlacement): Boolean {
            val count = frequency.recordPlacement(placement)
            return AdPolicy.shouldRequest(placement, count)
        }
    }
