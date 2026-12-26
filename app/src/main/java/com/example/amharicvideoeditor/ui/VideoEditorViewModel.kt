package com.example.amharicvideoeditor.ui

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import android.util.Log
import com.example.amharicvideoeditor.ai.EditPlan
import com.example.amharicvideoeditor.ai.VoiceCommandRecorder
import com.example.amharicvideoeditor.ai.VoiceEditRepository
import com.example.amharicvideoeditor.ai.VoiceEditUiState
import com.example.amharicvideoeditor.domain.AspectPreset
import com.example.amharicvideoeditor.domain.CaptionOverlayConfig
import com.example.amharicvideoeditor.domain.CaptionPosition
import com.example.amharicvideoeditor.domain.ClipSpec
import com.example.amharicvideoeditor.domain.ExportConfig
import com.example.amharicvideoeditor.domain.ResolutionPreset
import com.example.amharicvideoeditor.domain.StickerOverlayConfig
import com.example.amharicvideoeditor.domain.StickerPreset
import com.example.amharicvideoeditor.domain.VideoFilter
import com.example.amharicvideoeditor.engine.ExportCoordinator
import com.example.amharicvideoeditor.engine.ExportForegroundService
import com.example.amharicvideoeditor.engine.ThumbnailCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Manages ExoPlayer lifecycle callbacks, memory-safe thumbnail caching,
 * clip trim/split, Ge'ez caption & sticker overlays, audio mix, filters,
 * Gemini-powered Amharic/English voice editing, and Foreground Service MP4 export.
 */
