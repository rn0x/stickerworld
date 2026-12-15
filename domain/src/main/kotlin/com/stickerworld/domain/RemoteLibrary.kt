package com.stickerworld.domain

import com.stickerworld.core.model.AppResult
import kotlinx.coroutines.flow.StateFlow

data class RemotePack(
    val id: String,
    val version: Int,
    val name: String,
    val publisher: String,
    val category: PackCategory?,
    val animated: Boolean,
    val hasSound: Boolean,
    val stickerCount: Int,
    val bytes: Long,
    val coverUrl: String,
    val downloadUrl: String,
    val sha256: String,
)

sealed interface RemoteLibraryState {
    data object Checking : RemoteLibraryState

    /** [stale] means the shown metadata is cached while a refresh is in progress. */
    data class Online(
        val packs: List<RemotePack>,
        val stale: Boolean = false,
    ) : RemoteLibraryState

    /** Offline with cached packs when available, so metadata stays browsable. */
    data class Offline(val packs: List<RemotePack> = emptyList()) : RemoteLibraryState
}

enum class DownloadError {
    NETWORK,
    SERVER,
    CHECKSUM,
    ARCHIVE,
    STORAGE,
    UNKNOWN,
}

sealed interface RemoteDownloadState {
    data class Downloading(
        val bytesDone: Long,
        val totalBytes: Long,
        val bytesPerSecond: Long,
    ) : RemoteDownloadState {
        val progress: Float
            get() = if (totalBytes > 0) (bytesDone.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data class Paused(
        val bytesDone: Long,
        val totalBytes: Long,
    ) : RemoteDownloadState

    data class Verifying(val totalBytes: Long) : RemoteDownloadState

    data class Failed(
        val error: DownloadError,
        val bytesDone: Long = 0,
        val totalBytes: Long = 0,
    ) : RemoteDownloadState
}

data class InstalledRemotePack(
    val remoteId: String,
    val packId: String,
    val version: Int,
    val sha256: String,
)

interface RemoteLibraryRepository {
    val state: StateFlow<RemoteLibraryState>

    val downloads: StateFlow<Map<String, RemoteDownloadState>>

    val installs: StateFlow<Map<String, InstalledRemotePack>>

    /** Starts the periodic catalog refresh and connectivity observer. */
    fun start()

    /** Asks for an immediate catalog check; safe to call often. */
    fun refresh()

    fun download(pack: RemotePack)

    fun pauseDownload(remoteId: String)

    fun cancelDownload(remoteId: String)

    suspend fun uninstall(remoteId: String): AppResult<Unit>
}
