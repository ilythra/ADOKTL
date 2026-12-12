package com.adoktl.play

import com.adoktl.level.LevelAction
import com.adoktl.level.LevelData
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Tile timeline / geometry. This is the Kotlin port of
 * `Player.calculateCumulativeRotations()` from adojas_re_ref, including
 * SetSpeed, Twirl, Pause, Hold, ScaleRadius and MultiPlanet bookkeeping.
 */
class Chart(val level: LevelData) {

    val segmentCount: Int = level.angleData.size

    /** ADOFAI charts always append 1 trailing destination tile after all angleData steps. */
    val count: Int = if (segmentCount > 0) segmentCount + 1 else 0

    val rawAngles: DoubleArray = DoubleArray(count) {
        if (it < segmentCount) level.angleData[it] else 0.0
    }

    /** Resolved path directions (`angleData` for steps 0..N-1; trailing tile inherits incoming exit). */
    val resolvedDirections: DoubleArray = DoubleArray(count).also { arr ->
        var prev = 0.0
        for (i in 0 until segmentCount) {
            val v = rawAngles[i]
            arr[i] = if (v == 999.0) prev + 180.0 else v
            prev = arr[i]
        }
        if (count > 1) arr[count - 1] = arr[count - 2]
    }

    /**
     * Per-floor Twirl flip bitmap (all Twirl events, matching the reference).
     * Must be initialized before [tileAngles].
     */
    val twirlFlip: BooleanArray = BooleanArray(count).also { arr ->
        for (action in level.actions) {
            if (action.eventType == "Twirl" && action.floor in arr.indices) {
                arr[action.floor] = !arr[action.floor]
            }
        }
    }

    /**
     * ADOFAI tile `angle` (relative turn), ported from adofai `parseAngle`.
     * Straight = 180, U-turn = 360, midspin = 0. This differs from the raw
     * `angleData` (absolute segment direction) and is what the reference uses
     * for `tileTotalAngle`, which fixes hairpin + midspin timing.
     */
    val tileAngles: DoubleArray = computeTileAngles()

    private fun computeTileAngles(): DoubleArray {
        val result = DoubleArray(count)
        var angleDir = 180.0
        var twirlCount = 0
        for (i in 0 until count) {
            if (twirlFlip[i]) twirlCount++
            val isTwirl = (twirlCount % 2) != 0
            if (i == 0) angleDir = 180.0
            val v = rawAngles[i]
            val offset = when (v) {
                555.0 -> 72.0
                666.0 -> -72.0
                777.0 -> 52.0
                888.0 -> -52.0
                else -> null
            }
            result[i] = when {
                offset != null -> {
                    val prevDir = norm(angleDir - 180.0)
                    val actualDir = norm(prevDir + offset)
                    val delta = norm(angleDir - actualDir)
                    val prev = if (!isTwirl) delta else norm(360.0 - delta)
                    angleDir = norm(actualDir + 180.0)
                    if (prev == 0.0) 360.0 else prev
                }
                v == 999.0 -> {
                    var minus = 1
                    while (i - minus >= 0 && rawAngles[i - minus] == 999.0) minus++
                    val real = if (i - minus >= 0) rawAngles[i - minus] else 0.0
                    angleDir = norm(real + (minus - 1) * 180.0)
                    0.0
                }
                else -> {
                    val delta = norm(angleDir - v)
                    val prev = if (!isTwirl) delta else norm(360.0 - delta)
                    angleDir = norm(v + 180.0)
                    if (prev == 0.0) 360.0 else prev
                }
            }
        }
        return result
    }

    private fun norm(v: Double): Double = ((v % 360.0) + 360.0) % 360.0

    val positionTrack = PositionTrack(level)

    val tileX: DoubleArray = positionTrack.posX
    val tileY: DoubleArray = positionTrack.posY

