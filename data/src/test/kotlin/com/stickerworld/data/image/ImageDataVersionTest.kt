package com.stickerworld.data.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ImageDataVersionTest {
    private val stickers =
        listOf(
            StickerFingerprint(fileName = "001.webp", soundFileName = null, order = 0),
            StickerFingerprint(fileName = "002.webp", soundFileName = "002.opus", order = 1),
        )

    @Test
    fun `same content produces the same version`() {
        assertEquals(
            ImageDataVersion.compute("Pack", "Sticker World", stickers),
            ImageDataVersion.compute("Pack", "Sticker World", stickers),
        )
    }

    @Test
    fun `version is sixteen hexadecimal characters`() {
        val version = ImageDataVersion.compute("Pack", "Sticker World", stickers)
        assertEquals(16, version.length)
        assert(version.all { it in "0123456789abcdef" })
    }

    @Test
    fun `adding a sound changes the version`() {
        val changed =
            stickers.map { sticker ->
                if (sticker.fileName == "001.webp") sticker.copy(soundFileName = "001.opus") else sticker
            }
        assertNotEquals(
            ImageDataVersion.compute("Pack", "Sticker World", stickers),
            ImageDataVersion.compute("Pack", "Sticker World", changed),
        )
    }

    @Test
    fun `reordering stickers changes the version`() {
        val reordered = stickers.map { it.copy(order = 1 - it.order) }
        assertNotEquals(
            ImageDataVersion.compute("Pack", "Sticker World", stickers),
            ImageDataVersion.compute("Pack", "Sticker World", reordered),
        )
    }

    @Test
    fun `renaming the pack changes the version`() {
        assertNotEquals(
            ImageDataVersion.compute("Pack", "Sticker World", stickers),
            ImageDataVersion.compute("Pack 2", "Sticker World", stickers),
        )
    }
}
