package com.stickerworld.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.media.FrameRenderer
import com.stickerworld.core.media.video.GifFrameExtractor
import com.stickerworld.core.media.video.VideoFrameExtractor
import com.stickerworld.core.model.AppError
import com.stickerworld.core.model.AppResult
import com.stickerworld.core.model.StickerTransform
import com.stickerworld.core.nativecodec.WebpAnimationEncoder
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import com.stickerworld.domain.AnimatedSource
import com.stickerworld.domain.AnimatedStickerBuilder
import com.stickerworld.domain.BuiltAnimatedSticker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Chooses frame rate, quality and length from a short in-memory probe of the
 * clip, so the first full encode is normally the one that fits the 500 KB
 * budget. Later attempts only tighten the settings, and the last resort always
 * keeps a playable animation instead of failing.
 */
@Singleton
class AnimatedStickerBuilderImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) : AnimatedStickerBuilder {
        @Suppress("LongMethod") // Probe, first encode, correction and last resort in one flow.
        override suspend fun build(
            uri: String,
            source: AnimatedSource,
            transform: StickerTransform,
            onProgress: (Float) -> Unit,
        ): AppResult<BuiltAnimatedSticker> =
            withContext(ioDispatcher) {
                runCatching {
                    val clipMs = clipDurationMs(uri, source)
                    var sampled = 0
                    val sample =
                        sampleFrames(uri, source, transform) {
                            sampled++
                            onProgress((sampled / MAX_PROBE_FRAMES.toFloat() * 0.02f).coerceAtMost(0.02f))
                        }
                    try {
                        if (sample.isEmpty()) error("This clip has no decodable frames")
                        onProgress(0.02f)
                        val perFrameAt20 =
                            measure(sample, quality = PROBE_LOW_QUALITY) { done ->
                                onProgress(0.02f + 0.03f * done / sample.size)
                            } / sample.size
                        val perFrameAt55 =
                            measure(sample, quality = PROBE_HIGH_QUALITY) { done ->
                                onProgress(0.05f + 0.04f * done / sample.size)
                            } / sample.size
                        onProgress(PROGRESS_AFTER_HIGH_PROBE)
                        Log.d(
                            TAG,
                            "probe clipMs=$clipMs frames=${sample.size} " +
                                "q$PROBE_LOW_QUALITY=${perFrameAt20}B/frame " +
                                "q$PROBE_HIGH_QUALITY=${perFrameAt55}B/frame",
                        )
                        var settings = chooseSettings(clipMs, perFrameAt20, perFrameAt55)
                        repeat(MAX_REFINEMENTS) { attempt ->
                            val stage = PROGRESS_AFTER_HIGH_PROBE + attempt * ENCODE_SPAN / MAX_ATTEMPTS
                            val built =
                                encode(uri, source, transform, settings.toPlan()) { inner ->
                                    onProgress(
                                        (stage + inner * ENCODE_SPAN / MAX_ATTEMPTS).coerceIn(0f, 0.97f),
                                    )
                                }
                            logAttempt(attempt, settings, built)
                            if (built != null && built.fitsBudget()) {
                                onProgress(1f)
                                return@runCatching built
                            }
                            settings = tighten(settings, built?.webpBytes?.size)
                        }
                        // Last chances: the lowest settings that keep the clip,
                        // then a short clip, so a sticker is almost always produced.
                        val lastResorts =
                            listOf(
                                Settings(
                                    fps = MIN_FPS,
                                    quality = ABSOLUTE_MIN_QUALITY,
                                    durationMs = settings.durationMs,
                                ),
                                Settings(
                                    fps = MIN_FPS,
                                    quality = ABSOLUTE_MIN_QUALITY,
                                    durationMs = SHORT_FALLBACK_DURATION_MS,
                                ),
                            ).distinct()
                        lastResorts.forEachIndexed { index, fallback ->
                            val built =
                                encode(uri, source, transform, fallback.toPlan()) { inner ->
                                    onProgress((0.97f + inner * 0.03f).coerceIn(0f, 0.99f))
                                }
                            logAttempt(MAX_REFINEMENTS + index, fallback, built)
                            if (built != null && built.fitsBudget()) {
                                onProgress(1f)
                                return@runCatching built
                            }
                        }
                        error("This clip could not be encoded into a sticker")
                    } finally {
                        sample.forEach { frame -> frame.recycle() }
                    }
                }.fold(
                    onSuccess = { AppResult.Success(it) },
                    onFailure = {
                        Log.w(TAG, "animated build failed", it)
                        AppResult.Failure(AppError.Storage(it))
                    },
                )
            }

