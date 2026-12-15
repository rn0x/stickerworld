package com.stickerworld.core.stickerspec

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** One animated encoding attempt. Timestamps use the sticker canvas spec. */
data class AnimatedEncodeProfile(
    val quality: Int,
    val fps: Int,
    val durationMs: Long,
    val method: Int = AnimatedEncodePlanner.ENCODER_METHOD,
)

/**
 * Quality-first encoding ladder for animated stickers.
 *
 * Each frame-rate tier has its own quality floor: the planner never crushes
 * quality to fit at 15 fps while a crisp 10 fps clip would still be smooth.
 * It spends bytes on quality, then lowers frame rate with a proportional
 * quality budget, and only shortens the clip after every tier fails.
 */
class AnimatedEncodePlanner(
    private val startedWithDurationMs: Long,
    private val budgetBytes: Int = WhatsAppStickerSpec.ANIMATED_MAX_BYTES,
) {
    val fullDurationMs: Long = startedWithDurationMs.coerceIn(MIN_DURATION_MS, WhatsAppStickerSpec.MAX_DURATION_MS)

    private val safeBudget: Int = (budgetBytes * BUDGET_SAFETY).toInt().coerceAtLeast(1)

    fun start(): AnimatedEncodeProfile =
        AnimatedEncodeProfile(
            quality = TIERS.first().qualities.first(),
            fps = TIERS.first().fps,
            durationMs = fullDurationMs,
        )

    fun fits(bytes: Int): Boolean = bytes in 1..safeBudget

    /**
     * Returns the next profile after [previous] produced [actualBytes] that did
     * not fit, or null when no further attempt makes sense.
     */
    fun next(
        previous: AnimatedEncodeProfile,
        actualBytes: Int,
    ): AnimatedEncodeProfile? {
        val ratio = (actualBytes.coerceAtLeast(1).toFloat() / safeBudget).coerceAtLeast(1.02f)
        if (previous.durationMs < fullDurationMs) {
            return shorten(previous, ratio)
        }
        val tierIndex = TIERS.indexOfFirst { it.fps == previous.fps }
        if (tierIndex < 0) return null
        val tier = TIERS[tierIndex]

        val lowerQuality = chooseLowerQuality(tier.qualities, previous.quality, ratio)
        if (lowerQuality != null) {
            return previous.copy(quality = lowerQuality)
        }

        val nextTier = TIERS.getOrNull(tierIndex + 1)
        if (nextTier != null) {
            // Estimate the quality that fits after removing the dropped frames.
            val fpsRatio = nextTier.fps.toFloat() / previous.fps
            val nextRatio = (ratio * fpsRatio).coerceAtLeast(0.1f)
            val predicted = (previous.quality / nextRatio.toDouble().pow(QUALITY_RESPONSE.toDouble())).roundToInt()
            val quality = chooseTierQuality(nextTier.qualities, predicted)
            return AnimatedEncodeProfile(
                quality = quality,
                fps = nextTier.fps,
                durationMs = fullDurationMs,
                method = previous.method,
            )
        }
        return shorten(previous, ratio)
    }

    private fun shorten(
        previous: AnimatedEncodeProfile,
        ratio: Float,
    ): AnimatedEncodeProfile? {
        val factor = (1f / ratio).coerceIn(0.3f, 0.94f)
        val shortened = ((previous.durationMs * factor) / DURATION_STEP_MS).toLong() * DURATION_STEP_MS
        val nextDuration = max(MIN_DURATION_MS, shortened)
        if (nextDuration >= previous.durationMs) return null
        val boostQuality = if (factor < 0.65f) 8 else 0
        return previous.copy(
            quality = (previous.quality + boostQuality).coerceAtMost(MAX_QUALITY),
            durationMs = nextDuration,
        )
    }

    private fun chooseLowerQuality(
        qualities: List<Int>,
        current: Int,
        ratio: Float,
    ): Int? {
        val lower = qualities.filter { it < current }
        if (lower.isEmpty()) return null
        val predicted = (current / ratio.toDouble().pow(QUALITY_RESPONSE.toDouble())).roundToInt()
        val chosen =
            if (ratio >= 1.35f) {
                lower.filter { it <= predicted }.maxOrNull() ?: lower.minOrNull()
            } else {
                lower.minByOrNull { abs(it - predicted) }
            }
        return chosen?.coerceAtLeast(MIN_QUALITY)
    }

    private fun chooseTierQuality(
        qualities: List<Int>,
        predicted: Int,
    ): Int =
        qualities.minWithOrNull(
            compareBy<Int> { abs(it - predicted) }.thenBy { it },
        ) ?: qualities.last()

    private data class Tier(
        val fps: Int,
        val qualities: List<Int>,
    )

    companion object {
        const val ENCODER_METHOD = 3
        const val QUALITY_RESPONSE = 1.0f
        const val BUDGET_SAFETY = 0.97f
        const val MIN_DURATION_MS = 800L
        const val DURATION_STEP_MS = 250L
        const val MIN_QUALITY = 18
        const val MAX_QUALITY = 86

        private val TIERS =
            listOf(
                Tier(15, listOf(86, 78, 70, 62, 54, 46)),
                Tier(12, listOf(58, 50, 42, 36)),
                Tier(10, listOf(46, 40, 34, 28)),
                Tier(8, listOf(38, 32, 26, 22)),
                Tier(6, listOf(30, 24, 20)),
                Tier(5, listOf(24, 18)),
            )
    }
}
