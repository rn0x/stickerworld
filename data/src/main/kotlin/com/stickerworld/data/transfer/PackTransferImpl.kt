package com.stickerworld.data.transfer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.common.io.AtomicFiles
import com.stickerworld.core.database.PackDao
import com.stickerworld.core.database.PackEntity
import com.stickerworld.core.media.StaticStickerEncoder
import com.stickerworld.core.model.AppError
import com.stickerworld.core.model.AppResult
import com.stickerworld.core.packformat.ManifestSticker
import com.stickerworld.core.packformat.PackArchive
import com.stickerworld.core.packformat.PackFile
import com.stickerworld.core.packformat.PackManifest
import com.stickerworld.core.packformat.PackReadResult
import com.stickerworld.domain.ImportedPack
import com.stickerworld.domain.NewSticker
import com.stickerworld.domain.PackOrigin
import com.stickerworld.domain.PackRepository
import com.stickerworld.domain.PackTransfer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PackTransferImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dao: PackDao,
        private val repository: PackRepository,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) : PackTransfer {
        override suspend fun export(
            packId: String,
            appVersion: String,
        ): AppResult<File> =
            withContext(ioDispatcher) {
                runCatching {
                    val pack = dao.getPack(packId) ?: error("Pack not found")
                    // Bundled packs already ship inside the app, so there is nothing to hand out.
                    if (pack.originOrCreated().isReadOnly) error("Bundled packs cannot be exported")
                    val stickers = dao.loadStickers(packId)
                    if (stickers.isEmpty()) error("Pack has no stickers")

                    val directory = File(File(context.filesDir, "packs"), pack.id)
                    val trayBytes = File(directory, pack.trayFile).readBytes()
                    val files = mutableListOf<PackFile>()
                    files += PackFile(TRAY_PATH, trayBytes)

                    val manifestStickers =
                        stickers.map { sticker ->
                            val webp = File(File(directory, "stickers"), sticker.fileName).readBytes()
                            val soundName = sticker.soundFileName
                            val sound =
                                soundName?.let { name ->
                                    File(File(directory, "sounds"), name).readBytes().also { bytes ->
                                        files += PackFile("$SOUNDS_PATH/$name", bytes)
                                    }
                                }
                            files += PackFile("$STICKERS_PATH/${sticker.fileName}", webp)
                            ManifestSticker(
                                file = "$STICKERS_PATH/${sticker.fileName}",
                                emoji = sticker.emojis.split(',').map(String::trim).filter(String::isNotEmpty),
                                accessibility = sticker.accessibilityText.orEmpty(),
                                sound = soundName?.let { "$SOUNDS_PATH/$it" },
                                sha256 = PackArchive.sha256(webp),
                                width = sticker.width,
                                height = sticker.height,
                                bytes = webp.size.toLong(),
                                durationMs = sticker.durationMs,
                                frameCount = sticker.frameCount,
                                minFrameDurationMs = if (sticker.frameCount > 1) 16 else 0,
                            )
                        }

                    files +=
                        PackFile(
                            "LICENSE.txt",
                            "Sticker World pack. Artwork belongs to its creator.\n".toByteArray(),
                        )
                    val credits =
                        """{"publisher":"${pack.publisher}",""" +
                            """"createdAt":"${Instant.ofEpochMilli(pack.createdAt)}"}"""
                    files += PackFile("CREDITS.json", credits.toByteArray())

                    val manifest =
                        PackManifest(
                            id = pack.id,
                            identifier = pack.identifier,
                            name = pack.name,
                            publisher = pack.publisher,
                            animated = pack.animated,
                            createdAt = Instant.ofEpochMilli(pack.createdAt).toString(),
                            appVersion = appVersion,
                            tray = TRAY_PATH,
                            stickers = manifestStickers,
                        )

                    val exportDirectory = File(context.cacheDir, "exports").apply { mkdirs() }
                    val destination = File(exportDirectory, PackArchive.previewArchiveName(pack.name))
                    AtomicFiles.write(destination) { stream ->
                        PackArchive.write(stream, manifest, files)
                    }
                    destination
                }.fold(
                    onSuccess = { AppResult.Success(it) },
                    onFailure = { AppResult.Failure(AppError.Storage(it)) },
                )
            }

        override suspend fun import(uri: String): AppResult<ImportedPack> =
            withContext(ioDispatcher) {
                val tempFile = File(context.cacheDir, "import-${System.currentTimeMillis()}.stkpack")
                try {
                    runCatching {
                        copyToTemp(Uri.parse(uri), tempFile)
                        when (val read = PackArchive.read(tempFile)) {
                            is PackReadResult.Invalid ->
                                AppResult.Failure(
                                    AppError.Storage(
                                        IllegalStateException(read.violations.joinToString { it.code.name }),
                                    ),
                                )
                            is PackReadResult.Success -> importArchive(read)
                        }
                    }.getOrElse { error -> AppResult.Failure(AppError.Storage(error)) }
                } finally {
                    tempFile.delete()
                }
            }

        @Suppress("LoopWithTooManyJumpStatements") // Each branch records a different validation failure.
        private suspend fun importArchive(read: PackReadResult.Success): AppResult<ImportedPack> {
            val manifest = read.manifest
            val warnings = mutableListOf<String>()

            val packId =
                when (
                    val created =
                        repository.createPack(
                            manifest.name,
                            origin = PackOrigin.IMPORTED,
                            animated = manifest.animated,
                        )
                ) {
                    is AppResult.Success -> created.value
                    is AppResult.Failure -> return created
                }

            var imported = 0
            for (sticker in manifest.stickers) {
                val webpBytes = read.files[sticker.file]
                if (webpBytes == null) {
                    warnings += "missing:${sticker.file}"
                    continue
                }
                val normalized = normalizeSticker(webpBytes)
                if (normalized == null) {
                    warnings += "invalid-image:${sticker.file}"
                    continue
                }
                val soundBytes = sticker.sound?.let { read.files[it] }?.takeIf(::isSupportedSound)

                val result =
                    repository.addSticker(
                        packId = packId,
                        sticker =
                            NewSticker(
                                webpBytes = normalized,
                                soundOggBytes = soundBytes,
                                width = SIZE,
                                height = SIZE,
                                durationMs = sticker.durationMs,
                                frameCount = sticker.frameCount,
                                emojis = sticker.emoji.take(3).joinToString(","),
                                accessibilityText = sticker.accessibility.ifBlank { DEFAULT_ACCESSIBILITY },
                            ),
                    )
                if (result is AppResult.Success) {
                    imported++
                } else {
                    warnings += "save-failed:${sticker.file}"
                }
            }

            if (imported < MIN_STICKERS) {
                // Never keep a half-imported pack behind.
                repository.deletePack(packId)
                return AppResult.Failure(AppError.Storage(IllegalStateException("Not enough valid stickers")))
            }

            return AppResult.Success(
                ImportedPack(
                    packId = packId,
                    name = manifest.name,
                    stickerCount = imported,
                    warnings = warnings,
                ),
            )
        }

        private fun copyToTemp(
            uri: Uri,
            destination: File,
        ) {
            val input =
                context.contentResolver.openInputStream(uri)
                    ?: error("Cannot open the selected file")
            input.use { stream ->
                val bytes = readBounded(stream, PackArchive.MAX_ARCHIVE_BYTES.toInt())
                if (bytes.size.toLong() > PackArchive.MAX_ARCHIVE_BYTES) {
                    error("Archive is too large")
                }
                destination.writeBytes(bytes)
            }
        }

        @Suppress("LoopWithTooManyJumpStatements") // Copy until EOF or the byte cap, then stop.
        private fun readBounded(
            input: java.io.InputStream,
            limit: Int,
        ): ByteArray {
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > limit) {
                    output.write(buffer, 0, read)
                    break
                }
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }

        private fun normalizeSticker(webpBytes: ByteArray): ByteArray? {
            val decoded = BitmapFactory.decodeByteArray(webpBytes, 0, webpBytes.size) ?: return null
            var square: Bitmap? = null
            return try {
                square =
                    if (decoded.width == SIZE && decoded.height == SIZE) {
                        decoded
                    } else {
                        centerCropSquare(decoded)
                    }
                StaticStickerEncoder.encode(square)
            } finally {
                if (square !== decoded) square?.recycle()
                decoded.recycle()
            }
        }

        private fun centerCropSquare(source: Bitmap): Bitmap {
            val shortest = minOf(source.width, source.height)
            val left = (source.width - shortest) / 2
            val top = (source.height - shortest) / 2
            val output = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            canvas.drawBitmap(
                source,
                Rect(left, top, left + shortest, top + shortest),
                Rect(0, 0, SIZE, SIZE),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
            return output
        }

        private fun isSupportedSound(bytes: ByteArray): Boolean {
            if (bytes.size > 1024 * 1024) return false
            val isOgg =
                bytes.size > 4 &&
                    bytes[0] == 'O'.code.toByte() &&
                    bytes[1] == 'g'.code.toByte() &&
                    bytes[2] == 'g'.code.toByte() &&
                    bytes[3] == 'S'.code.toByte()
            val isM4a =
                bytes.size > 8 &&
                    bytes[4] == 'f'.code.toByte() &&
                    bytes[5] == 't'.code.toByte() &&
                    bytes[6] == 'y'.code.toByte() &&
                    bytes[7] == 'p'.code.toByte()
            // WhatsApp rejects M4A sounds that carry an edit list.
            return isOgg || (isM4a && !hasEditList(bytes))
        }

        private fun hasEditList(bytes: ByteArray): Boolean {
            if (bytes.size < 16) return false
            val text = String(bytes, Charsets.ISO_8859_1)
            return text.contains("edts") || text.contains("elst")
        }

        private fun PackEntity.originOrCreated(): PackOrigin =
            runCatching { PackOrigin.valueOf(source) }.getOrDefault(PackOrigin.CREATED)

        private companion object {
            const val SIZE = 512
            const val MIN_STICKERS = 3
            const val TRAY_PATH = "icons/tray.png"
            const val STICKERS_PATH = "stickers"
            const val SOUNDS_PATH = "sounds"
            const val DEFAULT_ACCESSIBILITY = "Sticker"
        }
    }
