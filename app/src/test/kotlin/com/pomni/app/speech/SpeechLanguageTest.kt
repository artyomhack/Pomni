package com.pomni.app.speech

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechLanguageTest {

    @Test
    fun `locale tags match contract`() {
        assertEquals("ru-RU", SpeechLanguage.RU.localeTag)
        assertEquals("en-US", SpeechLanguage.EN.localeTag)
    }

    @Test
    fun `offline model states are available download requested and unsupported`() {
        assertEquals(
            setOf(OfflineModelState.AVAILABLE, OfflineModelState.DOWNLOAD_REQUESTED, OfflineModelState.UNSUPPORTED),
            OfflineModelState.values().toSet(),
        )
    }
}
