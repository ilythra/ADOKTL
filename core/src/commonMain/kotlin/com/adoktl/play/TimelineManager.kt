package com.adoktl.play

import com.adoktl.level.LevelAction
import com.adoktl.level.LevelData
import com.adoktl.math.EasingFunctions
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Base tile values after PositionTrack / radius / hold offsets. */
class TileBases(
    val count: Int,
    val posX: DoubleArray,
    val posY: DoubleArray,
    val rotRad: DoubleArray,
    val scaleX: DoubleArray,
    val scaleY: DoubleArray,
    val opacity: DoubleArray
)

data class TileAnimState(
    val x: Double,
    val y: Double,
    val rotationRad: Double,
    val scaleX: Double,
    val scaleY: Double,
    val opacity: Double
)

data class TriggerEvent(
    val time: Double,
    val event: Map<String, Any?>,
    val floor: Int = 0,
    val order: Int = 0
)

private data class Keyframe(
    val time: Double,
    var value: Double,
    var ease: String?,
    var origDuration: Double? = null,
    var origEndValue: Double? = null
)

private data class MoveTrackEntry(
    val time: Double,
    val duration: Double,
    val event: Map<String, Any?>,
    val floor: Int,
    val order: Int = 0
)

private data class RepeatInfo(
    val repetitions: Int,
    val interval: Double,
    val executeOnCurrentFloor: Boolean,
    val gapLength: Int
)

/**
 * Faithful Kotlin port of adojas_re_ref `TimelineManager.ts`:
 *  - MoveTrack per-tile keyframes
 *  - AnimateTrack appear/disappear keyframes
 *  - RepeatEvents expansion (Beat / Floor, entryBeat offsets)
 *  - trigger event cursor (Flash/Shake/Bloom/RecolorTrack/...)
 */
