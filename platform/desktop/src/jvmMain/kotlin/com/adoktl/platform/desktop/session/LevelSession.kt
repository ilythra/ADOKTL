package com.adoktl.platform.desktop.session

import com.adoktl.level.LevelData
import com.adoktl.level.LevelParser
import com.adoktl.play.HitMargin
import com.adoktl.play.LevelLoadCoordinator
import com.adoktl.play.LevelPlayer
import com.adoktl.play.PlayState
import com.adoktl.play.TimelineOverview
import com.adoktl.play.resolvePlaybackElapsed
import com.adoktl.platform.desktop.audio.GameAudio
import com.adoktl.platform.desktop.gfx.D3D11Canvas
import com.adoktl.platform.desktop.gfx.D3D11Device
import com.adoktl.platform.desktop.gfx.DesktopAssets
import com.adoktl.platform.desktop.gfx.GlDevice
import com.adoktl.platform.desktop.gfx.VulkanCanvas
import com.adoktl.platform.desktop.gfx.VulkanDevice
import com.adoktl.platform.desktop.gfx.WinTimerPeriod
import com.adoktl.render.gfx.GfxDevice
import com.adoktl.render.gfx.SceneAssets
import com.adoktl.render.scene.HudOverlayLine
import com.adoktl.render.scene.HudOverlayState
import com.adoktl.render.scene.SceneRenderer
import com.adoktl.settings.AppSettings
import com.adoktl.ui.LevelLoadState
import com.adoktl.ui.SessionHudState
import com.adoktl.ui.TextureCompressionPrompt
import com.adoktl.ui.TexturePromptChoice
import com.adoktl.util.DebugLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GLCapabilities
import org.lwjgl.opengl.WGLEXTSwapControl
import org.lwjgl.opengl.awt.AWTGLCanvas
import org.lwjgl.opengl.awt.GLData
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.LockSupport
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.awt.event.MouseWheelEvent
import java.io.File
import javax.swing.SwingUtilities
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Owns one playable/editable level session: async loading, preview/playback
 * transport, scrubbing, audio sync, GL canvas, and render loop.
 */
