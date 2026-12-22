package com.stickerworld.feature.editor

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stickerworld.core.ads.AdBreakRequests
import com.stickerworld.core.ads.AdPlacement
import com.stickerworld.core.common.di.AppDispatcher
import com.stickerworld.core.common.di.Dispatcher
import com.stickerworld.core.media.StaticStickerEncoder
import com.stickerworld.core.media.StickerCompositor
import com.stickerworld.core.media.StickerSoundEncoder
import com.stickerworld.core.media.audio.PcmRecorder
import com.stickerworld.core.model.AppError
import com.stickerworld.core.model.AppResult
import com.stickerworld.core.model.SpecViolation
import com.stickerworld.core.model.StickerTransform
import com.stickerworld.core.model.TextLayer
import com.stickerworld.domain.AnimatedSource
import com.stickerworld.domain.AnimatedStickerBuilder
import com.stickerworld.domain.AnimatedTrim
import com.stickerworld.domain.NewSticker
import com.stickerworld.domain.PackRepository
import com.stickerworld.domain.PackSummary
import com.stickerworld.domain.SoundImporter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class EditorUiState(
    val packs: List<PackSummary> = emptyList(),
    val targetPack: PackSummary? = null,
    val soundBytes: ByteArray? = null,
    val soundDurationMs: Long = 0,
    val recording: Boolean = false,
    val recordingMs: Long = 0,
    val amplitude: Float = 0f,
    val emoji: String = "😀",
    val progress: Float? = null,
    val busy: Boolean = false,
    val message: EditorMessage? = null,
    val failure: AppError? = null,
    val savedPackId: String? = null,
)

sealed interface EditorMessage {
    data object RecordFailed : EditorMessage

    data object RecordingEmpty : EditorMessage

    data object SoundEncodeFailed : EditorMessage

    data object SoundImportFailed : EditorMessage

    data object EncodeFailed : EditorMessage

    data object SaveFailed : EditorMessage

    data object PackFull : EditorMessage

    data object MixedStickerTypes : EditorMessage

    data object MicrophoneDenied : EditorMessage

    data object ProcessingCancelled : EditorMessage

    data object WrongPackType : EditorMessage
}

