package com.example.amharicvideoeditor.ai

/**
 * Mirrors the exact structured EditAction schema requested for Amharic & English voice editing.
 */
data class EditAction(
    val action: String, // "trim", "set_speed", "add_text", "set_volume", "apply_filter", "export_video"
    val startMs: Long? = null,
    val endMs: Long? = null,
    val multiplier: Float? = null,
    val text: String? = null,
    val fontSize: Int? = null,
    val position: String? = null,
    val level: Float? = null,
    val filterName: String? = null,
    val resolution: String? = null, // "720p" or "1080p"
)

data class EditPlan(
    val actions: List<EditAction>,
    val summary: String,
)

sealed interface VoiceEditUiState {
    data object Idle : VoiceEditUiState
    data class Recording(val elapsedSeconds: Int = 0) : VoiceEditUiState
    data object Analyzing : VoiceEditUiState
    data class Ready(val plan: EditPlan) : VoiceEditUiState
    data class Error(val message: String) : VoiceEditUiState
}
