package com.stickerworld.data.sound

import android.content.Context
import android.net.Uri
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.common.io.AtomicFiles
import com.stickerworld.core.database.PackDao
import com.stickerworld.core.database.StickerEntity
import com.stickerworld.core.media.StickerSoundEncoder
import com.stickerworld.core.media.audio.AudioFileDecoder
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import com.stickerworld.data.image.ImageDataVersion
import com.stickerworld.data.image.StickerFingerprint
import com.stickerworld.domain.SoundFormatMigrator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WhatsApp 2.26.48 only plays pack sounds that are Ogg Opus. Packs created by
 * the old AAC pipeline therefore fail validation when they are added, so their
 * sounds are re-encoded once at startup.
 */
@Singleton
class SoundFormatMigratorImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dao: PackDao,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) : SoundFormatMigrator {
        override suspend fun migrateLegacySounds(): Int =
            withContext(ioDispatcher) {
                val legacy = runCatching { dao.findLegacySounds() }.getOrDefault(emptyList())
                if (legacy.isEmpty()) return@withContext 0

                val decoder = AudioFileDecoder(context.contentResolver)
                val packsRoot = File(context.filesDir, PACKS_DIRECTORY)
                var migrated = 0

                legacy.forEach { sticker ->
                    runCatching { migrateSticker(sticker, packsRoot, decoder) }
                        .onSuccess { changed ->
                            if (changed) migrated++
                        }
                        .onFailure { error ->
                            Timber.w(error, "Sound migration failed for %s", sticker.id)
                        }
                }
                migrated
            }

        private suspend fun migrateSticker(
            sticker: StickerEntity,
            packsRoot: File,
            decoder: AudioFileDecoder,
        ): Boolean {
            val pack = dao.getPack(sticker.packId) ?: return false
            val soundsDirectory = File(File(packsRoot, pack.id), SOUNDS_DIRECTORY)
            val source = File(soundsDirectory, sticker.soundFileName.orEmpty())

            if (!source.isFile) {
                // The row points at a file that no longer exists; drop the
                // reference so the pack validates again.
                dao.clearSoundFileName(sticker.id)
                bumpVersion(pack.id)
                return true
            }

            val pcm =
                decoder.decodeToPcm(
                    Uri.fromFile(source),
                    maxDurationMs = WhatsAppStickerSpec.SOUND_MAX_DURATION_MS.toInt(),
                ) ?: return false
            val bytes = StickerSoundEncoder.encode(pcm) ?: return false
            if (!isOggOpus(bytes)) return false

            val target = File(soundsDirectory, source.nameWithoutExtension + OPUS_EXTENSION)
            if (target.exists() && target != source) target.delete()
            AtomicFiles.write(target) { stream -> stream.write(bytes) }
            dao.updateSoundFileName(sticker.id, target.name)
            if (source != target) source.delete()
            bumpVersion(pack.id)
            return true
        }

        private suspend fun bumpVersion(packId: String) {
            val pack = dao.getPack(packId) ?: return
            val stickers = dao.getStickers(packId)
            val version =
                ImageDataVersion.compute(
                    name = pack.name,
                    publisher = pack.publisher,
                    stickers = stickers.mapIndexed { index, sticker -> sticker.toFingerprint(index) },
                )
            dao.updateVersion(packId, version, System.currentTimeMillis())
        }

        private fun StickerEntity.toFingerprint(index: Int): StickerFingerprint =
            StickerFingerprint(
                fileName = fileName,
                soundFileName = soundFileName,
                order = index,
            )

        private fun isOggOpus(bytes: ByteArray): Boolean =
            bytes.size > 4 &&
                bytes[0] == 'O'.code.toByte() &&
                bytes[1] == 'g'.code.toByte() &&
                bytes[2] == 'g'.code.toByte() &&
                bytes[3] == 'S'.code.toByte()

        private companion object {
            const val PACKS_DIRECTORY = "packs"
            const val SOUNDS_DIRECTORY = "sounds"
            const val OPUS_EXTENSION = ".opus"
        }
    }
