package com.adoktl.play

import com.adoktl.level.LevelData
import com.adoktl.util.runParallelWorkers
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

enum class PlayState { IDLE, PLAYING, PAUSED, FINISHED, DEAD }

data class HitSoundEvent(val time: Double, val type: String, val volume: Double)

data class TileRenderInfo(
    val index: Int,
    val x: Double,
    val y: Double,
    val rotationRad: Double,
    val scaleX: Double,
    val scaleY: Double,
    val opacity: Double,
    val color: Int,
    val bgColor: Int,
    val prevAngle: Double,
    val angle: Double,
    val midspin: Boolean,
    val trackStyle: String,
    /** World-z layer: lower tile IDs are closer to the camera (id 5 over id 6). */
    val layerZ: Float = 0f,
    /** >0 = Standard-style texture overlay seed; 0 = no texture. */
    val texSeed: Float = 0f,
    val iconType: Int = 0,
    val iconAngle: Float = 0f,
    val iconScale: Float = 1f,
    val iconOutline: Boolean = false
)

data class CameraRenderInfo(
    val x: Double,
    val y: Double,
    val rotationDeg: Double,
    val zoom: Double,
    val baseFrustumSize: Double,
    val pulse: Double
)

data class FlashRenderState(val r: Float, val g: Float, val b: Float, val alpha: Float, val background: Boolean = false)

data class HoldRenderState(
    val floor: Int,
    val centerX: Double,
    val centerY: Double,
    val endCenterX: Double,
    val endCenterY: Double,
    val startRadius: Double,
    val endRadius: Double,
    val startAngle: Double,
    val totalAngle: Double,
    val width: Double,
    val completion: Double,
    val opacity: Double,
    val moverPlanetId: Int,
    val offsetX: Double,
    val offsetY: Double
)

data class MultiPlanetCue(
    val floor: Int,
    val x: Double,
    val y: Double,
    val targetPlanets: Int,
    val prevPlanets: Int,
    val proximity: Float,
    val triggerBurst: Float
)

data class MultiPlanetRenderState(
    val planetCount: Int,
    val orbitCenterX: Double,
    val orbitCenterY: Double,
    val orbitRadius: Double,
    val cues: List<MultiPlanetCue> = emptyList()
)

data class FrameSnapshot(
    val state: PlayState,
    val timeInLevel: Double,
    val currentTile: Int,
    val totalTiles: Int,
    val completedTiles: Int,
    val combo: Int,
    val maxCombo: Int,
    val score: Int,
    val judgement: HitMargin?,
    val camera: CameraRenderInfo,
    val planets: List<PlanetState>,
    val trails: Map<Int, DoubleArray>,
    val tiles: List<TileRenderInfo>,
    val background: Int,
    val hits: List<HitSoundEvent>,
    val triggers: List<TriggerEvent> = emptyList(),
    val flash: FlashRenderState? = null,
    val holds: List<HoldRenderState> = emptyList(),
    val multiPlanet: MultiPlanetRenderState? = null,
    val screen: ScreenEffectState = ScreenEffectState(),
    val backDecorations: List<DecorationRenderItem> = emptyList(),
    val frontDecorations: List<DecorationRenderItem> = emptyList(),
    val decorationMasks: List<DecorationRenderItem> = emptyList(),
    val foregroundFilters: List<FilterRenderSlot> = emptyList(),
    val backgroundFilters: List<FilterRenderSlot> = emptyList(),
    val progress: Double
)

/**
 * Level playback orchestrator. The desktop host feeds an audio-clock time;
 * all visual state is derived from `timeInLevel` (seconds on the tile timeline).
 */
class LevelPlayer(val level: LevelData) {

    val chart = Chart(level)
    private val tileIcons = FloorIconResolver.resolve(level, chart)
    val timeline: TimelineManager
    private val planets: PlanetMotion
    private val camera: CameraController

    val decorationTimeline: DecorationTimeline
    val requiredImages: List<String>
    val screenTimeline: ScreenTimeline
    val filterTimeline: FilterTimeline
    val requiredTexts: List<String> get() = decorationTimeline.texts
    val colorManager: TileColorManager

    init {
        val bases = TileBases(
            count = chart.count,
            posX = chart.tileX,
            posY = chart.tileY,
            rotRad = DoubleArray(chart.count) { chart.positionTrack.rotation.getOrElse(it) { 0.0 } * PI / 180.0 },
            scaleX = DoubleArray(chart.count) { chart.positionTrack.scale.getOrElse(it) { 1.0 } },
            scaleY = DoubleArray(chart.count) { chart.positionTrack.scale.getOrElse(it) { 1.0 } },
            opacity = DoubleArray(chart.count) { chart.positionTrack.opacity.getOrElse(it) { 1.0 } }
        )
        if (level.actions.size + level.decorations.size >= 1000) {
            var tl: TimelineManager? = null
            var cam: CameraController? = null
            var dec: DecorationTimeline? = null
            var flt: FilterTimeline? = null
            var col: TileColorManager? = null
            var err: Throwable? = null
            runParallelWorkers(5) { idx ->
                try {
                    when (idx) {
                        0 -> tl = TimelineManager(level, chart, bases)
                        1 -> cam = CameraController(level, chart.tileStartTimes, chart.tileBPM, chart.tileX, chart.tileY)
                        2 -> dec = DecorationTimeline.build(level, chart)
                        3 -> flt = FilterTimeline.build(level, chart)
                        4 -> col = TileColorManager(level, chart)
                    }
                } catch (t: Throwable) {
                    err = t
                }
            }
            err?.let { throw it }
            timeline = tl!!
            camera = cam!!
            decorationTimeline = dec!!
            filterTimeline = flt!!
            colorManager = col!!
        } else {
            timeline = TimelineManager(level, chart, bases)
            camera = CameraController(level, chart.tileStartTimes, chart.tileBPM, chart.tileX, chart.tileY)
            decorationTimeline = DecorationTimeline.build(level, chart)
            filterTimeline = FilterTimeline.build(level, chart)
            colorManager = TileColorManager(level, chart)
        }
        planets = PlanetMotion(chart, timeline)
        val imgs = ArrayList<String>(decorationTimeline.images.size + 4)
        imgs.addAll(decorationTimeline.images)
        screenTimeline = ScreenTimeline.build(level, chart, imgs)
        requiredImages = imgs
    }
    private val backgroundColor = ColorUtil.parse(level.settings.backgroundColor, 0xFF000000.toInt())

