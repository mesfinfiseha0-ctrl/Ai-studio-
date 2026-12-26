package com.example.amharicvideoeditor.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.Player
import com.example.amharicvideoeditor.ai.VoiceEditUiState
import com.example.amharicvideoeditor.domain.AspectPreset
import com.example.amharicvideoeditor.domain.AudioMixConfig
import com.example.amharicvideoeditor.domain.CaptionPosition
import com.example.amharicvideoeditor.domain.ClipSpec
import com.example.amharicvideoeditor.domain.ExportState
import com.example.amharicvideoeditor.domain.ResolutionPreset
import com.example.amharicvideoeditor.domain.StickerPreset
import com.example.amharicvideoeditor.domain.VideoFilter

enum class EditorTab(val label: String) {
    TIMELINE("Timeline"),
    CAPTION("Ge'ez & FX"),
    EXPORT("Export"),
}

/**
 * Immutable UI state snapshot observed by Jetpack Compose.
 */
data class VideoEditorUiState(
    // Playback
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val errorMessage: String? = null,

    // Timeline clips & memory-safe thumbnails
    val clips: List<ClipSpec> = emptyList(),
    val clipThumbnails: Map<String, Bitmap> = emptyMap(),
    val selectedClipIndex: Int = 0,
    val activeTab: EditorTab = EditorTab.TIMELINE,

    // Audio mix
    val audioMix: AudioMixConfig = AudioMixConfig(),

    // Amharic / Ge'ez caption overlay
    val captionText: String = "",
    val captionIsBold: Boolean = true,
    val captionSizePx: Int = 56,
    val captionColorArgb: Int = Color.White.toArgb(),
    val captionPosition: CaptionPosition = CaptionPosition.BOTTOM,
    val captionShowBackdrop: Boolean = true,

    // Stickers & basic filters
    val selectedSticker: StickerPreset = StickerPreset.NONE,
    val selectedFilter: VideoFilter = VideoFilter.ORIGINAL,

    // Export configuration (defaults to 720p H.264 30fps for mid-range stability)
    val aspectPreset: AspectPreset = AspectPreset.PORTRAIT_9_16,
    val resolutionPreset: ResolutionPreset = ResolutionPreset.HD_720P,
    val exportState: ExportState = ExportState.Idle,

    // Voice Edit (Gemini via Firebase AI Logic)
    val showVoiceEditSheet: Boolean = false,
    val voiceEditState: VoiceEditUiState = VoiceEditUiState.Idle,
) {
    val selectedClip: ClipSpec?
        get() = clips.getOrNull(selectedClipIndex)

    val totalTimelineDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }

    val outputDimensions: Pair<Int, Int>
        get() = aspectPreset.dimensions(resolutionPreset)
}
