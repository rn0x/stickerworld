package com.stickerworld.core.common.io

import java.util.Locale

/**
 * Sticker files are numbered inside a pack. Deriving the next number from the
 * row count reuses the name of a live sticker as soon as any sticker has been
 * deleted, which silently overwrote artwork and failed the database insert.
 */
object StickerFileNames {
    /** Returns the smallest positive number that no row or leftover file uses. */
    fun firstFree(usedNumbers: Collection<Int>): Int {
        var candidate = 1
        while (candidate in usedNumbers) candidate++
        return candidate
    }

    fun sticker(number: Int): String = String.format(Locale.US, "%03d.webp", number)

    fun sound(
        number: Int,
        extension: String,
    ): String = String.format(Locale.US, "%03d.%s", number, extension)

    fun numberOf(fileName: String): Int? = fileName.substringBefore('.').toIntOrNull()
}
