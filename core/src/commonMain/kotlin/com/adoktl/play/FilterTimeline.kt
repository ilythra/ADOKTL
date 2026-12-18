package com.adoktl.play

import com.adoktl.core.json.StringParser
import com.adoktl.level.LevelData
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class FilterPlane {
    Foreground,
    Background
}

enum class FilterSlotKind {
    Filter,
    ScreenTile,
    Bloom,
    ScreenScroll,
    MotionBlur,
    Tunnel,
    Petals
}

/**
 * Last-writer-wins field animation log, ported from ADOUAC `FilterLog.cs`.
 * Supports instantaneous assignments (`SetFilterAdvanced` duration 0 doesn't kill running tweens)
 * and `Kill(complete = true)` truncation of superseded tweens.
 */
class FilterLog(
    private val init0: Float,
    private val init1: Float = 0f,
    private val init2: Float = 0f,
    private val init3: Float = 0f
) {
    private data class Segment(
        val start: Double,
        val duration: Double,
        var end: Double,
        val ease: (Double) -> Double,
        val round: Boolean,
        val f0: Float, val f1: Float, val f2: Float, val f3: Float,
        val t0: Float, val t1: Float, val t2: Float, val t3: Float
    )

    private val segments = ArrayList<Segment>()
    private val maxEnd = ArrayList<Double>()

    val count: Int get() = segments.size

    fun set(start: Double, v0: Float, v1: Float = 0f, v2: Float = 0f, v3: Float = 0f) {
        add(start, 0.0, resolveEaseFunction(null), false, v0, v1, v2, v3, v0, v1, v2, v3)
    }

    fun tween(
        start: Double,
        duration: Double,
        ease: (Double) -> Double,
        round: Boolean,
        f0: Float, f1: Float, f2: Float, f3: Float,
        t0: Float, t1: Float, t2: Float, t3: Float
    ): Int {
        add(start, duration, ease, round, f0, f1, f2, f3, t0, t1, t2, t3)
        return segments.size - 1
    }

    private fun add(
        start: Double,
        duration: Double,
        ease: (Double) -> Double,
        round: Boolean,
        f0: Float, f1: Float, f2: Float, f3: Float,
        t0: Float, t1: Float, t2: Float, t3: Float
    ) {
        val d = max(0.0, duration)
        val end = start + d
        segments.add(Segment(start, d, end, ease, round, f0, f1, f2, f3, t0, t1, t2, t3))
        val m = if (maxEnd.isEmpty()) end else max(maxEnd.last(), end)
        maxEnd.add(m)
    }

    fun complete(segment: Int, time: Double) {
        if (segment !in segments.indices) return
        val s = segments[segment]
        if (time >= s.end) return
        s.end = max(time, s.start)
    }

    fun running(segment: Int, time: Double): Boolean =
        segment in segments.indices && time < segments[segment].end

    fun evaluate(t: Double, out: FloatArray? = null, outOffset: Int = 0): Float {
        val k = lastStarted(t)
        if (k < 0) {
            if (out != null) {
                out[outOffset] = init0
                out[outOffset + 1] = init1
                out[outOffset + 2] = init2
                out[outOffset + 3] = init3
            }
            return init0
        }
        var best = k
        var bestWrite = min(t, segments[k].end)
        var j = k - 1
        while (j >= 0 && maxEnd[j] > bestWrite) {
            val w = min(t, segments[j].end)
            if (w > bestWrite) {
                best = j
                bestWrite = w
            }
            j--
        }
        val s = segments[best]
        val v0: Float
        val v1: Float
        val v2: Float
        val v3: Float
        if (t >= s.end || s.duration <= 0.0) {
            v0 = s.t0; v1 = s.t1; v2 = s.t2; v3 = s.t3
        } else {
            val p = s.ease(((t - s.start) / s.duration).coerceIn(0.0, 1.0)).toFloat()
            v0 = lerp(s.f0, s.t0, p, s.round)
            v1 = lerp(s.f1, s.t1, p, s.round)
            v2 = lerp(s.f2, s.t2, p, s.round)
            v3 = lerp(s.f3, s.t3, p, s.round)
        }
        if (out != null) {
            out[outOffset] = v0
            out[outOffset + 1] = v1
            out[outOffset + 2] = v2
            out[outOffset + 3] = v3
        }
        return v0
    }

    private fun lerp(a: Float, b: Float, p: Float, round: Boolean): Float {
        val v = a + (b - a) * p
        return if (round) v.roundToInt().toFloat() else v
    }

    private fun lastStarted(t: Double): Int {
        var lo = 0
        var hi = segments.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (segments[mid].start <= t) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return found
    }
}

