package com.pomni.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.provider.OpenableColumns
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

enum class CustomIconError {
    FILE_TOO_LARGE,
    DIMENSIONS_TOO_LARGE,
    UNSUPPORTED_TYPE,
    INVALID_IMAGE,
    SAVE_FAILED,
}

sealed interface CustomIconResult {
    data class Saved(val relativePath: String) : CustomIconResult
    data class Rejected(val error: CustomIconError) : CustomIconResult
}

interface TopicIconStorage {
    suspend fun saveFromUri(uri: Uri): CustomIconResult
    suspend fun loadBitmap(relativePath: String, targetPx: Int): Bitmap?
    fun delete(relativePath: String?)
}

open class TopicIconStore(private val context: Context) : TopicIconStorage {

    override suspend fun saveFromUri(uri: Uri): CustomIconResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName: String? = null
        var declaredSize: Long? = null
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        declaredSize = cursor.getLong(sizeIndex)
                    }
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        displayName = cursor.getString(nameIndex)
                    }
                }
            }
        }
        val mimeType = resolver.getType(uri) ?: mimeTypeFromName(displayName ?: uri.lastPathSegment)
        val input = try {
            resolver.openInputStream(uri)
        } catch (_: Exception) {
            null
        } ?: return@withContext CustomIconResult.Rejected(CustomIconError.SAVE_FAILED)
        input.use { save(it, mimeType.orEmpty(), declaredSize) }
    }

    open suspend fun save(
        input: InputStream,
        mimeType: String,
        declaredSizeBytes: Long? = null,
    ): CustomIconResult = withContext(Dispatchers.IO) {
        if (declaredSizeBytes != null && declaredSizeBytes > MAX_FILE_BYTES) {
            return@withContext CustomIconResult.Rejected(CustomIconError.FILE_TOO_LARGE)
        }
        val extension = extensionFor(mimeType)
            ?: return@withContext CustomIconResult.Rejected(CustomIconError.UNSUPPORTED_TYPE)
        val dir = File(context.filesDir, TOPIC_ICONS_DIR)
        if (!dir.exists() && !dir.mkdirs()) {
            return@withContext CustomIconResult.Rejected(CustomIconError.SAVE_FAILED)
        }
        val temp = File(dir, "tmp_${UUID.randomUUID()}.$extension")
        try {
            var total = 0L
            temp.outputStream().use { out ->
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_FILE_BYTES) {
                        return@withContext CustomIconResult.Rejected(CustomIconError.FILE_TOO_LARGE)
                    }
                    out.write(buffer, 0, read)
                }
            }
            if (total == 0L) {
                return@withContext CustomIconResult.Rejected(CustomIconError.INVALID_IMAGE)
            }
            val validationError = if (extension == "svg") {
                validateSvg(temp)
            } else if (!hasValidRasterMagic(temp, extension)) {
                CustomIconError.INVALID_IMAGE
            } else {
                validateRaster(temp)
            }
            if (validationError != null) {
                return@withContext CustomIconResult.Rejected(validationError)
            }
            val finalFile = File(dir, "${UUID.randomUUID()}.$extension")
            if (!temp.renameTo(finalFile)) {
                return@withContext CustomIconResult.Rejected(CustomIconError.SAVE_FAILED)
            }
            CustomIconResult.Saved("$TOPIC_ICONS_DIR/${finalFile.name}")
        } catch (_: IOException) {
            CustomIconResult.Rejected(CustomIconError.SAVE_FAILED)
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    override suspend fun loadBitmap(relativePath: String, targetPx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            val file = fromRelativePath(relativePath)
            if (!file.exists() || targetPx <= 0) return@withContext null
            if (file.extension.equals("svg", ignoreCase = true)) {
                renderSvg(file, targetPx)
            } else {
                decodeRaster(file, targetPx)
            }
        }

    override fun delete(relativePath: String?) {
        if (relativePath.isNullOrBlank()) return
        val file = fromRelativePath(relativePath)
        if (file.exists()) {
            file.delete()
        }
    }

    fun fromRelativePath(relativePath: String): File = File(context.filesDir, relativePath)

    private fun hasValidRasterMagic(file: File, extension: String): Boolean {
        val header = ByteArray(8)
        val read = try {
            file.inputStream().use { it.read(header) }
        } catch (_: IOException) {
            return false
        }
        return when (extension) {
            "png" -> read >= 8 &&
                header[0] == 0x89.toByte() &&
                header[1] == 0x50.toByte() &&
                header[2] == 0x4E.toByte() &&
                header[3] == 0x47.toByte() &&
                header[4] == 0x0D.toByte() &&
                header[5] == 0x0A.toByte() &&
                header[6] == 0x1A.toByte() &&
                header[7] == 0x0A.toByte()
            "jpg" -> read >= 3 &&
                header[0] == 0xFF.toByte() &&
                header[1] == 0xD8.toByte() &&
                header[2] == 0xFF.toByte()
            else -> false
        }
    }

    private fun validateRaster(file: File): CustomIconError? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        val width = options.outWidth
        val height = options.outHeight
        if (width <= 0 || height <= 0) return CustomIconError.INVALID_IMAGE
        if (width > MAX_DIMENSION_PX || height > MAX_DIMENSION_PX) {
            return CustomIconError.DIMENSIONS_TOO_LARGE
        }
        return null
    }

    private fun validateSvg(file: File): CustomIconError? {
        return try {
            val svg = FileInputStream(file).use { SVG.getFromInputStream(it) }
            val size = svgIntrinsicSize(svg) ?: return CustomIconError.INVALID_IMAGE
            if (size.first > MAX_DIMENSION_PX || size.second > MAX_DIMENSION_PX) {
                CustomIconError.DIMENSIONS_TOO_LARGE
            } else {
                null
            }
        } catch (_: Exception) {
            CustomIconError.INVALID_IMAGE
        }
    }

    private fun svgIntrinsicSize(svg: SVG): Pair<Float, Float>? {
        var width = svg.documentWidth
        var height = svg.documentHeight
        if (width <= 0f || height <= 0f) {
            val viewBox = svg.documentViewBox
            if (viewBox != null && viewBox.width() > 0f && viewBox.height() > 0f) {
                width = viewBox.width()
                height = viewBox.height()
            } else {
                return null
            }
        }
        return width to height
    }

    private fun decodeRaster(file: File, targetPx: Int): Bitmap? {
        if (!hasValidRasterMagic(file, file.extension.lowercase())) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (max(bounds.outWidth, bounds.outHeight) / sampleSize > targetPx) {
            sampleSize *= 2
        }
        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        )
    }

    private fun renderSvg(file: File, targetPx: Int): Bitmap? {
        return try {
            val svg = FileInputStream(file).use { SVG.getFromInputStream(it) }
            val (width, height) = svgIntrinsicSize(svg) ?: return null
            val scale = targetPx / max(width, height)
            val bitmapWidth = max(1, (width * scale).roundToInt())
            val bitmapHeight = max(1, (height * scale).roundToInt())
            val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            svg.setDocumentWidth(bitmapWidth.toFloat())
            svg.setDocumentHeight(bitmapHeight.toFloat())
            svg.renderToCanvas(canvas)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun extensionFor(mimeType: String): String? = when (mimeType.substringBefore(';').trim().lowercase()) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        "image/svg+xml" -> "svg"
        else -> null
    }

    private fun mimeTypeFromName(name: String?): String? {
        return when (name?.substringAfterLast('.', "")?.lowercase()) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "svg" -> "image/svg+xml"
            else -> null
        }
    }

    companion object {
        const val TOPIC_ICONS_DIR = "topic_icons"
        const val MAX_FILE_BYTES = 512 * 1024
        const val MAX_DIMENSION_PX = 512
    }
}
