package com.pomni.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
class TopicIconStoreTest {

    private lateinit var context: Context
    private lateinit var store: TopicIconStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, TopicIconStore.TOPIC_ICONS_DIR).deleteRecursively()
        store = TopicIconStore(context)
    }

    @After
    fun tearDown() {
        File(context.filesDir, TopicIconStore.TOPIC_ICONS_DIR).deleteRecursively()
    }

    private fun rasterBytes(width: Int, height: Int, format: Bitmap.CompressFormat): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        val out = ByteArrayOutputStream()
        bitmap.compress(format, 90, out)
        return out.toByteArray()
    }

    private fun pngBytes(width: Int = 64, height: Int = 64): ByteArray =
        rasterBytes(width, height, Bitmap.CompressFormat.PNG)

    private fun jpgBytes(width: Int = 64, height: Int = 64): ByteArray =
        rasterBytes(width, height, Bitmap.CompressFormat.JPEG)

    private fun svgBytes(width: Int = 64, height: Int = 64): ByteArray =
        ("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"$width\" height=\"$height\" " +
            "viewBox=\"0 0 $width $height\"><rect width=\"$width\" height=\"$height\" fill=\"#000000\"/></svg>")
            .toByteArray()

    private fun save(bytes: ByteArray, mime: String, declaredSize: Long? = bytes.size.toLong()): CustomIconResult =
        runBlocking { store.save(ByteArrayInputStream(bytes), mime, declaredSize) }

    @Test
    fun `save png stores file and loadBitmap decodes it`() = runBlocking {
        val bytes = pngBytes()
        val result = save(bytes, "image/png")

        assertTrue(result is CustomIconResult.Saved)
        val path = (result as CustomIconResult.Saved).relativePath
        assertTrue(path.startsWith("topic_icons/"))
        assertTrue(path.endsWith(".png"))
        assertTrue(store.fromRelativePath(path).exists())
        assertEquals(bytes.size.toLong(), store.fromRelativePath(path).length())

        val bitmap = store.loadBitmap(path, 64)
        assertNotNull(bitmap)
        assertEquals(64, bitmap!!.width)
    }

    @Test
    fun `save jpg stores file and loadBitmap decodes it`() = runBlocking {
        val result = save(jpgBytes(), "image/jpeg")

        assertTrue(result is CustomIconResult.Saved)
        val path = (result as CustomIconResult.Saved).relativePath
        assertTrue(path.endsWith(".jpg"))
        assertNotNull(store.loadBitmap(path, 64))
    }

    @Test
    fun `save svg stores file and renders bitmap`() = runBlocking {
        val result = save(svgBytes(64, 32), "image/svg+xml")

        assertTrue(result is CustomIconResult.Saved)
        val path = (result as CustomIconResult.Saved).relativePath
        assertTrue(path.endsWith(".svg"))
        val bitmap = store.loadBitmap(path, 64)
        assertNotNull(bitmap)
        assertEquals(64, bitmap!!.width)
        assertEquals(32, bitmap.height)
    }

    @Test
    fun `save rejects file larger than limit by declared size`() = runBlocking {
        val bytes = pngBytes()
        val result = store.save(
            ByteArrayInputStream(bytes),
            "image/png",
            TopicIconStore.MAX_FILE_BYTES.toLong() + 1L,
        )

        assertEquals(CustomIconResult.Rejected(CustomIconError.FILE_TOO_LARGE), result)
        assertTrue(iconsDir().listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `save rejects stream larger than limit without declared size`() = runBlocking {
        val oversized = ByteArray(TopicIconStore.MAX_FILE_BYTES + 1)
        val result = store.save(ByteArrayInputStream(oversized), "image/png", declaredSizeBytes = null)

        assertEquals(CustomIconResult.Rejected(CustomIconError.FILE_TOO_LARGE), result)
        assertTrue(iconsDir().listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `save rejects raster image with dimensions over limit`() = runBlocking {
        val result = save(pngBytes(600, 10), "image/png")

        assertEquals(CustomIconResult.Rejected(CustomIconError.DIMENSIONS_TOO_LARGE), result)
    }

    @Test
    fun `save rejects svg with dimensions over limit`() = runBlocking {
        val result = save(svgBytes(1024, 1024), "image/svg+xml")

        assertEquals(CustomIconResult.Rejected(CustomIconError.DIMENSIONS_TOO_LARGE), result)
    }

    @Test
    fun `save accepts image with max dimensions`() = runBlocking {
        val result = save(pngBytes(512, 512), "image/png")

        assertTrue(result is CustomIconResult.Saved)
    }

    @Test
    fun `save rejects unsupported mime type`() = runBlocking {
        val result = save("hello".toByteArray(), "image/gif")

        assertEquals(CustomIconResult.Rejected(CustomIconError.UNSUPPORTED_TYPE), result)
    }

    @Test
    fun `save rejects invalid image bytes and empty stream`() = runBlocking {
        assertEquals(
            CustomIconResult.Rejected(CustomIconError.INVALID_IMAGE),
            save("not an image".toByteArray(), "image/png"),
        )
        assertEquals(
            CustomIconResult.Rejected(CustomIconError.INVALID_IMAGE),
            save(ByteArray(0), "image/png", declaredSize = 0L),
        )
        assertEquals(
            CustomIconResult.Rejected(CustomIconError.INVALID_IMAGE),
            save("<svg".toByteArray(), "image/svg+xml"),
        )
    }

    @Test
    fun `delete removes saved file and tolerates missing path`() = runBlocking {
        val saved = save(pngBytes(), "image/png") as CustomIconResult.Saved
        val file = store.fromRelativePath(saved.relativePath)
        assertTrue(file.exists())

        store.delete(saved.relativePath)

        assertTrue(!file.exists())
        store.delete(saved.relativePath)
        store.delete(null)
        store.delete("")
    }

    @Test
    fun `loadBitmap returns null for missing or invalid file`() = runBlocking {
        assertNull(store.loadBitmap("topic_icons/missing.png", 64))
        val invalid = File(iconsDir().apply { mkdirs() }, "broken.png")
        invalid.writeText("broken")
        assertNull(store.loadBitmap("topic_icons/broken.png", 64))
    }

    @Test
    fun `saveFromUri copies file and guesses mime from extension`() = runBlocking {
        val source = File(context.cacheDir, "picked_icon.png")
        source.writeBytes(pngBytes())

        val result = store.saveFromUri(Uri.fromFile(source))

        assertTrue("ожидался Saved, был $result", result is CustomIconResult.Saved)
        val path = (result as CustomIconResult.Saved).relativePath
        assertTrue(store.fromRelativePath(path).exists())
    }

    private fun iconsDir(): File = File(context.filesDir, TopicIconStore.TOPIC_ICONS_DIR)
}
