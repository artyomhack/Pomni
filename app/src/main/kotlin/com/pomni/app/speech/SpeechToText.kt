package com.pomni.app.speech

interface SpeechToText {
    suspend fun recognize(languages: List<SpeechLanguage>): Result<String>

    suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState

    /** Запускает скачивание офлайн-пакета языка для распознавания без сети. */
    suspend fun downloadOfflineModel(language: SpeechLanguage): OfflineDownloadResult =
        OfflineDownloadResult.UNSUPPORTED
}
