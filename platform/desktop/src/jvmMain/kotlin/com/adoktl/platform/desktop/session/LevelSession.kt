package com.adoktl.platform.desktop.session

import com.adoktl.level.LevelData
import com.adoktl.level.LevelParser
import com.adoktl.play.HitMargin
import com.adoktl.play.LevelPlayer
import com.adoktl.play.PlayState
import com.adoktl.play.TimelineOverview
import com.adoktl.platform.desktop.audio.GameAudio
import com.adoktl.platform.desktop.gfx.DesktopAssets
import com.adoktl.platform.desktop.gfx.GlDevice
import com.adoktl.render.scene.SceneRenderer
import com.adoktl.settings.AppSettings
import com.adoktl.ui.LevelLoadState
import com.adoktl.util.DebugLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.awt.AWTGLCanvas
import org.lwjgl.opengl.awt.GLData
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.awt.event.MouseWheelEvent
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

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
    val fps: Float = 0f,
    val frameMs: Float = 0f
)

/**
 * Owns one playable/editable level session: async loading, preview/playback
 * transport, scrubbing, audio sync, GL canvas, and render loop.
 */
class LevelSession(
    private val levelJson: String,
    private val baseDir: String?,
    private val explicitAudio: String? = null,
    private val levelFilePath: String? = null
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

    private var canvas: GameCanvas? = null
    private var renderer: SceneRenderer? = null
    private var device: GlDevice? = null
    @Volatile private var running = false
    private var loopThread: Thread? = null
    private var loadThread: Thread? = null

    private var startNanos = 0L
    private var lastNanos = 0L
    private var musicStartDelay = 0.0
    private var hitTimeOrigin = 0.0
    private var hitTrackDurationSeconds = 0.0
    private var resumeAfterScrub = false
    private var lastAudioStartNanos = 0L
    @Volatile private var viewportVisible = true
    private var started = false
    private var frameCounter = 0
    @Volatile private var disposed = false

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

    fun createCanvas(): AWTGLCanvas {
        if (canvas != null) return canvas!!
        val data = GLData().apply {
            majorVersion = 3
            minorVersion = 3
            profile = GLData.Profile.CORE
            samples = 4
            sampleBuffers = 1
            swapInterval = 1
            depthSize = 24
            stencilSize = 0
            sRGB = false
        }
        val c = GameCanvas(data)
        canvas = c
        c.isFocusable = true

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
        try {
            val rawJson = if (levelJson.isBlank() && !levelFilePath.isNullOrBlank()) {
                val f = File(levelFilePath)
                val sizeKb = max(1L, f.length() / 1024L)
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0.02f,
                    stage = "Reading level file",
                    detail = "$sizeKb KB"
                )
                val text = f.readText()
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
            val parsed = LevelParser.parse(rawJson)
            if (disposed) return
            level = parsed

            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.18f,
                stage = "Building chart & timeline",
                detail = "${parsed.angleData.size} tiles"
            )
            val createdPlayer = LevelPlayer(parsed).apply {
                showTrail = appSettings.showTrail
                trailSampleMode = appSettings.trailSampleMode
            }
            val overview = createdPlayer.timelineOverview
            if (disposed) return
            player = createdPlayer
            timelineOverview = overview

            val (musicFile, pitch, volume) = resolveMusic(parsed)
            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.32f,
                stage = "Loading music",
                detail = musicFile?.name ?: "No audio"
            )
            audio.loadMusic(musicFile?.absolutePath, pitch, volume)
            if (disposed) return
            waveformPeaks = audio.extractWaveformPeaks(640)

            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.44f,
                stage = "Loading hitsounds"
            )
            audio.loadBundledHitsounds()
            if (disposed) return

            val settings = parsed.settings
            val separate = com.adoktl.play.isEnabled(settings.separateCountdownTime, true)
            val countdown = (settings.countdownTicks.takeIf { it > 0 } ?: 4) *
                (60.0 / (settings.bpm.takeIf { it > 0 } ?: 100.0))
            musicStartDelay = if (separate) countdown else 0.0
            hitTimeOrigin = createdPlayer.chart.timeOrigin()
            audioStartOffsetSeconds = musicStartDelay - hitTimeOrigin
            audioDurationSeconds = audio.musicDurationSeconds()

            val hitEvents = createdPlayer.hitEventsForSynthesis()
            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.50f,
                stage = "Synthesizing hitsounds",
                detail = "0 / ${hitEvents.size} hits"
            )
            audio.synthesizeHitsounds(
                hitEvents,
                createdPlayer.chart.totalDuration() + 2.0,
                isCancelled = { disposed }
            ) { done, total ->
                val frac = if (total > 0) done.toFloat() / total else 1f
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = (0.50f + frac * 0.44f).coerceIn(0.50f, 0.94f),
                    stage = "Synthesizing hitsounds",
                    detail = "$done / $total hits"
                )
            }
            if (disposed) return
            hitTrackDurationSeconds = audio.hitTrackDurationSeconds()
            audio.hitsoundEnabled = appSettings.hitsoundEnabled
            audio.configureSync(musicStartDelay, hitTimeOrigin)

            _loadState.value = LevelLoadState(
                visible = true,
                progress = 0.96f,
                stage = "Initializing preview"
            )
            // Start in free-preview IDLE mode at level time 0.0 (do not auto-play).
            synchronized(playerLock) {
                createdPlayer.seekToLevelTime(0.0)
                emitHudLocked(createdPlayer)
            }
            running = true
            ready = true
            _loadState.value = LevelLoadState(
                visible = false,
                progress = 1f,
                stage = "Ready"
            )
            if (canvas != null) startRenderLoop()
        } catch (e: Exception) {
            if (!disposed) {
                _loadState.value = LevelLoadState(
                    visible = true,
                    progress = 0f,
                    stage = "Failed to load level",
                    error = e.message ?: e::class.simpleName ?: "Unknown error"
                )
            }
            DebugLog.log("Level load failed: ${e.message}")
            e.printStackTrace()
        }
    }

    fun startRenderLoop() {
        if (!ready || loopThread != null) return
        val now = System.nanoTime()
        startNanos = now
        lastNanos = now
        fpsWindowStartNanos = now
        loopThread = Thread({ runLoop() }, "ADOKTL-Render").apply {
            isDaemon = true
            start()
        }
    }

    private fun runLoop() {
        while (running) {
            val c = canvas ?: break
            if (!viewportVisible || !c.isDisplayable || !c.isVisible) {
                lastNanos = System.nanoTime()
                Thread.sleep(16)
                continue
            }
            val frameStart = System.nanoTime()
            try {
                c.render()
            } catch (e: Exception) {
                DebugLog.log("Render error: ${e.message}")
                e.printStackTrace()
                break
            }
            val targetFps = when (appSettings.targetFramerate) {
                "30" -> 30L
                "60" -> 60L
                "120" -> 120L
                "144" -> 144L
                "165" -> 165L
                "240" -> 240L
                else -> 0L
            }
            if (targetFps > 0L) {
                val targetNs = 1_000_000_000L / targetFps
                val spent = System.nanoTime() - frameStart
                val sleepMs = (targetNs - spent) / 1_000_000L
                if (sleepMs > 0) Thread.sleep(sleepMs)
            } else {
                val spent = System.nanoTime() - frameStart
                if (spent < 1_000_000L) Thread.sleep(1)
            }
        }
    }

    private inner class GameCanvas(data: GLData) : AWTGLCanvas(data) {
        override fun initGL() {
            GL.createCapabilities()
            println("[ADOKTL] GL context initialized: ${GL.getCapabilities().OpenGL33}")
            val d = GlDevice()
            d.init()
            device = d
            renderer = SceneRenderer(d)
            renderer!!.setAssets(DesktopAssets.load(d))
            requestFocusInWindow()
        }

        override fun paintGL() {
            val r = renderer
            val d = device
            if (r == null || d == null) return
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

        val p = player
        if (!ready || p == null) {
            renderer.beginFrame(width, height, 0xFF000000.toInt())
            renderer.endFrame()
            return
        }

        val dt = ((now - lastNanos) / 1_000_000_000.0).coerceIn(0.0, 0.1)
        lastNanos = now

        val snapshot = synchronized(playerLock) {
            p.showTrail = appSettings.showTrail
            p.trailSampleMode = appSettings.trailSampleMode

            if (p.state == PlayState.PLAYING) {
                var wall = (now - startNanos) / 1_000_000_000.0
                val hwElapsed = audio.unifiedElapsedSeconds()
                val elapsed = if (hwElapsed != null && audio.isUnifiedRunning()) {
                    val withinStartupGrace = (now - lastAudioStartNanos) < 25_000_000L
                    if (!withinStartupGrace || hwElapsed > wall) {
                        val diff = hwElapsed - wall
                        if (abs(diff) > 0.045) {
                            startNanos = now - (hwElapsed * 1_000_000_000.0).toLong()
                            hwElapsed
                        } else {
                            // Gentle PLL toward hardware SourceDataLine frame counter preserves silky trail motion
                            startNanos -= (diff * 0.12 * 1_000_000_000.0).toLong()
                            (now - startNanos) / 1_000_000_000.0
                        }
                    } else {
                        wall
                    }
                } else {
                    wall
                }

                p.update(dt, elapsed)
                if (p.state == PlayState.FINISHED) {
                    audio.pauseUnified()
                }
            }

            var snap = p.snapshot(dt)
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
            snap
        }

        renderer.beginFrame(width, height, snapshot.background)
        renderer.render(snapshot)
        renderer.endFrame()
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
        canvas?.isVisible = visible
        if (!visible) {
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

    fun dispose() {
        if (disposed) return
        disposed = true
        running = false
        loadThread?.join(500)
        loadThread = null
        loopThread?.join(500)
        loopThread = null
        try { canvas?.disposeCanvas() } catch (_: Exception) {}
        audio.dispose()
        device?.dispose()
        device = null
        renderer = null
        canvas = null
        started = false
    }

    private fun resolveMusic(parsed: LevelData): Triple<File?, Double, Double> {
        val pitch = parsed.settings.pitch.toDouble()
        val volume = parsed.settings.volume.toDouble()
        val dir = baseDir?.let { File(it) }
        if (explicitAudio != null) {
            val f = File(explicitAudio)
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
