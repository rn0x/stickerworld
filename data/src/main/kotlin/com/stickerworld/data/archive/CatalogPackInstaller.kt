package com.stickerworld.data.archive

import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.database.CatalogInstallEntity
import com.stickerworld.core.database.PackDao
import com.stickerworld.core.model.AppError
import com.stickerworld.core.model.AppResult
import com.stickerworld.core.packformat.PackReadResult
import com.stickerworld.domain.NewSticker
import com.stickerworld.domain.PackOrigin
import com.stickerworld.domain.PackRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns a validated catalog archive into a local, read-only CATALOG pack.
 * Reinstalling a newer version keeps the WhatsApp identifier stable and
 * replaces the old files only after the new archive passed every check.
 */
@Singleton
class CatalogPackInstaller
    @Inject
    constructor(
        private val dao: PackDao,
        private val repository: PackRepository,
        private val stickerWriter: ArchiveStickerWriter,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) {
        suspend fun install(
            remoteId: String,
            version: Int,
            sha256: String,
            read: PackReadResult.Success,
        ): AppResult<String> =
            withContext(ioDispatcher) {
                val manifest = read.manifest
                val existingInstall = dao.findCatalogInstall(remoteId)
                val existingPack = existingInstall?.let { dao.getPack(it.packId) }
                if (existingPack != null && existingPack.source != PackOrigin.CATALOG.name) {
                    // A stale install row must never delete a user-owned pack.
                    dao.deleteCatalogInstall(remoteId)
                }
                val retainedIdentifier = existingPack?.takeIf { it.source == PackOrigin.CATALOG.name }?.identifier
                if (existingPack != null && existingPack.source == PackOrigin.CATALOG.name) {
                    val deleted = repository.deletePack(existingPack.id)
                    if (deleted is AppResult.Failure) return@withContext deleted
                }
                dao.deleteCatalogInstall(remoteId)

                val created =
                    repository.createPack(
                        name = manifest.name,
                        publisher = manifest.publisher.ifBlank { DEFAULT_PUBLISHER },
                        origin = PackOrigin.CATALOG,
                        animated = manifest.animated,
                        identifier = retainedIdentifier,
                    )
                val packId =
                    when (created) {
                        is AppResult.Success -> created.value
                        is AppResult.Failure -> return@withContext created
                    }

                for (sticker in manifest.stickers) {
                    val webp = read.files[sticker.file]
                    if (webp == null) {
                        repository.deletePack(packId)
                        dao.deleteCatalogInstall(remoteId)
                        return@withContext AppResult.Failure(
                            AppError.Storage(IllegalStateException("Missing sticker ${sticker.file}")),
                        )
                    }
                    val sound = sticker.sound?.let { read.files[it] }
                    val added =
                        stickerWriter.addSeededSticker(
                            packId = packId,
                            sticker =
                                NewSticker(
                                    webpBytes = webp,
                                    soundOggBytes = sound,
                                    width = sticker.width,
                                    height = sticker.height,
                                    durationMs = sticker.durationMs,
                                    frameCount = sticker.frameCount,
                                    emojis = sticker.emoji.take(MAX_EMOJIS).joinToString(","),
                                    accessibilityText =
                                        sticker.accessibility
                                            .ifBlank { DEFAULT_ACCESSIBILITY }
                                            .take(MAX_ACCESSIBILITY),
                                ),
                        )
                    if (added is AppResult.Failure) {
                        repository.deletePack(packId)
                        dao.deleteCatalogInstall(remoteId)
                        return@withContext added
                    }
                }
                dao.upsertCatalogInstall(
                    CatalogInstallEntity(
                        remoteId = remoteId,
                        packId = packId,
                        version = version,
                        sha256 = sha256,
                        installedAt = System.currentTimeMillis(),
                    ),
                )
                AppResult.Success(packId)
            }

        private companion object {
            const val DEFAULT_PUBLISHER = "Sticker World"
            const val DEFAULT_ACCESSIBILITY = "Sticker"
            const val MAX_EMOJIS = 3
            const val MAX_ACCESSIBILITY = 255
        }
    }
