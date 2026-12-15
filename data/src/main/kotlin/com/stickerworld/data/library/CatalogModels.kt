package com.stickerworld.data.library

import com.stickerworld.domain.PackCategory
import com.stickerworld.domain.RemotePack
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class CatalogDto(
    val schema: Int,
    val updatedAt: String = "",
    val categories: List<String> = emptyList(),
    val packs: List<CatalogPackDto> = emptyList(),
)

@Serializable
internal data class CatalogPackDto(
    val id: String,
    val version: Int,
    val name: String,
    val publisher: String = "",
    val category: String? = null,
    val animated: Boolean = false,
    val hasSound: Boolean = false,
    val stickerCount: Int,
    val bytes: Long,
    val cover: String,
    val file: String,
    val sha256: String,
)

object CatalogParser {
    const val MAX_CATALOG_BYTES = 2 * 1024 * 1024
    const val MAX_PACKS = 2000
    private const val MAX_PACK_BYTES = 64L * 1024 * 1024
    private val idPattern = Regex("^[a-z0-9][a-z0-9_-]{1,63}$")
    private val shaPattern = Regex("^[0-9a-f]{64}$")
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = false
        }

    /** Returns null when the catalog is malformed or unsafe to display. */
    fun parse(
        raw: ByteArray,
        baseUrl: String,
    ): List<RemotePack>? {
        if (raw.isEmpty() || raw.size > MAX_CATALOG_BYTES) return null
        val dto =
            runCatching { json.decodeFromString(CatalogDto.serializer(), raw.decodeToString()) }
                .getOrNull() ?: return null
        if (dto.schema != 1 || dto.packs.size > MAX_PACKS) return null
        val base = baseUrl.trimEnd('/')
        val seen = mutableSetOf<String>()
        val packs = mutableListOf<RemotePack>()
        for (pack in dto.packs) {
            if (!idPattern.matches(pack.id) || !seen.add(pack.id)) return null
            if (pack.version < 1) return null
            if (pack.name.isBlank() || pack.name.length > 128) return null
            if (pack.publisher.length > 128) return null
            if (pack.stickerCount !in 3..30) return null
            if (pack.bytes !in 1..MAX_PACK_BYTES) return null
            if (!shaPattern.matches(pack.sha256)) return null
            if (!isSafeRelativePath(pack.cover) || !isSafeRelativePath(pack.file)) return null
            val category = pack.category?.let { name -> PackCategory.entries.firstOrNull { it.name == name } }
            packs +=
                RemotePack(
                    id = pack.id,
                    version = pack.version,
                    name = pack.name.trim(),
                    publisher = pack.publisher.trim(),
                    category = category,
                    animated = pack.animated,
                    hasSound = pack.hasSound,
                    stickerCount = pack.stickerCount,
                    bytes = pack.bytes,
                    coverUrl = "$base/${pack.cover}?v=${pack.version}",
                    downloadUrl = "$base/${pack.file}?v=${pack.version}",
                    sha256 = pack.sha256,
                )
        }
        return packs
    }

    private fun isSafeRelativePath(path: String): Boolean {
        if (path.isEmpty() || path.length > 200) return false
        if (path.startsWith("/") || path.contains('\\') || path.contains("://")) return false
        if (path.contains('?') || path.contains('#') || path.contains('\u0000')) return false
        return path.split('/').none { it.isEmpty() || it == "." || it == ".." }
    }
}
