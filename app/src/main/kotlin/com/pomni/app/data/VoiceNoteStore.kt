package com.pomni.app.data

import android.content.Context
import java.io.File
import java.util.UUID

class VoiceNoteStore(private val context: Context) {

    fun newFile(): File {
        val dir = File(context.filesDir, VOICE_NOTES_DIR)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "voice_${UUID.randomUUID()}.m4a")
    }

    fun toRelativePath(file: File): String = "$VOICE_NOTES_DIR/${file.name}"

    fun fromRelativePath(path: String): File = File(context.filesDir, path)

    fun delete(relativePath: String?) {
        if (relativePath.isNullOrBlank()) return
        val file = fromRelativePath(relativePath)
        if (file.exists()) file.delete()
    }

    companion object {
        const val VOICE_NOTES_DIR = "voice_notes"
    }
}
