package com.adoktl.play

import com.adoktl.level.LevelData
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

data class BackgroundLayerState(
    val color: Int = 0xFF000000.toInt(),
    val imageIndex: Int = -1,
    val imageColor: Int = 0xFFFFFFFF.toInt(),
    val parallaxX: Float = 1f,
    val parallaxY: Float = 1f,
    val tiled: Boolean = false,
    val fitScreen: Boolean = true,
    val loop: Boolean = false,
    val lockRotation: Boolean = false,
    val smoothing: Boolean = true,
    val scale: Float = 1f,
    val hideDefault: Boolean = false
)

data class ScreenEffectState(
    val background: BackgroundLayerState = BackgroundLayerState(),
    val defaultBackground: Boolean = true,
    val defaultTile: Boolean = true,
    val defaultTileColor: Int = 0xFF101121.toInt(),
    val defaultShapesType: String = "Default",
    val defaultShapeColor: Int = 0xFFFFFFFF.toInt(),
    val flashBack: Int = 0,
    val flashFront: Int = 0,
    val bloom: Boolean = false,
    val bloomThreshold: Float = 0.75f,
    val bloomIntensity: Float = 0.5f,
    val bloomColor: Int = 0xFFFFFFFF.toInt(),
    val hallOfMirrors: Boolean = false,
    val tileX: Float = 1f,
    val tileY: Float = 1f,
    val scroll: Boolean = false,
    val scrollX: Float = 0f,
    val scrollY: Float = 0f,
    val shakeX: Float = 0f,
    val shakeY: Float = 0f
)

/**
 * Pure time-indexed screen & background effects timeline, ported from ADOUAC `ScreenTimeline.cs`.
 * Handles `CustomBackground`, `Flash` (foreground + background + legacyFlash), `Bloom`,
 * `HallOfMirrors`, `ScreenTile`, `ScreenScroll`, `SetFrameRate`, and deterministic `ShakeScreen`.
 */
