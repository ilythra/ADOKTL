package com.adoktl.play

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class PlanetState(
    val id: Int,
    val x: Double,
    val y: Double,
    val moving: Boolean
)

/**
 * Pure time -> planet position function, ported from
 * `Player.updatePlanetsPosition()` / `computePositionsAtTime()`.
 */
class PlanetMotion(private val chart: Chart, private val timeline: TimelineManager? = null) {

    private var trailMaxSteps = 0
    private val trailBufById = arrayOfNulls<DoubleArray>(8)
    private val trailWrittenById = IntArray(8)
    private val stepPlanets = ArrayList<PlanetState>(8)

    fun compute(timeInLevel: Double, tileIndex: Int, out: MutableList<PlanetState>) {
        out.clear()
        val n = chart.count
        if (n == 0) return

        val tile = tileIndex.coerceIn(0, n - 1)

        if (tile >= n - 1) {
            val last = n - 1
            val pivotX = chart.tileX[last]
            val pivotY = chart.tileY[last]
            var startAngle = 0.0
            if (last > 0) {
                startAngle = atan2(chart.tileY[last - 1] - pivotY, chart.tileX[last - 1] - pivotX)
            }
            val extraTime = timeInLevel - chart.tileStartTimes[last]
            val bpm = chart.tileBPM.getOrElse(last) { 100.0 }
            val totalAngle = extraTime * (bpm / 60.0) * PI
            val angle = if (chart.tileIsCW[last]) startAngle - totalAngle else startAngle + totalAngle
            layout(last, pivotX, pivotY, angle, radiusAt(last), out)
            return
        }

        val start = chart.tileStartTimes[tile]
        val duration = chart.tileDurations.getOrElse(tile) { 0.0 }
        val rawProgress = if (duration > 1e-9) (timeInLevel - start) / duration else 1.0
        val stick = chart.tileStickToFloors.getOrElse(tile) { true }
        val basePivotX = chart.tileX[tile]
        val basePivotY = chart.tileY[tile]
        val pivot = if (stick) tilePos(tile, timeInLevel) else basePivotX to basePivotY
        val startAngle = if (tile > 0 && stick) {
            val prev = tilePos(tile - 1, timeInLevel)
            atan2(prev.second - pivot.second, prev.first - pivot.first)
        } else {
            chart.tileStartAngle.getOrElse(tile) { 0.0 }
        }
        val totalAngle = chart.tileTotalAngle.getOrElse(tile) { 0.0 }
        val easeName = chart.tilePlanetEase.getOrElse(tile) { planetEase }
        val parts = chart.tilePlanetEaseParts.getOrElse(tile) { planetEaseParts }
        val behavior = chart.tilePlanetEaseBehavior.getOrElse(tile) { planetEaseBehavior }
        val eased = if (rawProgress >= 0 && easeName != "Linear") {
            easedAngleProgress(rawProgress, easeName, parts, behavior)
        } else rawProgress
        var pauseOffset = 0.0
        val pOff = chart.tilePauseOffset.getOrElse(tile) { 0.0 }
        if (pOff != 0.0) {
            val pd = chart.tilePauseTweenDuration.getOrElse(tile) { 0.0 }
            val k = if (pd > 0) ((timeInLevel - start) / pd).coerceIn(0.0, 1.0) else 1.0
            pauseOffset = pOff * com.adoktl.math.EasingFunctions.get("OutSine")(k)
        }
        val angle = startAngle + totalAngle * eased + pauseOffset

        // Hold: the orbit centre slides from the tile centre toward
        // tail − rTail·dir(exit); the planet follows the hold band.
        var centerX = pivot.first
        var centerY = pivot.second
        val r0 = radiusAt(tile)
        val rTail = if (tile + 1 < n) radiusAt(tile + 1) else r0
        val hp = eased.coerceIn(0.0, 1.0)
        val orbitR = r0 + (rTail - r0) * hp
        val holdLen = chart.tileHoldLength.getOrElse(tile) { -1 }
        if (holdLen >= 0) {
            val tail = tilePos(tile + 1, timeInLevel)
            val exitDir = startAngle + totalAngle
            val endCX = tail.first - kotlin.math.cos(exitDir) * rTail
            val endCY = tail.second - kotlin.math.sin(exitDir) * rTail
            centerX = pivot.first + (endCX - pivot.first) * hp
            centerY = pivot.second + (endCY - pivot.second) * hp
        }

        layout(tile, centerX, centerY, angle, orbitR, out)
    }