@HiltViewModel
class EditorViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        @ApplicationContext private val context: Context,
        private val repository: PackRepository,
        private val soundImporter: SoundImporter,
        private val animatedStickerBuilder: AnimatedStickerBuilder,
        private val adBreakRequests: AdBreakRequests,
        @Dispatcher(AppDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        val imageUri: String =
            checkNotNull(savedStateHandle[IMAGE_URI_ARG]) {
                "Missing $IMAGE_URI_ARG navigation argument"
            }

        val mediaType: String = savedStateHandle[MEDIA_TYPE_ARG] ?: MEDIA_TYPE_IMAGE

        val initialPackId: String? = savedStateHandle[TARGET_PACK_ID_ARG]

        private val _state = MutableStateFlow(EditorUiState())
        val state: StateFlow<EditorUiState> = _state.asStateFlow()

        private var recorder: PcmRecorder? = null
        private var recordingJob: Job? = null
        private var animatedSaveJob: Job? = null

        @Volatile
        private var animatedSaveCancelled = false

        init {
            viewModelScope.launch {
                repository.observePacks().collect { packs ->
                    _state.update { current ->
                        current.copy(
                            packs = packs,
                            targetPack = packs.firstOrNull { it.id == initialPackId },
                        )
                    }
                }
            }
        }

        fun startRecording() {
            if (_state.value.recording) return
            val newRecorder = PcmRecorder()
            if (!newRecorder.start()) {
                _state.update { it.copy(message = EditorMessage.RecordFailed) }
                return
            }
            recorder = newRecorder
            _state.update { it.copy(recording = true, recordingMs = 0, amplitude = 0f) }
            recordingJob =
                viewModelScope.launch {
                    while (isActive) {
                        val elapsed = newRecorder.elapsedMs()
                        _state.update { current ->
                            current.copy(recordingMs = elapsed, amplitude = newRecorder.amplitude())
                        }
                        if (elapsed >= MAX_SOUND_DURATION_MS) {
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
                _state.update { it.copy(message = EditorMessage.RecordingEmpty) }
                return
            }

            viewModelScope.launch {
                val ogg = withContext(ioDispatcher) { StickerSoundEncoder.encode(pcm) }
                if (ogg == null) {
                    _state.update { it.copy(message = EditorMessage.SoundEncodeFailed) }
                } else {
                    _state.update {
                        it.copy(
                            soundBytes = ogg,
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
                when (val result = soundImporter.import(uri)) {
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
                            it.copy(
                                busy = false,
                                message = EditorMessage.SoundImportFailed,
                                failure = result.error,
                            )
                        }
                }
            }
        }

        fun clearSound() {
            _state.update { it.copy(soundBytes = null, soundDurationMs = 0) }
        }

        @Suppress("LongMethod")
        fun saveSticker(
            bitmap: Bitmap,
            transform: StickerTransform,
            layers: List<TextLayer>,
            packId: String?,
            newPackName: String,
            newPackPublisher: String,
        ) {
            if (_state.value.busy) return
            viewModelScope.launch {
                _state.update { it.copy(busy = true, message = null, failure = null) }
                val encoded =
                    withContext(ioDispatcher) {
                        val rendered =
                            StickerCompositor.render(
                                resources = context.resources,
                                source = bitmap,
                                transform = transform,
                                layers = layers,
                            )
                        try {
                            StaticStickerEncoder.encode(rendered)
                        } finally {
                            rendered.recycle()
                        }
                    }
                if (encoded == null) {
                    _state.update { it.copy(busy = false, message = EditorMessage.EncodeFailed) }
                    return@launch
                }

                val targetPackId =
                    if (packId != null) {
                        packId
                    } else {
                        when (val created = repository.createPack(newPackName, newPackPublisher)) {
                            is AppResult.Success -> created.value
                            is AppResult.Failure -> {
                                _state.update {
                                    it.copy(
                                        busy = false,
                                        progress = null,
                                        message = EditorMessage.SaveFailed,
                                        failure = created.error,
                                    )
                                }
                                return@launch
                            }
                        }
                    }

                val sticker =
                    NewSticker(
                        webpBytes = encoded,
                        soundOggBytes = null,
                        width = STICKER_SIZE,
                        height = STICKER_SIZE,
                        durationMs = 0,
                        frameCount = 1,
                        emojis = _state.value.emoji,
                        accessibilityText = DEFAULT_ACCESSIBILITY,
                    )

                when (val result = repository.addSticker(targetPackId, sticker)) {
                    is AppResult.Success -> {
                        _state.update {
                            it.copy(
                                busy = false,
                                progress = null,
                                savedPackId = result.value.packId,
                                message = null,
                            )
                        }
                        adBreakRequests.recordDeferred(AdPlacement.STICKER_SAVE)
                    }
                    is AppResult.Failure -> {
                        val message =
                            when (val error = result.error) {
                                is AppError.Spec ->
                                    when (error.violations.firstOrNull()?.code) {
                                        SpecViolation.Code.PACK_TOO_LARGE -> EditorMessage.PackFull
                                        SpecViolation.Code.MIXED_STICKER_TYPES -> EditorMessage.MixedStickerTypes
                                        else -> EditorMessage.SaveFailed
                                    }
                                else -> EditorMessage.SaveFailed
                            }
                        _state.update {
                            it.copy(busy = false, progress = null, message = message, failure = result.error)
                        }
                    }
                }
            }
        }

        fun consumeMessage() {
            _state.update { it.copy(message = null) }
        }

        fun selectEmoji(emoji: String) {
            _state.update { it.copy(emoji = emoji) }
        }

        @Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList")
        fun saveAnimatedSticker(
            uri: String,
            source: AnimatedSource,
            transform: StickerTransform,
            trim: AnimatedTrim,
            layers: List<TextLayer>,
            packId: String?,
            newPackName: String,
            newPackPublisher: String,
        ) {
            if (_state.value.busy) return
            animatedSaveCancelled = false
            animatedSaveJob =
                viewModelScope.launch {
                    try {
                        _state.update { it.copy(busy = true, progress = 0f, message = null, failure = null) }
                        val built =
                            when (
                                val result =
                                    animatedStickerBuilder.build(
                                        uri = uri,
                                        source = source,
                                        transform = transform,
                                        trim = trim,
                                        layers = layers,
                                    ) { progress ->
                                        if (animatedSaveCancelled) {
                                            throw CancellationException("Sticker encoding cancelled")
                                        }
                                        _state.update { it.copy(progress = progress) }
                                    }
                            ) {
                                is AppResult.Success -> result.value
                                is AppResult.Failure -> {
                                    _state.update {
                                        it.copy(
                                            busy = false,
                                            progress = null,
                                            message =
                                                if (animatedSaveCancelled) {
                                                    it.message
                                                } else {
                                                    EditorMessage.EncodeFailed
                                                },
                                            failure = if (animatedSaveCancelled) null else result.error,
                                        )
                                    }
                                    return@launch
                                }
                            }

                        val targetPackId =
                            if (animatedSaveCancelled) {
                                return@launch
                            } else if (packId != null) {
                                packId
                            } else {
                                when (
                                    val created =
                                        repository.createPack(
                                            name = newPackName,
                                            publisher = newPackPublisher,
                                            animated = true,
                                        )
                                ) {
                                    is AppResult.Success -> created.value
                                    is AppResult.Failure -> {
                                        _state.update {
                                            it.copy(
                                                busy = false,
                                                progress = null,
                                                message = EditorMessage.SaveFailed,
                                                failure = created.error,
                                            )
                                        }
                                        return@launch
                                    }
                                }
                            }

                        if (animatedSaveCancelled) return@launch
                        val autoSound =
                            if (source == AnimatedSource.VIDEO) {
                                val soundBudget =
                                    built.durationMs
                                        .toInt()
                                        .coerceIn(MIN_SOUND_BUDGET_MS, SAFE_SOUND_DURATION_MS)
                                when (val imported = soundImporter.import(uri, soundBudget)) {
                                    is AppResult.Success -> imported.value.oggBytes
                                    is AppResult.Failure -> null
                                }
                            } else {
                                null
                            }

                        val sticker =
                            NewSticker(
                                webpBytes = built.webpBytes,
                                soundOggBytes = autoSound,
                                width = STICKER_SIZE,
                                height = STICKER_SIZE,
                                durationMs = built.durationMs,
                                frameCount = built.frameCount,
                                emojis = _state.value.emoji,
                                accessibilityText = DEFAULT_ACCESSIBILITY,
                            )

                        when (val result = repository.addSticker(targetPackId, sticker)) {
                            is AppResult.Success -> {
                                _state.update {
                                    it.copy(
                                        busy = false,
                                        progress = null,
                                        savedPackId = result.value.packId,
                                        message = null,
                                    )
                                }
                                adBreakRequests.recordDeferred(AdPlacement.STICKER_SAVE)
                            }
                            is AppResult.Failure -> {
                                val message =
                                    when (val error = result.error) {
                                        is AppError.Spec ->
                                            when (error.violations.firstOrNull()?.code) {
                                                SpecViolation.Code.PACK_TOO_LARGE -> EditorMessage.PackFull
                                                SpecViolation.Code.MIXED_STICKER_TYPES ->
                                                    EditorMessage.MixedStickerTypes
                                                else -> EditorMessage.SaveFailed
                                            }
                                        else -> EditorMessage.SaveFailed
                                    }
                                _state.update {
                                    it.copy(
                                        busy = false,
                                        progress = null,
                                        message = message,
                                        failure = result.error,
                                    )
                                }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        _state.update { it.copy(busy = false, progress = null) }
                        throw cancelled
                    } finally {
                        animatedSaveJob = null
                        animatedSaveCancelled = false
                    }
                }
        }

        fun cancelAnimatedSave() {
            if (!_state.value.busy) return
            animatedSaveCancelled = true
            animatedSaveJob?.cancel()
            _state.update {
                it.copy(
                    busy = false,
                    progress = null,
                    message = EditorMessage.ProcessingCancelled,
                )
            }
        }

        fun reportPermissionDenied() {
            _state.update { it.copy(message = EditorMessage.MicrophoneDenied) }
        }

        fun consumeSavedPack() {
            _state.update { it.copy(savedPackId = null) }
        }

        companion object {
            const val IMAGE_URI_ARG = "imageUri"
            const val MEDIA_TYPE_ARG = "mediaType"
            const val TARGET_PACK_ID_ARG = "targetPackId"
            const val MEDIA_TYPE_IMAGE = "image"
            const val MEDIA_TYPE_VIDEO = "video"
            const val MEDIA_TYPE_GIF = "gif"
            const val STICKER_SIZE = 512
            const val SAMPLE_RATE = 48_000
            const val MAX_SOUND_DURATION_MS = 10_000L
            private const val MIN_SOUND_BUDGET_MS = 500
            private const val SAFE_SOUND_DURATION_MS = 9_800
            const val DEFAULT_EMOJIS = "😀"
            const val DEFAULT_ACCESSIBILITY = "Sticker"
            private const val RECORDING_POLL_MS = 80L
        }
    }
