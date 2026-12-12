package com.adoktl.play

import com.adoktl.level.LevelData
import kotlin.math.PI

/**
 * Port of the Player.getOrCreateTileMesh() floor-icon selection.
 * Icon indices match the ADOJAS icon atlas (1-based):
 * 1 End, 2 Speed+, 3 Speed-, 4 DoubleSnail,
 * 5 TwirlB1, 6 TwirlB-1, 7 TwirlR1, 8 TwirlR-1,
 * 9 HoldShort, 10 HoldLong, 11 ReleaseShort, 12 ReleaseLong,
 * 13 Planets2, 14 Planets3A, 15 Planets3B.
 */
object FloorIconResolver {

    data class FloorIcon(val type: Int, val angleRad: Double, val scale: Float)

    fun resolve(level: LevelData, chart: Chart): Array<FloorIcon> {
        val n = chart.count
        val result = Array(n) { FloorIcon(0, 0.0, 1f) }
        val orderByFloor = HashMap<Int, MutableList<String>>()
        val twirlCount = IntArray(n)
        val custom = HashMap<Int, Map<String, Any?>>()
        for (action in level.actions) {
            val floor = action.floor
            if (floor !in 0 until n) continue
            val type = action.eventType
            if (type == "Twirl" || type == "SetSpeed" || type == "Hold" || type == "MultiPlanet") {
                orderByFloor.getOrPut(floor) { ArrayList() }.add(type)
            }
            if (type == "Twirl") twirlCount[floor]++
            if (type == "SetFloorIcon" && isEventActive(action.rawData)) {
                custom[floor] = action.rawData
            }
        }

        for (i in 0 until n) {
            var type = 0
            var isSwirl = false
            var customAngleDeg: Double? = null
            val customEvent = custom[i]
            if (customEvent != null) {
                val mapped = customIconType(customEvent["icon"] as? String, chart, i)
                type = mapped
                isSwirl = customEvent["icon"] == "Swirl"
                customAngleDeg = (customEvent["trackIconAngle"] as? Number)?.toDouble()
            } else {
                var picked = false
                val order = orderByFloor[i]
                if (order != null) {
                    for (eventType in order) {
                        when (eventType) {
                            "Twirl" -> {
                                if (twirlCount[i] == 0) continue
                                type = twirlIcon(chart.tileAngles[i], if (chart.tileIsCW[i]) 1 else -1)
                                isSwirl = true
                                picked = true
                            }
                            "SetSpeed" -> {
                                val current = chart.tileBPM.getOrElse(i) { 100.0 }
                                val prev = if (i > 0) chart.tileBPM.getOrElse(i - 1) { level.settings.bpm }
                                else level.settings.bpm
                                val ratio = if (prev > 1e-9) current / prev else 1.0
                                if (ratio > 1.05 || ratio < 0.95) type = setSpeedIcon(ratio)
                                picked = true
                            }
                            "Hold" -> {
                                val hl = chart.tileHoldLength.getOrElse(i) { -1 }
                                type = if (hl == 0) 9 else 10
                                picked = true
                            }
                            "MultiPlanet" -> {
                                val oldN = if (i > 0) chart.tileNumPlanets.getOrElse(i - 1) { 2 } else 1
                                val newN = chart.tileNumPlanets.getOrElse(i) { 2 }
                                type = when {
                                    newN == 2 -> 13
                                    newN > oldN -> 15
                                    else -> 14
                                }
                                picked = true
                            }
                        }
                        if (picked) break
                    }
                }
                if (!picked && twirlCount[i] > 0) {
                    type = twirlIcon(chart.tileAngles[i], if (chart.tileIsCW[i]) 1 else -1)
                    isSwirl = true
                    picked = true
                }
                if (!picked && i > 0) {
                    val prevHold = chart.tileHoldLength.getOrElse(i - 1) { -1 }
                    if (prevHold >= 0) {
                        type = if (prevHold == 0) 11 else 12
                        picked = true
                    }
                }
                if (!picked && i == n - 1) type = 1
            }

            val dlc = type >= 9
            val angle = when {
                customAngleDeg != null -> customAngleDeg * PI / 180.0
                type == 9 || type == 10 -> {
                    val hasNext = i + 1 < chart.count
                    val dx = if (hasNext) chart.tileX[i + 1] - chart.tileX[i] else 0.0
                    val dy = if (hasNext) chart.tileY[i + 1] - chart.tileY[i] else 0.0
                    when {
                        kotlin.math.hypot(dx, dy) > 1e-4 -> kotlin.math.atan2(dy, dx)
                        i < chart.tileStartAngle.size && i < chart.tileTotalAngle.size ->
                            chart.tileStartAngle[i] + chart.tileTotalAngle[i]
                        else -> chart.resolvedDirections.getOrElse(i) { 0.0 } * PI / 180.0
                    }
                }
                dlc -> 0.0
                isSwirl || type in 5..8 -> {
                    val dirRad = chart.resolvedDirections.getOrElse(i) { 0.0 } * PI / 180.0
                    if (chart.tileIsCW.getOrElse(i) { true }) dirRad - PI / 3.0
                    else dirRad + PI + PI / 6.0
                }
                else -> 0.0
            }
            result[i] = FloorIcon(type, angle, if (dlc) 1.5f else 1f)
        }
        return result
    }

    private fun twirlIcon(tileAngle: Double, dir: Int): Int {
        val red = tileAngle < 180.0
        return if (red) {
            if (dir >= 0) 7 else 8
        } else {
            if (dir >= 0) 5 else 6
        }
    }

    private fun setSpeedIcon(ratio: Double): Int = when {
        ratio > 1.05 -> 2
        ratio <= 0.5 -> 4
        else -> 3
    }

    private fun customIconType(icon: String?, chart: Chart, index: Int): Int {
        return when (icon) {
            "Swirl" -> twirlIcon(chart.tileAngles.getOrElse(index) { 180.0 }, if (chart.tileIsCW.getOrElse(index) { true }) 1 else -1)
            "Rabbit", "DoubleRabbit" -> 2
            "Snail" -> 3
            "DoubleSnail" -> 4
            "Checkpoint", "Portal" -> 1
            "HoldArrowShort" -> 9
            "HoldArrowLong" -> 10
            "HoldReleaseShort" -> 11
            "HoldReleaseLong" -> 12
            "MultiPlanetTwo" -> 13
            "MultiPlanetThreeMore" -> 15
            "MultiPlanetThreeLess" -> 14
            else -> 0
        }
    }
}
