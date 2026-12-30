package com.joretro.camera.ui

import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.joretro.camera.filter.AspectRatioMode
import com.joretro.camera.filter.GameBoyPalette
import com.joretro.camera.filter.RetroFilterConfig
import com.joretro.camera.filter.RetroFilterMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RetroUiState(
    val filterConfig: RetroFilterConfig = RetroFilterConfig(),
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val torchEnabled: Boolean = false,
    val hasFlash: Boolean = false,
    val audioEnabled: Boolean = true,
    val isRecording: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val lastCapturedUri: Uri? = null,
    val lastCapturedIsVideo: Boolean = false,
    val statusBanner: String? = null
)

class CameraViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(RetroUiState())
    val uiState: StateFlow<RetroUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null

    fun selectMode(mode: RetroFilterMode) {
        _uiState.update { state ->
            state.copy(filterConfig = state.filterConfig.copy(mode = mode))
        }
    }

    fun setIntensity(intensity: Float) {
        _uiState.update { state ->
            state.copy(filterConfig = state.filterConfig.copy(intensity = intensity.coerceIn(0f, 1f)))
        }
    }

    fun toggleVhsTimestamp() {
        _uiState.update { state ->
            val current = state.filterConfig.vhsTimestampEnabled
            state.copy(filterConfig = state.filterConfig.copy(vhsTimestampEnabled = !current))
        }
    }

    fun cycleVhsYear() {
        _uiState.update { state ->
            val nextYear = when (state.filterConfig.vhsRetroYear) {
                1996 -> 1999
                1999 -> null // Live current year
                else -> 1996
            }
            state.copy(filterConfig = state.filterConfig.copy(vhsRetroYear = nextYear))
        }
    }

    fun selectGameBoyPalette(palette: GameBoyPalette) {
        _uiState.update { state ->
            state.copy(filterConfig = state.filterConfig.copy(gameBoyPalette = palette))
        }
    }

    fun toggleAspectRatio() {
        _uiState.update { state ->
            val next = if (state.filterConfig.aspectRatioMode == AspectRatioMode.RATIO_4_3) {
                AspectRatioMode.RATIO_16_9
            } else {
                AspectRatioMode.RATIO_4_3
            }
            state.copy(filterConfig = state.filterConfig.copy(aspectRatioMode = next))
        }
    }

    fun toggleLensFacing() {
        _uiState.update { state ->
            val next = if (state.lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            state.copy(lensFacing = next, torchEnabled = false)
        }
    }

    fun toggleTorch() {
        _uiState.update { state ->
            if (!state.hasFlash) state else state.copy(torchEnabled = !state.torchEnabled)
        }
    }

    fun setHasFlash(hasFlash: Boolean) {
        _uiState.update { it.copy(hasFlash = hasFlash) }
    }

    fun toggleAudio() {
        _uiState.update { it.copy(audioEnabled = !it.audioEnabled) }
    }

    fun onRecordingStarted() {
        val start = System.currentTimeMillis()
        _uiState.update { it.copy(isRecording = true, recordingElapsedMs = 0L, statusBanner = null) }
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                _uiState.update { it.copy(recordingElapsedMs = System.currentTimeMillis() - start) }
                delay(250L)
            }
        }
    }

    fun onRecordingStopped(uri: Uri?, error: Throwable?) {
        timerJob?.cancel()
        timerJob = null
        _uiState.update { state ->
            state.copy(
                isRecording = false,
                recordingElapsedMs = 0L,
                lastCapturedUri = uri ?: state.lastCapturedUri,
                lastCapturedIsVideo = if (uri != null) true else state.lastCapturedIsVideo,
                statusBanner = if (error != null) "Recording failed: ${error.localizedMessage}" else "Saved VHS tape to Movies/JoRetro"
            )
        }
    }

    fun onPhotoSaved(uri: Uri) {
        _uiState.update {
            it.copy(
                lastCapturedUri = uri,
                lastCapturedIsVideo = false,
                statusBanner = "Saved frame to Pictures/JoRetro"
            )
        }
    }

    fun onCaptureError(error: Throwable) {
        _uiState.update {
            it.copy(statusBanner = "Capture error: ${error.localizedMessage}")
        }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }
}
