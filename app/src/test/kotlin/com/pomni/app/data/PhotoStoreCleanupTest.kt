package com.pomni.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhotoStoreCleanupTest {

    private lateinit var store: PhotoStore

    @Before
    fun setUp() {
        store = PhotoStore(ApplicationProvider.getApplicationContext<Context>())
    }

    @Test
    fun `deleteEmptyPhotos removes only empty files older than one hour`() {
        val oldMillis = System.currentTimeMillis() - 2 * 60 * 60 * 1000L
        val oldEmpty = store.newPhotoFile(reminderId = 1L, nowUtc = 111L).apply { setLastModified(oldMillis) }
        val freshEmpty = store.newPhotoFile(reminderId = 2L, nowUtc = 222L)
        val oldNonEmpty = store.newPhotoFile(reminderId = 3L, nowUtc = 333L).apply {
            writeBytes(byteArrayOf(1, 2, 3))
            setLastModified(oldMillis)
        }

        store.deleteEmptyPhotos()

        assertFalse("пустой файл старше часа должен удалиться", oldEmpty.exists())
        assertTrue("свежий пустой файл (ожидающая съёмка) не трогаем", freshEmpty.exists())
        assertTrue("непустой файл не удаляется", oldNonEmpty.exists())
    }
}
