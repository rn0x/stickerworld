package com.stickerworld.core.packformat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PackArchiveTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun stickerBytes(seed: Int): ByteArray = ByteArray(1_000) { ((it + seed) % 251).toByte() }

    private fun manifest(
        stickers: List<ManifestSticker>,
        version: Int = PACK_FORMAT_VERSION,
    ) = PackManifest(
        formatVersion = version,
        id = "pack-id",
        identifier = "stw_test1234",
        name = "Test pack",
        publisher = "Sticker World",
        animated = false,
        createdAt = "2026-12-12T00:00:00Z",
        appVersion = "1.0.0",
        tray = "icons/tray.png",
        stickers = stickers,
    )

    private fun sticker(
        index: Int,
        bytes: ByteArray? = null,
    ): Pair<ManifestSticker, PackFile> {
        val data = bytes ?: stickerBytes(index)
        val file = "stickers/%03d.webp".format(index)
        return ManifestSticker(
            file = file,
            emoji = listOf("ًںک€"),
            accessibility = "Smile",
            sound = null,
            sha256 = PackArchive.sha256(data),
            width = 512,
            height = 512,
            bytes = data.size.toLong(),
            durationMs = 0,
            frameCount = 1,
            minFrameDurationMs = 0,
        ) to PackFile(file, data)
    }

    private fun validArchive(): Pair<PackManifest, List<PackFile>> {
        val stickers = (1..3).map { sticker(it) }
        return manifest(stickers.map { it.first }) to (
            stickers.map { it.second } + PackFile("icons/tray.png", stickerBytes(99))
        )
    }

    private fun readFromBytes(bytes: ByteArray): PackReadResult {
        val file = File(temporaryFolder.root, "pack.stkpack")
        file.writeBytes(bytes)
        return PackArchive.read(file)
    }

    private fun writeArchive(
        manifest: PackManifest,
        files: List<PackFile>,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        PackArchive.write(output, manifest, files)
        return output.toByteArray()
    }

    @Test
    fun `a valid archive round trips`() {
        val (manifest, files) = validArchive()
        val result = readFromBytes(writeArchive(manifest, files))

        assertTrue(result.toString(), result is PackReadResult.Success)
        val success = result as PackReadResult.Success
        assertEquals("Test pack", success.manifest.name)
        assertEquals(3, success.manifest.stickers.size)
        assertTrue(success.files.containsKey("stickers/001.webp"))
    }

    @Test
    fun `written manifest keeps documented format fields explicit`() {
        val (manifest, files) = validArchive()
        val result = readFromBytes(writeArchive(manifest, files))
        assertTrue(result.toString(), result is PackReadResult.Success)
        val success = result as PackReadResult.Success
        val manifestJson = success.files.getValue("manifest.json").decodeToString()

        assertTrue(manifestJson, manifestJson.contains("\"format\":\"stickerworld.pack\""))
        assertTrue(manifestJson, manifestJson.contains("\"formatVersion\":1"))
        assertTrue(manifestJson, manifestJson.contains("\"frameCount\":1"))
        assertTrue(manifestJson, manifestJson.contains("\"durationMs\":0"))
    }

    @Test
    fun `preview archive name cleans separators and keeps the stkpack extension`() {
        assertEquals("Funny-pack-1.stkpack", PackArchive.previewArchiveName("Funny  pack -- 1"))
        assertEquals("Funny-pack.stkpack", PackArchive.previewArchiveName("Funny * pack"))
        assertEquals("stickers.stkpack", PackArchive.previewArchiveName("***"))
    }

    @Test
    fun `path traversal names are rejected`() {
        val (manifest, files) = validArchive()
        val malicious = files + PackFile("../evil.webp", stickerBytes(5))

        val result = readFromBytes(writeArchive(manifest, malicious))

        assertTrue(result.isInvalidWith(PackViolation.Code.ILLEGAL_NAME))
    }

    @Test
    fun `unsupported extensions are rejected`() {
        val (manifest, files) = validArchive()
        val malicious = files + PackFile("payload.exe", stickerBytes(5))

        val result = readFromBytes(writeArchive(manifest, malicious))

        assertTrue(result.isInvalidWith(PackViolation.Code.ILLEGAL_NAME))
    }

    @Test
    fun `duplicate names differing by case are rejected`() {
        val (manifest, files) = validArchive()
        val duplicate = files + PackFile("STICKERS/001.WEBP", stickerBytes(7))

        val result = readFromBytes(writeArchive(manifest, duplicate))

        assertTrue(result.isInvalidWith(PackViolation.Code.DUPLICATE_ENTRY))
    }

    @Test
    fun `checksum tampering is rejected`() {
        val (manifest, files) = validArchive()
        val tampered =
            files.map { file ->
                if (file.name.endsWith("001.webp")) file.copy(bytes = stickerBytes(123)) else file
            }

        val result = readFromBytes(writeArchive(manifest, tampered))

        assertTrue(result.toString(), result.isInvalidWith(PackViolation.Code.CHECKSUM_MISMATCH))
    }

    @Test
    fun `an unsupported format version is rejected`() {
        val (manifest, files) = validArchive()
        val result = readFromBytes(writeArchive(manifest.copy(formatVersion = 99), files))

        assertTrue(result.toString(), result.isInvalidWith(PackViolation.Code.UNSUPPORTED_VERSION))
    }

    @Test
    fun `entries above four megabytes are rejected`() {
        val (manifest, files) = validArchive()
        val huge = files + PackFile("stickers/huge.webp", ByteArray(5 * 1024 * 1024))
        val result = readFromBytes(writeArchive(manifest, huge))

        assertTrue(result.isInvalidWith(PackViolation.Code.ENTRY_TOO_LARGE))
    }

    @Test
    fun `missing checksum entry is rejected`() {
        val (manifest, files) = validArchive()
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toJsonBytes())
            zip.closeEntry()
            files.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name))
                zip.write(file.bytes)
                zip.closeEntry()
            }
        }

        val result = readFromBytes(output.toByteArray())

        assertTrue(result.toString(), result.isInvalidWith(PackViolation.Code.CHECKSUM_MISMATCH))
    }

    private fun PackReadResult.isInvalidWith(code: PackViolation.Code): Boolean =
        this is PackReadResult.Invalid && violations.any { it.code == code }
}
