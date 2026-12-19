package com.pomni.app.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

class SpeechRecognizerClient(private val context: Context) : SpeechToText {

    override suspend fun recognize(language: SpeechLanguage): Result<String> =
        withContext(Dispatchers.Main.immediate) {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            try {
                suspendCancellableCoroutine { cont ->
                    val listener = object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) = Unit
                        override fun onBeginningOfSpeech() = Unit
                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() = Unit
                        override fun onPartialResults(partialResults: Bundle?) = Unit
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit

                        override fun onError(error: Int) {
                            if (cont.isActive) {
                                cont.resume(Result.failure(SpeechRecognitionException(error)))
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            if (!cont.isActive) return
                            val text = results
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                            if (text != null) {
                                cont.resume(Result.success(text))
                            } else {
                                cont.resume(
                                    Result.failure(SpeechRecognitionException(SpeechRecognizer.ERROR_NO_MATCH)),
                                )
                            }
                        }
                    }
                    recognizer.setRecognitionListener(listener)
                    cont.invokeOnCancellation {
                        recognizer.cancel()
                        recognizer.destroy()
                    }
                    recognizer.startListening(recognizerIntent(language))
                }
            } finally {
                recognizer.destroy()
            }
        }

    override suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return OfflineModelState.UNSUPPORTED
        }
        return withContext(Dispatchers.Main.immediate) {
            ensureOfflineModelOnApi33(language)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun ensureOfflineModelOnApi33(language: SpeechLanguage): OfflineModelState {
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        return try {
            checkOfflineModel(recognizer, language)
        } catch (_: UnsupportedOperationException) {
            OfflineModelState.UNSUPPORTED
        } finally {
            recognizer.destroy()
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun checkOfflineModel(
        recognizer: SpeechRecognizer,
        language: SpeechLanguage,
    ): OfflineModelState = suspendCancellableCoroutine { cont ->
        val intent = recognizerIntent(language)
        recognizer.checkRecognitionSupport(
            intent,
            ContextCompat.getMainExecutor(context),
            object : RecognitionSupportCallback {
                override fun onError(error: Int) {
                    if (cont.isActive) {
                        cont.resume(OfflineModelState.UNSUPPORTED)
                    }
                }

                override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                    if (!cont.isActive) return
                    val installed = recognitionSupport.installedOnDeviceLanguages.orEmpty()
                    val languageCode = language.localeTag.substringBefore("-")
                    val hasLanguage = installed.any { tag ->
                        tag.equals(language.localeTag, ignoreCase = true) ||
                            tag.substringBefore("-").equals(languageCode, ignoreCase = true)
                    }
                    if (hasLanguage) {
                        cont.resume(OfflineModelState.AVAILABLE)
                    } else {
                        recognizer.triggerModelDownload(intent)
                        cont.resume(OfflineModelState.DOWNLOAD_REQUESTED)
                    }
                }
            },
        )
    }

    private fun recognizerIntent(language: SpeechLanguage): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
}
