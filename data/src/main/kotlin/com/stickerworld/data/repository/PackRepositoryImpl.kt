package com.stickerworld.data.repository

import android.content.Context
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.common.io.AtomicFiles
import com.stickerworld.core.common.io.StickerFileNames
import com.stickerworld.core.database.PackDao
import com.stickerworld.core.database.PackEntity
import com.stickerworld.core.database.PackWithCount
import com.stickerworld.core.database.StickerEntity
import com.stickerworld.core.database.StickerWorldDatabase
import com.stickerworld.core.database.transaction
import com.stickerworld.core.media.TrayRenderer
import com.stickerworld.core.model.AppError
import com.stickerworld.core.model.AppResult
import com.stickerworld.core.model.SpecViolation
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import com.stickerworld.data.archive.ArchiveStickerWriter
import com.stickerworld.data.image.ImageDataVersion
import com.stickerworld.data.image.StickerFingerprint
import com.stickerworld.domain.AddStickerResult
import com.stickerworld.domain.NewSticker
import com.stickerworld.domain.PackDetail
import com.stickerworld.domain.PackOrigin
import com.stickerworld.domain.PackRepository
import com.stickerworld.domain.PackSummary
import com.stickerworld.domain.PackText
import com.stickerworld.domain.StickerItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PackRepositoryImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dao: PackDao,
        private val database: StickerWorldDatabase,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) : PackRepository,
        ArchiveStickerWriter {
        private val packsRoot: File
            get() = File(context.filesDir, PACKS_DIRECTORY)

        override fun observePacks(): Flow<List<PackSummary>> =
            dao.observePacks().map { packs ->
                packs.map(::toSummary)
            }

        override fun observePack(packId: String): Flow<PackDetail?> =
            combine(
                dao.observePack(packId),
                dao.observeStickers(packId),
            ) { pack, stickers ->
                pack?.let { toDetail(it, stickers) }
            }

        override suspend fun createPack(
            name: String,
            publisher: String,
            origin: PackOrigin,
            animated: Boolean,
            identifier: String?,
        ): AppResult<String> =
            withContext(ioDispatcher) {
                if (!PackText.isValidName(name) || !PackText.isValidAuthor(publisher)) {
                    return@withContext AppResult.Failure(
                        AppError.Storage(IllegalArgumentException("Invalid pack text")),
                    )
                }
                if (identifier != null && !IDENTIFIER_PATTERN.matches(identifier)) {
                    return@withContext AppResult.Failure(
                        AppError.Storage(IllegalArgumentException("Invalid pack identifier")),
                    )
                }
                runCatching {
                    val trimmed = PackText.clean(name)
                    val cleanedPublisher = PackText.clean(publisher)
                    val packId = UUID.randomUUID().toString()
                    val packIdentifier =
                        identifier ?: ("stw_" + packId.replace("-", "").take(8).lowercase())
                    val now = System.currentTimeMillis()
                    val directory = File(packsRoot, packId)
                    if (!directory.exists() && !directory.mkdirs()) {
                        error("Cannot create ${directory.path}")
                    }
                    val version = ImageDataVersion.compute(trimmed, cleanedPublisher, emptyList())
                    dao.insertPack(
                        PackEntity(
                            id = packId,
                            identifier = packIdentifier,
                            name = trimmed,
                            publisher = cleanedPublisher,
                            animated = animated,
                            trayFile = TRAY_FILE,
                            imageDataVersion = version,
                            source = origin.name,
                            sortIndex = 0,
                            createdAt = now,
                            updatedAt = now,
                            addedToWhatsapp = false,
                            addedToBusiness = false,
                            lastCheckedAt = null,
                        ),
                    )
                    packId
                }.fold(
                    onSuccess = { AppResult.Success(it) },
                    onFailure = { AppResult.Failure(AppError.Storage(it)) },
                )
            }

        override suspend fun addSticker(
            packId: String,
            sticker: NewSticker,
        ): AppResult<AddStickerResult> = addStickerInternal(packId, sticker, fromSeeder = false)

        override suspend fun addSeededSticker(
            packId: String,
            sticker: NewSticker,
        ): AppResult<AddStickerResult> = addStickerInternal(packId, sticker, fromSeeder = true)

        @Suppress("TooGenericExceptionCaught") // Any database failure must roll the save back.
        private suspend fun addStickerInternal(
            packId: String,
            sticker: NewSticker,
            fromSeeder: Boolean,
        ): AppResult<AddStickerResult> =
            withContext(ioDispatcher) {
                val pack =
                    dao.getPack(packId)
                        ?: return@withContext AppResult.Failure(AppError.NotFound("pack $packId"))
                if (!fromSeeder && pack.originOrCreated().isReadOnly) {
                    return@withContext readOnlyFailure()
                }
                val existing = dao.loadStickers(packId)
                validateAddition(pack, existing, sticker)?.let { failure ->
                    return@withContext failure
                }

                val isAnimated = sticker.frameCount > 1
                val directory = File(packsRoot, packId)
                val number = StickerFileNames.firstFree(usedNumbers(directory, existing))
                val sortIndex = (existing.maxOfOrNull { it.sortIndex } ?: -1) + 1
                val fileName = StickerFileNames.sticker(number)
                val soundFileName =
                    sticker.soundOggBytes?.let { sound ->
                        val extension = if (isM4a(sound)) "m4a" else "opus"
                        StickerFileNames.sound(number, extension)
                    }
                val stickerFile = File(File(directory, STICKERS_DIRECTORY), fileName)
                val soundFile = soundFileName?.let { File(File(directory, SOUNDS_DIRECTORY), it) }

                val writeError =
                    writeStickerFiles(
                        stickerFile = stickerFile,
                        soundFile = soundFile,
                        directory = directory,
                        isFirstSticker = existing.isEmpty(),
                        sticker = sticker,
                    )
                if (writeError != null) {
                    return@withContext AppResult.Failure(AppError.Storage(writeError))
                }

                val now = System.currentTimeMillis()
                val entity =
                    newStickerEntity(
                        packId = packId,
                        sticker = sticker,
                        fileName = fileName,
                        soundFileName = soundFileName,
                        sortIndex = sortIndex,
                        createdAt = now,
                    )

                val databaseError =
                    try {
                        database.transaction {
                            dao.insertSticker(entity)
                            if (existing.isEmpty()) {
                                dao.updatePack(pack.copy(animated = isAnimated, updatedAt = now))
                            }
                            val version =
                                ImageDataVersion.compute(
                                    name = pack.name,
                                    publisher = pack.publisher,
                                    stickers = (existing + entity).map { it.toFingerprint() },
                                )
                            dao.updateVersion(pack.id, version, now)
                        }
                        null
                    } catch (cancelled: CancellationException) {
                        stickerFile.delete()
                        soundFile?.delete()
                        throw cancelled
                    } catch (error: Exception) {
                        error
                    }
                if (databaseError != null) {
                    stickerFile.delete()
                    soundFile?.delete()
                    // The row was rolled back, so the tray written above has no owner.
                    if (existing.isEmpty()) File(directory, TRAY_FILE).delete()
                    return@withContext AppResult.Failure(AppError.Storage(databaseError))
                }

                AppResult.Success(AddStickerResult(packId = packId, stickerId = entity.id))
            }

        /** Bundled packs ship with the app, so their stickers cannot be changed. */
        private fun readOnlyFailure(): AppResult.Failure =
            AppResult.Failure(AppError.Storage(IllegalStateException("Bundled packs are read-only")))

        private fun newStickerEntity(
            packId: String,
            sticker: NewSticker,
            fileName: String,
            soundFileName: String?,
            sortIndex: Int,
            createdAt: Long,
        ): StickerEntity =
            StickerEntity(
                id = UUID.randomUUID().toString(),
                packId = packId,
                fileName = fileName,
                soundFileName = soundFileName,
                emojis = sticker.emojis,
                accessibilityText = sticker.accessibilityText,
                width = sticker.width,
                height = sticker.height,
                bytes = sticker.webpBytes.size.toLong(),
                durationMs = sticker.durationMs,
                frameCount = sticker.frameCount,
                sortIndex = sortIndex,
                createdAt = createdAt,
            )

        private fun validateAddition(
            pack: PackEntity,
            existing: List<StickerEntity>,
            sticker: NewSticker,
        ): AppResult.Failure? {
            if (existing.size >= WhatsAppStickerSpec.MAX_STICKERS) {
                return AppResult.Failure(
                    AppError.Spec(
                        listOf(
                            SpecViolation(
                                code = SpecViolation.Code.PACK_TOO_LARGE,
                                actual = (existing.size + 1).toLong(),
                                limit = WhatsAppStickerSpec.MAX_STICKERS.toLong(),
                            ),
                        ),
                    ),
                )
            }
            if ((sticker.frameCount > 1) != pack.animated) {
                return AppResult.Failure(
                    AppError.Spec(listOf(SpecViolation(code = SpecViolation.Code.MIXED_STICKER_TYPES))),
                )
            }
            return null
        }

        private fun writeStickerFiles(
            stickerFile: File,
            soundFile: File?,
            directory: File,
            isFirstSticker: Boolean,
            sticker: NewSticker,
        ): Throwable? =
            runCatching {
                AtomicFiles.write(stickerFile) { stream -> stream.write(sticker.webpBytes) }
                if (soundFile != null && sticker.soundOggBytes != null) {
                    AtomicFiles.write(soundFile) { stream -> stream.write(sticker.soundOggBytes) }
                }
                if (isFirstSticker) {
                    writeTray(sticker.webpBytes, File(directory, TRAY_FILE))
                }
            }.onFailure {
                stickerFile.delete()
                soundFile?.delete()
            }.exceptionOrNull()

        /** Numbers used by live rows and by files a failed save may have left behind. */
        private fun usedNumbers(
            directory: File,
            existing: List<StickerEntity>,
        ): Set<Int> =
            buildSet {
                existing.forEach { sticker ->
                    StickerFileNames.numberOf(sticker.fileName)?.let(::add)
                    sticker.soundFileName?.let { StickerFileNames.numberOf(it)?.let(::add) }
                }
                listOf(STICKERS_DIRECTORY, SOUNDS_DIRECTORY).forEach { folder ->
                    File(directory, folder).listFiles()?.forEach { file ->
                        StickerFileNames.numberOf(file.name)?.let(::add)
                    }
                }
            }

        private fun writeTray(
            webpBytes: ByteArray,
            destination: File,
        ) {
            val png =
                TrayRenderer.renderPng(webpBytes, WhatsAppStickerSpec.TRAY_SIZE)
                    ?: error("Cannot render the pack icon")
            AtomicFiles.write(destination) { stream -> stream.write(png) }
        }

        override suspend fun deleteSticker(
            packId: String,
            stickerId: String,
        ): AppResult<Unit> =
            withContext(ioDispatcher) {
                val pack =
                    dao.getPack(packId)
                        ?: return@withContext AppResult.Failure(AppError.NotFound("pack $packId"))
                if (pack.originOrCreated().isReadOnly) {
                    return@withContext readOnlyFailure()
                }
                val sticker =
                    dao.getSticker(stickerId)
                        ?: return@withContext AppResult.Failure(AppError.NotFound("sticker $stickerId"))
                val directory = File(packsRoot, packId)
                val file = File(File(directory, STICKERS_DIRECTORY), sticker.fileName)
                val sound = sticker.soundFileName?.let { File(File(directory, SOUNDS_DIRECTORY), it) }

                runCatching {
                    dao.deleteSticker(stickerId)
                    file.delete()
                    sound?.delete()
                    val remaining = dao.loadStickers(packId)
                    val tray = File(directory, TRAY_FILE)
                    if (remaining.isEmpty()) {
                        tray.delete()
                    } else if (sticker.sortIndex == 0 || !tray.isFile) {
                        refreshTray(packId, remaining, tray)
                    }
                    val version =
                        ImageDataVersion.compute(
                            name = pack.name,
                            publisher = pack.publisher,
                            stickers = remaining.map { it.toFingerprint() },
                        )
                    dao.updateVersion(packId, version, System.currentTimeMillis())
                }.fold(
                    onSuccess = { AppResult.Success(Unit) },
                    onFailure = { AppResult.Failure(AppError.Storage(it)) },
                )
            }

        /**
         * The pack icon always mirrors the first sticker; WhatsApp caches it by
         * image_data_version, so a stale icon would otherwise survive deletion.
         */
        private fun refreshTray(
            packId: String,
            stickers: List<StickerEntity>,
            tray: File,
        ) {
            val first = stickers.firstOrNull()
            if (first == null) {
                tray.delete()
                return
            }
            val source =
                File(File(File(packsRoot, packId), STICKERS_DIRECTORY), first.fileName)
                    .takeIf { it.isFile }
                    ?.readBytes()
                    ?: return
            runCatching { writeTray(source, tray) }
        }

        override suspend fun markAddedToWhatsApp(
            packId: String,
            business: Boolean,
        ): AppResult<Unit> =
            withContext(ioDispatcher) {
                runCatching {
                    dao.markAddedToWhatsApp(packId, business, System.currentTimeMillis())
                }.fold(
                    onSuccess = { AppResult.Success(Unit) },
                    onFailure = { AppResult.Failure(AppError.Storage(it)) },
                )
            }

        override suspend fun renamePack(
            packId: String,
            name: String,
            publisher: String,
        ): AppResult<Unit> =
            withContext(ioDispatcher) {
                val pack =
                    dao.getPack(packId)
                        ?: return@withContext AppResult.Failure(AppError.NotFound("pack $packId"))
                if (pack.originOrCreated().isReadOnly) {
                    return@withContext readOnlyFailure()
                }
                if (!PackText.isValidName(name) || !PackText.isValidAuthor(publisher)) {
                    return@withContext AppResult.Failure(
                        AppError.Storage(IllegalArgumentException("Invalid pack text")),
                    )
                }
                val cleanedName = PackText.clean(name)
                val cleanedPublisher = PackText.clean(publisher)
                val stickers = dao.loadStickers(packId)
                runCatching {
                    val now = System.currentTimeMillis()
                    val version =
                        ImageDataVersion.compute(
                            cleanedName,
                            cleanedPublisher,
                            stickers.map { it.toFingerprint() },
                        )
                    dao.updatePack(
                        pack.copy(
                            name = cleanedName,
                            publisher = cleanedPublisher,
                            imageDataVersion = version,
                            updatedAt = now,
                        ),
                    )
                }.fold(
                    onSuccess = { AppResult.Success(Unit) },
                    onFailure = { AppResult.Failure(AppError.Storage(it)) },
                )
            }

        override suspend fun deletePack(packId: String): AppResult<Unit> =
            withContext(ioDispatcher) {
                val pack =
                    dao.getPack(packId)
                        ?: return@withContext AppResult.Failure(AppError.NotFound("pack $packId"))
                // Legacy bundled packs are never user-removable; catalog downloads can be deleted.
                if (pack.originOrCreated() == PackOrigin.BUNDLED) {
                    return@withContext readOnlyFailure()
                }
                runCatching {
                    dao.deleteCatalogInstallByPack(pack.id)
                    dao.deletePack(pack.id)
                    File(packsRoot, pack.id).deleteRecursively()
                }.fold(
                    onSuccess = { AppResult.Success(Unit) },
                    onFailure = { AppResult.Failure(AppError.Storage(it)) },
                )
            }

        private fun toSummary(row: PackWithCount): PackSummary {
            val tray = File(File(packsRoot, row.pack.id), row.pack.trayFile)
            return PackSummary(
                id = row.pack.id,
                identifier = row.pack.identifier,
                name = row.pack.name,
                stickerCount = row.stickerCount,
                animated = row.pack.animated,
                trayPath = tray.takeIf { it.isFile }?.absolutePath,
                updatedAt = row.pack.updatedAt,
                addedToWhatsApp = row.pack.addedToWhatsapp,
                origin = row.pack.originOrCreated(),
                category = null,
            )
        }

        private fun toDetail(
            pack: PackEntity,
            stickers: List<StickerEntity>,
        ): PackDetail {
            val directory = File(packsRoot, pack.id)
            val tray = File(directory, pack.trayFile)
            return PackDetail(
                id = pack.id,
                identifier = pack.identifier,
                name = pack.name,
                publisher = pack.publisher,
                animated = pack.animated,
                imageDataVersion = pack.imageDataVersion,
                trayPath = tray.takeIf { it.isFile }?.absolutePath,
                stickers =
                    stickers.map { sticker ->
                        StickerItem(
                            id = sticker.id,
                            fileName = sticker.fileName,
                            filePath = File(File(directory, STICKERS_DIRECTORY), sticker.fileName).absolutePath,
                            soundFileName = sticker.soundFileName,
                            soundPath =
                                sticker.soundFileName?.let {
                                    File(File(directory, SOUNDS_DIRECTORY), it).absolutePath
                                },
                            emojis = sticker.emojis,
                            accessibilityText = sticker.accessibilityText,
                            width = sticker.width,
                            height = sticker.height,
                            bytes = sticker.bytes,
                            durationMs = sticker.durationMs,
                            frameCount = sticker.frameCount,
                        )
                    },
                addedToWhatsApp = pack.addedToWhatsapp,
                addedToBusiness = pack.addedToBusiness,
                origin = pack.originOrCreated(),
            )
        }

        private fun PackEntity.originOrCreated(): PackOrigin =
            runCatching { PackOrigin.valueOf(source) }.getOrDefault(PackOrigin.CREATED)

        private fun isM4a(bytes: ByteArray): Boolean =
            bytes.size > 8 &&
                bytes[4] == 'f'.code.toByte() &&
                bytes[5] == 't'.code.toByte() &&
                bytes[6] == 'y'.code.toByte() &&
                bytes[7] == 'p'.code.toByte()

        private fun StickerEntity.toFingerprint(): StickerFingerprint =
            StickerFingerprint(
                fileName = fileName,
                soundFileName = soundFileName,
                order = sortIndex,
            )

        private companion object {
            val IDENTIFIER_PATTERN = Regex("^[a-z0-9_]{4,32}$")
            const val PACKS_DIRECTORY = "packs"
            const val STICKERS_DIRECTORY = "stickers"
            const val SOUNDS_DIRECTORY = "sounds"
            const val TRAY_FILE = "tray.png"
            const val PUBLISHER = "Sticker World"
            const val DEFAULT_PACK_NAME = "My stickers"
        }
    }
