package com.stickerworld.core.packformat

import com.stickerworld.core.stickerspec.PackCheck
import com.stickerworld.core.stickerspec.StickerCheck
import com.stickerworld.core.stickerspec.StickerSpecValidator
import com.stickerworld.core.stickerspec.TrayCheck
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class PackFile(
    val name: String,
    val bytes: ByteArray,
)

data class PackViolation(
    val code: Code,
    val detail: String = "",
) {
    enum class Code {
        ARCHIVE_TOO_LARGE,
        TOO_MANY_ENTRIES,
        ENTRY_TOO_LARGE,
        TOTAL_TOO_LARGE,
        SUSPICIOUS_COMPRESSION,
        ILLEGAL_NAME,
        DUPLICATE_ENTRY,
        ENCRYPTED_ENTRY,
        MISSING_MANIFEST,
        MALFORMED_MANIFEST,
        WRONG_FORMAT,
        UNSUPPORTED_VERSION,
        MISSING_FILE,
        CHECKSUM_MISMATCH,
        SPEC_VIOLATION,
    }
}

sealed interface PackReadResult {
    data class Success(
        val manifest: PackManifest,
        val files: Map<String, ByteArray>,
    ) : PackReadResult

    data class Invalid(val violations: List<PackViolation>) : PackReadResult
}

/**
 * Reads and writes `.stkpack` archives. The reader treats every byte as hostile:
 * bounded entry sizes, normalized names, duplicate detection, checksums and a
 * manifest schema check happen before any caller touches the content.
 */
object PackArchive {
    const val MAX_ARCHIVE_BYTES = 64L * 1024 * 1024
    const val MAX_ENTRY_BYTES = 4L * 1024 * 1024
    const val MAX_TOTAL_BYTES = 128L * 1024 * 1024
    const val MAX_ENTRIES = 200
    const val MAX_COMPRESSION_RATIO = 100
    const val MAX_NAME_LENGTH = 128

