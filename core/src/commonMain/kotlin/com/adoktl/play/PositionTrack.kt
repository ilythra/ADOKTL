package com.adoktl.play

import com.adoktl.level.LevelData
import com.adoktl.level.LevelAction
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * PositionTrack result arrays. All state persists across tiles exactly like
 * ADOFAI: non-`justThisTile` events apply from their floor to the end of the
 * chart (until overwritten), `justThisTile` only touches one floor.
 */
class PositionTrack(private val level: LevelData) {

    private val eventsByFloor: Map<Int, List<LevelAction>> =
        level.actions.filter { it.eventType == "PositionTrack" && isEventActive(it.rawData) }
            .groupBy { it.floor }

    val segCount: Int = level.angleData.size
    val tileCount: Int = if (segCount > 0) segCount + 1 else 0

    val posX = DoubleArray(tileCount)
    val posY = DoubleArray(tileCount)
    val rotation = DoubleArray(tileCount)
    val scale = DoubleArray(tileCount) { 1.0 }
    val opacity = DoubleArray(tileCount) { 1.0 }
    val stickToFloors = BooleanArray(tileCount) { level.settings.stickToFloors }

    val hasEvents: Boolean get() = eventsByFloor.isNotEmpty()
    val hasStickOverrides: Boolean by lazy {
        eventsByFloor.values.any { list -> list.any { it.rawData.containsKey("stickToFloors") } }
    }

    init {
        compute()
    }

    private fun compute() {
        if (tileCount == 0) return

        val baseX = DoubleArray(tileCount)
        val baseY = DoubleArray(tileCount)
        var px = 0.0
        var py = 0.0
        var angle = 0.0
        for (i in 0 until tileCount) {
            baseX[i] = px
            baseY[i] = py
            if (i >= segCount) continue
            val raw = level.angleData[i]
            angle = when {
                raw == 999.0 -> angle + 180.0
                else -> raw
            }
            val rad = angle * PI / 180.0
            px += cos(rad)
            py += sin(rad)
        }

        if (eventsByFloor.isEmpty()) {
            baseX.copyInto(posX)
            baseY.copyInto(posY)
            return
        }

        // General path. Fenwick tree over floors for forward-persistent offsets;
        // `pointDX/DY` are per-floor one-shot offsets.
        val bitX = DoubleArray(tileCount + 1)
        val bitY = DoubleArray(tileCount + 1)
        val pointDX = DoubleArray(tileCount)
        val pointDY = DoubleArray(tileCount)

        fun bitAdd(bit: DoubleArray, index: Int, value: Double) {
            var i = index + 1
            while (i <= tileCount) {
                bit[i] += value
                i += i and -i
            }
        }

        fun bitQuery(bit: DoubleArray, index: Int): Double {
            var sum = 0.0
            var i = index + 1
            while (i > 0) {
                sum += bit[i]
                i -= i and -i
            }
            return sum
        }

        var curRotation = 0.0
        var curScale = 1.0
        var curOpacity = 1.0
        var curStick = level.settings.stickToFloors

        for (floor in 0 until tileCount) {
            val events = eventsByFloor[floor]
            var tileRotation = Double.NaN
            var tileScale = Double.NaN
            var tileOpacity = Double.NaN
            var tileStick: Boolean? = null

            if (events != null) {
                for (action in events) {
                    val event = action.rawData
                    if (!isEventActive(event)) continue
                    if (isEnabled(event["editorOnly"], false)) continue

                    if (isFieldEnabled(event, "positionOffset")) {
                        var changeX = 0.0
                        var changeY = 0.0
                        val offset = event["positionOffset"] as? List<*>
                        if (offset != null) {
                            changeX += ((offset.getOrNull(0) as? Number)?.toDouble() ?: 0.0)
                            changeY += ((offset.getOrNull(1) as? Number)?.toDouble() ?: 0.0)
                        }

                        val relativeTo = event["relativeTo"] as? List<*>
                        val target = if (relativeTo != null) idFromTile(relativeTo, floor) else floor
                        if (target != floor && target in 0 until tileCount) {
                            val targetX = baseX[target] + bitQuery(bitX, target) + pointDX[target]
                            val targetY = baseY[target] + bitQuery(bitY, target) + pointDY[target]
                            changeX += targetX - (baseX[floor] + bitQuery(bitX, floor) + pointDX[floor])
                            changeY += targetY - (baseY[floor] + bitQuery(bitY, floor) + pointDY[floor])
                        }

                        if (isEnabled(event["justThisTile"], false)) {
                            pointDX[floor] += changeX
                            pointDY[floor] += changeY
                        } else {
                            bitAdd(bitX, floor, changeX)
                            bitAdd(bitY, floor, changeY)
                        }
                    }

                    if (event["rotation"] is Number && isFieldEnabled(event, "rotation")) {
                        tileRotation = (event["rotation"] as Number).toDouble()
                        if (!isEnabled(event["justThisTile"], false)) curRotation = tileRotation
                    }
                    if (event["scale"] is Number && isFieldEnabled(event, "scale")) {
                        tileScale = (event["scale"] as Number).toDouble() / 100.0
                        if (!isEnabled(event["justThisTile"], false)) curScale = tileScale
                    }
                    if (event["opacity"] is Number && isFieldEnabled(event, "opacity")) {
                        tileOpacity = (event["opacity"] as Number).toDouble() / 100.0
                        if (!isEnabled(event["justThisTile"], false)) curOpacity = tileOpacity
                    }
                    if (event.containsKey("stickToFloors") && isFieldEnabled(event, "stickToFloors")) {
                        val s = parseStick(event["stickToFloors"])
                        tileStick = s
                        if (!isEnabled(event["justThisTile"], false)) curStick = s
                    }
                }
            }

            posX[floor] = baseX[floor] + bitQuery(bitX, floor) + pointDX[floor]
            posY[floor] = baseY[floor] + bitQuery(bitY, floor) + pointDY[floor]
            rotation[floor] = if (!tileRotation.isNaN()) tileRotation else curRotation
            scale[floor] = if (!tileScale.isNaN()) tileScale else curScale
            opacity[floor] = if (!tileOpacity.isNaN()) tileOpacity else curOpacity
            stickToFloors[floor] = tileStick ?: curStick
        }
    }

    private fun parseStick(value: Any?): Boolean = when (value) {
        is Boolean -> value
        is String -> value.equals("Enabled", ignoreCase = true)
        is Number -> value.toDouble() != 0.0
        else -> level.settings.stickToFloors
    }

    private fun idFromTile(relativeTo: List<*>, thisTile: Int): Int {
        val offset = (relativeTo.getOrNull(0) as? Number)?.toInt() ?: 0
        val type = when (val t = relativeTo.getOrNull(1)) {
            is String -> t
            is Number -> t.toInt().toString()
            else -> "ThisTile"
        }
        val result = when (type) {
            "Start", "1" -> offset
            "End", "2" -> tileCount - 1 + offset
            else -> thisTile + offset
        }
        return result.coerceIn(0, (tileCount - 1).coerceAtLeast(0))
    }
}
