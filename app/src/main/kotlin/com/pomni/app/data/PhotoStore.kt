package com.pomni.app.data

import android.content.Context
import java.io.File
import java.time.Clock

class PhotoStore(
    private val context: Context,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    fun newPhotoFile(reminderId: Long, nowUtc: Long): File {
        val photosDir = File(context.filesDir, PHOTOS_DIR)
        if (!photosDir.exists()) {
            photosDir.mkdirs()
        }
        val file = File(photosDir, "reminder_${reminderId}_${nowUtc}.jpg")
        if (!file.exists()) {
            file.createNewFile()
        }
        return file
    }

    fun toRelativePath(file: File): String = "$PHOTOS_DIR/${file.name}"

    fun fromRelativePath(path: String): File = File(context.filesDir, path)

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
