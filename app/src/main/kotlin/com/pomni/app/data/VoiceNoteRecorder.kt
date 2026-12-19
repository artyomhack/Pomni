package com.pomni.app.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class VoiceNoteRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null
    private var startedAtMs: Long = 0L

    val isRecording: Boolean get() = recorder != null

    fun start(file: File): Boolean {
        cancel()
        return try {
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            activeFile = file
            startedAtMs = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            runCatching { recorder?.release() }
            recorder = null
            activeFile = null
            runCatching { file.delete() }
            false
        }
    }

    /** Останавливает запись и возвращает длительность в мс (или null при ошибке). */
    fun stop(): Long? {
        val r = recorder ?: return null
        val file = activeFile
        recorder = null
        activeFile = null
        val duration = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
        return try {
            r.stop()
            r.release()
            if (file != null && file.exists() && file.length() > 0) duration else null
        } catch (_: Exception) {
            runCatching { r.release() }
            file?.delete()
            null
        }
    }

    fun cancel() {
        val r = recorder
        val file = activeFile
        recorder = null
        activeFile = null
        if (r != null) {
            runCatching { r.stop() }
            runCatching { r.release() }
        }
        file?.delete()
    }

    companion object {
        const val MAX_DURATION_MS = 120_000L
    }
}
