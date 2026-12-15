package com.stickerworld.core.stickerspec

import com.stickerworld.core.model.SpecViolation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerSpecValidatorTest {
    private fun validSticker(
        animated: Boolean = false,
        bytes: Long = 40_000,
        durationMs: Long = 3_000,
        frameCount: Int = 15,
        minFrameDurationMs: Long = 66,
    ) = StickerCheck(
        fileName = "001.webp",
        width = 512,
        height = 512,
        bytes = bytes,
        animated = animated,
        durationMs = durationMs,
        frameCount = frameCount,
        minFrameDurationMs = minFrameDurationMs,
    )

    private fun pack(
        animated: Boolean = false,
        stickers: List<StickerCheck> = List(3) { validSticker(animated = animated) },
        name: String = "Reactions",
        trayBytes: Long = 20_000,
    ) = PackCheck(
        name = name,
        animated = animated,
        tray = TrayCheck(width = 96, height = 96, bytes = trayBytes),
        stickers = stickers,
    )

    @Test
    fun `a valid static pack has no violations`() {
        assertTrue(StickerSpecValidator.validate(pack()).isEmpty())
    }

    @Test
    fun `a valid animated pack has no violations`() {
        assertTrue(StickerSpecValidator.validate(pack(animated = true)).isEmpty())
    }

    @Test
    fun `fewer than three stickers is rejected`() {
        val violations =
            StickerSpecValidator.validate(
                pack(stickers = List(2) { validSticker() }),
            )
        assertEquals(SpecViolation.Code.PACK_TOO_SMALL, violations.single().code)
    }

    @Test
    fun `more than thirty stickers is rejected`() {
        val violations =
            StickerSpecValidator.validate(
                pack(stickers = List(31) { validSticker() }),
            )
        assertEquals(SpecViolation.Code.PACK_TOO_LARGE, violations.single().code)
    }

    @Test
    fun `mixed static and animated stickers are rejected`() {
        val stickers = listOf(validSticker(), validSticker(), validSticker(animated = true))
        val violations = StickerSpecValidator.validate(pack(stickers = stickers))
        assertEquals(SpecViolation.Code.MIXED_STICKER_TYPES, violations.single().code)
    }

    @Test
    fun `wrong dimensions are rejected`() {
        val violations =
            StickerSpecValidator.validateSticker(
                validSticker().copy(width = 500),
                packAnimated = false,
            )
        assertEquals(SpecViolation.Code.WRONG_DIMENSIONS, violations.single().code)
    }

    @Test
    fun `static sticker above 100 KB is rejected`() {
        val violations =
            StickerSpecValidator.validateSticker(
                validSticker(bytes = 100 * 1024 + 1L),
                packAnimated = false,
            )
        assertEquals(SpecViolation.Code.STATIC_TOO_LARGE, violations.single().code)
    }

    @Test
    fun `animated sticker above 500 KB is rejected`() {
        val violations =
            StickerSpecValidator.validateSticker(
                validSticker(animated = true, bytes = 500 * 1024 + 1L),
                packAnimated = true,
            )
        assertEquals(SpecViolation.Code.ANIMATED_TOO_LARGE, violations.single().code)
    }

    @Test
    fun `animated sticker longer than ten seconds is rejected`() {
        val violations =
            StickerSpecValidator.validateSticker(
                validSticker(animated = true, durationMs = 10_001L),
                packAnimated = true,
            )
        assertEquals(SpecViolation.Code.DURATION_TOO_LONG, violations.single().code)
    }

    @Test
    fun `frames shorter than eight milliseconds are rejected`() {
        val violations =
            StickerSpecValidator.validateSticker(
                validSticker(animated = true, minFrameDurationMs = 7L),
                packAnimated = true,
            )
        assertEquals(SpecViolation.Code.FRAME_TOO_SHORT, violations.single().code)
    }

    @Test
    fun `sound above one megabyte is rejected`() {
        val violations =
            StickerSpecValidator.validateSticker(
                validSticker().copy(soundBytes = 1024 * 1024L + 1L),
                packAnimated = false,
            )
        assertEquals(SpecViolation.Code.SOUND_TOO_LARGE, violations.single().code)
    }

    @Test
    fun `sound longer than ten seconds is rejected`() {
        val violations =
            StickerSpecValidator.validateSticker(
                validSticker().copy(soundDurationMs = 10_001L),
                packAnimated = false,
            )
        assertEquals(SpecViolation.Code.SOUND_TOO_LONG, violations.single().code)
    }

    @Test
    fun `more than three emojis are rejected`() {
        val violations =
            StickerSpecValidator.validateSticker(
                validSticker().copy(emojiCount = 4),
                packAnimated = false,
            )
        assertEquals(SpecViolation.Code.TOO_MANY_EMOJIS, violations.single().code)
    }

    @Test
    fun `accessibility text limit depends on animation`() {
        val staticViolations =
            StickerSpecValidator.validateSticker(
                validSticker().copy(accessibilityLength = 126),
                packAnimated = false,
            )
        assertEquals(SpecViolation.Code.ACCESSIBILITY_TOO_LONG, staticViolations.single().code)

        val animatedViolation =
            StickerSpecValidator.validateSticker(
                validSticker(animated = true).copy(accessibilityLength = 256),
                packAnimated = true,
            )
        assertEquals(SpecViolation.Code.ACCESSIBILITY_TOO_LONG, animatedViolation.single().code)
    }

    @Test
    fun `tray must be 96 pixels and below 50 KB`() {
        val violations =
            StickerSpecValidator.validate(
                pack(trayBytes = 50 * 1024L + 1L).copy(
                    tray = TrayCheck(width = 64, height = 64, bytes = 50 * 1024L + 1L),
                ),
            )
        assertEquals(
            listOf(SpecViolation.Code.TRAY_WRONG_DIMENSIONS, SpecViolation.Code.TRAY_TOO_LARGE),
            violations.map(SpecViolation::code),
        )
    }

    @Test
    fun `pack name is limited to 128 characters`() {
        val violations = StickerSpecValidator.validate(pack(name = "x".repeat(129)))
        assertEquals(SpecViolation.Code.NAME_TOO_LONG, violations.single().code)
    }
}
