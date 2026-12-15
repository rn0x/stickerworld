package com.stickerworld.domain

import com.stickerworld.core.model.AppResult
import kotlinx.coroutines.flow.Flow

interface PackRepository {
    fun observePacks(): Flow<List<PackSummary>>

    fun observePack(packId: String): Flow<PackDetail?>

    suspend fun createPack(
        name: String,
        publisher: String = "Sticker World",
        origin: PackOrigin = PackOrigin.CREATED,
        animated: Boolean = false,
        identifier: String? = null,
    ): AppResult<String>

    suspend fun addSticker(
        packId: String,
        sticker: NewSticker,
    ): AppResult<AddStickerResult>

    suspend fun deleteSticker(
        packId: String,
        stickerId: String,
    ): AppResult<Unit>

    suspend fun deletePack(packId: String): AppResult<Unit>

    suspend fun markAddedToWhatsApp(
        packId: String,
        business: Boolean,
    ): AppResult<Unit>

    suspend fun renamePack(
        packId: String,
        name: String,
        publisher: String,
    ): AppResult<Unit>
}
