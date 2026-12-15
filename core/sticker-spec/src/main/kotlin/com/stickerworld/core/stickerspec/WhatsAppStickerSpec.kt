package com.stickerworld.core.stickerspec

/**
 * Source of truth for every WhatsApp sticker limit. Never duplicate these
 * constants elsewhere.
 */
object WhatsAppStickerSpec {
    const val SIZE = 512
    const val STATIC_MAX_BYTES = 100 * 1024
    const val ANIMATED_MAX_BYTES = 500 * 1024
    const val MAX_DURATION_MS = 10_000L
    const val MIN_FRAME_DURATION_MS = 8L
    const val TRAY_SIZE = 96
    const val TRAY_MAX_BYTES = 50 * 1024
    const val MIN_STICKERS = 3
    const val MAX_STICKERS = 30
    const val SOUND_MAX_BYTES = 1024 * 1024L
    const val SOUND_MAX_DURATION_MS = 10_000L
    const val SOUND_SAMPLE_RATE = 48_000
    const val SOUND_BITRATE = 32_000
    const val MIN_WHATSAPP_WITH_SOUND = 2_264_810L
    const val MAX_NAME_LENGTH = 128
    const val MAX_PUBLISHER_LENGTH = 128
    const val MAX_EMOJIS = 3
    const val MAX_ACCESSIBILITY_STATIC = 125
    const val MAX_ACCESSIBILITY_ANIMATED = 255

    const val READ_PERMISSION = "com.whatsapp.sticker.READ"
    const val PROVIDER_AUTHORITY_SUFFIX = ".stickercontentprovider"

    const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
    const val EXTRA_STICKER_PACK_ID = "sticker_pack_id"
    const val EXTRA_STICKER_PACK_AUTHORITY = "sticker_pack_authority"
    const val EXTRA_STICKER_PACK_NAME = "sticker_pack_name"

    const val PACKAGE_WHATSAPP = "com.whatsapp"
    const val PACKAGE_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    val WHATSAPP_PACKAGES = setOf(PACKAGE_WHATSAPP, PACKAGE_WHATSAPP_BUSINESS)

    const val WHITELIST_AUTHORITY = "com.whatsapp.provider.sticker_whitelist_check"
    const val WHITELIST_AUTHORITY_BUSINESS = "com.whatsapp.w4b.provider.sticker_whitelist_check"
    const val WHITELIST_PATH_IS_WHITELISTED = "is_whitelisted"
    const val WHITELIST_COLUMN_RESULT = "result"
}
