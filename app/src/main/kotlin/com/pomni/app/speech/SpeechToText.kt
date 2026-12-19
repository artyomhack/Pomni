package com.pomni.app.speech

interface SpeechToText {
    suspend fun recognize(languages: List<SpeechLanguage>): Result<String>

    suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState
}
