package com.adoktl.play

import com.adoktl.level.LevelAction
import com.adoktl.math.EasingFunctions
import kotlin.math.floor

/**
 * One resolved execution instance of a chart action after expanding `RepeatEvents`.
 * Reused across track motion, decorations, screen effects, and filters.
 */
data class ExpandedEventInstance(
    val eventType: String,
    val event: Map<String, Any?>,
    val floor: Int,
    val angleOffset: Double,
    val rawStartTime: Double,
    val secPerBeat: Double,
    val fileOrder: Int
)

object EventInstances {

    private val SOLO_TYPES = setOf(
        "SetSpeed", "Twirl", "Checkpoint", "SetHitsound", "Hold", "Pause",
        "AutoPlayTiles", "ScaleMargin", "ScaleRadius", "Multitap", "FreeRoam",
        "SetPlanetRotation", "MultiPlanet", "Hide", "SetHoldSound", "SetFloorIcon",
        "ChangeTrack", "ColorTrack", "AnimateTrack", "KillPlayer",
        "SetConditionalEvents", "TileDimensions", "Bookmark"
    )

    private data class RepeatRule(
        val repetitions: Int,
        val interval: Double, // > 0 means Beat mode; <= 0 means Floor mode
        val executeOnCurrentFloor: Boolean,
        val gapLength: Int
    )

