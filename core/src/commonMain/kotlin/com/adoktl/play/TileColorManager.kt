package com.adoktl.play

import com.adoktl.level.LevelData
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class RenderedTileColor(
    val fill: Int,
    val bg: Int,
    val opacity: Double,
    val style: String
)

/**
 * Port of adojas_re_ref `TileColorManager.ts` (the parts needed by playback):
 * ColorTrack static segments, RecolorTrack runtime overrides, pulses,
 * Rainbow/Glow/Blink/Stripes and track styles.
 */
class TileColorManager(private val level: LevelData, private val chart: Chart) {

    private data class Config(
        val style: String,
        val type: String,
        val color1: Int,
        val color2: Int,
        val pulse: String,
        val animDuration: Double,
        val pulseLength: Int,
        val alpha: Double,
        val startFloor: Int,
        val triggerTime: Double = 0.0
    )

    private data class Fade(
        val fromFill: Int,
        val fromBg: Int,
        val toFill: Int,
        val toBg: Int,
        val start: Double,
        val duration: Double,
        val ease: String
    )

    private val settings = level.settings
    private val defaultTrackColor = settings.trackColor.ifBlank { "debb7b" }
    private val defaultSecondaryColor = settings.secondaryTrackColor.ifBlank { "ffffff" }
    private val defaultConfig = Config(
        style = settings.trackStyle.ifBlank { "Standard" },
        type = settings.trackColorType.ifBlank { "Single" },
        color1 = parseRgb(defaultTrackColor),
        color2 = parseRgb(defaultSecondaryColor),
        pulse = settings.trackColorPulse.ifBlank { "None" },
        animDuration = settings.trackColorAnimDuration.takeIf { it > 0 } ?: 2.0,
        pulseLength = settings.trackPulseLength.coerceAtLeast(1),
        alpha = parseAlpha(defaultTrackColor),
        startFloor = 0
    )
    private val configs = arrayOfNulls<Config>(chart.count)
    private val fades = HashMap<Int, Fade>()
    private val influencing = IntArray(chart.count)
    private val shifts = ArrayList<Config>()
    private var recolorCursor = 0
    private val recolorEvents = ArrayList<RecolorEvent>()

    private data class RecolorEvent(
        val time: Double,
        val start: Int,
        val end: Int,
        val gap: Int,
        val config: Config,
        val duration: Double,
        val ease: String,
        val order: Int = 0
    )

    init {
        buildStatic()
        buildRecolorEvents()
    }

    // ── Build ───────────────────────────────────────────────────────────────

    private fun buildStatic() {
        shifts.add(defaultConfig)
        val colorTrack = level.actions
            .filter { it.eventType == "ColorTrack" && isEventActive(it.rawData) }
            .sortedBy { it.floor }
        val nonJust = colorTrack.filter { !isEnabled(it.rawData["justThisTile"], false) }
        val justThis = colorTrack.filter { isEnabled(it.rawData["justThisTile"], false) }

        influencing.fill(0)
        var order = 1
        var idx = 0
        while (idx < nonJust.size) {
            val floorRaw = nonJust[idx].floor.coerceIn(0, chart.count)
            var last = idx
            while (last + 1 < nonJust.size && nonJust[last + 1].floor == nonJust[idx].floor) last++
            val cfg = configFrom(nonJust[last].rawData, floorRaw, 0.0)
            shifts.add(cfg)
            val nextFloor = if (last + 1 < nonJust.size) {
                nonJust[last + 1].floor.coerceIn(0, chart.count)
            } else chart.count
            for (i in floorRaw until max(floorRaw, nextFloor)) {
                influencing[i] = order
            }
            order++
            idx = last + 1
        }

        for (event in justThis) {
            if (event.floor !in 0 until chart.count) continue
            val cfg = configFrom(event.rawData, event.floor, 0.0)
            shifts.add(cfg)
            influencing[event.floor] = order
            order++
        }

        for (i in 0 until chart.count) {
            configs[i] = shifts.getOrElse(influencing[i]) { defaultConfig }
        }
    }

