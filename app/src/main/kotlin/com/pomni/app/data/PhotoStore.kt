package com.pomni.app.data

import android.content.Context
import java.io.File

class PhotoStore(context: Context) {
    fun newPhotoFile(reminderId: Long, nowUtc: Long): File = TODO()

    fun toRelativePath(file: File): String = TODO()

    fun fromRelativePath(path: String): File = TODO()
}