@UnstableApi
class VideoEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(VideoEditorUiState())
    val uiState: StateFlow<VideoEditorUiState> = _uiState.asStateFlow()

    private val thumbnailCache = ThumbnailCache()
    private val voiceRecorder = VoiceCommandRecorder(application.applicationContext)
    private val voiceEditRepository = VoiceEditRepository()

    private var player: ExoPlayer? = null
    private var progressJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var previousVolume: Float = 1f

    init {
        viewModelScope.launch {
            ExportCoordinator.exportState.collect { exportState ->
                _uiState.update { it.copy(exportState = exportState) }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startProgressUpdates() else stopProgressUpdates()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val currentPlayer = player
            val reportedDuration = currentPlayer?.duration?.takeIf { it > 0L } ?: 0L
            _uiState.update { state ->
                val updatedClips = if (reportedDuration > 0L && state.selectedClipIndex in state.clips.indices) {
                    val clip = state.clips[state.selectedClipIndex]
                    if (clip.durationMs == 0L) {
                        state.clips.toMutableList().apply {
                            set(state.selectedClipIndex, clip.copy(durationMs = reportedDuration, endMs = reportedDuration))
                        }
                    } else {
                        state.clips
                    }
                } else {
                    state.clips
                }
                state.copy(
                    playbackState = playbackState,
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = if (reportedDuration > 0L) reportedDuration else state.durationMs,
                    clips = updatedClips,
                )
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _uiState.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }

        override fun onVolumeChanged(volume: Float) {
            _uiState.update {
                it.copy(
                    volume = volume,
                    isMuted = volume == 0f,
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Unable to play this clip. It may be corrupted or use an unsupported codec.",
                )
            }
            stopProgressUpdates()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val currentPlayer = player
            _uiState.update {
                it.copy(
                    currentPositionMs = 0L,
                    durationMs = currentPlayer?.duration?.coerceAtLeast(0L) ?: 0L,
                    errorMessage = null,
                )
            }
        }
    }

    fun attachPlayer(exoPlayer: ExoPlayer) {
        if (player === exoPlayer) return
        detachPlayer()
        player = exoPlayer.also { p ->
            p.addListener(playerListener)
            _uiState.update {
                it.copy(
                    isPlaying = p.isPlaying,
                    isBuffering = p.playbackState == Player.STATE_BUFFERING,
                    playbackState = p.playbackState,
                    currentPositionMs = p.currentPosition.coerceAtLeast(0L),
                    durationMs = p.duration.coerceAtLeast(0L),
                    playbackSpeed = p.playbackParameters.speed,
                    volume = p.volume,
                    isMuted = p.volume == 0f,
                )
            }
            _uiState.value.selectedClip?.let { loadClipIntoPlayer(it) }
            if (p.isPlaying) startProgressUpdates()
        }
    }

    fun detachPlayer() {
        stopProgressUpdates()
        player?.removeListener(playerListener)
        player = null
    }

    fun addClips(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                uris.map { uri -> readClipMetadataSafe(app, uri) }
            }
            val validClips = results.filterNotNull()
            val skippedCount = results.size - validClips.size

            if (validClips.isEmpty()) {
                _uiState.update {
                    it.copy(errorMessage = "Selected video file appears missing or corrupted. Please choose another clip.")
                }
                return@launch
            }

            val previousEmpty = _uiState.value.clips.isEmpty()
            _uiState.update { state ->
                val merged = state.clips + validClips
                val newIndex = if (previousEmpty) 0 else state.selectedClipIndex
                state.copy(
                    clips = merged,
                    selectedClipIndex = newIndex.coerceIn(0, (merged.size - 1).coerceAtLeast(0)),
                    errorMessage = if (skippedCount > 0) {
                        "$skippedCount unreadable clip(s) skipped."
                    } else {
                        null
                    },
                )
            }

            if (previousEmpty) {
                _uiState.value.selectedClip?.let { loadClipIntoPlayer(it) }
            }

            // Decode low-res 96x96 RGB_565 thumbnails asynchronously
            validClips.forEach { clip ->
                launch {
                    val bmp = thumbnailCache.loadThumbnail(app, clip.uri, clip.startMs * 1000L, targetSizePx = 96)
                    if (bmp != null) {
                        _uiState.update { s ->
                            s.copy(clipThumbnails = s.clipThumbnails + (clip.id to bmp))
                        }
                    }
                }
            }
        }
    }

    fun selectClip(index: Int) {
        val state = _uiState.value
        if (index !in state.clips.indices || index == state.selectedClipIndex) return
        _uiState.update { it.copy(selectedClipIndex = index, errorMessage = null) }
        loadClipIntoPlayer(state.clips[index])
    }

    fun removeClip(index: Int) {
        val state = _uiState.value
        if (index !in state.clips.indices) return
        val removed = state.clips[index]
        val updated = state.clips.toMutableList().apply { removeAt(index) }
        val nextIndex = if (updated.isEmpty()) 0 else index.coerceAtMost(updated.lastIndex)
        _uiState.update {
            it.copy(
                clips = updated,
                clipThumbnails = it.clipThumbnails - removed.id,
                selectedClipIndex = nextIndex,
                durationMs = if (updated.isEmpty()) 0L else it.durationMs,
                currentPositionMs = 0L,
            )
        }
        val nextClip = updated.getOrNull(nextIndex)
        if (nextClip != null) {
            loadClipIntoPlayer(nextClip)
        } else {
            player?.stop()
            player?.clearMediaItems()
        }
    }

    fun splitSelectedClipAtPlayhead() {
        val state = _uiState.value
        val idx = state.selectedClipIndex
        val clip = state.selectedClip ?: return
        val clipEnd = clip.endMs ?: clip.durationMs
        val splitPointMs = state.currentPositionMs.coerceIn(clip.startMs, clipEnd)

        if (splitPointMs <= clip.startMs + 350L || splitPointMs >= clipEnd - 350L) {
            _uiState.update {
                it.copy(errorMessage = "Move the playhead inside the clip (away from edges) to split.")
            }
            return
        }

        val firstHalf = clip.copy(endMs = splitPointMs)
        val secondHalfId = UUID.randomUUID().toString()
        val secondHalf = clip.copy(
            id = secondHalfId,
            displayName = "${clip.displayName} (2)",
            startMs = splitPointMs,
            endMs = clipEnd,
        )

        val updatedClips = state.clips.toMutableList().apply {
            set(idx, firstHalf)
            add(idx + 1, secondHalf)
        }
        _uiState.update {
            it.copy(
                clips = updatedClips,
                selectedClipIndex = idx,
                errorMessage = null,
            )
        }

        val app = getApplication<Application>()
        viewModelScope.launch {
            val bmp = thumbnailCache.loadThumbnail(app, secondHalf.uri, splitPointMs * 1000L, targetSizePx = 96)
            if (bmp != null) {
                _uiState.update { s -> s.copy(clipThumbnails = s.clipThumbnails + (secondHalfId to bmp)) }
            }
        }
    }

    fun updateSelectedClipTrim(startMs: Long, endMs: Long) {
        _uiState.update { state ->
            val idx = state.selectedClipIndex
            if (idx !in state.clips.indices) return@update state
            val clip = state.clips[idx]
            val safeStart = startMs.coerceIn(0L, (clip.durationMs - 200L).coerceAtLeast(0L))
            val safeEnd = endMs.coerceIn((safeStart + 200L).coerceAtMost(clip.durationMs), clip.durationMs.coerceAtLeast(safeStart))
            val updated = state.clips.toMutableList().apply {
                set(idx, clip.copy(startMs = safeStart, endMs = safeEnd))
            }
            state.copy(clips = updated)
        }
    }

    fun toggleSelectedClipMute() {
        _uiState.update { state ->
            val idx = state.selectedClipIndex
            if (idx !in state.clips.indices) return@update state
            val clip = state.clips[idx]
            val newMuted = !clip.muted
            val updated = state.clips.toMutableList().apply {
                set(idx, clip.copy(muted = newMuted))
            }
            player?.volume = if (newMuted) 0f else state.audioMix.originalVolume
            state.copy(clips = updated, isMuted = newMuted)
        }
    }

    private fun loadClipIntoPlayer(clip: ClipSpec) {
        val currentPlayer = player ?: return
        _uiState.update {
            it.copy(
                errorMessage = null,
                currentPositionMs = 0L,
                durationMs = clip.durationMs,
                isMuted = clip.muted,
            )
        }
        currentPlayer.setMediaItem(MediaItem.fromUri(clip.uri))
        currentPlayer.volume = if (clip.muted) 0f else _uiState.value.audioMix.originalVolume
        currentPlayer.prepare()
    }

    fun togglePlayPause() {
        val currentPlayer = player ?: return
        if (currentPlayer.isPlaying) {
            currentPlayer.pause()
        } else {
            if (currentPlayer.playbackState == Player.STATE_ENDED) {
                currentPlayer.seekTo(0L)
            }
            currentPlayer.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val currentPlayer = player ?: return
        val maxDuration = currentPlayer.duration.coerceAtLeast(0L)
        val clamped = if (maxDuration > 0L) positionMs.coerceIn(0L, maxDuration) else positionMs.coerceAtLeast(0L)
        currentPlayer.seekTo(clamped)
        _uiState.update { it.copy(currentPositionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        val currentPlayer = player ?: return
        seekTo(currentPlayer.currentPosition + deltaMs)
    }

    fun cyclePlaybackSpeed() {
        val options = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val current = _uiState.value.playbackSpeed
        val nextIndex = (options.indexOfFirst { kotlin.math.abs(it - current) < 0.05f } + 1) % options.size
        player?.setPlaybackSpeed(options[nextIndex])
    }

    fun toggleMute() {
        val currentPlayer = player ?: return
        if (currentPlayer.volume > 0f) {
            previousVolume = currentPlayer.volume
            currentPlayer.volume = 0f
        } else {
            currentPlayer.volume = if (previousVolume > 0f) previousVolume else _uiState.value.audioMix.originalVolume.coerceAtLeast(0.5f)
        }
    }

    // Audio Mix controls
    fun setBackgroundMusic(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                readDisplayNameSafe(app, uri)
            }
            if (info == null) {
                _uiState.update { it.copy(errorMessage = "Selected music file cannot be opened.") }
                return@launch
            }
            _uiState.update {
                it.copy(
                    audioMix = it.audioMix.copy(
                        musicUri = uri,
                        musicDisplayName = info,
                    ),
                    errorMessage = null,
                )
            }
        }
    }

    fun clearBackgroundMusic() {
        _uiState.update {
            it.copy(
                audioMix = it.audioMix.copy(
                    musicUri = null,
                    musicDisplayName = null,
                )
            )
        }
    }

    fun updateOriginalVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _uiState.update { it.copy(audioMix = it.audioMix.copy(originalVolume = clamped)) }
        if (_uiState.value.selectedClip?.muted != true) {
            player?.volume = clamped
        }
    }

    fun updateMusicVolume(volume: Float) {
        _uiState.update { it.copy(audioMix = it.audioMix.copy(musicVolume = volume.coerceIn(0f, 1f))) }
    }

    fun selectTab(tab: EditorTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    // Caption, Sticker, & Filter controls
    fun updateCaptionText(text: String) {
        _uiState.update { it.copy(captionText = text) }
    }

    fun toggleCaptionBold() {
        _uiState.update { it.copy(captionIsBold = !it.captionIsBold) }
    }

    fun updateCaptionSize(sizePx: Int) {
        _uiState.update { it.copy(captionSizePx = sizePx.coerceIn(32, 96)) }
    }

    fun updateCaptionColor(colorArgb: Int) {
        _uiState.update { it.copy(captionColorArgb = colorArgb) }
    }

    fun updateCaptionPosition(position: CaptionPosition) {
        _uiState.update { it.copy(captionPosition = position) }
    }

    fun toggleCaptionBackdrop() {
        _uiState.update { it.copy(captionShowBackdrop = !it.captionShowBackdrop) }
    }

    fun selectSticker(sticker: StickerPreset) {
        _uiState.update { it.copy(selectedSticker = sticker) }
    }

    fun selectFilter(filter: VideoFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    // Export config controls
    fun updateAspectPreset(preset: AspectPreset) {
        _uiState.update { it.copy(aspectPreset = preset) }
    }

    fun updateResolutionPreset(preset: ResolutionPreset) {
        _uiState.update { it.copy(resolutionPreset = preset) }
    }

    fun startExport() {
        val state = _uiState.value
        if (state.clips.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Import at least one video clip before exporting.") }
            return
        }
        player?.pause()

        val app = getApplication<Application>()
        val exportDir = File(app.filesDir, "exports").apply { mkdirs() }
        val outputFile = File(exportDir, "AmharicVideo_${System.currentTimeMillis()}.mp4")
        val (outWidth, outHeight) = state.outputDimensions

        val captions = if (state.captionText.isNotBlank()) {
            listOf(
                CaptionOverlayConfig(
                    text = state.captionText.trim(),
                    isBold = state.captionIsBold,
                    textSizePx = state.captionSizePx,
                    textColor = state.captionColorArgb,
                    anchorX = 0f,
                    anchorY = state.captionPosition.anchorY,
                    alpha = 1f,
                    showBackdrop = state.captionShowBackdrop,
                )
            )
        } else {
            emptyList()
        }

        val sticker = if (state.selectedSticker != StickerPreset.NONE) {
            StickerOverlayConfig(glyph = state.selectedSticker.glyph)
        } else {
            null
        }

        val config = ExportConfig(
            clips = state.clips,
            outputFile = outputFile,
            width = outWidth,
            height = outHeight,
            fps = 30,
            videoBitrate = state.resolutionPreset.defaultBitrateMbps * 1_000_000,
            speed = state.playbackSpeed,
            filter = state.selectedFilter,
            audioMix = state.audioMix,
            captions = captions,
            sticker = sticker,
        )

        ExportForegroundService.start(app, config)
    }

    fun cancelExport() {
        ExportForegroundService.cancel(getApplication())
    }

    fun dismissExportStatus() {
        ExportCoordinator.reset()
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    // Voice Edit (Gemini via Firebase AI Logic)
    fun openVoiceEditSheet() {
        _uiState.update { it.copy(showVoiceEditSheet = true, voiceEditState = VoiceEditUiState.Idle) }
    }

    fun closeVoiceEditSheet() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        voiceRecorder.stopAndDiscard()
        _uiState.update { it.copy(showVoiceEditSheet = false, voiceEditState = VoiceEditUiState.Idle) }
    }

    fun resetVoiceEdit() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        voiceRecorder.stopAndDiscard()
        _uiState.update { it.copy(voiceEditState = VoiceEditUiState.Idle) }
    }

    fun startVoiceRecording() {
        player?.pause()
        val result = voiceRecorder.startRecording()
        if (result.isFailure) {
            _uiState.update {
                it.copy(
                    voiceEditState = VoiceEditUiState.Error(
                        result.exceptionOrNull()?.localizedMessage ?: "Unable to access microphone."
                    )
                )
            }
            return
        }
        _uiState.update { it.copy(voiceEditState = VoiceEditUiState.Recording(0)) }
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            var seconds = 0
            while (isActive && seconds < 30) {
                delay(1_000L)
                seconds++
                _uiState.update { s ->
                    if (s.voiceEditState is VoiceEditUiState.Recording) {
                        s.copy(voiceEditState = VoiceEditUiState.Recording(seconds))
                    } else {
                        s
                    }
                }
            }
            if (_uiState.value.voiceEditState is VoiceEditUiState.Recording) {
                stopAndAnalyzeVoiceRecording()
            }
        }
    }

    fun stopAndAnalyzeVoiceRecording() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        val bytesResult = voiceRecorder.stopAndReadBytes()
        val bytes = bytesResult.getOrElse { err ->
            _uiState.update {
                it.copy(voiceEditState = VoiceEditUiState.Error(err.localizedMessage ?: "Recording failed."))
            }
            return
        }
        analyzeVoiceAudio(bytes)
    }

    private fun analyzeVoiceAudio(audioBytes: ByteArray) {
        val clipDurationMs = _uiState.value.selectedClip?.durationMs ?: _uiState.value.durationMs
        viewModelScope.launch {
            _uiState.update { it.copy(voiceEditState = VoiceEditUiState.Analyzing) }
            try {
                val plan = withContext(Dispatchers.IO) {
                    voiceEditRepository.parseVoiceAudio(
                        audioBytes = audioBytes,
                        mimeType = "audio/mp4",
                        clipDurationMs = clipDurationMs,
                    )
                }
                _uiState.update { it.copy(voiceEditState = VoiceEditUiState.Ready(plan)) }
            } catch (e: TimeoutCancellationException) {
                Log.e("VideoEditorVM", "Voice edit timed out", e)
                _uiState.update {
                    it.copy(voiceEditState = VoiceEditUiState.Error("Request timed out. Please try a shorter command."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("VideoEditorVM", "Voice edit failed", e)
                _uiState.update {
                    it.copy(voiceEditState = VoiceEditUiState.Error(e.localizedMessage ?: "Could not process voice command."))
                }
            }
        }
    }

    fun submitVoiceTextCommand(commandText: String) {
        val clipDurationMs = _uiState.value.selectedClip?.durationMs ?: _uiState.value.durationMs
        viewModelScope.launch {
            _uiState.update { it.copy(voiceEditState = VoiceEditUiState.Analyzing) }
            try {
                val plan = withContext(Dispatchers.IO) {
                    voiceEditRepository.parseTextCommand(
                        commandText = commandText,
                        clipDurationMs = clipDurationMs,
                    )
                }
                _uiState.update { it.copy(voiceEditState = VoiceEditUiState.Ready(plan)) }
            } catch (e: TimeoutCancellationException) {
                Log.e("VideoEditorVM", "Text command edit timed out", e)
                _uiState.update {
                    it.copy(voiceEditState = VoiceEditUiState.Error("Request timed out. Please try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("VideoEditorVM", "Text command edit failed", e)
                _uiState.update {
                    it.copy(voiceEditState = VoiceEditUiState.Error(e.localizedMessage ?: "Could not parse command."))
                }
            }
        }
    }

    fun applyVoiceEditPlan(plan: EditPlan) {
        var shouldExport = false
        for (action in plan.actions) {
            when (action.action) {
                "trim" -> {
                    val clip = _uiState.value.selectedClip
                    if (clip != null && clip.durationMs > 0L) {
                        val start = action.startMs ?: clip.startMs
                        val end = action.endMs ?: (clip.endMs ?: clip.durationMs)
                        updateSelectedClipTrim(start, end)
                    }
                }
                "set_speed" -> {
                    action.multiplier?.let { speed ->
                        player?.setPlaybackSpeed(speed.coerceIn(0.25f, 4.0f))
                        _uiState.update { it.copy(playbackSpeed = speed.coerceIn(0.25f, 4.0f)) }
                    }
                }
                "add_text" -> {
                    action.text?.let { updateCaptionText(it) }
                    action.fontSize?.let { updateCaptionSize(it) }
                    when (action.position?.lowercase()) {
                        "top" -> updateCaptionPosition(CaptionPosition.TOP)
                        "center" -> updateCaptionPosition(CaptionPosition.CENTER)
                        "bottom" -> updateCaptionPosition(CaptionPosition.BOTTOM)
                    }
                    selectTab(EditorTab.CAPTION)
                }
                "set_volume" -> {
                    action.level?.let { lvl -> updateOriginalVolume(lvl.coerceIn(0f, 1f)) }
                }
                "apply_filter" -> {
                    val mapped = when (action.filterName?.lowercase()) {
                        "warm_gold" -> VideoFilter.WARM_GOLD
                        "high_contrast" -> VideoFilter.HIGH_CONTRAST
                        "noir_bw" -> VideoFilter.NOIR_BW
                        "vintage" -> VideoFilter.VINTAGE
                        else -> VideoFilter.ORIGINAL
                    }
                    selectFilter(mapped)
                    selectTab(EditorTab.CAPTION)
                }
                "export_video" -> {
                    when (action.resolution) {
                        "1080p" -> updateResolutionPreset(ResolutionPreset.FULL_HD_1080P)
                        "720p" -> updateResolutionPreset(ResolutionPreset.HD_720P)
                    }
                    selectTab(EditorTab.EXPORT)
                    shouldExport = true
                }
            }
        }
        closeVoiceEditSheet()
        if (shouldExport && _uiState.value.clips.isNotEmpty()) {
            startExport()
        }
    }

    private fun startProgressUpdates() {
        if (progressJob?.isActive == true) return
        progressJob = viewModelScope.launch {
            while (isActive) {
                val currentPlayer = player
                if (currentPlayer != null) {
                    _uiState.update {
                        it.copy(
                            currentPositionMs = currentPlayer.currentPosition.coerceAtLeast(0L),
                            durationMs = currentPlayer.duration.coerceAtLeast(0L),
                        )
                    }
                }
                delay(100L)
            }
        }
    }

    private fun stopProgressUpdates() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun readDisplayNameSafe(app: Application, uri: Uri): String? {
        return try {
            app.contentResolver.openAssetFileDescriptor(uri, "r")?.use { /* verified readable */ }
                ?: return null
            var name = "Audio Track"
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        name = cursor.getString(idx) ?: name
                    }
                }
            }
            name
        } catch (_: Exception) {
            null
        }
    }

    private fun readClipMetadataSafe(app: Application, uri: Uri): ClipSpec? {
        try {
            app.contentResolver.openAssetFileDescriptor(uri, "r")?.close() ?: return null
        } catch (_: Exception) {
            return null
        }

        var displayName = "Clip"
        try {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = cursor.getString(idx) ?: "Clip"
                    }
                }
            }
        } catch (_: Exception) {
            // Keep default label
        }

        var durationMs = 0L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(app, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            return null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        return ClipSpec(
            uri = uri,
            displayName = displayName,
            durationMs = durationMs,
            startMs = 0L,
            endMs = if (durationMs > 0L) durationMs else null,
            muted = false,
        )
    }

    override fun onCleared() {
        recordingTimerJob?.cancel()
        voiceRecorder.stopAndDiscard()
        detachPlayer()
        thumbnailCache.clear()
        super.onCleared()
    }
}