    private val hits = buildHits()
    private var hitCursor = 0

    var state: PlayState = PlayState.IDLE
        private set
    var elapsed: Double = 0.0
        private set
    var timeInLevel: Double = 0.0
        private set
    var currentTile: Int = 0
        private set
    var combo: Int = 0
        private set
    var maxCombo: Int = 0
        private set
    var score: Int = 0
        private set
    var judgement: HitMargin? = null
        private set
    private var judgementTimer = 0.0

    var manualMode: Boolean = false
    var noFail: Boolean = true
    var showTrail: Boolean = true
    var trailSampleMode: String = "bpm"

    val timelineOverview: TimelineOverview by lazy { TimelineOverview.build(level, chart, timeline) }

    private val planetBuffer = ArrayList<PlanetState>(8)
    private var lastPlanetPositions: List<PlanetState> = emptyList()
    private var lastAutoTile = 0
    private var pitch = max(0.1, level.settings.pitch / 100.0)
    private val baseFrustumSize = if (level.settings.tileShape == "Short") 10.0 else 10.0 * 1.0 / 1.5
    private val pendingHits = ArrayList<HitSoundEvent>(8)
    private val pendingTriggers = ArrayList<TriggerEvent>(8)
    private val shake = ScreenShake()
    private val backDecosBuf = ArrayList<DecorationRenderItem>()
    private val frontDecosBuf = ArrayList<DecorationRenderItem>()
    private val maskDecosBuf = ArrayList<DecorationRenderItem>()
    private val fgFilterBuf = ArrayList<FilterRenderSlot>()
    private val bgFilterBuf = ArrayList<FilterRenderSlot>()

    private data class MultiPlanetEventInfo(
        val floor: Int,
        val prevPlanets: Int,
        val targetPlanets: Int,
        val time: Double
    )

    private val multiPlanetEvents: List<MultiPlanetEventInfo> = buildMultiPlanetEvents()
    private val doubleTapFloors: Set<Int> = buildDoubleTapFloors()

    private fun buildDoubleTapFloors(): Set<Int> {
        val result = HashSet<Int>()
        for (action in level.actions) {
            if (action.eventType != "Multitap" || !isEventActive(action.rawData)) continue
            val taps = (action.rawData["taps"] as? Number)?.toInt() ?: 0
            if (taps == 2) result.add(action.floor)
        }
        return result
    }

    private fun buildMultiPlanetEvents(): List<MultiPlanetEventInfo> {
        if (chart.count == 0) return emptyList()
        val floors = HashSet<Int>()
        for (action in level.actions) {
            if (action.eventType != "MultiPlanet") continue
            val raw = action.rawData
            val active = (raw["active"] as? Boolean) ?: (raw["isActive"] as? Boolean) ?: true
            if (!active) continue
            floors.add(action.floor.coerceIn(0, chart.count - 1))
        }
        return floors.sorted().map { f ->
            val target = chart.tileNumPlanets.getOrElse(f) { 2 }
            val prev = if (f > 0) chart.tileNumPlanets.getOrElse(f - 1) { 2 } else 2
            val t = chart.tileStartTimes.getOrElse(f) { 0.0 }
            MultiPlanetEventInfo(floor = f, prevPlanets = prev, targetPlanets = target, time = t)
        }
    }

