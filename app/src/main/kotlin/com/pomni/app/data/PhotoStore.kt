package com.pomni.app.data

import android.content.Context
import java.io.File

class PhotoStore(private val context: Context) {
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

    /** Удаляет пустые файлы, оставшиеся после отменённой съёмки. */
    fun deleteEmptyPhotos() {
        File(context.filesDir, PHOTOS_DIR)
            .listFiles()
            ?.filter { it.isFile && it.length() == 0L }
            ?.forEach { it.delete() }
    }

    companion object {
        const val PHOTOS_DIR = "photos"
    }
}
