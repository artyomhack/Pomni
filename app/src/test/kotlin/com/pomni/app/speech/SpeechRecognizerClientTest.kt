package com.pomni.app.speech

import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.testutil.awaitUntil
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer

@RunWith(RobolectricTestRunner::class)
class SpeechRecognizerClientTest {

    private lateinit var context: Context
    private lateinit var client: SpeechRecognizerClient

    @Before
    fun setUp() {
        ShadowSpeechRecognizer.reset()
        context = ApplicationProvider.getApplicationContext()
        client = SpeechRecognizerClient(context)
    }

    private fun idleMain() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun latestShadow(): ShadowSpeechRecognizer =
        Shadows.shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())

    /**
     * Запускает recognize/ensureOfflineModel на фоновом потоке (чтобы main-looper был свободен
     * для диспетчеризации Dispatchers.Main) и ждёт либо создания SpeechRecognizer, либо завершения
     * вызова (исключение из результата пробрасывается сразу — не ждём таймаута).
     */
    private fun <T> startOnWorker(block: suspend () -> T): CompletableDeferred<T> {
        val result = CompletableDeferred<T>()
        Thread {
            try {
                result.complete(runBlocking { block() })
            } catch (t: Throwable) {
                result.completeExceptionally(t)
            }
        }.apply { isDaemon = true }.start()
        awaitUntil {
            idleMain()
            result.isCompleted || ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null
        }
        if (result.isCompleted) {
            result.getCompletionExceptionOrNull()?.let { throw it }
        }
        return result
    }

    private fun startRecognize(language: SpeechLanguage = SpeechLanguage.RU): CompletableDeferred<Result<String>> =
        startOnWorker { client.recognize(language) }

    private fun startEnsureOfflineModel(language: SpeechLanguage = SpeechLanguage.RU): CompletableDeferred<OfflineModelState> =
        startOnWorker { client.ensureOfflineModel(language) }

    private fun <T> awaitResult(result: CompletableDeferred<T>): T {
        awaitUntil {
            idleMain()
            result.isCompleted
        }
        result.getCompletionExceptionOrNull()?.let { throw it }
        return result.getCompleted()
    }

    private fun recognitionSupport(installed: List<String>): Any {
        val cls = Class.forName("android.speech.RecognitionSupport")
        val ctor = cls.getDeclaredConstructor(
            List::class.java,
            List::class.java,
            List::class.java,
            List::class.java,
        )
        ctor.isAccessible = true
        return ctor.newInstance(installed, emptyList<String>(), installed, emptyList<String>())
    }

    private fun resultsBundle(vararg results: String): Bundle = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(*results))
    }

    @Test
    fun `recognize returns first result from onResults and destroys recognizer`() {
        val result = startRecognize(SpeechLanguage.RU)
        val shadow = latestShadow()
        idleMain()
        val intent = shadow.lastRecognizerIntent
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertEquals("ru-RU", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals(
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL),
        )
        assertFalse(intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))

        shadow.triggerOnResults(resultsBundle("купить хлеб", "купить хлеба"))

        val outcome = awaitResult(result)
        assertEquals("купить хлеб", outcome.getOrNull())
        assertTrue(shadow.isDestroyed)
    }

    @Test
    fun `recognize returns failure with error code on onError`() {
        val result = startRecognize(SpeechLanguage.RU)
        val shadow = latestShadow()
        idleMain()

        shadow.triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)

        val outcome = awaitResult(result)
        assertTrue(outcome.isFailure)
        val error = outcome.exceptionOrNull()
        assertTrue("ожидался SpeechRecognitionException, был $error", error is SpeechRecognitionException)
        assertEquals(SpeechRecognizer.ERROR_NO_MATCH, (error as SpeechRecognitionException).code)
        assertTrue(shadow.isDestroyed)
    }

    @Test
    fun `recognize passes selected language locale tag into intent`() {
        val result = startRecognize(SpeechLanguage.EN)
        val shadow = latestShadow()
        idleMain()

        assertEquals("en-US", shadow.lastRecognizerIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))

        shadow.triggerOnError(SpeechRecognizer.ERROR_NETWORK)
        val outcome = awaitResult(result)
        assertTrue(outcome.isFailure)
    }

    @Test
    fun `cancelling recognize cancels and destroys recognizer`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val deferred = scope.async { client.recognize(SpeechLanguage.RU) }
        awaitUntil {
            idleMain()
            deferred.isCompleted || ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null
        }
        if (deferred.isCompleted) {
            deferred.getCompletionExceptionOrNull()?.let { throw it }
        }
        val shadow = latestShadow()
        idleMain()

        deferred.cancel()

        awaitUntil {
            idleMain()
            shadow.isDestroyed
        }
        assertTrue(shadow.isDestroyed)
        assertTrue(deferred.isCancelled)
        scope.cancel()
    }

    @Test
    fun `ensureOfflineModel returns AVAILABLE when language is installed`() {
        val result = startEnsureOfflineModel(SpeechLanguage.RU)
        val shadow = latestShadow()
        idleMain()

        shadow.triggerSupportResult(recognitionSupport(listOf("ru-RU")))

        assertEquals(OfflineModelState.AVAILABLE, awaitResult(result))
    }

    @Test
    fun `ensureOfflineModel requests download when language is missing`() {
        val result = startEnsureOfflineModel(SpeechLanguage.RU)
        val shadow = latestShadow()
        idleMain()

        shadow.triggerSupportResult(recognitionSupport(listOf("en-US")))

        assertEquals(OfflineModelState.DOWNLOAD_REQUESTED, awaitResult(result))
        val downloadIntent = shadow.latestModelDownloadIntent
        assertNotNull(downloadIntent)
        assertEquals("ru-RU", downloadIntent!!.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
    }

    @Test
    fun `ensureOfflineModel returns UNSUPPORTED when service cannot check support`() {
        val result = startEnsureOfflineModel(SpeechLanguage.RU)
        val shadow = latestShadow()
        idleMain()

        shadow.triggerSupportError(SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT)

        assertEquals(OfflineModelState.UNSUPPORTED, awaitResult(result))
    }

    @Test
    @Config(sdk = [32])
    fun `ensureOfflineModel returns UNSUPPORTED below Android 13`() = runBlocking {
        assertEquals(OfflineModelState.UNSUPPORTED, client.ensureOfflineModel(SpeechLanguage.RU))
    }
}
