package com.pomni.app.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.speech.ModelDownloadListener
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.util.concurrent.Executor

/** Shadow, у которого checkRecognitionSupport синхронно бросает UnsupportedOperationException. */
@Implements(SpeechRecognizer::class)
class ThrowingCheckSupportShadow : ShadowSpeechRecognizer() {
    @Implementation
    override fun checkRecognitionSupport(intent: Intent, executor: Executor, callback: Any) {
        throw UnsupportedOperationException("checkRecognitionSupport is not supported")
    }
}

/** Shadow API 34 triggerModelDownload с listener: записывает intent и отвечает заданным исходом. */
@Implements(SpeechRecognizer::class)
class ListenerModelDownloadShadow : ShadowSpeechRecognizer() {
    @Implementation
    fun triggerModelDownload(intent: Intent, executor: Executor, listener: ModelDownloadListener) {
        lastIntent = intent
        val error = failWith
        executor.execute {
            if (error != null) listener.onError(error) else listener.onScheduled()
        }
    }

    companion object {
        var lastIntent: Intent? = null
        var failWith: Int? = null

        fun reset() {
            lastIntent = null
            failWith = null
        }
    }
}

/** Shadow, записывающий вызовы cancel()/destroy() у SpeechRecognizer. */
@Implements(SpeechRecognizer::class)
class RecordingSpeechRecognizerShadow : ShadowSpeechRecognizer() {
    @Implementation
    fun cancel() {
        cancelCount++
    }

    @Implementation
    override fun destroy() {
        destroyCount++
        super.destroy()
    }

