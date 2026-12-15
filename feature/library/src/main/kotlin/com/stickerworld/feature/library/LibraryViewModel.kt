package com.stickerworld.feature.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stickerworld.core.ads.AdBreakRequests
import com.stickerworld.core.ads.AdPlacement
import com.stickerworld.core.model.AppResult
import com.stickerworld.domain.InstalledRemotePack
import com.stickerworld.domain.PackRepository
import com.stickerworld.domain.PackSummary
import com.stickerworld.domain.PackTransfer
import com.stickerworld.domain.RemoteDownloadState
import com.stickerworld.domain.RemoteLibraryRepository
import com.stickerworld.domain.RemoteLibraryState
import com.stickerworld.domain.RemotePack
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

sealed interface LibraryEvent {
    data class Imported(val packId: String) : LibraryEvent

    data object ImportFailed : LibraryEvent

    data class ImportedMany(
        val imported: Int,
        val failed: Int,
    ) : LibraryEvent

    data class ExportReady(val file: File) : LibraryEvent

    data object ExportEmpty : LibraryEvent

    data object ExportFailed : LibraryEvent
}

@HiltViewModel
class LibraryViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val repository: PackRepository,
        private val packTransfer: PackTransfer,
        private val adBreakRequests: AdBreakRequests,
        private val remoteLibrary: RemoteLibraryRepository,
    ) : ViewModel() {
        val packs: StateFlow<List<PackSummary>> =
            repository.observePacks()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
                    initialValue = emptyList(),
                )

        val remoteState: StateFlow<RemoteLibraryState> = remoteLibrary.state
        val downloads: StateFlow<Map<String, RemoteDownloadState>> = remoteLibrary.downloads
        val installs: StateFlow<Map<String, InstalledRemotePack>> = remoteLibrary.installs

        private val _importing = MutableStateFlow(false)
        val importing: StateFlow<Boolean> = _importing.asStateFlow()

        private val _exporting = MutableStateFlow(false)
        val exporting: StateFlow<Boolean> = _exporting.asStateFlow()

        private val _events = MutableSharedFlow<LibraryEvent>(extraBufferCapacity = 2)
        val events = _events.asSharedFlow()

        init {
            remoteLibrary.start()
            remoteLibrary.refresh()
        }

        fun refreshCatalog() {
            remoteLibrary.refresh()
        }

        fun downloadRemotePack(pack: RemotePack) {
            remoteLibrary.download(pack)
        }

        fun pauseRemoteDownload(remoteId: String) {
            remoteLibrary.pauseDownload(remoteId)
        }

        fun cancelRemoteDownload(remoteId: String) {
            remoteLibrary.cancelDownload(remoteId)
        }

        fun importPacks(uris: List<String>) {
            if (_importing.value || uris.isEmpty()) return
            viewModelScope.launch {
                _importing.value = true
                var imported = 0
                var failed = 0
                var firstPackId: String? = null
                for (uri in uris) {
                    when (val result = packTransfer.import(uri)) {
                        is AppResult.Success -> {
                            imported++
                            if (firstPackId == null) firstPackId = result.value.packId
                        }
                        is AppResult.Failure -> failed++
                    }
                }
                _importing.value = false
                if (imported > 0) adBreakRequests.request(AdPlacement.IMPORT)
                when {
                    uris.size == 1 && imported == 1 && firstPackId != null ->
                        _events.tryEmit(LibraryEvent.Imported(firstPackId))
                    uris.size == 1 && imported == 0 -> _events.tryEmit(LibraryEvent.ImportFailed)
                    else -> _events.tryEmit(LibraryEvent.ImportedMany(imported, failed))
                }
            }
        }

        fun exportPack(packId: String) {
            if (_exporting.value) return
            viewModelScope.launch {
                _exporting.value = true
                val pack = packs.value.firstOrNull { it.id == packId }
                if (pack == null || pack.stickerCount <= 0) {
                    _exporting.value = false
                    _events.tryEmit(LibraryEvent.ExportEmpty)
                    return@launch
                }
                val result = packTransfer.export(pack.id, appVersion())
                _exporting.value = false
                when (result) {
                    is AppResult.Success -> _events.tryEmit(LibraryEvent.ExportReady(result.value))
                    is AppResult.Failure -> _events.tryEmit(LibraryEvent.ExportFailed)
                }
            }
        }

        private fun appVersion(): String =
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrNull().orEmpty()

        /** Called once the archive actually reached the user's storage. */
        fun onExportSaved() {
            adBreakRequests.request(AdPlacement.EXPORT)
        }
    }