    val tileStartTimes = DoubleArray(count)
    val tileDurations = DoubleArray((count - 1).coerceAtLeast(0))
    val tileBPM = DoubleArray(count) { level.settings.bpm }
    val tileIsCW = BooleanArray(count) { true }
    val tileStartAngle = DoubleArray((count - 1).coerceAtLeast(0))
    val tileTotalAngle = DoubleArray((count - 1).coerceAtLeast(0))
    val tileExtraRotations = DoubleArray(count)
    val tileStickToFloors = BooleanArray(count) { level.settings.stickToFloors }
    val tileAuto = BooleanArray(count)
    val tilePlanetEase: Array<String> = Array(count) { level.settings.planetEase }
    val tilePlanetEaseParts: IntArray = IntArray(count) { level.settings.planetEaseParts.coerceAtLeast(1) }
    val tilePlanetEaseBehavior: Array<String> = Array(count) { level.settings.planetEasePartBehavior }

    val tileRadiusScale: DoubleArray
    val tileHoldLength: IntArray
    val tileHoldMultiplier: DoubleArray
    val tileHoldDistance: DoubleArray

    val tileNumPlanets = IntArray(count) { 2 }
    val tilePivotPlanetId = IntArray(count)
    val tilePivotPos = IntArray(count)
    val tilePlanetListRef = IntArray(count)
    val planetLists = ArrayList<IntArray>()

    /** Pause cosmetic snap offset; applied when progress enters the pause window. */
    val tilePauseOffset = DoubleArray(count)
    val tilePauseTweenDuration = DoubleArray(count)

    val totalRotation: Double
        get() {
            var sum = 0.0
            for (i in 0 until count - 1) sum += abs(tileTotalAngle[i]) / (2.0 * Math.PI)
            return sum
        }

    private val eventsByFloor: Map<Int, List<LevelAction>> =
        level.actions.filter { isEventActive(it.rawData) }.groupBy { it.floor }

    init {
        if (count > 0) {
            tileStickToFloors.indices.forEach { tileStickToFloors[it] = positionTrack.stickToFloors[it] }
            tileRadiusScale = buildRadiusScales()
            val holds = buildHolds()
            tileHoldLength = holds.first
            tileHoldMultiplier = holds.second
            tileHoldDistance = DoubleArray(count)
            buildPlanetEase()
            calculateCumulativeRotations()
            applyRadiusScaleOffsets()
        } else {
            tileRadiusScale = DoubleArray(0)
            tileHoldLength = IntArray(0)
            tileHoldMultiplier = DoubleArray(0)
            tileHoldDistance = DoubleArray(0)
        }
    }

    private fun buildRadiusScales(): DoubleArray {
        val events = level.actions
            .filter { it.eventType == "ScaleRadius" && isEventActive(it.rawData) }
            .sortedBy { it.floor }
        if (events.isEmpty()) return DoubleArray(0)
        val result = DoubleArray(count) { 1.0 }
        var current = 1.0
        var index = 0
        for (event in events) {
            val floor = event.floor.coerceAtLeast(0)
            while (index < count && index < floor) {
                result[index] = current
                index++
            }
            if (index < count) {
                current = (event.rawData["scale"] as? Number)?.toDouble()?.div(100.0) ?: 1.0
                result[index] = current
                index++
            }
        }
        while (index < count) {
            result[index] = current
            index++
        }
        return result
    }

    private fun buildHolds(): Pair<IntArray, DoubleArray> {
        val holds = level.actions.filter { it.eventType == "Hold" }
        if (holds.isEmpty()) return Pair(IntArray(0), DoubleArray(0))
        val length = IntArray(count) { -1 }
        val mult = DoubleArray(count) { 1.0 }
        for (event in holds) {
            val floor = event.floor.coerceAtLeast(0)
            if (floor >= count - 1) continue
            val duration = (event.rawData["duration"] as? Number)?.toInt() ?: -1
            length[floor] = if (duration >= 0) duration else -1
            (event.rawData["distanceMultiplier"] as? Number)?.let { mult[floor] = it.toDouble() / 100.0 }
        }
        return Pair(length, mult)
    }