        private fun BuiltAnimatedSticker.fitsBudget(): Boolean =
            webpBytes.size <= WhatsAppStickerSpec.ANIMATED_MAX_BYTES

        private fun logAttempt(
            index: Int,
            settings: Settings,
            built: BuiltAnimatedSticker?,
        ) {
            Log.d(
                TAG,
                "attempt ${index + 1} fps=${settings.fps} quality=${settings.quality} " +
                    "durationMs=${settings.durationMs} bytes=${built?.webpBytes?.size ?: -1} " +
                    "frames=${built?.frameCount ?: -1}",
            )
        }

        @Suppress("TooGenericExceptionCaught") // Platform extractors throw unchecked errors.
        private fun clipDurationMs(
            uri: String,
            source: AnimatedSource,
        ): Long =
            when (source) {
                AnimatedSource.VIDEO -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, Uri.parse(uri))
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull()
                            ?: 0L
                    } catch (error: Exception) {
                        Log.w(TAG, "duration probe failed", error)
                        0L
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
                AnimatedSource.GIF ->
                    runCatching {
                        GifFrameExtractor(context, Uri.parse(uri)).use { it.durationMs() }
                    }.getOrDefault(0L)
            }

        /** Renders a short prefix of the clip once and keeps it for size probing. */
        @Suppress("TooGenericExceptionCaught", "NestedBlockDepth") // Decoder errors must not leak frames.
        private fun sampleFrames(
            uri: String,
            source: AnimatedSource,
            transform: StickerTransform,
            onSample: () -> Unit,
        ): List<Bitmap> {
            val frames = mutableListOf<Bitmap>()
            try {
                when (source) {
                    AnimatedSource.VIDEO ->
                        VideoFrameExtractor(context, Uri.parse(uri)).use { extractor ->
                            extractor.forEachFrame(PROBE_FPS, PROBE_DURATION_MS) { frame, _ ->
                                val rendered = FrameRenderer.render(frame, transform)
                                frame.recycle()
                                frames += rendered
                                onSample()
                                frames.size < MAX_PROBE_FRAMES
                            }
                        }
                    AnimatedSource.GIF ->
                        GifFrameExtractor(context, Uri.parse(uri)).use { gif ->
                            var timestamp = 0L
                            while (timestamp < PROBE_DURATION_MS && frames.size < MAX_PROBE_FRAMES) {
                                val frame = gif.frameAt(timestamp) ?: break
                                val rendered = FrameRenderer.render(frame, transform)
                                frame.recycle()
                                frames += rendered
                                onSample()
                                timestamp += PROBE_INTERVAL_MS
                            }
                        }
                }
            } catch (error: Throwable) {
                frames.forEach { it.recycle() }
                throw error
            }
            return frames
        }

        private fun measure(
            frames: List<Bitmap>,
            quality: Int,
            onFrame: (Int) -> Unit = {},
        ): Int {
            val encoder =
                WebpAnimationEncoder.create(
                    width = WhatsAppStickerSpec.SIZE,
                    height = WhatsAppStickerSpec.SIZE,
                    minimizeSize = true,
                    quality = quality,
                    method = 2,
                ) ?: return 0
            encoder.use { animation ->
                for (index in frames.indices) {
                    animation.addFrame(frames[index], index * PROBE_INTERVAL_MS.toInt())
                    onFrame(index + 1)
                }
                return animation.assemble()?.size ?: 0
            }
        }

        /**
         * Smoothness wins. A sticker is watched small, so a busy 15 fps loop at
         * low quality reads better than a crisp clip with six frames a second.
         * Length is kept first (up to seven seconds), then the frame rate is
         * raised as high as the budget allows, and only then quality is spent.
         */
        private fun chooseSettings(
            clipMs: Long,
            sizeAtLowQuality: Int,
            sizeAtHighQuality: Int,
        ): Settings {
            val budget = (WhatsAppStickerSpec.ANIMATED_MAX_BYTES * BUDGET_SAFETY).toInt()
            val available = minOf(clipMs.takeIf { it > 0 } ?: SAFE_MAX_DURATION_MS, SAFE_MAX_DURATION_MS)
            val durations =
                DURATION_STEPS
                    .map { minOf(it, available) }
                    .distinct()
                    .filter { it >= MIN_CLIP_DURATION_MS }

            durations.forEach { duration ->
                SMOOTH_FPS_CANDIDATES.forEach { fps ->
                    val frames = frameCount(duration, fps)
                    val quality = qualityFor(budget / frames, sizeAtLowQuality, sizeAtHighQuality)
                    if (quality >= 0) return Settings(fps = fps, quality = quality, durationMs = duration)
                }
                // Too dense for this length: keep it smooth-ish at the lowest
                // frame rate; the encoder will shorten the clip if it must.
                return Settings(
                    fps = SMOOTH_FPS_CANDIDATES.last(),
                    quality = ABSOLUTE_MIN_QUALITY,
                    durationMs = duration,
                )
            }
            return Settings(
                fps = SMOOTH_FPS_CANDIDATES.first(),
                quality = ABSOLUTE_MIN_QUALITY,
                durationMs = minOf(available, SHORT_FALLBACK_DURATION_MS),
            )
        }

        private fun frameCount(
            durationMs: Long,
            fps: Int,
        ): Int = (durationMs / (1_000L / fps)).toInt().coerceAtLeast(2)

        private fun qualityFor(
            targetPerFrame: Int,
            sizeAtLowQuality: Int,
            sizeAtHighQuality: Int,
        ): Int {
            if (sizeAtLowQuality <= 0 || sizeAtHighQuality <= 0) return 30
            val slope =
                (sizeAtHighQuality - sizeAtLowQuality).toFloat() /
                    (PROBE_HIGH_QUALITY - PROBE_LOW_QUALITY).coerceAtLeast(1)
            if (slope <= 0.5f) {
                return if (targetPerFrame >= sizeAtLowQuality) 45 else ABSOLUTE_MIN_QUALITY
            }
            val quality = PROBE_LOW_QUALITY + (targetPerFrame - sizeAtLowQuality) / slope
            // Negative values mean "not even the cheapest encode fits this rate".
            return quality.roundToInt().coerceIn(MIN_TRACKED_QUALITY, 90)
        }

        /** Quality first, then frame rate, then length — never the reverse. */
        private fun tighten(
            settings: Settings,
            actualBytes: Int?,
        ): Settings {
            val ratio =
                if (actualBytes == null || actualBytes <= 0) {
                    1.35f
                } else {
                    actualBytes / WhatsAppStickerSpec.ANIMATED_MAX_BYTES.toFloat()
                }
            val scaled = (settings.quality / ratio.coerceAtLeast(1f) * 0.9f).roundToInt()
            val lowerQuality =
                scaled.coerceAtMost(settings.quality - 1).coerceAtLeast(ABSOLUTE_MIN_QUALITY)
            if (lowerQuality < settings.quality) {
                return settings.copy(quality = lowerQuality)
            }
            if (settings.fps > MIN_FPS) {
                // Step the frame rate down before touching the length.
                return settings.copy(fps = max(MIN_FPS, settings.fps - 3))
            }
            val shorter = DURATION_STEPS.firstOrNull { it < settings.durationMs } ?: settings.durationMs
            return settings.copy(durationMs = shorter)
        }

        private fun Settings.toPlan(): Plan = Plan(fps = fps, quality = quality, maxDurationMs = durationMs)

        private fun encode(
            uri: String,
            source: AnimatedSource,
            transform: StickerTransform,
            plan: Plan,
            onProgress: (Float) -> Unit,
        ): BuiltAnimatedSticker? {
            val encoder =
                WebpAnimationEncoder.create(
                    width = WhatsAppStickerSpec.SIZE,
                    height = WhatsAppStickerSpec.SIZE,
                    minimizeSize = true,
                    quality = plan.quality,
                    method = 4,
                ) ?: return null

            encoder.use { animation ->
                var frameCount = 0
                var lastTimestamp = 0L
                val interval = 1_000L / plan.fps

                val consumed =
                    when (source) {
                        AnimatedSource.VIDEO ->
                            encodeVideo(uri, transform, plan, animation, onProgress) { timestamp ->
                                frameCount++
                                lastTimestamp = timestamp
                            }
                        AnimatedSource.GIF ->
                            encodeGif(uri, transform, plan, animation, onProgress) { timestamp ->
                                frameCount++
                                lastTimestamp = timestamp
                            }
                    }
                if (!consumed || frameCount < 2) return null

                val bytes = animation.assemble() ?: return null
                return BuiltAnimatedSticker(
                    webpBytes = bytes,
                    frameCount = frameCount,
                    durationMs = minOf(lastTimestamp + interval, plan.maxDurationMs),
                )
            }
        }

        private fun encodeVideo(
            uri: String,
            transform: StickerTransform,
            plan: Plan,
            animation: WebpAnimationEncoder,
            onProgress: (Float) -> Unit,
            onFrame: (Long) -> Unit,
        ): Boolean {
            VideoFrameExtractor(context, Uri.parse(uri)).use { extractor ->
                val interval = 1_000L / plan.fps
                // The last frame also occupies one interval, so the window stops
                // an interval early and the finished file never exceeds the cap.
                val window = (plan.maxDurationMs - interval).coerceAtLeast(interval)
                val total = (extractor.durationMs().coerceAtMost(window) / interval).coerceAtLeast(1)
                var index = 0
                extractor.forEachFrame(plan.fps, window) { frame, timestamp ->
                    val rendered = FrameRenderer.render(frame, transform)
                    frame.recycle()
                    val added = animation.addFrame(rendered, timestamp.toInt())
                    rendered.recycle()
                    if (added) {
                        onFrame(timestamp)
                        index++
                        onProgress((index / total.toFloat()).coerceIn(0f, 1f))
                    }
                    added
                }
            }
            return true
        }

        @Suppress("LoopWithTooManyJumpStatements") // Frame loop stops on decode or encoder failure.
        private fun encodeGif(
            uri: String,
            transform: StickerTransform,
            plan: Plan,
            animation: WebpAnimationEncoder,
            onProgress: (Float) -> Unit,
            onFrame: (Long) -> Unit,
        ): Boolean {
            GifFrameExtractor(context, Uri.parse(uri)).use { gif ->
                val interval = 1_000L / plan.fps
                val duration = gif.durationMs().takeIf { it > 0 } ?: DEFAULT_GIF_DURATION_MS
                val total = minOf(duration, (plan.maxDurationMs - interval).coerceAtLeast(interval))
                val totalFrames = (total / interval).coerceAtLeast(1)
                var timestamp = 0L
                var index = 0
                while (timestamp < total) {
                    val frame = gif.frameAt(timestamp) ?: break
                    val rendered = FrameRenderer.render(frame, transform)
                    frame.recycle()
                    val added = animation.addFrame(rendered, timestamp.toInt())
                    rendered.recycle()
                    if (!added) break
                    onFrame(timestamp)
                    index++
                    onProgress((index / totalFrames.toFloat()).coerceIn(0f, 1f))
                    timestamp += interval
                }
            }
            return true
        }

        private data class Plan(
            val fps: Int,
            val quality: Int,
            val maxDurationMs: Long,
        )

        private data class Settings(
            val fps: Int,
            val quality: Int,
            val durationMs: Long,
        )

        private companion object {
            const val TAG = "StickerAnim"

            // The app caps animations at seven seconds; WhatsApp allows ten.
            const val SAFE_MAX_DURATION_MS = AnimatedStickerBuilder.MAX_DURATION_MS
            const val SHORT_FALLBACK_DURATION_MS = 4_000L
            const val MIN_CLIP_DURATION_MS = 2_500L
            const val DEFAULT_GIF_DURATION_MS = 3_000L

            const val PROBE_FPS = 10
            const val PROBE_DURATION_MS = 1_600L
            const val PROBE_INTERVAL_MS = 1_000L / PROBE_FPS
            const val MAX_PROBE_FRAMES = 24

            // The operating range is now very low quality, so the probe measures
            // there instead of around 55 where the size model used to live.
            const val PROBE_LOW_QUALITY = 0
            const val PROBE_HIGH_QUALITY = 20

            const val BUDGET_SAFETY = 0.92f
            const val MAX_REFINEMENTS = 2
            const val MAX_ATTEMPTS = MAX_REFINEMENTS + 1

            const val PROGRESS_AFTER_HIGH_PROBE = 0.09f
            const val ENCODE_SPAN = 0.88f

            /** A quality this low only shows on a large screen; stickers are tiny. */
            const val ABSOLUTE_MIN_QUALITY = 0
            const val MIN_TRACKED_QUALITY = -30
            const val MIN_FPS = 6

            val SMOOTH_FPS_CANDIDATES = listOf(15, 12, 10, 8, MIN_FPS)
            val DURATION_STEPS = listOf(7_000L, 6_000L, 5_000L, 4_000L, 3_000L, 2_500L)
        }
    }
