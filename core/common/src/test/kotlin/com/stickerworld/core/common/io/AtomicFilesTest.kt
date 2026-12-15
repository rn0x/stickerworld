package com.stickerworld.core.common.io

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AtomicFilesTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `writes content through a temporary file`() {
        val destination = File(temporaryFolder.root, "packs/pack-1/manifest.json")

        AtomicFiles.write(destination) { stream ->
            stream.write("{}".toByteArray())
        }

        assertArrayEquals("{}".toByteArray(), destination.readBytes())
        assertTrue(destination.parentFile?.isDirectory == true)
    }

    @Test
    fun `replaces an existing file atomically`() {
        val destination = File(temporaryFolder.root, "tray.png")
        destination.writeText("old")

        AtomicFiles.write(destination) { stream ->
            stream.write("new".toByteArray())
        }

        assertEquals("new", destination.readText())
    }

    @Test
    fun `a failing writer leaves the previous content untouched`() {
        val destination = File(temporaryFolder.root, "sticker.webp")
        destination.writeText("stable")

        assertThrows(IOException::class.java) {
            AtomicFiles.write(destination) { stream ->
                stream.write("partial".toByteArray())
                throw IOException("disk full")
            }
        }

        assertEquals("stable", destination.readText())
        val leftovers = temporaryFolder.root.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }
        assertTrue(leftovers.isEmpty())
    }

    @Test
    fun `missing parent directories are created`() {
        val destination = File(temporaryFolder.root, "a/b/c/file.txt")

        AtomicFiles.write(destination) { stream -> stream.write(1) }

        assertTrue(destination.exists())
        assertFalse(destination.isDirectory)
    }
}
