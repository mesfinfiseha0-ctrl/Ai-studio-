package com.example.amharicvideoeditor.engine

import android.content.Context
import androidx.media3.common.util.UnstableApi
import com.example.amharicvideoeditor.domain.ExportConfig
import com.example.amharicvideoeditor.domain.ExportState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File

/**
 * Orchestrates hardware-accelerated Media3 H.264/AAC export.
 * If a mid-range device fails at 1080p, automatically retries with a safe 720p profile
 * before reporting a clear user-facing error.
 */
@UnstableApi
class VideoExportPipeline(
    private val context: Context,
    private val media3Engine: ExportEngine,
) {
    fun export(config: ExportConfig): Flow<ExportState> = flow {
        emit(ExportState.Preparing)
        val tempFile = File(context.cacheDir, "export_${System.currentTimeMillis()}.mp4")
        try {
            val primaryLabel = "Media3 ${config.height}p"
            val primaryResult = media3Engine.export(config, tempFile) { p ->
                emit(ExportState.Exporting(p, primaryLabel))
            }
            if (primaryResult.isSuccess) {
                config.outputFile.parentFile?.mkdirs()
                tempFile.copyTo(config.outputFile, overwrite = true)
                val publishedUri = MediaStorePublisher.publishVideo(context, config.outputFile)
                emit(ExportState.Completed(config.outputFile, primaryLabel, publishedUri))
                return@flow
            }

            // Automatic safe fallback for mid-range encoders rejecting 1080p or high bitrates
            val canRetrySafe720p = maxOf(config.width, config.height) > 1280 || config.videoBitrate > 4_000_000
            if (canRetrySafe720p) {
                if (tempFile.exists()) tempFile.delete()
                val safeWidth = if (config.width > config.height) 1280 else 720
                val safeHeight = if (config.height > config.width) 1280 else 720
                val fallbackConfig = config.copy(
                    width = safeWidth,
                    height = safeHeight,
                    videoBitrate = 4_000_000,
                    fps = 30,
                )
                val fallbackLabel = "Media3 720p Safe"
                val fallbackResult = media3Engine.export(fallbackConfig, tempFile) { p ->
                    emit(ExportState.Exporting(p, fallbackLabel))
                }
                if (fallbackResult.isSuccess) {
                    config.outputFile.parentFile?.mkdirs()
                    tempFile.copyTo(config.outputFile, overwrite = true)
                    val publishedUri = MediaStorePublisher.publishVideo(context, config.outputFile)
                    emit(ExportState.Completed(config.outputFile, fallbackLabel, publishedUri))
                    return@flow
                }
            }

            val reason = primaryResult.exceptionOrNull()?.message
                ?: "Export failed. Try trimming the clip or switching to 720p."
            emit(ExportState.Failed(reason = reason, cause = primaryResult.exceptionOrNull()))
        } catch (e: CancellationException) {
            emit(ExportState.Cancelled)
            throw e
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }.flowOn(Dispatchers.IO)
}