    private fun buildMultiPlanetState(tileIndex: Int, timeInLevel: Double): MultiPlanetRenderState? {
        val count = lastPlanetPositions.size
        val cues = ArrayList<MultiPlanetCue>(4)
        for (ev in multiPlanetEvents) {
            val dt = ev.time - timeInLevel
            val nearFloor = ev.floor in (tileIndex - 2)..(tileIndex + 10)
            val inTimeWindow = dt in -0.65..2.5
            if (!nearFloor && !inTimeWindow) continue
            val animPos = timeline.samplePosition("tile:${ev.floor}", timeInLevel)
            val x = animPos?.first ?: chart.tileX.getOrElse(ev.floor) { 0.0 }
            val y = animPos?.second ?: chart.tileY.getOrElse(ev.floor) { 0.0 }
            val proximity = if (dt <= 0.0) {
                1f
            } else {
                ((2.2 - dt) / 2.2).toFloat().coerceIn(0.25f, 1f)
            }
            val burst = if (dt <= 0.0 && dt >= -0.55) {
                (1.0 + dt / 0.55).toFloat().coerceIn(0f, 1f)
            } else {
                0f
            }
            cues.add(
                MultiPlanetCue(
                    floor = ev.floor,
                    x = x,
                    y = y,
                    targetPlanets = ev.targetPlanets,
                    prevPlanets = ev.prevPlanets,
                    proximity = proximity,
                    triggerBurst = burst
                )
            )
        }
        if (count <= 2 && cues.isEmpty()) return null
        val n = count.coerceAtLeast(1)
        var cx = 0.0
        var cy = 0.0
        for (p in lastPlanetPositions) {
            cx += p.x
            cy += p.y
        }
        cx /= n
        cy /= n
        var radSum = 0.0
        for (p in lastPlanetPositions) {
            radSum += kotlin.math.hypot(p.x - cx, p.y - cy)
        }
        val radius = if (lastPlanetPositions.isNotEmpty()) radSum / n else 1.0
        return MultiPlanetRenderState(
            planetCount = count,
            orbitCenterX = cx,
            orbitCenterY = cy,
            orbitRadius = radius,
            cues = cues
        )
    }

    private val trailHistTime = DoubleArray(TRAIL_HIST_MAX)
    private val trailHistXY = Array(8) { DoubleArray(TRAIL_HIST_MAX * 2) }
    private val trailHistStart = IntArray(8) { -1 }
    private var trailHistHead = 0
    private var trailHistCount = 0
    private var lastTrailActiveMask = 0

    private data class FlashTransition(
        var active: Boolean = false,
        var hold: Boolean = false,
        var startTime: Double = 0.0,
        var duration: Double = 0.0,
        var startR: Float = 1f,
        var startG: Float = 1f,
        var startB: Float = 1f,
        var endR: Float = 0f,
        var endG: Float = 0f,
        var endB: Float = 0f,
        var startOpacity: Float = 0f,
        var endOpacity: Float = 0f,
        var ease: String = "Linear",
        var background: Boolean = false
    )

    private var flash: FlashTransition? = null

    private data class HoldBand(
        val floor: Int,
        val baseX: Double,
        val baseY: Double,
        val centerX: Double,
        val centerY: Double,
        val endCenterX: Double,
        val endCenterY: Double,
        val startRadius: Double,
        val endRadius: Double,
        val startAngle: Double,
        val totalAngle: Double,
        val width: Double,
        val startTime: Double,
        val endTime: Double
    )

    private val holdBands: List<HoldBand> = buildHoldBands()

    private fun buildHoldBands(): List<HoldBand> {
        if (chart.count < 2 || chart.tileHoldLength.isEmpty()) return emptyList()
        val result = ArrayList<HoldBand>()
        for (i in 0 until chart.count - 1) {
            if (chart.tileHoldLength.getOrElse(i) { -1 } < 0) continue
            val r0 = chart.tileRadiusScale.getOrElse(i) { 1.0 }
            val r1 = chart.tileRadiusScale.getOrElse(i + 1) { r0 }
            val px = chart.tileX.getOrElse(i) { 0.0 }
            val py = chart.tileY.getOrElse(i) { 0.0 }
            val nx = chart.tileX.getOrElse(i + 1) { px }
            val ny = chart.tileY.getOrElse(i + 1) { py }
            val exitAngle = chart.tileStartAngle.getOrElse(i) { 0.0 } + chart.tileTotalAngle.getOrElse(i) { 0.0 }
            result.add(
                HoldBand(
                    floor = i,
                    baseX = px,
                    baseY = py,
                    centerX = px,
                    centerY = py,
                    endCenterX = nx - kotlin.math.cos(exitAngle) * r1,
                    endCenterY = ny - kotlin.math.sin(exitAngle) * r1,
                    startRadius = r0,
                    endRadius = r1,
                    startAngle = chart.tileStartAngle.getOrElse(i) { 0.0 },
                    totalAngle = chart.tileTotalAngle.getOrElse(i) { 0.0 },
                    width = max(0.15, 0.275 * ((r0 + r1) / 2.0)),
                    startTime = chart.tileStartTimes.getOrElse(i) { 0.0 },
                    endTime = chart.tileStartTimes.getOrElse(i + 1) { 0.0 }
                )
            )
        }
        return result
    }

    init {
        camera.buildTimeline(timeline.cameraEvents)
        resetInternal()
    }

