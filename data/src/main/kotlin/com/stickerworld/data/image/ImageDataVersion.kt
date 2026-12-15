package com.stickerworld.data.image

import java.security.MessageDigest

data class StickerFingerprint(
    val fileName: String,
    val soundFileName: String?,
    val order: Int,
)

/**
 * A short, stable hash of everything WhatsApp caches for a pack. Any change to
 * the name, publisher, sticker files, sounds or their order produces a new
 * value so WhatsApp refreshes the pack.
 */
object ImageDataVersion {
    fun compute(
        name: String,
        publisher: String,
        stickers: List<StickerFingerprint>,
    ): String {
        val payload =
            buildString {
                append(name)
                append('\u0000')
                append(publisher)
                stickers.sortedBy(StickerFingerprint::order).forEach { sticker ->
                    append('\u0000')
                    append(sticker.fileName)
                    append('\u0000')
                    append(sticker.soundFileName.orEmpty())
                    append('\u0000')
                    append(sticker.order)
                }
            }
        return sha256(payload).take(16)
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }
}
