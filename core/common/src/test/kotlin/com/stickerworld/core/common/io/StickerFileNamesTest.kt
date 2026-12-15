package com.stickerworld.core.common.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StickerFileNamesTest {
    @Test
    fun `starts at one for an empty pack`() {
        assertEquals(1, StickerFileNames.firstFree(emptyList()))
    }

    @Test
    fun `continues after the highest used number`() {
        assertEquals(4, StickerFileNames.firstFree(listOf(1, 2, 3)))
    }

    @Test
    fun `fills the hole left by a deleted sticker`() {
        // 001 was deleted, so writing 003 would overwrite a live sticker.
        assertEquals(1, StickerFileNames.firstFree(listOf(2, 3, 4)))
    }

    @Test
    fun `fills an inner hole before extending`() {
        assertEquals(3, StickerFileNames.firstFree(listOf(1, 2, 4, 5)))
    }

    @Test
    fun `reads the number from sticker and sound names`() {
        assertEquals(12, StickerFileNames.numberOf("012.webp"))
        assertEquals(7, StickerFileNames.numberOf("007.opus"))
        assertNull(StickerFileNames.numberOf("tray.png"))
    }

    @Test
    fun `pads names to three digits`() {
        assertEquals("004.webp", StickerFileNames.sticker(4))
        assertEquals("010.opus", StickerFileNames.sound(10, "opus"))
    }
}