    @OptIn(ExperimentalStdlibApi::class)
    private fun buildHits(): List<HitSoundEvent> {
        val result = ArrayList<HitSoundEvent>(max(0, chart.count - 1))
        val defaultType = level.settings.hitsound.takeIf { it.isNotBlank() && it != "None" } ?: "Kick"
        val defaultVolume = level.settings.hitsoundVolume / 100.0

        // SetHitsound is inherited; PlayHitsound is an extra one-shot.
        val overrides = arrayOfNulls<Pair<String, Double>>(chart.count)
        val playEvents = ArrayList<Pair<Int, Pair<String, Double>>>()
        var currentType: String? = null
        var currentVolume = defaultVolume
        val byFloor = level.actions.groupBy { it.floor }
        for (i in 0 until chart.count) {
            val events = byFloor[i]
            if (events != null) {
                for (action in events) {
                    if (!isEventActive(action.rawData)) continue
                    if (action.eventType == "SetHitsound") {
                        currentType = (action.rawData["hitsound"] as? String)?.takeIf { it.isNotBlank() } ?: "ReverbClack"
                        currentVolume = ((action.rawData["hitsoundVolume"] as? Number)?.toDouble() ?: 100.0) / 100.0
                    } else if (action.eventType == "PlayHitsound") {
                        val type = (action.rawData["hitsound"] as? String)?.takeIf { it.isNotBlank() } ?: defaultType
                        val volume = ((action.rawData["hitsoundVolume"] as? Number)?.toDouble() ?: (defaultVolume * 100.0)) / 100.0
                        playEvents.add(i to (type to volume))
                    }
                }
            }
            if (currentType != null) overrides[i] = currentType!! to currentVolume
        }

        for (i in 1 until chart.count) {
            if (chart.rawAngles.getOrElse(i) { 0.0 } == 999.0) continue
            val override = overrides.getOrNull(i)
            result.add(
                HitSoundEvent(
                    chart.tileStartTimes[i],
                    override?.first ?: defaultType,
                    override?.second ?: defaultVolume
                )
            )
        }
        for ((floor, sound) in playEvents) {
            if (floor !in 0 until chart.count) continue
            result.add(HitSoundEvent(chart.tileStartTimes[floor], sound.first, sound.second))
        }
        for (i in 1 until chart.count) {
            val prev = chart.tileNumPlanets.getOrElse(i - 1) { 2 }
            val cur = chart.tileNumPlanets.getOrElse(i) { 2 }
            if (cur != prev) {
                result.add(
                    HitSoundEvent(
                        chart.tileStartTimes[i],
                        if (cur > prev) "VehiclePositive" else "VehicleNegative",
                        defaultVolume * 0.6
                    )
                )
            }
        }
        result.sortBy { it.time }
        return result
    }

    private fun resetInternal() {
        state = PlayState.IDLE
        elapsed = 0.0
        timeInLevel = -chart.timeOrigin()
        currentTile = 0
        combo = 0
        maxCombo = 0
        score = 0
        judgement = null
        judgementTimer = 0.0
        hitCursor = 0
        lastAutoTile = 0
        pendingHits.clear()
        pendingTriggers.clear()
        timeline.reset()
        colorManager.reset()
        shake.reset()
        flash = null
        resetTrailHistory()
        camera.reset()
        camera.buildTimeline(timeline.cameraEvents)
        planets.compute(timeInLevel, 0, planetBuffer)
        lastPlanetPositions = planetBuffer.toList()
    }

    fun start(manual: Boolean = false, fromTime: Double = 0.0) {
        resetInternal()
        manualMode = manual
        state = PlayState.PLAYING
        elapsed = fromTime.coerceAtLeast(0.0)
        syncTime()
        if (fromTime > 0.0) {
            seekToLevelTime(timeInLevel)
        }
        hitCursor = hits.indexOfFirst { it.time > timeInLevel }.let { if (it < 0) hits.size else it }
    }

    fun stop() {
        resetInternal()
    }

    fun pause() {
        if (state == PlayState.PLAYING) state = PlayState.PAUSED
    }

    fun resume() {
        if (state == PlayState.PAUSED) state = PlayState.PLAYING
    }

    private fun syncTime() {
        timeInLevel = elapsed - chart.timeOrigin()
    }

    /** @param audioSeconds elapsed seconds from the host clock, or null for wall-clock stepping. */
    fun update(deltaSeconds: Double, audioSeconds: Double? = null) {
        if (state != PlayState.PLAYING) return
        elapsed = audioSeconds ?: (elapsed + deltaSeconds)
        syncTime()

        if (judgementTimer > 0) {
            judgementTimer -= deltaSeconds
            if (judgementTimer <= 0) judgement = null
        }

        if (!manualMode) {
            val tile = chart.tileIndexAt(timeInLevel)
            currentTile = tile
            if (tile != lastAutoTile) {
                lastAutoTile = tile
                if (tile > 0) {
                    combo++
                    maxCombo = max(maxCombo, combo)
                    score += 100
                    judgement = HitMargin.Auto
                    judgementTimer = 0.35
                }
            }
        }

        val pivot = if (manualMode) currentTile else chart.tileIndexAt(timeInLevel)
        planets.compute(timeInLevel, pivot, planetBuffer)
        lastPlanetPositions = planetBuffer.toList()
        recordTrailHistory(timeInLevel)

        val bpm = chart.tileBPM.getOrElse(pivot.coerceIn(0, chart.count - 1)) { level.settings.bpm }
        val pivotPos = lastPlanetPositions.firstOrNull { !it.moving } ?: lastPlanetPositions.firstOrNull()
        camera.update(
            nowSeconds = timeInLevel,
            deltaSeconds = deltaSeconds,
            bpm = bpm,
            pitch = pitch,
            planetX = pivotPos?.x ?: 0.0,
            planetY = pivotPos?.y ?: 0.0,
            currentTileIndex = pivot
        )

        if (timeInLevel > chart.totalDuration() + 2.0 && !manualMode) {
            state = PlayState.FINISHED
        } else if (manualMode && currentTile >= chart.count - 1) {
            state = PlayState.FINISHED
        }

        pendingHits.addAll(drainHits())
        colorManager.applyAllUpTo(timeInLevel)
        val triggers = timeline.getTriggered(timeInLevel)
        if (triggers.isNotEmpty()) {
            pendingTriggers.addAll(triggers)
            for (trigger in triggers) {
                when (trigger.event["eventType"]) {
                    "ShakeScreen" -> processShake(trigger.event, timeInLevel)
                    "Flash" -> processFlash(trigger.event, timeInLevel)
                }
            }
        }
    }

