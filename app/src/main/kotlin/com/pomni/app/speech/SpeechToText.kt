package com.pomni.app.speech

interface SpeechToText {
    suspend fun recognize(language: SpeechLanguage): Result<String>

    suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState
}
