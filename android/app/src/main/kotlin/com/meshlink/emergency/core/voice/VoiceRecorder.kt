package com.meshlink.emergency.core.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.meshlink.emergency.core.models.VoiceRecordingResult
import java.io.File
import java.util.UUID

/**
 * 短语音录制（文档 4.5 节）。
 *
 * MVP 使用 Android 原生 AMR-NB 编码（低码率、设备普遍支持、无需 NDK）。
 * 文档推荐 Opus，可作为后续 NDK libopus 升级目标。
 */
class VoiceRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAt = 0L

    /** 开始录制。maxDurationSeconds 限制时长（文档 4.5.1 节）。 */
    fun startRecording(maxDurationSeconds: Int): File {
        val dir = File(context.filesDir, "voice").apply { mkdirs() }
        val file = File(dir, "voice_${UUID.randomUUID()}.amr")
        outputFile = file
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else
            @Suppress("DEPRECATION") MediaRecorder()
        r.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.AMR_NB)
            setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
            setAudioSamplingRate(8000)
            setAudioEncodingBitRate(12200)
            setMaxDuration(maxDurationSeconds * 1000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = r
        startedAt = System.currentTimeMillis()
        return file
    }

    fun stopRecording(): VoiceRecordingResult {
        val r = recorder ?: error("not recording")
        val file = outputFile ?: error("no output file")
        val duration = System.currentTimeMillis() - startedAt
        runCatching { r.stop() }
        r.release()
        recorder = null
        return VoiceRecordingResult(
            filePath = file.absolutePath,
            codec = "amr-nb",
            durationMs = duration,
            sizeBytes = file.length(),
        )
    }

    fun cancelRecording() {
        recorder?.let { runCatching { it.stop() }; it.release() }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }

    /** 读取文件为 base64（用于塞入 VoicePayload.audioPayload） */
    fun fileToBase64(filePath: String): String =
        File(filePath).readBytes().let { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) }
}
