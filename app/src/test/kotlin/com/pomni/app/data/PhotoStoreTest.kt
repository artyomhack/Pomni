package com.pomni.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PhotoStoreTest {

    private lateinit var context: Context
    private lateinit var store: PhotoStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = PhotoStore(context)
    }

    @Test
    fun `newPhotoFile creates jpg file under photos directory named by reminder and timestamp`() {
        val file = store.newPhotoFile(reminderId = 7L, nowUtc = 1_700_000_000_000L)
        assertEquals("reminder_7_1700000000000.jpg", file.name)
        assertEquals("photos", file.parentFile?.name)
        assertEquals(context.filesDir.canonicalPath, file.parentFile?.parentFile?.canonicalPath)
        assertTrue(file.exists())
        assertTrue(file.isFile)
    }

    @Test
    fun `toRelativePath returns photos prefixed path`() {
        val file = File(File(context.filesDir, "photos"), "reminder_3_99.jpg")
        assertEquals("photos/reminder_3_99.jpg", store.toRelativePath(file))
    }

    @Test
    fun `fromRelativePath resolves to a file under app files dir`() {
        val file = store.fromRelativePath("photos/reminder_3_99.jpg")
        val expected = File(File(context.filesDir, "photos"), "reminder_3_99.jpg")
        assertEquals(expected.canonicalPath, file.canonicalPath)
    }

    @Test
    fun `toRelativePath and fromRelativePath are inverse`() {
        val file = store.newPhotoFile(reminderId = 5L, nowUtc = 123L)
        assertEquals(file.canonicalPath, store.fromRelativePath(store.toRelativePath(file)).canonicalPath)
    }

    @Test
    fun `newPhotoFile creates unique files for repeated capture in same millisecond`() {
        val first = store.newPhotoFile(reminderId = 7L, nowUtc = 555L)
        val second = store.newPhotoFile(reminderId = 7L, nowUtc = 555L)
        assertEquals("reminder_7_555.jpg", first.name)
        assertEquals("reminder_7_555_1.jpg", second.name)
        assertTrue(first.exists())
        assertTrue(second.exists())
    }

    @Test
    fun `importFromUri copies original bytes and delete removes file`() {
        val source = File(context.cacheDir, "gallery-source.jpg").apply {
            writeBytes(byteArrayOf(10, 20, 30, 40, 50))
        }
        val imported = store.importFromUri(
            reminderId = 9L,
            uri = android.net.Uri.fromFile(source),
            nowUtc = 777L,
        )
        assertTrue(imported != null)
        assertTrue(imported!!.exists())
        assertEquals(listOf<Byte>(10, 20, 30, 40, 50), imported.readBytes().toList())
        assertEquals("photos", imported.parentFile?.name)

        val relative = store.toRelativePath(imported)
        assertTrue(store.delete(relative))
        assertTrue(!imported.exists())
    }

    @Test
    fun `importFromUri returns null for unreadable uri`() {
        val missing = android.net.Uri.fromFile(File(context.cacheDir, "missing.jpg"))
        assertEquals(null, store.importFromUri(reminderId = 9L, uri = missing, nowUtc = 1L))
    }

    @Test
    fun `saveToGallery returns false for missing file`() {
        assertEquals(false, store.saveToGallery("photos/missing.jpg"))
    }
}