    private fun calculateCumulativeRotations() {
        val n = count
        val hasMultiPlanet = level.actions.any { it.eventType == "MultiPlanet" && isEventActive(it.rawData) }
        val hasHolds = tileHoldLength.isNotEmpty()
        val radiusScaleActive = tileRadiusScale.isNotEmpty()

        var numPlanets = 2
        val planetIds = mutableListOf(0, 1)
        val planetPool = mutableListOf(2, 3, 4, 5, 6, 7)
        var chosenPos = 0
        var prevPivotPos = 0

        fun planetListRefOf(ids: List<Int>): Int {
            val arr = ids.toIntArray()
            val existing = planetLists.indexOfFirst { it.contentEquals(arr) }
            if (existing >= 0) return existing
            planetLists.add(arr)
            return planetLists.size - 1
        }

        fun applyMultiPlanetCount(requested: Int) {
            val req = requested.coerceIn(2, 8)
            if (req == numPlanets) return
            val moverId = planetIds[chosenPos]
            val refId = planetIds[prevPivotPos]
            if (req > numPlanets) {
                for (k in 1..(req - numPlanets)) {
                    if (planetPool.isEmpty()) break
                    val id = planetPool.removeAt(0)
                    planetIds.add(prevPivotPos + k - 1, id)
                }
            } else {
                val removeCount = numPlanets - req
                val positions = mutableListOf<Int>()
                var k = 1
                while (positions.size < removeCount && k <= numPlanets) {
                    val pos = (prevPivotPos - k + numPlanets) % numPlanets
                    if (planetIds[pos] != moverId) positions.add(pos)
                    k++
                }
                positions.sort()
                val removed = positions.map { planetIds[it] }
                for (i in positions.indices.reversed()) planetIds.removeAt(positions[i])
                for (id in removed) planetPool.add(0, id)
            }
            numPlanets = planetIds.size
            chosenPos = max(0, planetIds.indexOf(moverId))
            prevPivotPos = max(0, planetIds.indexOf(refId))
        }

        if (!hasMultiPlanet) {
            planetLists.add(intArrayOf(0, 1))
            for (i in 0 until n) {
                tileNumPlanets[i] = 2
                tilePivotPos[i] = i and 1
                tilePivotPlanetId[i] = i and 1
                tilePlanetListRef[i] = 0
            }
        }

        var currentBPM = level.settings.bpm.takeIf { it > 0 } ?: 100.0
        var isCW = true
        var autoPlayTiles = false
        tileStartTimes[0] = 0.0

        // Reference: only tiles with PositionTrack breaks (and radius/hold
        // charts) need atan2. Otherwise the incoming angle is the previous
        // tile's exact exit angle. This matters for hairpins (e.g. 350°) and
        // for the tile after a midspin.
        val positionBreakFloors = HashSet<Int>()
        for (action in level.actions) {
            if (action.eventType != "PositionTrack") continue
            positionBreakFloors.add(action.floor)
            positionBreakFloors.add(action.floor + 1)
        }
        val useLiveAngles = radiusScaleActive || hasHolds
        var prevExitAngle = 0.0

        for (i in 0 until n - 1) {
            // Twirl bitmap is applied before the tile's other events (reference).
            if (twirlFlip[i]) isCW = !isCW
            var extraRotation = 0.0
            eventsByFloor[i]?.forEach { action ->
                val event = action.rawData
                if (!isEventActive(event)) return@forEach
                when (event["eventType"] as? String) {
                    "SetSpeed" -> {
                        if (event["speedType"] == "Multiplier") {
                            currentBPM *= (event["bpmMultiplier"] as? Number)?.toDouble() ?: 1.0
                        } else {
                            currentBPM = (event["beatsPerMinute"] as? Number)?.toDouble() ?: currentBPM
                        }
                    }
                    "Pause" -> {
                        if (rawAngles[i] != 999.0) {
                            val rel = tileAngles[i]
                            val forcedTurnaround = abs(abs(rel) - 360.0) < 0.01
                            val duration = (event["duration"] as? Number)?.toDouble() ?: 0.0
                            val dur = if (forcedTurnaround) max(0.0, duration - 1.0) else duration
                            extraRotation += dur / 2.0
                        }
                    }
                    "AutoPlayTiles" -> autoPlayTiles = isEnabled(event["enabled"], false)
                    "MultiPlanet" -> {
                        applyMultiPlanetCount(parseMultiPlanetCount(event["planets"]))
                        if (i > 0 && rawAngles[i - 1] == 999.0) tileNumPlanets[i - 1] = numPlanets
                    }
                }
            }

            if (autoPlayTiles) tileAuto[i + 1] = true

            if (hasMultiPlanet || planetLists.isNotEmpty()) {
                tileNumPlanets[i] = numPlanets
                tilePivotPlanetId[i] = planetIds.getOrElse(chosenPos) { 0 }
                tilePlanetListRef[i] = planetListRefOf(planetIds)
                tilePivotPos[i] = chosenPos
                prevPivotPos = chosenPos
                chosenPos = if (numPlanets > 2 && rawAngles[i] == 999.0) {
                    (chosenPos - 1 + numPlanets) % numPlanets
                } else {
                    (chosenPos + 1) % numPlanets
                }
            }

            tileIsCW[i] = isCW
            tileBPM[i] = currentBPM

            val directionSign = if (isCW) -1 else 1
            val cdTicks = level.settings.countdownTicks.takeIf { it > 0 } ?: 4

            val pivotX = tileX[i]
            val pivotY = tileY[i]
            val startAngle = if (i == 0) {
                // Spin (cdTicks - 1) half-turns in directionSign to reach floor[0].entryangle (180° = -X).
                Math.PI - directionSign * (cdTicks - 1) * Math.PI
            } else if (useLiveAngles || positionBreakFloors.contains(i)) {
                atan2(tileY[i - 1] - pivotY, tileX[i - 1] - pivotX)
            } else {
                prevExitAngle
            }
            tileStartAngle[i] = startAngle

            val isMidspin = rawAngles[i] == 999.0
            var baseAngle: Double
            if (i == 0) {
                // scrLevelMaker.CalculateFloorAngleLengths: (cdTicks - 1)*π + GetAngleMoved(270°, exit, isCW).
                // GetAngleMoved(180° math, resolved[0], isCW) equals tileAngles[0] mod 360.
                val movedDeg = ((tileAngles[i] % 360.0) + 360.0) % 360.0
                baseAngle = ((cdTicks - 1) * 180.0 + movedDeg) * Math.PI / 180.0
            } else if (isMidspin) {
                baseAngle = 0.0
            } else {
                baseAngle = tileAngles[i] * Math.PI / 180.0
            }
            if (isCW) baseAngle = -baseAngle

            var sweepAngle = abs(baseAngle)
            if (i > 0 && !isMidspin && numPlanets > 2) {
                val inverse = Math.PI * (numPlanets - 2) / numPlanets
                val tau = 2 * Math.PI
                if (rawAngles[i - 1] != 999.0) {
                    sweepAngle = ((sweepAngle - inverse) % tau + tau) % tau
                }
                if (sweepAngle <= 1e-6 || sweepAngle >= tau - 1e-6) sweepAngle = tau
            }

            val holdLen = if (hasHolds && i > 0) tileHoldLength.getOrElse(i) { -1 } else -1
            if (holdLen >= 0 && i > 0) {
                val tau = 2 * Math.PI
                val nearZero = sweepAngle <= 1e-5 || abs(sweepAngle - tau) <= 1e-5
                tileHoldDistance[i] = if (nearZero) 0.0 else (holdLen * 2 + 1) * tileHoldMultiplier.getOrElse(i) { 1.0 }
            }
            if (holdLen > 0) sweepAngle += holdLen * 2 * Math.PI

            val totalAngle = directionSign * (sweepAngle + extraRotation * 2 * Math.PI)
            tileTotalAngle[i] = totalAngle
            prevExitAngle = startAngle + totalAngle + Math.PI

            val rotationAmount = (sweepAngle + extraRotation * 2 * Math.PI) / (2 * Math.PI)
            val duration = rotationAmount * 2 * (60.0 / currentBPM)
            tileDurations[i] = duration
            tileExtraRotations[i] = extraRotation
            tileStartTimes[i + 1] = tileStartTimes[i] + duration
        }

        // Last tile: process its events so icons / BPM are right.
        if (n > 0) {
            val last = n - 1
            if (twirlFlip[last]) isCW = !isCW
            var extra = 0.0
            eventsByFloor[last]?.forEach { action ->
                val event = action.rawData
                if (!isEventActive(event)) return@forEach
                when (event["eventType"] as? String) {
                    "SetSpeed" -> {
                        if (event["speedType"] == "Multiplier") {
                            currentBPM *= (event["bpmMultiplier"] as? Number)?.toDouble() ?: 1.0
                        } else {
                            currentBPM = (event["beatsPerMinute"] as? Number)?.toDouble() ?: currentBPM
                        }
                    }
                    "Pause" -> extra += ((event["duration"] as? Number)?.toDouble() ?: 0.0) / 2.0
                    "MultiPlanet" -> {
                        applyMultiPlanetCount(parseMultiPlanetCount(event["planets"]))
                        if (last > 0 && rawAngles[last - 1] == 999.0) tileNumPlanets[last - 1] = numPlanets
                    }
                }
            }
            tileIsCW[last] = isCW
            tileBPM[last] = currentBPM
            tileExtraRotations[last] = extra
            if (hasMultiPlanet || planetLists.isNotEmpty()) {
                tileNumPlanets[last] = numPlanets
                tilePivotPlanetId[last] = planetIds.getOrElse(chosenPos) { 0 }
                tilePlanetListRef[last] = planetListRefOf(planetIds)
                tilePivotPos[last] = chosenPos
            }
        }

        if (count > 1) applyPauseTweens()
    }

