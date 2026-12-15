package com.stickerworld.data.repository

import android.content.Context
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.common.io.AtomicFiles
import com.stickerworld.core.database.PackDao
import com.stickerworld.core.database.PackEntity
import com.stickerworld.core.database.StickerEntity
import com.stickerworld.core.media.TrayRenderer
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import com.stickerworld.data.image.ImageDataVersion
import com.stickerworld.data.image.StickerFingerprint
import com.stickerworld.domain.PackIntegrityRepair
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PackIntegrityRepairImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dao: PackDao,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) : PackIntegrityRepair {
        override suspend fun repairPacks(): Int =
            withContext(ioDispatcher) {
                val packs = runCatching { dao.getAllPacks() }.getOrDefault(emptyList())
                val packsRoot = File(context.filesDir, PACKS_DIRECTORY)
                packs.count { pack ->
                    runCatching { repairPack(pack, packsRoot) }
                        .onFailure { Timber.w(it, "Pack repair failed for %s", pack.id) }
                        .getOrDefault(false)
                }
            }

        private suspend fun repairPack(
            pack: PackEntity,
            packsRoot: File,
        ): Boolean {
            val directory = File(packsRoot, pack.id)
            if (!directory.isDirectory) return false
            val stickersDirectory = File(directory, STICKERS_DIRECTORY)
            val soundsDirectory = File(directory, SOUNDS_DIRECTORY)
            var changed = false

            val present = mutableListOf<StickerEntity>()
            dao.getStickers(pack.id).forEach { sticker ->
                if (File(stickersDirectory, sticker.fileName).isFile) {
                    present += sticker
                } else {
                    Timber.w("Dropping %s from pack %s: artwork missing", sticker.fileName, pack.id)
                    dao.deleteSticker(sticker.id)
                    sticker.soundFileName?.let { File(soundsDirectory, it).delete() }
                    changed = true
                }
            }

            present.forEach { sticker ->
                val soundName = sticker.soundFileName ?: return@forEach
                if (File(soundsDirectory, soundName).isFile) return@forEach
                dao.clearSoundFileName(sticker.id)
                changed = true
            }

            val tray = File(directory, pack.trayFile)
            val first = present.firstOrNull()
            if (first != null && !tray.isFile) {
                val artwork = File(stickersDirectory, first.fileName).takeIf { it.isFile }?.readBytes()
                val png = artwork?.let { TrayRenderer.renderPng(it, WhatsAppStickerSpec.TRAY_SIZE) }
                if (png != null) {
                    AtomicFiles.write(tray) { stream -> stream.write(png) }
                    changed = true
                }
            }

            if (changed) {
                val remaining = dao.getStickers(pack.id)
                val version =
                    ImageDataVersion.compute(
                        name = pack.name,
                        publisher = pack.publisher,
                        stickers = remaining.map { it.toFingerprint() },
                    )
                dao.updateVersion(pack.id, version, System.currentTimeMillis())
            }
            return changed
        }

        private fun StickerEntity.toFingerprint(): StickerFingerprint =
            StickerFingerprint(
                fileName = fileName,
                soundFileName = soundFileName,
                order = sortIndex,
            )

        private companion object {
            const val PACKS_DIRECTORY = "packs"
            const val STICKERS_DIRECTORY = "stickers"
            const val SOUNDS_DIRECTORY = "sounds"
        }
    }
