package com.adoktl.play

import com.adoktl.level.LevelData
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Faithful port of adojas_re_ref `CameraController.ts`.
 *
 * Two layers:
 *  - `camParent` (rig) is moved by MoveCamera tweens in absolute world space.
 *  - `pos` (follow layer) lerps toward the planet over two beats.
 */
class CameraController(
    private val level: LevelData,
    private val tileStartTimes: DoubleArray,
    private val tileBPM: DoubleArray,
    private val tileX: DoubleArray,
    private val tileY: DoubleArray
) {

    private data class Tween(
        var active: Boolean = false,
        var startTime: Double = 0.0,
        var duration: Double = 0.0,
        var from: Double = 0.0,
        var to: Double = 0.0,
        var ease: String = "Linear"
    )

    data class TimelineEntry(val time: Double, val event: Map<String, Any?>, val floor: Int)

    private var camParentX = 0.0
    private var camParentY = 0.0
    private var camAngle = 0.0
    private var zoomSize = 1.0

    private var fromX = 0.0
    private var fromY = 0.0
    private var toX = 0.0
    private var toY = 0.0
    private var posX = 0.0
    private var posY = 0.0
    private var timer = 0.0
    private var followMode = true
    private var offsetX = 0.0
    private var offsetY = 0.0
    private var holdOffsetX = 0.0
    private var holdOffsetY = 0.0

    private var lastEventRelativeX = 0.0
    private var lastEventRelativeY = 0.0
    private var lastUsedMovementType = "Player"
    private var lastTileCamFloor = -1

    private var legacyRelativeTo = false
    private var followMovingPlatforms = false
    private var pulseOnFloor = false
    private var currentPitch = 1.0

    private var moveXTween = Tween()
    private var moveYTween = Tween()
    private var rotationTween = Tween()
    private var zoomTween = Tween()

    private var timeline = mutableListOf<TimelineEntry>()
    private var lastTimelineIndex = -1
    private var lastFollowTile = -1

    init {
        reset()
    }

    fun getCameraX(): Double = camParentX + posX
    fun getCameraY(): Double = camParentY + posY

    /** ADOFAI zoom: 100 = default view. */
    fun getCameraZoom(): Double = zoomSize * 100.0

    fun getCameraRotationDeg(): Double = camAngle

    fun setCameraZoom(adoZoom: Double) {
        zoomSize = adoZoom / 100.0
        zoomTween = Tween()
    }

    fun getPulseScale(timeInLevel: Double, tileIndex: Int): Double {
        if (!pulseOnFloor || tileIndex <= 0) return 1.0
        val start = tileStartTimes.getOrElse(tileIndex) { 0.0 }
        val p = clamp01((timeInLevel - start) / max(1e-6, currentPitch) / 1.0)
        val size = 4.9 + (5.0 - 4.9) * p
        return size / 5.0
    }

    fun setHoldOffset(x: Double, y: Double) {
        holdOffsetX = x
        holdOffsetY = y
    }

    fun buildTimeline(eventsByFloor: Map<Int, List<Map<String, Any?>>>) {
        val entries = ArrayList<TimelineEntry>()
        for ((floor, events) in eventsByFloor) {
            val start = tileStartTimes.getOrElse(floor) { 0.0 }
            val bpm = tileBPM.getOrElse(floor) { 100.0 }
            val secPerBeat = 60.0 / bpm
            val sorted = events.filter { isEventActive(it) }
                .sortedBy { (it["id"] as? Number)?.toDouble() ?: Double.MAX_VALUE }
            val zeroOffset = sorted.filter { ((it["angleOffset"] as? Number)?.toDouble() ?: 0.0) == 0.0 }
            sorted.forEach { event ->
                val ao = (event["angleOffset"] as? Number)?.toDouble() ?: 0.0
                var offset = (ao / 180.0) * secPerBeat
                if (ao == 0.0 && zeroOffset.size > 1) {
                    val order = zeroOffset.indexOfFirst { (it["id"] as? Number)?.toDouble() == (event["id"] as? Number)?.toDouble() }
                    if (order >= 0) offset += order * 0.0001
                }
                entries.add(TimelineEntry(start + offset, event, floor))
            }
        }
        entries.sortWith(compareBy<TimelineEntry>({ it.time }, { (it.event["id"] as? Number)?.toDouble() ?: Double.MAX_VALUE }))
        timeline = entries
        lastTimelineIndex = -1
    }

    /** Builds from the unified TimelineManager timeline (already RepeatEvents-expanded). */
    fun buildTimeline(entries: List<TriggerEvent>) {
        timeline = entries.map {
            TimelineEntry(it.time, it.event, it.floor)
        }.toMutableList()
        lastTimelineIndex = -1
    }

    fun reset() {
        val settings = level.settings
        legacyRelativeTo = settings.legacyCamRelativeTo
        followMovingPlatforms = false
        pulseOnFloor = isEnabled(settings.pulseOnFloor, false)
        currentPitch = max(0.1, settings.pitch / 100.0)

        moveXTween = Tween()
        moveYTween = Tween()
        rotationTween = Tween()
        zoomTween = Tween()

        camParentX = 0.0
        camParentY = 0.0
        camAngle = 0.0
        zoomSize = 1.0
        fromX = 0.0; fromY = 0.0
        toX = 0.0; toY = 0.0
        posX = 0.0; posY = 0.0
        timer = 0.0
        followMode = true
        offsetX = 0.0; offsetY = 0.0
        holdOffsetX = 0.0; holdOffsetY = 0.0
        lastEventRelativeX = 0.0
        lastEventRelativeY = 0.0
        lastUsedMovementType = "Player"
        lastTileCamFloor = -1
        lastFollowTile = -1
        lastTimelineIndex = -1

        val rt = parseMovementType(settings.relativeTo) ?: "Player"
        val synthetic = mapOf(
            "eventType" to "MoveCamera",
            "duration" to 0.0,
            "position" to listOf(settings.position.x, settings.position.y),
            "rotation" to settings.rotation,
            "zoom" to settings.zoom.toDouble(),
            "relativeTo" to rt,
            "ease" to "Linear",
            "angleOffset" to 0.0,
            "floor" to 0
        )
        startEffect(synthetic, 0, 0.0, tileX.firstOrNull() ?: 0.0, tileY.firstOrNull() ?: 0.0, 0.0, 0.0, tileBPM.firstOrNull() ?: 100.0, 1.0)
    }

    fun seek(timeSeconds: Double, planetX: Double, planetY: Double, currentTileIndex: Int, pitch: Double = 1.0) {
        currentPitch = max(0.1, pitch)
        reset()
        var idx = -1
        for (i in timeline.indices) {
            val entry = timeline[i]
            if (entry.time > timeSeconds) break
            idx = i
            applyTweens(entry.time)
            if (followMode) {
                fromX = planetX; fromY = planetY
                toX = planetX; toY = planetY
                posX = planetX; posY = planetY
            }
            startEffect(
                entry.event, entry.floor, entry.time,
                tileX.getOrElse(entry.floor) { 0.0 }, tileY.getOrElse(entry.floor) { 0.0 },
                planetX, planetY,
                tileBPM.getOrElse(entry.floor) { 100.0 }, pitch
            )
        }
        lastTimelineIndex = idx
        applyTweens(timeSeconds)
        if (followMode) {
            fromX = planetX; fromY = planetY
            toX = planetX; toY = planetY
            posX = planetX; posY = planetY
            timer = 1e9
        } else {
            fromX = 0.0; fromY = 0.0
            toX = 0.0; toY = 0.0
            posX = 0.0; posY = 0.0
            timer = 0.0
        }
        lastFollowTile = currentTileIndex
    }

    fun update(
        nowSeconds: Double,
        deltaSeconds: Double,
        bpm: Double,
        pitch: Double,
        planetX: Double,
        planetY: Double,
        currentTileIndex: Int
    ) {
        currentPitch = max(0.1, pitch)

        if (lastTimelineIndex in timeline.indices) {
            if (nowSeconds < timeline[lastTimelineIndex].time) reset()
        }

        var idx = lastTimelineIndex
        while (idx + 1 < timeline.size && timeline[idx + 1].time <= nowSeconds) {
            idx++
            val entry = timeline[idx]
            applyTweens(entry.time)
            startEffect(
                entry.event, entry.floor, entry.time,
                tileX.getOrElse(entry.floor) { 0.0 }, tileY.getOrElse(entry.floor) { 0.0 },
                planetX, planetY,
                tileBPM.getOrElse(entry.floor) { bpm }, pitch
            )
        }
        lastTimelineIndex = idx

        if (currentTileIndex != lastFollowTile) {
            lastFollowTile = currentTileIndex
            if (followMode) {
                fromX = posX
                fromY = posY
                toX = planetX
                toY = planetY
                timer = 0.0
            }
        }

        val effectiveBpm = max(bpm, 1e-6)
        val effectivePitch = max(pitch, 1e-6)
        val camSpeed = (60.0 / (effectiveBpm * effectivePitch)) * 2.0
        timer += deltaSeconds

        applyTweens(nowSeconds)

        if (followMode) {
            val dist = hypot(toX - fromX, toY - fromY)
            var speedDiv = 1.0
            if (followMovingPlatforms) {
                speedDiv = (if (dist > 5) minOf(1.0, (dist - 5) / 5) else 0.0) * 0.5 + 1.0
            }
            val t = if (camSpeed > 0) clamp01(timer / (camSpeed / speedDiv)) else 1.0
            val targetX = toX + offsetX + holdOffsetX
            val targetY = toY + offsetY + holdOffsetY
            posX = fromX + (targetX - fromX) * t
            posY = fromY + (targetY - fromY) * t
        } else {
            posX = 0.0
            posY = 0.0
        }
    }

    private fun startEffect(
        event: Map<String, Any?>,
        floorIndex: Int,
        nowSeconds: Double,
        floorX: Double,
        floorY: Double,
        planetX: Double,
        planetY: Double,
        bpm: Double,
        pitch: Double
    ) {
        if (!isEventActive(event)) return

        val effectiveBpm = max(bpm, 1e-6)
        val effectivePitch = max(pitch, 1e-6)
        val duration = ((event["duration"] as? Number)?.toDouble() ?: 0.0) * (60.0 / (effectiveBpm * effectivePitch))
        val ease = event["ease"] as? String ?: "Linear"

        val posArr = event["position"] as? List<*>
        val positionUsed = posArr != null && isFieldEnabled(event, "position")
        val targetPosX = if (posArr?.getOrNull(0) is Number) (posArr[0] as Number).toDouble() else Double.NaN
        val targetPosY = if (posArr?.getOrNull(1) is Number) (posArr[1] as Number).toDouble() else Double.NaN

        val rotationUsed = event["rotation"] is Number && isFieldEnabled(event, "rotation")
        val targetRot = if (rotationUsed) (event["rotation"] as Number).toDouble() else 0.0

        val zoomUsed = event["zoom"] is Number && isFieldEnabled(event, "zoom")
        val targetZoom = (if (zoomUsed) (event["zoom"] as Number).toDouble() else 100.0) / 100.0

        var movementTypeUsed = event["relativeTo"] != null && isFieldEnabled(event, "relativeTo")
        val movementType = parseMovementType(event["relativeTo"])

        if (movementTypeUsed && movementType != null &&
            movementType != "Global" && movementType != "LastPosition" && movementType != "LastPositionNoRotation" &&
            positionUsed && (targetPosX.isNaN() || targetPosY.isNaN()) &&
            movementType == lastUsedMovementType &&
            (movementType != "Tile" || floorIndex == lastTileCamFloor)
        ) {
            movementTypeUsed = false
        }

        val isLastPosition = movementType == "LastPosition" || movementType == "LastPositionNoRotation"

        if (positionUsed || movementTypeUsed) {
            if (!targetPosX.isNaN() || movementTypeUsed) killTween(moveXTween) { camParentX = it }
            if (!targetPosY.isNaN() || movementTypeUsed) killTween(moveYTween) { camParentY = it }
        }
        if (rotationUsed || (movementTypeUsed && isLastPosition)) killTween(rotationTween) { camAngle = it }
        if (zoomUsed) killTween(zoomTween) { zoomSize = it }

        var vectorX = targetPosX
        var vectorY = targetPosY
        if (movementTypeUsed) {
            if (vectorX.isNaN()) vectorX = 0.0
            if (vectorY.isNaN()) vectorY = 0.0
        }

        val camMovementType = if (movementTypeUsed && movementType != null) movementType else lastUsedMovementType
        val parentBeforeX = camParentX
        val parentBeforeY = camParentY
        val vector2X = if (positionUsed) vectorX else (lastEventRelativeX - parentBeforeX)
        val vector2Y = if (positionUsed) vectorY else (lastEventRelativeY - parentBeforeY)

        var finalX = 0.0
        var finalY = 0.0
        var rotationOffset = 0.0

        if (legacyRelativeTo && !movementTypeUsed) {
            finalX = if (positionUsed) vectorX + parentBeforeX else parentBeforeX
            finalY = if (positionUsed) vectorY + parentBeforeY else parentBeforeY
        } else {
            when (camMovementType) {
                "Player" -> {
                    if (!followMode) {
                        val px = camParentX
                        val py = camParentY
                        camParentX = px - planetX
                        camParentY = py - planetY
                        posX = planetX
                        posY = planetY
                        followMode = true
                        fromX = posX; fromY = posY
                        toX = planetX; toY = planetY
                        timer = 0.0
                    }
                    finalX = vector2X
                    finalY = vector2Y
                }
                "Tile" -> {
                    if (followMode) {
                        camParentX = camParentX + posX
                        camParentY = camParentY + posY
                        setToFreeMode()
                    }
                    lastEventRelativeX = floorX
                    lastEventRelativeY = floorY
                    lastTileCamFloor = floorIndex
                    finalX = vector2X + floorX
                    finalY = vector2Y + floorY
                }
                "Global" -> {
                    if (followMode) {
                        camParentX = camParentX + posX
                        camParentY = camParentY + posY
                        setToFreeMode()
                    }
                    lastEventRelativeX = 0.0
                    lastEventRelativeY = 0.0
                    finalX = vector2X
                    finalY = vector2Y
                }
                "LastPosition", "LastPositionNoRotation" -> {
                    if (camMovementType == "LastPosition") rotationOffset = camAngle
                    finalX = if (positionUsed) vectorX + camParentX else camParentX
                    finalY = if (positionUsed) vectorY + camParentY else camParentY
                }
            }
        }

        if (movementTypeUsed && movementType != null) lastUsedMovementType = movementType

        if (positionUsed || movementTypeUsed) {
            if (!finalX.isNaN()) startTween(moveXTween, camParentX, finalX, duration, ease, nowSeconds) { camParentX = it }
            if (!finalY.isNaN()) startTween(moveYTween, camParentY, finalY, duration, ease, nowSeconds) { camParentY = it }
        }
        if (rotationUsed || (movementTypeUsed && isLastPosition)) {
            startTween(rotationTween, camAngle, targetRot + rotationOffset, duration, ease, nowSeconds) { camAngle = it }
        }
        if (zoomUsed) {
            startTween(zoomTween, zoomSize, targetZoom, duration, ease, nowSeconds) { zoomSize = it }
        }
    }

    private fun killTween(tween: Tween, set: (Double) -> Unit) {
        if (tween.active) {
            set(tween.to)
            tween.active = false
        }
    }

    private fun startTween(tween: Tween, from: Double, to: Double, duration: Double, ease: String, now: Double, set: (Double) -> Unit) {
        tween.from = from
        tween.to = to
        tween.ease = ease
        if (duration > 0) {
            tween.active = true
            tween.startTime = now
            tween.duration = duration
        } else {
            tween.active = false
            tween.startTime = now
            tween.duration = 0.0
            set(to)
        }
    }

    private fun applyTweens(now: Double) {
        if (moveXTween.active) {
            camParentX = evalTween(moveXTween, now)
            if (now >= moveXTween.startTime + moveXTween.duration) moveXTween.active = false
        }
        if (moveYTween.active) {
            camParentY = evalTween(moveYTween, now)
            if (now >= moveYTween.startTime + moveYTween.duration) moveYTween.active = false
        }
        if (rotationTween.active) {
            camAngle = evalTween(rotationTween, now)
            if (now >= rotationTween.startTime + rotationTween.duration) rotationTween.active = false
        }
        if (zoomTween.active) {
            zoomSize = evalTween(zoomTween, now)
            if (now >= zoomTween.startTime + zoomTween.duration) zoomTween.active = false
        }
    }

    private fun evalTween(tween: Tween, now: Double): Double {
        if (!tween.active) return tween.to
        if (tween.duration <= 0) return tween.to
        val p = clamp01((now - tween.startTime) / tween.duration)
        val ease = com.adoktl.math.EasingFunctions.get(tween.ease)
        return tween.from + (tween.to - tween.from) * ease(p)
    }

    private fun setToFreeMode() {
        fromX = 0.0; fromY = 0.0
        toX = 0.0; toY = 0.0
        posX = 0.0; posY = 0.0
        followMode = false
    }

    private fun clamp01(v: Double): Double = if (v < 0) 0.0 else if (v > 1) 1.0 else v
}
