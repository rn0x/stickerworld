package com.stickerworld.domain

import com.stickerworld.core.model.AppResult
import java.io.File

const val STICKPACK_MIME = "application/vnd.stickerworld.pack+zip"
const val STICKPACK_EXTENSION = "stkpack"

data class ImportedPack(
    val packId: String,
    val name: String,
    val stickerCount: Int,
    val warnings: List<String>,
)

/**
 * Import/export of the portable `.stkpack` archive. Export writes a single ZIP
 * the user can upload anywhere; import validates it before touching the library.
 */
interface PackTransfer {
    suspend fun export(
        packId: String,
        appVersion: String,
    ): AppResult<File>

    suspend fun import(uri: String): AppResult<ImportedPack>
}
