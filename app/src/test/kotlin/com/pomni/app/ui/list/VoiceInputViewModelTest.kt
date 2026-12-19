package com.pomni.app.ui.list

import android.speech.SpeechRecognizer
import androidx.lifecycle.viewModelScope
import com.pomni.app.speech.OfflineModelState
import com.pomni.app.speech.SpeechLanguage
import com.pomni.app.speech.SpeechRecognitionException
import com.pomni.app.speech.SpeechToText
import com.pomni.app.testutil.MainDispatcherRule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class VoiceInputViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeSpeechToText : SpeechToText {
        val recognizeCalls = mutableListOf<List<SpeechLanguage>>()
        val offlineCalls = mutableListOf<SpeechLanguage>()

        var recognizeBehavior: suspend (List<SpeechLanguage>) -> Result<String> =
            { Result.failure(IllegalStateException("not configured")) }
        var offlineBehavior: suspend (SpeechLanguage) -> OfflineModelState =
            { OfflineModelState.UNSUPPORTED }

        override suspend fun recognize(languages: List<SpeechLanguage>): Result<String> {
            recognizeCalls += languages
            return recognizeBehavior(languages)
        }

        override suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState {
            offlineCalls += language
            return offlineBehavior(language)
        }
    }

    private lateinit var speech: FakeSpeechToText
    private lateinit var viewModel: VoiceInputViewModel

    @Before
    fun setUp() {
        speech = FakeSpeechToText()
        viewModel = VoiceInputViewModel(speech)
    }

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    private fun state() = viewModel.uiState.value

    @Test
    fun `initial state is idle`() {
        val current = state()
        assertFalse(current.isRecognizing)
        assertNull(current.resultText)
        assertFalse(current.hasError)
        assertNull(current.errorCode)
    }

    @Test
    fun `recognize success trims text and clears recognizing`() {
        speech.recognizeBehavior = { Result.success("  купить хлеб  ") }

        viewModel.recognize()
        advance()

        assertEquals("купить хлеб", state().resultText)
        assertFalse(state().isRecognizing)
        assertFalse(state().hasError)
        assertNull(state().errorCode)
        assertEquals(
            listOf(listOf(SpeechLanguage.RU, SpeechLanguage.EN)),
            speech.recognizeCalls,
        )
    }

    @Test
    fun `recognize ignores repeated call while recognition is in progress`() {
        val deferred = CompletableDeferred<Result<String>>()
        speech.recognizeBehavior = { deferred.await() }

        viewModel.recognize()
        assertTrue(state().isRecognizing)
        viewModel.recognize()
        advance()

        assertEquals(1, speech.recognizeCalls.size)

        deferred.complete(Result.success("один раз"))
        advance()

        assertEquals("один раз", state().resultText)
        assertFalse(state().isRecognizing)
    }

    @Test
    fun `recognize blank result reports error without text`() {
        speech.recognizeBehavior = { Result.success("   \n ") }

        viewModel.recognize()
        advance()

        assertNull(state().resultText)
        assertTrue(state().hasError)
        assertNull(state().errorCode)
        assertFalse(state().isRecognizing)
    }

    @Test
    fun `recognize failure with recognition error exposes code`() {
        speech.recognizeBehavior = {
            Result.failure(SpeechRecognitionException(SpeechRecognizer.ERROR_NO_MATCH))
        }

        viewModel.recognize()
        advance()

        assertTrue(state().hasError)
        assertEquals(SpeechRecognizer.ERROR_NO_MATCH, state().errorCode)
        assertNull(state().resultText)
        assertFalse(state().isRecognizing)
    }

    @Test
    fun `recognize failure with other error reports generic error`() {
        speech.recognizeBehavior = { Result.failure(IllegalStateException("boom")) }

        viewModel.recognize()
        advance()

        assertTrue(state().hasError)
        assertNull(state().errorCode)
        assertNull(state().resultText)
        assertFalse(state().isRecognizing)
    }

    @Test
    fun `recognize thrown non cancellation exception reports generic error`() {
        speech.recognizeBehavior = { throw IllegalStateException("boom") }

        viewModel.recognize()
        advance()

        assertTrue(state().hasError)
        assertNull(state().errorCode)
        assertNull(state().resultText)
        assertFalse(state().isRecognizing)
    }

    @Test
    fun `recognize cancellation exception is not reported as error`() {
        speech.recognizeBehavior = { throw CancellationException("cancelled") }

        viewModel.recognize()
        advance()

        assertFalse(state().hasError)
        assertNull(state().errorCode)
        assertNull(state().resultText)
        assertFalse(state().isRecognizing)
    }

    @Test
    fun `cancelling viewModel scope during recognize does not report error`() {
        val deferred = CompletableDeferred<Result<String>>()
        speech.recognizeBehavior = { deferred.await() }

        viewModel.recognize()
        advance()
        assertTrue(state().isRecognizing)

        viewModel.viewModelScope.cancel()
        advance()

        assertFalse(state().isRecognizing)
        assertFalse(state().hasError)
        assertNull(state().errorCode)
        assertNull(state().resultText)
    }

    @Test
    fun `consumeResult clears only result text`() {
        speech.recognizeBehavior = { Result.success("текст") }
        viewModel.recognize()
        advance()

        viewModel.consumeResult()

        assertNull(state().resultText)
        assertFalse(state().hasError)
        assertNull(state().errorCode)
        assertFalse(state().isRecognizing)
    }

    @Test
    fun `consumeError clears error state`() {
        speech.recognizeBehavior = {
            Result.failure(SpeechRecognitionException(SpeechRecognizer.ERROR_NETWORK))
        }
        viewModel.recognize()
        advance()

        viewModel.consumeError()

        assertFalse(state().hasError)
        assertNull(state().errorCode)
        assertNull(state().resultText)
    }

    @Test
    fun `prepareOfflineModels requests ru and en once`() {
        viewModel.prepareOfflineModels()
        advance()

        assertEquals(listOf(SpeechLanguage.RU, SpeechLanguage.EN), speech.offlineCalls)

        viewModel.prepareOfflineModels()
        advance()

        assertEquals(listOf(SpeechLanguage.RU, SpeechLanguage.EN), speech.offlineCalls)
    }

    @Test
    fun `prepareOfflineModels ignores non cancellation error and continues`() {
        speech.offlineBehavior = { language ->
            if (language == SpeechLanguage.RU) throw IllegalStateException("boom")
            OfflineModelState.AVAILABLE
        }

        viewModel.prepareOfflineModels()
        advance()

        assertEquals(listOf(SpeechLanguage.RU, SpeechLanguage.EN), speech.offlineCalls)
        assertFalse(state().hasError)
        assertNull(state().errorCode)
    }

    @Test
    fun `prepareOfflineModels stops on cancellation without error state`() {
        speech.offlineBehavior = { language ->
            if (language == SpeechLanguage.RU) throw CancellationException("cancelled")
            OfflineModelState.AVAILABLE
        }

        viewModel.prepareOfflineModels()
        advance()

        assertEquals(listOf(SpeechLanguage.RU), speech.offlineCalls)
        assertFalse(state().hasError)
        assertNull(state().resultText)
        assertFalse(state().isRecognizing)
    }
}