    private fun tilePos(tile: Int, time: Double): Pair<Double, Double> {
        if (tile < 0 || tile >= chart.count) return chart.tileX.getOrElse(0) { 0.0 } to chart.tileY.getOrElse(0) { 0.0 }
        val animated = timeline?.samplePosition("tile:$tile", time)
        return animated ?: (chart.tileX.getOrElse(tile) { 0.0 } to chart.tileY.getOrElse(tile) { 0.0 })
    }

    private val planetEase = chart.level.settings.planetEase
    private val planetEaseParts = chart.level.settings.planetEaseParts.coerceAtLeast(1)
    private val planetEaseBehavior = chart.level.settings.planetEasePartBehavior

    private fun easedAngleProgress(p: Double, easeName: String, parts: Int, behavior: String): Double {
        if (parts <= 0 || easeName == "Linear" || p <= 0) return p
        val ease = com.adoktl.math.EasingFunctions.get(easeName)
        val x = p * parts
        val loops = kotlin.math.floor(kotlin.math.abs(x))
        val frac = x - loops
        val within = if (loops.toInt() % 2 != 0 && behavior != "Repeat") 1.0 - ease(1.0 - frac) else ease(frac)
        return (loops + within) / parts
    }

    private fun radiusAt(tile: Int): Double {
        val scale = chart.tileRadiusScale.getOrNull(tile) ?: 1.0
        return if (abs(scale) < 1e-6) 1e-6 else scale
    }

    private fun layout(
        tile: Int,
        pivotX: Double,
        pivotY: Double,
        movingAngle: Double,
        movingDist: Double,
        out: MutableList<PlanetState>
    ) {
        val ids = chart.planetIdsAt(tile)
        val n = ids.size
        val pivotPos = chart.tilePivotPos.getOrElse(tile) { 0 }.coerceIn(0, n - 1)
        val pivotId = ids[pivotPos]
        val moverId = ids[(pivotPos + 1) % n]

        out.add(PlanetState(pivotId, pivotX, pivotY, false))

        if (n <= 2) {
            out.add(
                PlanetState(
                    moverId,
                    pivotX + cos(movingAngle) * movingDist,
                    pivotY + sin(movingAngle) * movingDist,
                    true
                )
            )
            return
        }

        val dirSign = if (chart.tileIsCW.getOrElse(tile) { true }) -1.0 else 1.0
        val inverse = PI * (n - 2) / n
        val num = movingAngle + multiPlanetAngleOffset(tile, n)

        out.add(
            PlanetState(
                moverId,
                pivotX + cos(num) * movingDist,
                pivotY + sin(num) * movingDist,
                true
            )
        )

        val radius = movingDist / (2.0 * sin(PI / n))
        val centerAngle = num - dirSign * inverse / 2.0
        val cx = pivotX + cos(centerAngle) * radius
        val cy = pivotY + sin(centerAngle) * radius

        for (j in 1..(n - 2)) {
            val id = ids[(pivotPos + 1 + j) % n]
            val i = j + 1
            val angle = centerAngle + dirSign * 2.0 * PI * (-i - n / 2.0) / n
            out.add(PlanetState(id, cx + cos(angle) * radius, cy + sin(angle) * radius, false))
        }
    }