    fun expand(
        actions: List<LevelAction>,
        chart: Chart,
        pitch: Double = 1.0,
        predicate: (LevelAction) -> Boolean
    ): List<ExpandedEventInstance> {
        val count = chart.count
        if (count == 0) return emptyList()

        val repeatTable = HashMap<Int, HashMap<String, RepeatRule>>()
        for (action in actions) {
            if (action.eventType != "RepeatEvents" || !isEventActive(action.rawData)) continue
            val ev = action.rawData
            val repeatType = ev["repeatType"]
            val isBeat = when (repeatType) {
                is String -> repeatType == "Beat"
                is Number -> repeatType.toInt() == 0
                else -> true
            }
            val reps = if (isBeat) {
                (ev["repetitions"] as? Number)?.toInt() ?: 0
            } else {
                (ev["floorCount"] as? Number)?.toInt() ?: 0
            }
            val interval = if (isBeat) (ev["interval"] as? Number)?.toDouble() ?: 1.0 else -1.0
            val executeOnCurrent = isEnabled(ev["executeOnCurrentFloor"], false)
            val gap = (ev["gapLength"] as? Number)?.toInt() ?: 1
            val tags = (ev["tag"] as? String)?.split(' ')?.filter { it.isNotBlank() } ?: emptyList()
            val sub = repeatTable.getOrPut(action.floor) { HashMap() }
            val rule = RepeatRule(reps, interval, executeOnCurrent, gap)
            for (tag in tags) sub[tag] = rule
        }

        val entryBeats = if (repeatTable.isNotEmpty()) computeEntryBeats(chart, pitch.coerceAtLeast(0.1)) else DoubleArray(0)
        val result = ArrayList<ExpandedEventInstance>()
        var order = 0

        for (action in actions) {
            if (!predicate(action)) continue
            val ev = action.rawData
            if (!isEventActive(ev)) continue
            val baseFloor = action.floor
            if (baseFloor < 0 || baseFloor >= count) continue

            var rule: RepeatRule? = null
            val repeatSub = repeatTable[baseFloor]
            if (repeatSub != null) {
                val tags = (ev["eventTag"] as? String)?.split(' ')?.filter { it.isNotBlank() } ?: emptyList()
                for (tag in tags) {
                    val found = repeatSub[tag]
                    if (found != null) {
                        rule = found
                        break
                    }
                }
            }

            val baseAo = (ev["angleOffset"] as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: 0.0
            if (rule == null) {
                val bpm = chart.tileBPM.getOrElse(baseFloor) { 100.0 }.takeIf { it.isFinite() && it > 0.0 } ?: 100.0
                val beat = (60.0 / bpm) / pitch.coerceAtLeast(0.1)
                val t0 = chart.tileStartTimes.getOrElse(baseFloor) { 0.0 }.takeIf { it.isFinite() } ?: 0.0
                result.add(
                    ExpandedEventInstance(
                        eventType = action.eventType,
                        event = ev,
                        floor = baseFloor,
                        angleOffset = baseAo,
                        rawStartTime = t0 + (baseAo / 180.0) * beat,
                        secPerBeat = beat,
                        fileOrder = order++
                    )
                )
                continue
            }

            val isBeat = rule.interval > 0.0
            val gap = rule.gapLength.coerceAtLeast(1)
            for (rep in 0..rule.repetitions) {
                val targetFloor = if (isBeat) baseFloor else baseFloor + rep * gap
                if (targetFloor < 0 || targetFloor >= count) break
                val floor: Int
                val extraAo: Double
                when {
                    isBeat -> {
                        floor = baseFloor
                        extraAo = rule.interval * rep * 180.0
                    }
                    rule.executeOnCurrentFloor -> {
                        floor = targetFloor
                        extraAo = 0.0
                    }
                    else -> {
                        floor = baseFloor
                        val ebTarget = entryBeats.getOrElse(targetFloor) { 0.0 }
                        val ebBase = entryBeats.getOrElse(baseFloor) { 0.0 }
                        extraAo = (ebTarget - ebBase) * 180.0
                    }
                }
                val ao = if ((baseAo + extraAo).isFinite()) baseAo + extraAo else 0.0
                val bpm = chart.tileBPM.getOrElse(floor) { 100.0 }.takeIf { it.isFinite() && it > 0.0 } ?: 100.0
                val beat = (60.0 / bpm) / pitch.coerceAtLeast(0.1)
                val t0 = chart.tileStartTimes.getOrElse(floor) { 0.0 }.takeIf { it.isFinite() } ?: 0.0
                result.add(
                    ExpandedEventInstance(
                        eventType = action.eventType,
                        event = ev,
                        floor = floor,
                        angleOffset = ao,
                        rawStartTime = t0 + (ao / 180.0) * beat,
                        secPerBeat = beat,
                        fileOrder = order++
                    )
                )
                if (action.eventType in SOLO_TYPES) break
            }
        }
        return result
    }

    private fun computeEntryBeats(chart: Chart, pitch: Double): DoubleArray {
        val n = chart.count
        val eb = DoubleArray(n)
        if (n <= 1) return eb
        eb[0] = -1.0
        var beats = 0.0
        for (j in 1 until n - 1) {
            eb[j] = beats
            val t0 = chart.tileStartTimes.getOrElse(j) { 0.0 }
            val t1 = chart.tileStartTimes.getOrElse(j + 1) { t0 }
            val bpm = chart.tileBPM.getOrElse(j) { 100.0 }
            beats += ((t1 - t0) * bpm * pitch) / 60.0
        }
        return eb
    }
}

private val EASE_INDEX_NAMES = listOf(
    "Unset", "Linear", "InSine", "OutSine", "InOutSine",
    "InQuad", "OutQuad", "InOutQuad", "InCubic", "OutCubic", "InOutCubic",
    "InQuart", "OutQuart", "InOutQuart", "InQuint", "OutQuint", "InOutQuint",
    "InExpo", "OutExpo", "InOutExpo", "InCirc", "OutCirc", "InOutCirc",
    "InElastic", "OutElastic", "InOutElastic", "InBack", "OutBack", "InOutBack",
    "InBounce", "OutBounce", "InOutBounce"
)

fun resolveEaseFunction(raw: Any?): (Double) -> Double {
    val name = when (raw) {
        is String -> raw
        is Number -> EASE_INDEX_NAMES.getOrNull(raw.toInt()) ?: "Linear"
        else -> "Linear"
    }
    return EasingFunctions.getFriendly(name)
}

fun easeNameOf(raw: Any?): String = when (raw) {
    is String -> raw
    is Number -> EASE_INDEX_NAMES.getOrNull(raw.toInt()) ?: "Linear"
    else -> "Linear"
}

private fun parseFloatElement(raw: Any?, fallback: Float): Float = when (raw) {
    is Number -> raw.toFloat()
    is String -> raw.trim().toFloatOrNull() ?: fallback
    else -> fallback
}

fun parseFloatPair(raw: Any?, defX: Float = 0f, defY: Float = 0f): Pair<Float, Float> = when (raw) {
    is Number -> raw.toFloat().let { it to it }
    is String -> raw.trim().toFloatOrNull()?.let { it to it } ?: (defX to defY)
    is List<*> -> parseFloatElement(raw.getOrNull(0), defX) to parseFloatElement(raw.getOrNull(1), defY)
    else -> defX to defY
}

fun isEventFieldSet(event: Map<String, Any?>, key: String): Boolean =
    event.containsKey(key) && event[key] != null && isFieldEnabled(event, key)

fun deterministicHash01(a: Int, b: Int): Float {
    var h = (a.toUInt() * 0x9E3779B1u) xor ((b.toUInt() + 0x7F4A7C15u) * 0x85EBCA77u)
    h = h xor (h shr 15)
    h *= 0x2C1B3C6Du
    h = h xor (h shr 12)
    h *= 0x297A2D39u
    h = h xor (h shr 15)
    return (h and 0xFFFFFFu).toFloat() / 16777216f
}

fun fract(v: Double): Double = v - floor(v)
