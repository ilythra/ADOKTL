package com.adoktl.android.session

import android.content.Context
import android.net.Uri
import android.opengl.GLSurfaceView
import com.adoktl.android.audio.AndroidGameAudio
import com.adoktl.android.gfx.AndroidAssets
import com.adoktl.android.service.AdoktlKeepAliveService
import com.adoktl.level.LevelData
import com.adoktl.level.LevelParser
import com.adoktl.play.LevelLoadCoordinator
import com.adoktl.play.LevelPlayer
import com.adoktl.play.PlayState
import com.adoktl.play.TimelineOverview
import com.adoktl.play.resolvePlaybackElapsed
import com.adoktl.render.gfx.GlesDevice
import com.adoktl.render.gfx.SceneAssets
import com.adoktl.render.scene.HudOverlayLine
import com.adoktl.render.scene.HudOverlayState
import com.adoktl.render.scene.SceneRenderer
import com.adoktl.settings.AppSettings
import com.adoktl.resources.ResourcePackManager
import com.adoktl.settings.SettingsStore
import com.adoktl.ui.i18n.resolveStrings
import com.adoktl.ui.LevelLoadState
import com.adoktl.ui.SessionHudState
import com.adoktl.ui.TextureCompressionPrompt
import com.adoktl.ui.TexturePromptChoice
import com.adoktl.util.DebugLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Android level playback & editor session backed by [GLSurfaceView.Renderer],
 * [GlesDevice], shared [SceneRenderer], [AndroidAssets], and [AndroidGameAudio].
 */