    private fun multiPlanetAngleOffset(tile: Int, n: Int): Double {
        if (n <= 2) return 0.0
        var offset = (if (chart.tileIsCW.getOrElse(tile) { true }) -1.0 else 1.0) * (PI * (n - 2) / n)
        if (tile > 0 && chart.rawAngles.getOrElse(tile - 1) { 0.0 } == 999.0) {
            val prevN = chart.planetIdsAt(tile - 1).size
            if (prevN > 2) {
                offset -= (if (chart.tileIsCW.getOrElse(tile - 1) { true }) -1.0 else 1.0) * (PI * (prevN - 2) / prevN)
            }
        }
        return offset
    }

    fun sampleTrails(
        timeInLevel: Double,
        activeIds: List<Int>,
        currentBpm: Double,
        mode: String = "bpm",
        out: MutableMap<Int, DoubleArray>,
        duration: Double = 0.74
    ): Boolean {
        if (chart.count < 2 || activeIds.isEmpty()) return false
        val sampleRate = if (mode == "bpm") {
            (if (currentBpm > 0.0) currentBpm else 100.0).coerceIn(100.0, 666.0)
        } else {
            100.0
        }
        val startTime = timeInLevel - duration
        val maxSteps = kotlin.math.ceil(duration * sampleRate).toInt() + 3
        if (trailMaxSteps < maxSteps) {
            trailMaxSteps = maxSteps
            for (i in trailBufById.indices) trailBufById[i] = null
        }
        for (id in activeIds) {
            if (id !in trailBufById.indices) continue
            val existing = trailBufById[id]
            if (existing == null || existing.size < maxSteps * 2) {
                trailBufById[id] = DoubleArray(maxSteps * 2)
            }
        }
        trailWrittenById.fill(0)

        fun writeSampleAt(t: Double, idx: Int) {
            compute(t, idx, stepPlanets)
            for (i in stepPlanets.indices) {
                val p = stepPlanets[i]
                val buf = trailBufById.getOrNull(p.id) ?: continue
                val w = trailWrittenById[p.id]
                if (w >= buf.size / 2) continue
                buf[w * 2] = p.x
                buf[w * 2 + 1] = p.y
                trailWrittenById[p.id] = w + 1
            }
        }

        var tileIdx = chart.tileIndexAt(startTime)
        for (s in 0 until maxSteps - 1) {
            val t = startTime + s.toDouble() / sampleRate
            if (t >= timeInLevel) break
            while (tileIdx + 1 < chart.count && t >= chart.tileStartTimes[tileIdx + 1]) tileIdx++
            writeSampleAt(t, tileIdx)
        }
        writeSampleAt(timeInLevel, chart.tileIndexAt(timeInLevel))

        var anyWritten = false
        for (id in activeIds) {
            if (id !in trailBufById.indices) continue
            val buf = trailBufById[id] ?: continue
            val w = trailWrittenById[id]
            if (w >= 2) {
                out[id] = buf.copyOf(w * 2)
                anyWritten = true
            }
        }
        return anyWritten
    }

    fun trail(timeInLevel: Double, tileIndex: Int, planetId: Int, duration: Double = 0.74, sampleRate: Int = 100): DoubleArray {
        val samples = (duration * sampleRate).toInt().coerceAtLeast(2)
        val result = DoubleArray(samples * 2)
        var write = 0
        val list = ArrayList<PlanetState>(8)
        val startTime = timeInLevel - duration
        var idx = chart.tileIndexAt(startTime)
        for (s in 0 until samples) {
            val t = if (s == samples - 1) timeInLevel else startTime + (duration * s / (samples - 1))
            while (idx + 1 < chart.count && t >= chart.tileStartTimes[idx + 1]) idx++
            compute(t, idx, list)
            val p = list.firstOrNull { it.id == planetId }
            if (p != null) {
                result[write++] = p.x
                result[write++] = p.y
            }
        }
        if (write == 0) return DoubleArray(0)
        return result.copyOf(write)
    }
}
