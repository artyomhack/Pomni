package com.pomni.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VoiceNoteStoreTest {

    private lateinit var context: Context
    private lateinit var store: VoiceNoteStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = VoiceNoteStore(context)
    }

    @Test
    fun `new file lives in voice notes dir and round-trips relative path`() {
        val file = store.newFile()
        file.writeBytes(byteArrayOf(1, 2, 3))

        val relative = store.toRelativePath(file)

        assertTrue(relative.startsWith("voice_notes/"))
        assertTrue(file.exists())
        assertEquals(file, store.fromRelativePath(relative))
    }

    @Test
    fun `delete removes file and tolerates missing or null path`() {
        val file = store.newFile()
        file.writeText("audio")
        val relative = store.toRelativePath(file)

        store.delete(relative)
        assertFalse(file.exists())
        store.delete(relative)
        store.delete(null)
        store.delete("")
    }
}
