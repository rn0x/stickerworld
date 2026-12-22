package com.stickerworld.feature.packdetail

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stickerworld.core.ads.AdBreakRequests
import com.stickerworld.core.ads.AdPlacement
import com.stickerworld.core.model.AppError
import com.stickerworld.core.model.AppResult
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import com.stickerworld.core.whatsapp.AddTargetChoice
import com.stickerworld.core.whatsapp.WhatsAppGateway
import com.stickerworld.core.whatsapp.WhatsAppPack
import com.stickerworld.core.whatsapp.WhatsAppTarget
import com.stickerworld.core.whatsapp.WhitelistStatus
import com.stickerworld.core.whatsapp.chooseAddTarget
import com.stickerworld.domain.PackDetail
import com.stickerworld.domain.PackRepository
import com.stickerworld.domain.PackTransfer
import dagger.hilt.android.lifecycle.HiltViewModel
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

sealed interface PackEvent {
    data class NeedsMoreStickers(val missing: Int) : PackEvent

    data object WhatsAppMissing : PackEvent

    data class ChooseWhatsAppApp(val targets: List<WhatsAppTarget>) : PackEvent

    data object SentToWhatsApp : PackEvent

    data class Failed(val error: AppError? = null) : PackEvent

    data class ExportFailed(val error: AppError? = null) : PackEvent

    data class LaunchWhatsApp(val intent: Intent) : PackEvent

    data class ShareFile(val file: File) : PackEvent

    data class ExportReady(val file: File) : PackEvent

    data object Renamed : PackEvent

    data class RenameFailed(val error: AppError? = null) : PackEvent

    data object Deleted : PackEvent

    data class DeleteFailed(val error: AppError? = null) : PackEvent

    data object StickerDeleted : PackEvent

    data class StickerDeleteFailed(val error: AppError? = null) : PackEvent
}

@HiltViewModel
class PackDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: PackRepository,
        private val whatsAppGateway: WhatsAppGateway,
        private val packTransfer: PackTransfer,
        private val adBreakRequests: AdBreakRequests,
    ) : ViewModel() {
        private val packId: String =
            checkNotNull(savedStateHandle[PACK_ID_ARG]) {
                "Missing $PACK_ID_ARG navigation argument"
            }

        val pack: StateFlow<PackDetail?> =
            repository.observePack(packId)
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
                    initialValue = null,
                )

        private val _events = MutableSharedFlow<PackEvent>(extraBufferCapacity = 1)
        val events = _events.asSharedFlow()

        private val _whitelist = MutableStateFlow(WhitelistStatus.UNKNOWN)
        val whitelist: StateFlow<WhitelistStatus> = _whitelist.asStateFlow()

        private val _soundSupported = MutableStateFlow(true)
        val soundSupported: StateFlow<Boolean> = _soundSupported.asStateFlow()

        fun addToWhatsApp() {
            val detail = pack.value ?: return
            val count = detail.stickers.size
            if (count < WhatsAppStickerSpec.MIN_STICKERS) {
                _events.tryEmit(PackEvent.NeedsMoreStickers(WhatsAppStickerSpec.MIN_STICKERS - count))
                return
            }
            when (val choice = chooseAddTarget(whatsAppGateway.installedTargets())) {
                AddTargetChoice.NoneInstalled -> _events.tryEmit(PackEvent.WhatsAppMissing)
                is AddTargetChoice.Single -> addToWhatsApp(choice.target)
                is AddTargetChoice.Multiple -> _events.tryEmit(PackEvent.ChooseWhatsAppApp(choice.targets))
            }
        }

        fun addToWhatsApp(target: WhatsAppTarget) {
            val detail = pack.value ?: return
            val intent =
                whatsAppGateway.createAddIntent(
                    pack =
                        WhatsAppPack(
                            identifier = detail.identifier,
                            name = detail.name,
                            authority = whatsAppGateway.providerAuthority(),
                        ),
                    target = target,
                )
            if (intent == null) {
                _events.tryEmit(PackEvent.Failed())
                return
            }
            viewModelScope.launch {
                repository.markAddedToWhatsApp(packId, business = target == WhatsAppTarget.BUSINESS)
            }
            _events.tryEmit(PackEvent.LaunchWhatsApp(intent))
        }

        fun refreshWhitelist() {
            _soundSupported.value = whatsAppGateway.supportsSoundStickers()
            val detail = pack.value ?: return
            _whitelist.value =
                whatsAppGateway.checkWhitelist(
                    authority = whatsAppGateway.providerAuthority(),
                    identifier = detail.identifier,
                )
        }

        fun exportPack(appVersion: String) {
            if (isReadOnly()) return
            viewModelScope.launch {
                when (val result = packTransfer.export(packId, appVersion)) {
                    is AppResult.Success -> _events.tryEmit(PackEvent.ExportReady(result.value))
                    is AppResult.Failure -> _events.tryEmit(PackEvent.ExportFailed(result.error))
                }
            }
        }

        fun sharePack(appVersion: String) {
            if (isReadOnly()) return
            viewModelScope.launch {
                when (val result = packTransfer.export(packId, appVersion)) {
                    is AppResult.Success -> _events.tryEmit(PackEvent.ShareFile(result.value))
                    is AppResult.Failure -> _events.tryEmit(PackEvent.ExportFailed(result.error))
                }
            }
        }

        fun renamePack(
            name: String,
            publisher: String,
        ) {
            if (isReadOnly()) return
            viewModelScope.launch {
                when (val result = repository.renamePack(packId, name, publisher)) {
                    is AppResult.Success -> _events.tryEmit(PackEvent.Renamed)
                    is AppResult.Failure -> _events.tryEmit(PackEvent.RenameFailed(result.error))
                }
            }
        }

        fun deletePack() {
            val origin = pack.value?.origin ?: return
            if (origin == com.stickerworld.domain.PackOrigin.BUNDLED) return
            viewModelScope.launch {
                when (val result = repository.deletePack(packId)) {
                    is AppResult.Success -> _events.tryEmit(PackEvent.Deleted)
                    is AppResult.Failure -> _events.tryEmit(PackEvent.DeleteFailed(result.error))
                }
            }
        }

        fun deleteSticker(stickerId: String) {
            if (isReadOnly()) return
            viewModelScope.launch {
                when (val result = repository.deleteSticker(packId, stickerId)) {
                    is AppResult.Success -> _events.tryEmit(PackEvent.StickerDeleted)
                    is AppResult.Failure -> _events.tryEmit(PackEvent.StickerDeleteFailed(result.error))
                }
            }
        }

        /** Bundled packs ship with the app; only adding them to WhatsApp is allowed. */
        private fun isReadOnly(): Boolean = pack.value?.origin?.isReadOnly == true

        /** Called once the exported archive reached the user's storage. */
        fun onExportSaved() {
            adBreakRequests.request(AdPlacement.EXPORT)
        }

        /** Called when the share sheet closes, so the break never covers it. */
        fun onShareDone() {
            adBreakRequests.request(AdPlacement.SHARE)
        }

        /** Counted only after WhatsApp confirmed the pack, never on a bare intent. */
        fun onAddedToWhatsApp() {
            if (_whitelist.value == WhitelistStatus.WHITELISTED) {
                adBreakRequests.request(AdPlacement.ADD_TO_WHATSAPP)
            }
        }

        /** Releases a break deferred by an editor, where ads are forbidden. */
        fun onPackResumed() {
            adBreakRequests.releaseDeferred()
        }

        companion object {
            const val PACK_ID_ARG = "packId"
        }
    }
