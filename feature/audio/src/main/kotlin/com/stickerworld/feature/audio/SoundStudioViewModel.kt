package com.stickerworld.feature.audio

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stickerworld.core.ads.AdBreakRequests
import com.stickerworld.core.ads.AdPlacement
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.media.SoundStickerArtwork
import com.stickerworld.core.media.StickerSoundEncoder
import com.stickerworld.core.media.audio.PcmRecorder
import com.stickerworld.core.model.AppError
import com.stickerworld.core.model.AppResult
import com.stickerworld.core.model.SpecViolation
import com.stickerworld.core.nativecodec.WebpAnimationEncoder
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import com.stickerworld.domain.NewSticker
import com.stickerworld.domain.PackRepository
import com.stickerworld.domain.PackSummary
import com.stickerworld.domain.PackText
import com.stickerworld.domain.SoundImporter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SoundStudioUiState(
    val packs: List<PackSummary> = emptyList(),
    val selectedPackId: String? = null,
    val newPackName: String = "",
    val newPackPublisher: String = "",
    val soundBytes: ByteArray? = null,
    val soundDurationMs: Long = 0,
    val recording: Boolean = false,
    val recordingMs: Long = 0,
    val amplitude: Float = 0f,
    val busy: Boolean = false,
    val message: SoundStudioMessage? = null,
    val savedPackId: String? = null,
)

sealed interface SoundStudioMessage {
    data object RecordFailed : SoundStudioMessage

    data object RecordingEmpty : SoundStudioMessage

    data object SoundEncodeFailed : SoundStudioMessage

    data object SoundImportFailed : SoundStudioMessage

    data object ArtworkFailed : SoundStudioMessage

    data object SaveFailed : SoundStudioMessage

    data object PackFull : SoundStudioMessage

    data object MixedStickerTypes : SoundStudioMessage

    data object MicrophoneDenied : SoundStudioMessage
}