    private fun buildRecolorEvents() {
        val pitch = max(0.1, settings.pitch / 100.0)
        var order = 0
        for (action in level.actions) {
            if (action.eventType != "RecolorTrack" || !isEventActive(action.rawData)) continue
            val event = action.rawData
            val floor = action.floor.coerceIn(0, chart.count - 1)
            val bpm = chart.tileBPM.getOrElse(floor) { 100.0 }.takeIf { it.isFinite() && it > 0.0 } ?: 100.0
            val secPerBeat = (60.0 / bpm) / pitch
            val ao = (event["angleOffset"] as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: 0.0
            val baseTime = chart.tileStartTimes.getOrElse(floor) { 0.0 }.takeIf { it.isFinite() } ?: 0.0
            val time = baseTime + (ao / 180.0) * secPerBeat
            val start = relativeTo(event["startTile"], floor)
            val end = relativeTo(event["endTile"], floor)
            val config = mergeConfig(event, floor, time)
            val beats = (event["duration"] as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: 0.0
            val duration = max(0.0, beats * secPerBeat)
            recolorEvents.add(
                RecolorEvent(
                    time, min(start, end), max(start, end),
                    (event["gapLength"] as? Number)?.toInt() ?: 0,
                    config, duration, event["ease"] as? String ?: "Linear",
                    order++
                )
            )
        }
        recolorEvents.sortWith(compareBy<RecolorEvent>({ it.time }, { it.order }))
    }

    private fun configFrom(map: Map<String, Any?>, startFloor: Int, triggerTime: Double): Config {
        val c1 = (map["trackColor"] as? String)?.takeIf { it.isNotBlank() } ?: defaultTrackColor
        val c2 = (map["secondaryTrackColor"] as? String)?.takeIf { it.isNotBlank() } ?: defaultSecondaryColor
        return Config(
            style = (map["trackStyle"] as? String)?.takeIf { it.isNotBlank() } ?: defaultConfig.style,
            type = (map["trackColorType"] as? String)?.takeIf { it.isNotBlank() } ?: defaultConfig.type,
            color1 = parseRgb(c1),
            color2 = parseRgb(c2),
            pulse = (map["trackColorPulse"] as? String)?.takeIf { it.isNotBlank() } ?: defaultConfig.pulse,
            animDuration = ((map["trackColorAnimDuration"] as? Number)?.toDouble() ?: defaultConfig.animDuration).takeIf { it > 0 } ?: 2.0,
            pulseLength = (map["trackPulseLength"] as? Number)?.toInt() ?: defaultConfig.pulseLength,
            alpha = parseAlpha(c1),
            startFloor = startFloor,
            triggerTime = triggerTime
        )
    }

    private fun mergeConfig(map: Map<String, Any?>, floor: Int, time: Double): Config {
        val base = configs.getOrNull(floor)
        val c1 = (map["trackColor"] as? String)?.let { parseRgb(it) } ?: base?.color1 ?: defaultConfig.color1
        val c2 = (map["secondaryTrackColor"] as? String)?.let { parseRgb(it) } ?: base?.color2 ?: defaultConfig.color2
        return Config(
            style = (map["trackStyle"] as? String) ?: base?.style ?: defaultConfig.style,
            type = (map["trackColorType"] as? String) ?: base?.type ?: defaultConfig.type,
            color1 = c1,
            color2 = c2,
            pulse = (map["trackColorPulse"] as? String) ?: base?.pulse ?: defaultConfig.pulse,
            animDuration = ((map["trackColorAnimDuration"] as? Number)?.toDouble() ?: base?.animDuration ?: defaultConfig.animDuration).takeIf { it > 0 } ?: 2.0,
            pulseLength = (map["trackPulseLength"] as? Number)?.toInt() ?: base?.pulseLength ?: defaultConfig.pulseLength,
            alpha = (map["trackColor"] as? String)?.let { parseAlpha(it) } ?: base?.alpha ?: 1.0,
            startFloor = floor,
            triggerTime = 0.0
        )
    }

    // ── Runtime ─────────────────────────────────────────────────────────────

    fun reset() {
        fades.clear()
        recolorCursor = 0
        for (i in 0 until chart.count) {
            configs[i] = shifts.getOrElse(influencing[i]) { defaultConfig }
        }
    }

    /** Applies RecolorTrack events in time order. */
    fun applyAllUpTo(time: Double) {
        while (recolorCursor < recolorEvents.size && recolorEvents[recolorCursor].time <= time) {
            applyRecolorEvent(recolorEvents[recolorCursor], recolorEvents[recolorCursor].time)
            recolorCursor++
        }
    }

    fun applyRecolorTrigger(event: Map<String, Any?>, time: Double) {
        val floor = (event["floor"] as? Number)?.toInt()?.coerceIn(0, chart.count - 1) ?: 0
        val start = relativeTo(event["startTile"], floor)
        val end = relativeTo(event["endTile"], floor)
        val gap = (event["gapLength"] as? Number)?.toInt() ?: 0
        val cfg = mergeConfig(event, floor, time)
        val bpm = chart.tileBPM.getOrElse(floor) { 100.0 }
        val duration = ((event["duration"] as? Number)?.toDouble() ?: 0.0) * 60.0 / bpm
        applyRecolorEvent(
            RecolorEvent(
                time, min(start, end), max(start, end), gap, cfg, duration,
                event["ease"] as? String ?: "Linear"
            ),
            time
        )
    }

    private fun applyRecolorEvent(event: RecolorEvent, now: Double) {
        var i = event.start
        while (i <= event.end) {
            if (i in 0 until chart.count) {
                val prevFade = fades[i]
                val prev = getColor(i, now)
                val fromFill = prevFade?.toFill ?: prev.fill
                val fromBg = prevFade?.toBg ?: prev.bg
                configs[i] = event.config
                val target = render(event.config, i, now)
                if (event.duration > 0 && (event.config.type == "Single" || event.config.type == "Stripes")) {
                    fades[i] = Fade(
                        fromFill = fromFill,
                        fromBg = fromBg,
                        toFill = target.fill,
                        toBg = target.bg,
                        start = now,
                        duration = event.duration,
                        ease = event.ease
                    )
                } else {
                    fades.remove(i)
                }
            }
            i += 1 + event.gap
        }
    }

    fun getColor(index: Int, time: Double): RenderedTileColor {
        if (index !in 0 until chart.count) {
            return render(defaultConfig, index, time)
        }
        val cfg = configs[index] ?: defaultConfig
        var rendered = render(cfg, index, time)
        val fade = fades[index]
        if (fade != null) {
            val p = ((time - fade.start) / fade.duration).coerceIn(0.0, 1.0)
            if (p >= 1.0) {
                fades.remove(index)
            } else {
                val e = com.adoktl.math.EasingFunctions.getFriendly(fade.ease)(p)
                rendered = RenderedTileColor(
                    mix(fade.fromFill, fade.toFill, e),
                    mix(fade.fromBg, fade.toBg, e),
                    rendered.opacity,
                    rendered.style
                )
            }
        }
        return rendered
    }

    // ── Rendering ───────────────────────────────────────────────────────────

    private fun render(cfg: Config, floor: Int, time: Double): RenderedTileColor {
        val percent = pulsePercent(cfg, time, floor)
        val fill = when (cfg.type) {
            "Stripes" -> if (percent < 0.5) cfg.color1 else cfg.color2
            "Glow" -> mix(cfg.color1, cfg.color2, 1.0 - abs(1.0 - 2.0 * percent))
            "Blink" -> mix(cfg.color1, cfg.color2, percent)
            "Switch" -> if (percent < 0.5) cfg.color1 else cfg.color2
            "Rainbow" -> rainbow(cfg.color1, percent)
            "Volume" -> cfg.color1
            else -> cfg.color1
        }
        val (fg, bg) = when (cfg.style) {
            "Neon" -> 0x000000 to fill
            "NeonLight" -> mix(fill, 0x000000, 0.5) to fill
            "Basic" -> fill to 0x000000
            "Gems" -> fill to mix(fill, 0x000000, 0.3)
            "Minimal" -> fill to fill
            else -> fill to mix(fill, 0x000000, 0.3)
        }
        return RenderedTileColor(fg, bg, cfg.alpha, cfg.style)
    }

    private fun pulsePercent(cfg: Config, time: Double, floor: Int): Double {
        if (cfg.type == "Stripes") {
            return if (((floor - cfg.startFloor) % 2 + 2) % 2 == 1) 1.0 else 0.0
        }
        val length = max(0.001, cfg.animDuration)
        return when (cfg.pulse) {
            "Forward" -> {
                val t = fmod(time - cfg.triggerTime, length) / length
                val f = fmod((floor - cfg.startFloor).toDouble(), cfg.pulseLength.toDouble()) / cfg.pulseLength
                fmod(t - f, 1.0)
            }
            "Backward" -> {
                val t = fmod(time - cfg.triggerTime, length) / length
                val f = fmod((floor - cfg.startFloor).toDouble(), cfg.pulseLength.toDouble()) / cfg.pulseLength
                fmod(t + f, 1.0)
            }
            else -> fmod(time - cfg.triggerTime, length) / length
        }
    }

    private fun relativeTo(input: Any?, thisFloor: Int): Int {
        val total = chart.count
        val result: Double = when {
            input is List<*> && input.size >= 2 -> {
                val offset = (input[0] as? Number)?.toDouble() ?: 0.0
                when (val rel = input[1]) {
                    "Start", 1, 1.0 -> offset
                    "End", 2, 2.0 -> (total - 1) + offset
                    else -> thisFloor + offset
                }
            }
            input is String -> {
                val replaced = input.replace("Start", "0")
                    .replace("ThisTile", thisFloor.toString())
                    .replace("End", (total - 1).toString())
                replaced.toDoubleOrNull() ?: 0.0
            }
            input is Number -> input.toDouble()
            else -> 0.0
        }
        return result.coerceIn(0.0, (total - 1).toDouble()).toInt()
    }

    // ── Color math ──────────────────────────────────────────────────────────

    private fun parseRgb(hex: String): Int {
        var text = hex.trim().removePrefix("#").removePrefix("0x")
        if (text.length == 3) text = text.map { "$it$it" }.joinToString("")
        val rgb = text.take(6).toIntOrNull(16) ?: 0xFFFFFF
        return rgb and 0xFFFFFF
    }

    private fun parseAlpha(hex: String): Double {
        val text = hex.trim().removePrefix("#").removePrefix("0x")
        if (text.length >= 8) {
            val a = text.substring(6, 8).toIntOrNull(16) ?: 255
            return a / 255.0
        }
        return 1.0
    }

    private fun mix(a: Int, b: Int, t: Double): Int {
        val ar = (a shr 16) and 0xFF
        val ag = (a shr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b shr 16) and 0xFF
        val bg = (b shr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * t).roundToInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * t).roundToInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * t).roundToInt().coerceIn(0, 255)
        return (r shl 16) or (g shl 8) or bl
    }

