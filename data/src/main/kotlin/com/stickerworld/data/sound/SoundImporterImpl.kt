package com.stickerworld.data.sound

import android.content.Context
import android.net.Uri
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.media.StickerSoundEncoder
import com.stickerworld.core.media.audio.AudioFileDecoder
import com.stickerworld.core.model.AppError
import com.stickerworld.core.model.AppResult
import com.stickerworld.domain.ImportedSound
import com.stickerworld.domain.SoundImporter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SoundImporterImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) : SoundImporter {
        override suspend fun import(
            uri: String,
            maxDurationMs: Int,
            startMs: Int,
        ): AppResult<ImportedSound> =
            withContext(ioDispatcher) {
                runCatching {
                    val decoder = AudioFileDecoder(context.contentResolver)
                    val pcm =
                        decoder.decodeToPcm(Uri.parse(uri), maxDurationMs, startMs)
                            ?: error("This audio file cannot be decoded")
                    val ogg =
                        StickerSoundEncoder.encode(pcm)
                            ?: error("This audio file cannot be encoded")
                    ImportedSound(
                        oggBytes = ogg,
                        durationMs = pcm.size * 1_000L / 48_000,
                    )
                }.fold(
                    onSuccess = { AppResult.Success(it) },
                    onFailure = { AppResult.Failure(AppError.Storage(it)) },
                )
            }
    }
