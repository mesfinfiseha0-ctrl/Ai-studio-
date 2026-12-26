package com.example.amharicvideoeditor.engine

import com.example.amharicvideoeditor.domain.ExportConfig
import java.io.File

/**
 * Contract implemented by both [Media3ExportEngine] and [FfmpegExportEngine].
 */
interface ExportEngine {
    suspend fun export(
        config: ExportConfig,
        outputFile: File,
        onProgress: suspend (Float) -> Unit,
    ): Result<File>
}
