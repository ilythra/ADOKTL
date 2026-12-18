package com.adoktl.play

import com.adoktl.level.LevelData
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Compact event clip / marker on the NLE timeline dock.
 *
 * Lanes:
 *  - 0: Flow (SetSpeed, Twirl, Pause, Hold, MultiPlanet)
 *  - 1: Camera (MoveCamera)
 *  - 2: Track (MoveTrack, AnimateTrack, ColorTrack, RecolorTrack, ScaleRadius, PositionTrack)
 *  - 3: FX (Flash, ShakeScreen, SetHitsound, PlayHitsound, RepeatEvents, other)
 */
data class TimelineClip(
    val id: Int,
    val floor: Int,
    val lane: Int,
    val subRow: Int = 0,
    val eventType: String,
    val label: String,
    val startTime: Double,
    val duration: Double,
    val detail: String
)

class TimelineOverview(
    val totalDuration: Double,
    val tileCount: Int,
    val tileTimes: DoubleArray,
    val tileBpm: DoubleArray,
    val clips: List<TimelineClip>,
    val laneRowCounts: IntArray = intArrayOf(1, 1, 1, 1),
    private val maxClipDuration: Double = 30.0
) {

    /**
     * Returns the index range of clips in [clips] (sorted by [TimelineClip.startTime])
     * that intersect `[minTime, maxTime]`, using binary search.
     */
    fun visibleClipRange(minTime: Double, maxTime: Double, maxDurationMargin: Double = max(30.0, maxClipDuration)): IntRange {
        if (clips.isEmpty()) return IntRange.EMPTY
        val searchFrom = minTime - maxDurationMargin
        var lo = 0
        var hi = clips.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (clips[mid].startTime < searchFrom) lo = mid + 1 else hi = mid
        }
        val startIdx = lo

        lo = startIdx
        hi = clips.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (clips[mid].startTime <= maxTime) lo = mid + 1 else hi = mid
        }
        val endIdx = lo - 1
        return if (startIdx <= endIdx) startIdx..endIdx else IntRange.EMPTY
    }

    companion object {
        const val LANE_FLOW = 0
        const val LANE_CAMERA = 1
        const val LANE_TRACK = 2
        const val LANE_FX = 3

        fun laneFor(eventType: String): Int = when (eventType) {
            "SetSpeed", "Twirl", "Pause", "Hold", "MultiPlanet", "FreeRoam", "ScaleMargin" -> LANE_FLOW
            "MoveCamera" -> LANE_CAMERA
            "MoveTrack", "AnimateTrack", "ColorTrack", "RecolorTrack",
            "ScaleRadius", "PositionTrack", "Hide", "SetFloorIcon" -> LANE_TRACK
            else -> LANE_FX
        }

        fun build(
            level: LevelData,
            chart: Chart,
            timeline: TimelineManager? = null
        ): TimelineOverview {
            val n = chart.count
            val pitch = max(0.1, level.settings.pitch / 100.0)
            val resolvedTimeline = timeline ?: TimelineManager(
                level = level,
                chart = chart,
                bases = TileBases(
                    count = n,
                    posX = chart.tileX,
                    posY = chart.tileY,
                    rotRad = DoubleArray(n),
                    scaleX = DoubleArray(n) { 1.0 },
                    scaleY = DoubleArray(n) { 1.0 },
                    opacity = DoubleArray(n) { 1.0 }
                )
            )
            val timedEvents = resolvedTimeline.overviewEvents
            val clips = ArrayList<TimelineClip>(timedEvents.size)
            var nextId = 0

            for (entry in timedEvents) {
                val data = entry.event
                if (!isEventActive(data)) continue
                val floor = entry.floor.coerceIn(0, max(0, n - 1))
                val type = data["eventType"] as? String ?: continue
                val lane = laneFor(type)

                val bpm = chart.tileBPM.getOrElse(floor) { level.settings.bpm }.coerceAtLeast(1e-3)
                val secPerBeatUnpitched = 60.0 / bpm
                val secPerBeatPitched = 60.0 / (bpm * pitch)
                val startTime = if (entry.time.isFinite()) entry.time else 0.0

                val rawDuration = when (type) {
                    "Hold" -> {
                        val t0 = chart.tileStartTimes.getOrElse(floor) { startTime }
                        val t1 = chart.tileStartTimes.getOrElse(floor + 1) { t0 }
                        max(0.0, t1 - t0)
                    }
                    "Pause", "ShakeScreen" -> {
                        val beats = (data["duration"] as? Number)?.toDouble() ?: 0.0
                        max(0.0, beats * secPerBeatUnpitched)
                    }
                    else -> {
                        val beats = (data["duration"] as? Number)?.toDouble() ?: 0.0
                        max(0.0, beats * secPerBeatPitched)
                    }
                }
                val duration = if (rawDuration.isFinite()) max(0.0, rawDuration) else 0.0

                val label = buildLabel(type, data, bpm)
                val detail = buildDetail(floor, type, data, startTime, duration)
                clips.add(
                    TimelineClip(
                        id = nextId++,
                        floor = floor,
                        lane = lane,
                        eventType = type,
                        label = label,
                        startTime = startTime,
                        duration = duration,
                        detail = detail
                    )
                )
            }

            clips.sortWith(
                compareBy<TimelineClip> { it.startTime }
                    .thenByDescending { it.duration }
                    .thenBy { it.floor }
                    .thenBy { it.id }
            )

            // Greedy interval packing per lane so overlapping events stack onto separate sub-rows
            val rowEndTimes = Array(4) { ArrayList<Double>(4) }
            val packedClips = ArrayList<TimelineClip>(clips.size)
            var maxDur = 0.0
            for (clip in clips) {
                val lane = clip.lane.coerceIn(0, 3)
                val ends = rowEndTimes[lane]
                val occupyEnd = if (clip.duration > 0.05) {
                    clip.startTime + clip.duration
                } else {
                    clip.startTime + 0.03
                }
                if (clip.duration > maxDur) maxDur = clip.duration

                var chosenRow = -1
                for (r in ends.indices) {
                    if (ends[r] <= clip.startTime + 1e-6) {
                        chosenRow = r
                        ends[r] = occupyEnd
                        break
                    }
                }
                if (chosenRow < 0) {
                    chosenRow = ends.size
                    ends.add(occupyEnd)
                }
                packedClips.add(clip.copy(subRow = chosenRow))
            }

            val laneRowCounts = IntArray(4) { lane -> max(1, rowEndTimes[lane].size) }
            return TimelineOverview(
                totalDuration = max(0.1, chart.totalDuration()),
                tileCount = n,
                tileTimes = chart.tileStartTimes,
                tileBpm = chart.tileBPM,
                clips = packedClips,
                laneRowCounts = laneRowCounts,
                maxClipDuration = maxDur
            )
        }

        private fun buildLabel(type: String, data: Map<String, Any?>, bpm: Double): String = when (type) {
            "SetSpeed" -> {
                val speedType = data["speedType"] as? String ?: "Bpm"
                if (speedType == "Multiplier") {
                    val m = (data["bpmMultiplier"] as? Number)?.toDouble() ?: 1.0
                    "×${((m * 100.0).roundToInt() / 100.0)}"
                } else {
                    val b = (data["beatsPerMinute"] as? Number)?.toDouble() ?: bpm
                    "BPM ${b.roundToInt()}"
                }
            }
            "Twirl" -> "Twirl"
            "Pause" -> "Pause"
            "Hold" -> "Hold"
            "MultiPlanet" -> "${data["planets"] ?: "Multi"}"
            "MoveCamera" -> "Cam"
            "MoveTrack" -> "Move"
            "AnimateTrack" -> "Anim"
            "ColorTrack" -> "Color"
            "RecolorTrack" -> "Recolor"
            "ScaleRadius" -> "Radius"
            "Flash" -> "Flash"
            "ShakeScreen" -> "Shake"
            "SetHitsound" -> "${data["hitsound"] ?: "Hitsound"}"
            "PlayHitsound" -> "Hit"
            "RepeatEvents" -> "Repeat"
            else -> type.take(10)
        }

        private fun buildDetail(
            floor: Int,
            type: String,
            data: Map<String, Any?>,
            startTime: Double,
            duration: Double
        ): String {
            val parts = ArrayList<String>(5)
            parts.add("#${floor + 1}")
            parts.add(type)
            val tSec = (startTime * 100.0).roundToInt() / 100.0
            parts.add("${tSec}s")
            val durBeats = (data["duration"] as? Number)?.toDouble()
            if (durBeats != null && durBeats > 0.0) {
                parts.add("${(durBeats * 100.0).roundToInt() / 100.0}b")
            } else if (duration > 0.01) {
                parts.add("${(duration * 100.0).roundToInt() / 100.0}s")
            }
            when (type) {
                "SetSpeed" -> {
                    val st = data["speedType"] as? String
                    if (st == "Multiplier") parts.add("×${data["bpmMultiplier"]}")
                    else parts.add("${data["beatsPerMinute"]} BPM")
                }
                "MoveCamera" -> {
                    (data["zoom"] as? Number)?.let { parts.add("zoom $it") }
                    (data["relativeTo"] as? String)?.let { parts.add(it) }
                }
                "ColorTrack", "RecolorTrack" -> {
                    (data["trackStyle"] as? String)?.let { parts.add(it) }
                    (data["trackColor"] as? String)?.let { parts.add("#$it") }
                }
                "MultiPlanet" -> (data["planets"] as? String)?.let { parts.add(it) }
            }
            return parts.joinToString(" · ")
        }
    }
}
