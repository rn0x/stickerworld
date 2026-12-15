package com.stickerworld.feature.home

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stickerworld.core.ads.AdBreakRequests
import com.stickerworld.core.ads.AdPlacement
import com.stickerworld.core.model.AppResult
import com.stickerworld.domain.PackOrigin
import com.stickerworld.domain.PackRepository
import com.stickerworld.domain.PackText
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CreatePackUiState(
    val name: String = "",
    val author: String = "",
    val animated: Boolean = false,
    val busy: Boolean = false,
    val error: CreatePackError? = null,
    val createdPackId: String? = null,
)

sealed interface CreatePackError {
    data object InvalidText : CreatePackError

    data object CreateFailed : CreatePackError
}

@HiltViewModel
class CreatePackViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        @ApplicationContext context: Context,
        private val repository: PackRepository,
        private val adBreakRequests: AdBreakRequests,
    ) : ViewModel() {
        private val _state =
            MutableStateFlow(
                CreatePackUiState(
                    author = context.getString(R.string.create_pack_default_author),
                    animated = savedStateHandle[ANIMATED_ARG] ?: false,
                ),
            )
        val state: StateFlow<CreatePackUiState> = _state.asStateFlow()

        fun updateName(value: String) {
            _state.update { it.copy(name = value, error = null) }
        }

        fun updateAuthor(value: String) {
            _state.update { it.copy(author = value, error = null) }
        }

        fun create() {
            val snapshot = _state.value
            if (snapshot.busy) return
            if (!PackText.isValidName(snapshot.name) || !PackText.isValidAuthor(snapshot.author)) {
                _state.update { it.copy(error = CreatePackError.InvalidText) }
                return
            }
            viewModelScope.launch {
                _state.update { it.copy(busy = true, error = null) }
                val result =
                    repository.createPack(
                        name = snapshot.name,
                        publisher = snapshot.author,
                        origin = PackOrigin.CREATED,
                        animated = snapshot.animated,
                    )
                when (result) {
                    is AppResult.Success -> _state.update { it.copy(busy = false, createdPackId = result.value) }
                    is AppResult.Failure ->
                        _state.update { it.copy(busy = false, error = CreatePackError.CreateFailed) }
                }
                if (result is AppResult.Success) adBreakRequests.request(AdPlacement.CREATE_PACK)
            }
        }

        fun consumeCreatedPack() {
            _state.update { it.copy(createdPackId = null) }
        }

        private companion object {
            const val ANIMATED_ARG = "animated"
        }
    }