    /** Port of TileColorManager._rainbow. */
    private fun rainbow(color: Int, percent: Double): Int {
        val cr = (color shr 16) and 0xFF
        val cg = (color shr 8) and 0xFF
        val cb = color and 0xFF
        var maxKey = 'R'
        var minKey = 'R'
        if (cg > cr) maxKey = 'G'
        if (cb > if (maxKey == 'R') cr else cg) maxKey = 'B'
        if (cg < cr) minKey = 'G'
        if (cb < if (minKey == 'R') cr else cg) minKey = 'B'
        val maxVal = when (maxKey) { 'R' -> cr; 'G' -> cg; else -> cb }
        val minVal = when (minKey) { 'R' -> cr; 'G' -> cg; else -> cb }
        if (maxVal == minVal) return color
        val deal = when ("$maxKey$minKey") {
            "RB" -> Triple('G', 1, 0.0)
            "GB" -> Triple('R', -1, 0.16666666)
            "GR" -> Triple('B', 1, 0.3333333333)
            "BR" -> Triple('G', -1, 0.5)
            "BG" -> Triple('R', 1, 0.66666666666)
            else -> Triple('B', -1, 0.83333333333)
        }
        val range = maxVal - minVal
        val dealVal = when (deal.first) { 'R' -> cr; 'G' -> cg; else -> cb }
        var per = if (deal.second == 1) {
            deal.third + (dealVal - minVal).toDouble() / range / 6.0
        } else {
            deal.third + (maxVal - dealVal).toDouble() / range / 6.0
        }
        per = fmod(per + percent, 1.0)
        val base = minVal.toDouble()
        val rr = base + range * rChange(per)
        val gg = base + range * gChange(per)
        val bb = base + range * bChange(per)
        return (rr.roundToInt().coerceIn(0, 255) shl 16) or
            (gg.roundToInt().coerceIn(0, 255) shl 8) or
            bb.roundToInt().coerceIn(0, 255)
    }

    private val sixth = doubleArrayOf(1.0 / 6, 1.0 / 3, 1.0 / 2, 2.0 / 3, 5.0 / 6)

    private fun rChange(p: Double): Double = when {
        p > 0 && p < sixth[0] -> 1.0
        p < sixth[1] -> 1.0 - (p - sixth[0]) / sixth[0]
        p < sixth[3] -> 0.0
        p < sixth[4] -> (p - sixth[3]) / sixth[0]
        else -> 1.0
    }

    private fun gChange(p: Double): Double = when {
        p > 0 && p < sixth[0] -> p / sixth[0]
        p < sixth[2] -> 1.0
        p < sixth[3] -> 1.0 - (p - sixth[2]) / sixth[0]
        else -> 0.0
    }

    private fun bChange(p: Double): Double = when {
        p > 0 && p < sixth[1] -> 0.0
        p < sixth[2] -> (p - sixth[1]) / sixth[0]
        p < sixth[4] -> 1.0
        else -> 1.0 - (p - sixth[4]) / sixth[0]
    }

    private fun fmod(a: Double, b: Double): Double = a - b * floor(a / b)
}
