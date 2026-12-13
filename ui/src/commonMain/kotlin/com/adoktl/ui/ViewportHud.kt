package com.adoktl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.adoktl.play.HitMargin
import com.adoktl.play.PlayState
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.theme.FpsGoodColor
import com.adoktl.ui.theme.FpsLowColor
import com.adoktl.ui.theme.FpsWarnColor
import kotlin.math.roundToInt

data class SessionHudState(
    val timeInLevel: Double = 0.0,
    val totalDuration: Double = 0.0,
    val currentTile: Int = 0,
    val totalTiles: Int = 0,
    val combo: Int = 0,
    val score: Int = 0,
    val state: PlayState = PlayState.IDLE,
    val bpm: Double = 100.0,
    val judgment: HitMargin? = null,
    val manualMode: Boolean = false,
    val planetCount: Int = 2,
    val fps: Float = 0f,
    val frameMs: Float = 0f
)

@Composable
fun TopViewportHud(
    hud: SessionHudState,
    ready: Boolean,
    showDetailedStats: Boolean,
    onResetCamera: () -> Unit,
    showPreviewHint: Boolean = true
) {
    val strings = LocalStrings.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FpsBadge(
                fps = hud.fps,
                frameMs = hud.frameMs,
                fpsUnit = strings.fpsUnit,
                showDetailedStats = showDetailedStats
            )

            val (stateText, stateContainer, stateContent) = when (hud.state) {
                PlayState.IDLE -> Triple(
                    strings.statePreview,
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer
                )
                PlayState.PLAYING -> Triple(
                    strings.statePlaying,
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.onPrimaryContainer
                )
                PlayState.PAUSED -> Triple(
                    strings.statePaused,
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer
                )
                PlayState.FINISHED, PlayState.DEAD -> Triple(
                    if (hud.state == PlayState.DEAD) strings.stateDead else strings.stateFinished,
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Surface(
                shape = MaterialTheme.shapes.small,
                color = stateContainer,
                contentColor = stateContent
            ) {
                Text(
                    text = stateText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (ready) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val bpmRounded = (hud.bpm * 10.0).roundToInt() / 10.0
                        Text(
                            text = "$bpmRounded ${strings.bpmUnit}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.tileCounter(hud.currentTile, hud.totalTiles),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (hud.planetCount > 2) {
                            val dotColors = intArrayOf(
                                0xFFFF3B30.toInt(),
                                0xFF3378FF.toInt(),
                                0xFF4DB300.toInt(),
                                0xFFFFCC00.toInt(),
                                0xFFB31AFF.toInt(),
                                0xFFFF1AB3.toInt(),
                                0xFFFF661A.toInt(),
                                0xFF1ACCE6.toInt()
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val shown = hud.planetCount.coerceIn(2, 8)
                                for (idx in 0 until shown) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(Color(dotColors[idx]), CircleShape)
                                    )
                                }
                                Text(
                                    text = strings.multiPlanetBadge(hud.planetCount),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        if (hud.combo > 0) {
                            Text(
                                text = "${hud.combo}x",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }

                val j = hud.judgment
                if (j != null && hud.state == PlayState.PLAYING) {
                    val (jText, jColor) = when (j) {
                        HitMargin.Perfect -> strings.judgePerfect to FpsGoodColor
                        HitMargin.EarlyPerfect -> strings.judgeEarlyPerfect to Color(0xFFB9F6CA)
                        HitMargin.LatePerfect -> strings.judgeLatePerfect to Color(0xFFB9F6CA)
                        HitMargin.VeryEarly -> strings.judgeEarly to FpsWarnColor
                        HitMargin.VeryLate -> strings.judgeLate to FpsWarnColor
                        HitMargin.TooEarly -> strings.judgeTooEarly to FpsLowColor
                        HitMargin.TooLate -> strings.judgeMissed to FpsLowColor
                        HitMargin.FailMiss, HitMargin.FailOverload, HitMargin.Multipress, HitMargin.OverPress -> strings.judgeFail to FpsLowColor
                        HitMargin.Auto -> strings.judgeAuto to MaterialTheme.colorScheme.primary
                    }
                    Text(
                        text = jText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = jColor
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            if (ready && hud.state != PlayState.PLAYING) {
                if (showPreviewHint) {
                    Text(
                        text = strings.previewHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onResetCamera,
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = strings.resetCamera,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun FpsBadge(
    fps: Float,
    frameMs: Float,
    fpsUnit: String,
    showDetailedStats: Boolean
) {
    val fpsInt = fps.roundToInt().coerceAtLeast(0)
    val dotColor = when {
        fpsInt == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
        fpsInt >= 55 -> FpsGoodColor
        fpsInt >= 30 -> FpsWarnColor
        else -> FpsLowColor
    }
    val msRounded = (frameMs * 10f).roundToInt() / 10f
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = if (showDetailedStats && frameMs > 0f) {
                    "$fpsInt $fpsUnit · ${msRounded}ms"
                } else {
                    "$fpsInt $fpsUnit"
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
