package com.example.amharicvideoeditor.engine

import com.example.amharicvideoeditor.domain.ExportConfig
import com.example.amharicvideoeditor.domain.ExportState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared in-process bridge between [ExportForegroundService] and [com.example.amharicvideoeditor.ui.VideoEditorViewModel]
 * so export progress survives screen rotation and app backgrounding.
 */
object ExportCoordinator {
    @Volatile
    var pendingConfig: ExportConfig? = null

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    fun updateState(state: ExportState) {
        _exportState.value = state
    }

    fun reset() {
        pendingConfig = null
        _exportState.value = ExportState.Idle
    }
}