class LevelSession(
    private val levelJson: String,
    private val baseDir: String?,
    private val explicitAudio: String? = null,
    private val levelFilePath: String? = null,
    private val archiveEntry: String? = null
) {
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

    private val audio = GameAudio()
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

    data class BackendFallbackNotice(
        val fromBackend: String,
        val toBackend: String,
        val reason: String
    )

    private val _activeBackend = MutableStateFlow("opengl")
    val activeBackend: StateFlow<String> = _activeBackend.asStateFlow()

    private val _fallbackNotice = MutableStateFlow<BackendFallbackNotice?>(null)
    val fallbackNotice: StateFlow<BackendFallbackNotice?> = _fallbackNotice.asStateFlow()

    fun dismissFallbackNotice() {
        _fallbackNotice.value = null
    }

    private val failedBackends = HashSet<String>()
    private var backendResolved = false

    private var canvas: java.awt.Canvas? = null
    private var glCanvas: GameCanvas? = null
    private var d3dCanvas: D3D11Canvas? = null
    private var vkCanvas: VulkanCanvas? = null
    private var renderer: SceneRenderer? = null
    private var device: GfxDevice? = null
    @Volatile private var usingDirectX = false
    @Volatile private var usingVulkan = false
    @Volatile private var baseAssets: SceneAssets? = null
    @Volatile private var textureStreamSession: DesktopAssets.TextureStreamSession? = null
    @Volatile private var decodedLevelAssets: DesktopAssets.DecodedLevelAssets? = null
    private var gpuUploadSession: DesktopAssets.GpuUploadSession? = null
    @Volatile private var levelAssetsLoaded = false
    @Volatile private var filterWarmupDone = false
    @Volatile private var firstFrameCompleted = false
    @Volatile private var running = false
    @Volatile private var resolvedBaseDir: String? = baseDir
    @Volatile private var resolvedExplicitAudio: String? = explicitAudio
    @Volatile private var sessionTempDir: File? = null
    private var loopThread: Thread? = null
    private var loadThread: Thread? = null

    @Volatile var onToggleFullscreen: () -> Unit = {}
    @Volatile var onExitFullscreen: () -> Unit = {}

    private var startNanos = 0L
    private var lastNanos = 0L
    private var lastPlayingElapsed = 0.0
    private var musicStartDelay = 0.0
    private var hitTimeOrigin = 0.0
    private var hitTrackDurationSeconds = 0.0
    private var resumeAfterScrub = false
    private var lastAudioStartNanos = 0L
    @Volatile private var viewportVisible = true
    private var started = false
    private var frameCounter = 0
    @Volatile private var disposed = false
    @Volatile private var glCaps: GLCapabilities? = null
    @Volatile private var glContextInitialized = false
    @Volatile private var gpuResourcesDisposed = false
    private var lastGlSwapInterval = -1
    private val texturePromptLock = Object()
    @Volatile private var texturePromptChoice: TexturePromptChoice? = null

    // Preview camera free-pan & zoom (cleared when playback starts)
    private var previewOffsetX = 0.0
    private var previewOffsetY = 0.0
    private var previewZoomMul = 1.0

    // FPS tracking on render thread
    private var fpsWindowStartNanos = 0L
    private var fpsFrameCount = 0
    private var currentFps = 0f
    private var currentFrameMs = 0f
    private var lastHudEmitNanos = 0L

    private fun resolveInitialBackend(): String {
        if (backendResolved) return _activeBackend.value
        backendResolved = true
        val pref = System.getenv("ADOKTL_RENDERER")?.trim()?.lowercase()
            ?.takeIf { it.isNotEmpty() }
            ?: appSettings.renderer.lowercase()
        val chosen = when (pref) {
            "vulkan", "vk" -> {
                if (VulkanDevice.isSupportedOnCurrentHost()) {
                    "vulkan"
                } else {
                    _fallbackNotice.value = BackendFallbackNotice("vulkan", "opengl", "UNSUPPORTED")
                    "opengl"
                }
            }
            "directx", "d3d11" -> {
                if (D3D11Device.isSupportedOnCurrentHost()) {
                    "directx"
                } else {
                    _fallbackNotice.value = BackendFallbackNotice("directx", "opengl", "UNSUPPORTED")
                    "opengl"
                }
            }
            else -> "opengl"
        }
        _activeBackend.value = chosen
        return chosen
    }

    private fun handleBackendInitFailure(failedKey: String, t: Throwable) {
        DebugLog.log("Backend '$failedKey' failed to initialize: ${t.message}")
        val nextKey = synchronized(failedBackends) {
            failedBackends.add(failedKey)
            when {
                failedKey == "vulkan" &&
                    D3D11Device.isSupportedOnCurrentHost() &&
                    "directx" !in failedBackends -> "directx"
                "opengl" !in failedBackends -> "opengl"
                else -> "opengl"
            }
        }
        renderer = null
        device = null
        baseAssets = null
        glContextInitialized = false
        gpuResourcesDisposed = true
        canvas = null
        vkCanvas = null
        d3dCanvas = null
        glCanvas = null
        usingVulkan = (nextKey == "vulkan")
        usingDirectX = (nextKey == "directx")
        _fallbackNotice.value = BackendFallbackNotice(
            fromBackend = failedKey,
            toBackend = nextKey,
            reason = t.message?.takeIf { it.isNotBlank() } ?: t::class.simpleName ?: "Unknown error"
        )
        _activeBackend.value = nextKey
    }

    fun createCanvas(): java.awt.Canvas {
        canvas?.let { return it }
        val backendKey = resolveInitialBackend()
        usingVulkan = (backendKey == "vulkan")
        usingDirectX = (backendKey == "directx")
        val c: java.awt.Canvas = when (backendKey) {
            "vulkan" -> VulkanCanvas(
                onInit = { d ->
                    glContextInitialized = true
                    gpuResourcesDisposed = false
                    device = d
                    println("[ADOKTL] Vulkan context initialized: ${d.backendInfo}")
                    val loadedBase = DesktopAssets.load(d)
                    baseAssets = loadedBase
                    renderer = SceneRenderer(d)
                    renderer!!.setAssets(loadedBase)
                    if (ready && !_loadState.value.visible) {
                        javax.swing.SwingUtilities.invokeLater { canvas?.requestFocusInWindow() }
                    }
                },
                onPaint = { w, h ->
                    val r = renderer ?: return@VulkanCanvas
                    if (frameCounter < 3) {
                        println("[ADOKTL] paintVulkan ${w}x${h} frame=$frameCounter")
                        frameCounter++
                    }
                    frame(r, w, h)
                },
                onDispose = {
                    gpuResourcesDisposed = true
                },
                onInitFailed = { err ->
                    handleBackendInitFailure("vulkan", err)
                }
            ).also { vkCanvas = it }
            "directx" -> D3D11Canvas(
                onInit = { d ->
                    glContextInitialized = true
                    gpuResourcesDisposed = false
                    device = d
                    println("[ADOKTL] Direct3D 11 context initialized: ${d.backendInfo}")
                    val loadedBase = DesktopAssets.load(d)
                    baseAssets = loadedBase
                    renderer = SceneRenderer(d)
                    renderer!!.setAssets(loadedBase)
                    if (ready && !_loadState.value.visible) {
                        javax.swing.SwingUtilities.invokeLater { canvas?.requestFocusInWindow() }
                    }
                },
                onPaint = { w, h ->
                    val r = renderer ?: return@D3D11Canvas
                    if (frameCounter < 3) {
                        println("[ADOKTL] paintD3D11 ${w}x${h} frame=$frameCounter")
                        frameCounter++
                    }
                    frame(r, w, h)
                },
                onDispose = {
                    gpuResourcesDisposed = true
                },
                onInitFailed = { err ->
                    handleBackendInitFailure("directx", err)
                }
            ).also { d3dCanvas = it }
            else -> {
                val data = GLData().apply {
                    majorVersion = 3
                    minorVersion = 3
                    profile = GLData.Profile.CORE
                    samples = 4
                    sampleBuffers = 1
                    swapInterval = if (appSettings.targetFramerate == "auto") 1 else 0
                    depthSize = 24
                    stencilSize = 0
                    sRGB = false
                }
                GameCanvas(data).also { glCanvas = it }
            }
        }
        canvas = c
        c.isFocusable = true
        c.background = java.awt.Color.BLACK
        c.ignoreRepaint = true

        c.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                when (e.keyCode) {
                    KeyEvent.VK_SPACE -> {
                        val p = player ?: return
                        if (p.state == PlayState.PLAYING && p.manualMode) onManualHit()
                        else togglePlayPause()
                    }
                    KeyEvent.VK_LEFT -> {
                        if (player?.state != PlayState.PLAYING) stepTile(-1)
                    }
                    KeyEvent.VK_RIGHT -> {
                        if (player?.state != PlayState.PLAYING) stepTile(1)
                    }
                    KeyEvent.VK_HOME -> {
                        if (player?.state != PlayState.PLAYING) seekTo(0.0)
                    }
                    KeyEvent.VK_END -> {
                        if (player?.state != PlayState.PLAYING) {
                            seekTo(player?.chart?.totalDuration() ?: 0.0)
                        }
                    }
                    KeyEvent.VK_R -> {
                        if (player?.state != PlayState.PLAYING) resetPreviewCamera()
                    }
                    KeyEvent.VK_F11 -> onToggleFullscreen()
                    KeyEvent.VK_ENTER -> {
                        if (e.isAltDown) onToggleFullscreen()
                    }
                    KeyEvent.VK_ESCAPE -> onExitFullscreen()
                }
            }
        })

        var dragLastX = 0
        var dragLastY = 0
        var pressX = 0
        var pressY = 0
        var dragging = false

        c.addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) {
                c.requestFocusInWindow()
                dragLastX = e.x
                dragLastY = e.y
                pressX = e.x
                pressY = e.y
                dragging = false
            }

            override fun mouseReleased(e: MouseEvent) {
                if (!dragging && e.button == MouseEvent.BUTTON1) {
                    val p = player
                    if (p != null && p.state == PlayState.PLAYING && p.manualMode) {
                        onManualHit()
                    }
                }
                dragging = false
            }
        })

        c.addMouseMotionListener(object : MouseMotionAdapter() {
            override fun mouseDragged(e: MouseEvent) {
                val p = player ?: return
                if (p.state == PlayState.PLAYING) return
                val dx = e.x - dragLastX
                val dy = e.y - dragLastY
                dragLastX = e.x
                dragLastY = e.y
                if (!dragging && kotlin.math.hypot((e.x - pressX).toDouble(), (e.y - pressY).toDouble()) > 4.0) {
                    dragging = true
                }
                if (dragging) {
                    panPreview(dx, dy, max(1, c.height))
                }
            }
        })

        c.addMouseWheelListener { e: MouseWheelEvent ->
            val p = player ?: return@addMouseWheelListener
            if (p.state != PlayState.PLAYING) {
                zoomPreview(e.preciseWheelRotation)
            }
        }

        return c
    }

    fun start() {
        if (started) return
        started = true
        if (levelJson.isBlank() && !levelFilePath.isNullOrBlank()) {
            val sizeKb = max(1L, File(levelFilePath).length() / 1024L)
            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.02f,
                stage = "Reading level file",
                detail = "$sizeKb KB"
            )
        } else {
            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.04f,
                stage = "Parsing level",
                detail = "${max(1, levelJson.length / 1024)} KB"
            )
        }
        loadThread = Thread({ prepare() }, "ADOKTL-Load").apply {
            isDaemon = true
            start()
        }
    }

    private fun prepare() {
        val loadStartNs = System.nanoTime()
        var readMs = 0L
        var parseMs = 0L
        var playerMs = 0L
        var probeMs = 0L
        var mediaDecodeMs = 0L
        try {
            val sourceFile = levelFilePath?.takeIf { it.isNotBlank() }?.let { File(it) }
            val parsed: LevelData
            val createdPlayer: LevelPlayer

            if (levelJson.isBlank() && sourceFile != null && DesktopLevelArchive.isIlytxFile(sourceFile)) {
                val sizeKb = max(1L, sourceFile.length() / 1024L)
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.02f,
                    stage = "Decompressing ilytx archive",
                    detail = "$sizeKb KB"
                )
                val tExtract = System.nanoTime()
                val extracted = DesktopLevelArchive.extractIlytx(
                    file = sourceFile,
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
                readMs = (System.nanoTime() - tExtract) / 1_000_000L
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
                val tPlayer = System.nanoTime()
                createdPlayer = LevelPlayer(parsed).apply {
                    showTrail = appSettings.showTrail
                    trailSampleMode = appSettings.trailSampleMode
                }
                playerMs = (System.nanoTime() - tPlayer) / 1_000_000L
            } else if (levelJson.isBlank() && sourceFile != null && DesktopLevelArchive.isZipFile(sourceFile)) {
                val sizeKb = max(1L, sourceFile.length() / 1024L)
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.02f,
                    stage = "Extracting ZIP archive",
                    detail = "$sizeKb KB"
                )
                val tZip = System.nanoTime()
                DesktopLevelArchive.openZipChart(sourceFile, archiveEntry).use { zipCtx ->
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
                    val tPlayer = System.nanoTime()
                    createdPlayer = LevelPlayer(parsed).apply {
                        showTrail = appSettings.showTrail
                        trailSampleMode = appSettings.trailSampleMode
                    }
                    playerMs = (System.nanoTime() - tPlayer) / 1_000_000L
                    if (disposed) return

                    val audioFile = DesktopLevelArchive.extractZipAudio(zipCtx, sourceFile)
                    if (audioFile != null) {
                        resolvedExplicitAudio = audioFile.absolutePath
                    }
                    val neededImages = ArrayList<String>(createdPlayer.requiredImages.size + 1).apply {
                        addAll(createdPlayer.requiredImages)
                        if (parsed.settings.trackTexture.isNotBlank()) add(parsed.settings.trackTexture)
                    }
                    if (neededImages.isNotEmpty()) {
                        DesktopLevelArchive.extractZipImages(
                            ctx = zipCtx,
                            zipRawFile = sourceFile,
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
                readMs = (System.nanoTime() - tZip) / 1_000_000L - playerMs
            } else {
                val rawJson = if (levelJson.isBlank() && sourceFile != null) {
                    val sizeKb = max(1L, sourceFile.length() / 1024L)
                    _loadState.value = LevelLoadState(
                        visible = true,
                        progress = 0.02f,
                        stage = "Reading level file",
                        detail = "$sizeKb KB"
                    )
                    val tRead = System.nanoTime()
                    val text = sourceFile.readText()
                    readMs = (System.nanoTime() - tRead) / 1_000_000L
                    if (disposed) return
                    _loadState.value = LevelLoadState(
                        visible = true,
                        progress = 0.06f,
                        stage = "Parsing level",
                        detail = "${max(1, text.length / 1024)} KB"
                    )
                    text
                } else {
                    levelJson
                }
                val tParse = System.nanoTime()
                parsed = LevelParser.parse(rawJson)
                parseMs = (System.nanoTime() - tParse) / 1_000_000L
                if (disposed) return
                level = parsed

                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.18f,
                    stage = "Building chart & timeline",
                    detail = "${parsed.angleData.size} tiles"
                )
                val tPlayer = System.nanoTime()
                createdPlayer = LevelPlayer(parsed).apply {
                    showTrail = appSettings.showTrail
                    trailSampleMode = appSettings.trailSampleMode
                }
                playerMs = (System.nanoTime() - tPlayer) / 1_000_000L
            }
            val overview = createdPlayer.timelineOverview
            if (disposed) return
            player = createdPlayer
            timelineOverview = overview

            val (delaySec, originSec) = LevelLoadCoordinator.computeSyncTiming(parsed, createdPlayer.chart)
            musicStartDelay = delaySec
            hitTimeOrigin = originSec

            val hitEvents = createdPlayer.hitEventsForSynthesis()
            val neededHitTypes = LevelLoadCoordinator.collectNeededHitsoundTypes(hitEvents)
            val (musicFile, pitch, volume) = resolveMusic(parsed)
            val imgCount = createdPlayer.requiredImages.size
            val txtCount = createdPlayer.requiredTexts.size

            // Fast header-only probe (~5-15ms) runs first so compression decision is known before
            // overlapping texture decoding concurrently with audio decode & hitsound synthesis.
            var chosenMaxEdge = 0
            var estimatedRawBytes = 0L
            if (imgCount > 0 || txtCount > 0) {
                val totalRes = imgCount + txtCount
                val tProbe = System.nanoTime()
                val probe = DesktopAssets.probeLevelTextures(
                    baseDir = resolvedBaseDir,
                    imagePaths = createdPlayer.requiredImages,
                    texts = createdPlayer.requiredTexts
                )
                probeMs = (System.nanoTime() - tProbe) / 1_000_000L
                estimatedRawBytes = probe.totalRawBytes
                var waitedMs = 0
                while (!disposed && GlDevice.lastKnownGpuMemory == null && canvas != null && waitedMs < 180) {
                    Thread.sleep(15)
                    waitedMs += 15
                }
                val gpuSnap = GlDevice.lastKnownGpuMemory
                val budget = DesktopAssets.assessTextureMemory(
                    probe = probe,
                    gpuMem = gpuSnap
                )
                if (budget.needsCompressionPrompt) {
                    synchronized(texturePromptLock) {
                        texturePromptChoice = null
                    }
                    val toMb = { bytes: Long -> ((bytes + 512L * 1024L) / (1024L * 1024L)).toInt().coerceAtLeast(0) }
                    _loadState.value = LevelLoadState(
                        visible = true,
                        progress = 0.28f,
                        stage = "Waiting for texture compression choice",
                        detail = "$totalRes images",
                        texturePrompt = TextureCompressionPrompt(
                            estimatedVramMb = toMb(budget.estimatedVramBytes),
                            compressedVramMb = toMb(budget.compressedVramBytes),
                            availableVramMb = budget.availableVramBytes?.let { toMb(it) },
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
                            try {
                                texturePromptLock.wait(100)
                            } catch (_: InterruptedException) {
                                break
                            }
                        }
                        decision = texturePromptChoice
                    }
                    if (disposed || decision == null || decision == TexturePromptChoice.CANCEL) {
                        return
                    }
                    if (decision == TexturePromptChoice.COMPRESS) {
                        chosenMaxEdge = budget.targetMaxEdge
                    }
                }
            }

            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.34f,
                stage = "Loading audio & textures",
                detail = musicFile?.name ?: "No audio"
            )

            val tMedia = System.nanoTime()
            val musicDone = AtomicBoolean(musicFile == null)
            val hitsDone = AtomicBoolean(false)
            val texDone = AtomicBoolean(imgCount == 0 && txtCount == 0)
            fun updateRemainingStage() {
                if (disposed || !hitsDone.get()) return
                when {
                    !texDone.get() -> {
                        _loadState.value = LevelLoadState(
                            visible = true,
                            progress = 0.86f,
                            stage = "Loading textures",
                            detail = "${imgCount + txtCount} images"
                        )
                    }
                    !musicDone.get() -> {
                        _loadState.value = LevelLoadState(
                            visible = true,
                            progress = 0.90f,
                            stage = "Decoding audio",
                            detail = musicFile?.name ?: ""
                        )
                    }
                }
            }

            // Start render loop early so GPU device initializes & drains streamed textures immediately.
            running = true
            if (canvas != null) startRenderLoop()

            // Start bounded off-heap streaming texture decoding in parallel with audio decode & hitsound synthesis.
            val stream: DesktopAssets.TextureStreamSession? = if (imgCount > 0 || txtCount > 0) {
                DesktopAssets.TextureStreamSession(
                    baseAssets = baseAssets ?: SceneAssets(),
                    baseDir = resolvedBaseDir,
                    imagePaths = createdPlayer.requiredImages,
                    texts = createdPlayer.requiredTexts,
                    maxTextureEdge = chosenMaxEdge,
                    isCancelled = { disposed },
                    onDecodeProgress = { done, total ->
                        if (!disposed && hitsDone.get() && !levelAssetsLoaded) {
                            val frac = if (total > 0) done.toFloat() / total else 1f
                            _loadState.value = LevelLoadState(
                                visible = true,
                                progress = (0.78f + frac * 0.14f).coerceIn(0.78f, 0.92f),
                                stage = "Loading textures",
                                detail = "$done / $total images"
                            )
                        }
                    }
                ).also {
                    textureStreamSession = it
                    it.start()
                }
            } else null

            LevelLoadCoordinator.runParallelMediaAndProbe(
                needProbe = false,
                musicLabel = musicFile?.name ?: "No audio",
                isCancelled = { disposed },
                loadMusic = {
                    try {
                        if (musicFile != null) {
                            audio.loadMusic(musicFile.absolutePath, pitch, volume)
                            if (!disposed) {
                                waveformPeaks = audio.extractWaveformPeaks(640)
                            }
                        }
                    } finally {
                        musicDone.set(true)
                        updateRemainingStage()
                    }
                },
                loadAndSynthesizeHitsounds = {
                    audio.loadBundledHitsounds(neededHitTypes)
                    if (disposed) return@runParallelMediaAndProbe
                    audio.synthesizeHitsounds(
                        hitEvents,
                        createdPlayer.chart.totalDuration() + 2.0,
                        isCancelled = { disposed }
                    ) { done, total ->
                        val frac = if (total > 0) done.toFloat() / total else 1f
                        _loadState.value = LevelLoadState(
                            visible = true,
                            progress = (0.34f + frac * 0.44f).coerceIn(0.34f, 0.78f),
                            stage = "Synthesizing hitsounds",
                            detail = "$done / $total hits"
                        )
                    }
                    hitsDone.set(true)
                    updateRemainingStage()
                },
                probeTextures = { null }
            )
            mediaDecodeMs = (System.nanoTime() - tMedia) / 1_000_000L
            if (disposed) {
                stream?.cancel()
                return
            }

            // Wait for any remaining streamed textures to finish uploading on the render thread.
            if (stream != null) {
                while (!disposed && !levelAssetsLoaded && !stream.isDone) {
                    val fatal = stream.fatalError
                    if (fatal != null) {
                        stream.cancel()
                        throw fatal
                    }
                    val totalU = max(1, stream.totalUnique)
                    val frac = (stream.uploaded.toFloat() / totalU).coerceIn(0f, 1f)
                    _loadState.value = LevelLoadState(
                        visible = true,
                        progress = (0.86f + frac * 0.08f).coerceIn(0.86f, 0.94f),
                        stage = "Uploading GPU textures",
                        detail = "${stream.uploaded} / ${stream.totalUnique} images"
                    )
                    Thread.sleep(20)
                }
            }
            if (disposed) {
                stream?.cancel()
                return
            }

            audioStartOffsetSeconds = musicStartDelay - hitTimeOrigin
            audioDurationSeconds = audio.musicDurationSeconds()
            hitTrackDurationSeconds = audio.hitTrackDurationSeconds()
            audio.hitsoundEnabled = appSettings.hitsoundEnabled
            audio.configureSync(musicStartDelay, hitTimeOrigin)

            val totalMs = (System.nanoTime() - loadStartNs) / 1_000_000L
            DebugLog.log(
                "[LoadPerf] read=${readMs}ms parse=${parseMs}ms player=${playerMs}ms " +
                    "probe=${probeMs}ms media+decode=${mediaDecodeMs}ms total=${totalMs}ms " +
                    "(tiles=${parsed.angleData.size} actions=${parsed.actions.size} decos=${parsed.decorations.size} imgs=$imgCount" +
                    (if (stream != null) " unique=${stream.uniqueImageCount} dedup=${stream.duplicateImageCount}" else "") + ")"
            )
            if (disposed) return

            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.95f,
                stage = "Initializing preview"
            )
            // Start in free-preview IDLE mode at level time 0.0 (do not auto-play).
            synchronized(playerLock) {
                createdPlayer.seekToLevelTime(0.0)
                emitHudLocked(createdPlayer)
            }
            running = true
            ready = true
            _isReady.value = true
            if (canvas != null) startRenderLoop()
        } catch (t: Throwable) {
            if (t is VirtualMachineError && t !is OutOfMemoryError) throw t
            textureStreamSession?.cancel()
            textureStreamSession = null
            decodedLevelAssets = null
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
            DebugLog.log("Level load failed: ${t.message}")
            t.printStackTrace()
        }
    }

    fun startRenderLoop() {
        if (disposed || canvas == null || loopThread != null) return
        running = true
        val now = System.nanoTime()
        startNanos = now
        lastNanos = now
        fpsWindowStartNanos = now
        loopThread = Thread({ runLoop() }, "ADOKTL-Render").apply {
            isDaemon = true
            start()
        }
    }

    private data class FramePolicy(val vsync: Boolean, val targetFps: Long)

    private fun resolveFramePolicy(): FramePolicy {
        if (!firstFrameCompleted) return FramePolicy(vsync = false, targetFps = 0L)
        return when (appSettings.targetFramerate.lowercase()) {
            "auto" -> FramePolicy(vsync = true, targetFps = 0L)
            "unlimited" -> FramePolicy(vsync = false, targetFps = 0L)
            "30" -> FramePolicy(vsync = false, targetFps = 30L)
            "60" -> FramePolicy(vsync = false, targetFps = 60L)
            "120" -> FramePolicy(vsync = false, targetFps = 120L)
            "144" -> FramePolicy(vsync = false, targetFps = 144L)
            "165" -> FramePolicy(vsync = false, targetFps = 165L)
            "240" -> FramePolicy(vsync = false, targetFps = 240L)
            else -> FramePolicy(vsync = true, targetFps = 0L)
        }
    }

    private fun runLoop() {
        WinTimerPeriod.acquire()
        var nextFrameDeadlineNs = 0L
        val loopCanvas = canvas
        try {
            while (running && !disposed && loopCanvas != null && loopCanvas === canvas) {
                if (!viewportVisible || !loopCanvas.isDisplayable || !loopCanvas.isVisible) {
                    lastNanos = System.nanoTime()
                    nextFrameDeadlineNs = 0L
                    Thread.sleep(16)
                    continue
                }
                val frameStart = System.nanoTime()
                val policy = resolveFramePolicy()
                (device as? D3D11Device)?.syncInterval = if (policy.vsync) 1 else 0
                (device as? VulkanDevice)?.vsync = policy.vsync
                try {
                    when (loopCanvas) {
                        is VulkanCanvas -> loopCanvas.renderFrame()
                        is D3D11Canvas -> loopCanvas.renderFrame()
                        is GameCanvas -> loopCanvas.render()
                    }
                } catch (e: Throwable) {
                    DebugLog.log("Render error: ${e.message}")
                    e.printStackTrace()
                    break
                }
                if (loopCanvas !== canvas) break
                if (!ready) {
                    // While loading/streaming, keep CPU cool between upload bursts.
                    if (textureStreamSession == null) Thread.sleep(10)
                    continue
                }
                if (firstFrameCompleted && policy.targetFps > 0L) {
                    val frameIntervalNs = 1_000_000_000L / policy.targetFps
                    nextFrameDeadlineNs = if (nextFrameDeadlineNs == 0L) {
                        frameStart + frameIntervalNs
                    } else {
                        maxOf(nextFrameDeadlineNs + frameIntervalNs, frameStart)
                    }
                    while (running && loopCanvas === canvas) {
                        val rem = nextFrameDeadlineNs - System.nanoTime()
                        if (rem <= 0L) break
                        if (rem > 2_000_000L) {
                            LockSupport.parkNanos(rem - 1_500_000L)
                        } else {
                            Thread.onSpinWait()
                        }
                    }
                } else {
                    nextFrameDeadlineNs = 0L
                }
            }
        } finally {
            WinTimerPeriod.release()
            if (loopThread === Thread.currentThread()) {
                loopThread = null
            }
        }
        val vc = vkCanvas
        if (disposed && vc != null && !gpuResourcesDisposed) {
            try {
                vc.disposeVulkan()
            } catch (t: Throwable) {
                DebugLog.log("Vulkan dispose recovered: ${t.message}")
            } finally {
                gpuResourcesDisposed = true
            }
        }
        val dc = d3dCanvas
        if (disposed && dc != null && !gpuResourcesDisposed) {
            try {
                dc.disposeD3D11()
            } catch (t: Throwable) {
                DebugLog.log("D3D11 dispose recovered: ${t.message}")
            } finally {
                gpuResourcesDisposed = true
            }
        }
        val gc = glCanvas
        if (disposed && !gpuResourcesDisposed && glContextInitialized && gc != null && gc.isDisplayable) {
            try {
                gc.runInContext {
                    releaseGlResourcesOnCurrentThread()
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun releaseGlResourcesOnCurrentThread() {
        if (gpuResourcesDisposed) return
        val d = device as? GlDevice ?: run {
            device?.dispose()
            gpuResourcesDisposed = true
            return
        }
        val prevCaps = try { GL.getCapabilities() } catch (_: Throwable) { null }
        val caps = glCaps ?: try { GL.createCapabilities() } catch (_: Throwable) { null }
        if (caps == null) {
            d.dispose()
            gpuResourcesDisposed = true
            return
        }
        try {
            // Ensure LWJGL thread-local native function table is bound on whichever thread owns/disposes the context (render thread or EDT).
            GL.setCapabilities(caps)
            d.disposeGpuOnCurrentContext()
        } catch (t: Throwable) {
            DebugLog.log("GPU dispose recovered: ${t.message}")
        } finally {
            gpuResourcesDisposed = true
            glCaps = null
            try {
                GL.setCapabilities(prevCaps)
            } catch (_: Throwable) {
            }
        }
    }

    private inner class GameCanvas(data: GLData) : AWTGLCanvas(data) {
        override fun initGL() {
            glCaps = GL.createCapabilities()
            glContextInitialized = true
            gpuResourcesDisposed = false
            println("[ADOKTL] GL context initialized: ${GL.getCapabilities().OpenGL33}")
            val d = GlDevice()
            d.init()
            device = d
            val loadedBase = DesktopAssets.load(d)
            baseAssets = loadedBase
            renderer = SceneRenderer(d)
            renderer!!.setAssets(loadedBase)
            if (ready && !_loadState.value.visible) {
                requestFocusInWindow()
            }
        }

        override fun disposeGL() {
            releaseGlResourcesOnCurrentThread()
        }

        override fun paintGL() {
            val r = renderer
            val d = device
            if (r == null || d == null) return
            val desiredInterval = if (resolveFramePolicy().vsync) 1 else 0
            if (desiredInterval != lastGlSwapInterval) {
                runCatching {
                    val wglCaps = GL.getCapabilitiesWGL()
                    if (wglCaps.WGL_EXT_swap_control) {
                        WGLEXTSwapControl.wglSwapIntervalEXT(desiredInterval)
                    }
                }
                lastGlSwapInterval = desiredInterval
            }
            if (frameCounter < 3) {
                println("[ADOKTL] paintGL ${framebufferWidth}x${framebufferHeight} frame=$frameCounter")
                frameCounter++
            }
            frame(r, framebufferWidth.coerceAtLeast(1), framebufferHeight.coerceAtLeast(1))
            swapBuffers()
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

        val d = device
        val stream = textureStreamSession
        if (!levelAssetsLoaded && d != null && stream != null) {
            val merged = stream.uploadStep(
                d,
                maxNanos = 120_000_000L,
                latestBaseAssets = baseAssets ?: renderer.assets
            )
            if (merged != null) {
                renderer.setAssets(merged)
                textureStreamSession = null
                levelAssetsLoaded = true
                (d as? GlDevice)?.releaseUploadScratch()
                (d as? D3D11Device)?.releaseUploadScratch()
                (d as? VulkanDevice)?.releaseUploadScratch()
            } else {
                renderer.beginFrame(width, height, 0xFF000000.toInt())
                renderer.endFrame()
                return
            }
        }

        val p = player
        if (!ready || p == null) {
            renderer.beginFrame(width, height, 0xFF000000.toInt())
            renderer.endFrame()
            return
        }
        if (!levelAssetsLoaded && d != null) {
            val decoded = decodedLevelAssets
            if (decoded != null && decoded.totalCount > 0) {
                val upload = gpuUploadSession ?: DesktopAssets.GpuUploadSession(
                    baseAssets ?: renderer.assets,
                    decoded
                ).also { gpuUploadSession = it }
                val merged = upload.uploadStep(d, maxNanos = 120_000_000L)
                val frac = if (upload.total > 0) upload.uploaded.toFloat() / upload.total else 1f
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = (0.94f + frac * 0.04f).coerceIn(0.94f, 0.98f),
                    stage = "Uploading GPU textures",
                    detail = "${upload.uploaded} / ${upload.total} images"
                )
                if (merged == null) {
                    renderer.beginFrame(width, height, 0xFF000000.toInt())
                    renderer.endFrame()
                    return
                }
                renderer.setAssets(merged)
                gpuUploadSession = null
                decodedLevelAssets = null
                (d as? GlDevice)?.releaseUploadScratch()
                (d as? D3D11Device)?.releaseUploadScratch()
                (d as? VulkanDevice)?.releaseUploadScratch()
            }
            levelAssetsLoaded = true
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
            if (p.state == PlayState.PLAYING && !audio.hasHitTrack && appSettings.hitsoundEnabled) {
                for (hit in snap.hits) audio.playHitsound(hit.type, hit.volume)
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
            _loadState.value = LevelLoadState(
                visible = false,
                progress = 1f,
                stage = "Ready"
            )
            javax.swing.SwingUtilities.invokeLater {
                canvas?.requestFocusInWindow()
            }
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

    fun panPreview(dxPixels: Int, dyPixels: Int, viewHeightPx: Int) {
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

    fun zoomPreview(wheelRotation: Double) {
        synchronized(playerLock) {
            if (player?.state == PlayState.PLAYING) return
            val factor = 1.12.pow(wheelRotation)
            previewZoomMul = (previewZoomMul * factor).coerceIn(0.25, 4.0)
        }
    }

    fun resetPreviewCamera() {
        synchronized(playerLock) {
            previewOffsetX = 0.0
            previewOffsetY = 0.0
            previewZoomMul = 1.0
        }
    }

    fun focusViewport() {
        val c = canvas ?: return
        javax.swing.SwingUtilities.invokeLater {
            if (c.isDisplayable && c.isVisible) {
                c.requestFocusInWindow()
            }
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

    private fun startAudioFromElapsedLocked(elapsed: Double, now: Long) {
        lastAudioStartNanos = now
        audio.startUnifiedAt(elapsed)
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
        startAudioFromElapsedLocked(p.elapsed, now)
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
            startAudioFromElapsedLocked(p.elapsed, now)
        }
        emitHudLocked(p)
    }

    fun setViewportVisible(visible: Boolean) {
        viewportVisible = visible
        val c = canvas
        c?.isVisible = visible
        if (!visible) {
            SwingUtilities.invokeLater {
                val target = canvas ?: return@invokeLater
                target.parent?.repaint()
                SwingUtilities.getWindowAncestor(target)?.repaint()
            }
            synchronized(playerLock) {
                val p = player ?: return
                if (p.state == PlayState.PLAYING) {
                    p.pause()
                    audio.pauseUnified()
                    emitHudLocked(p)
                }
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
        running = false
        synchronized(texturePromptLock) {
            texturePromptChoice = TexturePromptChoice.CANCEL
            texturePromptLock.notifyAll()
        }
        val lt = loadThread
        loadThread = null
        val rt = loopThread
        loopThread = null
        val tempDirToClean = sessionTempDir
        sessionTempDir = null
        val c = canvas
        val gc = glCanvas
        val dc = d3dCanvas
        val vc = vkCanvas
        textureStreamSession?.cancel()
        textureStreamSession = null
        if (c != null) {
            c.isVisible = false
            val parent = c.parent
            val window = SwingUtilities.getWindowAncestor(c)
            if (gc != null) {
                if (!gpuResourcesDisposed && glContextInitialized && gc.isDisplayable) {
                    try {
                        gc.runInContext {
                            releaseGlResourcesOnCurrentThread()
                        }
                    } catch (_: Throwable) {
                    }
                }
                runCatching { parent?.remove(gc) }
                try { gc.disposeCanvas() } catch (_: Throwable) {}
            } else {
                runCatching { parent?.remove(c) }
            }
            SwingUtilities.invokeLater {
                parent?.revalidate()
                parent?.repaint()
                window?.repaint()
            }
        }
        if (gc != null) {
            device?.dispose()
            device = null
            glCaps = null
            glContextInitialized = false
            gpuResourcesDisposed = true
        }
        renderer = null
        baseAssets = null
        decodedLevelAssets = null
        gpuUploadSession = null
        timelineOverview = null
        waveformPeaks = FloatArray(0)
        player = null
        level = null
        canvas = null
        glCanvas = null
        d3dCanvas = null
        vkCanvas = null
        started = false
        Thread({
            try { lt?.join(500) } catch (_: InterruptedException) {}
            try { rt?.join(1500) } catch (_: InterruptedException) {}
            if (vc != null && !gpuResourcesDisposed) {
                try { vc.disposeVulkan() } catch (_: Throwable) {}
                gpuResourcesDisposed = true
            }
            if (dc != null && !gpuResourcesDisposed) {
                try { dc.disposeD3D11() } catch (_: Throwable) {}
                gpuResourcesDisposed = true
            }
            if (gc == null) {
                device?.dispose()
                device = null
                glContextInitialized = false
            }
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
                for (ext in listOf("ogg", "mp3", "wav")) {
                    val f = File(dir, "$stem.$ext")
                    if (f.exists()) return Triple(f, pitch, volume)
                }
            }
            val audioFile = dir.listFiles()?.firstOrNull {
                it.isFile && it.extension.lowercase() in setOf("ogg", "mp3", "wav")
            }
            if (audioFile != null) return Triple(audioFile, pitch, volume)
        }
        return Triple(null, pitch, volume)
    }
}