class FilterSteps(private val initial: Boolean) {
    private val times = ArrayList<Double>()
    private val values = ArrayList<Boolean>()
    private val onBefore = ArrayList<Double>()

    var everOn: Boolean = initial
        private set

    fun set(time: Double, on: Boolean) {
        val n = times.size
        val before = if (n > 0) {
            onBefore[n - 1] + (if (values[n - 1]) max(0.0, time - times[n - 1]) else 0.0)
        } else if (initial) {
            max(0.0, time)
        } else 0.0
        times.add(time)
        values.add(on)
        onBefore.add(before)
        if (on) everOn = true
    }

    fun at(t: Double): Boolean {
        val k = indexAt(t)
        return if (k < 0) initial else values[k]
    }

    fun onSeconds(t: Double): Double {
        val k = indexAt(t)
        if (k < 0) return if (initial) max(0.0, t) else 0.0
        return onBefore[k] + (if (values[k]) max(0.0, t - times[k]) else 0.0)
    }

    private fun indexAt(t: Double): Int {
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
}

/** Evaluated active post-process slot emitted into [FrameSnapshot]. */
data class FilterRenderSlot(
    val name: String,
    val kind: FilterSlotKind,
    val plane: FilterPlane,
    val intensity: Float,
    val timeX: Float,
    val fields: Map<String, FloatArray> = emptyMap()
)

class FilterSlot(
    val kind: FilterSlotKind,
    val plane: FilterPlane,
    val canonicalName: String,
    val fieldNames: List<String>,
    val fieldLogs: List<FilterLog>,
    val fieldMultipliers: FloatArray,
    val fieldKinds: List<String>, // "Float", "Int", "Color", "Vector2"
    val defaultValues: Array<FloatArray> = Array(fieldNames.size) { i ->
        if (fieldKinds.getOrNull(i) == "Color") floatArrayOf(1f, 1f, 1f, 1f) else FloatArray(4)
    },
    initiallyEnabled: Boolean = false
) {
    val enabled = FilterSteps(initiallyEnabled)
    var intensityLog: FilterLog? = null
    var intensityMap: ((Float) -> Float)? = null
    var intensityFieldIndex: Int = -1

    fun evaluate(t: Double): FilterRenderSlot {
        val out = LinkedHashMap<String, FloatArray>(fieldNames.size)
        val tmp = FloatArray(4)
        for (i in fieldNames.indices) {
            fieldLogs[i].evaluate(t, tmp, 0)
            out[fieldNames[i]] = tmp.copyOf()
        }
        val rawIntensity = intensityLog?.evaluate(t) ?: 1f
        if (intensityFieldIndex in fieldNames.indices && intensityMap != null) {
            out[fieldNames[intensityFieldIndex]] = floatArrayOf(intensityMap!!.invoke(rawIntensity), 0f, 0f, 0f)
        }
        val rate = out["Speed"]?.get(0) ?: out["Speed_X"]?.get(0) ?: 1f
        val tx = (1.0 + enabled.onSeconds(t) * rate) % 100.0
        return FilterRenderSlot(
            name = canonicalName,
            kind = kind,
            plane = plane,
            intensity = rawIntensity,
            timeX = tx.toFloat(),
            fields = out
        )
    }
}

/**
 * Compiles `SetFilter` and `SetFilterAdvanced` (with `RepeatEvents`, `disableOthers`,
 * `Kill(complete)` & component ordering) into deterministic pure `f(time)` timelines.
 */
class FilterTimeline private constructor(
    val foreground: Array<FilterSlot>,
    val background: Array<FilterSlot>,
    val hasAnyFilters: Boolean
) {
    val usedFilterNames: List<String> by lazy {
        val names = LinkedHashSet<String>()
        for (slot in foreground) {
            if (slot.kind != FilterSlotKind.ScreenTile &&
                slot.kind != FilterSlotKind.Bloom &&
                slot.kind != FilterSlotKind.ScreenScroll &&
                slot.kind != FilterSlotKind.Petals &&
                slot.enabled.everOn
            ) {
                names.add(slot.canonicalName)
            }
        }
        for (slot in background) {
            if (slot.enabled.everOn) names.add(slot.canonicalName)
        }
        names.toList()
    }
    fun evaluateForeground(t: Double, out: MutableList<FilterRenderSlot>) {
        out.clear()
        for (slot in foreground) {
            when (slot.kind) {
                FilterSlotKind.ScreenTile, FilterSlotKind.Bloom, FilterSlotKind.ScreenScroll ->
                    out.add(FilterRenderSlot(slot.canonicalName, slot.kind, FilterPlane.Foreground, 1f, 1f))
                else -> if (slot.enabled.at(t)) out.add(slot.evaluate(t))
            }
        }
    }

    fun evaluateBackground(t: Double, out: MutableList<FilterRenderSlot>) {
        out.clear()
        for (slot in background) {
            if (slot.enabled.at(t)) out.add(slot.evaluate(t))
        }
    }

    companion object {
        private val BLACKLIST = arrayOf("Blend2Camera_", "Antialiasing_FXAA", "Colors_Adjust_PreFilters")

        val SET_FILTER_NAMES = listOf(
            "Grayscale", "Sepia", "Invert", "VHS", "EightiesTV", "FiftiesTV", "Arcade", "LED",
            "Rain", "Blizzard", "PixelSnow", "Compression", "Glitch", "Pixelate", "Waves", "Static",
            "Grain", "MotionBlur", "Fisheye", "Aberration", "Drawing", "Neon", "Handheld", "NightVision",
            "Funk", "Tunnel", "Weird3D", "Blur", "BlurFocus", "GaussianBlur", "HexagonBlack", "Posterize",
            "Sharpen", "Contrast", "EdgeBlackLine", "OilPaint", "SuperDot", "WaterDrop", "LightWater",
            "Petals", "PetalsInstant"
        )

        private data class LegacyOrderSpec(
            val canonical: String,
            val kind: FilterSlotKind,
            val filterNames: List<String>,
            val defaultField: String? = null,
            val defaultVal: Float = 1f,
            val intensityField: String? = null,
            val intensityMap: ((Float) -> Float)? = null
        )

        // Camera.prefab foreground filter pass order + IntensityMapOf
        private val FOREGROUND_ORDER = listOf(
            LegacyOrderSpec("VHS", FilterSlotKind.Filter, listOf("VHS"), "TRACKING", 0.212f, "TRACKING") { 0.212f * it },
            LegacyOrderSpec("Funk", FilterSlotKind.Filter, listOf("Funk")),
            LegacyOrderSpec("LED", FilterSlotKind.Filter, listOf("LED"), "Size", 5f, "Size") { (5f * it).roundToInt().toFloat() },
            LegacyOrderSpec("Static", FilterSlotKind.Filter, listOf("Static"), "Fade", 1f, "Fade") { it },
            LegacyOrderSpec("Fisheye", FilterSlotKind.Filter, listOf("Fisheye"), "Distortion", 0.35f, "Distortion") { it },
            LegacyOrderSpec("FiftiesTV", FilterSlotKind.Filter, listOf("FiftiesTV")),
            LegacyOrderSpec("EightiesTV", FilterSlotKind.Filter, listOf("EightiesTV")),
            LegacyOrderSpec("Drawing", FilterSlotKind.Filter, listOf("Drawing"), "Fade_With_Original", 1f, "Fade_With_Original") { it.coerceIn(0f, 1f) },
            LegacyOrderSpec("Arcade", FilterSlotKind.Filter, listOf("Arcade")),
            LegacyOrderSpec("Compression", FilterSlotKind.Filter, listOf("Compression"), "Parasite", 3f, "Parasite") { 3f * it },
            LegacyOrderSpec("Glitch", FilterSlotKind.Filter, listOf("Glitch")),
            LegacyOrderSpec("Waves", FilterSlotKind.Filter, listOf("Waves"), "WaveIntensity", 32f, "WaveIntensity") { 10f * it },
            LegacyOrderSpec("NightVision", FilterSlotKind.Filter, listOf("NightVision")),
            LegacyOrderSpec("Pixelate", FilterSlotKind.Filter, listOf("Pixelate"), "_Pixelisation", 4f, "_Pixelisation") { 4f * it },
            LegacyOrderSpec("Sepia", FilterSlotKind.Filter, listOf("Sepia"), "Intensity", 1f, "Intensity") { it },
            LegacyOrderSpec("Grayscale", FilterSlotKind.Filter, listOf("Grayscale"), "Intensity", 1f, "Intensity") { it },
            LegacyOrderSpec("Rain", FilterSlotKind.Filter, listOf("Rain"), "Intensity", 0.5f, "Intensity") { 0.5f * it },
            LegacyOrderSpec("Invert", FilterSlotKind.Filter, listOf("Invert")),
            LegacyOrderSpec("Weird3D", FilterSlotKind.Filter, listOf("Weird3D")),
            LegacyOrderSpec("Blizzard", FilterSlotKind.Filter, listOf("Blizzard"), "_Speed", 1f, "_Speed") { it },
            LegacyOrderSpec("Neon", FilterSlotKind.Filter, listOf("Neon"), "EdgeWeight", 7.5f),
            LegacyOrderSpec("Handheld", FilterSlotKind.Filter, listOf("Handheld"), "Brightness", 0.2f),
            LegacyOrderSpec("PixelSnow", FilterSlotKind.Filter, listOf("PixelSnow"), "Threshold", 1f, "Threshold") { 0.9f + 0.1f * it },
            LegacyOrderSpec("MotionBlur", FilterSlotKind.MotionBlur, listOf("MotionBlur")),
            LegacyOrderSpec("Grain", FilterSlotKind.Filter, listOf("Grain"), "Value", 32f, "Value") { 32f * it },
            LegacyOrderSpec("Bloom", FilterSlotKind.Bloom, emptyList()),
            LegacyOrderSpec("Aberration", FilterSlotKind.Filter, listOf("Aberration"), "Offset", 0.02f, "Offset") { it * 0.04f - 0.02f },
            LegacyOrderSpec("ScreenTile", FilterSlotKind.ScreenTile, emptyList()),
            LegacyOrderSpec("ScreenScroll", FilterSlotKind.ScreenScroll, emptyList()),
            LegacyOrderSpec("Tunnel", FilterSlotKind.Tunnel, listOf("Tunnel")),
            LegacyOrderSpec("HexagonBlack", FilterSlotKind.Filter, listOf("HexagonBlack"), "Value", 1f, "Value") { max(0.2f, it) },
            LegacyOrderSpec("Posterize", FilterSlotKind.Filter, listOf("Posterize"), "Posterize", 64f, "Posterize") { it * 20f },
            LegacyOrderSpec("Blur", FilterSlotKind.Filter, listOf("Blur"), "Amount", 2f, "Amount") { it * 2f },
            LegacyOrderSpec("BlurFocus", FilterSlotKind.Filter, listOf("BlurFocus"), "_Size", 5f, "_Size") { max(0.10001f, it) },
            LegacyOrderSpec("Sharpen", FilterSlotKind.Filter, listOf("Sharpen"), "Value2", 1f, "Value2") { it },
            LegacyOrderSpec("Contrast", FilterSlotKind.Filter, listOf("Contrast"), "Contrast", 4.5f, "Contrast") { it + 1f },
            LegacyOrderSpec("EdgeBlackLine", FilterSlotKind.Filter, listOf("EdgeBlackLine")),
            LegacyOrderSpec("OilPaint", FilterSlotKind.Filter, listOf("OilPaint"), "Value", 1f, "Value") { it },
            LegacyOrderSpec("WaterDrop", FilterSlotKind.Filter, listOf("WaterDrop"), "Distortion", 8f, "Distortion") { 64f + (8f - 64f) * it.coerceIn(0f, 1f) },
            LegacyOrderSpec("LightWater", FilterSlotKind.Filter, listOf("LightWater"), "Intensity", 2.4f, "Intensity") { it * 2.4f },
            LegacyOrderSpec("SuperDot", FilterSlotKind.Filter, listOf("SuperDot")),
            LegacyOrderSpec("GaussianBlur", FilterSlotKind.Filter, listOf("GaussianBlur"), "Size", 1f, "Size") { it },
            LegacyOrderSpec("Petals", FilterSlotKind.Petals, listOf("Petals", "PetalsInstant"))
        )

        private fun defaultIntensity(filter: String): Float = when (filter) {
            "Aberration" -> 0.5f
            "Blizzard" -> 1f
            "Fisheye" -> 0.5f
            "LED" -> 1f
            "Pixelate" -> 0.01f
            else -> 0f
        }

        private fun parseFilterPropertiesFromEvent(ev: Map<String, Any?>): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            for ((k, v) in parseFilterProperties(ev["filterProperties"])) {
                if (k.startsWith("filter_") && v != null) out[k] = v
            }
            // Older/flat ADOFAI charts place `filter_<name>` keys directly on the event object (SharpFAI CameraFilterEvent.cs).
            for ((k, v) in ev) {
                if (k.startsWith("filter_") && v != null && !out.containsKey(k)) {
                    out[k] = v
                }
            }
            return out
        }

        private fun isCameraTarget(ev: Map<String, Any?>): Boolean {
            val target = (ev["targetType"] as? String)?.trim() ?: return true
            return target.isEmpty() || target.equals("Camera", ignoreCase = true)
        }

        private fun parseFilterProperties(raw: Any?): Map<String, Any?> {
            if (raw is Map<*, *>) {
                @Suppress("UNCHECKED_CAST")
                return raw as Map<String, Any?>
            }
            if (raw is String && raw.isNotBlank()) {
                val trimmed = raw.trim()
                val json = if (trimmed.startsWith('{')) trimmed else "{$trimmed}"
                return try {
                    @Suppress("UNCHECKED_CAST")
                    (StringParser().parse(json) as? Map<String, Any?>) ?: emptyMap()
                } catch (_: Exception) {
                    emptyMap()
                }
            }
            return emptyMap()
        }

        private val INT_FILTER_FIELDS = setOf(
            "FastFilter", "Posterize", "Mode", "Type", "Preset", "Quality", "ColorMode", "Method"
        )

        private fun defaultAdvancedField(filterName: String, fieldName: String, rawSample: Any?): FloatArray {
            val stripped = filterName
                .removePrefix("CameraFilterPackLegacy_")
                .removePrefix("CameraFilterPack_")
            return when {
                stripped.equals("TV_Vignetting", true) -> when (fieldName) {
                    "Vignetting" -> floatArrayOf(1f, 0f, 0f, 0f)
                    "VignettingFull", "VignettingDirt" -> floatArrayOf(0f, 0f, 0f, 0f)
                    "VignettingColor" -> floatArrayOf(0f, 0f, 0f, 1f)
                    else -> if (rawSample is String) floatArrayOf(1f, 1f, 1f, 1f) else FloatArray(4)
                }
                stripped.equals("Color_RGB", true) && fieldName == "ColorRGB" ->
                    floatArrayOf(1f, 1f, 1f, 1f)
                stripped.equals("Color_Adjust_ColorRGB", true) || stripped.equals("Colors_Adjust_ColorRGB", true) ->
                    FloatArray(4)
                (stripped.equals("Color_BrightContrastSaturation", true) || stripped.equals("Colors_Brightness", true)) &&
                    fieldName in setOf("Brightness", "_Brightness", "Saturation", "Contrast") ->
                    floatArrayOf(1f, 0f, 0f, 0f)
                stripped.equals("Colors_HSV", true) -> when (fieldName) {
                    "_Saturation", "Saturation", "_ValueBrightness", "ValueBrightness" -> floatArrayOf(1f, 0f, 0f, 0f)
                    else -> FloatArray(4)
                }
                stripped.equals("Colors_HUE_Rotate", true) && fieldName == "Speed" ->
                    floatArrayOf(10f, 0f, 0f, 0f)
                stripped.equals("Blur_BlurArea", true) || stripped.equals("Blur_BlurArea2", true) -> when (fieldName) {
                    "BlurAmount", "Amount" -> floatArrayOf(1f, 0f, 0f, 0f)
                    "Size" -> floatArrayOf(0.5f, 0f, 0f, 0f)
                    else -> FloatArray(4)
                }
                stripped.equals("Glow_Glow", true) || stripped.equals("Glow_Glow_Color", true) || stripped.equals("Blur_Bloom", true) -> when (fieldName) {
                    "Amount" -> floatArrayOf(4f, 0f, 0f, 0f)
                    "FastFilter" -> floatArrayOf(4f, 0f, 0f, 0f)
                    "Threshold" -> floatArrayOf(0.5f, 0f, 0f, 0f)
                    "Intensity" -> floatArrayOf(2.25f, 0f, 0f, 0f)
                    "GlowColor", "_Color", "Color" -> floatArrayOf(1f, 1f, 1f, 1f)
                    else -> FloatArray(4)
                }
                stripped.equals("TV_VcrDistortion", true) && fieldName == "Distortion" ->
                    floatArrayOf(1f, 0f, 0f, 0f)
                (stripped.equals("Distortion_Dream", true) || stripped.equals("Distortion_Dream2", true)) && fieldName == "Distortion" ->
                    floatArrayOf(1.5f, 0f, 0f, 0f)
                stripped.equals("FX_Drunk", true) || stripped.equals("FX_Drunk2", true) -> when (fieldName) {
                    "Value" -> floatArrayOf(6f, 0f, 0f, 0f)
                    "Speed" -> floatArrayOf(1.2f, 0f, 0f, 0f)
                    else -> FloatArray(4)
                }
                stripped.equals("Atmosphere_Fog", true) && fieldName == "FogColor" ->
                    floatArrayOf(0.2f, 0.2f, 0.2f, 1f)
                stripped.equals("Distortion_ShockWave", true) && (fieldName == "Speed" || fieldName == "Size") ->
                    floatArrayOf(1f, 0f, 0f, 0f)
                stripped.equals("Vision_Tunnel", true) -> when (fieldName) {
                    "Value" -> floatArrayOf(0.6f, 0f, 0f, 0f)
                    "Value2" -> floatArrayOf(0.1f, 0f, 0f, 0f)
                    "Intensity" -> floatArrayOf(1f, 0f, 0f, 0f)
                    else -> if (rawSample is String) floatArrayOf(0f, 0f, 0f, 1f) else FloatArray(4)
                }
                rawSample is String -> floatArrayOf(1f, 1f, 1f, 1f)
                else -> FloatArray(4)
            }
        }

        private class LegacyEntry(val slot: FilterSlot, val intensity: FilterLog) {
            var tween: Int = -1
            var tweenEnable: Boolean = false
        }

        private class AdvancedEntry(val slot: FilterSlot) {
            val tweens: MutableMap<String, Int> = HashMap()
            var initialized: Boolean = false
        }

        fun build(level: LevelData, chart: Chart): FilterTimeline {
            val pitch = max(0.1, level.settings.pitch / 100.0)
            val fg = ArrayList<FilterSlot>()
            val bg = ArrayList<FilterSlot>()
            val legacyMap = HashMap<String, LegacyEntry>()

            for (spec in FOREGROUND_ORDER) {
                val fieldNames = if (spec.defaultField != null) listOf(spec.defaultField) else emptyList()
                val fieldLogs = if (spec.defaultField != null) listOf(FilterLog(spec.defaultVal)) else emptyList()
                val mult = FloatArray(fieldNames.size) { 1f }
                val kinds = List(fieldNames.size) { "Float" }
                val slot = FilterSlot(
                    kind = spec.kind,
                    plane = FilterPlane.Foreground,
                    canonicalName = spec.canonical,
                    fieldNames = fieldNames,
                    fieldLogs = fieldLogs,
                    fieldMultipliers = mult,
                    fieldKinds = kinds,
                    initiallyEnabled = false
                )
                fg.add(slot)
                for (f in spec.filterNames) {
                    val intLog = FilterLog(defaultIntensity(f))
                    val entry = LegacyEntry(slot, intLog)
                    legacyMap[f] = entry
                    if (spec.kind == FilterSlotKind.MotionBlur) slot.intensityLog = intLog
                    if (spec.intensityField != null && spec.intensityMap != null) {
                        slot.intensityLog = intLog
                        slot.intensityMap = spec.intensityMap
                        slot.intensityFieldIndex = 0
                    }
                }
            }

            val expanded = EventInstances.expand(level.actions, chart, pitch) { a ->
                a.eventType == "SetFilter" || (a.eventType == "SetFilterAdvanced" && isCameraTarget(a.rawData))
            }

            val advFieldMaps = LinkedHashMap<Pair<FilterPlane, String>, LinkedHashMap<String, Any?>>()
            for (inst in expanded) {
                if (inst.eventType != "SetFilterAdvanced") continue
                val name = (inst.event["filter"] as? String).orEmpty()
                if (name.isBlank() || BLACKLIST.any { name.contains(it) }) continue
                val key = planeOf(inst.event) to name
                val mergedProps = advFieldMaps.getOrPut(key) { LinkedHashMap() }
                val props = parseFilterPropertiesFromEvent(inst.event)
                for ((k, v) in props) {
                    if (k.startsWith("filter_") && v != null && !mergedProps.containsKey(k)) {
                        mergedProps[k] = v
                    }
                }
            }

            val advMap = HashMap<Pair<FilterPlane, String>, AdvancedEntry>()
            for ((key, mergedProps) in advFieldMaps) {
                val (plane, name) = key
                val fieldNames = mergedProps.keys
                    .map { it.removePrefix("filter_") }
                    .sorted()
                val defaultValues = Array(fieldNames.size) { idx ->
                    val fn = fieldNames[idx]
                    defaultAdvancedField(name, fn, mergedProps["filter_$fn"])
                }
                val fieldLogs = List(fieldNames.size) { idx ->
                    val d = defaultValues[idx]
                    FilterLog(d[0], d[1], d[2], d[3])
                }
                val kinds = fieldNames.map { fn ->
                    val raw = mergedProps["filter_$fn"]
                    when {
                        raw is String -> "Color"
                        raw is List<*> -> "Vector2"
                        fn in INT_FILTER_FIELDS -> "Int"
                        else -> "Float"
                    }
                }
                val mults = FloatArray(fieldNames.size) { idx ->
                    val fn = fieldNames[idx]
                    val raw = mergedProps["filter_$fn"]
                    when {
                        raw is String -> 1f // Color hex
                        raw is List<*> -> 1f // Vector2
                        kinds[idx] == "Int" -> 1f
                        fn.contains("rotation", ignoreCase = true) -> 1f
                        else -> 100f
                    }
                }
                val slot = FilterSlot(FilterSlotKind.Filter, plane, name, fieldNames, fieldLogs, mults, kinds, defaultValues)
                advMap[key] = AdvancedEntry(slot)
                if (plane == FilterPlane.Foreground) fg.add(slot) else bg.add(slot)
            }

            val sorted = expanded.sortedWith(compareBy<ExpandedEventInstance>({ it.rawStartTime }, { it.fileOrder }))
            val usedAdv = mapOf(
                FilterPlane.Foreground to ArrayList<AdvancedEntry>(),
                FilterPlane.Background to ArrayList<AdvancedEntry>()
            )

            for (inst in sorted) {
                val ev = inst.event
                val s = max(inst.rawStartTime, 0.0)
                val duration = max(0.0, ((ev["duration"] as? Number)?.toDouble() ?: 0.0) * inst.secPerBeat)
                val ease = resolveEaseFunction(ev["ease"])
                if (inst.eventType == "SetFilter") {
                    applySetFilter(legacyMap, ev, s, duration, ease, level.settings.legacyTween)
                } else {
                    val name = (ev["filter"] as? String).orEmpty()
                    if (name.isBlank() || BLACKLIST.any { name.contains(it) }) continue
                    val comp = advMap[planeOf(ev) to name] ?: continue
                    applySetFilterAdvanced(comp, usedAdv[comp.slot.plane]!!, ev, s, duration, ease)
                }
            }

            val anyFilter = fg.any { it.kind != FilterSlotKind.ScreenTile && it.kind != FilterSlotKind.Bloom && it.kind != FilterSlotKind.ScreenScroll && it.enabled.everOn } ||
                bg.any { it.enabled.everOn }
            return FilterTimeline(fg.toTypedArray(), bg.toTypedArray(), anyFilter)
        }

        private fun planeOf(ev: Map<String, Any?>): FilterPlane {
            return when (val p = ev["plane"]) {
                is String -> if (p.equals("Background", ignoreCase = true) || p.equals("BG", ignoreCase = true)) {
                    FilterPlane.Background
                } else FilterPlane.Foreground
                is Number -> if (p.toInt() == 1) FilterPlane.Background else FilterPlane.Foreground
                else -> FilterPlane.Foreground
            }
        }

        private fun filterNameOf(ev: Map<String, Any?>): String? = when (val f = ev["filter"]) {
            is String -> if (f in SET_FILTER_NAMES) f else null
            is Number -> SET_FILTER_NAMES.getOrNull(f.toInt())
            else -> null
        }

        private fun completeLegacyTween(lf: LegacyEntry, time: Double) {
            if (lf.tween >= 0) {
                if (lf.intensity.running(lf.tween, time)) {
                    lf.intensity.complete(lf.tween, time)
                    lf.slot.enabled.set(time, lf.tweenEnable)
                }
                lf.tween = -1
            }
        }

        private fun applySetFilter(
            legacyMap: Map<String, LegacyEntry>,
            ev: Map<String, Any?>,
            s: Double,
            duration: Double,
            ease: (Double) -> Double,
            legacyTween: Boolean
        ) {
            val filter = filterNameOf(ev) ?: return
            val lf = legacyMap[filter] ?: return
            val enable = isEnabled(ev["enabled"], true)
            val intensity = ((ev["intensity"] as? Number)?.toFloat() ?: 100f) / 100f
            completeLegacyTween(lf, s)
            val wasEnabled = lf.slot.enabled.at(s)
            if (duration <= 0.0) {
                lf.intensity.set(s, intensity)
                lf.slot.enabled.set(s, enable)
            } else {
                val from = if (!wasEnabled && !legacyTween) defaultIntensity(filter) else lf.intensity.evaluate(s)
                lf.tween = lf.intensity.tween(s, duration, ease, false, from, 0f, 0f, 0f, intensity, 0f, 0f, 0f)
                lf.tweenEnable = enable
                lf.slot.enabled.set(s, enable)
            }
            if (isEnabled(ev["disableOthers"], false)) {
                for ((k, other) in legacyMap) {
                    if (k == filter) continue
                    completeLegacyTween(other, s)
                    other.slot.enabled.set(s, false)
                }
            }
        }

        private fun applySetFilterAdvanced(
            c: AdvancedEntry,
            used: MutableList<AdvancedEntry>,
            ev: Map<String, Any?>,
            s: Double,
            duration: Double,
            ease: (Double) -> Double
        ) {
            val slot = c.slot
            val enable = isEnabled(ev["enabled"], true)
            if (isEnabled(ev["disableOthers"], false)) {
                for (u in used) {
                    u.slot.enabled.set(s, false)
                    for ((idx, name) in u.slot.fieldNames.withIndex()) {
                        val tid = u.tweens[name] ?: -1
                        if (tid >= 0) u.slot.fieldLogs[idx].complete(tid, s)
                        u.tweens[name] = -1
                    }
                }
                used.clear()
            }
            val props = parseFilterPropertiesFromEvent(ev)
            val curBuf = FloatArray(4)
            for (i in slot.fieldNames.indices) {
                val fn = slot.fieldNames[i]
                val log = slot.fieldLogs[i]
                if (!enable) {
                    val tid = c.tweens[fn] ?: -1
                    if (tid >= 0) log.complete(tid, s)
                    continue
                }
                val compOn = slot.enabled.at(s)
                log.evaluate(s, curBuf, 0)
                val raw = props["filter_$fn"]
                val kind = slot.fieldKinds[i]
                val mult = slot.fieldMultipliers[i]
                val def = slot.defaultValues[i]
                var t0 = 0f; var t1 = 0f; var t2 = 0f; var t3 = 0f
                when {
                    raw == null -> if (c.initialized) {
                        t0 = curBuf[0]; t1 = curBuf[1]; t2 = curBuf[2]; t3 = curBuf[3]
                    } else {
                        t0 = def[0]; t1 = def[1]; t2 = def[2]; t3 = def[3]
                    }
                    kind == "Color" && raw is String -> {
                        val argb = ColorUtil.parse(raw)
                        t0 = ColorUtil.red(argb); t1 = ColorUtil.green(argb)
                        t2 = ColorUtil.blue(argb); t3 = ColorUtil.alpha(argb)
                    }
                    kind == "Vector2" && raw is List<*> -> {
                        t0 = (raw.getOrNull(0) as? Number)?.toFloat() ?: 0f
                        t1 = (raw.getOrNull(1) as? Number)?.toFloat() ?: 0f
                    }
                    kind == "Int" && raw is Number -> {
                        t0 = kotlin.math.truncate(raw.toFloat())
                    }
                    raw is Number -> t0 = raw.toFloat() / mult
                }
                if (duration <= 0.0) {
                    log.set(s, t0, t1, t2, t3)
                } else {
                    val f0 = if (c.initialized && compOn) curBuf[0] else def[0]
                    val f1 = if (c.initialized && compOn) curBuf[1] else def[1]
                    val f2 = if (c.initialized && compOn) curBuf[2] else def[2]
                    val f3 = if (c.initialized && compOn) curBuf[3] else def[3]
                    val prevTid = c.tweens[fn] ?: -1
                    if (prevTid >= 0) log.complete(prevTid, s)
                    c.tweens[fn] = log.tween(s, duration, ease, kind == "Int", f0, f1, f2, f3, t0, t1, t2, t3)
                }
            }
            slot.enabled.set(s, enable)
            if (c !in used) used.add(c)
            c.initialized = true
        }
    }
}