    companion object {
        var cancelCount = 0
        var destroyCount = 0

        fun reset() {
            cancelCount = 0
            destroyCount = 0
        }
    }
}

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

    private fun startRecognize(
        languages: List<SpeechLanguage> = listOf(SpeechLanguage.RU, SpeechLanguage.EN),
    ): CompletableDeferred<Result<String>> =
        startOnWorker { client.recognize(languages) }

    private fun startEnsureOfflineModel(language: SpeechLanguage = SpeechLanguage.RU): CompletableDeferred<OfflineModelState> =
        startOnWorker { client.ensureOfflineModel(language) }

    private fun startDownloadOfflineModel(
        language: SpeechLanguage = SpeechLanguage.RU,
    ): CompletableDeferred<OfflineDownloadResult> =
        startOnWorker { client.downloadOfflineModel(language) }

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

    private fun unstablePartialBundle(vararg results: String): Bundle = resultsBundle(*results).apply {
        putString("android.speech.extra.UNSTABLE_TEXT", results.firstOrNull().orEmpty())
    }

    private fun assertBaseExtras(intent: Intent) {
        assertEquals(
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL),
        )
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE))
        assertEquals(
            SILENCE_TIMEOUT_MS,
            intent.getIntExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, -1),
        )
        assertEquals(
            SILENCE_TIMEOUT_MS,
            intent.extras?.get(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS),
        )
    }

    private fun assertMultiLanguageExtras(intent: Intent) {
        assertEquals("ru-RU", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, false))
        assertEquals(
            arrayListOf("ru-RU", "en-US"),
            intent.getStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES),
        )
        assertEquals(
            RecognizerIntent.LANGUAGE_SWITCH_BALANCED,
            intent.getStringExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH),
        )
        assertEquals(
            arrayListOf("ru-RU", "en-US"),
            intent.getStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES),
        )
        assertEquals(
            1,
            intent.getIntExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_MAX_SWITCHES, -1),
        )
        assertBaseExtras(intent)
    }

    private fun assertNoLanguageDetectionOrSwitchExtras(intent: Intent) {
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_MAX_SWITCHES))
    }

    // --- recognize ---

    @Test
    fun `recognize returns first result from onResults and destroys recognizer`() {
        val result = startRecognize()
        val shadow = latestShadow()
        idleMain()
        val intent = shadow.lastRecognizerIntent
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false))

        shadow.triggerOnResults(resultsBundle("купить хлеб", "купить хлеба"))

        val outcome = awaitResult(result)
        assertEquals("купить хлеб", outcome.getOrNull())
        assertTrue(shadow.isDestroyed)
    }

    @Test
    fun `recognize returns final partial result when onResults bundle is empty`() {
        val result = startRecognize()
        val shadow = latestShadow()
        idleMain()

        shadow.triggerOnPartialResults(unstablePartialBundle(""))
        shadow.triggerOnPartialResults(unstablePartialBundle("купить"))
        shadow.triggerOnPartialResults(unstablePartialBundle("купить хлеб"))
        shadow.triggerOnPartialResults(resultsBundle("купить хлеб"))
        shadow.triggerOnResults(Bundle())

        val outcome = awaitResult(result)
        assertEquals("купить хлеб", outcome.getOrNull())
        assertTrue(shadow.isDestroyed)
    }

    @Test
    fun `recognize finishes immediately on stable final partial without waiting for onResults`() {
        val result = startRecognize()
        val shadow = latestShadow()
        idleMain()

        shadow.triggerOnPartialResults(unstablePartialBundle("купить"))
        idleMain()
        assertFalse("нестабильный partial не должен завершать распознавание", result.isCompleted)

        shadow.triggerOnPartialResults(resultsBundle("купить хлеб"))

        val outcome = awaitResult(result)
        assertEquals("купить хлеб", outcome.getOrNull())
        assertTrue(shadow.isDestroyed)
    }

    @Test
    fun `recognize accumulates segment results and finishes on end of segmented session`() {
        val result = startRecognize()
        val shadow = latestShadow()
        idleMain()

        shadow.triggerOnSegmentResults(resultsBundle("купить"))
        shadow.triggerOnSegmentResults(resultsBundle("хлеб"))
        shadow.triggerOnEndOfSegmentedSession()

        val outcome = awaitResult(result)
        assertEquals("купить хлеб", outcome.getOrNull())
        assertTrue(shadow.isDestroyed)
    }

    @Test
    fun `recognize returns partial text accumulated before empty onResults`() {
        val result = startRecognize()
        val shadow = latestShadow()
        idleMain()

        shadow.triggerOnPartialResults(unstablePartialBundle("позвонить маме"))
        shadow.triggerOnResults(Bundle())

        val outcome = awaitResult(result)
        assertEquals("позвонить маме", outcome.getOrNull())
    }

    @Test
    fun `recognize passes ru and en language detection extras on api 34`() {
        val result = startRecognize()
        val shadow = latestShadow()
        idleMain()

        assertMultiLanguageExtras(shadow.lastRecognizerIntent)

        shadow.triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
        val outcome = awaitResult(result)
        assertTrue(outcome.isFailure)
    }

    @Test
    fun `recognize returns failure with error code on onError`() {
        val result = startRecognize()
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
    @Config(sdk = [32])
    fun `recognize falls back to first language below api 34`() {
        val result = startRecognize()
        val shadow = latestShadow()
        idleMain()

        val intent = shadow.lastRecognizerIntent
        assertEquals("ru-RU", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertNoLanguageDetectionOrSwitchExtras(intent)
        assertBaseExtras(intent)

        shadow.triggerOnError(SpeechRecognizer.ERROR_NETWORK)
        val outcome = awaitResult(result)
        assertTrue(outcome.isFailure)
    }

    @Test
    @Config(shadows = [RecordingSpeechRecognizerShadow::class])
    fun `cancelling recognize cancels and destroys recognizer`() {
        RecordingSpeechRecognizerShadow.reset()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val deferred = scope.async { client.recognize(listOf(SpeechLanguage.RU, SpeechLanguage.EN)) }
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
            shadow.isDestroyed && RecordingSpeechRecognizerShadow.cancelCount > 0
        }
        assertTrue(shadow.isDestroyed)
        assertEquals(1, RecordingSpeechRecognizerShadow.cancelCount)
        assertTrue(RecordingSpeechRecognizerShadow.destroyCount >= 1)
        assertTrue(deferred.isCancelled)
        scope.cancel()
    }

    @Test
    fun `recognize rejects empty language list`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { client.recognize(emptyList()) }
        }
    }

    // --- buildRecognizerIntent ---

    @Test
    fun `buildRecognizerIntent with two languages on api 34 adds detection and switch extras`() {
        val intent = buildRecognizerIntent(
            listOf(SpeechLanguage.RU, SpeechLanguage.EN),
            sdkInt = 34,
        )

        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertMultiLanguageExtras(intent)
    }

    @Test
    fun `buildRecognizerIntent with two languages below api 34 uses only first language`() {
        listOf(33, 30, 26).forEach { sdkInt ->
            val intent = buildRecognizerIntent(
                listOf(SpeechLanguage.RU, SpeechLanguage.EN),
                sdkInt = sdkInt,
            )

            assertEquals("sdk=$sdkInt", "ru-RU", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
            assertEquals(
                "sdk=$sdkInt",
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL),
            )
            assertNoLanguageDetectionOrSwitchExtras(intent)
            assertBaseExtras(intent)
        }
    }

    @Test
    fun `buildRecognizerIntent with single language omits detection and switch extras`() {
        val intent = buildRecognizerIntent(listOf(SpeechLanguage.EN), sdkInt = 34)

        assertEquals("en-US", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertNoLanguageDetectionOrSwitchExtras(intent)
        assertBaseExtras(intent)
    }

    @Test
    fun `silence timeout constant is 2500 milliseconds`() {
        assertEquals(2500, SILENCE_TIMEOUT_MS)
    }

    @Test
    fun `buildRecognizerIntent rejects empty language list`() {
        assertThrows(IllegalArgumentException::class.java) {
            buildRecognizerIntent(emptyList(), sdkInt = 34)
        }
        assertThrows(IllegalArgumentException::class.java) {
            buildRecognizerIntent(emptyList(), sdkInt = 33)
        }
    }

    // --- ensureOfflineModel ---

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
        assertBaseExtras(downloadIntent)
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
    @Config(shadows = [ThrowingCheckSupportShadow::class])
    fun `ensureOfflineModel returns UNSUPPORTED when check throws UnsupportedOperationException`() {
        val result = startEnsureOfflineModel(SpeechLanguage.RU)

        val outcome = awaitResult(result)

        assertEquals(OfflineModelState.UNSUPPORTED, outcome)
        assertTrue(latestShadow().isDestroyed)
    }

    @Test
    fun `ensureOfflineModel accepts installed language prefix variants`() {
        listOf("ru-RU", "ru", "RU", "ru-UA").forEach { installed ->
            ShadowSpeechRecognizer.reset()
            val result = startEnsureOfflineModel(SpeechLanguage.RU)
            val shadow = latestShadow()
            idleMain()

            shadow.triggerSupportResult(recognitionSupport(listOf(installed)))

            assertEquals("installed=$installed", OfflineModelState.AVAILABLE, awaitResult(result))
        }
    }

    @Test
    fun `ensureOfflineModel accepts short en tag for english`() {
        val result = startEnsureOfflineModel(SpeechLanguage.EN)
        val shadow = latestShadow()
        idleMain()

        shadow.triggerSupportResult(recognitionSupport(listOf("en")))

        assertEquals(OfflineModelState.AVAILABLE, awaitResult(result))
    }

    @Test
    fun `ensureOfflineModel requests download for non matching language tags`() {
        listOf("en-US", "rus").forEach { installed ->
            ShadowSpeechRecognizer.reset()
            val result = startEnsureOfflineModel(SpeechLanguage.RU)
            val shadow = latestShadow()
            idleMain()

            shadow.triggerSupportResult(recognitionSupport(listOf(installed)))

            assertEquals("installed=$installed", OfflineModelState.DOWNLOAD_REQUESTED, awaitResult(result))
            assertNotNull(shadow.latestModelDownloadIntent)
        }
    }

    @Test
    @Config(sdk = [32])
    fun `ensureOfflineModel returns UNSUPPORTED below Android 13`() = runBlocking {
        assertEquals(OfflineModelState.UNSUPPORTED, client.ensureOfflineModel(SpeechLanguage.RU))
    }

    // --- downloadOfflineModel ---

    @Test
    @Config(shadows = [ListenerModelDownloadShadow::class])
    fun `downloadOfflineModel schedules download through listener when language is missing`() {
        ListenerModelDownloadShadow.reset()
        val result = startDownloadOfflineModel(SpeechLanguage.RU)
        val shadow = latestShadow()
        idleMain()

        shadow.triggerSupportResult(recognitionSupport(listOf("en-GB")))

        assertEquals(OfflineDownloadResult.SCHEDULED, awaitResult(result))
        val downloadIntent = ListenerModelDownloadShadow.lastIntent
        assertNotNull(downloadIntent)
        assertEquals("ru-RU", downloadIntent!!.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertBaseExtras(downloadIntent)
        assertTrue(shadow.isDestroyed)
    }

    @Test
    @Config(shadows = [ListenerModelDownloadShadow::class])
    fun `downloadOfflineModel returns ALREADY_AVAILABLE when language is installed`() {
        ListenerModelDownloadShadow.reset()
        val result = startDownloadOfflineModel(SpeechLanguage.EN)
        val shadow = latestShadow()
        idleMain()

        shadow.triggerSupportResult(recognitionSupport(listOf("en-US")))

        assertEquals(OfflineDownloadResult.ALREADY_AVAILABLE, awaitResult(result))
        assertNull(ListenerModelDownloadShadow.lastIntent)
        assertTrue(shadow.isDestroyed)
    }

    @Test
    @Config(shadows = [ListenerModelDownloadShadow::class])
    fun `downloadOfflineModel returns FAILED when service reports download error`() {
        ListenerModelDownloadShadow.reset()
        ListenerModelDownloadShadow.failWith = SpeechRecognizer.ERROR_NETWORK
        val result = startDownloadOfflineModel(SpeechLanguage.RU)
        val shadow = latestShadow()
        idleMain()

        shadow.triggerSupportResult(recognitionSupport(listOf("en-GB")))

        assertEquals(OfflineDownloadResult.FAILED, awaitResult(result))
        assertTrue(shadow.isDestroyed)
    }

    @Test
    fun `downloadOfflineModel returns UNSUPPORTED when service cannot check support`() {
        val result = startDownloadOfflineModel(SpeechLanguage.RU)
        val shadow = latestShadow()
        idleMain()

        shadow.triggerSupportError(SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT)

        assertEquals(OfflineDownloadResult.UNSUPPORTED, awaitResult(result))
        assertTrue(shadow.isDestroyed)
    }

    @Test
    @Config(sdk = [32])
    fun `downloadOfflineModel returns UNSUPPORTED below Android 13`() = runBlocking {
        assertEquals(
            OfflineDownloadResult.UNSUPPORTED,
            client.downloadOfflineModel(SpeechLanguage.RU),
        )
    }
}
