package com.stickerworld.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.media.StickerCompositor
import com.stickerworld.core.media.video.GifFrameExtractor
import com.stickerworld.core.media.video.VideoFrameExtractor
import com.stickerworld.core.model.AppError
import com.stickerworld.core.model.AppResult
import com.stickerworld.core.model.StickerTransform
import com.stickerworld.core.model.TextLayer
import com.stickerworld.core.nativecodec.WebpAnimationEncoder
import com.stickerworld.core.stickerspec.AnimatedEncodePlanner
import com.stickerworld.core.stickerspec.AnimatedEncodeProfile
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import com.stickerworld.domain.AnimatedSource
import com.stickerworld.domain.AnimatedStickerBuilder
import com.stickerworld.domain.AnimatedTrim
import com.stickerworld.domain.BuiltAnimatedSticker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

/**
 * Quality-first animated sticker encoder.
 *
 * The clip is rendered once per attempt at full 512px with bundled text layers,
 * starting at the selected trim range. Attempts follow [AnimatedEncodePlanner]:
 * crisp WebP quality first, then frame rate, and only then clip length.
 */
@Singleton
class AnimatedStickerBuilderImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) : AnimatedStickerBuilder {
        @Suppress("TooGenericExceptionCaught") // Platform decoders throw unchecked exceptions.
        override suspend fun build(
            uri: String,
            source: AnimatedSource,
            transform: StickerTransform,
            trim: AnimatedTrim,
            layers: List<TextLayer>,
            onProgress: (Float) -> Unit,
        ): AppResult<BuiltAnimatedSticker> =
            withContext(ioDispatcher) {
                try {
                    val clipMs = clipDurationMs(uri, source)
                    if (clipMs <= 0L) error("This clip has no readable duration")
                    val startMs = trim.startMs.coerceIn(0L, max(0L, clipMs - 1L))
                    val requested =
                        if (trim.endMs > trim.startMs) {
                            (trim.endMs - trim.startMs).coerceAtMost(AnimatedStickerBuilder.MAX_DURATION_MS)
                        } else {
                            min(clipMs - startMs, AnimatedStickerBuilder.MAX_DURATION_MS)
                        }
                    val durationMs = requested.coerceAtLeast(MIN_SELECTED_DURATION_MS)
                    val planner = AnimatedEncodePlanner(durationMs, WhatsAppStickerSpec.ANIMATED_MAX_BYTES)
                    val compositor = StickerCompositor.AnimationRenderer(context.resources, transform, layers)
                    onProgress(0f)
                    var profile: AnimatedEncodeProfile? = planner.start()
                    var attempt = 0
                    while (profile != null && attempt < MAX_ATTEMPTS) {
                        attempt++
                        val stageStart = stageStart(attempt)
                        val stageEnd = stageEnd(attempt)
                        val startedAt = android.os.SystemClock.elapsedRealtime()
                        val built =
                            encodeOnce(uri, source, startMs, compositor, profile) { inner ->
                                val overall = stageStart + (stageEnd - stageStart) * inner.coerceIn(0f, 1f)
                                onProgress(overall.coerceIn(0f, 0.99f))
                            }
                        logAttempt(attempt, profile, built, android.os.SystemClock.elapsedRealtime() - startedAt)
                        if (built != null && planner.fits(built.webpBytes.size)) {
                            onProgress(1f)
                            return@withContext AppResult.Success(built)
                        }
                        val actualBytes = built?.webpBytes?.size ?: (WhatsAppStickerSpec.ANIMATED_MAX_BYTES * 2)
                        profile = planner.next(profile, actualBytes)
                    }
                    error("This clip could not be encoded into a sticker")
                } catch (cancelled: CancellationException) {
                    // A callback-driven cancel (user pressed Stop) becomes a
                    // normal failure; an actually cancelled coroutine rethrows.
                    if (!currentCoroutineContext().isActive) throw cancelled
                    AppResult.Failure(AppError.Storage(cancelled))
                } catch (error: Exception) {
                    Log.w(TAG, "animated build failed", error)
                    AppResult.Failure(AppError.Storage(error))
                } catch (error: OutOfMemoryError) {
                    Log.w(TAG, "animated build out of memory", error)
                    AppResult.Failure(AppError.Storage(error))
                }
            }

