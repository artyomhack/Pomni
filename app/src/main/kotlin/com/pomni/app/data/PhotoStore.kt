package com.pomni.app.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.time.Clock

const val MAX_COMPLETION_PHOTOS = 5

fun normalizeCompletionPhotoPaths(paths: List<String>): List<String> =
    paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

class PhotoStore(
    private val context: Context,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    fun newPhotoFile(reminderId: Long, nowUtc: Long): File {
        val photosDir = photosDir()
        var suffix = 0
        var file = File(photosDir, "reminder_${reminderId}_${nowUtc}.jpg")
        while (file.exists()) {
            suffix++
            file = File(photosDir, "reminder_${reminderId}_${nowUtc}_$suffix.jpg")
        }
        file.createNewFile()
        return file
    }

    private fun newImportedFile(reminderId: Long, nowUtc: Long, extension: String): File {
        val photosDir = photosDir()
        val safeExtension = extension.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "jpg" }
        var suffix = 0
        var file = File(photosDir, "import_${reminderId}_${nowUtc}.$safeExtension")
        while (file.exists()) {
            suffix++
            file = File(photosDir, "import_${reminderId}_${nowUtc}_$suffix.$safeExtension")
        }
        file.createNewFile()
        return file
    }

    /** Копирует выбранное в галерее изображение в приватное хранилище приложения без пережатия. */
    fun importFromUri(reminderId: Long, uri: Uri, nowUtc: Long): File? {
        val resolver = context.contentResolver
        val extension = when (resolver.getType(uri)?.lowercase()) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/heic", "image/heif" -> "heic"
            else -> "jpg"
        }
        val file = newImportedFile(reminderId, nowUtc, extension)
        return try {
            val input = resolver.openInputStream(uri) ?: run {
                file.delete()
                return null
            }
            input.use { source ->
                file.outputStream().use { target -> source.copyTo(target) }
            }
            if (file.length() <= 0L) {
                file.delete()
                null
            } else {
                file
            }
        } catch (_: Exception) {
            file.delete()
            null
        }
    }

    /** Сохраняет фото напоминания в галерею устройства (Pictures/Pomni). */
    fun saveToGallery(relativePath: String): Boolean {
        val file = fromRelativePath(relativePath)
        if (!file.exists() || file.length() == 0L) return false
        val mime = mimeTypeFor(file.name)
        val extension = file.extension.lowercase().ifEmpty { "jpg" }
        val displayName = "pomni_${clock.millis()}.$extension"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToGalleryViaMediaStore(file, displayName, mime)
        } else {
            saveToGalleryLegacy(file, displayName, mime)
        }
    }

    private fun saveToGalleryViaMediaStore(file: File, displayName: String, mime: String): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Pomni")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return false
        return try {
            val output = resolver.openOutputStream(uri) ?: return false
            output.use { target ->
                file.inputStream().use { source -> source.copyTo(target) }
            }
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            true
        } catch (_: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun saveToGalleryLegacy(file: File, displayName: String, mime: String): Boolean {
        return try {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Pomni")
            if (!dir.exists() && !dir.mkdirs()) return false
            val target = File(dir, displayName)
            file.copyTo(target, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mime), null)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "heic", "heif" -> "image/heic"
        else -> "image/jpeg"
    }

    private fun photosDir(): File {
        val photosDir = File(context.filesDir, PHOTOS_DIR)
        if (!photosDir.exists()) {
            photosDir.mkdirs()
        }
        return photosDir
    }

    fun toRelativePath(file: File): String = "$PHOTOS_DIR/${file.name}"

    fun fromRelativePath(path: String): File = File(context.filesDir, path)

    fun delete(relativePath: String): Boolean = fromRelativePath(relativePath).delete()

    /**
     * Удаляет пустые файлы, оставшиеся после отменённой съёмки.
     * Свежие пустые файлы не трогает — это может быть файл ожидающей съёмки.
     */
    fun deleteEmptyPhotos() {
        val cutoff = clock.millis() - EMPTY_PHOTO_MIN_AGE_MS
        File(context.filesDir, PHOTOS_DIR)
            .listFiles()
            ?.filter { it.isFile && it.length() == 0L && it.lastModified() < cutoff }
            ?.forEach { it.delete() }
    }

    companion object {
        const val PHOTOS_DIR = "photos"
        private const val EMPTY_PHOTO_MIN_AGE_MS = 3_600_000L
    }
}
