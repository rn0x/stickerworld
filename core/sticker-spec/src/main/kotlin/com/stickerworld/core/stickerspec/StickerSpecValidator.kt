package com.stickerworld.core.stickerspec

import com.stickerworld.core.model.SpecViolation

/**
 * Minimal facts a caller must provide so the validator stays free of Android
 * and media dependencies.
 */
data class StickerCheck(
    val fileName: String,
    val width: Int,
    val height: Int,
    val bytes: Long,
    val animated: Boolean,
    val durationMs: Long,
    val frameCount: Int,
    val minFrameDurationMs: Long,
    val soundBytes: Long? = null,
    val soundDurationMs: Long? = null,
    val emojiCount: Int = 0,
    val accessibilityLength: Int = 0,
)

data class TrayCheck(
    val width: Int,
    val height: Int,
    val bytes: Long,
)

data class PackCheck(
    val name: String,
    val animated: Boolean,
    val tray: TrayCheck,
    val stickers: List<StickerCheck>,
)

object StickerSpecValidator {
    fun validate(pack: PackCheck): List<SpecViolation> =
        buildList {
            if (pack.name.length > WhatsAppStickerSpec.MAX_NAME_LENGTH) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.NAME_TOO_LONG,
                        actual = pack.name.length.toLong(),
                        limit = WhatsAppStickerSpec.MAX_NAME_LENGTH.toLong(),
                    ),
                )
            }

            if (pack.stickers.size < WhatsAppStickerSpec.MIN_STICKERS) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.PACK_TOO_SMALL,
                        actual = pack.stickers.size.toLong(),
                        limit = WhatsAppStickerSpec.MIN_STICKERS.toLong(),
                    ),
                )
            }

            if (pack.stickers.size > WhatsAppStickerSpec.MAX_STICKERS) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.PACK_TOO_LARGE,
                        actual = pack.stickers.size.toLong(),
                        limit = WhatsAppStickerSpec.MAX_STICKERS.toLong(),
                    ),
                )
            }

            addAll(validateTray(pack.tray))
            pack.stickers.forEach { sticker ->
                addAll(validateSticker(sticker, pack.animated))
            }
        }

    fun validateTray(tray: TrayCheck): List<SpecViolation> =
        buildList {
            if (tray.width != WhatsAppStickerSpec.TRAY_SIZE || tray.height != WhatsAppStickerSpec.TRAY_SIZE) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.TRAY_WRONG_DIMENSIONS,
                        actual = tray.width.toLong(),
                        limit = WhatsAppStickerSpec.TRAY_SIZE.toLong(),
                    ),
                )
            }
            if (tray.bytes > WhatsAppStickerSpec.TRAY_MAX_BYTES) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.TRAY_TOO_LARGE,
                        actual = tray.bytes,
                        limit = WhatsAppStickerSpec.TRAY_MAX_BYTES.toLong(),
                    ),
                )
            }
        }

    fun validateSticker(
        sticker: StickerCheck,
        packAnimated: Boolean,
    ): List<SpecViolation> =
        buildList {
            addAll(validateTypeAndDimensions(sticker, packAnimated))
            if (sticker.animated) {
                addAll(validateAnimation(sticker))
            } else {
                addAll(validateStaticSize(sticker))
            }
            addAll(validateSound(sticker))
            addAll(validateMetadata(sticker))
        }

    private fun validateTypeAndDimensions(
        sticker: StickerCheck,
        packAnimated: Boolean,
    ): List<SpecViolation> =
        buildList {
            if (sticker.animated != packAnimated) {
                add(SpecViolation(code = SpecViolation.Code.MIXED_STICKER_TYPES))
            }
            if (sticker.width != WhatsAppStickerSpec.SIZE || sticker.height != WhatsAppStickerSpec.SIZE) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.WRONG_DIMENSIONS,
                        actual = sticker.width.toLong(),
                        limit = WhatsAppStickerSpec.SIZE.toLong(),
                    ),
                )
            }
        }

    private fun validateStaticSize(sticker: StickerCheck): List<SpecViolation> =
        buildList {
            if (sticker.bytes > WhatsAppStickerSpec.STATIC_MAX_BYTES) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.STATIC_TOO_LARGE,
                        actual = sticker.bytes,
                        limit = WhatsAppStickerSpec.STATIC_MAX_BYTES.toLong(),
                    ),
                )
            }
        }

    private fun validateAnimation(sticker: StickerCheck): List<SpecViolation> =
        buildList {
            if (sticker.bytes > WhatsAppStickerSpec.ANIMATED_MAX_BYTES) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.ANIMATED_TOO_LARGE,
                        actual = sticker.bytes,
                        limit = WhatsAppStickerSpec.ANIMATED_MAX_BYTES.toLong(),
                    ),
                )
            }
            if (sticker.durationMs > WhatsAppStickerSpec.MAX_DURATION_MS) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.DURATION_TOO_LONG,
                        actual = sticker.durationMs,
                        limit = WhatsAppStickerSpec.MAX_DURATION_MS,
                    ),
                )
            }
            if (sticker.frameCount < 2) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.EMPTY_ANIMATION,
                        actual = sticker.frameCount.toLong(),
                        limit = 2L,
                    ),
                )
            }
            if (sticker.minFrameDurationMs < WhatsAppStickerSpec.MIN_FRAME_DURATION_MS) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.FRAME_TOO_SHORT,
                        actual = sticker.minFrameDurationMs,
                        limit = WhatsAppStickerSpec.MIN_FRAME_DURATION_MS,
                    ),
                )
            }
        }

    private fun validateSound(sticker: StickerCheck): List<SpecViolation> =
        buildList {
            val soundBytes = sticker.soundBytes
            if (soundBytes != null && soundBytes > WhatsAppStickerSpec.SOUND_MAX_BYTES) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.SOUND_TOO_LARGE,
                        actual = soundBytes,
                        limit = WhatsAppStickerSpec.SOUND_MAX_BYTES,
                    ),
                )
            }

            val soundDuration = sticker.soundDurationMs
            if (soundDuration != null && soundDuration > WhatsAppStickerSpec.SOUND_MAX_DURATION_MS) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.SOUND_TOO_LONG,
                        actual = soundDuration,
                        limit = WhatsAppStickerSpec.SOUND_MAX_DURATION_MS,
                    ),
                )
            }
        }

    private fun validateMetadata(sticker: StickerCheck): List<SpecViolation> =
        buildList {
            if (sticker.emojiCount > WhatsAppStickerSpec.MAX_EMOJIS) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.TOO_MANY_EMOJIS,
                        actual = sticker.emojiCount.toLong(),
                        limit = WhatsAppStickerSpec.MAX_EMOJIS.toLong(),
                    ),
                )
            }

            val maxAccessibility =
                if (sticker.animated) {
                    WhatsAppStickerSpec.MAX_ACCESSIBILITY_ANIMATED
                } else {
                    WhatsAppStickerSpec.MAX_ACCESSIBILITY_STATIC
                }
            if (sticker.accessibilityLength > maxAccessibility) {
                add(
                    SpecViolation(
                        code = SpecViolation.Code.ACCESSIBILITY_TOO_LONG,
                        actual = sticker.accessibilityLength.toLong(),
                        limit = maxAccessibility.toLong(),
                    ),
                )
            }
        }
}
