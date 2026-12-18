package com.adoktl.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.adoktl.ui.i18n.LocalStrings

enum class TexturePromptChoice {
    COMPRESS,
    KEEP_ORIGINAL,
    CANCEL
}

data class TextureCompressionPrompt(
    val estimatedVramMb: Int,
    val compressedVramMb: Int,
    val availableVramMb: Int?,
    val availableRamMb: Int,
    val imageCount: Int,
    val maxWidth: Int,
    val maxHeight: Int,
    val targetMaxEdge: Int,
    val exceedsHardwareMaxTextureSize: Boolean = false
)

data class LevelLoadState(
    val visible: Boolean = false,
    val progress: Float = 0f,
    val stage: String = "",
    val detail: String = "",
    val error: String? = null,
    val texturePrompt: TextureCompressionPrompt? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LevelLoadingDialog(
    state: LevelLoadState,
    onDismissError: () -> Unit = {},
    onTexturePromptChoice: (TexturePromptChoice) -> Unit = {}
) {
    if (!state.visible) return

    val strings = LocalStrings.current
    val hasError = state.error != null
    val prompt = state.texturePrompt
    val hasPrompt = !hasError && prompt != null
    Dialog(
        onDismissRequest = {
            when {
                hasError -> onDismissError()
                hasPrompt -> onTexturePromptChoice(TexturePromptChoice.CANCEL)
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = hasError || hasPrompt,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = AlertDialogDefaults.TonalElevation,
            modifier = Modifier.widthIn(min = 340.dp, max = 480.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when {
                        hasError -> {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        hasPrompt -> {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        else -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = when {
                            hasError -> strings.loadFailed
                            hasPrompt -> strings.vramWarningTitle
                            else -> strings.loadingLevel
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (hasPrompt && prompt != null) {
                        Text(
                            text = strings.vramWarningBody(
                                prompt.estimatedVramMb,
                                prompt.compressedVramMb,
                                prompt.imageCount,
                                prompt.maxWidth,
                                prompt.maxHeight,
                                prompt.targetMaxEdge,
                                prompt.availableVramMb,
                                prompt.availableRamMb,
                                prompt.exceedsHardwareMaxTextureSize
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(onClick = { onTexturePromptChoice(TexturePromptChoice.CANCEL) }) {
                                Text(strings.cancel, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(onClick = { onTexturePromptChoice(TexturePromptChoice.KEEP_ORIGINAL) }) {
                                Text(strings.vramKeepOriginal, maxLines = 1, softWrap = false)
                            }
                            Button(onClick = { onTexturePromptChoice(TexturePromptChoice.COMPRESS) }) {
                                Text(strings.vramCompressContinue, maxLines = 1, softWrap = false)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (state.stage.isBlank()) strings.preparing else strings.localizeLoadStage(state.stage),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (state.detail.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.widthIn(max = 175.dp)
                                ) {
                                    Text(
                                        text = strings.localizeLoadDetail(state.detail),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (hasError) {
                            Text(
                                text = state.error ?: strings.unknownError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                FilledTonalButton(onClick = onDismissError) {
                                    Text(strings.back)
                                }
                            }
                        } else {
                            val animatedProgress by animateFloatAsState(
                                targetValue = state.progress.coerceIn(0f, 1f),
                                animationSpec = tween(durationMillis = 180)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = strings.progressLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${(animatedProgress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }

                            Text(
                                text = strings.loadingTip,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                }
            }
        }
    }
}
