package com.adoktl.engine

import com.adoktl.level.LevelAction
import com.adoktl.level.LevelData
import com.adoktl.math.Vector2
import kotlin.math.*

class TileEngine(private val levelData: LevelData) {

    val tileCount: Int = levelData.angleData.size
    val tilePositions: Array<Vector2> = Array(tileCount) { Vector2.ZERO }
    val tileDurations: DoubleArray = DoubleArray(if (tileCount > 0) tileCount - 1 else 0)
    val tileStartTimes: DoubleArray = DoubleArray(tileCount)
    val tileBPMs: DoubleArray = DoubleArray(tileCount)
    val tileIsCW: BooleanArray = BooleanArray(tileCount)
    val tileExtraRotations: DoubleArray = DoubleArray(tileCount)
    val tileStickToFloors: BooleanArray = BooleanArray(tileCount)
    val tileStartAngle: DoubleArray = DoubleArray(if (tileCount > 0) tileCount - 1 else 0)
    val tileTotalAngle: DoubleArray = DoubleArray(if (tileCount > 0) tileCount - 1 else 0)
    val tileEndDist: DoubleArray = DoubleArray(if (tileCount > 0) tileCount - 1 else 0)

    // Resolved angleData with 999 (direction) replaced by prev+180
    val resolvedAngles: DoubleArray

    private val eventsByFloor: Map<Int, List<LevelAction>>

    init {
        val n = tileCount
        val raw = levelData.angleData
        val resolved = DoubleArray(n)
        var prev = 0.0
        for (i in 0 until n) {
            val v = raw.getOrElse(i) { prev + 180.0 }
            resolved[i] = if (v == 999.0) prev + 180.0 else v
            prev = resolved[i]
        }
        resolvedAngles = resolved

        eventsByFloor = levelData.actions.groupBy { it.floor }
    }

    fun initialize() {
        if (tileCount < 2) return
        calculateCumulative()
    }