    private fun buildPlanetEase() {
        if (count == 0) return
        val byFloor = level.actions.filter { it.eventType == "SetPlanetRotation" }.groupBy { it.floor }
        var ease = level.settings.planetEase
        var parts = level.settings.planetEaseParts.coerceAtLeast(1)
        var behavior = level.settings.planetEasePartBehavior
        for (i in 0 until count) {
            byFloor[i]?.forEach { action ->
                val event = action.rawData
                (event["ease"] as? String)?.let { ease = it }
                (event["easeParts"] as? Number)?.let { parts = it.toInt().coerceAtLeast(1) }
                (event["easePartBehavior"] as? String)?.let { behavior = it }
            }
            tilePlanetEase[i] = ease
            tilePlanetEaseParts[i] = parts
            tilePlanetEaseBehavior[i] = behavior
        }
    }

    private fun applyRadiusScaleOffsets() {
        if (count < 2) return
        if (tileRadiusScale.isEmpty() && tileHoldLength.isEmpty()) return
        if (tileRadiusScale.isNotEmpty()) {
            var ox = 0.0
            var oy = 0.0
            for (i in 1 until count) {
                val r = tileRadiusScale.getOrElse(i) { 1.0 }
                if (r != 1.0) {
                    val theta = tileStartAngle.getOrElse(i) { 0.0 }
                    val off = 1.0 - r
                    ox += cos(theta) * off
                    oy += sin(theta) * off
                }
                tileX[i] += ox
                tileY[i] += oy
            }
        }
        if (tileHoldDistance.isNotEmpty()) {
            var hx = 0.0
            var hy = 0.0
            for (i in 1 until count) {
                val d = tileHoldDistance.getOrElse(i - 1) { 0.0 }
                if (d != 0.0) {
                    val ex = tileStartAngle.getOrElse(i - 1) { 0.0 } + tileTotalAngle.getOrElse(i - 1) { 0.0 }
                    hx += cos(ex) * d
                    hy += sin(ex) * d
                }
                tileX[i] += hx
                tileY[i] += hy
            }
        }
    }

