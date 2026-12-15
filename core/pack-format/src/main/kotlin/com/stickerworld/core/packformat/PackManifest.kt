package com.stickerworld.core.packformat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val PACK_FORMAT = "stickerworld.pack"
const val PACK_FORMAT_VERSION = 1
const val PACK_MIME_TYPE = "application/vnd.stickerworld.pack+zip"
const val PACK_EXTENSION = "stkpack"

@Serializable
data class PackManifest(
    val format: String = PACK_FORMAT,
    val formatVersion: Int = PACK_FORMAT_VERSION,
    val id: String,
    val identifier: String,
    val name: String,
    val publisher: String,
    val animated: Boolean,
    val createdAt: String,
    val appVersion: String,
    val tray: String,
    val stickers: List<ManifestSticker>,
    val links: ManifestLinks = ManifestLinks(),
)

@Serializable
data class ManifestSticker(
    @SerialName("file") val file: String,
    val emoji: List<String> = emptyList(),
    val accessibility: String = "",
    val sound: String? = null,
    val sha256: String,
    val width: Int,
    val height: Int,
    val bytes: Long,
    val durationMs: Long = 0,
    val frameCount: Int = 1,
    val minFrameDurationMs: Long = 0,
)

@Serializable
data class ManifestLinks(
    val publisherEmail: String = "",
    val privacy: String = "",
    val license: String = "",
)
