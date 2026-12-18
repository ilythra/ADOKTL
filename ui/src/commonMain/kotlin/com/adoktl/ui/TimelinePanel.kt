package com.adoktl.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adoktl.play.PlayState
import com.adoktl.play.TimelineClip
import com.adoktl.play.TimelineOverview
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.i18n.Strings
import com.adoktl.ui.theme.AdoktlMotion
import com.adoktl.ui.theme.TimelineLaneCamera
import com.adoktl.ui.theme.TimelineLaneFlow
import com.adoktl.ui.theme.TimelineLaneFx
import com.adoktl.ui.theme.TimelineLaneTrack
import com.adoktl.ui.theme.TimelinePlayhead
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val RULER_HEIGHT_DP = 24f
private const val AUDIO_HEIGHT_DP = 32f
private const val BASE_SUB_ROW_DP = 22f
private const val MAX_SUB_ROW_DP = 36f
private const val SCROLLBAR_HEIGHT_DP = 26f
private const val HEADER_WIDTH_DP = 96f
private const val MIN_TIMELINE_PPS = 8f
private const val MAX_TIMELINE_PPS = 1600f
private const val DEFAULT_TIMELINE_PPS = 80f

private data class LaneMeta(
    val lane: Int,
    val titleSelector: (Strings) -> String,
    val accent: Color
)

private val LANE_LIST = listOf(
    LaneMeta(TimelineOverview.LANE_FLOW, { it.laneFlow }, TimelineLaneFlow),
    LaneMeta(TimelineOverview.LANE_CAMERA, { it.laneCamera }, TimelineLaneCamera),
    LaneMeta(TimelineOverview.LANE_TRACK, { it.laneTrack }, TimelineLaneTrack),
    LaneMeta(TimelineOverview.LANE_FX, { it.laneFx }, TimelineLaneFx)
)