        private fun stageStart(attempt: Int): Float =
            when (attempt) {
                1 -> 0f
                2 -> 0.55f
                3 -> 0.78f
                4 -> 0.9f
                else -> 0.96f
            }

        private fun stageEnd(attempt: Int): Float =
            when (attempt) {
                1 -> 0.55f
                2 -> 0.78f
                3 -> 0.9f
                4 -> 0.96f
                else -> 0.992f
            }

        private fun logAttempt(
            attempt: Int,
            profile: AnimatedEncodeProfile,
            built: BuiltAnimatedSticker?,
            elapsedMs: Long,
        ) {
            Log.d(
                TAG,
                "attempt $attempt quality=${profile.quality} fps=${profile.fps} " +
                    "durationMs=${profile.durationMs} method=${profile.method} " +
                    "bytes=${built?.webpBytes?.size ?: -1} frames=${built?.frameCount ?: -1} " +
                    "elapsedMs=$elapsedMs",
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

        @Suppress("NestedBlockDepth", "LoopWithTooManyJumpStatements")
        private fun encodeOnce(
            uri: String,
            source: AnimatedSource,
            startMs: Long,
            compositor: StickerCompositor.AnimationRenderer,
            profile: AnimatedEncodeProfile,
            onProgress: (Float) -> Unit,
        ): BuiltAnimatedSticker? {
            val encoder =
                WebpAnimationEncoder.create(
                    width = WhatsAppStickerSpec.SIZE,
                    height = WhatsAppStickerSpec.SIZE,
                    minimizeSize = true,
                    quality = profile.quality,
                    method = profile.method,
                ) ?: return null

            encoder.use { animation ->
                val intervalMs = (1_000L / profile.fps).coerceAtLeast(WhatsAppStickerSpec.MIN_FRAME_DURATION_MS)
                val totalDuration = min(profile.durationMs, WhatsAppStickerSpec.MAX_DURATION_MS)
                // Leave room for the last frame's duration so the file never
                // exceeds the duration limit.
                val windowMs = (totalDuration - intervalMs).coerceAtLeast(intervalMs)
                var frameCount = 0
                var lastTimestampMs = 0L
                val expectedFrames = max(2, (windowMs / intervalMs).toInt() + 1)

                fun addFrame(
                    frame: Bitmap,
                    timestampMs: Long,
                ): Boolean {
                    val rendered = compositor.render(frame)
                    frame.recycle()
                    val added = animation.addFrame(rendered, timestampMs.toInt())
                    rendered.recycle()
                    if (added) {
                        frameCount++
                        lastTimestampMs = timestampMs
                        onProgress((frameCount / expectedFrames.toFloat()).coerceIn(0f, 1f))
                    }
                    return added
                }

                when (source) {
                    AnimatedSource.VIDEO ->
                        VideoFrameExtractor(context, Uri.parse(uri)).use { extractor ->
                            val available = (extractor.durationMs() - startMs).coerceAtLeast(0L)
                            val effectiveWindow = min(windowMs, max(intervalMs, available - intervalMs))
                            extractor.forEachFrame(profile.fps, effectiveWindow, startMs) { frame, timestampMs ->
                                addFrame(frame, timestampMs)
                            }
                        }
                    AnimatedSource.GIF ->
                        GifFrameExtractor(context, Uri.parse(uri)).use { gif ->
                            val duration = gif.durationMs().takeIf { it > 0 } ?: totalDuration
                            val available = (duration - startMs).coerceAtLeast(0L)
                            val effectiveWindow = min(windowMs, max(intervalMs, available - intervalMs))
                            val intervalUs = 1_000_000L / profile.fps
                            var grid = 0
                            while (grid * intervalUs / 1_000L < effectiveWindow) {
                                val relativeMs = grid * intervalUs / 1_000L
                                val frame = gif.frameAt(startMs + relativeMs) ?: break
                                val added = addFrame(frame, relativeMs)
                                if (!added) break
                                grid++
                            }
                        }
                }
                if (frameCount < 2) return null
                val bytes = animation.assemble() ?: return null
                val duration = min(lastTimestampMs + intervalMs, totalDuration)
                return BuiltAnimatedSticker(
                    webpBytes = bytes,
                    frameCount = frameCount,
                    durationMs = duration,
                )
            }
        }

        private companion object {
            const val TAG = "StickerAnim"
            const val MIN_SELECTED_DURATION_MS = 400L
            const val MAX_ATTEMPTS = 16
        }
    }