    private fun processShake(event: Map<String, Any?>, now: Double) {
        val floor = (event["floor"] as? Number)?.toInt()?.coerceIn(0, chart.count - 1) ?: 0
        val bpm = chart.tileBPM.getOrElse(floor) { 100.0 }
        val secPerBeat = 60.0 / bpm
        val strength = ((event["strength"] as? Number)?.toDouble() ?: 100.0) / 100.0
        val intensity = ((event["intensity"] as? Number)?.toDouble() ?: 100.0) / 100.0
        val duration = ((event["duration"] as? Number)?.toDouble() ?: 1.0) * secPerBeat
        val ease = event["ease"] as? String ?: "Linear"
        val fadeOut = isEnabled(event["fadeOut"], false)
        val plane = event["plane"]
        val background = plane == "Background" || plane == "BG" || (plane as? Number)?.toInt() == 1
        shake.start(now, strength, intensity, duration, ease, fadeOut, background)
    }

    private fun processFlash(event: Map<String, Any?>, now: Double) {
        val style = event["flashStyle"] as? String ?: "Flash"
        if (style == "Kill") {
            flash = null
            return
        }
        val floor = (event["floor"] as? Number)?.toInt()?.coerceIn(0, chart.count - 1) ?: 0
        val bpm = chart.tileBPM.getOrElse(floor) { 100.0 }
        val secPerBeat = 60.0 / (bpm * max(0.1, level.settings.pitch / 100.0))
        val duration = ((event["duration"] as? Number)?.toDouble() ?: 1.0) * secPerBeat
        val plane = event["plane"]
        val background = plane == "Background" || plane == "BG" || (plane as? Number)?.toInt() == 1

        if (style == "StayBlack") {
            flash = FlashTransition(
                active = true, hold = true, startTime = now, duration = 0.0,
                startR = 0f, startG = 0f, startB = 0f,
                endR = 0f, endG = 0f, endB = 0f,
                startOpacity = 1f, endOpacity = 1f, ease = "Linear",
                background = background
            )
            return
        }

        val start = parseFlashColor(
            event["startColor"] as? String ?: event["color"] as? String ?: "ffffff"
        )
        val endProvided = event.containsKey("endColor") || event.containsKey("colorTo")
        val end = if (endProvided) {
            parseFlashColor(event["endColor"] as? String ?: event["colorTo"] as? String ?: "ffffff")
        } else {
            start.copy(alpha = 0f)
        }
        val newFormat = event.containsKey("startColor") || event.containsKey("endColor") ||
            event.containsKey("startOpacity") || event.containsKey("endOpacity")
        fun opacity01(value: Any?, defaultPercent: Double): Float {
            val p = (value as? Number)?.toDouble() ?: defaultPercent
            return (p / 100.0).coerceIn(0.0, 1.0).toFloat()
        }
        val startOpacity = when {
            event.containsKey("startOpacity") -> opacity01(event["startOpacity"], 100.0)
            event.containsKey("opacity") -> opacity01(event["opacity"], 100.0)
            newFormat -> 1f
            else -> start.alpha
        }
        val endOpacity = if (event.containsKey("endOpacity")) opacity01(event["endOpacity"], 0.0)
        else if (newFormat) 0f else end.alpha
        val ease = (event["ease"] as? String) ?: (event["easing"] as? String) ?: "Linear"

        flash = FlashTransition(
            active = true, hold = false, startTime = now, duration = duration,
            startR = start.r, startG = start.g, startB = start.b,
            endR = end.r, endG = end.g, endB = end.b,
            startOpacity = startOpacity, endOpacity = endOpacity, ease = ease,
            background = background
        )
    }

    private data class FlashColor(val r: Float, val g: Float, val b: Float, val alpha: Float)

    private fun parseFlashColor(hex: String): FlashColor {
        val argb = ColorUtil.parse(hex, 0xFFFFFFFF.toInt())
        return FlashColor(
            ColorUtil.red(argb), ColorUtil.green(argb), ColorUtil.blue(argb), ColorUtil.alpha(argb)
        )
    }

    private fun flashState(time: Double): FlashRenderState? {
        val f = flash ?: return null
        if (!f.active) return null
        if (f.hold || f.duration <= 0.0) {
            f.hold = true
            return FlashRenderState(f.endR, f.endG, f.endB, f.endOpacity, f.background)
        }
        val t = ((time - f.startTime) / f.duration).coerceIn(0.0, 1.0)
        val p = com.adoktl.math.EasingFunctions.getFriendly(f.ease)(t).toFloat()
        val r = f.startR + (f.endR - f.startR) * p
        val g = f.startG + (f.endG - f.startG) * p
        val b = f.startB + (f.endB - f.startB) * p
        val a = f.startOpacity + (f.endOpacity - f.startOpacity) * p
        if (t >= 1.0) f.hold = true
        return FlashRenderState(r, g, b, a, f.background)
    }