@Composable
fun TimelinePanel(
    overview: TimelineOverview?,
    waveformPeaks: FloatArray,
    currentTime: Double,
    totalDuration: Double,
    currentTile: Int,
    totalTiles: Int,
    playState: PlayState,
    manualMode: Boolean,
    onTogglePlayPause: () -> Unit,
    onStopToPreview: () -> Unit,
    onStepTile: (Int) -> Unit,
    onSeek: (Double, Boolean) -> Unit,
    onToggleManual: (Boolean) -> Unit,
    audioStartOffset: Double = 0.0,
    audioDuration: Double = 0.0,
    collapsed: Boolean = false,
    onToggleCollapse: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val coroutineScope = rememberCoroutineScope()

    var dockHeightDp by remember { mutableFloatStateOf(240f) }
    var followPlayhead by remember { mutableStateOf(true) }
    var pixelsPerSecond by remember { mutableFloatStateOf(DEFAULT_TIMELINE_PPS) }
    var scrollTime by remember { mutableStateOf(0.0) }
    var viewportWidthPx by remember { mutableFloatStateOf(800f) }
    var lanesAreaHeightPx by remember { mutableFloatStateOf(120f) }
    var selectedClip by remember { mutableStateOf<TimelineClip?>(null) }
    var lastScrubTime by remember { mutableStateOf(currentTime) }

    val duration = max(1.0, overview?.totalDuration ?: totalDuration)
    val isPlaying = playState == PlayState.PLAYING

    fun zoomAtCursor(scrollDeltaY: Float, cursorX: Float) {
        if (abs(scrollDeltaY) < 1e-4f) return
        val mouseTime = scrollTime + (cursorX / pixelsPerSecond)
        val factor = kotlin.math.exp((-scrollDeltaY.coerceIn(-6f, 6f)) * 0.18f)
        val newPps = (pixelsPerSecond * factor).coerceIn(MIN_TIMELINE_PPS, MAX_TIMELINE_PPS)
        val newVisSpan = (viewportWidthPx / newPps).toDouble()
        val newScrollTime = (mouseTime - (cursorX / newPps))
            .coerceIn(0.0, max(0.0, duration - newVisSpan * 0.3))
        pixelsPerSecond = newPps
        scrollTime = newScrollTime
        if (isPlaying && followPlayhead && (currentTime < newScrollTime || currentTime > newScrollTime + newVisSpan)) {
            followPlayhead = false
        }
    }

    fun panHorizontally(panDelta: Float) {
        if (abs(panDelta) < 1e-4f) return
        val visSpan = (viewportWidthPx / pixelsPerSecond).toDouble()
        val deltaSec = panDelta * (visSpan * 0.08).coerceAtLeast(0.15)
        scrollTime = (scrollTime + deltaSec)
            .coerceIn(0.0, max(0.0, duration - visSpan * 0.3))
        if (isPlaying) followPlayhead = false
    }

    LaunchedEffect(overview) {
        selectedClip = null
        scrollTime = 0.0
    }

    LaunchedEffect(currentTime, followPlayhead, viewportWidthPx, pixelsPerSecond, duration) {
        if (!followPlayhead || viewportWidthPx <= 0f) return@LaunchedEffect
        val visSpan = (viewportWidthPx / pixelsPerSecond).toDouble()
        if (currentTime < scrollTime || currentTime > scrollTime + visSpan * 0.92) {
            val target = currentTime - visSpan * (if (isPlaying) 0.25 else 0.35)
            scrollTime = target.coerceIn(0.0, max(0.0, duration - visSpan * 0.6))
        }
    }

    AnimatedContent(
        targetState = collapsed,
        modifier = modifier.animateContentSize(animationSpec = AdoktlMotion.defaultSpatialSpec()),
        transitionSpec = {
            fadeIn(AdoktlMotion.fastEffectsSpec()) togetherWith fadeOut(AdoktlMotion.fastEffectsSpec())
        },
        label = "TimelineCollapseTransition"
    ) { isCollapsed ->
    if (isCollapsed) {
        CollapsedTimelineBar(
            currentTime = currentTime,
            duration = duration,
            currentTile = currentTile,
            totalTiles = totalTiles,
            isPlaying = isPlaying,
            manualMode = manualMode,
            onTogglePlayPause = onTogglePlayPause,
            onStopToPreview = onStopToPreview,
            onStepTile = onStepTile,
            onSeek = onSeek,
            onToggleManual = onToggleManual,
            onExpand = onToggleCollapse,
            modifier = Modifier
        )
    } else {
    val rowCounts = overview?.laneRowCounts ?: intArrayOf(1, 1, 1, 1)
    val totalSubRows = rowCounts.sum().coerceAtLeast(4)
    val lanesAreaHeightDp = lanesAreaHeightPx / density.density
    val subRowHeightDp = max(
        BASE_SUB_ROW_DP,
        (lanesAreaHeightDp / totalSubRows).coerceAtMost(MAX_SUB_ROW_DP)
    )
    val laneHeightsDp = List(4) { idx -> rowCounts[idx].coerceAtLeast(1) * subRowHeightDp }
    val totalLanesContentDp = laneHeightsDp.sum().coerceAtLeast(lanesAreaHeightDp)
    val vScrollState = rememberScrollState()

    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceLowest = MaterialTheme.colorScheme.surfaceContainerLowest
    val surfaceHighest = MaterialTheme.colorScheme.surfaceContainerHighest
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVarColor = MaterialTheme.colorScheme.onSurfaceVariant

    val rulerLabelStyle = remember(onSurfaceVarColor) {
        TextStyle(
            color = onSurfaceVarColor,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
    }
    val clipLabelStyle = remember(onSurfaceColor) {
        TextStyle(
            color = onSurfaceColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(dockHeightDp.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top resize handle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaDp = dragAmount.y / density.density
                            dockHeightDp = (dockHeightDp - deltaDp).coerceIn(160f, 420f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DragHandle,
                    contentDescription = strings.resizeTimeline,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }

            HorizontalDivider(color = outlineColor)

            // Transport & Inspector strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val playCorner by animateDpAsState(
                    targetValue = if (isPlaying) 10.dp else 16.dp,
                    animationSpec = AdoktlMotion.fastSpatialSpec()
                )
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    shape = RoundedCornerShape(playCorner),
                    modifier = Modifier.size(32.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isPlaying) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (isPlaying) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) strings.pause else strings.play,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onStopToPreview,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = strings.stopToPreview,
                        modifier = Modifier.size(18.dp),
                        tint = onSurfaceVarColor
                    )
                }

                IconButton(
                    onClick = { onStepTile(-1) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = strings.previousTile,
                        modifier = Modifier.size(18.dp),
                        tint = onSurfaceVarColor
                    )
                }

                IconButton(
                    onClick = { onStepTile(1) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = strings.nextTile,
                        modifier = Modifier.size(18.dp),
                        tint = onSurfaceVarColor
                    )
                }

                // Timecode & Tile pill
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = surfaceHighest
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatTimecode(currentTime)} / ${formatTimecode(duration)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontFeatureSettings = "tnum"
                            ),
                            color = onSurfaceColor
                        )
                        Text(
                            text = strings.tileCounter(currentTile, totalTiles),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = primaryColor
                        )
                    }
                }

                FilterChip(
                    selected = manualMode,
                    onClick = { onToggleManual(!manualMode) },
                    label = {
                        Text(
                            text = if (manualMode) strings.modeManual else strings.modeAuto,
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    modifier = Modifier.height(30.dp)
                )

                FilterChip(
                    selected = followPlayhead,
                    onClick = { followPlayhead = !followPlayhead },
                    label = {
                        Text(
                            text = strings.followPlayhead,
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.CenterFocusStrong,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    modifier = Modifier.height(30.dp)
                )

                val clip = selectedClip
                if (clip != null) {
                    val clipAccent = LANE_LIST.getOrNull(clip.lane)?.accent ?: primaryColor
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = surfaceHighest,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(clipAccent, CircleShape)
                            )
                            Text(
                                text = buildString {
                                    append("#${clip.floor} ${clip.label}")
                                    if (clip.detail.isNotEmpty()) append(" · ${clip.detail}")
                                    append(" @ ${formatTimecode(clip.startTime)}")
                                    if (clip.duration > 0.05) {
                                        append(" (${((clip.duration * 10.0).roundToInt() / 10.0)}s)")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = onSurfaceColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }

                // Zoom + Collapse controls
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { zoomAtCursor(1f, viewportWidthPx * 0.5f) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomOut,
                            contentDescription = strings.zoomOut,
                            modifier = Modifier.size(16.dp),
                            tint = onSurfaceVarColor
                        )
                    }
                    TextButton(
                        onClick = {
                            if (viewportWidthPx > 40f) {
                                pixelsPerSecond = ((viewportWidthPx - 24f) / duration.toFloat())
                                    .coerceIn(MIN_TIMELINE_PPS, MAX_TIMELINE_PPS)
                                scrollTime = 0.0
                            }
                        },
                        modifier = Modifier.height(28.dp)
                    ) {
                        val zoomPct = ((pixelsPerSecond / DEFAULT_TIMELINE_PPS) * 100f).roundToInt()
                        Text(
                            text = "${strings.zoomFit} · ${zoomPct}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                        )
                    }
                    IconButton(
                        onClick = { zoomAtCursor(-1f, viewportWidthPx * 0.5f) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = strings.zoomIn,
                            modifier = Modifier.size(16.dp),
                            tint = onSurfaceVarColor
                        )
                    }
                    VerticalDivider(
                        modifier = Modifier.height(18.dp).padding(horizontal = 4.dp),
                        color = outlineColor
                    )
                    IconButton(
                        onClick = onToggleCollapse,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = strings.collapseTimeline,
                            modifier = Modifier.size(18.dp),
                            tint = onSurfaceVarColor
                        )
                    }
                }
            }

            HorizontalDivider(color = outlineColor)

            // 1. Pinned Ruler + Audio Waveform Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((RULER_HEIGHT_DP + AUDIO_HEIGHT_DP).dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(HEADER_WIDTH_DP.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(RULER_HEIGHT_DP.dp)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = strings.laneTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = onSurfaceVarColor
                        )
                    }
                    HorizontalDivider(color = outlineColor)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AUDIO_HEIGHT_DP.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = primaryColor
                        )
                        Text(
                            text = strings.laneAudio,
                            style = MaterialTheme.typography.labelSmall,
                            color = onSurfaceColor
                        )
                    }
                }

                VerticalDivider(color = outlineColor)

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(surfaceLowest)
                        .clipToBounds()
                        .onSizeChanged { viewportWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                        .pointerInput(duration, pixelsPerSecond) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Scroll) {
                                        val change = event.changes.firstOrNull() ?: continue
                                        val scrollY = change.scrollDelta.y
                                        val scrollX = change.scrollDelta.x
                                        if (event.keyboardModifiers.isShiftPressed || abs(scrollX) > abs(scrollY)) {
                                            val panDelta = if (abs(scrollX) > abs(scrollY)) scrollX else scrollY
                                            panHorizontally(panDelta)
                                        } else {
                                            zoomAtCursor(scrollY, change.position.x)
                                        }
                                        change.consume()
                                    }
                                }
                            }
                        }
                        .pointerInput(duration, pixelsPerSecond) {
                            detectTapGestures { pos ->
                                val t = (scrollTime + pos.x / pixelsPerSecond).coerceIn(0.0, duration)
                                onSeek(t, false)
                            }
                        }
                        .pointerInput(duration, pixelsPerSecond) {
                            detectDragGestures(
                                onDragStart = { startPos ->
                                    val t = (scrollTime + startPos.x / pixelsPerSecond).coerceIn(0.0, duration)
                                    lastScrubTime = t
                                    onSeek(t, true)
                                },
                                onDragEnd = { onSeek(lastScrubTime, false) },
                                onDragCancel = { onSeek(lastScrubTime, false) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val t = (scrollTime + change.position.x / pixelsPerSecond).coerceIn(0.0, duration)
                                    lastScrubTime = t
                                    onSeek(t, true)
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val rulerPx = RULER_HEIGHT_DP.dp.toPx()
                    val audioPx = AUDIO_HEIGHT_DP.dp.toPx()
                    val totalH = rulerPx + audioPx
                    val pps = pixelsPerSecond
                    val visStart = scrollTime
                    val visEnd = scrollTime + (w / pps)

                    drawRect(
                        color = surfaceHighest.copy(alpha = 0.45f),
                        topLeft = Offset.Zero,
                        size = Size(w, rulerPx)
                    )
                    drawLine(
                        color = outlineColor,
                        start = Offset(0f, rulerPx),
                        end = Offset(w, rulerPx),
                        strokeWidth = 1f
                    )

                    val tickStep = pickTickStep(pps)
                    val firstTick = floor(visStart / tickStep) * tickStep
                    var tickTime = firstTick
                    while (tickTime <= visEnd + tickStep) {
                        if (tickTime >= 0.0) {
                            val x = ((tickTime - visStart) * pps).toFloat()
                            if (x in -2f..(w + 2f)) {
                                drawLine(
                                    color = outlineColor.copy(alpha = 0.28f),
                                    start = Offset(x, rulerPx),
                                    end = Offset(x, totalH),
                                    strokeWidth = 1f
                                )
                                drawLine(
                                    color = outlineColor,
                                    start = Offset(x, rulerPx - 6.dp.toPx()),
                                    end = Offset(x, rulerPx),
                                    strokeWidth = 1f
                                )
                                val label = formatRulerTime(tickTime, tickStep)
                                val measured = textMeasurer.measure(label, rulerLabelStyle)
                                if (x + measured.size.width < w) {
                                    drawText(
                                        textLayoutResult = measured,
                                        topLeft = Offset(x + 4f, 3.dp.toPx())
                                    )
                                }
                            }
                        }
                        tickTime += tickStep
                    }

                    if (overview != null && overview.tileTimes.isNotEmpty() && pps >= 24f) {
                        val times = overview.tileTimes
                        var lastDrawnX = -100f
                        for (i in times.indices) {
                            val tt = times[i]
                            if (tt < visStart || tt > visEnd) continue
                            val tx = ((tt - visStart) * pps).toFloat()
                            if (tx - lastDrawnX >= 5f) {
                                drawLine(
                                    color = primaryColor.copy(alpha = 0.35f),
                                    start = Offset(tx, rulerPx - 3.dp.toPx()),
                                    end = Offset(tx, rulerPx),
                                    strokeWidth = 1f
                                )
                                lastDrawnX = tx
                            }
                        }
                    }

                    val waveDur = if (audioDuration > 0.0) audioDuration else duration
                    if (waveformPeaks.isNotEmpty() && waveDur > 0.0) {
                        val centerY = rulerPx + audioPx * 0.5f
                        val maxHalfAmp = (audioPx * 0.42f).coerceAtLeast(2f)
                        val barSpacing = 3.dp.toPx()
                        val barWidth = 2.dp.toPx()
                        var bx = 0f
                        while (bx < w) {
                            val t = visStart + bx / pps
                            val audioT = t - audioStartOffset
                            if (audioT in 0.0..waveDur) {
                                val bucket = ((audioT / waveDur) * waveformPeaks.size)
                                    .toInt()
                                    .coerceIn(0, waveformPeaks.lastIndex)
                                val amp = max(0.08f, waveformPeaks[bucket]) * maxHalfAmp
                                val barColor = if (t <= currentTime) {
                                    primaryColor.copy(alpha = 0.85f)
                                } else {
                                    onSurfaceVarColor.copy(alpha = 0.38f)
                                }
                                drawRect(
                                    color = barColor,
                                    topLeft = Offset(bx, centerY - amp),
                                    size = Size(barWidth, amp * 2f)
                                )
                            }
                            bx += barSpacing
                        }
                    }

                    val playX = ((currentTime - visStart) * pps).toFloat()
                    if (playX in -2f..(w + 2f)) {
                        drawLine(
                            color = TimelinePlayhead,
                            start = Offset(playX, 0f),
                            end = Offset(playX, totalH),
                            strokeWidth = 2.dp.toPx()
                        )
                        val headW = 6.dp.toPx()
                        val headH = 9.dp.toPx()
                        val cap = Path().apply {
                            moveTo(playX - headW, 0f)
                            lineTo(playX + headW, 0f)
                            lineTo(playX + headW, headH * 0.6f)
                            lineTo(playX, headH)
                            lineTo(playX - headW, headH * 0.6f)
                            close()
                        }
                        drawPath(cap, TimelinePlayhead)
                    }
                }
            }

            HorizontalDivider(color = outlineColor)

            // 2. Vertically Scrollable Multi-Row Event Lanes
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { lanesAreaHeightPx = it.height.toFloat().coerceAtLeast(1f) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(vScrollState)
                ) {
                    // Left Lane Headers (1:1 synced height with right stacked sub-rows)
                    Column(
                        modifier = Modifier
                            .width(HEADER_WIDTH_DP.dp)
                            .height(totalLanesContentDp.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        LANE_LIST.forEachIndexed { idx, meta ->
                            val laneH = laneHeightsDp[idx]
                            val subCount = rowCounts[idx]
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(laneH.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(14.dp)
                                            .background(meta.accent, RoundedCornerShape(2.dp))
                                    )
                                    Text(
                                        text = meta.titleSelector(strings),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = onSurfaceColor,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (subCount > 1) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = meta.accent.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "×$subCount",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 9.sp,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = meta.accent,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                if (idx < LANE_LIST.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.align(Alignment.BottomCenter),
                                        color = outlineColor.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }

                    VerticalDivider(
                        modifier = Modifier.height(totalLanesContentDp.dp),
                        color = outlineColor
                    )

                    // Right Event Clips Canvas
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(totalLanesContentDp.dp)
                            .background(surfaceLowest)
                            .clipToBounds()
                            .pointerInput(overview, duration, pixelsPerSecond) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.type == PointerEventType.Scroll) {
                                            val change = event.changes.firstOrNull() ?: continue
                                            val scrollY = change.scrollDelta.y
                                            val scrollX = change.scrollDelta.x
                                            when {
                                                event.keyboardModifiers.isAltPressed && vScrollState.maxValue > 0 -> {
                                                    coroutineScope.launch {
                                                        vScrollState.scrollBy(scrollY * 42f)
                                                    }
                                                }
                                                event.keyboardModifiers.isShiftPressed || abs(scrollX) > abs(scrollY) -> {
                                                    val panDelta = if (abs(scrollX) > abs(scrollY)) scrollX else scrollY
                                                    panHorizontally(panDelta)
                                                }
                                                else -> {
                                                    zoomAtCursor(scrollY, change.position.x)
                                                }
                                            }
                                            change.consume()
                                        }
                                    }
                                }
                            }
                            .pointerInput(overview, duration, pixelsPerSecond, subRowHeightDp, rowCounts) {
                                detectTapGestures { pos ->
                                    val clickedTime = (scrollTime + pos.x / pixelsPerSecond).coerceIn(0.0, duration)
                                    if (overview == null) {
                                        onSeek(clickedTime, false)
                                        return@detectTapGestures
                                    }
                                    val subRowPx = with(density) { subRowHeightDp.dp.toPx() }
                                    var yCursor = 0f
                                    var clickedLane = 0
                                    var clickedSubRow = 0
                                    for (lane in 0..3) {
                                        val laneH = rowCounts[lane].coerceAtLeast(1) * subRowPx
                                        if (pos.y < yCursor + laneH || lane == 3) {
                                            clickedLane = lane
                                            clickedSubRow = ((pos.y - yCursor) / subRowPx)
                                                .toInt()
                                                .coerceIn(0, rowCounts[lane].coerceAtLeast(1) - 1)
                                            break
                                        }
                                        yCursor += laneH
                                    }

                                    val hitTolSec = (7f / pixelsPerSecond).toDouble()
                                    val visStart = scrollTime - 1.0
                                    val visEnd = scrollTime + viewportWidthPx / pixelsPerSecond + 1.0
                                    val range = overview.visibleClipRange(visStart, visEnd)
                                    var hitClip: TimelineClip? = null
                                    for (i in range.last downTo range.first) {
                                        val c = overview.clips[i]
                                        if (c.lane != clickedLane || c.subRow != clickedSubRow) continue
                                        val cStart = c.startTime - hitTolSec
                                        val cEnd = c.startTime + max(c.duration, hitTolSec)
                                        if (clickedTime in cStart..cEnd) {
                                            hitClip = c
                                            break
                                        }
                                    }
                                    selectedClip = hitClip
                                    if (hitClip != null) {
                                        onSeek(hitClip.startTime, false)
                                    } else {
                                        onSeek(clickedTime, false)
                                    }
                                }
                            }
                            .pointerInput(duration, pixelsPerSecond) {
                                detectDragGestures(
                                    onDragStart = { startPos ->
                                        val t = (scrollTime + startPos.x / pixelsPerSecond).coerceIn(0.0, duration)
                                        lastScrubTime = t
                                        onSeek(t, true)
                                    },
                                    onDragEnd = { onSeek(lastScrubTime, false) },
                                    onDragCancel = { onSeek(lastScrubTime, false) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val t = (scrollTime + change.position.x / pixelsPerSecond).coerceIn(0.0, duration)
                                        lastScrubTime = t
                                        onSeek(t, true)
                                    }
                                )
                            }
                    ) {
                        val w = size.width
                        val totalH = size.height
                        val pps = pixelsPerSecond
                        val visStart = scrollTime
                        val visEnd = scrollTime + (w / pps)
                        val subRowPx = subRowHeightDp.dp.toPx()

                        val laneTopPx = FloatArray(4)
                        var accY = 0f
                        for (lane in 0..3) {
                            laneTopPx[lane] = accY
                            val rows = rowCounts[lane].coerceAtLeast(1)
                            // Subtle separator lines between stacked sub-rows
                            for (r in 1 until rows) {
                                val ry = accY + r * subRowPx
                                drawLine(
                                    color = outlineColor.copy(alpha = 0.16f),
                                    start = Offset(0f, ry),
                                    end = Offset(w, ry),
                                    strokeWidth = 1f
                                )
                            }
                            accY += rows * subRowPx
                            if (lane < 3) {
                                drawLine(
                                    color = outlineColor.copy(alpha = 0.65f),
                                    start = Offset(0f, accY),
                                    end = Offset(w, accY),
                                    strokeWidth = 1f
                                )
                            }
                        }

                        // Vertical time grid
                        val tickStep = pickTickStep(pps)
                        val firstTick = floor(visStart / tickStep) * tickStep
                        var tickTime = firstTick
                        while (tickTime <= visEnd + tickStep) {
                            if (tickTime >= 0.0) {
                                val x = ((tickTime - visStart) * pps).toFloat()
                                if (x in -2f..(w + 2f)) {
                                    drawLine(
                                        color = outlineColor.copy(alpha = 0.22f),
                                        start = Offset(x, 0f),
                                        end = Offset(x, totalH),
                                        strokeWidth = 1f
                                    )
                                }
                            }
                            tickTime += tickStep
                        }

                        // Non-overlapping sub-row clips
                        if (overview != null) {
                            val range = overview.visibleClipRange(visStart, visEnd)
                            val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            val clipPadY = 2.5.dp.toPx()
                            val markerRadius = 4.dp.toPx()

                            for (i in range) {
                                val clip = overview.clips[i]
                                val lane = clip.lane.coerceIn(0, 3)
                                val subTop = laneTopPx[lane] + clip.subRow * subRowPx
                                val subCenterY = subTop + subRowPx * 0.5f
                                val accent = LANE_LIST[lane].accent
                                val isSel = selectedClip?.id == clip.id

                                val xStart = ((clip.startTime - visStart) * pps).toFloat()
                                if (clip.duration > 0.05) {
                                    val rawW = (clip.duration * pps).toFloat()
                                    val barW = max(6f, rawW - 1.5f)
                                    val clampedStart = max(-2f, xStart)
                                    val clampedEnd = min(w + 2f, xStart + barW)
                                    val visibleW = clampedEnd - clampedStart
                                    if (visibleW <= 0f) continue

                                    val boxTop = subTop + clipPadY
                                    val boxH = (subRowPx - clipPadY * 2f).coerceAtLeast(8f)

                                    drawRoundRect(
                                        color = accent.copy(alpha = if (isSel) 0.45f else 0.24f),
                                        topLeft = Offset(clampedStart, boxTop),
                                        size = Size(visibleW, boxH),
                                        cornerRadius = corner
                                    )
                                    drawRoundRect(
                                        color = if (isSel) onSurfaceColor else accent.copy(alpha = 0.88f),
                                        topLeft = Offset(clampedStart, boxTop),
                                        size = Size(visibleW, boxH),
                                        cornerRadius = corner,
                                        style = Stroke(width = if (isSel) 2f else 1f)
                                    )

                                    if (visibleW > 30f && boxH >= 12f) {
                                        clipRect(
                                            left = clampedStart + 3f,
                                            top = boxTop,
                                            right = clampedEnd - 3f,
                                            bottom = boxTop + boxH
                                        ) {
                                            val textRes = textMeasurer.measure(clip.label, clipLabelStyle)
                                            drawText(
                                                textLayoutResult = textRes,
                                                topLeft = Offset(
                                                    clampedStart + 5f,
                                                    boxTop + (boxH - textRes.size.height) * 0.5f
                                                )
                                            )
                                        }
                                    }
                                } else {
                                    if (xStart < -8f || xStart > w + 8f) continue
                                    val diamond = Path().apply {
                                        moveTo(xStart, subCenterY - markerRadius)
                                        lineTo(xStart + markerRadius, subCenterY)
                                        lineTo(xStart, subCenterY + markerRadius)
                                        lineTo(xStart - markerRadius, subCenterY)
                                        close()
                                    }
                                    drawPath(
                                        path = diamond,
                                        color = if (isSel) onSurfaceColor else accent.copy(alpha = 0.92f)
                                    )
                                    if (isSel) {
                                        drawCircle(
                                            color = accent,
                                            radius = markerRadius + 2.5f,
                                            center = Offset(xStart, subCenterY),
                                            style = Stroke(width = 1.5f)
                                        )
                                    }
                                }
                            }
                        }

                        // Playhead vertical line across all lanes
                        val playX = ((currentTime - visStart) * pps).toFloat()
                        if (playX in -2f..(w + 2f)) {
                            drawLine(
                                color = TimelinePlayhead,
                                start = Offset(playX, 0f),
                                end = Offset(playX, totalH),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                    }
                }

                // Vertical scrollbar indicator when lane stack exceeds viewport
                if (vScrollState.maxValue > 0) {
                    val vFrac = (lanesAreaHeightPx / (lanesAreaHeightPx + vScrollState.maxValue)).coerceIn(0.1f, 1f)
                    val vOffsetFrac = (vScrollState.value.toFloat() / (lanesAreaHeightPx + vScrollState.maxValue)).coerceIn(0f, 1f - vFrac)
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(5.dp)
                            .fillMaxHeight()
                            .padding(end = 1.dp, top = 2.dp, bottom = 2.dp)
                    ) {
                        drawRoundRect(
                            color = onSurfaceVarColor.copy(alpha = 0.45f),
                            topLeft = Offset(0f, vOffsetFrac * size.height),
                            size = Size(size.width, (vFrac * size.height).coerceAtLeast(18f)),
                            cornerRadius = CornerRadius(2.5f, 2.5f)
                        )
                    }
                }
            }

            HorizontalDivider(color = outlineColor)

            // 3. Pinned Bottom Horizontal Scrollbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SCROLLBAR_HEIGHT_DP.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Spacer(Modifier.width(HEADER_WIDTH_DP.dp))
                VerticalDivider(color = outlineColor)
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(surfaceHighest.copy(alpha = 0.55f))
                        .pointerInput(duration, pixelsPerSecond) {
                            detectTapGestures { pos ->
                                val ratio = (pos.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val visSpan = (viewportWidthPx / pixelsPerSecond).toDouble()
                                scrollTime = (ratio * duration - visSpan * 0.5)
                                    .coerceIn(0.0, max(0.0, duration - visSpan * 0.3))
                            }
                        }
                        .pointerInput(duration, pixelsPerSecond) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val visSpan = (viewportWidthPx / pixelsPerSecond).toDouble()
                                scrollTime = (ratio * duration - visSpan * 0.5)
                                    .coerceIn(0.0, max(0.0, duration - visSpan * 0.3))
                            }
                        }
                ) {
                    val w = size.width
                    val visFrac = ((w / pixelsPerSecond) / duration.toFloat()).coerceIn(0.06f, 1f)
                    val startFrac = (scrollTime / duration).toFloat().coerceIn(0f, 1f - visFrac)
                    val trackH = 10.dp.toPx().coerceAtMost((size.height - 4.dp.toPx()).coerceAtLeast(4f))
                    val trackY = (size.height - trackH) * 0.5f
                    val trackRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                    val thumbW = (visFrac * w).coerceIn(minOf(w, 36.dp.toPx()), w.coerceAtLeast(1f))
                    val thumbX = (startFrac * w).coerceIn(0f, (w - thumbW).coerceAtLeast(0f))
                    drawRoundRect(
                        color = surfaceHighest.copy(alpha = 0.85f),
                        topLeft = Offset(2.dp.toPx(), trackY),
                        size = Size((w - 4.dp.toPx()).coerceAtLeast(8f), trackH),
                        cornerRadius = trackRadius
                    )
                    drawRoundRect(
                        color = primaryColor.copy(alpha = 0.78f),
                        topLeft = Offset(thumbX, trackY),
                        size = Size(thumbW, trackH),
                        cornerRadius = trackRadius
                    )
                }
            }
        }
    }
    }
    }
}

