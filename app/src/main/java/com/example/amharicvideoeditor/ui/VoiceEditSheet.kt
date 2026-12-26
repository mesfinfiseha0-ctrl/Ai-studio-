package com.example.amharicvideoeditor.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.amharicvideoeditor.ai.EditAction
import com.example.amharicvideoeditor.ai.EditPlan
import com.example.amharicvideoeditor.ai.VoiceEditUiState
import com.example.ui.theme.NotoSansEthiopicFamily
import java.util.Locale

private val SampleVoiceCommands = listOf(
    "ሰላም ኢትዮጵያ የሚል ጽሁፍ ጨምር",
    "Speed 1.5x and warm gold filter",
    "Trim 0 to 5 seconds, noir filter",
    "Mute clip and export 720p",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceEditBottomSheet(
    state: VoiceEditUiState,
    onDismiss: () -> Unit,
    onStartRecording: () -> Unit,
    onStopAndAnalyze: () -> Unit,
    onSubmitTextCommand: (String) -> Unit,
    onApplyPlan: (EditPlan) -> Unit,
    onReset: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var textCommand by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_auto_awesome),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.voice_edit_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close voice edit")
                }
            }

            Text(
                text = stringResource(R.string.voice_edit_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )

            when (state) {
                is VoiceEditUiState.Idle -> {
                    Surface(
                        onClick = onStartRecording,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(76.dp)
                            .testTag("voice_record_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_mic),
                                contentDescription = "Start recording voice command",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    Text(
                        text = "Tap mic to speak (Amharic / English)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is VoiceEditUiState.Recording -> {
                    val pulse by rememberInfiniteTransition(label = "micPulse").animateFloat(
                        initialValue = 1f,
                        targetValue = 1.15f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(650),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "scale",
                    )
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .scale(pulse)
                                .background(
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.25f),
                                    shape = CircleShape,
                                )
                        )
                        Surface(
                            onClick = onStopAndAnalyze,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .size(76.dp)
                                .testTag("voice_stop_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_stop),
                                    contentDescription = "Stop recording and analyze",
                                    tint = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = String.format(Locale.US, "Listening... 00:%02d  (Tap to analyze)", state.elapsedSeconds),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                is VoiceEditUiState.Analyzing -> {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = "Converting command into edit actions...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is VoiceEditUiState.Ready -> {
                    EditPlanPreviewCard(
                        plan = state.plan,
                        onApply = { onApplyPlan(state.plan) },
                        onRetry = onReset,
                    )
                }

                is VoiceEditUiState.Error -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_error_outline),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) {
                        Text("Try Again")
                    }
                }
            }

            // Text fallback input so users can also type Amharic/English commands directly
            if (state is VoiceEditUiState.Idle || state is VoiceEditUiState.Error) {
                OutlinedTextField(
                    value = textCommand,
                    onValueChange = { textCommand = it },
                    label = { Text("Or type a command") },
                    placeholder = {
                        Text(
                            text = "ሰላም ኢትዮጵያ የሚል ጽሁፍ ጨምር",
                            fontFamily = NotoSansEthiopicFamily,
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = NotoSansEthiopicFamily,
                    ),
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                if (textCommand.isNotBlank()) {
                                    onSubmitTextCommand(textCommand.trim())
                                }
                            },
                            enabled = textCommand.isNotBlank(),
                            modifier = Modifier.testTag("voice_send_text_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Analyze text command",
                                tint = if (textCommand.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_text_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SampleVoiceCommands.forEach { sample ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                textCommand = sample
                                onSubmitTextCommand(sample)
                            },
                            label = {
                                Text(
                                    text = sample,
                                    fontFamily = NotoSansEthiopicFamily,
                                    fontSize = 12.sp,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditPlanPreviewCard(
    plan: EditPlan,
    onApply: () -> Unit,
    onRetry: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                Text(
                    text = plan.summary,
                    fontFamily = NotoSansEthiopicFamily,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (plan.actions.isEmpty()) {
                Text(
                    text = "No actionable edits detected. Try mentioning trim, speed, caption text, filter, volume, or export.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    plan.actions.forEach { action ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        ) {
                            Text(
                                text = formatActionSummary(action),
                                fontFamily = NotoSansEthiopicFamily,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Redo")
                }
                Button(
                    onClick = onApply,
                    enabled = plan.actions.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("apply_voice_plan_button"),
                ) {
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.voice_apply_actions))
                }
            }
        }
    }
}

private fun formatActionSummary(a: EditAction): String = when (a.action) {
    "trim" -> "TRIM: ${formatTimecode(a.startMs ?: 0L)} → ${a.endMs?.let { formatTimecode(it) } ?: "end"}"
    "set_speed" -> "SPEED: ${String.format(Locale.US, "%.2gx", a.multiplier ?: 1f)}"
    "add_text" -> "CAPTION: \"${a.text.orEmpty()}\"" + (a.position?.let { " ($it)" } ?: "")
    "set_volume" -> "VOLUME: ${((a.level ?: 1f) * 100).toInt()}%"
    "apply_filter" -> "FILTER: ${a.filterName ?: "original"}"
    "export_video" -> "EXPORT: ${a.resolution ?: "720p"} MP4"
    else -> a.action.uppercase(Locale.US)
}
