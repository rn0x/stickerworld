package com.stickerworld.data.archive

import com.stickerworld.core.model.AppResult
import com.stickerworld.domain.AddStickerResult
import com.stickerworld.domain.NewSticker

/**
 * Write path for validated archive packs (catalog downloads). Catalog packs are
 * read-only once installed, so they need a seeding-only entry point rather than
 * `PackRepository.addSticker`.
 */
interface ArchiveStickerWriter {
    suspend fun addSeededSticker(
        packId: String,
        sticker: NewSticker,
    ): AppResult<AddStickerResult>
}
