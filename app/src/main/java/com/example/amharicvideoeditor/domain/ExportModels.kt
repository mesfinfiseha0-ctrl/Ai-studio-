package com.example.amharicvideoeditor.domain

import android.graphics.Color
import android.net.Uri
import java.io.File
import java.util.UUID

/**
 * Immutable specification for a single trimmed/split clip in the timeline.
 */
data class ClipSpec(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val displayName: String = "Clip",
    val durationMs: Long = 0L,
    val startMs: Long = 0L,
    val endMs: Long? = null,
    val muted: Boolean = false,
) {
    val effectiveDurationMs: Long
        get() {
            val end = endMs ?: durationMs
            return (end - startMs).coerceAtLeast(0L)
        }
}

/**
 * Output resolution preset — defaults to 720p for speed and thermal stability on mid-range devices.
 */
enum class ResolutionPreset(
    val label: String,
    val shortEdge: Int,
    val defaultBitrateMbps: Int,
) {
    HD_720P(label = "720p HD", shortEdge = 720, defaultBitrateMbps = 5),
    FULL_HD_1080P(label = "1080p FHD", shortEdge = 1080, defaultBitrateMbps = 8),
}

enum class AspectPreset(
    val label: String,
    val ratioLabel: String,
) {
    PORTRAIT_9_16(label = "Reel", ratioLabel = "9:16"),
    SQUARE_1_1(label = "Feed", ratioLabel = "1:1"),
    LANDSCAPE_16_9(label = "Cinema", ratioLabel = "16:9");

    fun dimensions(resolution: ResolutionPreset): Pair<Int, Int> = when (this) {
        PORTRAIT_9_16 -> if (resolution == ResolutionPreset.HD_720P) 720 to 1280 else 1080 to 1920
        SQUARE_1_1 -> resolution.shortEdge to resolution.shortEdge
        LANDSCAPE_16_9 -> if (resolution == ResolutionPreset.HD_720P) 1280 to 720 else 1920 to 1080
    }
}

enum class CaptionPosition(
    val label: String,
    val anchorY: Float,
) {
    TOP("Top", 0.68f),
    CENTER("Center", 0f),
    BOTTOM("Lower", -0.64f),
}

/**
 * Built-in lightweight GL filters supported by Media3 Effect.
 */
enum class VideoFilter(val label: String) {
    ORIGINAL("Original"),
    WARM_GOLD("Warm Gold"),
    HIGH_CONTRAST("Punchy"),
    NOIR_BW("Noir B&W"),
    VINTAGE("Vintage"),
}

/**
 * Built-in sticker badges rendered cleanly via StaticLayout BitmapOverlay.
 */
enum class StickerPreset(val label: String, val glyph: String) {
    NONE("None", ""),
    ETHIOPIA("Flag", "\uD83C\uDDEA\uD83C\uDDF9"),
    COFFEE("Buna", "☕"),
    STAR("Star", "⭐"),
    HEART("Love", "❤️"),
    SPARKLE("Spark", "✨"),
    MUSIC("Music", "\uD83C\uDFB5"),
}

/**
 * Immutable configuration for a Ge'ez / Amharic text overlay rendered over the video frame.
 */
data class CaptionOverlayConfig(
    val text: String,
    val isBold: Boolean = true,
    val textSizePx: Int = 56,
    val textColor: Int = Color.WHITE,
    val anchorX: Float = 0f,
    val anchorY: Float = -0.64f,
    val alpha: Float = 1f,
    val showBackdrop: Boolean = true,
)

/**
 * Optional sticker overlay rendered with generous padding via BitmapOverlay.
 */
data class StickerOverlayConfig(
    val glyph: String,
    val sizePx: Int = 88,
    val anchorX: Float = 0.68f,
    val anchorY: Float = 0.65f,
    val alpha: Float = 1f,
)

/**
 * Audio mix settings combining original clip audio with an optional external music track.
 */
data class AudioMixConfig(
    val originalVolume: Float = 1f,
    val musicUri: Uri? = null,
    val musicDisplayName: String? = null,
    val musicVolume: Float = 0.6f,
)

/**
 * Complete immutable export request passed into [com.example.amharicvideoeditor.engine.VideoExportPipeline].
 */
data class ExportConfig(
    val clips: List<ClipSpec>,
    val outputFile: File,
    val width: Int = 720,
    val height: Int = 1280,
    val fps: Int = 30,
    val videoBitrate: Int = 5_000_000,
    val speed: Float = 1f,
    val filter: VideoFilter = VideoFilter.ORIGINAL,
    val audioMix: AudioMixConfig = AudioMixConfig(),
    val captions: List<CaptionOverlayConfig> = emptyList(),
    val sticker: StickerOverlayConfig? = null,
)

/**
 * Real-time state emitted by the Media3 export pipeline and foreground service.
 */
sealed interface ExportState {
    data object Idle : ExportState
    data object Preparing : ExportState
    data class Exporting(val progress: Float, val engine: String) : ExportState
    data class Completed(
        val outputFile: File,
        val engine: String,
        val mediaStoreUri: Uri? = null,
    ) : ExportState
    data class Failed(val reason: String, val cause: Throwable? = null) : ExportState
    data object Cancelled : ExportState
}
