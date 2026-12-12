package com.adoktl.platform.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.adoktl.platform.desktop.session.LevelSession
import com.adoktl.platform.desktop.session.SessionHudState
import com.adoktl.play.HitMargin
import com.adoktl.play.PlayState
import com.adoktl.settings.AppSettings
import com.adoktl.ui.LevelLoadingDialog
import com.adoktl.ui.TexturePromptChoice
import com.adoktl.ui.TimelinePanel
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.theme.FpsGoodColor
import com.adoktl.ui.theme.FpsLowColor
import com.adoktl.ui.theme.FpsWarnColor
import java.awt.BorderLayout
import javax.swing.JPanel
import kotlin.math.roundToInt

@Composable
fun GameViewport(
    session: LevelSession,
    appSettings: AppSettings = AppSettings(),
    showTimeline: Boolean = true,
    timelineCollapsed: Boolean = false,
    overlayBlocking: Boolean = false,
    isFullscreen: Boolean = false,
    onToggleTimelineCollapse: () -> Unit = {},
    onToggleFullscreen: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val loadState by session.loadState.collectAsState()
    val hudState by session.hudState.collectAsState()
    val viewportFocusRequester = remember { FocusRequester() }

    LaunchedEffect(session) {
        session.start()
    }
    LaunchedEffect(appSettings) {
        session.appSettings = appSettings
    }
    LaunchedEffect(overlayBlocking) {
        session.setViewportVisible(!overlayBlocking)
        if (!overlayBlocking && session.ready) {
            try { viewportFocusRequester.requestFocus() } catch (_: Exception) {}
            session.focusViewport()
        }
    }
    LaunchedEffect(isFullscreen, session.ready) {
        if (session.ready && !overlayBlocking) {
            try { viewportFocusRequester.requestFocus() } catch (_: Exception) {}
            session.focusViewport()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .focusRequester(viewportFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent false
                }
                if (!session.ready) {
                    return@onPreviewKeyEvent false
                }
                when (event.key) {
                    Key.Spacebar -> {
                        if (hudState.manualMode && hudState.state == PlayState.PLAYING) {
                            session.onManualHit()
                        } else {
                            session.togglePlayPause()
                        }
                        true
                    }
                    Key.DirectionLeft -> {
                        session.stepTile(-1)
                        true
                    }
                    Key.DirectionRight -> {
                        session.stepTile(1)
                        true
                    }
                    Key.MoveHome -> {
                        session.seekTo(0.0)
                        true
                    }
                    Key.R -> {
                        session.resetPreviewCamera()
                        true
                    }
                    Key.T -> {
                        if (showTimeline) onToggleTimelineCollapse()
                        true
                    }
                    else -> false
                }
            }
    ) {
        if (!isFullscreen) {
            // Top HUD Strip: sits cleanly above heavyweight AWT SwingPanel so Compose pills never get occluded
            TopViewportHud(
                hud = hudState,
                ready = session.ready,
                showDetailedStats = appSettings.showStats,
                onResetCamera = { session.resetPreviewCamera() }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        // Center GL Viewport: stays mounted at 1dp (black corner) during final GPU upload/warm-up
        // so LevelLoadingDialog stays visible until every texture & shader is ready (zero white screen).
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val showCanvasFull = session.ready && !loadState.visible && !overlayBlocking
            SwingPanel(
                factory = {
                    JPanel(BorderLayout()).apply {
                        background = java.awt.Color.BLACK
                        val canvas = session.createCanvas()
                        add(canvas, BorderLayout.CENTER)
                        val vis = !overlayBlocking
                        isVisible = vis
                        canvas.isVisible = vis
                        canvas.isFocusable = showCanvasFull
                        if (session.ready) session.startRenderLoop()
                    }
                },
                update = { panel ->
                    val vis = !overlayBlocking
                    if (panel.isVisible != vis) panel.isVisible = vis
                    if (panel.componentCount > 0) {
                        val c = panel.getComponent(0)
                        if (c.isVisible != vis) c.isVisible = vis
                        if (c.isFocusable != showCanvasFull) c.isFocusable = showCanvasFull
                        if (c.width != panel.width || c.height != panel.height) {
                            panel.revalidate()
                            panel.doLayout()
                        }
                    }
                    if (session.ready) session.startRenderLoop()
                },
                modifier = if (showCanvasFull) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.size(1.dp).align(Alignment.BottomEnd)
                }
            )
            if (loadState.visible) {
                LevelLoadingDialog(
                    state = loadState,
                    onDismissError = onBack,
                    onTexturePromptChoice = { choice ->
                        if (choice == TexturePromptChoice.CANCEL) {
                            session.respondToTexturePrompt(choice)
                            onBack()
                        } else {
                            session.respondToTexturePrompt(choice)
                        }
                    }
                )
            }
        }

        // Integrated Bottom NLE Timeline Dock
        if (showTimeline && session.ready && !isFullscreen) {
            TimelinePanel(
                overview = session.timelineOverview,
                waveformPeaks = session.waveformPeaks,
                currentTime = hudState.timeInLevel,
                totalDuration = hudState.totalDuration,
                currentTile = hudState.currentTile,
                totalTiles = hudState.totalTiles,
                playState = hudState.state,
                manualMode = hudState.manualMode,
                onTogglePlayPause = { session.togglePlayPause() },
                onStopToPreview = { session.stopToPreview() },
                onStepTile = { delta -> session.stepTile(delta) },
                onSeek = { time, scrubbing -> session.seekTo(time, scrubbing) },
                onToggleManual = { manual -> session.setManualMode(manual) },
                audioStartOffset = session.audioStartOffsetSeconds,
                audioDuration = session.audioDurationSeconds,
                collapsed = timelineCollapsed,
                onToggleCollapse = onToggleTimelineCollapse
            )
        }
    }
}

@Composable
private fun TopViewportHud(
    hud: SessionHudState,
    ready: Boolean,
    showDetailedStats: Boolean,
    onResetCamera: () -> Unit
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
            // Top-Left FPS HUD badge
            FpsBadge(
                fps = hud.fps,
                frameMs = hud.frameMs,
                fpsUnit = strings.fpsUnit,
                showDetailedStats = showDetailedStats
            )

            // Play / Preview Status pill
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
                // BPM & Tile telemetry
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

                // Judgment indicator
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
                Text(
                    text = strings.previewHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
