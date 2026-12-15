package com.stickerworld.core.whatsapp

import java.io.File

/**
 * Everything the sticker ContentProvider needs, without touching Room directly.
 * Implemented in the data layer and injected through Hilt.
 */
interface StickerProviderDataSource {
    fun findPack(identifier: String): ProviderPack?

    fun contentIdentifiers(): List<String>

    fun packDirectory(identifier: String): File?
}

data class ProviderPack(
    val identifier: String,
    val name: String,
    val publisher: String,
    val trayFile: String,
    val animated: Boolean,
    val imageDataVersion: String,
    val stickers: List<ProviderSticker>,
)

data class ProviderSticker(
    val fileName: String,
    val emojis: String,
    val accessibilityText: String?,
    val soundFileName: String?,
)

enum class WhatsAppTarget(
    val packageName: String,
    val whitelistAuthority: String,
) {
    WHATSAPP(
        packageName = "com.whatsapp",
        whitelistAuthority = "com.whatsapp.provider.sticker_whitelist_check",
    ),
    BUSINESS(
        packageName = "com.whatsapp.w4b",
        whitelistAuthority = "com.whatsapp.w4b.provider.sticker_whitelist_check",
    ),
}

enum class WhitelistStatus {
    WHITELISTED,
    NOT_WHITELISTED,
    UNKNOWN,
}

data class WhatsAppPack(
    val identifier: String,
    val name: String,
    val authority: String,
)
