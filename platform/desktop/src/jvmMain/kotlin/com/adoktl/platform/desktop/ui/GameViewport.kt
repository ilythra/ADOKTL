package com.adoktl.platform.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.adoktl.ui.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.adoktl.play.PlayState
import com.adoktl.settings.AppSettings
import com.adoktl.ui.LevelLoadingDialog
import com.adoktl.ui.TexturePromptChoice
import com.adoktl.ui.TimelinePanel
import com.adoktl.ui.fitStageToAspect
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.landscapeScreenAspect
import java.awt.BorderLayout
import java.awt.Toolkit
import javax.swing.JPanel
import javax.swing.SwingUtilities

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
    val strings = LocalStrings.current
    val loadState by session.loadState.collectAsState()
    val isLoadingVisible = loadState.visible
    val isReady by session.isReady.collectAsState()
    val hudState by session.hudState.collectAsState()
    val activeBackend by session.activeBackend.collectAsState()
    val fallbackNotice by session.fallbackNotice.collectAsState()
    val hasFallbackDialog = fallbackNotice != null
    val viewportFocusRequester = remember { FocusRequester() }
    val panelHolder = remember { arrayOfNulls<JPanel>(1) }

    DisposableEffect(session) {
        onDispose {
            val panel = panelHolder[0]
            panelHolder[0] = null
            if (panel != null) {
                val hideAndDetach = Runnable {
                    val parent = panel.parent
                    val window = SwingUtilities.getWindowAncestor(panel)
                    for (i in 0 until panel.componentCount) {
                        panel.getComponent(i).isVisible = false
                    }
                    panel.isVisible = false
                    panel.removeAll()
                    runCatching { parent?.remove(panel) }
                    parent?.revalidate()
                    parent?.repaint()
                    window?.repaint()
                }
                if (SwingUtilities.isEventDispatchThread()) {
                    hideAndDetach.run()
                } else {
                    SwingUtilities.invokeLater(hideAndDetach)
                }
            }
        }
    }

    LaunchedEffect(session) {
        session.appSettings = appSettings
        session.start()
    }
    LaunchedEffect(appSettings) {
        session.appSettings = appSettings
    }
    LaunchedEffect(overlayBlocking, hasFallbackDialog) {
        session.setViewportVisible(!overlayBlocking && !hasFallbackDialog)
        if (!overlayBlocking && !hasFallbackDialog && isReady) {
            try { viewportFocusRequester.requestFocus() } catch (_: Exception) {}
            session.focusViewport()
        }
    }
    LaunchedEffect(isFullscreen, isReady) {
        if (isReady && !overlayBlocking) {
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
                if (!isReady) {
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
        // Center GL Viewport: fills remaining area with black bars while the active stage preserves
        // the monitor's screen aspect ratio when non-fullscreen (or fills entirely when fullscreen).
        val screenAspect = remember {
            runCatching {
                val screen = Toolkit.getDefaultToolkit().screenSize
                landscapeScreenAspect(screen.width, screen.height)
            }.getOrDefault(16f / 9f)
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val showCanvasFull = isReady && !isLoadingVisible && !overlayBlocking && !hasFallbackDialog
            val hideCanvasCompletely = overlayBlocking || hasFallbackDialog
            val canvasModifier = when {
                hideCanvasCompletely -> Modifier.size(0.dp)
                !showCanvasFull -> Modifier.size(1.dp).align(Alignment.BottomEnd)
                isFullscreen -> Modifier.fillMaxSize()
                else -> {
                    val (stageW, stageH) = fitStageToAspect(maxWidth.value, maxHeight.value, screenAspect)
                    Modifier.size(stageW.dp, stageH.dp)
                }
            }
            key(session, activeBackend) {
                SwingPanel(
                    factory = {
                        JPanel(BorderLayout()).apply {
                            panelHolder[0] = this
                            background = java.awt.Color.BLACK
                            val canvas = session.createCanvas()
                            add(canvas, BorderLayout.CENTER)
                            val vis = !hideCanvasCompletely
                            isVisible = vis
                            canvas.isVisible = vis
                            canvas.isFocusable = showCanvasFull
                            session.startRenderLoop()
                        }
                    },
                    update = { panel ->
                        panelHolder[0] = panel
                        val vis = !hideCanvasCompletely
                        val changedToHidden = !vis && panel.isVisible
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
                        if (changedToHidden) {
                            SwingUtilities.invokeLater {
                                panel.parent?.repaint()
                                SwingUtilities.getWindowAncestor(panel)?.repaint()
                            }
                        }
                        session.startRenderLoop()
                    },
                    modifier = canvasModifier
                )
            }
            if (isLoadingVisible) {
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
            fallbackNotice?.let { notice ->
                val fromName = strings.backendDisplayName(notice.fromBackend)
                val toName = strings.backendDisplayName(notice.toBackend)
                val reasonText = if (notice.reason == "UNSUPPORTED") {
                    strings.backendUnsupportedReason
                } else {
                    notice.reason
                }
                AlertDialog(
                    onDismissRequest = { session.dismissFallbackNotice() },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    },
                    title = { Text(strings.backendFallbackTitle) },
                    text = {
                        Text(
                            text = strings.backendFallbackMessage(fromName, reasonText, toName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    confirmButton = {
                        Button(onClick = { session.dismissFallbackNotice() }) {
                            Text(strings.confirm)
                        }
                    }
                )
            }
        }

        // Integrated Bottom NLE Timeline Dock
        if (showTimeline && isReady && !isFullscreen) {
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