    /** Manual hit at the given audio clock time (seconds since start). */
    fun press(atElapsed: Double? = null) {
        if (state != PlayState.PLAYING || !manualMode) return
        val t = (atElapsed ?: elapsed) - chart.timeOrigin()
        if (t < 0) return
        if (currentTile >= chart.count - 1) return

        val exitTime = chart.tileStartTimes[currentTile] + chart.tileDurations.getOrElse(currentTile) { 0.0 }
        val errorMs = (t - exitTime) * 1000.0
        val margin = Judge.marginFromErrorMs(
            errorMs,
            chart.tileBPM.getOrElse(currentTile) { level.settings.bpm },
            pitch,
            marginScale = 1.0,
            config = JudgeConfig()
        )
        judgement = margin
        judgementTimer = 0.4

        if (Judge.isValidHit(margin)) {
            combo++
            maxCombo = max(maxCombo, combo)
            score += when (margin) {
                HitMargin.Perfect -> 150
                HitMargin.EarlyPerfect, HitMargin.LatePerfect -> 120
                else -> 80
            }
            currentTile++
        } else {
            combo = 0
            score = max(0, score - 20)
            if (margin == HitMargin.TooLate || margin == HitMargin.TooEarly) {
                if (noFail) currentTile++ else state = PlayState.DEAD
            }
        }
    }

    fun seekToLevelTime(timeInLevel: Double) {
        val origin = chart.timeOrigin()
        elapsed = (timeInLevel + origin).coerceAtLeast(0.0)
        syncTime()
        currentTile = chart.tileIndexAt(this.timeInLevel)
        lastAutoTile = currentTile
        hitCursor = hits.indexOfFirst { it.time > this.timeInLevel }.let { if (it < 0) hits.size else it }
        timeline.reset()
        timeline.getTriggered(this.timeInLevel)
        colorManager.reset()
        colorManager.applyAllUpTo(this.timeInLevel)
        shake.reset()
        flash = null
        pendingHits.clear()
        pendingTriggers.clear()
        planets.compute(this.timeInLevel, currentTile, planetBuffer)
        lastPlanetPositions = planetBuffer.toList()
        val pivotPos = lastPlanetPositions.firstOrNull { !it.moving } ?: lastPlanetPositions.firstOrNull()
        val camTargetX = pivotPos?.x ?: chart.tileX.getOrElse(currentTile) { 0.0 }
        val camTargetY = pivotPos?.y ?: chart.tileY.getOrElse(currentTile) { 0.0 }
        camera.seek(this.timeInLevel, camTargetX, camTargetY, currentTile, pitch)
        resetTrailHistory()
    }

    private fun resetTrailHistory() {
        trailHistHead = 0
        trailHistCount = 0
        trailHistStart.fill(-1)
        lastTrailActiveMask = 0
    }

    private fun recordTrailHistory(time: Double) {
        var activeMask = 0
        for (p in lastPlanetPositions) {
            if (p.id in 0..7) activeMask = activeMask or (1 shl p.id)
        }
        for (id in 0..7) {
            val bit = 1 shl id
            val wasActive = (lastTrailActiveMask and bit) != 0
            val isActive = (activeMask and bit) != 0
            if (isActive && !wasActive) {
                trailHistStart[id] = trailHistHead
            } else if (!isActive && wasActive) {
                trailHistStart[id] = -1
            }
        }
        lastTrailActiveMask = activeMask

        val head = trailHistHead
        for (p in lastPlanetPositions) {
            if (p.id !in 0..7) continue
            val hist = trailHistXY[p.id]
            hist[head * 2] = p.x
            hist[head * 2 + 1] = p.y
        }
        trailHistTime[head] = time
        trailHistHead = (head + 1) % TRAIL_HIST_MAX
        if (trailHistCount < TRAIL_HIST_MAX) trailHistCount++
    }

    private fun buildTrailFromHistory(
        timeInLevel: Double,
        activeIds: List<Int>,
        out: MutableMap<Int, DoubleArray>
    ) {
        val minT = timeInLevel - 0.74
        val maxPts = 120
        if (trailHistCount < 2) return
        val lastIdx = (trailHistHead - 1 + TRAIL_HIST_MAX) % TRAIL_HIST_MAX
        for (id in activeIds) {
            if (id !in 0..7) continue
            val hist = trailHistXY[id]
            val start = trailHistStart[id]
            var n = 0
            for (i in 0 until trailHistCount) {
                if (n >= maxPts) break
                val idx = (lastIdx - i + TRAIL_HIST_MAX) % TRAIL_HIST_MAX
                if (trailHistTime[idx] < minT) break
                n++
                if (start >= 0 && idx == start) break
            }
            if (n < 2) continue
            val arr = DoubleArray(n * 2)
            for (i in 0 until n) {
                val idx = (lastIdx - i + TRAIL_HIST_MAX) % TRAIL_HIST_MAX
                val k = (n - 1 - i) * 2
                arr[k] = hist[idx * 2]
                arr[k + 1] = hist[idx * 2 + 1]
            }
            out[id] = arr
        }
    }

    private fun drainHits(): List<HitSoundEvent> {
        if (hitCursor >= hits.size) return emptyList()
        val due = ArrayList<HitSoundEvent>(4)
        while (hitCursor < hits.size && hits[hitCursor].time <= timeInLevel) {
            due.add(hits[hitCursor])
            hitCursor++
        }
        return due
    }

