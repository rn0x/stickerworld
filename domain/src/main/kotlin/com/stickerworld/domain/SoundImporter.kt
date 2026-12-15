package com.stickerworld.domain

import com.stickerworld.core.model.AppResult

data class ImportedSound(
    val oggBytes: ByteArray,
    val durationMs: Long,
)

interface SoundImporter {
    suspend fun import(
        uri: String,
        maxDurationMs: Int = 10_000,
        startMs: Int = 0,
    ): AppResult<ImportedSound>
}
