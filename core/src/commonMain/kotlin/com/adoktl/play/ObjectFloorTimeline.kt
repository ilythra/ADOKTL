package com.adoktl.play

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** Evaluated look of an `AddObject` (`objectType = "Floor"`) decoration at `time`. */
data class FloorObjectRender(
    val angle: Double,
    val midspin: Boolean,
    val style: String,
    val color: Int,
    val bgColor: Int,
    val iconType: Int,
    val iconAngle: Float,
    val iconScale: Float,
    val colorAlpha: Float = 1f,
    val glowEnabled: Boolean = false,
    val glowColor: Int = 0xFFFFFFFF.toInt(),
    val iconOutline: Boolean = false
)

/**
 * Independent timelines for an `AddObject` (`objectType = "Floor"`) decoration, matching
 * ADOUAC `ObjectFloors.cs`: color/style/icon updates never truncate ongoing `trackAngle` or
 * `trackIconAngle` tweens.
 */
internal class ObjectFloorTrack(
    initial: State
) {
    data class State(
        val style: String = "Standard",
        val colorType: String = "Single",
        val color1: Int = 0xFFDEBB7B.toInt(),
        val color2: Int = 0xFFFFFFFF.toInt(),
        val animDuration: Double = 2.0,
        val trackAngle: Double = 180.0,
        val midspin: Boolean = false,
        val iconName: String = "None",
        val redSwirl: Boolean = false,
        val iconAngleDeg: Double = 0.0,
        val iconFlipped: Boolean = false,
        val iconOutlines: Boolean = false,
        val graySetSpeedIcon: Boolean = false,
        val setSpeedIconBpm: Double = 100.0,
        val pitch: Double = 1.0,
        val glowEnabled: Boolean = false,
        val glowColor: Int = 0xFFFFFFFF.toInt()
    )

    private data class ColorKey(
        val start: Double,
        val duration: Double,
        val ease: (Double) -> Double,
        val fromType: String,
        val fromC1: Int,
        val fromC2: Int,
        val toType: String,
        val toC1: Int,
        val toC2: Int,
        val animDuration: Double
    )

    private data class ScalarKey(
        val start: Double,
        val duration: Double,
        val ease: (Double) -> Double,
        val from: Double,
        val to: Double
    )

    private data class StepKey<T>(
        val start: Double,
        val value: T
    )

    private val initialState = initial
    private var curColorType = initial.colorType
    private var curColor1 = initial.color1
    private var curColor2 = initial.color2
    private var curAnimDuration = initial.animDuration
    private var curAngle = initial.trackAngle
    private var curIconAngle = initial.iconAngleDeg
    private var curGlowColor = initial.glowColor

    private val colorKeys = ArrayList<ColorKey>()
    private val angleKeys = ArrayList<ScalarKey>()
    private val iconAngleKeys = ArrayList<ScalarKey>()
    private val styleSteps = ArrayList<StepKey<String>>()
    private val midspinSteps = ArrayList<StepKey<Boolean>>()
    private val iconSteps = ArrayList<StepKey<String>>()
    private val redSwirlSteps = ArrayList<StepKey<Boolean>>()
    private val flippedSteps = ArrayList<StepKey<Boolean>>()
    private val glowEnabledSteps = ArrayList<StepKey<Boolean>>()
    private val iconOutlineSteps = ArrayList<StepKey<Boolean>>()
    private val graySetSpeedIconSteps = ArrayList<StepKey<Boolean>>()
    private val setSpeedIconBpmSteps = ArrayList<StepKey<Double>>()
    private val glowColorKeys = ArrayList<GlowColorKey>()

    private data class GlowColorKey(
        val start: Double,
        val duration: Double,
        val ease: (Double) -> Double,
        val from: Int,
        val to: Int
    )

    fun applySetObject(
        start: Double,
        duration: Double,
        ease: (Double) -> Double,
        ev: Map<String, Any?>,
        pitch: Double = 1.0
    ) {
        val dur = max(0.0, duration)
        if (isEventFieldSet(ev, "trackStyle")) {
            val s = parseStyle(ev["trackStyle"], initialState.style)
            styleSteps.add(StepKey(start, s))
        }
        if (isEventFieldSet(ev, "trackType")) {
            val midspin = parseMidspin(ev["trackType"])
            midspinSteps.add(StepKey(start, midspin))
            if (midspin && !isEventFieldSet(ev, "trackAngle")) {
                angleKeys.add(ScalarKey(start, 0.0, ease, curAngle, 360.0))
                curAngle = 360.0
            }
        }
        if (isEventFieldSet(ev, "trackIcon")) {
            iconSteps.add(StepKey(start, parseIconName(ev["trackIcon"])))
            if (!isEventFieldSet(ev, "trackSetSpeedIconBpm")) {
                setSpeedIconBpmSteps.add(StepKey(start, 100.0))
            }
        }
        if (isEventFieldSet(ev, "trackSetSpeedIconBpm")) {
            val bpmVal = (ev["trackSetSpeedIconBpm"] as? Number)?.toDouble() ?: 100.0
            setSpeedIconBpmSteps.add(StepKey(start, bpmVal))
        }
        if (isEventFieldSet(ev, "trackRedSwirl")) {
            redSwirlSteps.add(StepKey(start, isEnabled(ev["trackRedSwirl"], initialState.redSwirl)))
        }
        if (isEventFieldSet(ev, "trackIconFlipped")) {
            flippedSteps.add(StepKey(start, isEnabled(ev["trackIconFlipped"], initialState.iconFlipped)))
        }
        if (isEventFieldSet(ev, "trackGraySetSpeedIcon") || isEventFieldSet(ev, "graySetSpeedIcon")) {
            val rawGray = if (isEventFieldSet(ev, "trackGraySetSpeedIcon")) ev["trackGraySetSpeedIcon"] else ev["graySetSpeedIcon"]
            graySetSpeedIconSteps.add(StepKey(start, isEnabled(rawGray, initialState.graySetSpeedIcon)))
        }
        if (isEventFieldSet(ev, "trackIconOutlines") || isEventFieldSet(ev, "floorIconOutlines")) {
            val rawOutline = if (isEventFieldSet(ev, "trackIconOutlines")) ev["trackIconOutlines"] else ev["floorIconOutlines"]
            iconOutlineSteps.add(StepKey(start, isEnabled(rawOutline, initialState.iconOutlines)))
        }

        val usedType = isEventFieldSet(ev, "trackColorType")
        val usedC1 = isEventFieldSet(ev, "trackColor")
        val usedC2 = isEventFieldSet(ev, "secondaryTrackColor")
        val usedAnim = isEventFieldSet(ev, "trackColorAnimDuration")
        if (usedType || usedC1 || usedC2 || usedAnim) {
            val fromType = curColorType
            val fromC1 = curColor1
            val fromC2 = curColor2
            if (usedType) curColorType = parseColorType(ev["trackColorType"], curColorType)
            if (usedC1) curColor1 = ColorUtil.parse(ev["trackColor"] as? String ?: "debb7b")
            if (usedC2) curColor2 = ColorUtil.parse(ev["secondaryTrackColor"] as? String ?: "ffffff")
            if (usedAnim) {
                val rawAnim = ((ev["trackColorAnimDuration"] as? Number)?.toDouble() ?: (curAnimDuration * pitch))
                curAnimDuration = (rawAnim / max(0.1, pitch)).coerceAtLeast(0.01)
            }
            colorKeys.add(
                ColorKey(
                    start = start,
                    duration = dur,
                    ease = ease,
                    fromType = fromType,
                    fromC1 = fromC1,
                    fromC2 = fromC2,
                    toType = curColorType,
                    toC1 = curColor1,
                    toC2 = curColor2,
                    animDuration = curAnimDuration
                )
            )
        }

        if (isEventFieldSet(ev, "trackAngle")) {
            val nextAngle = (ev["trackAngle"] as? Number)?.toDouble() ?: curAngle
            angleKeys.add(ScalarKey(start, dur, ease, curAngle, nextAngle))
            curAngle = nextAngle
        }
        if (isEventFieldSet(ev, "trackIconAngle")) {
            val nextIconAngle = (ev["trackIconAngle"] as? Number)?.toDouble() ?: curIconAngle
            iconAngleKeys.add(ScalarKey(start, dur, ease, curIconAngle, nextIconAngle))
            curIconAngle = nextIconAngle
        }
        if (isEventFieldSet(ev, "trackGlowEnabled")) {
            glowEnabledSteps.add(StepKey(start, isEnabled(ev["trackGlowEnabled"], initialState.glowEnabled)))
        }
        if (isEventFieldSet(ev, "trackGlowColor")) {
            val nextGlow = ColorUtil.parse(ev["trackGlowColor"] as? String ?: "ffffff")
            glowColorKeys.add(GlowColorKey(start, dur, ease, curGlowColor, nextGlow))
            curGlowColor = nextGlow
        }
    }

    fun evaluate(t: Double): FloorObjectRender {
        val style = evalStep(styleSteps, t, initialState.style)
        val midspin = evalStep(midspinSteps, t, initialState.midspin)
        val iconName = evalStep(iconSteps, t, initialState.iconName)
        val redSwirl = evalStep(redSwirlSteps, t, initialState.redSwirl)
        val iconFlipped = evalStep(flippedSteps, t, initialState.iconFlipped)
        val iconOutlineEnabled = evalStep(iconOutlineSteps, t, initialState.iconOutlines)
        val glowEnabled = evalStep(glowEnabledSteps, t, initialState.glowEnabled)
        val trackAngle = evalScalar(angleKeys, t, initialState.trackAngle)
        val iconAngleDeg = evalScalar(iconAngleKeys, t, initialState.iconAngleDeg)

        val ckIdx = lastIndexBefore(colorKeys.size, t) { colorKeys[it].start }
        val baseFillArgb = if (ckIdx < 0) {
            evalFill(initialState.colorType, initialState.color1, initialState.color2, initialState.animDuration, t)
        } else {
            val k = colorKeys[ckIdx]
            val targetFill = evalFill(k.toType, k.toC1, k.toC2, k.animDuration, t)
            if (k.duration <= 0.0 || t >= k.start + k.duration) {
                targetFill
            } else {
                val p = k.ease(((t - k.start) / k.duration).coerceIn(0.0, 1.0))
                val fromFill = evalFill(k.fromType, k.fromC1, k.fromC2, k.animDuration, t)
                mixArgb(fromFill, targetFill, p)
            }
        }
        val colorAlpha = ((baseFillArgb ushr 24) and 0xFF) / 255f
        val baseFill = baseFillArgb and 0xFFFFFF

        val glowColor = run {
            val gkIdx = lastIndexBefore(glowColorKeys.size, t) { glowColorKeys[it].start }
            if (gkIdx < 0) initialState.glowColor else {
                val gk = glowColorKeys[gkIdx]
                if (gk.duration <= 0.0 || t >= gk.start + gk.duration) gk.to
                else mixArgb(gk.from, gk.to, gk.ease(((t - gk.start) / gk.duration).coerceIn(0.0, 1.0)))
            }
        }

        val (fg, bg) = when (style) {
            "Neon" -> 0x000000 to baseFill
            "NeonLight" -> mixRgb(baseFill, 0x000000, 0.5) to baseFill
            "Basic" -> baseFill to 0x000000
            "Gems" -> baseFill to mixRgb(baseFill, 0x000000, 0.3)
            "Minimal" -> baseFill to baseFill
            else -> baseFill to mixRgb(baseFill, 0x000000, 0.3)
        }
        val mappedIcon = mapIcon(iconName, redSwirl)
        val gray = evalStep(graySetSpeedIconSteps, t, initialState.graySetSpeedIcon) && FloorIconResolver.isSpeedIcon(mappedIcon)
        val iconType = when {
            gray -> FloorIconResolver.toGraySpeedIcon(mappedIcon)
            FloorIconResolver.isSpeedIcon(mappedIcon) -> {
                val bpm = evalStep(setSpeedIconBpmSteps, t, initialState.setSpeedIconBpm).coerceAtLeast(1e-3)
                val beat = (60.0 / bpm) / initialState.pitch
                val period = beat * 2.0
                val phase = ((t % period) + period) % period
                if (phase < beat) FloorIconResolver.toSpeedBeat2(mappedIcon) else mappedIcon
            }
            else -> mappedIcon
        }
        val scaleAbs = FloorIconResolver.scaleForType(iconType)
        return FloorObjectRender(
            angle = if (midspin) -180.0 else 180.0 - trackAngle,
            midspin = midspin,
            style = style,
            color = 0xFF000000.toInt() or fg,
            bgColor = 0xFF000000.toInt() or bg,
            iconType = iconType,
            iconAngle = (iconAngleDeg * PI / 180.0).toFloat(),
            iconScale = if (iconFlipped) -scaleAbs else scaleAbs,
            colorAlpha = colorAlpha,
            glowEnabled = glowEnabled,
            glowColor = glowColor,
            iconOutline = iconOutlineEnabled && iconType != 1 && !gray
        )
    }

    private fun evalFill(colorType: String, color1: Int, color2: Int, animDuration: Double, t: Double): Int {
        val dur = max(0.01, animDuration)
        val rawP = ((t % dur) + dur) % dur / dur
        return when (colorType) {
            "Glow" -> mixArgb(color1, color2, 1.0 - abs(1.0 - 2.0 * rawP))
            "Blink" -> mixArgb(color1, color2, rawP)
            "Switch" -> if (rawP < 0.5) color1 else color2
            "Rainbow" -> rainbowArgb(color1, rawP)
            else -> color1
        }
    }

    private fun <T> evalStep(steps: List<StepKey<T>>, t: Double, initial: T): T {
        val k = lastIndexBefore(steps.size, t) { steps[it].start }
        return if (k < 0) initial else steps[k].value
    }

    private fun evalScalar(keys: List<ScalarKey>, t: Double, initial: Double): Double {
        val k = lastIndexBefore(keys.size, t) { keys[it].start }
        if (k < 0) return initial
        val kf = keys[k]
        if (kf.duration <= 0.0 || t >= kf.start + kf.duration) return kf.to
        val p = kf.ease(((t - kf.start) / kf.duration).coerceIn(0.0, 1.0))
        return kf.from + (kf.to - kf.from) * p
    }

    private inline fun lastIndexBefore(size: Int, t: Double, startAt: (Int) -> Double): Int {
        var lo = 0
        var hi = size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (startAt(mid) <= t) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return found
    }

    companion object {
        private val STYLE_NAMES = listOf("Standard", "Neon", "NeonLight", "Basic", "Gems", "Minimal")
        private val COLOR_TYPE_NAMES = listOf("Single", "Glow", "Blink", "Switch", "Rainbow", "Volume")
        private val ICON_NAMES = listOf(
            "None", "Snail", "DoubleSnail", "Rabbit", "DoubleRabbit",
            "Swirl", "Checkpoint", "HoldArrowShort", "HoldArrowLong",
            "HoldReleaseShort", "HoldReleaseLong", "MultiPlanetTwo",
            "MultiPlanetThreeMore", "Portal"
        )

        fun initialFromRaw(raw: Map<String, Any?>, pitch: Double = 1.0): ObjectFloorTrack {
            val midspin = parseMidspin(raw["trackType"])
            val rawAnim = (raw["trackColorAnimDuration"] as? Number)?.toDouble() ?: 2.0
            val state = State(
                style = parseStyle(raw["trackStyle"], "Standard"),
                colorType = parseColorType(raw["trackColorType"], "Single"),
                color1 = ColorUtil.parse(raw["trackColor"] as? String ?: "debb7b"),
                color2 = ColorUtil.parse(raw["secondaryTrackColor"] as? String ?: "ffffff"),
                animDuration = (rawAnim / max(0.1, pitch)).coerceAtLeast(0.01),
                // scrDecoration.Setup forces SetFloorMidspin -> SetFloorAngle(360f) when trackType is Midspin.
                trackAngle = if (midspin) 360.0 else ((raw["trackAngle"] as? Number)?.toDouble() ?: 180.0),
                midspin = midspin,
                iconName = parseIconName(raw["trackIcon"]),
                redSwirl = isEnabled(raw["trackRedSwirl"], false),
                iconAngleDeg = (raw["trackIconAngle"] as? Number)?.toDouble() ?: 0.0,
                iconFlipped = isEnabled(raw["trackIconFlipped"], false),
                iconOutlines = isEnabled(raw["trackIconOutlines"] ?: raw["floorIconOutlines"], false),
                graySetSpeedIcon = isEnabled(raw["trackGraySetSpeedIcon"] ?: raw["graySetSpeedIcon"], false),
                setSpeedIconBpm = (raw["trackSetSpeedIconBpm"] as? Number)?.toDouble() ?: 100.0,
                pitch = max(0.1, pitch),
                glowEnabled = isEnabled(raw["trackGlowEnabled"], false),
                glowColor = ColorUtil.parse(raw["trackGlowColor"] as? String ?: "ffffff")
            )
            return ObjectFloorTrack(state)
        }

        private fun parseStyle(raw: Any?, fallback: String): String = when (raw) {
            is String -> raw.ifBlank { fallback }
            is Number -> STYLE_NAMES.getOrElse(raw.toInt()) { fallback }
            else -> fallback
        }

        private fun parseColorType(raw: Any?, fallback: String): String = when (raw) {
            is String -> raw.ifBlank { fallback }
            is Number -> COLOR_TYPE_NAMES.getOrElse(raw.toInt()) { fallback }
            else -> fallback
        }

        private fun parseIconName(raw: Any?): String = when (raw) {
            is String -> raw.ifBlank { "None" }
            is Number -> ICON_NAMES.getOrElse(raw.toInt()) { "None" }
            else -> "None"
        }

        private fun parseMidspin(raw: Any?): Boolean = when (raw) {
            is String -> raw.equals("Midspin", ignoreCase = true)
            is Number -> raw.toInt() == 1
            else -> false
        }

        private fun mapIcon(name: String, redSwirl: Boolean): Int = when (name) {
            "Swirl" -> if (redSwirl) 7 else 5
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

        private fun mixArgb(a: Int, b: Int, t: Double): Int {
            val k = t.coerceIn(0.0, 1.0)
            val aa = (a ushr 24) and 0xFF
            val ba = (b ushr 24) and 0xFF
            val alpha = (aa + (ba - aa) * k).roundToInt().coerceIn(0, 255)
            return (alpha shl 24) or mixRgb(a, b, k)
        }

        private fun mixRgb(a: Int, b: Int, t: Double): Int {
            val k = t.coerceIn(0.0, 1.0)
            val ar = (a ushr 16) and 0xFF
            val ag = (a ushr 8) and 0xFF
            val ab = a and 0xFF
            val br = (b ushr 16) and 0xFF
            val bg = (b ushr 8) and 0xFF
            val bb = b and 0xFF
            val r = (ar + (br - ar) * k).roundToInt().coerceIn(0, 255)
            val g = (ag + (bg - ag) * k).roundToInt().coerceIn(0, 255)
            val bl = (ab + (bb - ab) * k).roundToInt().coerceIn(0, 255)
            return (r shl 16) or (g shl 8) or bl
        }

        private fun rainbowArgb(color: Int, percent: Double): Int {
            val rgb = rainbowRgb(color and 0xFFFFFF, percent)
            return (color and 0xFF000000.toInt()) or rgb
        }

        private fun rainbowRgb(color: Int, percent: Double): Int {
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
                "GB" -> Triple('R', -1, 1.0 / 6)
                "GR" -> Triple('B', 1, 1.0 / 3)
                "BR" -> Triple('G', -1, 0.5)
                "BG" -> Triple('R', 1, 2.0 / 3)
                else -> Triple('B', -1, 5.0 / 6)
            }
            val range = maxVal - minVal
            val dealVal = when (deal.first) { 'R' -> cr; 'G' -> cg; else -> cb }
            val basePer = if (deal.second == 1) {
                deal.third + (dealVal - minVal).toDouble() / range / 6.0
            } else {
                deal.third + (maxVal - dealVal).toDouble() / range / 6.0
            }
            val per = (basePer + percent) - floor(basePer + percent)
            val base = minVal.toDouble()
            val rr = base + range * rChange(per)
            val gg = base + range * gChange(per)
            val bb = base + range * bChange(per)
            return (rr.roundToInt().coerceIn(0, 255) shl 16) or
                (gg.roundToInt().coerceIn(0, 255) shl 8) or
                bb.roundToInt().coerceIn(0, 255)
        }

        private const val S1 = 1.0 / 6
        private const val S2 = 1.0 / 3
        private const val S3 = 1.0 / 2
        private const val S4 = 2.0 / 3
        private const val S5 = 5.0 / 6

        private fun rChange(p: Double): Double = when {
            p > 0 && p < S1 -> 1.0
            p < S2 -> 1.0 - (p - S1) / S1
            p < S4 -> 0.0
            p < S5 -> (p - S4) / S1
            else -> 1.0
        }

        private fun gChange(p: Double): Double = when {
            p > 0 && p < S1 -> p / S1
            p < S3 -> 1.0
            p < S4 -> 1.0 - (p - S3) / S1
            else -> 0.0
        }

        private fun bChange(p: Double): Double = when {
            p > 0 && p < S2 -> 0.0
            p < S3 -> (p - S2) / S1
            p < S5 -> 1.0
            else -> 1.0 - (p - S5) / S1
        }
    }
}