    fun snapshot(
        deltaSeconds: Double = 0.0,
        includeTrails: Boolean = true,
        viewportAspect: Double = 16.0 / 9.0
    ): FrameSnapshot {
        val vt = screenTimeline.frameTime(timeInLevel)
        val screen = screenTimeline.evaluate(vt)
        val tileIndex = if (manualMode) currentTile else chart.tileIndexAt(vt)
        val from = (tileIndex - 1500).coerceAtLeast(0)
        val to = (tileIndex + 1500).coerceAtMost(chart.count - 1)
        val tiles = ArrayList<TileRenderInfo>(to - from + 1)

        val camX = camera.getCameraX()
        val camY = camera.getCameraY()
        val pulse = camera.getPulseScale(vt, tileIndex)
        val camZoom = camera.getCameraZoom()
        val worldHeight = baseFrustumSize * (camZoom / 100.0) * pulse
        val cullRadius = max(2.0, worldHeight * 1.7)

        for (i in from..to) {
            val anim = timeline.sampleTile(i, vt)
            val x = anim?.x ?: chart.tileX.getOrElse(i) { 0.0 }
            val y = anim?.y ?: chart.tileY.getOrElse(i) { 0.0 }
            val scaleX = anim?.scaleX ?: chart.positionTrack.scale.getOrElse(i) { 1.0 }
            val scaleY = anim?.scaleY ?: chart.positionTrack.scale.getOrElse(i) { 1.0 }
            val margin = max(kotlin.math.abs(scaleX), kotlin.math.abs(scaleY))
            if (kotlin.math.abs(x - camX) > cullRadius + margin || kotlin.math.abs(y - camY) > cullRadius + margin) continue
            val prevResolved = if (i > 0) chart.resolvedDirections[i - 1] else 0.0
            val prevAngle = if (i > 0) prevResolved - 180.0 else -180.0
            val angle = chart.resolvedDirections.getOrElse(i) { 0.0 }
            val rotationRad = anim?.rotationRad
                ?: (chart.positionTrack.rotation.getOrElse(i) { 0.0 } * PI / 180.0)
            val opacity = (anim?.opacity ?: chart.positionTrack.opacity.getOrElse(i) { 1.0 })
            val renderedColor = colorManager.getColor(i, vt)
            val icon = tileIcons.getOrElse(i) { FloorIconResolver.FloorIcon(0, 0.0, 1f, false) }
            val rawStyle = renderedColor.style.ifBlank { "Standard" }
            val style = if (rawStyle == "Neon" && i in doubleTapFloors) "Neon2" else rawStyle
            val texSeed = if (style == "Standard") {
                val h = kotlin.math.sin(i * 12.9898) * 43758.5453
                1f + (h - kotlin.math.floor(h)).toFloat() * 10f
            } else 0f
            var finalIconType = icon.type
            var finalOutline = icon.outline
            if (FloorIconResolver.isSpeedIcon(finalIconType)) {
                val passed = i <= tileIndex && (state != PlayState.IDLE || timeInLevel > 0.01)
                if (passed) {
                    finalIconType = FloorIconResolver.toGraySpeedIcon(finalIconType)
                    finalOutline = false
                } else {
                    val bpm = chart.tileBPM.getOrElse(i) { level.settings.bpm }.coerceAtLeast(1e-3)
                    val beat = (60.0 / bpm) / pitch
                    val period = beat * 2.0
                    val phase = ((vt % period) + period) % period
                    if (phase < beat) {
                        finalIconType = FloorIconResolver.toSpeedBeat2(finalIconType)
                    }
                }
            }
            tiles.add(
                TileRenderInfo(
                    index = i,
                    x = x,
                    y = y,
                    rotationRad = rotationRad,
                    scaleX = scaleX,
                    scaleY = scaleY,
                    opacity = opacity * renderedColor.opacity,
                    color = 0xFF000000.toInt() or renderedColor.fill,
                    bgColor = 0xFF000000.toInt() or renderedColor.bg,
                    prevAngle = prevAngle,
                    angle = angle,
                    midspin = chart.rawAngles.getOrElse(i) { 0.0 } == 999.0,
                    trackStyle = style,
                    layerZ = 0f,
                    texSeed = texSeed,
                    iconType = finalIconType,
                    iconAngle = icon.angleRad.toFloat(),
                    iconScale = icon.scale,
                    iconOutline = finalOutline
                )
            )
        }

        val visCount = tiles.size
        if (visCount > 0) {
            val step = min(5e-4f, 1.8f / visCount)
            for (r in 0 until visCount) {
                tiles[r] = tiles[r].copy(layerZ = 0.9f - r * step)
            }
        }

        val trails = HashMap<Int, DoubleArray>()
        if (showTrail && includeTrails && (state != PlayState.IDLE || timeInLevel > 0.01) && lastPlanetPositions.isNotEmpty()) {
            val activeIds = lastPlanetPositions.map { it.id }
            val curIds = chart.planetIdsAt(tileIndex)
            val winIds = chart.planetIdsAt(chart.tileIndexAt(timeInLevel - 0.74))
            if (curIds.size > 2 || winIds.size > 2) {
                buildTrailFromHistory(timeInLevel, activeIds, trails)
            } else {
                val tileBpm = chart.tileBPM.getOrElse(tileIndex.coerceIn(0, max(0, chart.count - 1))) { level.settings.bpm }
                val effectiveBpm = tileBpm * (level.settings.pitch / 100.0)
                val anyWritten = planets.sampleTrails(timeInLevel, activeIds, effectiveBpm, trailSampleMode, trails)
                if (!anyWritten) {
                    buildTrailFromHistory(timeInLevel, activeIds, trails)
                }
            }
        }

        val camRot = camera.getCameraRotationDeg()
        val finalCamX = camX + screen.shakeX.toDouble()
        val finalCamY = camY + screen.shakeY.toDouble()

        val decoCam = DecorationCamera(
            x = finalCamX,
            y = finalCamY,
            rotationDeg = camRot,
            worldHeight = worldHeight,
            baseFrustumSize = baseFrustumSize,
            levelZoom = level.settings.zoom.toDouble().coerceAtLeast(1.0),
            aspect = viewportAspect
        )
        DecorationPose.evaluateAll(
            timeline = decorationTimeline,
            chart = chart,
            motion = timeline,
            time = vt,
            cam = decoCam,
            planets = lastPlanetPositions,
            outBack = backDecosBuf,
            outFront = frontDecosBuf,
            outMasks = maskDecosBuf
        )
        filterTimeline.evaluateForeground(vt, fgFilterBuf)
        filterTimeline.evaluateBackground(vt, bgFilterBuf)

        val compatFlash = when {
            ColorUtil.alpha(screen.flashFront) > 0.001f -> FlashRenderState(
                ColorUtil.red(screen.flashFront),
                ColorUtil.green(screen.flashFront),
                ColorUtil.blue(screen.flashFront),
                ColorUtil.alpha(screen.flashFront),
                background = false
            )
            ColorUtil.alpha(screen.flashBack) > 0.001f -> FlashRenderState(
                ColorUtil.red(screen.flashBack),
                ColorUtil.green(screen.flashBack),
                ColorUtil.blue(screen.flashBack),
                ColorUtil.alpha(screen.flashBack),
                background = true
            )
            else -> flashState(vt)
        }

        val progress = if (chart.totalDuration() > 0) (timeInLevel / chart.totalDuration()).coerceIn(0.0, 1.0) else 0.0

        val emittedHits = if (pendingHits.isEmpty()) emptyList() else ArrayList(pendingHits).also { pendingHits.clear() }
        val emittedTriggers = if (pendingTriggers.isEmpty()) emptyList() else ArrayList(pendingTriggers).also { pendingTriggers.clear() }

        val holdStates = ArrayList<HoldRenderState>(holdBands.size)
        for (band in holdBands) {
            val duration = band.endTime - band.startTime
            val completion = if (duration > 1e-9) ((timeInLevel - band.startTime) / duration).coerceIn(0.0, 1.0) else 1.0
            val opacity = timeline.sample("tile:${band.floor}", "opacity", timeInLevel) ?: 1.0
            val ax = timeline.sample("tile:${band.floor}", "positionX", timeInLevel) ?: band.baseX
            val ay = timeline.sample("tile:${band.floor}", "positionY", timeInLevel) ?: band.baseY
            val ids = chart.planetIdsAt(band.floor)
            val pivot = chart.tilePivotPos.getOrElse(band.floor) { 0 }.coerceIn(0, ids.size - 1)
            val mover = ids[(pivot + 1) % ids.size]
            holdStates.add(
                HoldRenderState(
                    floor = band.floor,
                    centerX = band.centerX,
                    centerY = band.centerY,
                    endCenterX = band.endCenterX,
                    endCenterY = band.endCenterY,
                    startRadius = band.startRadius,
                    endRadius = band.endRadius,
                    startAngle = band.startAngle,
                    totalAngle = band.totalAngle,
                    width = band.width,
                    completion = completion,
                    opacity = opacity,
                    moverPlanetId = mover,
                    offsetX = ax - band.baseX,
                    offsetY = ay - band.baseY
                )
            )
        }

        return FrameSnapshot(
            state = state,
            timeInLevel = timeInLevel,
            currentTile = tileIndex,
            totalTiles = chart.count,
            completedTiles = tileIndex,
            combo = combo,
            maxCombo = maxCombo,
            score = score,
            judgement = judgement,
            camera = CameraRenderInfo(
                x = finalCamX,
                y = finalCamY,
                rotationDeg = camRot,
                zoom = camZoom,
                baseFrustumSize = baseFrustumSize,
                pulse = pulse
            ),
            planets = lastPlanetPositions,
            trails = trails,
            tiles = tiles,
            background = screen.background.color,
            hits = emittedHits,
            triggers = emittedTriggers,
            flash = compatFlash,
            holds = holdStates,
            multiPlanet = buildMultiPlanetState(tileIndex, vt),
            screen = screen,
            backDecorations = backDecosBuf.toList(),
            frontDecorations = frontDecosBuf.toList(),
            decorationMasks = maskDecosBuf.toList(),
            foregroundFilters = fgFilterBuf.toList(),
            backgroundFilters = bgFilterBuf.toList(),
            progress = progress
        )
    }

    fun planetPositions(): List<PlanetState> = lastPlanetPositions

    /** All hitsound timestamps in timeInLevel seconds (for offline synthesis). */
    fun hitEventsForSynthesis(): List<HitSoundEvent> = hits

    companion object {
        private const val TRAIL_HIST_MAX = 256
    }
}
