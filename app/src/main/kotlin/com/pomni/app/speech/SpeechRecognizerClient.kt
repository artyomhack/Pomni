package com.pomni.app.speech

import android.content.Context

class SpeechRecognizerClient(private val context: Context) : SpeechToText {
    override suspend fun recognize(language: SpeechLanguage): Result<String> = TODO()

    override suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState = TODO()
}