class ScreenTimeline private constructor(
    val legacyFlash: Boolean,
    val showDefaultBackground: Boolean,
    val defaultTile: Boolean,
    val defaultTileColor: Int,
    val defaultShapesType: String,
    val defaultShapeColor: Int,
    val usesHallOfMirrors: Boolean,
    val usesBloom: Boolean,
    private val pitch: Double,
    private val endTime: Double,
    private val backgroundTimes: DoubleArray,
    private val backgrounds: Array<BackgroundLayerState>,
    private val flashBack: List<FlashKey>,
    private val flashFront: List<FlashKey>,
    private val bloomTimes: DoubleArray,
    private val bloomEnabled: BooleanArray,
    private val bloomChannels: Array<List<ScalarKey>>,
    private val homTimes: DoubleArray,
    private val homEnabled: BooleanArray,
    private val tileChannels: Array<List<ScalarKey>>,
    private val scrollSteps: List<ScrollStep>,
    private val frameRateSteps: List<FrameRateStep>,
    private val shakes: List<ShakePath>
) {
    private data class ScalarKey(
        val start: Double,
        val duration: Double,
        val ease: (Double) -> Double,
        val from: Float,
        val to: Float
    )

    private data class FlashKey(
        val start: Double,
        val duration: Double,
        val ease: (Double) -> Double,
        val fromR: Float, val fromG: Float, val fromB: Float, val fromA: Float,
        val toR: Float, val toG: Float, val toB: Float, val toA: Float,
        val foreground: Boolean
    )

    private data class ScrollStep(
        val start: Double,
        val speedX: Float,
        val speedY: Float,
        val baseX: Float,
        val baseY: Float
    )

    private data class FrameRateStep(
        val start: Double,
        val enabled: Boolean,
        val period: Double
    )

    private class ShakePath(
        val start: Double,
        val duration: Double,
        val multiplierMode: Int,
        val multiplierEase: (Double) -> Double,
        val x: FloatArray,
        val y: FloatArray,
        val ends: DoubleArray
    )

    fun evaluate(time: Double): ScreenEffectState {
        val bgIdx = lastStarted(backgroundTimes, time).coerceAtLeast(0)
        val bg = backgrounds[bgIdx]
        val defaultBg = bg.imageIndex < 0 && showDefaultBackground && !bg.hideDefault

        var fBack = 0
        var fFront = 0
        if (legacyFlash) {
            val (c, isFg) = evalFlash(flashBack, time)
            if (isFg) fFront = c else fBack = c
        } else {
            fBack = evalFlash(flashBack, time).first
            fFront = evalFlash(flashFront, time).first
        }

        if (time >= endTime) {
            val k = (time - endTime) / (END_FLASH_SECONDS * pitch)
            if (k in 0.0..1.0) {
                val endA = END_FLASH_ALPHA * (1f - k.toFloat())
                fFront = alphaOver(packArgb(1f, 1f, 1f, endA), fFront)
            }
        }

        val bloomIdx = lastStarted(bloomTimes, time)
        val bloomOn = bloomIdx >= 0 && bloomEnabled[bloomIdx]
        val bThresh = evalScalar(bloomChannels[0], time, INITIAL_BLOOM_THRESHOLD)
        val bInt = evalScalar(bloomChannels[1], time, INITIAL_BLOOM_INTENSITY)
        val br = evalScalar(bloomChannels[2], time, 1f)
        val bgc = evalScalar(bloomChannels[3], time, 1f)
        val bb = evalScalar(bloomChannels[4], time, 1f)
        val ba = evalScalar(bloomChannels[5], time, 1f)

        val homIdx = lastStarted(homTimes, time)
        val homOn = homIdx >= 0 && homEnabled[homIdx]

        val tx = evalScalar(tileChannels[0], time, 1f)
        val ty = evalScalar(tileChannels[1], time, 1f)

        var scrollOn = false
        var sx = 0f
        var sy = 0f
        val scIdx = lastStartedScroll(time)
        if (scIdx >= 0) {
            val s = scrollSteps[scIdx]
            scrollOn = s.speedX != 0f || s.speedY != 0f
            val dt = (time - s.start).toFloat()
            sx = s.baseX + s.speedX * dt
            sy = s.baseY + s.speedY * dt
        }

        val (shX, shY) = evalShake(time)

        return ScreenEffectState(
            background = bg,
            defaultBackground = defaultBg,
            defaultTile = defaultTile,
            defaultTileColor = defaultTileColor,
            defaultShapesType = defaultShapesType,
            defaultShapeColor = defaultShapeColor,
            flashBack = fBack,
            flashFront = fFront,
            bloom = bloomOn,
            bloomThreshold = bThresh,
            bloomIntensity = bInt,
            bloomColor = packArgb(br, bgc, bb, ba),
            hallOfMirrors = homOn,
            tileX = tx,
            tileY = ty,
            scroll = scrollOn,
            scrollX = sx,
            scrollY = sy,
            shakeX = shX,
            shakeY = shY
        )
    }

    /** Returns quantized visual timestamp when `SetFrameRate` is active at `time`. */
    fun frameTime(time: Double): Double {
        var lo = 0
        var hi = frameRateSteps.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (frameRateSteps[mid].start <= time) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (found < 0 || !frameRateSteps[found].enabled) return time
        val step = frameRateSteps[found]
        if (step.period <= 0.0) return step.start
        return step.start + floor((time - step.start) / step.period) * step.period
    }

    private fun evalFlash(keys: List<FlashKey>, t: Double): Pair<Int, Boolean> {
        var lo = 0
        var hi = keys.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (keys[mid].start <= t) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (found < 0) return 0 to false
        val k = keys[found]
        val elapsed = t - k.start
        if (k.duration <= 0.0 || elapsed >= k.duration) {
            return packArgb(k.toR, k.toG, k.toB, k.toA) to k.foreground
        }
        val e = k.ease((elapsed / k.duration).coerceIn(0.0, 1.0)).toFloat()
        return packArgb(
            k.fromR + (k.toR - k.fromR) * e,
            k.fromG + (k.toG - k.fromG) * e,
            k.fromB + (k.toB - k.fromB) * e,
            k.fromA + (k.toA - k.fromA) * e
        ) to k.foreground
    }

    private fun evalScalar(keys: List<ScalarKey>, t: Double, initial: Float): Float {
        var lo = 0
        var hi = keys.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (keys[mid].start <= t) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (found < 0) return initial
        val k = keys[found]
        val elapsed = t - k.start
        if (k.duration <= 0.0 || elapsed >= k.duration) return k.to
        val e = k.ease((elapsed / k.duration).coerceIn(0.0, 1.0)).toFloat()
        return k.from + (k.to - k.from) * e
    }

    private fun evalShake(t: Double): Pair<Float, Float> {
        var lo = 0
        var hi = shakes.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (shakes[mid].start <= t) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (found < 0) return 0f to 0f
        val s = shakes[found]
        val elapsed = t - s.start
        if (elapsed < 0.0 || elapsed >= s.duration) return 0f to 0f

        var seg = 0
        while (seg < s.ends.size - 1 && elapsed > s.ends[seg]) seg++
        val segStart = if (seg == 0) 0.0 else s.ends[seg - 1]
        val segLen = s.ends[seg] - segStart
        val p = if (segLen > 1e-9) {
            val uSeg = ((elapsed - segStart) / segLen).coerceIn(0.0, 1.0)
            (1.0 - (1.0 - uSeg) * (1.0 - uSeg)).toFloat()
        } else 1f
        val fx = if (seg == 0) 0f else s.x[seg - 1]
        val fy = if (seg == 0) 0f else s.y[seg - 1]
        var x = fx + (s.x[seg] - fx) * p
        var y = fy + (s.y[seg] - fy) * p

        val u = (elapsed / s.duration).coerceIn(0.0, 1.0)
        val mult = when (s.multiplierMode) {
            1 -> s.multiplierEase(u).toFloat()
            2 -> 1f - s.multiplierEase(u).toFloat()
            3 -> {
                val v = 2f * s.multiplierEase(u).toFloat()
                if (v > 1f) 2f - v else v
            }
            else -> 1f
        }
        x *= mult
        y *= mult
        return x to y
    }

    private fun lastStarted(times: DoubleArray, t: Double): Int {
        var lo = 0
        var hi = times.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (times[mid] <= t) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return found
    }

    private fun lastStartedScroll(t: Double): Int {
        var lo = 0
        var hi = scrollSteps.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (scrollSteps[mid].start <= t) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return found
    }

    companion object {
        private const val INITIAL_BLOOM_THRESHOLD = 0.75f
        private const val INITIAL_BLOOM_INTENSITY = 0.5f
        private const val END_FLASH_ALPHA = 0.4f
        private const val END_FLASH_SECONDS = 0.4

        private val EVENT_TYPES = setOf(
            "CustomBackground", "Flash", "Bloom", "HallOfMirrors",
            "ShakeScreen", "ScreenTile", "ScreenScroll", "SetFrameRate"
        )

        fun build(
            level: LevelData,
            chart: Chart,
            images: MutableList<String> = ArrayList()
        ): ScreenTimeline {
            val settings = level.settings
            val pitch = max(0.1, settings.pitch / 100.0)
            val imageIndex = HashMap<String, Int>()
            for (i in images.indices) imageIndex[images[i]] = i

            fun imgId(file: String?): Int {
                if (file.isNullOrBlank()) return -1
                return imageIndex.getOrPut(file) { images.add(file); images.size - 1 }
            }

            val initialBg = BackgroundLayerState(
                color = (0xFF shl 24) or (ColorUtil.parse(settings.backgroundColor, 0xFF000000.toInt()) and 0xFFFFFF),
                imageIndex = imgId(settings.bgImage),
                imageColor = ColorUtil.parse(settings.bgImageColor, 0xFFFFFFFF.toInt()),
                parallaxX = if (settings.lockRot || settings.bgImage.isBlank()) 1f else (settings.parallax.x / 100.0).toFloat(),
                parallaxY = if (settings.lockRot || settings.bgImage.isBlank()) 1f else (settings.parallax.y / 100.0).toFloat(),
                tiled = settings.bgDisplayMode.equals("Tiled", ignoreCase = true),
                fitScreen = !settings.bgDisplayMode.equals("Unscaled", ignoreCase = true),
                loop = settings.loopBG,
                lockRotation = settings.lockRot,
                smoothing = settings.imageSmoothing,
                scale = settings.scalingRatio / 100f,
                hideDefault = settings.bgVideo.isNotBlank()
            )

            val bgTimes = ArrayList<Double>()
            val bgLayers = ArrayList<BackgroundLayerState>()
            bgTimes.add(Double.NEGATIVE_INFINITY)
            bgLayers.add(initialBg)

            val flashBack = ArrayList<FlashKey>()
            val flashFront = ArrayList<FlashKey>()
            val bloomTimes = ArrayList<Double>()
            val bloomEnabled = ArrayList<Boolean>()
            val bloomCh: Array<MutableList<ScalarKey>> = Array(6) { ArrayList() }
            val homTimes = ArrayList<Double>()
            val homEnabled = ArrayList<Boolean>()
            val tileCh: Array<MutableList<ScalarKey>> = Array(2) { ArrayList() }
            val scrollSteps = ArrayList<ScrollStep>()
            val fpsSteps = ArrayList<FrameRateStep>()
            val shakes = ArrayList<ShakePath>()

            val expanded = EventInstances.expand(level.actions, chart, pitch) { it.eventType in EVENT_TYPES }
                .sortedWith(compareBy<ExpandedEventInstance>({ it.rawStartTime }, { it.fileOrder }))

            var curScroll = ScrollStep(Double.NEGATIVE_INFINITY, 0f, 0f, 0f, 0f)
            var tileX = 1f
            var tileY = 1f
            var bThresh = INITIAL_BLOOM_THRESHOLD
            var bInt = INITIAL_BLOOM_INTENSITY
            var bR = 1f
            var bG = 1f
            var bB = 1f
            var bA = 1f
            var shakeSeed = 0

            for (inst in expanded) {
                val ev = inst.event
                val start = max(inst.rawStartTime, 0.0)
                val duration = ((ev["duration"] as? Number)?.toDouble() ?: 0.0) * inst.secPerBeat
                val ease = resolveEaseFunction(ev["ease"])

                when (inst.eventType) {
                    "CustomBackground" -> {
                        val file = ev["bgImage"] as? String
                        val lockRot = isEnabled(ev["lockRot"], false)
                        val mode = ev["bgDisplayMode"]
                        val tiled = (mode as? String)?.equals("Tiled", ignoreCase = true) == true ||
                            (mode is Number && mode.toInt() == 2)
                        val fit = !((mode as? String)?.equals("Unscaled", ignoreCase = true) == true ||
                            (mode is Number && mode.toInt() == 1))
                        val img = imgId(file)
                        val (px, py) = if (!lockRot && img >= 0) {
                            parseFloatPair(ev["parallax"], 100f, 100f).let { (x, y) -> (x / 100f) to (y / 100f) }
                        } else 1f to 1f
                        bgTimes.add(start)
                        bgLayers.add(
                            BackgroundLayerState(
                                color = (0xFF shl 24) or (ColorUtil.parse(ev["color"] as? String ?: "000000") and 0xFFFFFF),
                                imageIndex = img,
                                imageColor = ColorUtil.parse(ev["imageColor"] as? String ?: "ffffff"),
                                parallaxX = px,
                                parallaxY = py,
                                tiled = tiled,
                                fitScreen = fit,
                                loop = isEnabled(ev["loopBG"], false),
                                lockRotation = lockRot,
                                smoothing = isEnabled(ev["imageSmoothing"], true),
                                scale = ((ev["scalingRatio"] as? Number)?.toFloat() ?: 100f) / 100f,
                                hideDefault = settings.bgVideo.isNotBlank()
                            )
                        )
                    }
                    "Flash" -> {
                        val planeRaw = ev["plane"]
                        val fg = when (planeRaw) {
                            is String -> planeRaw.equals("Foreground", ignoreCase = true) || planeRaw.equals("FG", ignoreCase = true)
                            is Number -> planeRaw.toInt() == 0
                            else -> false
                        }
                        val fc = ColorUtil.parse(ev["startColor"] as? String ?: "ffffff")
                        val tc = ColorUtil.parse(ev["endColor"] as? String ?: "ffffff")
                        val fa = ((ev["startOpacity"] as? Number)?.toFloat() ?: 100f) / 100f
                        val ta = ((ev["endOpacity"] as? Number)?.toFloat() ?: 0f) / 100f
                        val fk = FlashKey(
                            start, max(0.0, duration), ease,
                            ColorUtil.red(fc), ColorUtil.green(fc), ColorUtil.blue(fc), fa,
                            ColorUtil.red(tc), ColorUtil.green(tc), ColorUtil.blue(tc), ta,
                            fg
                        )
                        if (settings.legacyFlash || !fg) flashBack.add(fk) else flashFront.add(fk)
                    }
                    "Bloom" -> {
                        bloomTimes.add(start)
                        bloomEnabled.add(isEnabled(ev["enabled"], true))
                        val tThresh = ((ev["threshold"] as? Number)?.toFloat() ?: 50f) / 100f
                        val tInt = ((ev["intensity"] as? Number)?.toFloat() ?: 100f) / 100f
                        val col = ColorUtil.parse(ev["color"] as? String ?: "ffffff")
                        bThresh = addScalar(bloomCh[0], start, duration, ease, bThresh, tThresh)
                        bInt = addScalar(bloomCh[1], start, duration, ease, bInt, tInt)
                        bR = addScalar(bloomCh[2], start, duration, ease, bR, ColorUtil.red(col))
                        bG = addScalar(bloomCh[3], start, duration, ease, bG, ColorUtil.green(col))
                        bB = addScalar(bloomCh[4], start, duration, ease, bB, ColorUtil.blue(col))
                        bA = addScalar(bloomCh[5], start, duration, ease, bA, ColorUtil.alpha(col))
                    }
                    "HallOfMirrors" -> {
                        homTimes.add(start)
                        homEnabled.add(isEnabled(ev["enabled"], true))
                    }
                    "ScreenTile" -> {
                        val (tx, ty) = parseFloatPair(ev["tile"], 1f, 1f)
                        tileX = addScalar(tileCh[0], start, duration, ease, tileX, tx)
                        tileY = addScalar(tileCh[1], start, duration, ease, tileY, ty)
                    }
                    "ScreenScroll" -> {
                        val (sxRaw, syRaw) = parseFloatPair(ev["scroll"], 0f, 0f)
                        val sx = sxRaw / 100f
                        val sy = syRaw / 100f
                        val wasOn = curScroll.speedX != 0f || curScroll.speedY != 0f
                        val on = sx != 0f || sy != 0f
                        val dt = if (curScroll.start.isInfinite()) 0f else (start - curScroll.start).toFloat()
                        val bx = if (wasOn && on) curScroll.baseX + curScroll.speedX * dt else 0f
                        val by = if (wasOn && on) curScroll.baseY + curScroll.speedY * dt else 0f
                        val next = ScrollStep(start, sx, sy, bx, by)
                        scrollSteps.add(next)
                        curScroll = next
                    }
                    "SetFrameRate" -> {
                        val fps = (ev["frameRate"] as? Number)?.toFloat() ?: 5f
                        fpsSteps.add(
                            FrameRateStep(
                                start = start,
                                enabled = isEnabled(ev["enabled"], true),
                                period = if (fps > 0f) pitch / fps else 0.0
                            )
                        )
                    }
                    "ShakeScreen" -> {
                        if (duration > 0.0) {
                            shakes.add(
                                buildShakePath(
                                    start = start,
                                    duration = duration,
                                    pitch = pitch,
                                    strength = ((ev["strength"] as? Number)?.toFloat() ?: 100f) / 100f,
                                    intensity = ((ev["intensity"] as? Number)?.toFloat() ?: 100f) / 100f,
                                    fadeOut = isEnabled(ev["fadeOut"], true),
                                    easeRaw = ev["ease"],
                                    seed = shakeSeed++
                                )
                            )
                        }
                    }
                }
            }

            val endTime = if (chart.count > 0) chart.tileStartTimes[chart.count - 1] else Double.POSITIVE_INFINITY
            return ScreenTimeline(
                legacyFlash = settings.legacyFlash,
                showDefaultBackground = settings.showDefaultBGIfNoImage,
                defaultTile = settings.showDefaultBGTile,
                defaultTileColor = ColorUtil.parse(settings.defaultBGTileColor, 0xFF101121.toInt()),
                defaultShapesType = settings.defaultBGShapeType,
                defaultShapeColor = ColorUtil.parse(settings.defaultBGShapeColor, 0xFFFFFFFF.toInt()),
                usesHallOfMirrors = homTimes.isNotEmpty(),
                usesBloom = bloomTimes.isNotEmpty(),
                pitch = pitch,
                endTime = endTime,
                backgroundTimes = bgTimes.toDoubleArray(),
                backgrounds = bgLayers.toTypedArray(),
                flashBack = flashBack,
                flashFront = flashFront,
                bloomTimes = bloomTimes.toDoubleArray(),
                bloomEnabled = bloomEnabled.toBooleanArray(),
                bloomChannels = Array(bloomCh.size) { bloomCh[it] },
                homTimes = homTimes.toDoubleArray(),
                homEnabled = homEnabled.toBooleanArray(),
                tileChannels = Array(tileCh.size) { tileCh[it] },
                scrollSteps = scrollSteps,
                frameRateSteps = fpsSteps,
                shakes = shakes
            )
        }

        private fun addScalar(
            list: MutableList<ScalarKey>,
            start: Double,
            duration: Double,
            ease: (Double) -> Double,
            current: Float,
            target: Float
        ): Float {
            list.add(ScalarKey(start, max(0.0, duration), ease, current, target))
            return target
        }

        private fun buildShakePath(
            start: Double,
            duration: Double,
            pitch: Double,
            strength: Float,
            intensity: Float,
            fadeOut: Boolean,
            easeRaw: Any?,
            seed: Int
        ): ShakePath {
            val realDur = (duration / pitch).toFloat()
            val vibrato = (20f * intensity).roundToInt()
            val count = max(2, (vibrato * realDur).toInt())
            val xArr = FloatArray(count)
            val yArr = FloatArray(count)
            val ends = DoubleArray(count)
            val lengths = DoubleArray(count)
            var sum = 0.0
            for (i in 0 until count) {
                lengths[i] = if (fadeOut) (i + 1).toDouble() / count else 1.0 / count
                sum += lengths[i]
            }
            var end = 0.0
            for (i in 0 until count) {
                end += (lengths[i] / sum) * duration
                ends[i] = end
            }
            val rng = Random(seed * 7919 + 17)
            var mag = strength
            val decay = strength / count
            var angle = (rng.nextDouble() * 360.0).toFloat()
            for (i in 0 until count - 1) {
                if (i > 0) angle = angle - 180f + (rng.nextDouble() * 180.0 - 90.0).toFloat()
                val yaw = (rng.nextDouble() * 180.0 - 90.0) * (PI / 180.0)
                val rad = angle * (PI / 180.0)
                xArr[i] = (mag * cos(rad) * cos(yaw)).toFloat()
                yArr[i] = (mag * sin(rad)).toFloat()
                if (fadeOut) mag -= decay
            }
            val name = easeNameOf(easeRaw)
            val easeFn = resolveEaseFunction(easeRaw)
            val mode = when {
                name.equals("Linear", ignoreCase = true) || name.equals("Linear.easeNone", ignoreCase = true) -> 0
                name.startsWith("InOut", ignoreCase = true) || name.endsWith(".easeInOut", ignoreCase = true) -> 3
                name.startsWith("Out", ignoreCase = true) || name.endsWith(".easeOut", ignoreCase = true) -> 2
                else -> 1
            }
            return ShakePath(start, duration, mode, easeFn, xArr, yArr, ends)
        }

        private fun packArgb(r: Float, g: Float, b: Float, a: Float): Int {
            val ai = (a.coerceIn(0f, 1f) * 255f).roundToInt()
            val ri = (r.coerceIn(0f, 1f) * 255f).roundToInt()
            val gi = (g.coerceIn(0f, 1f) * 255f).roundToInt()
            val bi = (b.coerceIn(0f, 1f) * 255f).roundToInt()
            return (ai shl 24) or (ri shl 16) or (gi shl 8) or bi
        }

        private fun alphaOver(top: Int, under: Int): Int {
            val ta = ColorUtil.alpha(top)
            val ua = ColorUtil.alpha(under)
            val a = ta + ua * (1f - ta)
            if (a <= 1e-5f) return 0
            val k = ua * (1f - ta)
            return packArgb(
                (ColorUtil.red(top) * ta + ColorUtil.red(under) * k) / a,
                (ColorUtil.green(top) * ta + ColorUtil.green(under) * k) / a,
                (ColorUtil.blue(top) * ta + ColorUtil.blue(under) * k) / a,
                a
            )
        }
    }
}
