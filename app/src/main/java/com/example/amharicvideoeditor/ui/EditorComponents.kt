package com.example.amharicvideoeditor.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.amharicvideoeditor.domain.AspectPreset
import com.example.amharicvideoeditor.domain.CaptionPosition
import com.example.amharicvideoeditor.domain.ClipSpec
import com.example.amharicvideoeditor.domain.ExportState
import com.example.amharicvideoeditor.domain.ResolutionPreset
import com.example.amharicvideoeditor.domain.StickerPreset
import com.example.amharicvideoeditor.domain.VideoFilter
import com.example.ui.theme.CaptionColors
import com.example.ui.theme.NotoSansEthiopicFamily
import java.util.Locale

private val GeezQuickPhrases = listOf(
    "ሰላም ኢትዮጵያ",
    "መልካም ቀን",
    "እንኳን ደህና መጡ",
    "ፍቅርና ሰላም",
    "አዲስ አበባ",
)

@Composable
fun PlaybackTransportBar(
    uiState: VideoEditorUiState,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleMute: () -> Unit,
    onCycleSpeed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = uiState.clips.isNotEmpty()
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatTimecode(uiState.currentPositionMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = formatTimecode(uiState.durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Slider(
            value = if (uiState.durationMs > 0L) {
                (uiState.currentPositionMs.toFloat() / uiState.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            },
            onValueChange = { fraction ->
                onSeekTo((fraction * uiState.durationMs).toLong())
            },
            enabled = enabled && uiState.durationMs > 0L,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("timeline_scrubber"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onCycleSpeed,
                enabled = enabled,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.testTag("speed_chip"),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = String.format(Locale.US, "%.2gx", uiState.playbackSpeed),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onSeekBy(-5_000L) },
                    enabled = enabled,
                    modifier = Modifier.testTag("seek_back_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fast_rewind),
                        contentDescription = stringResource(R.string.cd_seek_back),
                        tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    onClick = onTogglePlayPause,
                    enabled = enabled,
                    shape = CircleShape,
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("play_pause_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (uiState.isPlaying) {
                            Icon(
                                painter = painterResource(R.drawable.ic_pause),
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { onSeekBy(5_000L) },
                    enabled = enabled,
                    modifier = Modifier.testTag("seek_forward_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fast_forward),
                        contentDescription = stringResource(R.string.cd_seek_forward),
                        tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            IconButton(
                onClick = onToggleMute,
                enabled = enabled,
                modifier = Modifier.testTag("mute_button"),
            ) {
                Icon(
                    painter = painterResource(if (uiState.isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_up),
                    contentDescription = stringResource(R.string.cd_toggle_mute),
                    tint = if (uiState.isMuted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun TimelineTabContent(
    uiState: VideoEditorUiState,
    onAddClipsClick: () -> Unit,
    onSelectClip: (Int) -> Unit,
    onRemoveClip: (Int) -> Unit,
    onSplitClip: () -> Unit,
    onTrimChange: (Long, Long) -> Unit,
    onToggleClipMute: () -> Unit,
    onPickMusicClick: () -> Unit,
    onClearMusic: () -> Unit,
    onOriginalVolumeChange: (Float) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Clips (${uiState.clips.size}) • ${formatTimecode(uiState.totalTimelineDurationMs)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onSplitClip,
                    enabled = uiState.selectedClip != null,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.testTag("split_clip_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_call_split),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.split_clip))
                }
                OutlinedButton(
                    onClick = onAddClipsClick,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("timeline_add_clip_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        // Low-resolution thumbnail strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            uiState.clips.forEachIndexed { index, clip ->
                ClipChipCard(
                    clip = clip,
                    thumbnail = uiState.clipThumbnails[clip.id],
                    index = index,
                    isSelected = index == uiState.selectedClipIndex,
                    onClick = { onSelectClip(index) },
                    onRemove = { onRemoveClip(index) },
                )
            }
        }

        val selected = uiState.selectedClip
        if (selected != null && selected.durationMs > 0L) {
            val endVal = (selected.endMs ?: selected.durationMs).toFloat()
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_content_cut),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Trim Selected Clip",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        FilterChip(
                            selected = selected.muted,
                            onClick = onToggleClipMute,
                            label = { Text(if (selected.muted) "Muted" else "Audio On") },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(if (selected.muted) R.drawable.ic_volume_off else R.drawable.ic_volume_up),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            modifier = Modifier.testTag("clip_mute_chip"),
                        )
                    }

                    RangeSlider(
                        value = selected.startMs.toFloat()..endVal,
                        valueRange = 0f..selected.durationMs.toFloat(),
                        onValueChange = { range ->
                            onTrimChange(range.start.toLong(), range.endInclusive.toLong())
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                        modifier = Modifier.testTag("clip_trim_slider"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "In ${formatTimecode(selected.startMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Keep ${formatTimecode(selected.effectiveDurationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Out ${formatTimecode(selected.endMs ?: selected.durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Audio Mix card (original volume + optional looping background music track)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_library_music),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Audio Mix",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (uiState.audioMix.musicUri == null) {
                        OutlinedButton(
                            onClick = onPickMusicClick,
                            modifier = Modifier.testTag("pick_music_button"),
                        ) {
                            Text(stringResource(R.string.pick_audio))
                        }
                    } else {
                        FilterChip(
                            selected = true,
                            onClick = onClearMusic,
                            label = {
                                Text(
                                    text = uiState.audioMix.musicDisplayName ?: "Music",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingIcon = {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove music", modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Clip ${(uiState.audioMix.originalVolume * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(68.dp),
                    )
                    Slider(
                        value = uiState.audioMix.originalVolume,
                        onValueChange = onOriginalVolumeChange,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (uiState.audioMix.musicUri != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Music ${(uiState.audioMix.musicVolume * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(68.dp),
                        )
                        Slider(
                            value = uiState.audioMix.musicVolume,
                            onValueChange = onMusicVolumeChange,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipChipCard(
    clip: ClipSpec,
    thumbnail: Bitmap?,
    index: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.testTag("clip_card_$index"),
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnail != null && !thumbnail.isRecycled) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = stringResource(R.string.cd_clip_thumbnail),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_video_file),
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = clip.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(96.dp),
                )
                Text(
                    text = if (clip.muted) "${formatTimecode(clip.effectiveDurationMs)} • Muted" else formatTimecode(clip.effectiveDurationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_clip_$index"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_remove_clip),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun CaptionTabContent(
    uiState: VideoEditorUiState,
    onTextChange: (String) -> Unit,
    onToggleBold: () -> Unit,
    onSizeChange: (Int) -> Unit,
    onColorChange: (Int) -> Unit,
    onPositionChange: (CaptionPosition) -> Unit,
    onToggleBackdrop: () -> Unit,
    onStickerChange: (StickerPreset) -> Unit,
    onFilterChange: (VideoFilter) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = uiState.captionText,
            onValueChange = onTextChange,
            label = { Text(stringResource(R.string.caption_label)) },
            placeholder = {
                Text(
                    text = stringResource(R.string.caption_placeholder),
                    fontFamily = NotoSansEthiopicFamily,
                )
            },
            textStyle = MaterialTheme.typography.titleMedium.copy(
                fontFamily = NotoSansEthiopicFamily,
                fontWeight = if (uiState.captionIsBold) FontWeight.Bold else FontWeight.Normal,
                fontSize = 18.sp,
            ),
            singleLine = false,
            maxLines = 2,
            trailingIcon = {
                if (uiState.captionText.isNotEmpty()) {
                    IconButton(onClick = { onTextChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = stringResource(R.string.cd_clear_caption),
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                cursorColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("caption_input"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GeezQuickPhrases.forEach { phrase ->
                FilterChip(
                    selected = uiState.captionText == phrase,
                    onClick = { onTextChange(phrase) },
                    label = {
                        Text(
                            text = phrase,
                            fontFamily = NotoSansEthiopicFamily,
                            fontSize = 13.sp,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        // Color swatches + Weight toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                CaptionColors.forEach { color ->
                    val argb = color.toArgb()
                    val selected = uiState.captionColorArgb == argb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape,
                            )
                            .clickable { onColorChange(argb) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (color == Color.White || color == Color(0xFFFFC14D)) Color.Black else Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            FilterChip(
                selected = uiState.captionIsBold,
                onClick = onToggleBold,
                label = { Text(if (uiState.captionIsBold) "Bold" else "Regular") },
                modifier = Modifier.testTag("caption_bold_chip"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Size ${uiState.captionSizePx}px",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(68.dp),
            )
            Slider(
                value = uiState.captionSizePx.toFloat(),
                valueRange = 36f..96f,
                onValueChange = { onSizeChange(it.toInt()) },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CaptionPosition.entries.forEach { pos ->
                    FilterChip(
                        selected = uiState.captionPosition == pos,
                        onClick = { onPositionChange(pos) },
                        label = { Text(pos.label) },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Pill",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                Switch(
                    checked = uiState.captionShowBackdrop,
                    onCheckedChange = { onToggleBackdrop() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            }
        }

        // Stickers row
        Text(
            text = "Sticker Overlay",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StickerPreset.entries.forEach { sticker ->
                FilterChip(
                    selected = uiState.selectedSticker == sticker,
                    onClick = { onStickerChange(sticker) },
                    label = {
                        Text(if (sticker == StickerPreset.NONE) sticker.label else "${sticker.glyph} ${sticker.label}")
                    },
                )
            }
        }

        // Color Filters row
        Text(
            text = "Color Filter",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VideoFilter.entries.forEach { filter ->
                FilterChip(
                    selected = uiState.selectedFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label) },
                )
            }
        }
    }
}

@Composable
fun ExportTabContent(
    uiState: VideoEditorUiState,
    onAspectChange: (AspectPreset) -> Unit,
    onResolutionChange: (ResolutionPreset) -> Unit,
    onExportClick: () -> Unit,
    onCancelExport: () -> Unit,
    onShareExported: () -> Unit,
    onDismissExport: () -> Unit,
) {
    val (outW, outH) = uiState.outputDimensions

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Aspect Ratio Presets
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AspectPreset.entries.forEach { preset ->
                val selected = uiState.aspectPreset == preset
                Surface(
                    onClick = { onAspectChange(preset) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = preset.ratioLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Resolution selector (720p default for mid-range speed & stability)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ResolutionPreset.entries.forEach { res ->
                val selected = uiState.resolutionPreset == res
                FilterChip(
                    selected = selected,
                    onClick = { onResolutionChange(res) },
                    label = {
                        Text(
                            if (res == ResolutionPreset.HD_720P) "720p HD (Recommended)" else "1080p Full HD"
                        )
                    },
                    modifier = Modifier.testTag("res_${res.shortEdge}"),
                )
            }
        }

        Text(
            text = "H.264 + AAC • 30 fps • ${uiState.resolutionPreset.defaultBitrateMbps} Mbps • Hardware MediaCodec",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        AnimatedVisibility(visible = uiState.exportState is ExportState.Preparing || uiState.exportState is ExportState.Exporting) {
            val exporting = uiState.exportState as? ExportState.Exporting
            val progress = exporting?.progress ?: 0f
            val engine = exporting?.engine ?: "Media3"
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (uiState.exportState is ExportState.Preparing) "Preparing export service..." else "Rendering via $engine",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    OutlinedButton(
                        onClick = onCancelExport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cancel_export_button"),
                    ) {
                        Text(stringResource(R.string.cancel_export))
                    }
                }
            }
        }

        AnimatedVisibility(visible = uiState.exportState is ExportState.Completed) {
            val completed = uiState.exportState as? ExportState.Completed
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Exported via ${completed?.engine ?: "Media3"}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.save_to_gallery),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onShareExported,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_export_button"),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.share_video))
                        }
                        OutlinedButton(onClick = onDismissExport) {
                            Text("Done")
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = uiState.exportState is ExportState.Failed) {
            val failed = uiState.exportState as? ExportState.Failed
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_error_outline),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = failed?.reason ?: "Export failed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismissExport) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss error")
                    }
                }
            }
        }

        if (uiState.exportState !is ExportState.Preparing && uiState.exportState !is ExportState.Exporting) {
            Button(
                onClick = onExportClick,
                enabled = uiState.clips.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("export_video_button"),
            ) {
                Icon(painter = painterResource(R.drawable.ic_movie), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${stringResource(R.string.export_video)} • ${outW}×${outH}",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

fun formatTimecode(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = safe / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val tenths = (safe % 1000L) / 100L
    return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
}