    private fun applyPauseTweens() {
        // Port of reference buildPauseTweens(). The arc timing above already
        // contains the Pause extra rotation; this is the cosmetic angle snap
        // that keeps the planet aligned after the pause.
        val n = count
        if (n < 2) return
        val correction = IntArray(n) { -1 }
        for (action in level.actions) {
            if (action.eventType != "Pause" || !isEventActive(action.rawData)) continue
            val f = action.floor.coerceAtLeast(0)
            if (f >= n - 1 || rawAngles[f] == 999.0) continue
            when (val dir = action.rawData["angleCorrectionDir"]) {
                "Forward" -> correction[f] = 1
                "None" -> correction[f] = 0
                "Backward" -> correction[f] = -1
                is Number -> correction[f] = dir.toInt()
            }
        }

        val twoPi = Math.PI * 2
        fun mod2pi(x: Double): Double = ((x % twoPi) + twoPi) % twoPi
        val pitch = max(0.1, level.settings.pitch / 100.0)

        for (i in 0 until n - 1) {
            val eb = tileExtraRotations[i] * 2.0
            val act = correction[i]
            if (eb <= 0) continue
            val total = tileTotalAngle[i]
            val b = if (tileIsCW[i]) 1.0 else -1.0
            val entry = tileStartAngle[i]
            val baseAngle = total + b * eb * Math.PI
            val aLen = abs(baseAngle)
            val de = (Math.PI - aLen) * b
            val targetExit = entry + baseAngle
            val snap = targetExit + Math.PI * (eb + 1.0) * b - de
            val m2 = mod2pi(entry)
            val m6 = mod2pi(snap)
            val num7 = act * (m2 - m6) * b * if (m6 < m2) 1.0 else -1.0
            val delta = atan2(sin(snap - entry), cos(snap - entry))
            tilePauseOffset[i] = if (act == 0) delta else -num7
            tilePauseTweenDuration[i] = if (act == 0) 0.0 else 60.0 / (tileBPM[i] * pitch)
        }
    }

