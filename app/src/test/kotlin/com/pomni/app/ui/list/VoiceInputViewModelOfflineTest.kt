package com.pomni.app.ui.list

import android.speech.SpeechRecognizer
import com.pomni.app.speech.NetworkMonitor
import com.pomni.app.speech.OfflineDownloadResult
import com.pomni.app.speech.OfflineModelState
import com.pomni.app.speech.SpeechLanguage
import com.pomni.app.speech.SpeechRecognitionException
import com.pomni.app.speech.SpeechToText
import com.pomni.app.testutil.MainDispatcherRule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VoiceInputViewModelOfflineTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeSpeechToText : SpeechToText {
        var recognizeBehavior: suspend (List<SpeechLanguage>) -> Result<String> =
            { Result.failure(IllegalStateException("not configured")) }
        var downloadBehavior: suspend (SpeechLanguage) -> OfflineDownloadResult =
            { OfflineDownloadResult.UNSUPPORTED }
        val downloadCalls = mutableListOf<SpeechLanguage>()

        override suspend fun recognize(languages: List<SpeechLanguage>): Result<String> =
            recognizeBehavior(languages)

        override suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState =
            OfflineModelState.UNSUPPORTED

        override suspend fun downloadOfflineModel(language: SpeechLanguage): OfflineDownloadResult {
            downloadCalls += language
            return downloadBehavior(language)
        }
    }

    private fun createViewModel(online: Boolean, speech: FakeSpeechToText): VoiceInputViewModel =
        VoiceInputViewModel(speech, NetworkMonitor { online })

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    @Test
    fun `offline language unavailable error requires offline packages`() {
        val speech = FakeSpeechToText()
        speech.recognizeBehavior = {
            Result.failure(SpeechRecognitionException(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE))
        }
        val viewModel = createViewModel(online = false, speech = speech)

        viewModel.recognize()
        advance()

        val state = viewModel.uiState.value
        assertTrue(state.hasError)
        assertEquals(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, state.errorCode)
        assertTrue(state.offlinePackagesRequired)
    }

    @Test
    fun `offline network error requires offline packages`() {
        val speech = FakeSpeechToText()
        speech.recognizeBehavior = {
            Result.failure(SpeechRecognitionException(SpeechRecognizer.ERROR_NETWORK))
        }
        val viewModel = createViewModel(online = false, speech = speech)

        viewModel.recognize()
        advance()

        assertTrue(viewModel.uiState.value.offlinePackagesRequired)
    }

    @Test
    fun `offline generic failure requires offline packages`() {
        val speech = FakeSpeechToText()
        speech.recognizeBehavior = { Result.failure(IllegalStateException("network down")) }
        val viewModel = createViewModel(online = false, speech = speech)

        viewModel.recognize()
        advance()

        assertTrue(viewModel.uiState.value.hasError)
        assertTrue(viewModel.uiState.value.offlinePackagesRequired)
    }

    @Test
    fun `offline no match error does not require offline packages`() {
        val speech = FakeSpeechToText()
        speech.recognizeBehavior = {
            Result.failure(SpeechRecognitionException(SpeechRecognizer.ERROR_NO_MATCH))
        }
        val viewModel = createViewModel(online = false, speech = speech)

        viewModel.recognize()
        advance()

        assertTrue(viewModel.uiState.value.hasError)
        assertFalse(viewModel.uiState.value.offlinePackagesRequired)
    }

    @Test
    fun `language unavailable while online does not require offline packages`() {
        val speech = FakeSpeechToText()
        speech.recognizeBehavior = {
            Result.failure(SpeechRecognitionException(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE))
        }
        val viewModel = createViewModel(online = true, speech = speech)

        viewModel.recognize()
        advance()

        assertTrue(viewModel.uiState.value.hasError)
        assertFalse(viewModel.uiState.value.offlinePackagesRequired)
    }

    @Test
    fun `consumeError clears offline packages flag`() {
        val speech = FakeSpeechToText()
        speech.recognizeBehavior = {
            Result.failure(SpeechRecognitionException(SpeechRecognizer.ERROR_NETWORK))
        }
        val viewModel = createViewModel(online = false, speech = speech)
        viewModel.recognize()
        advance()
        assertTrue(viewModel.uiState.value.offlinePackagesRequired)

        viewModel.consumeError()

        assertFalse(viewModel.uiState.value.hasError)
        assertFalse(viewModel.uiState.value.offlinePackagesRequired)
        assertNull(viewModel.uiState.value.errorCode)
    }

    @Test
    fun `downloadOfflineModels requests ru and en and returns scheduled`() = runBlocking {
        val speech = FakeSpeechToText()
        speech.downloadBehavior = { language ->
            if (language == SpeechLanguage.RU) {
                OfflineDownloadResult.SCHEDULED
            } else {
                OfflineDownloadResult.FAILED
            }
        }
        val viewModel = createViewModel(online = false, speech = speech)

        val outcome = viewModel.downloadOfflineModels()

        assertEquals(OfflineDownloadResult.SCHEDULED, outcome)
        assertEquals(listOf(SpeechLanguage.RU, SpeechLanguage.EN), speech.downloadCalls)
    }

    @Test
    fun `downloadOfflineModels returns already available when both installed`() = runBlocking {
        val speech = FakeSpeechToText()
        speech.downloadBehavior = { OfflineDownloadResult.ALREADY_AVAILABLE }
        val viewModel = createViewModel(online = false, speech = speech)

        assertEquals(OfflineDownloadResult.ALREADY_AVAILABLE, viewModel.downloadOfflineModels())
    }

    @Test
    fun `downloadOfflineModels returns failed when no download scheduled and one failed`() = runBlocking {
        val speech = FakeSpeechToText()
        speech.downloadBehavior = { language ->
            if (language == SpeechLanguage.RU) {
                OfflineDownloadResult.ALREADY_AVAILABLE
            } else {
                OfflineDownloadResult.FAILED
            }
        }
        val viewModel = createViewModel(online = false, speech = speech)

        assertEquals(OfflineDownloadResult.FAILED, viewModel.downloadOfflineModels())
    }

    @Test
    fun `downloadOfflineModels returns unsupported when all languages unsupported`() = runBlocking {
        val speech = FakeSpeechToText()
        val viewModel = createViewModel(online = false, speech = speech)

        assertEquals(OfflineDownloadResult.UNSUPPORTED, viewModel.downloadOfflineModels())
    }

    @Test
    fun `downloadOfflineModels stops on cancellation`() = runBlocking {
        val speech = FakeSpeechToText()
        speech.downloadBehavior = { throw CancellationException("cancelled") }
        val viewModel = createViewModel(online = false, speech = speech)

        val error = runCatching { viewModel.downloadOfflineModels() }.exceptionOrNull()

        assertTrue(error is CancellationException)
        assertEquals(listOf(SpeechLanguage.RU), speech.downloadCalls)
    }
}
