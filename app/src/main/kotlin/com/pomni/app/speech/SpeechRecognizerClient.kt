package com.pomni.app.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

// Android 14 (API 34) introduced automatic language detection and switching for SpeechRecognizer.
private const val API_LANGUAGE_DETECTION_SWITCH = 34
private const val MAX_LANGUAGE_SWITCHES = 1
private const val DOWNLOAD_CALLBACK_TIMEOUT_MS = 3000L
private const val EXTRA_UNSTABLE_TEXT = "android.speech.extra.UNSTABLE_TEXT"

/** Таймаут тишины (мс): сервис распознавания завершает запись после паузы; тип extra — Int. */
const val SILENCE_TIMEOUT_MS = 2500

class SpeechRecognizerClient(private val context: Context) : SpeechToText {

    override suspend fun recognize(languages: List<SpeechLanguage>): Result<String> {
        require(languages.isNotEmpty()) { "languages must not be empty" }
        return withContext(Dispatchers.Main.immediate) {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            try {
                suspendCancellableCoroutine { cont ->
                    // Google TTS (онлайн) отдаёт текст через onPartialResults (финальный partial)
                    // и сегментные колбэки, а в onResults в конце сессии присылает пустой Bundle —
                    // накапливаем текст из всех колбэков и завершаем по концу сессии.
                    val transcript = StringBuilder()
                    var finished = false
                    fun finish(text: String?, errorCode: Int) {
                        if (finished) return
                        finished = true
                        if (!cont.isActive) return
                        val trimmed = text?.trim().orEmpty()
                        if (trimmed.isNotEmpty()) {
                            cont.resume(Result.success(trimmed))
                        } else {
                            cont.resume(Result.failure(SpeechRecognitionException(errorCode)))
                        }
                    }
                    val listener = object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) = Unit
                        override fun onBeginningOfSpeech() = Unit
                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() = Unit
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit

                        override fun onPartialResults(partialResults: Bundle?) {
                            val text = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                            if (!text.isNullOrBlank()) {
                                transcript.clear()
                                transcript.append(text.trim())
                                // Стабильный (финальный) partial приходит без UNSTABLE_TEXT:
                                // онлайн- и офлайн-распознаватели могут не закрывать сессию сами,
                                // поэтому завершаем сразу, не дожидаясь onResults/таймаута.
                                if (partialResults?.containsKey(EXTRA_UNSTABLE_TEXT) == false) {
                                    finish(transcript.toString(), SpeechRecognizer.ERROR_NO_MATCH)
                                }
                            }
                        }

                        override fun onSegmentResults(segmentResults: Bundle) {
                            val text = segmentResults
                                .getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                            if (!text.isNullOrBlank()) {
                                if (transcript.isNotEmpty()) transcript.append(' ')
                                transcript.append(text.trim())
                            }
                        }

                        override fun onEndOfSegmentedSession() {
                            finish(transcript.toString(), SpeechRecognizer.ERROR_NO_MATCH)
                        }

                        override fun onError(error: Int) {
                            finish(transcript.toString(), error)
                        }

                        override fun onResults(results: Bundle?) {
                            val finalText = results
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.takeIf { it.isNotBlank() }
                                ?: transcript.toString().takeIf { it.isNotBlank() }
                            finish(finalText, SpeechRecognizer.ERROR_NO_MATCH)
                        }
                    }
                    recognizer.setRecognitionListener(listener)
                    cont.invokeOnCancellation {
                        recognizer.cancel()
                        recognizer.destroy()
                    }
                    recognizer.startListening(buildRecognizerIntent(languages))
                }
            } finally {
                recognizer.destroy()
            }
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
        val intent = buildRecognizerIntent(listOf(language))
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
                    if (recognitionSupport.hasInstalledLanguage(language)) {
                        cont.resume(OfflineModelState.AVAILABLE)
                    } else {
                        recognizer.triggerModelDownload(intent)
                        cont.resume(OfflineModelState.DOWNLOAD_REQUESTED)
                    }
                }
            },
        )
    }

    override suspend fun downloadOfflineModel(language: SpeechLanguage): OfflineDownloadResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return OfflineDownloadResult.UNSUPPORTED
        }
        return withContext(Dispatchers.Main.immediate) {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            try {
                withTimeoutOrNull(DOWNLOAD_CALLBACK_TIMEOUT_MS) {
                    requestOfflineModelDownload(recognizer, language)
                } ?: OfflineDownloadResult.SCHEDULED
            } catch (_: UnsupportedOperationException) {
                OfflineDownloadResult.UNSUPPORTED
            } finally {
                recognizer.destroy()
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun requestOfflineModelDownload(
        recognizer: SpeechRecognizer,
        language: SpeechLanguage,
    ): OfflineDownloadResult = suspendCancellableCoroutine { cont ->
        val intent = buildRecognizerIntent(listOf(language))
        recognizer.checkRecognitionSupport(
            intent,
            ContextCompat.getMainExecutor(context),
            object : RecognitionSupportCallback {
                override fun onError(error: Int) {
                    if (cont.isActive) {
                        cont.resume(OfflineDownloadResult.UNSUPPORTED)
                    }
                }

                override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                    if (!cont.isActive) return
                    if (recognitionSupport.hasInstalledLanguage(language)) {
                        cont.resume(OfflineDownloadResult.ALREADY_AVAILABLE)
                        return
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        triggerModelDownloadWithListener(recognizer, intent, cont)
                    } else {
                        recognizer.triggerModelDownload(intent)
                        cont.resume(OfflineDownloadResult.SCHEDULED)
                    }
                }
            },
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun triggerModelDownloadWithListener(
        recognizer: SpeechRecognizer,
        intent: Intent,
        cont: CancellableContinuation<OfflineDownloadResult>,
    ) {
        recognizer.triggerModelDownload(
            intent,
            ContextCompat.getMainExecutor(context),
            object : ModelDownloadListener {
                override fun onProgress(progress: Int) = Unit

                override fun onScheduled() {
                    if (cont.isActive) cont.resume(OfflineDownloadResult.SCHEDULED)
                }

                override fun onSuccess() {
                    if (cont.isActive) cont.resume(OfflineDownloadResult.ALREADY_AVAILABLE)
                }

                override fun onError(error: Int) {
                    if (cont.isActive) cont.resume(OfflineDownloadResult.FAILED)
                }
            },
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun RecognitionSupport.hasInstalledLanguage(language: SpeechLanguage): Boolean {
    val installed = installedOnDeviceLanguages.orEmpty()
    val languageCode = language.localeTag.substringBefore("-")
    return installed.any { tag ->
        tag.equals(language.localeTag, ignoreCase = true) ||
            tag.substringBefore("-").equals(languageCode, ignoreCase = true)
    }
}

/**
 * Intent распознавания: основной язык — первый из списка, остальные разрешены для
 * автоопределения/переключения на API 34+ (ru-RU + en-US).
 *
 * `EXTRA_PREFER_OFFLINE` не задаём: без скачанного офлайн-пакета он гарантирует ошибку
 * LANGUAGE_PACK_ERROR; `EXTRA_PARTIAL_RESULTS = true` нужен, чтобы Google TTS отдавал текст
 * (финальный partial) до пустого `onResults` в конце сессии.
 */
internal fun buildRecognizerIntent(
    languages: List<SpeechLanguage>,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Intent {
    require(languages.isNotEmpty()) { "languages must not be empty" }
    val tags = languages.map { it.localeTag }
    return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, tags.first())
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_TIMEOUT_MS)
        if (sdkInt >= API_LANGUAGE_DETECTION_SWITCH && languages.size > 1) {
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, ArrayList(tags))
            putExtra(
                RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,
                RecognizerIntent.LANGUAGE_SWITCH_BALANCED,
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, ArrayList(tags))
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_MAX_SWITCHES, MAX_LANGUAGE_SWITCHES)
        }
    }
}
