package com.impuls.app.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class AudioRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    val isRecording: Boolean
        get() = recorder != null

    fun start(): File {
        stopSilently()
        val dir = File(context.filesDir, "captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.m4a")

        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        try {
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(44_100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
        } catch (t: Throwable) {
            runCatching { mediaRecorder.release() }
            runCatching { file.delete() }
            throw t
        }

        recorder = mediaRecorder
        outputFile = file
        return file
    }

    fun getNormalizedAmplitude(): Float {
        val raw = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (raw / 24_000f).coerceIn(0f, 1f)
    }

    fun stop(): File? {
        val file = outputFile
        val activeRecorder = recorder
        recorder = null
        outputFile = null

        if (activeRecorder != null) {
            val stoppedCleanly = runCatching {
                activeRecorder.stop()
                true
            }.getOrDefault(false)
            runCatching { activeRecorder.release() }
            if (!stoppedCleanly || file == null || !file.exists() || file.length() == 0L) {
                file?.delete()
                return null
            }
        }
        return file
    }

    fun cancel() {
        val file = outputFile
        stopSilently()
        file?.delete()
    }

    private fun stopSilently() {
        val activeRecorder = recorder
        recorder = null
        outputFile = null
        if (activeRecorder != null) {
            runCatching { activeRecorder.stop() }
            runCatching { activeRecorder.release() }
        }
    }
}
