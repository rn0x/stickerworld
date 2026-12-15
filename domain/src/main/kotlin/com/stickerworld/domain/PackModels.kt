package com.stickerworld.domain

enum class PackOrigin {
    CREATED,
    IMPORTED,
    BUNDLED,
    CATALOG,
    ;

    /** Bundled and catalog packs cannot be edited; catalog packs can still be removed. */
    val isReadOnly: Boolean get() = this == BUNDLED || this == CATALOG
}

/** Editorial grouping used by the bundled packs in the library. */
enum class PackCategory {
    FUNNY,
    TEXT,
    ISLAMIC,
    LOVE,
    OTHER,
}

data class PackSummary(
    val id: String,
    val identifier: String,
    val name: String,
    val stickerCount: Int,
    val animated: Boolean,
    val trayPath: String?,
    val updatedAt: Long,
    val addedToWhatsApp: Boolean,
    val origin: PackOrigin,
    val category: PackCategory? = null,
)

data class PackDetail(
    val id: String,
    val identifier: String,
    val name: String,
    val publisher: String,
    val animated: Boolean,
    val imageDataVersion: String,
    val trayPath: String?,
    val stickers: List<StickerItem>,
    val addedToWhatsApp: Boolean,
    val addedToBusiness: Boolean,
    val origin: PackOrigin = PackOrigin.CREATED,
)

data class StickerItem(
    val id: String,
    val fileName: String,
    val filePath: String,
    val soundFileName: String?,
    val soundPath: String?,
    val emojis: String,
    val accessibilityText: String?,
    val width: Int,
    val height: Int,
    val bytes: Long,
    val durationMs: Long,
    val frameCount: Int,
)

data class NewSticker(
    val webpBytes: ByteArray,
    val soundOggBytes: ByteArray?,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val frameCount: Int,
    val emojis: String,
    val accessibilityText: String,
)

data class AddStickerResult(
    val packId: String,
    val stickerId: String,
)
