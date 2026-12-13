package com.adoktl.player

import com.adoktl.level.LevelData
import com.adoktl.level.LevelParser
import com.adoktl.engine.*
import com.adoktl.audio.AudioEngine
import com.adoktl.audio.HitsoundEngine
import com.adoktl.math.Vector2
import com.adoktl.math.Vector3
import com.adoktl.util.currentTimeMillis
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.concurrent.Volatile

enum class PlayerState { IDLE, PLAYING, PAUSED, STOPPED, FINISHED }
enum class JudgmentType { NONE, PERFECT, GOOD, MISS }

data class PlayerFrameData(
    val state: PlayerState,
    val currentTime: Double,
    val currentTileIndex: Int,
    val planetPosition: Vector2,
    val cameraPosition: Vector2,
    val cameraRotation: Double,
    val cameraZoom: Double,
    val totalTiles: Int,
    val completedTiles: Int,
    val score: Int = 0,
    val judgment: JudgmentType = JudgmentType.NONE,
    val combo: Int = 0,
    val maxCombo: Int = 0
)

class PlayerEngine(
    private val levelJson: String,
    private val audioEngine: AudioEngine? = null,
    private val hitsoundEngine: HitsoundEngine? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val levelData: LevelData = LevelParser.parse(levelJson)
    private val tileEngine = TileEngine(levelData)
    private val cameraEngine = CameraEngine(levelData)
    private val colorEngine = ColorEngine()
    private val positionTrackEngine = PositionTrackEngine(levelData)
    private val moveTrackEngine = MoveTrackEngine(levelData)
    private val planetEngine = PlanetEngine()
    private val decorationEngine = DecorationEngine(levelData)

    private lateinit var pipeline: EventPipeline

    private val _frameState = MutableStateFlow(
        PlayerFrameData(
            state = PlayerState.IDLE, currentTime = 0.0, currentTileIndex = 0,
            planetPosition = Vector2.ZERO, cameraPosition = Vector2.ZERO,
            cameraRotation = 0.0, cameraZoom = 100.0,
            totalTiles = tileEngine.tileCount, completedTiles = 0,
            score = 0, judgment = JudgmentType.NONE, combo = 0, maxCombo = 0
        )
    )
    val frameState: StateFlow<PlayerFrameData> = _frameState.asStateFlow()

    companion object {
        private const val PERFECT_MS = 45.0
        private const val GOOD_MS = 95.0
        private const val MISS_MS = 150.0
    }

    @Volatile private var isPaused = false
    private var timerCoroutine: Job? = null
    private var elapsedTime = 0.0
    private var score = 0
    private var nextTargetTile = 1
    private var combo = 0
    private var maxCombo = 0
    private var totalPresses = 0
    private var successfulPresses = 0
    private var lastJudgment = JudgmentType.NONE
    private var judgmentDisplayTimer = 0.0
    private var previousTileIndex = -1
    private val onTileReachedCallbacks = mutableListOf<(Int) -> Unit>()

    fun onPress() {
        if (_frameState.value.state != PlayerState.PLAYING) return
        if (nextTargetTile >= tileEngine.tileCount) return

        val targetTime = tileEngine.tileStartTimes.getOrNull(nextTargetTile) ?: return
        val diffMs = (elapsedTime - targetTime) * 1000.0
        val absDiff = kotlin.math.abs(diffMs)

        when {
            absDiff <= PERFECT_MS -> {
                score += 150; combo++; maxCombo = kotlin.math.max(maxCombo, combo)
                successfulPresses++; nextTargetTile++
                lastJudgment = JudgmentType.PERFECT; judgmentDisplayTimer = 0.5
            }
            absDiff <= GOOD_MS -> {
                score += 100; combo++; maxCombo = kotlin.math.max(maxCombo, combo)
                successfulPresses++; nextTargetTile++
                lastJudgment = JudgmentType.GOOD; judgmentDisplayTimer = 0.5
            }
            absDiff <= MISS_MS -> {
                combo = 0; nextTargetTile++
                lastJudgment = JudgmentType.MISS; judgmentDisplayTimer = 0.5
            }
        }
        totalPresses++
    }

    fun init() {
        tileEngine.initialize()
        pipeline = EventPipeline.fromLevel(levelData)
        cameraEngine.resetState()
        cameraEngine.buildTimeline(pipeline.cameraEvents, tileEngine.tileStartTimes)
        positionTrackEngine.parseEvents()
        positionTrackEngine.calculateAllTransforms()
        moveTrackEngine.initEvents(pipeline.moveTrackEvents, tileEngine.tileStartTimes)
        decorationEngine.init()
        updateFrame()
    }

    fun start() {
        if (_frameState.value.state == PlayerState.PLAYING) return
        elapsedTime = 0.0; isPaused = false; score = 0
        nextTargetTile = 1; combo = 0; maxCombo = 0
        totalPresses = 0; successfulPresses = 0
        lastJudgment = JudgmentType.NONE; judgmentDisplayTimer = 0.0
        cameraEngine.resetState()
        cameraEngine.buildTimeline(pipeline.cameraEvents, tileEngine.tileStartTimes)
        audioEngine?.play()
        hitsoundEngine?.start()

        timerCoroutine = CoroutineScope(ioDispatcher).launch {
            var lastFrameTime = currentTimeMillis()
            var accumulator = 0.0
            val frameDuration = 1.0 / 60.0
            var running = true
            while (running && isActive) {
                val now = currentTimeMillis()
                val frameDelta = (now - lastFrameTime) / 1000.0
                lastFrameTime = now

                if (!isPaused) {
                    elapsedTime += frameDelta
                    accumulator += frameDelta
                    while (accumulator >= frameDuration) {
                        accumulator -= frameDuration
                    }

                    val tileIndex = tileEngine.getCurrentTileIndex(elapsedTime)
                    if (tileIndex != previousTileIndex && tileIndex >= 0) {
                        previousTileIndex = tileIndex
                        onTileReachedCallbacks.forEach { it(tileIndex) }
                    }

                    if (nextTargetTile < tileEngine.tileCount) {
                        val targetTime = tileEngine.tileStartTimes.getOrNull(nextTargetTile) ?: 0.0
                        val diffMs = (elapsedTime - targetTime) * 1000.0
                        if (diffMs > MISS_MS) { combo = 0; lastJudgment = JudgmentType.MISS; judgmentDisplayTimer = 0.5; nextTargetTile++ }
                    }

                    if (judgmentDisplayTimer > 0.0) {
                        judgmentDisplayTimer -= frameDelta
                        if (judgmentDisplayTimer <= 0.0) lastJudgment = JudgmentType.NONE
                    }

                    val finished = tileIndex >= tileEngine.tileCount - 1
                    val cameraPos = cameraEngine.calculateTargetPosition(
                        tileEngine.calculatePlanetPosition(elapsedTime),
                        cameraEngine.getInterpolated(elapsedTime)
                    )
                    val interp = cameraEngine.getInterpolated(elapsedTime)

                    _frameState.update {
                        it.copy(
                            state = if (finished) PlayerState.FINISHED else PlayerState.PLAYING,
                            currentTime = elapsedTime,
                            currentTileIndex = tileIndex,
                            planetPosition = tileEngine.calculatePlanetPosition(elapsedTime),
                            cameraPosition = cameraPos,
                            cameraRotation = interp.rotation,
                            cameraZoom = interp.zoom,
                            completedTiles = nextTargetTile - 1,
                            score = score,
                            judgment = lastJudgment,
                            combo = combo,
                            maxCombo = maxCombo
                        )
                    }

                    if (finished) running = false
                }

                val nextFrameTime = lastFrameTime + (frameDuration * 1000).toLong()
                val sleepTime = nextFrameTime - currentTimeMillis()
                if (sleepTime > 0) delay(sleepTime)
            }
        }
    }

    fun pause() {
        isPaused = true
        audioEngine?.pause(); hitsoundEngine?.stop()
        _frameState.update { it.copy(state = PlayerState.PAUSED) }
    }

    fun resume() {
        if (_frameState.value.state != PlayerState.PAUSED) return
        isPaused = false
        audioEngine?.resume(); hitsoundEngine?.startAtOffset(elapsedTime)
    }

    fun stop() {
        isPaused = true
        timerCoroutine?.cancel(); timerCoroutine = null
        audioEngine?.stop(); hitsoundEngine?.stop()
        elapsedTime = 0.0; score = 0
        nextTargetTile = 1; combo = 0; maxCombo = 0
        totalPresses = 0; successfulPresses = 0
        lastJudgment = JudgmentType.NONE; judgmentDisplayTimer = 0.0; previousTileIndex = -1
        _frameState.update { it.copy(state = PlayerState.STOPPED) }
    }

    fun seek(time: Double) {
        elapsedTime = time.coerceIn(0.0, getTotalDuration())
        audioEngine?.seek(time)
        updateFrame()
    }

    fun getTotalDuration(): Double {
        val n = tileEngine.tileCount
        return if (n > 0) tileEngine.tileStartTimes[n - 1] + 2.0 else 0.0
    }

    fun getLevelData(): LevelData = levelData
    fun getTileEngine() = tileEngine
    fun getCameraEngine() = cameraEngine
    fun getColorEngine() = colorEngine
    fun getPlanetEngine() = planetEngine
    fun getDecorationEngine() = decorationEngine
    fun getPositionTrackEngine() = positionTrackEngine
    fun getMoveTrackEngine() = moveTrackEngine

    fun onTileReached(callback: (Int) -> Unit) { onTileReachedCallbacks.add(callback) }

    fun dispose() {
        timerCoroutine?.cancel(); audioEngine?.dispose(); hitsoundEngine?.dispose()
    }

    private fun updateFrame() {
        val tileIndex = tileEngine.getCurrentTileIndex(elapsedTime)
        val interp = cameraEngine.getInterpolated(elapsedTime)
        val planetPos = tileEngine.calculatePlanetPosition(elapsedTime)
        val cameraPos = cameraEngine.calculateTargetPosition(planetPos, interp)
        _frameState.update {
            it.copy(
                currentTime = elapsedTime, currentTileIndex = tileIndex,
                planetPosition = planetPos, cameraPosition = cameraPos,
                cameraRotation = interp.rotation, cameraZoom = interp.zoom
            )
        }
    }
}