    private fun parseMultiPlanetCount(raw: Any?): Int {
        fun clamp(n: Int): Int = n.coerceIn(2, 8)
        if (raw is Number) return clamp(raw.toDouble().toInt())
        if (raw is String) {
            val text = raw.trim()
            val digits = Regex("^(\\d+)").find(text)
            if (digits != null) return clamp(digits.groupValues[1].toInt())
            val words = mapOf(
                "Two" to 2, "Three" to 3, "Four" to 4,
                "Five" to 5, "Six" to 6, "Seven" to 7, "Eight" to 8
            )
            val word = Regex("^([A-Za-z]+?)(?:Planets)?$").find(text)
            word?.groupValues?.getOrNull(1)?.let { w -> words[w]?.let { return clamp(it) } }
        }
        return 2
    }

    // ── Time helpers ────────────────────────────────────────────────────────

    /**
     * timeInLevel offset: elapsedTime -> tile timeline.
     * Official `scrConductor` keeps `floor[0].entryTime = 0` at `dspTimeSong + offset`
     * regardless of `separateCountdownTime` (which only delays music start by `cd0`),
     * so `timeInLevel = elapsed - offsetSec`.
     */
    fun timeOrigin(): Double = level.settings.offset / 1000.0

    fun tileIndexAt(timeInLevel: Double): Int {
        if (count == 0) return 0
        if (timeInLevel <= tileStartTimes[0]) return 0
        var lo = 0
        var hi = count - 1
        var idx = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (tileStartTimes[mid] <= timeInLevel) {
                idx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return idx
    }

    fun tileProgress(timeInLevel: Double, tile: Int): Double {
        if (tile < 0 || tile >= count - 1) return 0.0
        val duration = tileDurations[tile]
        return if (duration > 1e-9) (timeInLevel - tileStartTimes[tile]) / duration else 1.0
    }

    fun planetIdsAt(tile: Int): IntArray {
        if (planetLists.isEmpty()) return intArrayOf(0, 1)
        return planetLists.getOrElse(tilePlanetListRef.getOrElse(tile) { 0 }) { intArrayOf(0, 1) }
    }

    fun totalDuration(): Double = if (count > 0) tileStartTimes[count - 1] else 0.0
}
