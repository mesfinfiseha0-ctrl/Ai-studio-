package com.example.amharicvideoeditor.ai

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Lightweight audio recorder capturing compact 16kHz mono AAC voice commands
 * into app cacheDir (never exceeds Gemini's 20MB inline media limit).
 */
class VoiceCommandRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    fun startRecording(): Result<File> {
        stopAndDiscard()
        val target = File(context.cacheDir, "voice_cmd_${System.currentTimeMillis()}.m4a")
        return try {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(32_000)
                setAudioChannels(1)
                setMaxDuration(30_000) // Cap at 30 seconds for fast AI turnaround
                setOutputFile(target.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            outputFile = target
            Result.success(target)
        } catch (e: Exception) {
            releaseRecorder()
            target.delete()
            Result.failure(e)
        }
    }

    fun stopAndReadBytes(): Result<ByteArray> {
        val file = outputFile
        return try {
            recorder?.stop()
            releaseRecorder()
            if (file == null || !file.exists() || file.length() == 0L) {
                Result.failure(IllegalStateException("Recorded audio is empty. Please speak clearly and try again."))
            } else {
                val bytes = file.readBytes()
                file.delete()
                outputFile = null
                Result.success(bytes)
            }
        } catch (e: Exception) {
            releaseRecorder()
            file?.delete()
            outputFile = null
            Result.failure(IllegalStateException("Recording was too short. Hold or speak for at least 1 second.", e))
        }
    }

    fun stopAndDiscard() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
            // Ignored when discarding an aborted session
        } finally {
            releaseRecorder()
            outputFile?.delete()
            outputFile = null
        }
    }

    private fun releaseRecorder() {
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
    }
}
