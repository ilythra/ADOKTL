package com.adoktl.play

import com.adoktl.level.LevelData
import kotlin.math.PI
import kotlin.math.abs

/**
 * Resolves floor icons per tile matching ADOFAI/ADOUAC rules.
 * 1-based icon indices in `iconAtlas`:
 * 1 End/Portal, 2 Rabbit (Speed+), 3 Snail (Speed-), 4 DoubleSnail,
 * 5 TwirlB1, 6 TwirlB-1, 7 TwirlR1, 8 TwirlR-1,
 * 9 HoldShort, 10 HoldLong, 11 ReleaseShort, 12 ReleaseLong,
 * 13 Planets2, 14 Planets3Less, 15 Planets3More,
 * 16 DoubleRabbit, 17 Checkpoint,
 * 18..21 Speed beat-2 frames (Rabbit, DoubleRabbit, Snail, DoubleSnail),
 * 22..25 Gray passed/inactive Speed frames (Rabbit, DoubleRabbit, Snail, DoubleSnail).
 */
object FloorIconResolver {

    data class FloorIcon(
        val type: Int,
        val angleRad: Double,
        val scale: Float,
        val outline: Boolean = false
    )

    fun resolve(level: LevelData, chart: Chart): Array<FloorIcon> {
        val n = chart.count
        val result = Array(n) { FloorIcon(0, 0.0, 1f, false) }
        val orderByFloor = HashMap<Int, MutableList<String>>()
        val twirlCount = IntArray(n)
        val checkpointFloors = BooleanArray(n)
        val custom = HashMap<Int, Map<String, Any?>>()
        val hideEvents = HashMap<Int, Boolean>()
        val colorTrackOutlines = HashMap<Int, MutableList<Pair<Boolean, Boolean>>>()

        for (action in level.actions) {
            val floor = action.floor
            if (floor !in 0 until n) continue
            val type = action.eventType
            if (type == "Twirl" || type == "SetSpeed" || type == "Hold" || type == "MultiPlanet" || type == "Checkpoint") {
                orderByFloor.getOrPut(floor) { ArrayList() }.add(type)
            }
            if (type == "Twirl") twirlCount[floor]++
            if (type == "Checkpoint" && isEventActive(action.rawData)) checkpointFloors[floor] = true
            if (type == "SetFloorIcon" && isEventActive(action.rawData)) {
                custom[floor] = action.rawData
            }
            if (type == "Hide" && isEventActive(action.rawData) && action.rawData.containsKey("hideTileIcon")) {
                hideEvents[floor] = isEnabled(action.rawData["hideTileIcon"], false)
            }
            if (type == "ColorTrack" && isEventActive(action.rawData) && action.rawData.containsKey("floorIconOutlines")) {
                val out = isEnabled(action.rawData["floorIconOutlines"], level.settings.floorIconOutlines)
                val justThis = isEnabled(action.rawData["justThisTile"], false)
                colorTrackOutlines.getOrPut(floor) { ArrayList() }.add(out to justThis)
            }
        }

        var hideIcons = false
        var persistentOutline = level.settings.floorIconOutlines

        for (i in 0 until n) {
            hideEvents[i]?.let { hideIcons = it }
            var tileOutline = persistentOutline
            colorTrackOutlines[i]?.forEach { (out, justThis) ->
                tileOutline = out
                if (!justThis) persistentOutline = out
            }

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
                // Priority 2 (SetSpeed / Twirl / Hold / MultiPlanet) beats priority 1 (Checkpoint).
                var picked = false
                var pickedCheckpoint = false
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
                                val speedIcon = setSpeedIcon(ratio)
                                if (speedIcon != 0) {
                                    type = speedIcon
                                    picked = true
                                }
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
                            "Checkpoint" -> {
                                if (checkpointFloors[i] && !pickedCheckpoint) {
                                    type = 17
                                    pickedCheckpoint = true
                                }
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
                if (!picked && !pickedCheckpoint && i > 0) {
                    val prevHold = chart.tileHoldLength.getOrElse(i - 1) { -1 }
                    if (prevHold >= 0) {
                        type = if (prevHold == 0) 11 else 12
                        picked = true
                    }
                }
                if (i == n - 1) type = 1
            }

            if (hideIcons) {
                result[i] = FloorIcon(0, 0.0, 1f, false)
                continue
            }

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
                isSwirl || type in 5..8 -> {
                    val dirRad = chart.resolvedDirections.getOrElse(i) { 0.0 } * PI / 180.0
                    if (chart.tileIsCW.getOrElse(i) { true }) dirRad - PI / 3.0
                    else dirRad + PI + PI / 6.0
                }
                else -> 0.0
            }
            val scale = scaleForType(type)
            result[i] = FloorIcon(type, angle, scale, tileOutline && type != 1)
        }
        return result
    }

    fun scaleForType(type: Int): Float = when (type) {
        2, 3, 4, 16, in 18..25 -> 1.0f
        in 5..8 -> 256f / 340f
        17 -> 88f / 100f
        in 9..15 -> 150f / 170f
        1 -> 256f / 290f
        else -> 1.0f
    }

    fun isSpeedIcon(type: Int): Boolean = type == 2 || type == 3 || type == 4 || type == 16

    fun toSpeedBeat2(type: Int): Int = when (type) {
        2 -> 18
        16 -> 19
        3 -> 20
        4 -> 21
        else -> type
    }

    fun toGraySpeedIcon(type: Int): Int = when (type) {
        2 -> 22
        16 -> 23
        3 -> 24
        4 -> 25
        else -> type
    }

    private fun twirlIcon(tileAngle: Double, dir: Int): Int {
        val red = tileAngle < 180.0
        return if (red) {
            if (dir >= 0) 7 else 8
        } else {
            if (dir >= 0) 5 else 6
        }
    }

    private fun setSpeedIcon(ratio: Double): Int {
        val change = ratio - 1.0
        val size = abs(change)
        if (size <= 0.05) return 0
        return if (change > 0.0) {
            if (size < 1.05) 2 else 16
        } else {
            if (1.0 - size > 0.45) 3 else 4
        }
    }

    private fun customIconType(icon: String?, chart: Chart, index: Int): Int {
        return when (icon) {
            "Swirl" -> twirlIcon(chart.tileAngles.getOrElse(index) { 180.0 }, if (chart.tileIsCW.getOrElse(index) { true }) 1 else -1)
            "Rabbit", "AnimatedRabbit" -> 2
            "DoubleRabbit", "AnimatedDoubleRabbit" -> 16
            "Snail", "AnimatedSnail" -> 3
            "DoubleSnail", "AnimatedDoubleSnail" -> 4
            "Checkpoint" -> 17
            "Portal" -> 1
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