    private val allowedExtensions = setOf("webp", "png", "opus", "m4a", "json", "txt", "sha256")
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = false
            // The documented manifest schema keeps format/formatVersion and
            // sticker defaults explicit so other tools (library admin, validators)
            // can read every export without relying on Kotlin defaults.
            encodeDefaults = true
        }

    fun write(
        output: OutputStream,
        manifest: PackManifest,
        files: List<PackFile>,
    ) {
        val entries =
            buildList {
                add(PackFile(MANIFEST_NAME, json.encodeToString(PackManifest.serializer(), manifest).toByteArray()))
                addAll(files)
            }

        val checksums =
            entries
                .filter { it.name != CHECKSUMS_NAME }
                .sortedBy { it.name }
                .joinToString(separator = "\n") { file ->
                    "${sha256(file.bytes)}  ${file.name}"
                }

        ZipOutputStream(output).use { zip ->
            entries.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name))
                zip.write(file.bytes)
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry(CHECKSUMS_NAME))
            zip.write(checksums.toByteArray())
            zip.closeEntry()
        }
    }

    fun writeFile(
        destination: File,
        manifest: PackManifest,
        files: List<PackFile>,
    ) {
        destination.outputStream().use { stream -> write(stream, manifest, files) }
    }

    fun read(file: File): PackReadResult {
        if (file.length() > MAX_ARCHIVE_BYTES) {
            return invalid(PackViolation.Code.ARCHIVE_TOO_LARGE, "${file.length()} bytes")
        }

        val (entries, violations) = readEntries(file)
        if (violations.isNotEmpty()) return PackReadResult.Invalid(violations)

        val manifestBytes =
            entries[MANIFEST_NAME]
                ?: return invalid(PackViolation.Code.MISSING_MANIFEST)

        if (!verifyChecksums(entries)) {
            return invalid(PackViolation.Code.CHECKSUM_MISMATCH)
        }

        val manifest =
            decodeManifest(manifestBytes)
                ?: return invalid(PackViolation.Code.MALFORMED_MANIFEST)

        val manifestViolations = validateManifest(manifest, entries)
        return if (manifestViolations.isEmpty()) {
            PackReadResult.Success(manifest, entries)
        } else {
            PackReadResult.Invalid(manifestViolations)
        }
    }

    private fun readEntries(file: File): Pair<Map<String, ByteArray>, List<PackViolation>> =
        runCatching { collectEntries(file) }.getOrNull()
            ?: (emptyMap<String, ByteArray>() to listOf(PackViolation(PackViolation.Code.ENCRYPTED_ENTRY)))

    @Suppress("NestedBlockDepth", "LoopWithTooManyJumpStatements") // Entry validation is a flat list of guards.
    private fun collectEntries(file: File): Pair<Map<String, ByteArray>, List<PackViolation>> {
        val entries = mutableMapOf<String, ByteArray>()
        val violations = mutableListOf<PackViolation>()
        val seenNames = mutableSetOf<String>()

        ZipFile(file).use { zip ->
            val zipEntries = zip.entries().toList()
            if (zipEntries.size > MAX_ENTRIES) {
                return emptyMap<String, ByteArray>() to
                    listOf(
                        PackViolation(PackViolation.Code.TOO_MANY_ENTRIES, "${zipEntries.size}"),
                    )
            }

            var totalBytes = 0L
            for (entry in zipEntries) {
                if (entry.isDirectory) continue
                when (val outcome = readEntry(zip, entry, seenNames)) {
                    is EntryOutcome.Failed -> violations += outcome.violation
                    is EntryOutcome.Loaded -> {
                        totalBytes += outcome.bytes.size
                        if (totalBytes > MAX_TOTAL_BYTES) {
                            violations += PackViolation(PackViolation.Code.TOTAL_TOO_LARGE, "$totalBytes")
                            break
                        }
                        entries[outcome.name] = outcome.bytes
                    }
                }
            }
        }
        return entries to violations
    }

    private fun readEntry(
        zip: ZipFile,
        entry: ZipEntry,
        seenNames: MutableSet<String>,
    ): EntryOutcome {
        val name = entry.name
        if (!isAllowedName(name)) {
            return EntryOutcome.Failed(PackViolation(PackViolation.Code.ILLEGAL_NAME, name))
        }
        if (!seenNames.add(name.lowercase())) {
            return EntryOutcome.Failed(PackViolation(PackViolation.Code.DUPLICATE_ENTRY, name))
        }
        if (entry.size > MAX_ENTRY_BYTES) {
            return EntryOutcome.Failed(PackViolation(PackViolation.Code.ENTRY_TOO_LARGE, name))
        }
        if (entry.size > 64 * 1024 && entry.compressedSize > 0) {
            val ratio = entry.size / entry.compressedSize
            if (ratio > MAX_COMPRESSION_RATIO) {
                return EntryOutcome.Failed(PackViolation(PackViolation.Code.SUSPICIOUS_COMPRESSION, name))
            }
        }

        val bytes =
            zip.getInputStream(entry).use { stream ->
                readBounded(stream, MAX_ENTRY_BYTES.toInt())
            }
        if (bytes.size > MAX_ENTRY_BYTES) {
            return EntryOutcome.Failed(PackViolation(PackViolation.Code.ENTRY_TOO_LARGE, name))
        }
        return EntryOutcome.Loaded(name, bytes)
    }

    private sealed interface EntryOutcome {
        data class Loaded(val name: String, val bytes: ByteArray) : EntryOutcome

        data class Failed(val violation: PackViolation) : EntryOutcome
    }

    private fun validateManifest(
        manifest: PackManifest,
        entries: Map<String, ByteArray>,
    ): List<PackViolation> =
        buildList {
            if (manifest.format != PACK_FORMAT) {
                add(PackViolation(PackViolation.Code.WRONG_FORMAT, manifest.format))
            }
            if (manifest.formatVersion != PACK_FORMAT_VERSION) {
                add(PackViolation(PackViolation.Code.UNSUPPORTED_VERSION, "${manifest.formatVersion}"))
            }
            if (manifest.stickers.isEmpty()) {
                add(PackViolation(PackViolation.Code.MALFORMED_MANIFEST, "no stickers"))
            }
            if (!entries.containsKey(manifest.tray)) {
                add(PackViolation(PackViolation.Code.MISSING_FILE, manifest.tray))
            }

            manifest.stickers.forEach { sticker ->
                val bytes = entries[sticker.file]
                if (bytes == null) {
                    add(PackViolation(PackViolation.Code.MISSING_FILE, sticker.file))
                } else if (!hashedValueEquals(bytes, sticker.sha256)) {
                    add(PackViolation(PackViolation.Code.CHECKSUM_MISMATCH, sticker.file))
                }
                val sound = sticker.sound
                if (sound != null && !entries.containsKey(sound)) {
                    add(PackViolation(PackViolation.Code.MISSING_FILE, sound))
                }
            }

            val stickerChecks =
                manifest.stickers.map { sticker ->
                    StickerCheck(
                        fileName = sticker.file,
                        width = sticker.width,
                        height = sticker.height,
                        bytes = entries[sticker.file]?.size?.toLong() ?: sticker.bytes,
                        animated = manifest.animated,
                        durationMs = sticker.durationMs,
                        frameCount = sticker.frameCount,
                        minFrameDurationMs = sticker.minFrameDurationMs,
                        soundBytes = sticker.sound?.let { entries[it]?.size?.toLong() },
                        soundDurationMs = null,
                        emojiCount = sticker.emoji.size,
                        accessibilityLength = sticker.accessibility.length,
                    )
                }
            val packCheck =
                PackCheck(
                    name = manifest.name,
                    animated = manifest.animated,
                    tray =
                        TrayCheck(
                            width = 96,
                            height = 96,
                            bytes = entries[manifest.tray]?.size?.toLong() ?: 0,
                        ),
                    stickers = stickerChecks,
                )
            StickerSpecValidator.validate(packCheck).forEach { violation ->
                add(PackViolation(PackViolation.Code.SPEC_VIOLATION, violation.code.name))
            }
        }

    private fun verifyChecksums(entries: Map<String, ByteArray>): Boolean {
        val checksumBytes = entries[CHECKSUMS_NAME] ?: return false
        val expected = mutableMapOf<String, String>()
        for (line in checksumBytes.decodeToString().lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.trim().split(Regex("\\s+"), limit = 2)
            if (parts.size != 2) return false
            expected[parts[1]] = parts[0].lowercase()
        }

        val filesToCheck = entries.keys.filter { it != CHECKSUMS_NAME }
        if (expected.keys != filesToCheck.toSet()) return false
        for (name in filesToCheck) {
            val bytes = entries[name] ?: return false
            if (expected[name] != sha256(bytes)) return false
        }
        return true
    }

    private fun decodeManifest(bytes: ByteArray): PackManifest? =
        runCatching {
            json.decodeFromString(PackManifest.serializer(), bytes.decodeToString())
        }.getOrNull()

    private fun hashedValueEquals(
        bytes: ByteArray,
        expected: String,
    ): Boolean = sha256(bytes).equals(expected, ignoreCase = true)

    @Suppress("LoopWithTooManyJumpStatements") // Read until EOF or the byte cap, then stop.
    private fun readBounded(
        stream: InputStream,
        limit: Int,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        val chunk = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(chunk)
            if (read < 0) break
            total += read
            if (total > limit) {
                output.write(chunk, 0, read)
                break
            }
            output.write(chunk, 0, read)
        }
        return output.toByteArray()
    }

    private fun isAllowedName(name: String): Boolean {
        if (name.isEmpty() || name.length > MAX_NAME_LENGTH) return false
        if (name.startsWith('/') || name.contains('\\') || name.contains('\u0000')) return false
        if (name.contains(':')) return false
        val segments = name.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) return false
        val extension = name.substringAfterLast('.', "").lowercase()
        return extension in allowedExtensions
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString(separator = "") { byte -> "%02x".format(byte) }

    fun previewArchiveName(name: String): String {
        val sanitized =
            name
                .replace(Regex("[^A-Za-z0-9\\u0600-\\u06FF _-]"), "")
                .trim()
                .replace(Regex("[\\s_-]+"), "-")
                .trim('-')
                .take(64)
                .trim('-')
                .ifEmpty { "stickers" }
        return "$sanitized.$PACK_EXTENSION"
    }

    private fun invalid(
        code: PackViolation.Code,
        detail: String = "",
    ): PackReadResult = PackReadResult.Invalid(listOf(PackViolation(code, detail)))

    private const val MANIFEST_NAME = "manifest.json"
    private const val CHECKSUMS_NAME = "checksums.sha256"
}

fun PackManifest.toJsonBytes(): ByteArray = Json.encodeToString(PackManifest.serializer(), this).toByteArray()

fun ByteArray.toChecksum(): String = PackArchive.sha256(this)
