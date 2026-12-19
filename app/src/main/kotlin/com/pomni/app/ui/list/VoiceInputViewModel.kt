package com.pomni.app.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pomni.app.speech.SpeechLanguage
import com.pomni.app.speech.SpeechRecognitionException
import com.pomni.app.speech.SpeechToText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VoiceInputUiState(
    val isRecognizing: Boolean = false,
    val resultText: String? = null,
    val hasError: Boolean = false,
    val errorCode: Int? = null,
)

class VoiceInputViewModel(private val speechToText: SpeechToText) : ViewModel() {

    private val _uiState = MutableStateFlow(VoiceInputUiState())
    val uiState: StateFlow<VoiceInputUiState> = _uiState.asStateFlow()

    private var offlineModelsRequested = false
    private var recognizeJob: Job? = null

    fun recognize(languages: List<SpeechLanguage> = SpeechLanguage.entries) {
        if (_uiState.value.isRecognizing) return
        _uiState.update { it.copy(isRecognizing = true) }
        recognizeJob = viewModelScope.launch {
            try {
                speechToText.recognize(languages).fold(
                    onSuccess = { text ->
                        val trimmed = text.trim()
                        if (trimmed.isEmpty()) {
                            _uiState.update {
                                it.copy(
                                    isRecognizing = false,
                                    resultText = null,
                                    hasError = true,
                                    errorCode = null,
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    isRecognizing = false,
                                    resultText = trimmed,
                                    hasError = false,
                                    errorCode = null,
                                )
                            }
                        }
                    },
                    onFailure = { error ->
                        if (error is CancellationException) throw error
                        _uiState.update {
                            it.copy(
                                isRecognizing = false,
                                resultText = null,
                                hasError = true,
                                errorCode = (error as? SpeechRecognitionException)?.code,
                            )
                        }
                    },
                )
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isRecognizing = false, resultText = null) }
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isRecognizing = false,
                        resultText = null,
                        hasError = true,
                        errorCode = null,
                    )
                }
            } finally {
                _uiState.update { it.copy(isRecognizing = false) }
            }
        }
    }

    fun cancelRecognition() {
        recognizeJob?.cancel()
        recognizeJob = null
        _uiState.update {
            it.copy(
                isRecognizing = false,
                resultText = null,
                hasError = false,
                errorCode = null,
            )
        }
    }

    fun consumeResult() {
        _uiState.update { it.copy(resultText = null) }
    }

    fun consumeError() {
        _uiState.update { it.copy(hasError = false, errorCode = null) }
    }

    fun prepareOfflineModels() {
        if (offlineModelsRequested) return
        offlineModelsRequested = true
        viewModelScope.launch {
            for (language in SpeechLanguage.entries) {
                try {
                    speechToText.ensureOfflineModel(language)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Модель недоступна/не поддерживается — обычное распознавание всё равно попробует сервис.
                }
            }
        }
    }
}
