package com.pomni.app.ui.list

import android.speech.SpeechRecognizer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pomni.app.speech.NetworkMonitor
import com.pomni.app.speech.OfflineDownloadResult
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
    val offlinePackagesRequired: Boolean = false,
)

class VoiceInputViewModel(
    private val speechToText: SpeechToText,
    private val networkMonitor: NetworkMonitor = NetworkMonitor { true },
) : ViewModel() {

    private val _uiState = MutableStateFlow(VoiceInputUiState())
    val uiState: StateFlow<VoiceInputUiState> = _uiState.asStateFlow()

    private var offlineModelsRequested = false
    private var recognizeJob: Job? = null

    fun recognize(languages: List<SpeechLanguage> = SpeechLanguage.entries) {
        if (_uiState.value.isRecognizing) return
        _uiState.update { it.copy(isRecognizing = true, offlinePackagesRequired = false) }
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
                                    offlinePackagesRequired = false,
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    isRecognizing = false,
                                    resultText = trimmed,
                                    hasError = false,
                                    errorCode = null,
                                    offlinePackagesRequired = false,
                                )
                            }
                        }
                    },
                    onFailure = { error ->
                        if (error is CancellationException) throw error
                        val code = (error as? SpeechRecognitionException)?.code
                        _uiState.update {
                            it.copy(
                                isRecognizing = false,
                                resultText = null,
                                hasError = true,
                                errorCode = code,
                                offlinePackagesRequired = isOfflinePackagesError(code),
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
                        offlinePackagesRequired = false,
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
                offlinePackagesRequired = false,
            )
        }
    }

    fun consumeResult() {
        _uiState.update { it.copy(resultText = null) }
    }

    fun consumeError() {
        _uiState.update {
            it.copy(hasError = false, errorCode = null, offlinePackagesRequired = false)
        }
    }

    fun isOnline(): Boolean = networkMonitor.isOnline()

    /**
     * Запускает скачивание офлайн-пакетов (RU и EN) и возвращает обобщённый итог для UI.
     * Вызывается после нажатия кнопки «Скачать пакеты» на сообщении об отсутствии интернета.
     */
    suspend fun downloadOfflineModels(
        languages: List<SpeechLanguage> = SpeechLanguage.entries,
    ): OfflineDownloadResult {
        var scheduled = false
        var failed = false
        var unsupported = false
        var available = 0
        for (language in languages) {
            val outcome = try {
                speechToText.downloadOfflineModel(language)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                OfflineDownloadResult.FAILED
            }
            when (outcome) {
                OfflineDownloadResult.SCHEDULED -> scheduled = true
                OfflineDownloadResult.FAILED -> failed = true
                OfflineDownloadResult.UNSUPPORTED -> unsupported = true
                OfflineDownloadResult.ALREADY_AVAILABLE -> available++
            }
        }
        return when {
            scheduled -> OfflineDownloadResult.SCHEDULED
            failed -> OfflineDownloadResult.FAILED
            available == languages.size && languages.isNotEmpty() -> OfflineDownloadResult.ALREADY_AVAILABLE
            unsupported -> OfflineDownloadResult.UNSUPPORTED
            else -> OfflineDownloadResult.ALREADY_AVAILABLE
        }
    }

    private fun isOfflinePackagesError(code: Int?): Boolean {
        if (networkMonitor.isOnline()) return false
        return code == null ||
            code == SpeechRecognizer.ERROR_NETWORK ||
            code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
            code == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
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
