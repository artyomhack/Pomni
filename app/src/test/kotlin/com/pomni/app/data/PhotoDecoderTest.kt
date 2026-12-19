package com.pomni.app.data

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoDecoderTest {

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir
    }

    private fun writeJpeg(name: String, width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        val file = File(dir, name)
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        return file
    }

    @Test
    fun `small photo decodes without downsampling`() {
        val file = writeJpeg("small.jpg", 40, 30)
        val decoded = PhotoDecoder.decode(file, maxSidePx = 1600)
        assertNotNull(decoded)
        assertEquals(40, decoded!!.width)
        assertEquals(30, decoded.height)
    }

    @Test
    fun `photo larger than max side is downsampled to power of two steps`() {
        val file = writeJpeg("large.jpg", 200, 100)
        val decoded = PhotoDecoder.decode(file, maxSidePx = 100)
        assertNotNull(decoded)
        assertTrue(maxOf(decoded!!.width, decoded.height) <= 100)
        assertEquals(100, decoded.width)
        assertEquals(50, decoded.height)
    }

    @Test
    fun `missing and empty files return null`() {
        assertNull(PhotoDecoder.decode(File(dir, "missing.jpg"), maxSidePx = 100))
        val empty = File(dir, "empty.jpg").apply { writeBytes(ByteArray(0)) }
        assertNull(PhotoDecoder.decode(empty, maxSidePx = 100))
    }
}