class TimelineManager(
    private val level: LevelData,
    private val chart: Chart,
    private val bases: TileBases
) {

    private val timelines = HashMap<String, HashMap<String, MutableList<Keyframe>>>()
    private val discreteTimelines = HashMap<String, HashMap<String, MutableList<Pair<Double, Any>>>>()
    private val mutatedTileProps = HashSet<String>()
    private val pitch = max(0.1, level.settings.pitch / 100.0)

    private val _triggerEvents = ArrayList<TriggerEvent>()
    private val _cameraEvents = ArrayList<TriggerEvent>()
    private val _overviewEvents = ArrayList<TriggerEvent>()
    private var lastTriggerIndex = -1

    val triggerEvents: List<TriggerEvent> get() = _triggerEvents
    val cameraEvents: List<TriggerEvent> get() = _cameraEvents
    val overviewEvents: List<TriggerEvent> get() = _overviewEvents

    init {
        build()
    }

    // ── Build ───────────────────────────────────────────────────────────────

    private fun build() {
        val actions = level.actions
        val perTileMoveTrack = HashMap<Int, MutableList<MoveTrackEntry>>()
        val triggerEntries = ArrayList<TriggerEvent>()
        val cameraEntries = ArrayList<TriggerEvent>()
        val overviewEntries = ArrayList<TriggerEvent>()

        val repeatTable = buildRepeatTable(actions)
        val entryBeat = if (repeatTable.isNotEmpty()) computeEntryBeats() else DoubleArray(0)
        var actionSeq = 0

        for (action in actions) {
            val event = action.rawData
            if (!isEventActive(event)) continue
            val seq = actionSeq++
            if (action.eventType == "RepeatEvents") {
                if (action.floor in 0 until chart.count) {
                    val bpm = chart.tileBPM.getOrElse(action.floor) { 100.0 }.takeIf { it.isFinite() && it > 0.0 } ?: 100.0
                    val secPerBeat = (60.0 / bpm) / pitch
                    val startTime = chart.tileStartTimes.getOrElse(action.floor) { 0.0 }.takeIf { it.isFinite() } ?: 0.0
                    val ao = (event["angleOffset"] as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: 0.0
                    overviewEntries.add(TriggerEvent(startTime + (ao / 180.0) * secPerBeat, event, action.floor, seq))
                }
                continue
            }

            val expanded = ArrayList<Triple<Map<String, Any?>, Int, Double>>()
            var repeatInfo: RepeatInfo? = null
            val repeatSub = repeatTable[action.floor]
            if (repeatSub != null) {
                val tags = (event["eventTag"] as? String)?.split(' ')?.filter { it.isNotBlank() } ?: emptyList()
                for (tag in tags) {
                    val found = repeatSub[tag]
                    if (found != null) {
                        repeatInfo = found
                        break
                    }
                }
            }

            if (repeatInfo != null) {
                val info = repeatInfo!!
                val baseFloor = action.floor
                val isBeatMode = info.interval > 0
                for (rep in 0..info.repetitions) {
                    val targetFloor = if (isBeatMode) baseFloor else baseFloor + rep * info.gapLength
                    if (targetFloor >= chart.count) break
                    val epFloor: Int
                    val repAngleOffset: Double
                    if (isBeatMode) {
                        epFloor = baseFloor
                        repAngleOffset = info.interval * rep * 180.0
                    } else if (info.executeOnCurrentFloor) {
                        epFloor = targetFloor
                        repAngleOffset = 0.0
                    } else {
                        epFloor = baseFloor
                        val ebTarget = entryBeat.getOrElse(targetFloor) { 0.0 }
                        val ebBase = entryBeat.getOrElse(baseFloor) { 0.0 }
                        repAngleOffset = (ebTarget - ebBase) * 180.0
                    }
                    val ao = ((event["angleOffset"] as? Number)?.toDouble() ?: 0.0) + repAngleOffset
                    expanded.add(Triple(event, epFloor, ao))
                    if (action.eventType in REPEAT_SOLO_TYPES) break
                }
            } else {
                expanded.add(
                    Triple(event, action.floor, (event["angleOffset"] as? Number)?.toDouble() ?: 0.0)
                )
            }

            for ((repIdx, triple) in expanded.withIndex()) {
                val (ev, floor, angleOffset) = triple
                if (floor < 0 || floor >= chart.count) continue
                val bpm = chart.tileBPM.getOrElse(floor) { 100.0 }.takeIf { it.isFinite() && it > 0.0 } ?: 100.0
                val secPerBeat = (60.0 / bpm) / pitch
                val startTime = chart.tileStartTimes.getOrElse(floor) { 0.0 }.takeIf { it.isFinite() } ?: 0.0
                val cleanAo = if (angleOffset.isFinite()) angleOffset else 0.0
                val eventTime = startTime + (cleanAo / 180.0) * secPerBeat
                val instOrder = seq * 1024 + repIdx

                overviewEntries.add(TriggerEvent(eventTime, ev, floor, instOrder))
                when (action.eventType) {
                    "MoveTrack" -> {
                        val startTile = parseTileReference(ev["startTile"], floor)
                        val endTile = parseTileReference(ev["endTile"], floor)
                        val start = min(startTile, endTile)
                        val end = max(startTile, endTile)
                        val gap = (ev["gapLength"] as? Number)?.toInt() ?: 0
                        val beats = (ev["duration"] as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: 1.0
                        val duration = beats * secPerBeat
                        var i = start
                        while (i <= end) {
                            if (i in 0 until chart.count) {
                                perTileMoveTrack.getOrPut(i) { ArrayList() }.add(
                                    MoveTrackEntry(eventTime, duration, ev, floor, instOrder)
                                )
                            }
                            i += 1 + gap
                        }
                    }
                    "MoveCamera" -> cameraEntries.add(TriggerEvent(eventTime, ev, floor, instOrder))
                    "SetHitsound", "PlayHitsound" -> Unit
                    else -> triggerEntries.add(TriggerEvent(eventTime, ev, floor, instOrder))
                }
            }
        }

        val triggerCmp = compareBy<TriggerEvent>({ it.time }, { eventId(it.event) }, { it.floor }, { it.order })
        triggerEntries.sortWith(triggerCmp)
        cameraEntries.sortWith(triggerCmp)
        overviewEntries.sortWith(triggerCmp)
        _triggerEvents.addAll(triggerEntries)
        _cameraEvents.addAll(cameraEntries)
        _overviewEvents.addAll(overviewEntries)

        // MoveTrack first, AnimateTrack second (AnimateTrack wins on conflicts).
        val moveCmp = compareBy<MoveTrackEntry>({ it.time }, { eventId(it.event) }, { it.floor }, { it.order })
        for ((tile, events) in perTileMoveTrack) {
            events.sortWith(moveCmp)
            buildTileMoveTrack(tile, events)
        }
        buildAnimateTrackKeyframes()
    }

    private fun buildRepeatTable(actions: List<LevelAction>): Map<Int, Map<String, RepeatInfo>> {
        val table = HashMap<Int, HashMap<String, RepeatInfo>>()
        for (action in actions) {
            if (action.eventType != "RepeatEvents" || !isEventActive(action.rawData)) continue
            val event = action.rawData
            val isBeat = (event["repeatType"] as? String ?: "Beat") == "Beat"
            val repetitions = if (isBeat) (event["repetitions"] as? Number)?.toInt() ?: 0
            else (event["floorCount"] as? Number)?.toInt() ?: 0
            val interval = if (isBeat) (event["interval"] as? Number)?.toDouble() ?: 1.0 else -1.0
            val execute = isEnabled(event["executeOnCurrentFloor"], false)
            val gap = (event["gapLength"] as? Number)?.toInt() ?: 1
            val tags = (event["tag"] as? String)?.split(' ')?.filter { it.isNotBlank() } ?: emptyList()
            val sub = table.getOrPut(action.floor) { HashMap() }
            for (tag in tags) sub[tag] = RepeatInfo(repetitions, interval, execute, gap)
        }
        return table
    }

    private fun computeEntryBeats(): DoubleArray {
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

    private fun buildTileMoveTrack(tileIdx: Int, events: List<MoveTrackEntry>) {
        val inRange = tileIdx in 0 until bases.count
        val baseX = if (inRange) bases.posX[tileIdx] else 0.0
        val baseY = if (inRange) bases.posY[tileIdx] else 0.0
        val baseRot = if (inRange) bases.rotRad[tileIdx] else 0.0
        val baseSX = if (inRange) bases.scaleX[tileIdx] else 1.0
        val baseSY = if (inRange) bases.scaleY[tileIdx] else 1.0
        val baseOp = if (inRange) bases.opacity[tileIdx] else 1.0
        val entity = "tile:$tileIdx"

        addKeyframe(entity, "positionX", 0.0, baseX, null)
        addKeyframe(entity, "positionY", 0.0, baseY, null)
        addKeyframe(entity, "rotation", 0.0, baseRot, null)
        addKeyframe(entity, "scaleX", 0.0, baseSX, null)
        addKeyframe(entity, "scaleY", 0.0, baseSY, null)
        addKeyframe(entity, "opacity", 0.0, baseOp, null)

        var accX = baseX
        var accY = baseY
        var accRot = baseRot
        var accSX = baseSX
        var accSY = baseSY
        var accOp = baseOp

        for (entry in events) {
            val event = entry.event
            val positionUsed = event.containsKey("positionOffset") && isFieldEnabled(event, "positionOffset")
            val rotationUsed = event.containsKey("rotationOffset") && isFieldEnabled(event, "rotationOffset")
            val scaleUsed = event.containsKey("scale") && isFieldEnabled(event, "scale")
            val opacityUsed = event["opacity"] != null && isFieldEnabled(event, "opacity")
            val ease = event["ease"] as? String ?: "Linear.easeNone"

            val offset = event["positionOffset"] as? List<*>
            val offsetX = if (positionUsed && offset?.getOrNull(0) is Number) (offset[0] as Number).toDouble() else null
            val offsetY = if (positionUsed && offset?.getOrNull(1) is Number) (offset[1] as Number).toDouble() else null

            val rotationOffset = if (rotationUsed) {
                ((event["rotationOffset"] as? Number)?.toDouble() ?: 0.0) * PI / 180.0
            } else null

            var scaleX: Double? = null
            var scaleY: Double? = null
            if (scaleUsed) {
                val scale = event["scale"]
                if (scale is List<*>) {
                    if (scale.getOrNull(0) is Number) scaleX = (scale[0] as Number).toDouble() / 100.0
                    if (scale.getOrNull(1) is Number) scaleY = (scale[1] as Number).toDouble() / 100.0
                } else if (scale is Number) {
                    scaleX = scale.toDouble() / 100.0
                    scaleY = scaleX
                }
            }

            val opacity = if (opacityUsed) (event["opacity"] as Number).toDouble() / 100.0 else null

            val targetX = if (offsetX != null) baseX + offsetX else accX
            val targetY = if (offsetY != null) baseY + offsetY else accY
            val targetRot = if (rotationOffset != null) rotationOffset else accRot
            val targetSX = scaleX ?: accSX
            val targetSY = scaleY ?: accSY
            val targetOp = opacity ?: accOp

            val props = ArrayList<Pair<String, Double>>(6)
            if (offsetX != null) props.add("positionX" to targetX)
            if (offsetY != null) props.add("positionY" to targetY)
            if (rotationOffset != null) props.add("rotation" to targetRot)
            if (scaleX != null) props.add("scaleX" to targetSX)
            if (scaleY != null) props.add("scaleY" to targetSY)
            if (opacity != null) props.add("opacity" to targetOp)

            for ((prop, target) in props) {
                mutatedTileProps.add("$tileIdx:$prop")
                val kfs = ensureTimeline(entity, prop)
                val fallback = kfs.firstOrNull()?.value ?: 0.0
                if (entry.duration <= 0) {
                    addTweenKillComplete(entity, prop, entry.time, entry.time, fallback, target, ease)
                } else {
                    addTweenKillComplete(entity, prop, entry.time, entry.time + entry.duration, fallback, target, ease)
                }
            }

            if (offsetX != null) accX = targetX
            if (offsetY != null) accY = targetY
            if (rotationOffset != null) accRot = targetRot
            if (scaleX != null) accSX = targetSX
            if (scaleY != null) accSY = targetSY
            if (opacity != null) accOp = targetOp
        }
    }

    // ── AnimateTrack ────────────────────────────────────────────────────────

    private fun buildAnimateTrackKeyframes() {
        val events = level.actions
            .filter { it.eventType == "AnimateTrack" && isEventActive(it.rawData) }
            .sortedWith(compareBy<LevelAction>({ it.floor }, { eventId(it.rawData) }))

        var appearType = level.settings.trackAnimation.ifBlank { "None" }
        var disappearType = level.settings.trackDisappearAnimation.ifBlank { "None" }
        var beatsAhead = level.settings.beatsAhead
        var beatsBehind = level.settings.beatsBehind

        val baseBPM = chart.tileBPM.firstOrNull()?.takeIf { it > 0 } ?: 100.0
        var num5 = baseBPM
        var num6 = baseBPM
        var flag2 = false
        var eventIdx = 0

        for (floor in 0 until chart.count) {
            var hadAnimateTrack = false
            var floorFlag2 = false
            while (eventIdx < events.size && events[eventIdx].floor == floor) {
                val evt = events[eventIdx].rawData
                val hasTrackAnim = evt.containsKey("trackAnimation")
                val hasTrackDisappear = isFieldEnabled(evt, "trackDisappearAnimation")
                if (hasTrackAnim) {
                    appearType = (evt["trackAnimation"] as? String) ?: "None"
                    (evt["beatsAhead"] as? Number)?.let { beatsAhead = it.toInt() }
                }
                if (hasTrackDisappear) {
                    disappearType = (evt["trackDisappearAnimation"] as? String) ?: "None"
                    (evt["beatsBehind"] as? Number)?.let { beatsBehind = it.toInt() }
                }
                floorFlag2 = hasTrackAnim
                hadAnimateTrack = true
                eventIdx++
            }

            if (hadAnimateTrack) {
                num5 = num6
                num6 = chart.tileBPM.getOrElse(floor) { baseBPM }
                flag2 = floorFlag2
            }

            val speed = chart.tileBPM.getOrElse(floor) { baseBPM }
            val refBPM = if (flag2) num6 else num5
            val speedRatio = speed / refBPM
            val scaledAhead = beatsAhead * speedRatio
            val scaledBehind = beatsBehind * speedRatio

            if (appearType != "None" && (scaledAhead > 0 || appearType == "Fade")) {
                buildAppearKeyframes(floor, appearType, scaledAhead)
            }
            if (disappearType != "None" && floor < chart.count - 1) {
                buildDisappearKeyframes(
                    floor, disappearType, scaledBehind,
                    chart.tileStartTimes.getOrElse(floor + 1) { 0.0 }
                )
            }
        }
    }

    private fun buildAppearKeyframes(floor: Int, animType: String, beatsAhead: Double) {
        val entryTime = chart.tileStartTimes.getOrElse(floor) { 0.0 }
        val bpm = chart.tileBPM.getOrElse(floor) { 100.0 }
        val secPerBeat = 60.0 / bpm
        val isDropOrRise = animType == "Drop" || animType == "Rise"
        val tiles = if (isDropOrRise) beatsAhead * 2 else beatsAhead
        val appearDuration = if (isDropOrRise) (secPerBeat * beatsAhead) / pitch
        else min((secPerBeat * 0.5) / pitch, 0.5)
        val appearStart = max(entryTime - tiles * secPerBeat, 0.0)
        val appearEnd = appearStart + appearDuration

        val baseX = bases.posX.getOrElse(floor) { 0.0 }
        val baseY = bases.posY.getOrElse(floor) { 0.0 }
        val baseRot = bases.rotRad.getOrElse(floor) { 0.0 }
        val baseSX = bases.scaleX.getOrElse(floor) { 1.0 }
        val baseSY = bases.scaleY.getOrElse(floor) { 1.0 }
        val baseOp = bases.opacity.getOrElse(floor) { 1.0 }
        val entity = "tile:$floor"
        val easyEase = if (isDropOrRise) "Linear.easeNone" else "Quad.easeOut"
        val sineOut = "Sine.easeOut"

        when (animType) {
            "Extend" -> {
                val prevX = if (floor > 0) bases.posX.getOrElse(floor - 1) { baseX } else baseX
                val prevY = if (floor > 0) bases.posY.getOrElse(floor - 1) { baseY } else baseY
                addKeyframe(entity, "positionX", 0.0, prevX, null)
                addKeyframe(entity, "positionY", 0.0, prevY, null)
                addKeyframe(entity, "scaleX", 0.0, 0.0, null)
                addKeyframe(entity, "scaleY", 0.0, 0.0, null)
                addKeyframe(entity, "positionX", appearStart, prevX, null)
                addKeyframe(entity, "positionY", appearStart, prevY, null)
                addKeyframe(entity, "scaleX", appearStart, 0.0, null)
                addKeyframe(entity, "scaleY", appearStart, 0.0, null)
                pushTween(entity, "positionX", appearStart, appearEnd, baseX, sineOut, baseX)
                pushTween(entity, "positionY", appearStart, appearEnd, baseY, sineOut, baseY)
                pushTween(entity, "scaleX", appearStart, appearEnd, baseSX, sineOut, baseSX)
                pushTween(entity, "scaleY", appearStart, appearEnd, baseSY, sineOut, baseSY)
            }
            "Assemble", "Assemble_Far" -> {
                val range = if (animType == "Assemble_Far") 8.0 else 4.0
                val seed = floor * 7919
                val dx = seededRandom(seed) * range * 2 - range
                val dy = seededRandom(seed + 1) * range * 2 - range
                val dr = (seededRandom(seed + 2) * 150 - 75) * PI / 180.0
                addKeyframe(entity, "positionX", 0.0, baseX + dx, null)
                addKeyframe(entity, "positionY", 0.0, baseY + dy, null)
                addKeyframe(entity, "rotation", 0.0, baseRot + dr, null)
                addKeyframe(entity, "positionX", appearStart, baseX + dx, null)
                addKeyframe(entity, "positionY", appearStart, baseY + dy, null)
                addKeyframe(entity, "rotation", appearStart, baseRot + dr, null)
                pushTween(entity, "positionX", appearStart, appearEnd, baseX, sineOut, baseX)
                pushTween(entity, "positionY", appearStart, appearEnd, baseY, sineOut, baseY)
                pushTween(entity, "rotation", appearStart, appearEnd, baseRot, sineOut, baseRot)
            }
            "Grow" -> {
                addKeyframe(entity, "scaleX", 0.0, 0.0, null)
                addKeyframe(entity, "scaleY", 0.0, 0.0, null)
                addKeyframe(entity, "scaleX", appearStart, 0.0, null)
                addKeyframe(entity, "scaleY", appearStart, 0.0, null)
                pushTween(entity, "scaleX", appearStart, appearEnd, baseSX, easyEase, baseSX)
                pushTween(entity, "scaleY", appearStart, appearEnd, baseSY, easyEase, baseSY)
            }
            "Grow_Spin" -> {
                addKeyframe(entity, "scaleX", 0.0, 0.0, null)
                addKeyframe(entity, "scaleY", 0.0, 0.0, null)
                addKeyframe(entity, "rotation", 0.0, baseRot - PI, null)
                addKeyframe(entity, "scaleX", appearStart, 0.0, null)
                addKeyframe(entity, "scaleY", appearStart, 0.0, null)
                addKeyframe(entity, "rotation", appearStart, baseRot - PI, null)
                pushTween(entity, "scaleX", appearStart, appearEnd, baseSX, easyEase, baseSX)
                pushTween(entity, "scaleY", appearStart, appearEnd, baseSY, easyEase, baseSY)
                pushTween(entity, "rotation", appearStart, appearEnd, baseRot, sineOut, baseRot)
            }
            "Fade" -> {
                addKeyframe(entity, "opacity", 0.0, 0.0, null)
                addKeyframe(entity, "opacity", appearStart, 0.0, null)
                pushTween(entity, "opacity", appearStart, appearEnd, baseOp, "Linear", baseOp)
            }
            "Drop" -> {
                val scaleDur = appearDuration / 8.0
                addKeyframe(entity, "positionY", 0.0, baseY + 8.0, null)
                addKeyframe(entity, "scaleX", 0.0, 0.0, null)
                addKeyframe(entity, "scaleY", 0.0, 0.0, null)
                addKeyframe(entity, "positionY", appearStart, baseY + 8.0, null)
                addKeyframe(entity, "scaleX", appearStart, 0.0, null)
                addKeyframe(entity, "scaleY", appearStart, 0.0, null)
                pushTween(entity, "positionY", appearStart, appearEnd, baseY, easyEase, baseY)
                pushTween(entity, "scaleX", appearStart, appearStart + scaleDur, baseSX, "Quad.easeOut", baseSX)
                pushTween(entity, "scaleY", appearStart, appearStart + scaleDur, baseSY, "Quad.easeOut", baseSY)
            }
            "Rise" -> {
                val scaleDur = appearDuration / 8.0
                addKeyframe(entity, "positionY", 0.0, baseY - 8.0, null)
                addKeyframe(entity, "scaleX", 0.0, 0.0, null)
                addKeyframe(entity, "scaleY", 0.0, 0.0, null)
                addKeyframe(entity, "positionY", appearStart, baseY - 8.0, null)
                addKeyframe(entity, "scaleX", appearStart, 0.0, null)
                addKeyframe(entity, "scaleY", appearStart, 0.0, null)
                pushTween(entity, "positionY", appearStart, appearEnd, baseY, easyEase, baseY)
                pushTween(entity, "scaleX", appearStart, appearStart + scaleDur, baseSX, "Quad.easeOut", baseSX)
                pushTween(entity, "scaleY", appearStart, appearStart + scaleDur, baseSY, "Quad.easeOut", baseSY)
            }
        }
    }

    private fun buildDisappearKeyframes(floor: Int, animType: String, beatsBehind: Double, nextEntryTime: Double) {
        val bpm = chart.tileBPM.getOrElse(floor) { 100.0 }
        val secPerBeat = 60.0 / bpm
        val start = nextEntryTime + beatsBehind * secPerBeat
        val duration = min((secPerBeat * 0.5) / pitch, 0.5)
        val end = start + duration
        val baseX = bases.posX.getOrElse(floor) { 0.0 }
        val baseY = bases.posY.getOrElse(floor) { 0.0 }
        val baseRot = bases.rotRad.getOrElse(floor) { 0.0 }
        val baseSX = bases.scaleX.getOrElse(floor) { 1.0 }
        val baseSY = bases.scaleY.getOrElse(floor) { 1.0 }
        val baseOp = bases.opacity.getOrElse(floor) { 1.0 }
        val entity = "tile:$floor"
        val sineOut = "Sine.easeOut"

        when (animType) {
            "Scatter", "Scatter_Far" -> {
                val range = if (animType == "Scatter_Far") 8.0 else 4.0
                val seed = floor * 3571 + 1000
                val dx = seededRandom(seed) * range * 2 - range
                val dy = seededRandom(seed + 1) * range * 2 - range
                val dr = (seededRandom(seed + 2) * 150 - 75) * PI / 180.0
                pushTween(entity, "positionX", start, end, baseX + dx, sineOut, baseX)
                pushTween(entity, "positionY", start, end, baseY + dy, sineOut, baseY)
                pushTween(entity, "rotation", start, end, baseRot + dr, sineOut, baseRot)
            }
            "Retract" -> {
                val nextX = bases.posX.getOrElse(floor + 1) { baseX }
                val nextY = bases.posY.getOrElse(floor + 1) { baseY }
                pushTween(entity, "positionX", start, end, nextX, sineOut, baseX)
                pushTween(entity, "positionY", start, end, nextY, sineOut, baseY)
                pushTween(entity, "scaleX", start, end, 0.0, sineOut, baseSX)
                pushTween(entity, "scaleY", start, end, 0.0, sineOut, baseSY)
            }
            "Shrink" -> {
                pushTween(entity, "scaleX", start, end, 0.0, sineOut, baseSX)
                pushTween(entity, "scaleY", start, end, 0.0, sineOut, baseSY)
            }
            "Shrink_Spin" -> {
                pushTween(entity, "scaleX", start, end, 0.0, sineOut, baseSX)
                pushTween(entity, "scaleY", start, end, 0.0, sineOut, baseSY)
                pushTween(entity, "rotation", start, end, baseRot - PI, sineOut, baseRot)
            }
            "Fade" -> pushTween(entity, "opacity", start, end, 0.0, "Linear", baseOp)
        }
    }

    // ── Sampling ────────────────────────────────────────────────────────────

    fun sampleTile(tileIdx: Int, time: Double): TileAnimState? {
        val entity = "tile:$tileIdx"
        val props = timelines[entity] ?: return null
        if (props.isEmpty()) return null
        val x = sample(entity, "positionX", time)
        val y = sample(entity, "positionY", time)
        val rot = sample(entity, "rotation", time)
        val sx = sample(entity, "scaleX", time)
        val sy = sample(entity, "scaleY", time)
        val op = sample(entity, "opacity", time)
        if (x == null && y == null && rot == null && sx == null && sy == null && op == null) return null
        return TileAnimState(
            x = x ?: bases.posX.getOrElse(tileIdx) { 0.0 },
            y = y ?: bases.posY.getOrElse(tileIdx) { 0.0 },
            rotationRad = rot ?: bases.rotRad.getOrElse(tileIdx) { 0.0 },
            scaleX = sx ?: bases.scaleX.getOrElse(tileIdx) { 1.0 },
            scaleY = sy ?: bases.scaleY.getOrElse(tileIdx) { 1.0 },
            opacity = op ?: bases.opacity.getOrElse(tileIdx) { 1.0 }
        )
    }

    fun sample(entity: String, property: String, time: Double): Double? {
        val kfs = timelines[entity]?.get(property) ?: return null
        if (kfs.isEmpty()) return null
        val idx = findKeyframeIndex(kfs, time)
        if (idx < 0) return null
        if (idx >= kfs.size - 1) return kfs.last().value
        return interpolatePair(kfs[idx], kfs[idx + 1], time)
    }

    fun samplePosition(entity: String, time: Double): Pair<Double, Double>? {
        val x = sample(entity, "positionX", time) ?: return null
        val y = sample(entity, "positionY", time) ?: return null
        return x to y
    }

    fun hasTimeline(entity: String, property: String): Boolean = timelines[entity]?.containsKey(property) == true

    fun getTriggered(time: Double): List<TriggerEvent> {
        if (isRewound(time)) {
            reset()
            return emptyList()
        }
        val result = ArrayList<TriggerEvent>()
        while (lastTriggerIndex + 1 < _triggerEvents.size && _triggerEvents[lastTriggerIndex + 1].time <= time) {
            lastTriggerIndex++
            result.add(_triggerEvents[lastTriggerIndex])
        }
        return result
    }

    fun isRewound(time: Double): Boolean =
        lastTriggerIndex >= 0 && time < _triggerEvents.getOrNull(lastTriggerIndex)?.time.orZero()

    fun reset() {
        lastTriggerIndex = -1
    }

    // ── Keyframe helpers ────────────────────────────────────────────────────

    private fun ensureTimeline(entity: String, property: String): MutableList<Keyframe> {
        return timelines.getOrPut(entity) { HashMap() }.getOrPut(property) { ArrayList() }
    }

    private fun findKeyframeIndex(kfs: List<Keyframe>, time: Double): Int {
        var lo = 0
        var hi = kfs.size - 1
        var idx = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (kfs[mid].time <= time) {
                idx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return idx
    }

    private fun interpolatePair(left: Keyframe, right: Keyframe, time: Double): Double {
        if (time >= right.time) return right.value
        if (time <= left.time) return left.value
        val range = right.time - left.time
        if (range <= 1e-12) return right.value
        if (left.ease == null) return left.value
        val duration = if ((left.origDuration ?: 0.0) > 1e-12) left.origDuration!! else range
        val endValue = left.origEndValue ?: right.value
        var progress = ((time - left.time) / duration).coerceIn(0.0, 1.0)
        if (left.ease != "Linear.easeNone" && left.ease != "Linear") {
            progress = EasingFunctions.getFriendly(left.ease)(progress)
        }
        return left.value + (endValue - left.value) * progress
    }

    private fun addKeyframe(entity: String, property: String, time: Double, value: Double, ease: String?) {
        val kfs = ensureTimeline(entity, property)
        val prev = findKeyframeIndex(kfs, time)
        if (prev >= 0 && abs(kfs[prev].time - time) < KEY_EPS) {
            kfs[prev].value = value
            kfs[prev].ease = ease
            kfs[prev].origDuration = null
            kfs[prev].origEndValue = null
            return
        }
        kfs.add(Keyframe(time, value, ease))
        if (kfs.size > 1) kfs.sortBy { it.time }
    }

    private fun removeAfter(kfs: MutableList<Keyframe>, time: Double) {
        for (i in kfs.size - 1 downTo 0) {
            if (kfs[i].time >= time) kfs.removeAt(i)
        }
    }

    private fun captureSeveredTail(kfs: List<Keyframe>, time: Double): Keyframe? {
        var lastBefore = findKeyframeIndex(kfs, time - KEY_EPS)
        while (lastBefore >= 0 && kfs[lastBefore].time >= time - KEY_EPS) lastBefore--
        if (lastBefore >= 0 && lastBefore + 1 < kfs.size) {
            val left = kfs[lastBefore]
            val right = kfs[lastBefore + 1]
            if (left.ease != null) {
                left.origDuration = left.origDuration ?: (right.time - left.time)
                left.origEndValue = left.origEndValue ?: right.value
                return Keyframe(time, interpolatePair(left, right, time), null)
            }
        }
        return null
    }

    private fun addTweenKillComplete(
        entity: String,
        property: String,
        startTime: Double,
        endTime: Double,
        fallbackStart: Double,
        endValue: Double,
        ease: String
    ) {
        val kfs = ensureTimeline(entity, property)
        val idx = findKeyframeIndex(kfs, startTime + KEY_EPS)
        val actualStart: Double = if (idx >= 0 && idx < kfs.size - 1) {
            val left = kfs[idx]
            val right = kfs[idx + 1]
            val insideActive = left.ease != null && left.time <= startTime + KEY_EPS && right.time > startTime + KEY_EPS
            if (insideActive) {
                left.origEndValue ?: right.value
            } else {
                if (abs(left.time - startTime) <= KEY_EPS) left.value
                else interpolatePair(left, right, startTime)
            }
        } else if (idx >= 0) {
            kfs[idx].value
        } else {
            kfs.firstOrNull()?.value ?: fallbackStart
        }

        val severedTail = captureSeveredTail(kfs, startTime)
        removeAfter(kfs, startTime - KEY_EPS)
        if (severedTail != null) kfs.add(severedTail)
        if (endTime <= startTime + 1e-12) {
            kfs.add(Keyframe(startTime, endValue, null))
        } else {
            kfs.add(Keyframe(startTime, actualStart, ease))
            kfs.add(Keyframe(endTime, endValue, null))
        }
    }

    private fun pushTween(
        entity: String,
        property: String,
        startTime: Double,
        endTime: Double,
        endValue: Double,
        ease: String,
        fallbackStart: Double
    ) {
        val kfs = ensureTimeline(entity, property)
        val prev = findKeyframeIndex(kfs, startTime)
        val actualStart = if (prev >= 0) {
            if (prev < kfs.size - 1) interpolatePair(kfs[prev], kfs[prev + 1], startTime) else kfs[prev].value
        } else {
            kfs.firstOrNull()?.value ?: fallbackStart
        }

        for (i in kfs.size - 1 downTo 0) {
            if (kfs[i].time > startTime + KEY_EPS && kfs[i].time < endTime - KEY_EPS) kfs.removeAt(i)
        }

        addKeyframe(entity, property, startTime, actualStart, ease)
        val endIdx = findKeyframeIndex(kfs, endTime)
        if (endIdx >= 0 && abs(kfs[endIdx].time - endTime) < KEY_EPS && kfs[endIdx].ease != null) {
            kfs.add(endIdx, Keyframe(endTime, endValue, null))
        } else {
            addKeyframe(entity, property, endTime, endValue, null)
        }
    }

    // ── Utils ───────────────────────────────────────────────────────────────

    private fun parseTileReference(ref: Any?, currentFloor: Int): Int {
        val result: Double = if (ref is List<*> && ref.size >= 2) {
            val offset = (ref[0] as? Number)?.toDouble() ?: 0.0
            when (val relativeTo = ref[1]) {
                "Start", 1, 1.0 -> offset
                "End", 2, 2.0 -> (chart.count - 1) + offset
                else -> currentFloor + offset
            }
        } else {
            (ref as? Number)?.toDouble() ?: currentFloor.toDouble()
        }
        return result.coerceIn(0.0, (chart.count - 1).toDouble()).toInt()
    }

    private fun seededRandom(seed: Int): Double {
        val x = sin(seed * 12.9898 + seed * 78.233) * 43758.5453
        return x - floor(x)
    }

    private fun eventId(event: Map<String, Any?>): Double =
        (event["id"] as? Number)?.toDouble() ?: Double.MAX_VALUE

    private fun Double?.orZero(): Double = this ?: 0.0

    companion object {
        private const val KEY_EPS = 1e-6
        private val REPEAT_SOLO_TYPES = setOf(
            "Twirl", "Multitap", "Checkpoint", "SetHitsound", "ChangeTrack", "ColorTrack",
            "AnimateTrack", "SetPlanetRotation", "KillPlayer", "Hold", "SetHoldSound",
            "SetConditionalEvents", "MultiPlanet", "FreeRoam", "Pause", "AutoPlayTiles",
            "Hide", "ScaleMargin", "ScaleRadius", "TileDimensions", "Bookmark"
        )
    }
}
