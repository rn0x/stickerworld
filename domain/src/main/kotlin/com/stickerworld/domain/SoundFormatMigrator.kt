package com.stickerworld.domain

/**
 * Converts sound files that WhatsApp no longer accepts into the Ogg Opus
 * format it expects. Legacy packs created before the Opus pipeline keep their
 * artwork and sticker order; only the sound file is re-encoded.
 */
interface SoundFormatMigrator {
    /** Returns the number of stickers whose sound was rewritten. */
    suspend fun migrateLegacySounds(): Int
}
