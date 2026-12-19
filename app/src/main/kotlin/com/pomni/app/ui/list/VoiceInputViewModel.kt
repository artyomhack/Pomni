package com.pomni.app.ui.list

import androidx.lifecycle.ViewModel
import com.pomni.app.speech.SpeechLanguage
import com.pomni.app.speech.SpeechToText
import kotlinx.coroutines.flow.StateFlow

data class VoiceInputUiState(
    val isRecognizing: Boolean = false,
    val resultText: String? = null,
    val hasError: Boolean = false,
    val errorCode: Int? = null,
)

class VoiceInputViewModel(@Suppress("unused") private val speechToText: SpeechToText) : ViewModel() {

    val uiState: StateFlow<VoiceInputUiState>
        get() = TODO("not implemented")

    fun recognize(languages: List<SpeechLanguage> = SpeechLanguage.entries) {
        TODO("not implemented")
    }

    fun consumeResult() {
        TODO("not implemented")
    }

    fun consumeError() {
        TODO("not implemented")
    }

    fun prepareOfflineModels() {
        TODO("not implemented")
    }
}
