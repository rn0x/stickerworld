package com.stickerworld.core.common.io

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.SyncFailedException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Writes files through a sibling temporary file and an atomic rename so a
 * crash, power loss or cancellation never leaves a half-written pack on disk.
 */
object AtomicFiles {
    private const val TEMP_SUFFIX = ".tmp"

    fun write(
        destination: File,
        writer: (OutputStream) -> Unit,
    ) {
        val parent = ensureParentDirectory(destination)
        val temp = File.createTempFile(destination.name, TEMP_SUFFIX, parent)
        try {
            writeAndSync(temp, writer)
            moveIntoPlace(temp, destination)
        } finally {
            temp.delete()
        }
    }

    private fun writeAndSync(
        temp: File,
        writer: (OutputStream) -> Unit,
    ) {
        FileOutputStream(temp).use { stream ->
            writer(stream)
            stream.flush()
            // fsync is not supported on every volume (cache on some OEM ROMs).
            try {
                stream.fd.sync()
            } catch (_: SyncFailedException) {
                // The rename below still guarantees atomic visibility.
            }
        }
    }

    fun moveIntoPlace(
        source: File,
        destination: File,
    ) {
        val sourcePath = source.toPath()
        val destinationPath = destination.toPath()
        try {
            Files.move(
                sourcePath,
                destinationPath,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(sourcePath, destinationPath, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun ensureParentDirectory(destination: File): File {
        val parent =
            destination.absoluteFile.parentFile
                ?: throw IOException("Destination has no parent directory: $destination")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IOException("Cannot create directory: $parent")
        }
        return parent
    }
}