@HiltViewModel
class SoundStudioViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        @ApplicationContext private val context: Context,
        private val repository: PackRepository,
        private val soundImporter: SoundImporter,
        private val adBreakRequests: AdBreakRequests,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val lockedPackId: String? = savedStateHandle[PACK_ID_ARG]
        val autoRecord: Boolean = savedStateHandle[AUTO_RECORD_ARG] ?: false
        private val _state = MutableStateFlow(SoundStudioUiState())
        val state: StateFlow<SoundStudioUiState> = _state.asStateFlow()

        private var recorder: PcmRecorder? = null
        private var recordingJob: Job? = null
        private var selectionExplicit = false

        init {
            viewModelScope.launch {
                repository.observePacks().collect { packs ->
                    _state.update { current ->
                        val animated = packs.filter { it.animated }
                        val selection =
                            when {
                                lockedPackId != null && animated.any { it.id == lockedPackId } -> lockedPackId
                                current.selectedPackId != null &&
                                    animated.any { it.id == current.selectedPackId } -> current.selectedPackId
                                current.selectedPackId == null && !selectionExplicit ->
                                    animated.firstOrNull()?.id
                                else -> null
                            }
                        current.copy(packs = packs, selectedPackId = selection)
                    }
                }
            }
        }

        fun startRecording() {
            if (_state.value.recording) return
            val newRecorder = PcmRecorder()
            if (!newRecorder.start()) {
                _state.update { it.copy(message = SoundStudioMessage.RecordFailed) }
                return
            }
            recorder = newRecorder
            _state.update {
                it.copy(recording = true, recordingMs = 0, amplitude = 0f, soundBytes = null, soundDurationMs = 0)
            }
            recordingJob =
                viewModelScope.launch {
                    while (isActive) {
                        val elapsed = newRecorder.elapsedMs()
                        _state.update { current ->
                            current.copy(recordingMs = elapsed, amplitude = newRecorder.amplitude())
                        }
                        if (elapsed >= MAX_DURATION_MS) {
                            stopRecording()
                            break
                        }
                        delay(RECORDING_POLL_MS)
                    }
                }
        }

        fun stopRecording() {
            val active = recorder ?: return
            recorder = null
            recordingJob?.cancel()
            recordingJob = null
            _state.update { it.copy(recording = false) }

            val pcm = active.stop()
            if (pcm.isEmpty()) {
                _state.update { it.copy(message = SoundStudioMessage.RecordingEmpty) }
                return
            }

            viewModelScope.launch {
                val encoded = withContext(ioDispatcher) { StickerSoundEncoder.encode(pcm) }
                if (encoded == null) {
                    _state.update { it.copy(message = SoundStudioMessage.SoundEncodeFailed) }
                } else {
                    _state.update {
                        it.copy(
                            soundBytes = encoded,
                            soundDurationMs = pcm.size * 1_000L / SAMPLE_RATE,
                            message = null,
                        )
                    }
                }
            }
        }

        fun cancelRecording() {
            recorder?.cancel()
            recorder = null
            recordingJob?.cancel()
            recordingJob = null
            _state.update { it.copy(recording = false, recordingMs = 0, amplitude = 0f) }
        }

        fun importSound(uri: String) {
            viewModelScope.launch {
                _state.update { it.copy(busy = true) }
                when (val result = soundImporter.import(uri, MAX_DURATION_MS)) {
                    is AppResult.Success ->
                        _state.update {
                            it.copy(
                                busy = false,
                                soundBytes = result.value.oggBytes,
                                soundDurationMs = result.value.durationMs,
                                message = null,
                            )
                        }
                    is AppResult.Failure ->
                        _state.update {
                            it.copy(busy = false, message = SoundStudioMessage.SoundImportFailed)
                        }
                }
            }
        }

        fun selectPack(packId: String?) {
            selectionExplicit = true
            _state.update { it.copy(selectedPackId = packId) }
        }

        fun updateNewPackName(value: String) {
            _state.update { it.copy(newPackName = value) }
        }

        fun updateNewPackPublisher(value: String) {
            _state.update { it.copy(newPackPublisher = value) }
        }

        @Suppress("LongMethod", "CyclomaticComplexMethod") // One save pipeline: artwork, pack resolution and DB insert.
        fun save() {
            val sound = _state.value.soundBytes ?: return
            if (_state.value.busy || _state.value.recording) return
            val snapshot = _state.value
            val name = PackText.clean(snapshot.newPackName.ifBlank { defaultPackName() })
            val author = PackText.clean(snapshot.newPackPublisher.ifBlank { defaultAuthor() })
            val selectedId = snapshot.selectedPackId
            if (selectedId == null && (!PackText.isValidName(name) || !PackText.isValidAuthor(author))) {
                _state.update { it.copy(message = SoundStudioMessage.SaveFailed) }
                return
            }

            viewModelScope.launch {
                _state.update { it.copy(busy = true, message = null) }

                var createdNewPack = false
                val target =
                    if (selectedId != null) {
                        val detail = repository.observePack(selectedId).first()
                        if (detail != null && !detail.animated) {
                            _state.update {
                                it.copy(busy = false, message = SoundStudioMessage.MixedStickerTypes)
                            }
                            return@launch
                        }
                        TargetPack(
                            id = selectedId,
                            name = detail?.name ?: defaultPackName(),
                            author = detail?.publisher ?: defaultAuthor(),
                        )
                    } else {
                        when (val created = repository.createPack(name, author, animated = true)) {
                            is AppResult.Success -> {
                                createdNewPack = true
                                TargetPack(id = created.value, name = name, author = author)
                            }
                            is AppResult.Failure -> {
                                _state.update {
                                    it.copy(busy = false, message = SoundStudioMessage.SaveFailed)
                                }
                                return@launch
                            }
                        }
                    }

                val artwork =
                    withContext(ioDispatcher) {
                        encodeArtwork(
                            title = target.name,
                            author = target.author,
                            brand = context.getString(R.string.sound_artwork_brand),
                        )
                    }
                if (artwork == null) {
                    _state.update { it.copy(busy = false, message = SoundStudioMessage.ArtworkFailed) }
                    return@launch
                }

                val sticker =
                    NewSticker(
                        webpBytes = artwork,
                        soundOggBytes = sound,
                        width = STICKER_SIZE,
                        height = STICKER_SIZE,
                        durationMs =
                            (SoundStickerArtwork.FRAME_COUNT * SoundStickerArtwork.FRAME_DURATION_MS).toLong(),
                        frameCount = SoundStickerArtwork.FRAME_COUNT,
                        emojis = DEFAULT_EMOJIS,
                        accessibilityText = context.getString(R.string.sound_accessibility),
                    )
                when (val result = repository.addSticker(target.id, sticker)) {
                    is AppResult.Success -> {
                        _state.update {
                            it.copy(busy = false, savedPackId = result.value.packId)
                        }
                        if (createdNewPack) adBreakRequests.recordDeferred(AdPlacement.CREATE_PACK)
                        adBreakRequests.recordDeferred(AdPlacement.STICKER_SAVE)
                    }
                    is AppResult.Failure -> {
                        val message =
                            when (val error = result.error) {
                                is AppError.Spec ->
                                    when (error.violations.firstOrNull()?.code) {
                                        SpecViolation.Code.PACK_TOO_LARGE -> SoundStudioMessage.PackFull
                                        SpecViolation.Code.MIXED_STICKER_TYPES ->
                                            SoundStudioMessage.MixedStickerTypes
                                        else -> SoundStudioMessage.SaveFailed
                                    }
                                else -> SoundStudioMessage.SaveFailed
                            }
                        _state.update { it.copy(busy = false, message = message) }
                    }
                }
            }
        }

        fun reportPermissionDenied() {
            _state.update { it.copy(message = SoundStudioMessage.MicrophoneDenied) }
        }

        fun consumeMessage() {
            _state.update { it.copy(message = null) }
        }

        fun consumeSavedPack() {
            _state.update { it.copy(savedPackId = null) }
        }

        private fun defaultPackName(): String = context.getString(R.string.sound_default_pack_name)

        private fun defaultAuthor(): String = context.getString(R.string.sound_default_pack_author)

        private fun encodeArtwork(
            title: String,
            author: String,
            brand: String,
        ): ByteArray? {
            val encoder =
                WebpAnimationEncoder.create(
                    width = STICKER_SIZE,
                    height = STICKER_SIZE,
                    minimizeSize = true,
                    quality = 82,
                    method = 4,
                ) ?: return null
            encoder.use { animation ->
                repeat(SoundStickerArtwork.FRAME_COUNT) { index ->
                    val phase = index * TWO_PI / SoundStickerArtwork.FRAME_COUNT
                    val frame =
                        SoundStickerArtwork.renderFrame(
                            title = title,
                            author = author,
                            brand = brand,
                            phase = phase,
                        )
                    try {
                        if (!animation.addFrame(frame, index * SoundStickerArtwork.FRAME_DURATION_MS)) {
                            return null
                        }
                    } finally {
                        frame.recycle()
                    }
                }
                return animation
                    .assemble()
                    ?.takeIf { it.size <= WhatsAppStickerSpec.ANIMATED_MAX_BYTES }
            }
        }

        private data class TargetPack(
            val id: String,
            val name: String,
            val author: String,
        )

        private companion object {
            const val PACK_ID_ARG = "packId"
            const val AUTO_RECORD_ARG = "record"
            const val SAMPLE_RATE = 48_000
            const val MAX_DURATION_MS = 9_800
            const val RECORDING_POLL_MS = 80L
            const val STICKER_SIZE = 512
            const val DEFAULT_EMOJIS = "🔊"
            const val TWO_PI = (Math.PI * 2).toFloat()
        }
    }