class AndroidLevelSession(
    context: Context,
    private val levelJson: String,
    private val baseDir: String?,
    private val explicitAudio: String? = null,
    private val levelFilePath: String? = null,
    private val archiveEntry: String? = null
) : GLSurfaceView.Renderer {

    private val appContext = context.applicationContext

    @Volatile var level: LevelData? = null
        private set
    @Volatile var player: LevelPlayer? = null
        private set
    @Volatile var timelineOverview: TimelineOverview? = null
        private set
    @Volatile var waveformPeaks: FloatArray = FloatArray(0)
        private set
    @Volatile var audioStartOffsetSeconds: Double = 0.0
        private set
    @Volatile var audioDurationSeconds: Double = 0.0
        private set

    var appSettings: AppSettings = AppSettings.DEFAULT
        set(value) {
            field = value
            audio.hitsoundEnabled = value.hitsoundEnabled
            synchronized(playerLock) {
                player?.let { p ->
                    p.showTrail = value.showTrail
                    p.trailSampleMode = value.trailSampleMode
                }
            }
        }

    private val audio = AndroidGameAudio()
    private val playerLock = Any()

    private val _loadState = MutableStateFlow(
        LevelLoadState(visible = true, progress = 0f, stage = "Preparing")
    )
    val loadState: StateFlow<LevelLoadState> = _loadState.asStateFlow()

    private val _hudState = MutableStateFlow(SessionHudState())
    val hudState: StateFlow<SessionHudState> = _hudState.asStateFlow()

    @Volatile var ready: Boolean = false
        private set
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private var renderer: SceneRenderer? = null
    private var device: GlesDevice? = null
    private var baseAssets: SceneAssets? = null

    private var surfaceWidth = 1
    private var surfaceHeight = 1

    @Volatile private var started = false
    @Volatile private var disposed = false
    @Volatile private var viewportVisible = true
    @Volatile private var levelAssetsLoaded = false
    @Volatile private var filterWarmupDone = false
    @Volatile private var firstFrameCompleted = false

    @Volatile private var decodedLevelAssets: AndroidAssets.DecodedLevelAssets? = null
    @Volatile private var chosenMaxEdge = 0
    @Volatile private var resolvedBaseDir: String? = baseDir
    @Volatile private var resolvedExplicitAudio: String? = explicitAudio
    @Volatile private var resolvedSafAudioUri: Uri? = null
    @Volatile private var resolvedSafAudioName: String? = null
    @Volatile private var resolvedSafImageUris: Map<String, Uri> = emptyMap()
    private var sessionTempDir: File? = null
    private var gpuUploadSession: AndroidAssets.GpuUploadSession? = null
    private var loadThread: Thread? = null

    private val texturePromptLock = Object()
    @Volatile private var texturePromptChoice: TexturePromptChoice? = null

    // Timing & audio clock sync state
    private var startNanos = 0L
    private var lastNanos = 0L
    private var lastPlayingElapsed = 0.0
    private var lastAudioStartNanos = 0L
    private var musicStartDelay = 0.0
    private var hitTimeOrigin = 0.0
    private var hitTrackDurationSeconds = 0.0
    private var resumeAfterScrub = false

    // Free-preview camera offset & zoom multiplier when paused / idle
    @Volatile private var previewOffsetX = 0.0
    @Volatile private var previewOffsetY = 0.0
    @Volatile private var previewZoomMul = 1.0

    // FPS tracking on GL thread
    private var fpsWindowStartNanos = 0L
    private var fpsFrameCount = 0
    private var currentFps = 0f
    private var currentFrameMs = 0f
    private var lastHudEmitNanos = 0L

    fun start() {
        if (started) return
        started = true
        val now = System.nanoTime()
        startNanos = now
        lastNanos = now
        fpsWindowStartNanos = now
        _loadState.value = LevelLoadState(
            visible = true,
            progress = 0.03f,
            stage = "Reading level file"
        )
        loadThread = Thread({ prepare() }, "ADOKTL-AndroidLoad").apply {
            isDaemon = true
            start()
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val d = (device ?: GlesDevice().also { device = it }).apply {
            resetForContextLoss()
            init()
        }
        val loadedBase = AndroidAssets.load(d, appContext.assets)
        baseAssets = loadedBase
        val r = SceneRenderer(d)
        r.setAssets(loadedBase)
        renderer = r
        gpuUploadSession = null
        levelAssetsLoaded = false
        filterWarmupDone = false

        // If EGL context was recreated after Android sleep, re-decode decorations if cleared earlier.
        val p = player
        if (ready && decodedLevelAssets == null && p != null && (p.requiredImages.isNotEmpty() || p.requiredTexts.isNotEmpty())) {
            Thread({
                if (!disposed) {
                    decodedLevelAssets = AndroidAssets.decodeLevelAssets(
                        baseDir = resolvedBaseDir,
                        imagePaths = p.requiredImages,
                        texts = p.requiredTexts,
                        maxTextureEdge = chosenMaxEdge,
                        context = appContext,
                        safImageUris = resolvedSafImageUris,
                        isCancelled = { disposed }
                    )
                }
            }, "ADOKTL-TexRestore").apply { isDaemon = true; start() }
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
    }

    override fun onDrawFrame(gl: GL10?) {
        val r = renderer ?: return
        val frameStart = System.nanoTime()
        if (disposed || !viewportVisible) {
            r.beginFrame(surfaceWidth, surfaceHeight, 0xFF000000.toInt())
            r.endFrame()
            lastNanos = frameStart
            try { Thread.sleep(32) } catch (_: InterruptedException) {}
            return
        }
        if (!ready) {
            r.beginFrame(surfaceWidth, surfaceHeight, 0xFF000000.toInt())
            r.endFrame()
            lastNanos = frameStart
            try { Thread.sleep(32) } catch (_: InterruptedException) {}
            return
        }
        frame(r, surfaceWidth, surfaceHeight)

        val targetFps = when (appSettings.targetFramerate) {
            "30" -> 30L
            "60" -> 60L
            "120" -> 120L
            else -> 0L
        }
        if (targetFps > 0L && firstFrameCompleted) {
            val targetNs = 1_000_000_000L / targetFps
            val spent = System.nanoTime() - frameStart
            val sleepMs = (targetNs - spent) / 1_000_000L
            if (sleepMs > 0) {
                try { Thread.sleep(sleepMs) } catch (_: InterruptedException) {}
            }
        }
    }

    fun releaseGlOnGlThread() {
        try {
            device?.disposeGpuOnCurrentContext()
        } catch (t: Throwable) {
            DebugLog.log("GLES dispose recovered: ${t.message}")
        }
    }

    private fun prepare() {
        try {
            val rawSource = levelFilePath?.takeIf { it.isNotBlank() }
            val sourceUri = rawSource?.takeIf { it.startsWith("content://") || it.startsWith("file://") }?.let { Uri.parse(it) }
            val directSourceFile: File? = when {
                rawSource == null -> null
                sourceUri != null -> AndroidSafResolver.resolveDirectFile(appContext, sourceUri)
                else -> File(rawSource)
            }
            val displayTitle = directSourceFile?.name
                ?: sourceUri?.let { AndroidLevelArchive.queryDisplayName(appContext, it) }
                ?: "Chart"
            val strings = resolveStrings(
                SettingsStore.load().language,
                ResourcePackManager.state.value.availableLanguages
            )
            AdoktlKeepAliveService.startOrUpdate(
                context = appContext,
                title = displayTitle,
                text = strings.keepaliveLoadingBg,
                isPlayback = false
            )

            val parsed: LevelData
            val createdPlayer: LevelPlayer

            val isIlytx = rawSource != null && AndroidLevelArchive.isIlytxPathOrUri(appContext, rawSource)
            val isZip = rawSource != null && !isIlytx && AndroidLevelArchive.isZipPathOrUri(appContext, rawSource)

            if (levelJson.isBlank() && rawSource != null && isIlytx) {
                val sizeKb = max(1L, AndroidLevelArchive.querySourceSizeBytes(appContext, rawSource) / 1024L)
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.02f,
                    stage = "Decompressing ilytx archive",
                    detail = "$sizeKb KB"
                )
                val extracted = AndroidLevelArchive.extractIlytxFromPathOrUri(
                    context = appContext,
                    pathOrUri = rawSource,
                    isCancelled = { disposed }
                ) { stage, frac ->
                    if (!disposed) {
                        _loadState.value = LevelLoadState(
                            visible = true,
                            progress = (0.02f + frac * 0.14f).coerceIn(0.02f, 0.16f),
                            stage = stage,
                            detail = "$sizeKb KB"
                        )
                    }
                }
                if (disposed) {
                    extracted.tempDir.deleteRecursively()
                    return
                }
                sessionTempDir = extracted.tempDir
                resolvedBaseDir = extracted.tempDir.absolutePath
                resolvedExplicitAudio = extracted.explicitAudio ?: explicitAudio
                parsed = extracted.levelData
                level = parsed

                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.18f,
                    stage = "Building chart & timeline",
                    detail = "${parsed.angleData.size} tiles"
                )
                createdPlayer = LevelPlayer(parsed).apply {
                    showTrail = appSettings.showTrail
                    trailSampleMode = appSettings.trailSampleMode
                }
            } else if (levelJson.isBlank() && rawSource != null && isZip) {
                val sizeKb = max(1L, AndroidLevelArchive.querySourceSizeBytes(appContext, rawSource) / 1024L)
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.02f,
                    stage = "Extracting ZIP archive",
                    detail = "$sizeKb KB"
                )
                if (directSourceFile != null) {
                    AndroidLevelArchive.openZipChart(appContext, directSourceFile, archiveEntry).use { zipCtx ->
                        sessionTempDir = zipCtx.tempDir
                        resolvedBaseDir = zipCtx.tempDir.absolutePath
                        if (disposed) return

                        parsed = zipCtx.levelData
                        level = parsed
                        _loadState.value = LevelLoadState(
                            visible = true,
                            progress = 0.14f,
                            stage = "Building chart & timeline",
                            detail = "${parsed.angleData.size} tiles"
                        )
                        createdPlayer = LevelPlayer(parsed).apply {
                            showTrail = appSettings.showTrail
                            trailSampleMode = appSettings.trailSampleMode
                        }
                        if (disposed) return

                        val audioFile = AndroidLevelArchive.extractZipAudio(zipCtx, directSourceFile)
                        if (audioFile != null) {
                            resolvedExplicitAudio = audioFile.absolutePath
                        }
                        val neededImages = ArrayList<String>(createdPlayer.requiredImages.size + 1).apply {
                            addAll(createdPlayer.requiredImages)
                            if (parsed.settings.trackTexture.isNotBlank()) add(parsed.settings.trackTexture)
                        }
                        if (neededImages.isNotEmpty()) {
                            AndroidLevelArchive.extractZipImages(
                                ctx = zipCtx,
                                zipRawFile = directSourceFile,
                                imagePaths = neededImages,
                                isCancelled = { disposed }
                            ) { done, total ->
                                val frac = if (total > 0) done.toFloat() / total else 1f
                                _loadState.value = LevelLoadState(
                                    visible = true,
                                    progress = (0.18f + frac * 0.12f).coerceIn(0.18f, 0.30f),
                                    stage = "Extracting ZIP archive",
                                    detail = "$done / $total images"
                                )
                            }
                        }
                    }
                } else {
                    val uri = sourceUri ?: throw IllegalStateException("Invalid ZIP source: $rawSource")
                    val streamed = AndroidLevelArchive.extractZipChartFromUri(
                        context = appContext,
                        uri = uri,
                        targetEntryPath = archiveEntry,
                        isCancelled = { disposed }
                    ) { done, total ->
                        val frac = if (total > 0) done.toFloat() / total else 1f
                        _loadState.value = LevelLoadState(
                            visible = true,
                            progress = (0.12f + frac * 0.16f).coerceIn(0.12f, 0.28f),
                            stage = "Extracting ZIP archive",
                            detail = "$done / $total images"
                        )
                    }
                    if (disposed) {
                        streamed.tempDir.deleteRecursively()
                        return
                    }
                    sessionTempDir = streamed.tempDir
                    resolvedBaseDir = streamed.tempDir.absolutePath
                    if (streamed.explicitAudio != null) {
                        resolvedExplicitAudio = streamed.explicitAudio
                    }
                    parsed = streamed.levelData
                    level = parsed
                    _loadState.value = LevelLoadState(
                        visible = true,
                        progress = 0.28f,
                        stage = "Building chart & timeline",
                        detail = "${parsed.angleData.size} tiles"
                    )
                    createdPlayer = LevelPlayer(parsed).apply {
                        showTrail = appSettings.showTrail
                        trailSampleMode = appSettings.trailSampleMode
                    }
                }
            } else {
                val rawJson = if (levelJson.isBlank() && rawSource != null) {
                    if (directSourceFile != null) {
                        directSourceFile.readText(Charsets.UTF_8)
                    } else {
                        AndroidLevelArchive.readTextFromPathOrUri(appContext, rawSource)
                    }
                } else {
                    levelJson
                }
                if (disposed) return
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.08f,
                    stage = "Parsing level",
                    detail = "${max(1, rawJson.length / 1024)} KB"
                )
                parsed = LevelParser.parse(rawJson)
                if (disposed) return
                level = parsed
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.18f,
                    stage = "Building chart & timeline",
                    detail = "${parsed.angleData.size} tiles"
                )
                createdPlayer = LevelPlayer(parsed).apply {
                    showTrail = appSettings.showTrail
                    trailSampleMode = appSettings.trailSampleMode
                }
            }

            val overview = createdPlayer.timelineOverview
            if (disposed) return
            player = createdPlayer
            timelineOverview = overview

            // If opened via SAF folder tree, resolve direct content:// URIs without copying assets to disk.
            AndroidSafResolver.parseSafRef(resolvedBaseDir)?.let { safRef ->
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.24f,
                    stage = "Reading level assets"
                )
                val safAssets = AndroidSafResolver.resolveNeededSafAssets(
                    context = appContext,
                    safRef = safRef,
                    level = parsed,
                    player = createdPlayer,
                    isCancelled = { disposed }
                )
                if (disposed) return
                resolvedSafAudioUri = safAssets.audioUri
                resolvedSafAudioName = safAssets.audioName
                resolvedSafImageUris = safAssets.imageUris
                resolvedBaseDir = null
            }

            val (delaySec, originSec) = LevelLoadCoordinator.computeSyncTiming(parsed, createdPlayer.chart)
            musicStartDelay = delaySec
            hitTimeOrigin = originSec

            val hitEvents = createdPlayer.hitEventsForSynthesis()
            val neededHitTypes = LevelLoadCoordinator.collectNeededHitsoundTypes(hitEvents)

            val (musicFile, pitch, volume) = resolveMusic(parsed)
            val safMusicUri = resolvedSafAudioUri
            val safMusicName = resolvedSafAudioName
            val musicLabel = safMusicName ?: musicFile?.name ?: "No audio"
            val imgCount = createdPlayer.requiredImages.size
            val txtCount = createdPlayer.requiredTexts.size

            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.34f,
                stage = "Synthesizing hitsounds",
                detail = "0 / ${hitEvents.size} hits"
            )

            val musicDone = java.util.concurrent.atomic.AtomicBoolean(false)
            val hitsDone = java.util.concurrent.atomic.AtomicBoolean(false)
            val probeDone = java.util.concurrent.atomic.AtomicBoolean(imgCount == 0 && txtCount == 0)
            fun updatePostHitsoundProgress() {
                if (disposed || !hitsDone.get()) return
                when {
                    !musicDone.get() -> {
                        _loadState.value = LevelLoadState(
                            visible = true,
                            progress = 0.78f,
                            stage = "Decoding audio",
                            detail = musicLabel
                        )
                    }
                    !probeDone.get() -> {
                        _loadState.value = LevelLoadState(
                            visible = true,
                            progress = 0.78f,
                            stage = "Reading texture metadata",
                            detail = "$imgCount images"
                        )
                    }
                }
            }

            val parallelProbe = LevelLoadCoordinator.runParallelMediaAndProbe(
                needProbe = imgCount > 0 || txtCount > 0,
                musicLabel = musicLabel,
                isCancelled = { disposed },
                loadMusic = {
                    try {
                        if (safMusicUri != null) {
                            audio.loadMusicFromUri(
                                context = appContext,
                                uri = safMusicUri,
                                displayName = safMusicName ?: "audio",
                                pitchPercent = pitch,
                                volumePercent = volume
                            )
                        } else if (musicFile != null) {
                            audio.loadMusic(musicFile.absolutePath, pitch, volume)
                        }
                        if (!disposed) {
                            waveformPeaks = audio.extractWaveformPeaks(640)
                        }
                    } finally {
                        musicDone.set(true)
                        updatePostHitsoundProgress()
                    }
                },
                loadAndSynthesizeHitsounds = {
                    audio.loadBundledHitsounds(appContext.assets, neededHitTypes)
                    if (disposed) return@runParallelMediaAndProbe
                    audio.synthesizeHitsounds(
                        hitEvents,
                        createdPlayer.chart.totalDuration() + 2.0,
                        isCancelled = { disposed }
                    ) { done, total ->
                        val frac = if (total > 0) done.toFloat() / total else 1f
                        _loadState.value = LevelLoadState(
                            visible = true,
                            progress = (0.36f + frac * 0.42f).coerceIn(0.36f, 0.78f),
                            stage = "Synthesizing hitsounds",
                            detail = "$done / $total hits"
                        )
                    }
                    hitsDone.set(true)
                    updatePostHitsoundProgress()
                },
                probeTextures = {
                    try {
                        AndroidAssets.probeLevelTextures(
                            baseDir = resolvedBaseDir,
                            imagePaths = createdPlayer.requiredImages,
                            texts = createdPlayer.requiredTexts,
                            context = appContext,
                            safImageUris = resolvedSafImageUris
                        )
                    } finally {
                        probeDone.set(true)
                        updatePostHitsoundProgress()
                    }
                }
            )
            if (disposed) return

            audioStartOffsetSeconds = musicStartDelay - hitTimeOrigin
            audioDurationSeconds = audio.musicDurationSeconds()
            hitTrackDurationSeconds = audio.hitTrackDurationSeconds()
            audio.hitsoundEnabled = appSettings.hitsoundEnabled
            audio.configureSync(musicStartDelay, hitTimeOrigin)

            if (imgCount > 0 || txtCount > 0) {
                val totalRes = imgCount + txtCount
                var waitedMs = 0
                while (!disposed && GlesDevice.lastKnownGpuLimits == null && waitedMs < 180) {
                    Thread.sleep(15)
                    waitedMs += 15
                }
                val gpuSnap = GlesDevice.lastKnownGpuLimits
                val probe = parallelProbe ?: AndroidAssets.probeLevelTextures(
                    baseDir = resolvedBaseDir,
                    imagePaths = createdPlayer.requiredImages,
                    texts = createdPlayer.requiredTexts,
                    context = appContext,
                    safImageUris = resolvedSafImageUris
                )
                val budget = AndroidAssets.assessTextureMemory(appContext, probe, gpuSnap)
                var maxEdge = 0
                if (budget.needsCompressionPrompt) {
                    synchronized(texturePromptLock) { texturePromptChoice = null }
                    val toMb = { bytes: Long -> ((bytes + 512L * 1024L) / (1024L * 1024L)).toInt().coerceAtLeast(0) }
                    _loadState.value = LevelLoadState(
                        visible = true,
                        progress = 0.78f,
                        stage = "Waiting for texture compression choice",
                        detail = "$totalRes images",
                        texturePrompt = TextureCompressionPrompt(
                            estimatedVramMb = toMb(budget.estimatedVramBytes),
                            compressedVramMb = toMb(budget.compressedVramBytes),
                            availableVramMb = null,
                            availableRamMb = toMb(budget.availableRamBytes),
                            imageCount = probe.imageCount,
                            maxWidth = probe.maxWidth,
                            maxHeight = probe.maxHeight,
                            targetMaxEdge = budget.targetMaxEdge,
                            exceedsHardwareMaxTextureSize = budget.exceedsHardwareMaxTextureSize
                        )
                    )
                    var decision: TexturePromptChoice? = null
                    synchronized(texturePromptLock) {
                        while (!disposed && texturePromptChoice == null) {
                            try { texturePromptLock.wait(100) } catch (_: InterruptedException) { break }
                        }
                        decision = texturePromptChoice
                    }
                    if (disposed || decision == null || decision == TexturePromptChoice.CANCEL) return
                    if (decision == TexturePromptChoice.COMPRESS) {
                        maxEdge = budget.targetMaxEdge
                    }
                }
                chosenMaxEdge = maxEdge
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.79f,
                    stage = "Loading textures",
                    detail = "0 / $totalRes images"
                )
                decodedLevelAssets = AndroidAssets.decodeLevelAssets(
                    baseDir = resolvedBaseDir,
                    imagePaths = createdPlayer.requiredImages,
                    texts = createdPlayer.requiredTexts,
                    maxTextureEdge = maxEdge,
                    estimatedRawBytes = probe.totalRawBytes,
                    context = appContext,
                    safImageUris = resolvedSafImageUris,
                    isCancelled = { disposed }
                ) { done, total ->
                    val frac = if (total > 0) done.toFloat() / total else 1f
                    _loadState.value = LevelLoadState(
                        visible = true,
                        progress = (0.79f + frac * 0.13f).coerceIn(0.79f, 0.92f),
                        stage = "Loading textures",
                        detail = "$done / $total images"
                    )
                }
            }
            if (disposed) return

            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.93f,
                stage = "Initializing preview"
            )
            synchronized(playerLock) {
                createdPlayer.seekToLevelTime(0.0)
                emitHudLocked(createdPlayer)
            }
            ready = true
            _isReady.value = true
            AdoktlKeepAliveService.startOrUpdate(
                context = appContext,
                title = displayTitle,
                text = strings.stageReady,
                isPlayback = true
            )
            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.95f,
                stage = "Uploading GPU textures",
                detail = if ((imgCount + txtCount) > 0) "0 / ${imgCount + txtCount} images" else ""
            )
        } catch (t: Throwable) {
            if (t is VirtualMachineError && t !is OutOfMemoryError) throw t
            decodedLevelAssets = null
            AdoktlKeepAliveService.stop(appContext)
            if (t is OutOfMemoryError) System.gc()
            if (!disposed) {
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0f,
                    stage = "Failed to load level",
                    error = if (t is OutOfMemoryError) {
                        "OOM_TEXTURES:${t.message ?: "OOM"}"
                    } else {
                        t.message ?: t::class.simpleName ?: "Unknown error"
                    }
                )
            }
            DebugLog.log("Android level load failed: ${t.message}")
            t.printStackTrace()
        }
    }

    private fun frame(renderer: SceneRenderer, width: Int, height: Int) {
        val now = System.nanoTime()
        fpsFrameCount++
        if (fpsWindowStartNanos == 0L) fpsWindowStartNanos = now
        val windowNs = now - fpsWindowStartNanos
        if (windowNs >= 500_000_000L) {
            currentFps = (fpsFrameCount * 1_000_000_000.0 / windowNs).toFloat()
            currentFrameMs = (windowNs / 1_000_000.0 / fpsFrameCount).toFloat()
            fpsFrameCount = 0
            fpsWindowStartNanos = now
        }

        val p = player
        if (!ready || p == null) {
            renderer.beginFrame(width, height, 0xFF000000.toInt())
            renderer.endFrame()
            lastNanos = now
            return
        }

        val d = device
        if (!levelAssetsLoaded && d != null) {
            val decoded = decodedLevelAssets
            if (decoded != null && decoded.totalCount > 0) {
                val upload = gpuUploadSession ?: AndroidAssets.GpuUploadSession(
                    baseAssets ?: renderer.assets,
                    decoded
                ).also { gpuUploadSession = it }
                val merged = upload.uploadStep(d, maxNanos = 16_000_000L)
                val frac = if (upload.total > 0) upload.uploaded.toFloat() / upload.total else 1f
                if (!firstFrameCompleted) {
                    _loadState.value = LevelLoadState(
                        visible = true,
                        progress = (0.94f + frac * 0.04f).coerceIn(0.94f, 0.98f),
                        stage = "Uploading GPU textures",
                        detail = "${upload.uploaded} / ${upload.total} images"
                    )
                }
                if (merged == null) {
                    renderer.beginFrame(width, height, 0xFF000000.toInt())
                    renderer.endFrame()
                    lastNanos = now
                    return
                }
                renderer.setAssets(merged)
                gpuUploadSession = null
                decodedLevelAssets = null
                d.releaseUploadScratch()
                levelAssetsLoaded = true
            } else if (p.requiredImages.isEmpty() && p.requiredTexts.isEmpty()) {
                levelAssetsLoaded = true
            }
        }

        if (!filterWarmupDone) {
            filterWarmupDone = true
            if (p.filterTimeline.usedFilterNames.isNotEmpty()) {
                renderer.warmUpFilters(p.filterTimeline.usedFilterNames)
            }
        }

        val dt = ((now - lastNanos) / 1_000_000_000.0).coerceIn(0.0, 0.1)
        lastNanos = now

        val viewportAspect = width.toDouble() / max(1, height).toDouble()
        var hudOverlay = HudOverlayState(visible = false)
        val snapshot = synchronized(playerLock) {
            p.showTrail = appSettings.showTrail
            p.trailSampleMode = appSettings.trailSampleMode

            if (p.state == PlayState.PLAYING) {
                val synced = resolvePlaybackElapsed(
                    nowNanos = now,
                    startNanos = startNanos,
                    lastAudioStartNanos = lastAudioStartNanos,
                    lastPlayingElapsed = lastPlayingElapsed,
                    hwElapsed = audio.unifiedElapsedSeconds(),
                    audioRunning = audio.isUnifiedRunning()
                )
                startNanos = synced.updatedStartNanos
                lastPlayingElapsed = synced.elapsed
                p.update(dt, synced.elapsed)
                if (p.state == PlayState.FINISHED) {
                    audio.pauseUnified()
                }
            }

            var snap = p.snapshot(dt, viewportAspect = viewportAspect)
            if (p.state != PlayState.PLAYING && (previewOffsetX != 0.0 || previewOffsetY != 0.0 || previewZoomMul != 1.0)) {
                snap = snap.copy(
                    camera = snap.camera.copy(
                        x = snap.camera.x + previewOffsetX,
                        y = snap.camera.y + previewOffsetY,
                        zoom = snap.camera.zoom * previewZoomMul
                    )
                )
            }

            if (now - lastHudEmitNanos >= 30_000_000L) {
                emitHudLocked(p)
                lastHudEmitNanos = now
            }
            hudOverlay = buildHudOverlayLocked(p)
            snap
        }

        renderer.beginFrame(width, height, snapshot.background)
        renderer.render(snapshot)
        renderer.renderHudOverlay(hudOverlay)
        renderer.endFrame()
        if (!firstFrameCompleted) {
            firstFrameCompleted = true
            _loadState.value = LevelLoadState(visible = false, progress = 1f, stage = "Ready")
        }
    }

    private fun buildHudOverlayLocked(p: LevelPlayer): HudOverlayState {
        val count = p.chart.count
        val safeTile = p.currentTile.coerceIn(0, max(0, count - 1))
        val fpsInt = currentFps.roundToInt().coerceAtLeast(0)
        val msTenths = (currentFrameMs * 10f).roundToInt() / 10f
        val stateTag = when (p.state) {
            PlayState.IDLE -> "PREVIEW"
            PlayState.PLAYING -> "PLAY"
            PlayState.PAUSED -> "PAUSE"
            PlayState.FINISHED -> "CLEAR"
            PlayState.DEAD -> "FAIL"
        }
        val modeTag = if (p.manualMode) "MANUAL" else "AUTO"
        val fpsLine = if (appSettings.showStats) "$fpsInt FPS (${msTenths}ms)" else "$fpsInt FPS"
        val stateLine = "$stateTag / $modeTag"

        val bpmRounded = (p.chart.tileBPM.getOrElse(safeTile) { 100.0 } * 10.0).roundToInt() / 10.0
        val planets = p.chart.tileNumPlanets.getOrElse(safeTile) { 2 }
        val planetTag = if (planets > 2) " (${planets}P)" else ""

        val lines = ArrayList<HudOverlayLine>(5)
        val stateColor = when (p.state) {
            PlayState.PLAYING -> 0xCCE8F7FF.toInt()
            PlayState.PAUSED -> 0xCCFFE6B0.toInt()
            PlayState.DEAD -> 0xCCFFB4AB.toInt()
            else -> 0xCCE0ECFF.toInt()
        }
        lines.add(HudOverlayLine(text = fpsLine, colorArgb = stateColor, scale = 1.0f))
        lines.add(HudOverlayLine(text = stateLine, colorArgb = stateColor, scale = 0.92f))
        lines.add(HudOverlayLine(text = "$bpmRounded BPM", colorArgb = 0xBFE2E8F0.toInt(), scale = 0.90f))
        lines.add(HudOverlayLine(text = "Tile ${p.currentTile}/$count$planetTag", colorArgb = 0xBFE2E8F0.toInt(), scale = 0.90f))
        if (p.manualMode && (p.combo > 0 || p.judgement != null)) {
            val judg = p.judgement
            val judgStr = judg?.let { " (${it.name.replace('_', ' ')})" } ?: ""
            lines.add(
                HudOverlayLine(
                    text = "Combo ${p.combo}$judgStr",
                    colorArgb = 0xCC99F6E4.toInt(),
                    scale = 0.90f
                )
            )
        }
        return HudOverlayState(visible = true, lines = lines)
    }

    private fun emitHudLocked(p: LevelPlayer) {
        val count = p.chart.count
        val safeTile = p.currentTile.coerceIn(0, max(0, count - 1))
        _hudState.value = SessionHudState(
            timeInLevel = p.timeInLevel,
            totalDuration = p.chart.totalDuration(),
            currentTile = p.currentTile,
            totalTiles = count,
            combo = p.combo,
            score = p.score,
            state = p.state,
            bpm = p.chart.tileBPM.getOrElse(safeTile) { 100.0 },
            judgment = p.judgement,
            manualMode = p.manualMode,
            planetCount = p.chart.tileNumPlanets.getOrElse(safeTile) { 2 },
            fps = currentFps,
            frameMs = currentFrameMs
        )
    }

    fun panPreview(dxPixels: Float, dyPixels: Float, viewHeightPx: Int) {
        synchronized(playerLock) {
            val p = player ?: return
            if (p.state == PlayState.PLAYING) return
            val snap = p.snapshot(0.0, includeTrails = false)
            val worldHeight = snap.camera.baseFrustumSize *
                ((snap.camera.zoom * previewZoomMul) / 100.0) *
                snap.camera.pulse
            val worldPerPx = worldHeight / max(1, viewHeightPx)
            val wx = -dxPixels * worldPerPx
            val wy = dyPixels * worldPerPx
            val rad = snap.camera.rotationDeg * PI / 180.0
            val c = cos(rad)
            val s = sin(rad)
            previewOffsetX += wx * c - wy * s
            previewOffsetY += wx * s + wy * c
        }
    }

    fun zoomPreview(zoomFactor: Float) {
        synchronized(playerLock) {
            val p = player ?: return
            if (p.state == PlayState.PLAYING) return
            if (zoomFactor <= 0f) return
            // Pinch spread (> 1.0) shrinks frustum -> smaller zoomPct.
            previewZoomMul = (previewZoomMul / zoomFactor.toDouble()).coerceIn(0.15, 6.0)
        }
    }

    fun resetPreviewCamera() {
        synchronized(playerLock) {
            previewOffsetX = 0.0
            previewOffsetY = 0.0
            previewZoomMul = 1.0
        }
    }

    fun onManualHit() {
        synchronized(playerLock) {
            val p = player ?: return
            if (p.state == PlayState.PLAYING && p.manualMode) {
                p.press()
                emitHudLocked(p)
            }
        }
    }

    fun togglePlayPause() {
        synchronized(playerLock) {
            val p = player ?: return
            when (p.state) {
                PlayState.IDLE, PlayState.FINISHED -> startPlaybackLocked(p)
                PlayState.PLAYING -> {
                    p.pause()
                    audio.pauseUnified()
                    emitHudLocked(p)
                }
                PlayState.PAUSED -> {
                    previewOffsetX = 0.0
                    previewOffsetY = 0.0
                    previewZoomMul = 1.0
                    p.resume()
                    val now = System.nanoTime()
                    lastNanos = now
                    lastPlayingElapsed = p.elapsed
                    startNanos = now - (p.elapsed * 1_000_000_000L).toLong()
                    lastAudioStartNanos = now
                    audio.startUnifiedAt(p.elapsed)
                    emitHudLocked(p)
                }
                PlayState.DEAD -> startPlaybackLocked(p, fromZero = true)
            }
        }
    }

    private fun startPlaybackLocked(p: LevelPlayer, fromZero: Boolean = false) {
        previewOffsetX = 0.0
        previewOffsetY = 0.0
        previewZoomMul = 1.0
        resumeAfterScrub = false
        audio.stopUnified()

        val origin = p.chart.timeOrigin()
        val startTimeInLevel = if (fromZero || p.state == PlayState.FINISHED) 0.0 else p.timeInLevel.coerceAtLeast(0.0)
        val startElapsed = if (fromZero || p.state == PlayState.FINISHED) 0.0 else (startTimeInLevel + origin).coerceAtLeast(0.0)
        p.start(manual = p.manualMode, fromTime = startElapsed)
        val now = System.nanoTime()
        lastPlayingElapsed = p.elapsed
        startNanos = now - (p.elapsed * 1_000_000_000.0).toLong()
        lastNanos = now
        lastAudioStartNanos = now
        audio.startUnifiedAt(p.elapsed)
        emitHudLocked(p)
    }

    fun stopToPreview() {
        synchronized(playerLock) {
            val p = player ?: return
            resumeAfterScrub = false
            audio.stopUnified()
            previewOffsetX = 0.0
            previewOffsetY = 0.0
            previewZoomMul = 1.0
            val manual = p.manualMode
            p.stop()
            p.manualMode = manual
            p.seekToLevelTime(0.0)
            val now = System.nanoTime()
            lastPlayingElapsed = 0.0
            startNanos = now
            lastNanos = now
            emitHudLocked(p)
        }
    }

    fun restart() {
        synchronized(playerLock) {
            val p = player ?: return
            startPlaybackLocked(p, fromZero = true)
        }
    }

    fun seekTo(timeInLevelSeconds: Double, isScrubbing: Boolean = false) {
        synchronized(playerLock) {
            val p = player ?: return
            commitSeekLocked(p, timeInLevelSeconds, isScrubbing)
        }
    }

    fun stepTile(delta: Int) {
        synchronized(playerLock) {
            val p = player ?: return
            val count = p.chart.count
            if (count == 0) return
            val targetTile = (p.currentTile + delta).coerceIn(0, count - 1)
            val targetTime = p.chart.tileStartTimes.getOrElse(targetTile) { 0.0 }
            commitSeekLocked(p, targetTime, isScrubbing = false)
        }
    }

    private fun commitSeekLocked(p: LevelPlayer, timeInLevelSeconds: Double, isScrubbing: Boolean) {
        val maxDur = max(0.0, p.chart.totalDuration())
        val target = timeInLevelSeconds.coerceIn(0.0, maxDur)
        val wasPlaying = p.state == PlayState.PLAYING

        if (isScrubbing) {
            if (wasPlaying) {
                resumeAfterScrub = true
                p.pause()
                audio.pauseUnified()
            }
            previewOffsetX = 0.0
            previewOffsetY = 0.0
            previewZoomMul = 1.0
            p.seekToLevelTime(target)
            val now = System.nanoTime()
            lastPlayingElapsed = p.elapsed
            startNanos = now - (p.elapsed * 1_000_000_000.0).toLong()
            lastNanos = now
            emitHudLocked(p)
            return
        }

        val shouldPlay = wasPlaying || resumeAfterScrub
        resumeAfterScrub = false
        audio.pauseUnified()
        previewOffsetX = 0.0
        previewOffsetY = 0.0
        previewZoomMul = 1.0

        p.seekToLevelTime(target)
        val now = System.nanoTime()
        lastPlayingElapsed = p.elapsed
        startNanos = now - (p.elapsed * 1_000_000_000.0).toLong()
        lastNanos = now

        if (shouldPlay) {
            if (p.state == PlayState.PAUSED) {
                p.resume()
            } else if (p.state != PlayState.PLAYING) {
                startPlaybackLocked(p, fromZero = false)
                return
            }
            lastAudioStartNanos = now
            audio.startUnifiedAt(p.elapsed)
        }
        emitHudLocked(p)
    }

    fun setViewportVisible(visible: Boolean) {
        viewportVisible = visible
        if (!visible) {
            pausePlaybackIfRunning()
        }
    }

    fun pausePlaybackIfRunning() {
        synchronized(playerLock) {
            val p = player ?: return
            if (p.state == PlayState.PLAYING) {
                p.pause()
                audio.pauseUnified()
                emitHudLocked(p)
            }
        }
    }

    fun setManualMode(manual: Boolean) {
        synchronized(playerLock) {
            val p = player ?: return
            p.manualMode = manual
            emitHudLocked(p)
        }
    }

    fun respondToTexturePrompt(choice: TexturePromptChoice) {
        synchronized(texturePromptLock) {
            texturePromptChoice = choice
            texturePromptLock.notifyAll()
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        AdoktlKeepAliveService.stop(appContext)
        synchronized(texturePromptLock) {
            texturePromptChoice = TexturePromptChoice.CANCEL
            texturePromptLock.notifyAll()
        }
        val lt = loadThread
        loadThread = null
        val tempDirToClean = sessionTempDir
        sessionTempDir = null
        device?.dispose()
        device = null
        renderer = null
        baseAssets = null
        decodedLevelAssets = null
        gpuUploadSession = null
        timelineOverview = null
        waveformPeaks = FloatArray(0)
        player = null
        level = null
        started = false
        Thread({
            try { lt?.join(500) } catch (_: InterruptedException) {}
            try { audio.dispose() } catch (_: Throwable) {}
            try { tempDirToClean?.deleteRecursively() } catch (_: Throwable) {}
        }, "ADOKTL-Dispose").apply {
            isDaemon = true
            start()
        }
    }

    private fun resolveMusic(parsed: LevelData): Triple<File?, Double, Double> {
        val pitch = parsed.settings.pitch.toDouble()
        val volume = parsed.settings.volume.toDouble()
        val dir = resolvedBaseDir?.let { File(it) }
        val audioPath = resolvedExplicitAudio
        if (audioPath != null) {
            val f = File(audioPath)
            if (f.exists()) return Triple(f, pitch, volume)
        }
        if (dir != null && dir.isDirectory) {
            val song = parsed.settings.songFilename
            if (song.isNotBlank()) {
                val f = File(dir, song)
                if (f.exists()) return Triple(f, pitch, volume)
            }
            val stem = parsed.settings.song.takeIf { it.isNotBlank() }
            if (stem != null) {
                for (ext in listOf("ogg", "mp3", "wav", "m4a", "flac")) {
                    val f = File(dir, "$stem.$ext")
                    if (f.exists()) return Triple(f, pitch, volume)
                }
            }
            val audioFile = dir.listFiles()?.firstOrNull {
                it.isFile && it.extension.lowercase() in setOf("ogg", "mp3", "wav", "m4a", "flac")
            }
            if (audioFile != null) return Triple(audioFile, pitch, volume)
        }
        return Triple(null, pitch, volume)
    }
}
