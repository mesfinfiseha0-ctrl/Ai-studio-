package com.example.amharicvideoeditor.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.amharicvideoeditor.domain.CaptionPosition
import com.example.amharicvideoeditor.domain.ExportState
import com.example.amharicvideoeditor.domain.StickerPreset
import com.example.amharicvideoeditor.domain.VideoFilter
import com.example.ui.theme.NotoSansEthiopicFamily

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoEditorScreen(
    viewModel: VideoEditorViewModel,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Defer ExoPlayer allocation until a video clip is actually imported for instant cold launch
    val hasClips = uiState.clips.isNotEmpty()
    val exoPlayer = remember(hasClips) {
        if (hasClips) ExoPlayer.Builder(context).build() else null
    }

    DisposableEffect(exoPlayer) {
        if (exoPlayer != null) {
            viewModel.attachPlayer(exoPlayer)
        }
        onDispose {
            if (exoPlayer != null) {
                viewModel.detachPlayer()
                exoPlayer.release()
            }
        }
    }

    // Zero-permission Android Photo Picker (Google Play Policy compliant)
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addClips(uris)
        }
    }

    // Zero-permission SAF picker for optional background music track
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.setBackgroundMusic(uri)
        }
    }

    // Runtime RECORD_AUDIO permission for Voice Edit mic recording
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startVoiceRecording()
        }
    }

    val startRecordingWithPermissionCheck = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            viewModel.startVoiceRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Android 13+ notification permission so foreground export progress appears cleanly
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        // Proceed with export regardless; foreground service handles both granted & denied states
        viewModel.startExport()
    }

    val startExportWithPermissionCheck = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startExport()
        }
    }

    val launchVideoPicker = {
        videoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }

    val launchAudioPicker = {
        audioPickerLauncher.launch(arrayOf("audio/*"))
    }

    val shareExportedVideo = {
        val completed = uiState.exportState as? ExportState.Completed
        if (completed != null) {
            val shareUri = completed.mediaStoreUri ?: FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                completed.outputFile,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Video"))
        }
    }

    if (uiState.showVoiceEditSheet) {
        VoiceEditBottomSheet(
            state = uiState.voiceEditState,
            onDismiss = viewModel::closeVoiceEditSheet,
            onStartRecording = startRecordingWithPermissionCheck,
            onStopAndAnalyze = viewModel::stopAndAnalyzeVoiceRecording,
            onSubmitTextCommand = viewModel::submitVoiceTextCommand,
            onApplyPlan = viewModel::applyVoiceEditPlan,
            onReset = viewModel::resetVoiceEdit,
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            StudioTopBar(
                hasClips = uiState.clips.isNotEmpty(),
                isExporting = uiState.exportState is ExportState.Exporting || uiState.exportState is ExportState.Preparing,
                onVoiceEditClick = viewModel::openVoiceEditSheet,
                onImportClick = launchVideoPicker,
                onQuickExportClick = {
                    viewModel.selectTab(EditorTab.EXPORT)
                    startExportWithPermissionCheck()
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VideoPreviewStage(
                    uiState = uiState,
                    exoPlayer = exoPlayer,
                    onImportClick = launchVideoPicker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )

                uiState.errorMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = msg,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = viewModel::clearError) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss message",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }

                if (uiState.clips.isNotEmpty()) {
                    PlaybackTransportBar(
                        uiState = uiState,
                        onSeekTo = viewModel::seekTo,
                        onSeekBy = viewModel::seekBy,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onToggleMute = viewModel::toggleMute,
                        onCycleSpeed = viewModel::cyclePlaybackSpeed,
                    )

                    Surface(
                        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        Column {
                            TabRow(
                                selectedTabIndex = uiState.activeTab.ordinal,
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.primary,
                                indicator = { tabPositions ->
                                    TabRowDefaults.SecondaryIndicator(
                                        modifier = Modifier.tabIndicatorOffset(tabPositions[uiState.activeTab.ordinal]),
                                        color = MaterialTheme.colorScheme.primary,
                                        height = 2.5.dp,
                                    )
                                },
                            ) {
                                EditorTab.entries.forEach { tab ->
                                    val iconRes = when (tab) {
                                        EditorTab.TIMELINE -> R.drawable.ic_tune
                                        EditorTab.CAPTION -> R.drawable.ic_subtitles
                                        EditorTab.EXPORT -> R.drawable.ic_download
                                    }
                                    Tab(
                                        selected = uiState.activeTab == tab,
                                        onClick = { viewModel.selectTab(tab) },
                                        text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                                        icon = { Icon(painter = painterResource(iconRes), contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        selectedContentColor = MaterialTheme.colorScheme.primary,
                                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp),
                            ) {
                                when (uiState.activeTab) {
                                    EditorTab.TIMELINE -> TimelineTabContent(
                                        uiState = uiState,
                                        onAddClipsClick = launchVideoPicker,
                                        onSelectClip = viewModel::selectClip,
                                        onRemoveClip = viewModel::removeClip,
                                        onSplitClip = viewModel::splitSelectedClipAtPlayhead,
                                        onTrimChange = viewModel::updateSelectedClipTrim,
                                        onToggleClipMute = viewModel::toggleSelectedClipMute,
                                        onPickMusicClick = launchAudioPicker,
                                        onClearMusic = viewModel::clearBackgroundMusic,
                                        onOriginalVolumeChange = viewModel::updateOriginalVolume,
                                        onMusicVolumeChange = viewModel::updateMusicVolume,
                                    )

                                    EditorTab.CAPTION -> CaptionTabContent(
                                        uiState = uiState,
                                        onTextChange = viewModel::updateCaptionText,
                                        onToggleBold = viewModel::toggleCaptionBold,
                                        onSizeChange = viewModel::updateCaptionSize,
                                        onColorChange = viewModel::updateCaptionColor,
                                        onPositionChange = viewModel::updateCaptionPosition,
                                        onToggleBackdrop = viewModel::toggleCaptionBackdrop,
                                        onStickerChange = viewModel::selectSticker,
                                        onFilterChange = viewModel::selectFilter,
                                    )

                                    EditorTab.EXPORT -> ExportTabContent(
                                        uiState = uiState,
                                        onAspectChange = viewModel::updateAspectPreset,
                                        onResolutionChange = viewModel::updateResolutionPreset,
                                        onExportClick = startExportWithPermissionCheck,
                                        onCancelExport = viewModel::cancelExport,
                                        onShareExported = shareExportedVideo,
                                        onDismissExport = viewModel::dismissExportStatus,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioTopBar(
    hasClips: Boolean,
    isExporting: Boolean,
    onVoiceEditClick: () -> Unit,
    onImportClick: () -> Unit,
    onQuickExportClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "ፊ",
                        fontFamily = NotoSansEthiopicFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.brand_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onVoiceEditClick,
                modifier = Modifier.testTag("header_voice_edit_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mic),
                    contentDescription = stringResource(R.string.cd_voice_edit),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            IconButton(
                onClick = onImportClick,
                modifier = Modifier.testTag("header_import_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add_photo),
                    contentDescription = stringResource(R.string.cd_pick_video),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (hasClips) {
                Button(
                    onClick = onQuickExportClick,
                    enabled = !isExporting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("header_export_button"),
                ) {
                    Text(
                        text = if (isExporting) "..." else "Export",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoPreviewStage(
    uiState: VideoEditorUiState,
    exoPlayer: ExoPlayer?,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (uiState.clips.isEmpty() || exoPlayer == null) {
                Image(
                    painter = painterResource(R.drawable.editor_empty_hero_1798272684920),
                    contentDescription = stringResource(R.string.cd_hero_backdrop),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.28f),
                                    Color.Black.copy(alpha = 0.72f),
                                    Color.Black.copy(alpha = 0.88f),
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    ) {
                        Text(
                            text = "ሰላም • FIDEL CUT",
                            fontFamily = NotoSansEthiopicFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.empty_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onImportClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("empty_import_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_video_library),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.import_video),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            player = exoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Subtle live preview tint approximating selected filter
                val filterTint = when (uiState.selectedFilter) {
                    VideoFilter.ORIGINAL -> Color.Transparent
                    VideoFilter.WARM_GOLD -> Color(0x28F5A623)
                    VideoFilter.HIGH_CONTRAST -> Color(0x18000000)
                    VideoFilter.NOIR_BW -> Color(0x55222222)
                    VideoFilter.VINTAGE -> Color(0x308C6A3E)
                }
                if (filterTint != Color.Transparent) {
                    Box(modifier = Modifier.fillMaxSize().background(filterTint))
                }

                // Top status badges
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.58f),
                    ) {
                        Text(
                            text = "${uiState.aspectPreset.ratioLabel} • ${uiState.resolutionPreset.shortEdge}p",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    if (uiState.selectedFilter != VideoFilter.ORIGINAL) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.58f),
                        ) {
                            Text(
                                text = uiState.selectedFilter.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                // Sticker overlay preview
                if (uiState.selectedSticker != StickerPreset.NONE) {
                    Text(
                        text = uiState.selectedSticker.glyph,
                        fontSize = 34.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 18.dp, end = 20.dp),
                    )
                }

                // Live Amharic / Ge'ez caption preview matching StaticLayout BitmapOverlay export
                if (uiState.captionText.isNotBlank()) {
                    val captionAlignment = when (uiState.captionPosition) {
                        CaptionPosition.TOP -> Alignment.TopCenter
                        CaptionPosition.CENTER -> Alignment.Center
                        CaptionPosition.BOTTOM -> Alignment.BottomCenter
                    }
                    val captionPadding = when (uiState.captionPosition) {
                        CaptionPosition.TOP -> Modifier.padding(top = 44.dp, start = 20.dp, end = 20.dp)
                        CaptionPosition.CENTER -> Modifier.padding(horizontal = 20.dp)
                        CaptionPosition.BOTTOM -> Modifier.padding(bottom = 26.dp, start = 20.dp, end = 20.dp)
                    }
                    val previewSp = (uiState.captionSizePx * 0.36f).coerceIn(14f, 34f).sp

                    Box(
                        modifier = Modifier
                            .align(captionAlignment)
                            .then(captionPadding)
                            .then(
                                if (uiState.captionShowBackdrop) {
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black.copy(alpha = 0.68f))
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                } else {
                                    Modifier
                                }
                            ),
                    ) {
                        Text(
                            text = uiState.captionText,
                            fontFamily = NotoSansEthiopicFamily,
                            fontWeight = if (uiState.captionIsBold) FontWeight.Bold else FontWeight.Normal,
                            fontSize = previewSp,
                            color = Color(uiState.captionColorArgb),
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                if (uiState.isBuffering) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
        }
    }
}
