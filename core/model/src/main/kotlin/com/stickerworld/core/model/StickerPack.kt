package com.stickerworld.core.model

/**
 * A WhatsApp sticker pack. All stickers in a pack are either static or animated,
 * never mixed.
 */
data class StickerPack(
    val id: String,
    val identifier: String,
    val name: String,
    val publisher: String,
    val animated: Boolean,
    val trayFileName: String,
    val imageDataVersion: String,
    val source: PackSource,
    val stickers: List<Sticker>,
)

enum class PackSource {
    BUNDLED,
    IMPORTED,
    CREATED,
}

data class Sticker(
    val id: String,
    val fileName: String,
    val soundFileName: String?,
    val emojis: List<String>,
    val accessibilityText: String?,
    val width: Int,
    val height: Int,
    val bytes: Long,
    val durationMs: Long,
    val frameCount: Int,
)

data class SoundClip(
    val id: String,
    val fileName: String,
    val durationMs: Long,
    val bytes: Long,
)
