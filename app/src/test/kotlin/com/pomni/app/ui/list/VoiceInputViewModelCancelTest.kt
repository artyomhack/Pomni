package com.pomni.app.ui.list

import androidx.lifecycle.viewModelScope
import com.pomni.app.speech.OfflineModelState
import com.pomni.app.speech.SpeechLanguage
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

class VoiceInputViewModelCancelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeSpeechToText : SpeechToText {
        var recognizeBehavior: suspend (List<SpeechLanguage>) -> Result<String> =
            { Result.failure(IllegalStateException("not configured")) }

        override suspend fun recognize(languages: List<SpeechLanguage>): Result<String> =
            recognizeBehavior(languages)

        override suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState =
            OfflineModelState.UNSUPPORTED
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
    fun `recognize failure with cancellation result is not reported as error`() {
        speech.recognizeBehavior = { Result.failure(CancellationException("cancelled")) }

        viewModel.recognize()
        advance()

        assertFalse(state().hasError)
        assertNull(state().errorCode)
        assertNull(state().resultText)
        assertFalse(state().isRecognizing)
    }

    @Test
    fun `cancellation clears pending result text`() {
        speech.recognizeBehavior = { Result.success("старый текст") }
        viewModel.recognize()
        advance()
        assertEquals("старый текст", state().resultText)

        val deferred = CompletableDeferred<Result<String>>()
        speech.recognizeBehavior = { deferred.await() }
        viewModel.recognize()
        advance()

        viewModel.viewModelScope.cancel()
        advance()

        assertNull(state().resultText)
        assertFalse(state().hasError)
        assertFalse(state().isRecognizing)
    }

    @Test
    fun `cancelRecognition cancels in flight recognition and clears state`() {
        val deferred = CompletableDeferred<Result<String>>()
        speech.recognizeBehavior = { deferred.await() }
        viewModel.recognize()
        advance()
        assertTrue(state().isRecognizing)

        viewModel.cancelRecognition()
        advance()

        assertFalse(state().isRecognizing)
        assertNull(state().resultText)
        assertFalse(state().hasError)
        assertNull(state().errorCode)

        deferred.complete(Result.success("поздно"))
        advance()

        assertNull(state().resultText)
        assertFalse(state().isRecognizing)
    }

    @Test
    fun `cancelRecognition clears pending error`() {
        speech.recognizeBehavior = { Result.failure(IllegalStateException("boom")) }
        viewModel.recognize()
        advance()
        assertTrue(state().hasError)

        viewModel.cancelRecognition()

        assertFalse(state().hasError)
        assertNull(state().errorCode)
        assertNull(state().resultText)
    }
}
