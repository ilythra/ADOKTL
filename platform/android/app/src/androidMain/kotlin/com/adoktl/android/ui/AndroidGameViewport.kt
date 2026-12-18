package com.adoktl.android.ui

import android.opengl.GLSurfaceView
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.adoktl.android.session.AndroidLevelSession
import com.adoktl.play.PlayState
import com.adoktl.settings.AppSettings
import com.adoktl.ui.LevelLoadingDialog
import com.adoktl.ui.TexturePromptChoice
import com.adoktl.ui.TimelinePanel
import com.adoktl.ui.fitStageToAspect
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.landscapeScreenAspect
import kotlin.math.abs

@Composable
fun AndroidGameViewport(
    session: AndroidLevelSession,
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
    var glSurfaceView by remember(session) { mutableStateOf<GLSurfaceView?>(null) }
    var viewportHeightPx by remember { mutableIntStateOf(1) }

    val lifecycleOwner = LocalContext.current as? LifecycleOwner
    DisposableEffect(lifecycleOwner, session, glSurfaceView) {
        val owner = lifecycleOwner ?: return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView?.onResume()
                Lifecycle.Event.ON_PAUSE -> {
                    session.pausePlaybackIfRunning()
                    glSurfaceView?.onPause()
                }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(session) {
        session.appSettings = appSettings
        session.start()
    }
    LaunchedEffect(appSettings) {
        session.appSettings = appSettings
    }
    LaunchedEffect(overlayBlocking) {
        session.setViewportVisible(!overlayBlocking)
    }

    DisposableEffect(session) {
        onDispose {
            glSurfaceView?.queueEvent { session.releaseGlOnGlThread() }
            glSurfaceView?.onPause()
            glSurfaceView = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        val context = LocalContext.current
        val screenAspect = remember(context) {
            val dm = context.resources.displayMetrics
            landscapeScreenAspect(dm.widthPixels, dm.heightPixels)
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black)
                .pointerInput(session, hudState.state, hudState.manualMode, viewportHeightPx) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (!isReady || overlayBlocking || isLoadingVisible) return@detectTransformGestures
                        if (hudState.state != PlayState.PLAYING) {
                            if (pan.x != 0f || pan.y != 0f) {
                                session.panPreview(pan.x, pan.y, viewportHeightPx)
                            }
                            if (abs(zoom - 1f) > 0.002f) {
                                session.zoomPreview(zoom)
                            }
                        }
                    }
                }
                .pointerInput(session, hudState.state, hudState.manualMode) {
                    detectTapGestures(
                        onTap = {
                            if (!isReady || overlayBlocking || isLoadingVisible) return@detectTapGestures
                            if (hudState.state == PlayState.PLAYING && hudState.manualMode) {
                                session.onManualHit()
                            } else {
                                session.togglePlayPause()
                            }
                        },
                        onDoubleTap = {
                            if (!isReady || overlayBlocking || isLoadingVisible) return@detectTapGestures
                            if (hudState.state != PlayState.PLAYING) {
                                session.resetPreviewCamera()
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val showSurfaceFull = isReady && !isLoadingVisible && !overlayBlocking
            val surfaceModifier = when {
                !showSurfaceFull -> Modifier.size(1.dp).align(Alignment.BottomEnd)
                isFullscreen -> Modifier.fillMaxSize()
                else -> {
                    val (stageW, stageH) = fitStageToAspect(maxWidth.value, maxHeight.value, screenAspect)
                    Modifier.size(stageW.dp, stageH.dp)
                }
            }.onSizeChanged { viewportHeightPx = it.height.coerceAtLeast(1) }
            AndroidView(
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(3)
                        setEGLConfigChooser(8, 8, 8, 8, 24, 0)
                        preserveEGLContextOnPause = true
                        setRenderer(session)
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                        visibility = if (overlayBlocking) View.INVISIBLE else View.VISIBLE
                        glSurfaceView = this
                    }
                },
                update = { view ->
                    val targetVis = if (overlayBlocking) View.INVISIBLE else View.VISIBLE
                    if (view.visibility != targetVis) view.visibility = targetVis
                },
                modifier = surfaceModifier
            )

            if (isFullscreen && showSurfaceFull) {
                FilledTonalIconButton(
                    onClick = onToggleFullscreen,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FullscreenExit,
                        contentDescription = strings.exitFullscreen
                    )
                }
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
        }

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