@Composable
private fun CollapsedTimelineBar(
    currentTime: Double,
    duration: Double,
    currentTile: Int,
    totalTiles: Int,
    isPlaying: Boolean,
    manualMode: Boolean,
    onTogglePlayPause: () -> Unit,
    onStopToPreview: () -> Unit,
    onStepTile: (Int) -> Unit,
    onSeek: (Double, Boolean) -> Unit,
    onToggleManual: (Boolean) -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    var lastCollapsedScrub by remember { mutableStateOf(currentTime) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val playCorner by animateDpAsState(
                    targetValue = if (isPlaying) 9.dp else 14.dp,
                    animationSpec = AdoktlMotion.fastSpatialSpec()
                )
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    shape = RoundedCornerShape(playCorner),
                    modifier = Modifier.size(28.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isPlaying) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (isPlaying) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) strings.pause else strings.play,
                        modifier = Modifier.size(16.dp)
                    )
                }

                IconButton(onClick = onStopToPreview, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = strings.stopToPreview,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = { onStepTile(-1) }, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = strings.previousTile,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = { onStepTile(1) }, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = strings.nextTile,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .pointerInput(duration) {
                            detectTapGestures { pos ->
                                val frac = (pos.x / size.width.toFloat()).coerceIn(0f, 1f)
                                onSeek(frac * duration, false)
                            }
                        }
                        .pointerInput(duration) {
                            detectHorizontalDragGestures(
                                onDragStart = { startPos ->
                                    val frac = (startPos.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val t = frac * duration
                                    lastCollapsedScrub = t
                                    onSeek(t, true)
                                },
                                onDragEnd = { onSeek(lastCollapsedScrub, false) },
                                onDragCancel = { onSeek(lastCollapsedScrub, false) },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val t = frac * duration
                                    lastCollapsedScrub = t
                                    onSeek(t, true)
                                }
                            )
                        }
                ) {
                    val barH = 4.dp.toPx()
                    val y = (size.height - barH) * 0.5f
                    val frac = (currentTime / max(0.1, duration)).toFloat().coerceIn(0f, 1f)
                    val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, y),
                        size = Size(size.width, barH),
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        color = primaryColor,
                        topLeft = Offset(0f, y),
                        size = Size(size.width * frac, barH),
                        cornerRadius = radius
                    )
                    drawCircle(
                        color = TimelinePlayhead,
                        radius = 5.dp.toPx(),
                        center = Offset(size.width * frac, size.height * 0.5f)
                    )
                }

                Text(
                    text = "${formatTimecode(currentTime)} / ${formatTimecode(duration)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = strings.tileCounter(currentTile, totalTiles),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary
                )

                FilterChip(
                    selected = manualMode,
                    onClick = { onToggleManual(!manualMode) },
                    label = {
                        Text(
                            text = if (manualMode) strings.modeManual else strings.modeAuto,
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier.height(26.dp)
                )

                IconButton(
                    onClick = onExpand,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = strings.expandTimeline,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun pickTickStep(pixelsPerSecond: Float): Double {
    val candidates = doubleArrayOf(0.05, 0.1, 0.25, 0.5, 1.0, 2.0, 5.0, 10.0, 15.0, 30.0, 60.0)
    for (step in candidates) {
        if (step * pixelsPerSecond >= 64f) return step
    }
    return 120.0
}

private fun formatRulerTime(seconds: Double, tickStep: Double): String {
    if (tickStep < 0.25) {
        val totalCs = max(0, (seconds * 100.0).roundToInt())
        val mins = totalCs / 6000
        val secs = (totalCs % 6000) / 100
        val cs = totalCs % 100
        return "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}.${cs.toString().padStart(2, '0')}"
    }
    val totalTenths = max(0, (seconds * 10.0).roundToInt())
    val mins = totalTenths / 600
    val secs = (totalTenths % 600) / 10
    val tenths = totalTenths % 10
    val mStr = mins.toString().padStart(2, '0')
    val sStr = secs.toString().padStart(2, '0')
    return if (tickStep < 1.0) "$mStr:$sStr.$tenths" else "$mStr:$sStr"
}

private fun formatTimecode(seconds: Double): String {
    val negative = seconds < 0.0
    val csTotal = (abs(seconds) * 100.0).roundToInt()
    val mins = csTotal / 6000
    val secs = (csTotal % 6000) / 100
    val cs = csTotal % 100
    val prefix = if (negative) "-" else ""
    return "$prefix${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}.${cs.toString().padStart(2, '0')}"
}
