package com.impuls.app.ui.capture

import android.net.Uri
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

enum class CaptureOverlayMode {
    VOICE,
    TEXT_DUMP,
    PHOTO,
}

data class CaptureUiState(
    val mode: CaptureOverlayMode = CaptureOverlayMode.VOICE,
    val dumpText: String = "",
    val photoCaption: String = "",
    val selectedImagePath: String? = null,
    val errorMessage: String? = null,
    val launchedLocalVoiceOnce: Boolean = false,
    val pendingCameraFilePath: String? = null,
    val pendingSharedImageUri: Uri? = null,
)

class CaptureViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(CaptureUiState())
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

    fun handleIncomingIntent(
        modeExtra: String?,
        sharedText: String?,
        sharedImageUri: Uri?,
    ) {
        val nextMode = when {
            sharedImageUri != null -> CaptureOverlayMode.PHOTO
            !sharedText.isNullOrBlank() -> CaptureOverlayMode.TEXT_DUMP
            modeExtra == CaptureActivity.MODE_TEXT -> CaptureOverlayMode.TEXT_DUMP
            modeExtra == CaptureActivity.MODE_PHOTO -> CaptureOverlayMode.PHOTO
            else -> CaptureOverlayMode.VOICE
        }
        _uiState.update { state ->
            state.copy(
                mode = nextMode,
                dumpText = sharedText?.takeIf { it.isNotBlank() } ?: state.dumpText,
                pendingSharedImageUri = sharedImageUri ?: state.pendingSharedImageUri,
                errorMessage = null,
                launchedLocalVoiceOnce = if (nextMode == CaptureOverlayMode.VOICE && sharedImageUri == null && sharedText.isNullOrBlank()) {
                    false
                } else {
                    state.launchedLocalVoiceOnce
                },
            )
        }
    }

    fun selectMode(mode: CaptureOverlayMode) {
        _uiState.update { it.copy(mode = mode, errorMessage = null) }
    }

    fun updateDumpText(text: String) {
        _uiState.update { it.copy(dumpText = text) }
    }

    fun updatePhotoCaption(caption: String) {
        _uiState.update { it.copy(photoCaption = caption) }
    }

    fun setSelectedImagePath(path: String?) {
        val previous = _uiState.value.selectedImagePath
        if (previous != null && previous != path) {
            runCatching { File(previous).delete() }
        }
        _uiState.update { it.copy(selectedImagePath = path, errorMessage = null) }
    }

    fun consumeSharedImageUri() {
        _uiState.update { it.copy(pendingSharedImageUri = null) }
    }

    fun setPendingCameraFilePath(path: String?) {
        _uiState.update { it.copy(pendingCameraFilePath = path) }
    }

    fun setError(message: String?) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun markLocalVoiceLaunched() {
        _uiState.update { it.copy(launchedLocalVoiceOnce = true) }
    }

    fun discardUnsavedFiles() {
        val state = _uiState.value
        state.selectedImagePath?.let { path -> runCatching { File(path).delete() } }
        state.pendingCameraFilePath?.let { path -> runCatching { File(path).delete() } }
        _uiState.update { it.copy(selectedImagePath = null, pendingCameraFilePath = null) }
    }
}