    private fun calculateCumulative() {
        val n = tileCount
        val tiles = levelData.angleData
        if (n == 0) return

        for (i in 0 until n) {
            tileIsCW[i] = true
            tileBPMs[i] = levelData.settings.bpm
            tileExtraRotations[i] = 0.0
            tileStickToFloors[i] = levelData.settings.stickToFloors
        }

        // Precompute positions
        tilePositions[0] = Vector2.ZERO
        for (i in 0 until n - 1) {
            val rad = resolvedAngles[i] * PI / 180.0
            tilePositions[i + 1] = Vector2(
                tilePositions[i].x + cos(rad),
                tilePositions[i].y + sin(rad)
            )
        }

        // Add extra tile (append a segment after last)
        val lastPos = tilePositions[n - 1]
        val prevPos = if (n >= 2) tilePositions[n - 2] else lastPos
        val dx = lastPos.x - prevPos.x
        val dy = lastPos.y - prevPos.y
        val len = if (dx * dx + dy * dy > 1e-6) sqrt(dx * dx + dy * dy) else 1.0
        val angleRad = resolvedAngles[n - 1] * PI / 180.0
        // We don't add the actual extra tile to tilePositions, just use it for calculation

        var isCW = true
        var currentBPM = levelData.settings.bpm

        for (i in 0 until n - 1) {
            val events = eventsByFloor[i]
            if (events != null) {
                for (event in events) {
                    when (event.eventType) {
                        "Twirl" -> isCW = !isCW
                        "SetSpeed" -> {
                            val speedType = event.getString("speedType")
                            currentBPM = if (speedType == "Multiplier") {
                                currentBPM * (event.getDouble("bpmMultiplier", 1.0))
                            } else {
                                event.getDouble("beatsPerMinute", currentBPM)
                            }
                        }
                        "Pause" -> {
                            tileExtraRotations[i] = event.getDouble("duration", 0.0) / 2.0
                        }
                    }
                }
            }

            tileIsCW[i] = isCW
            tileBPMs[i] = currentBPM

            // Calculate start angle (direction to previous tile)
            val startAngle: Double = if (i == 0) {
                ((levelData.settings.rotation) + 180.0) * PI / 180.0
            } else {
                atan2(
                    tilePositions[i - 1].y - tilePositions[i].y,
                    tilePositions[i - 1].x - tilePositions[i].x
                )
            }
            tileStartAngle[i] = startAngle

            // Total angle for this segment
            val relAngleDeg = resolvedAngles.getOrElse(i) { 180.0 }
            var totalAngle = relAngleDeg * PI / 180.0
            if (isCW) totalAngle = -totalAngle

            if (isCW) totalAngle -= tileExtraRotations[i] * 2.0 * PI
            else totalAngle += tileExtraRotations[i] * 2.0 * PI

            tileTotalAngle[i] = totalAngle

            val rotationAmount = abs(totalAngle) / (2.0 * PI)
            val duration = (rotationAmount * 2.0) * (60.0 / currentBPM)
            tileDurations[i] = duration

            // End distance
            val ex = tilePositions[i + 1].x - tilePositions[i].x
            val ey = tilePositions[i + 1].y - tilePositions[i].y
            tileEndDist[i] = sqrt(ex * ex + ey * ey)
        }

        // Build tileStartTimes
        var totalTime = 0.0
        tileStartTimes[0] = 0.0
        for (i in 0 until n - 1) {
            totalTime += tileDurations[i]
            tileStartTimes[i + 1] = totalTime
        }

        // Handle last tile
        if (n > 0) {
            val lastIdx = n - 1
            val events = eventsByFloor[lastIdx]
            if (events != null) {
                for (event in events) {
                    when (event.eventType) {
                        "Twirl" -> isCW = !isCW
                        "SetSpeed" -> {
                            val speedType = event.getString("speedType")
                            currentBPM = if (speedType == "Multiplier") {
                                currentBPM * (event.getDouble("bpmMultiplier", 1.0))
                            } else {
                                event.getDouble("beatsPerMinute", currentBPM)
                            }
                        }
                        "Pause" -> {
                            tileExtraRotations[lastIdx] = event.getDouble("duration", 0.0) / 2.0
                        }
                    }
                }
            }
            tileIsCW[lastIdx] = isCW
            tileBPMs[lastIdx] = currentBPM
        }

        // Shift so tileStartTimes[1] == 0
        if (n > 1) {
            val shift = tileStartTimes[1]
            for (i in 0 until n) {
                tileStartTimes[i] -= shift
            }
        }
    }

    fun resolveAngles(): DoubleArray = resolvedAngles

    fun getTilePosition(index: Int): Vector2 {
        if (index < 0 || index >= tileCount) return Vector2.ZERO
        return tilePositions[index]
    }

    fun getCurrentTileIndex(elapsedTime: Double): Int {
        for (i in tileStartTimes.indices.reversed()) {
            if (elapsedTime >= tileStartTimes[i]) return i
        }
        return 0
    }

    fun getTileProgress(elapsedTime: Double, tileIndex: Int): Double {
        if (tileIndex < 0 || tileIndex >= tileCount - 1) return 0.0
        val start = tileStartTimes[tileIndex]
        val end = tileStartTimes[tileIndex + 1]
        val duration = end - start
        if (duration <= 0.0) return 0.0
        return ((elapsedTime - start) / duration).coerceIn(0.0, 1.0)
    }

    /** Calculate planet position using circular arc interpolation (ADOFAI physics) */
    fun calculatePlanetPosition(elapsedTime: Double): Vector2 {
        val tileIndex = getCurrentTileIndex(elapsedTime)
        if (tileIndex >= tileCount - 1) return tilePositions.last()
        if (tileIndex < 0) return tilePositions.first()

        val progress = getTileProgress(elapsedTime, tileIndex)
        val pivot = tilePositions[tileIndex]
        val totalAngle = tileTotalAngle[tileIndex]
        val startAng = tileStartAngle[tileIndex]
        val endDist = tileEndDist[tileIndex]

        val currentAngle = startAng + totalAngle * progress
        return Vector2(
            pivot.x + cos(currentAngle) * endDist,
            pivot.y + sin(currentAngle) * endDist
        )
    }
}
