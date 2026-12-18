package com.adoktl.play

import com.adoktl.level.LevelData
import kotlin.math.max

/** Placement space matching ADOFAI `DecPlacementType`. */
enum class DecorationPlacement {
    Tile,
    Global,
    RedPlanet,
    BluePlanet,
    GreenPlanet,
    Camera,
    CameraAspect,
    LastPosition;

    companion object {
        fun fromRaw(raw: Any?, fallback: DecorationPlacement = Global): DecorationPlacement = when (raw) {
            is String -> entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
            is Number -> entries.getOrNull(raw.toInt()) ?: fallback
            else -> fallback
        }
    }
}

/** Blend mode matching ADOFAI `DecorationBlendMode`. */
enum class DecorationBlend {
    None,
    Screen,
    LinearDodge,
    Overlay,
    SoftLight,
    Difference,
    Multiply;

    companion object {
        fun fromRaw(raw: Any?): DecorationBlend = when (raw) {
            is String -> entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: None
            is Number -> entries.getOrNull(raw.toInt()) ?: None
            else -> None
        }
    }
}

/** Masking mode matching ADOFAI `MaskingType`. */
enum class DecorationMasking {
    None,
    Mask,
    VisibleInsideMask,
    VisibleOutsideMask;

    companion object {
        fun fromRaw(raw: Any?): DecorationMasking = when (raw) {
            is String -> entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: None
            is Number -> entries.getOrNull(raw.toInt()) ?: None
            else -> None
        }
    }
}

enum class DecorationKind {
    Image,
    Text,
    Floor,
    Planet,
    Particle,
    PlayerBubble
}

enum class DecorationPlanetLook {
    DefaultRed,
    DefaultBlue,
    Gold,
    Overseer,
    Custom;

    companion object {
        fun fromRaw(raw: Any?): DecorationPlanetLook = when (raw) {
            is String -> entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DefaultRed
            is Number -> entries.getOrNull(raw.toInt()) ?: DefaultRed
            else -> DefaultRed
        }
    }
}

enum class DecorationChannel {
    X,
    Y,
    PivotX,
    PivotY,
    Rotation,
    ScaleX,
    ScaleY,
    ColorR,
    ColorG,
    ColorB,
    ColorA,
    Opacity,
    ParallaxX,
    ParallaxY,
    ParallaxOffsetX,
    ParallaxOffsetY,
    Visible,
    Image,
    Placement,
    StartX,
    StartY,
    Masking,
    Text,
    MaskRange,
    MaskFront,
    MaskBack,
    Depth,
    OriginalWidth,
    OriginalHeight,
    OriginalImage,
    CropPivotX,
    CropPivotY,
    PlanetLook
}

data class DecorationInfo(
    val order: Int,
    val kind: DecorationKind,
    val fontName: String,
    val floor: Int,
    val startRotation: Float,
    val scaleMultiplier: Float,
    val lockRotation: Boolean,
    val lockScale: Boolean,
    val stickToFloor: Boolean,
    val syncFloorDepth: Boolean,
    val tileX: Float,
    val tileY: Float,
    val smoothing: Boolean,
    val blend: DecorationBlend,
    val positionX: Float,
    val positionY: Float,
    val planetLook: DecorationPlanetLook
)

data class DecoFloatKey(
    val start: Double,
    val duration: Double,
    val ease: (Double) -> Double,
    val target: Float
)

/**
 * Pure time-indexed decoration tween timeline, ported from ADOUAC `DecorationTimeline.cs`.
 * Compiles `AddDecoration`, `AddText`, `AddObject`, `MoveDecorations`, `SetText`, and
 * `SetObject` (with `RepeatEvents` & `Kill(complete)` semantics) into lock-free per-channel
 * binary-searchable segments so arbitrary backward/forward seeking is exact.
 */
class DecorationTimeline private constructor(
    val count: Int,
    val infos: Array<DecorationInfo>,
    val images: List<String>,
    val texts: List<String>,
    val initial: FloatArray,
    val keyStart: IntArray,
    val keys: Array<DecoFloatKey>,
    val hasMasks: Boolean,
    val masks: IntArray,
    private val byTag: Map<String, List<Int>>,
    private val floorTracks: Array<ObjectFloorTrack?>
) {
    fun evaluateFloorObject(decoration: Int, time: Double): FloorObjectRender? =
        floorTracks.getOrNull(decoration)?.evaluate(time)
    fun tagged(tagText: String?): List<Int> {
        val result = ArrayList<Int>()
        val seen = HashSet<Int>()
        for (tag in parseTags(tagText)) {
            val list = byTag[tag] ?: continue
            for (d in list) {
                if (seen.add(d)) result.add(d)
            }
        }
        result.sort()
        return result
    }

    fun evaluate(decoration: Int, channel: DecorationChannel, time: Double): Float {
        val slot = decoration * CHANNEL_COUNT + channel.ordinal
        val initVal = initial[slot]
        val first = keyStart[slot]
        val end = keyStart[slot + 1]
        var lo = first
        var hi = end - 1
        var k = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (keys[mid].start <= time) {
                k = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (k < 0) return initVal
        val from = if (k > first) keys[k - 1].target else initVal
        return valueOf(keys[k], from, time)
    }

    companion object {
        val CHANNEL_COUNT: Int = DecorationChannel.entries.size

        fun build(level: LevelData, chart: Chart): DecorationTimeline {
            val tileSize = 1f
            val pxPerUnit = if (level.settings.tileShape == "Short") 100f else 150f
            val pitch = max(0.1, level.settings.pitch / 100.0)
            val allDecoActions = level.decorations + level.actions.mapNotNull { a ->
                if (a.eventType == "AddDecoration" || a.eventType == "AddText" ||
                    a.eventType == "AddObject" || a.eventType == "AddParticle"
                ) {
                    com.adoktl.level.DecorationAction(a.floor, a.eventType, a.rawData)
                } else null
            }
            val decorations = allDecoActions.filter { d ->
                val raw = d.rawData
                val active = isEventActive(raw)
                active && (
                    d.eventType == "AddDecoration" ||
                        d.eventType == "AddText" ||
                        d.eventType == "AddObject" ||
                        d.eventType == "AddParticle"
                    )
            }

            val count = decorations.size
            val infosList = ArrayList<DecorationInfo>(count)
            val images = ArrayList<String>()
            val imageIndex = HashMap<String, Int>()
            val texts = ArrayList<String>()
            val textIndex = HashMap<String, Int>()
            val byTag = HashMap<String, MutableList<Int>>()
            val initial = FloatArray(count * CHANNEL_COUNT)
            val everMask = BooleanArray(count)

            fun imgId(file: String?): Int {
                if (file.isNullOrEmpty()) return -1
                return imageIndex.getOrPut(file) { images.add(file); images.size - 1 }
            }

            fun txtId(txt: String): Int =
                textIndex.getOrPut(txt) { texts.add(txt); texts.size - 1 }

            val maxFloor = (chart.count - 1).coerceAtLeast(0)
            for (i in 0 until count) {
                val action = decorations[i]
                val raw = action.rawData
                val floor = (action.floor ?: (raw["floor"] as? Number)?.toInt() ?: 0).coerceIn(0, maxFloor)
                val (posX, posY) = parseFloatPair(raw["position"], 0f, 0f)
                val (tileRepX, tileRepY) = parseFloatPair(raw["tile"], 1f, 1f)
                val kind = when (action.eventType) {
                    "AddText" -> DecorationKind.Text
                    "AddParticle" -> DecorationKind.Particle
                    "AddObject" -> {
                        val obj = raw["objectType"]
                        val isPlanet = (obj as? String)?.equals("Planet", ignoreCase = true) == true ||
                            (obj is Number && obj.toInt() == 1)
                        val isBubble = (obj as? String)?.equals("PlayerBubble", ignoreCase = true) == true ||
                            (obj is Number && obj.toInt() == 2)
                        when {
                            isPlanet -> DecorationKind.Planet
                            isBubble -> DecorationKind.PlayerBubble
                            else -> DecorationKind.Floor
                        }
                    }
                    else -> DecorationKind.Image
                }
                val planetLook = DecorationPlanetLook.fromRaw(raw["planetColorType"])
                val blend = DecorationBlend.fromRaw(raw["blendMode"])
                val fontName = (raw["font"] as? String) ?: "Default"

                val info = DecorationInfo(
                    order = i,
                    kind = kind,
                    fontName = fontName,
                    floor = floor,
                    startRotation = (raw["rotation"] as? Number)?.toFloat() ?: 0f,
                    scaleMultiplier = (raw["scaleMultiplier"] as? Number)?.toFloat() ?: 1f,
                    lockRotation = isEnabled(raw["lockRotation"], false),
                    lockScale = isEnabled(raw["lockScale"], false),
                    stickToFloor = isEnabled(raw["stickToFloor"], false),
                    syncFloorDepth = isEnabled(raw["syncFloorDepth"], false),
                    tileX = tileRepX,
                    tileY = tileRepY,
                    smoothing = isEnabled(raw["imageSmoothing"], true),
                    blend = blend,
                    positionX = posX,
                    positionY = posY,
                    planetLook = planetLook
                )
                infosList.add(info)

                val placement = DecorationPlacement.fromRaw(raw["relativeTo"], DecorationPlacement.Global)
                val (startX, startY) = startPosition(placement, posX, posY, floor, chart, tileSize)
                val isCam = placement == DecorationPlacement.Camera || placement == DecorationPlacement.CameraAspect
                val (pivX, pivY) = parseFloatPair(raw["pivotOffset"], 0f, 0f)
                val (scX, scY) = parseFloatPair(raw["scale"], 100f, 100f)
                val (parX, parY) = if (raw.containsKey("parallax") && raw["parallax"] != null) {
                    parseFloatPair(raw["parallax"], 0f, 0f)
                } else if (level.settings.version < 12 &&
                    (action.eventType == "AddDecoration" || action.eventType == "AddText") &&
                    raw.containsKey("depth")
                ) {
                    val d = (raw["depth"] as? Number)?.toInt() ?: 0
                    val p = if (d == 1 || d == -1) 0f else d.toFloat()
                    p to p
                } else {
                    0f to 0f
                }
                val (parOffX, parOffY) = if (parX != 0f || parY != 0f) {
                    parseFloatPair(raw["parallaxOffset"], 0f, 0f)
                } else 0f to 0f
                val argb = ColorUtil.parse(raw["color"] as? String ?: "ffffff")

                val b = i * CHANNEL_COUNT
                initial[b + DecorationChannel.X.ordinal] = startX
                initial[b + DecorationChannel.Y.ordinal] = startY
                // Store PivotX/PivotY in ADOKTL world tile units (Camera Add* uses 1f Unity unit = 100/pxPerUnit tiles).
                val camAddPivotScale = if (isCam) 100f / pxPerUnit else tileSize
                initial[b + DecorationChannel.PivotX.ordinal] = pivX * camAddPivotScale
                initial[b + DecorationChannel.PivotY.ordinal] = pivY * camAddPivotScale
                initial[b + DecorationChannel.ScaleX.ordinal] = scX / 100f
                initial[b + DecorationChannel.ScaleY.ordinal] = scY / 100f
                initial[b + DecorationChannel.ColorR.ordinal] = ColorUtil.red(argb)
                initial[b + DecorationChannel.ColorG.ordinal] = ColorUtil.green(argb)
                initial[b + DecorationChannel.ColorB.ordinal] = ColorUtil.blue(argb)
                initial[b + DecorationChannel.ColorA.ordinal] = ColorUtil.alpha(argb)
                initial[b + DecorationChannel.Opacity.ordinal] = ((raw["opacity"] as? Number)?.toFloat() ?: 100f) / 100f
                initial[b + DecorationChannel.ParallaxX.ordinal] = parX / 100f
                initial[b + DecorationChannel.ParallaxY.ordinal] = parY / 100f
                initial[b + DecorationChannel.ParallaxOffsetX.ordinal] = parOffX * tileSize
                initial[b + DecorationChannel.ParallaxOffsetY.ordinal] = parOffY * tileSize
                initial[b + DecorationChannel.Visible.ordinal] = if (isEnabled(raw["visible"], true)) 1f else 0f

                if (kind == DecorationKind.Floor || kind == DecorationKind.Planet || kind == DecorationKind.Particle) {
                    initial[b + DecorationChannel.ColorR.ordinal] = 1f
                    initial[b + DecorationChannel.ColorG.ordinal] = 1f
                    initial[b + DecorationChannel.ColorB.ordinal] = 1f
                    initial[b + DecorationChannel.ColorA.ordinal] = 1f
                    initial[b + DecorationChannel.Opacity.ordinal] =
                        if (kind == DecorationKind.Floor) ((raw["trackOpacity"] as? Number)?.toFloat() ?: 100f) / 100f
                        else 1f
                }
                if (kind == DecorationKind.Planet) {
                    val pCol = planetColorOf(planetLook, raw)
                    initial[b + DecorationChannel.ColorR.ordinal] = ColorUtil.red(pCol)
                    initial[b + DecorationChannel.ColorG.ordinal] = ColorUtil.green(pCol)
                    initial[b + DecorationChannel.ColorB.ordinal] = ColorUtil.blue(pCol)
                    initial[b + DecorationChannel.ColorA.ordinal] = ColorUtil.alpha(pCol)
                }
                initial[b + DecorationChannel.Image.ordinal] =
                    if (kind == DecorationKind.Image) {
                        val imgPath = (raw["decorationImage"] as? String)
                            ?: if (action.eventType == "AddDecoration") (raw["decText"] as? String) else null
                        imgId(imgPath).toFloat()
                    } else -1f
                initial[b + DecorationChannel.OriginalImage.ordinal] = -1f
                if (kind == DecorationKind.Image) {
                    val (ow, oh) = parseFloatPair(raw["originalSize"], 0f, 0f)
                    if (ow != 0f && oh != 0f) {
                        initial[b + DecorationChannel.OriginalWidth.ordinal] = ow
                        initial[b + DecorationChannel.OriginalHeight.ordinal] = oh
                        initial[b + DecorationChannel.OriginalImage.ordinal] = initial[b + DecorationChannel.Image.ordinal]
                    }
                    val (cx, cy) = parseFloatPair(raw["cropPivotOffset"], 0f, 0f)
                    initial[b + DecorationChannel.CropPivotX.ordinal] = cx / pxPerUnit
                    initial[b + DecorationChannel.CropPivotY.ordinal] = cy / pxPerUnit
                }
                initial[b + DecorationChannel.Text.ordinal] =
                    if (kind == DecorationKind.Text) txtId((raw["decText"] as? String) ?: "").toFloat() else -1f
                initial[b + DecorationChannel.Placement.ordinal] = placement.ordinal.toFloat()
                initial[b + DecorationChannel.StartX.ordinal] = startX
                initial[b + DecorationChannel.StartY.ordinal] = startY
                initial[b + DecorationChannel.Depth.ordinal] = ((raw["depth"] as? Number)?.toInt() ?: -1).toFloat()
                val masking = DecorationMasking.fromRaw(raw["maskingType"])
                initial[b + DecorationChannel.Masking.ordinal] = masking.ordinal.toFloat()
                everMask[i] = masking == DecorationMasking.Mask
                initial[b + DecorationChannel.MaskRange.ordinal] = if (isEnabled(raw["useMaskingDepth"], false)) 1f else 0f
                initial[b + DecorationChannel.MaskFront.ordinal] = ((raw["maskingFrontDepth"] as? Number)?.toInt() ?: -1).toFloat()
                initial[b + DecorationChannel.MaskBack.ordinal] = ((raw["maskingBackDepth"] as? Number)?.toInt() ?: -1).toFloat()
                initial[b + DecorationChannel.PlanetLook.ordinal] = planetLook.ordinal.toFloat()

                for (tag in parseTags(raw["tag"] as? String)) {
                    val list = byTag.getOrPut(tag) { ArrayList() }
                    if (list.isEmpty() || list.last() != i) list.add(i)
                }
            }

            val infos = infosList.toTypedArray()
            val curPlacement = Array(count) { i ->
                DecorationPlacement.fromRaw(decorations[i].rawData["relativeTo"], DecorationPlacement.Global)
            }
            val floorTracks = Array<ObjectFloorTrack?>(count) { i ->
                if (infos[i].kind == DecorationKind.Floor) {
                    ObjectFloorTrack.initialFromRaw(decorations[i].rawData, pitch)
                } else null
            }
            val lists = arrayOfNulls<MutableList<DecoFloatKey>>(count * CHANNEL_COUNT)

            if (count > 0) {
                val expanded = EventInstances.expand(level.actions, chart, pitch) { a ->
                    val t = a.eventType
                    t == "MoveDecorations" || t == "SetText" || t == "SetObject"
                }.sortedWith(
                    compareBy<ExpandedEventInstance>(
                        { it.rawStartTime },
                        { if (it.eventType == "SetObject") 1 else 0 },
                        { it.fileOrder }
                    )
                )

                val linear = resolveEaseFunction(null)
                val seen = HashSet<Int>()
                val targets = ArrayList<Int>()
                for (inst in expanded) {
                    val ev = inst.event
                    val start = max(inst.rawStartTime, 0.0)
                    val durationBeats = (ev["duration"] as? Number)?.toDouble() ?: 1.0
                    val duration = if (inst.eventType == "SetText") 0.0 else max(0.0, durationBeats * inst.secPerBeat)
                    val ease = resolveEaseFunction(ev["ease"])

                    targets.clear()
                    seen.clear()
                    for (tag in parseTags(ev["tag"] as? String)) {
                        val list = byTag[tag] ?: continue
                        for (d in list) if (seen.add(d)) targets.add(d)
                    }
                    if (targets.isEmpty()) continue
                    targets.sort()

                    when (inst.eventType) {
                        "SetText" -> {
                            val tid = txtId((ev["decText"] as? String) ?: "").toFloat()
                            val step = DecoFloatKey(start, 0.0, linear, tid)
                            for (d in targets) {
                                if (infos[d].kind == DecorationKind.Text) {
                                    addKey(lists, d * CHANNEL_COUNT + DecorationChannel.Text.ordinal, step)
                                }
                            }
                        }
                        "SetObject" -> {
                            val objTargets = targets.filter {
                                val k = infos[it].kind
                                k == DecorationKind.Floor || k == DecorationKind.Planet
                            }
                            if (objTargets.isEmpty()) continue
                            applyMove(
                                infos, curPlacement, initial, lists, chart, tileSize, pxPerUnit,
                                start, duration, ease, ev, objTargets, ::imgId
                            )
                            val opUsed = isEventFieldSet(ev, "trackOpacity")
                            val lookUsed = isEventFieldSet(ev, "planetColorType")
                            val colUsed = isEventFieldSet(ev, "planetColor")
                            val opVal = ((ev["trackOpacity"] as? Number)?.toFloat() ?: 100f) / 100f
                            val explicitLook = if (lookUsed) DecorationPlanetLook.fromRaw(ev["planetColorType"]) else null
                            for (d in objTargets) {
                                val db = d * CHANNEL_COUNT
                                if (infos[d].kind == DecorationKind.Floor) {
                                    if (opUsed) {
                                        addKey(lists, db + DecorationChannel.Opacity.ordinal, DecoFloatKey(start, duration, ease, opVal))
                                    }
                                    floorTracks[d]?.applySetObject(start, duration, ease, ev, pitch)
                                }
                                if (infos[d].kind == DecorationKind.Planet) {
                                    if (opUsed) {
                                        addKey(lists, db + DecorationChannel.Opacity.ordinal, DecoFloatKey(start, duration, ease, opVal))
                                    }
                                    val nextLook = explicitLook ?: if (colUsed) DecorationPlanetLook.Custom else null
                                    if (nextLook != null) {
                                        addKey(
                                            lists,
                                            db + DecorationChannel.PlanetLook.ordinal,
                                            DecoFloatKey(start, 0.0, linear, nextLook.ordinal.toFloat())
                                        )
                                    }
                                    if (colUsed || (explicitLook != null && explicitLook != DecorationPlanetLook.Custom)) {
                                        val targetCol = if (colUsed) {
                                            ColorUtil.parse(ev["planetColor"] as? String ?: "ff0000")
                                        } else {
                                            planetColorOf(nextLook!!, ev)
                                        }
                                        addKey(lists, db + DecorationChannel.ColorR.ordinal, DecoFloatKey(start, duration, ease, ColorUtil.red(targetCol)))
                                        addKey(lists, db + DecorationChannel.ColorG.ordinal, DecoFloatKey(start, duration, ease, ColorUtil.green(targetCol)))
                                        addKey(lists, db + DecorationChannel.ColorB.ordinal, DecoFloatKey(start, duration, ease, ColorUtil.blue(targetCol)))
                                        addKey(lists, db + DecorationChannel.ColorA.ordinal, DecoFloatKey(start, duration, ease, ColorUtil.alpha(targetCol)))
                                    }
                                }
                            }
                        }
                        else -> applyMove(
                            infos, curPlacement, initial, lists, chart, tileSize, pxPerUnit, start, duration, ease, ev, targets, ::imgId
                        )
                    }
                }
            }

            val keyStart = IntArray(lists.size + 1)
            var totalKeys = 0
            for (i in lists.indices) {
                keyStart[i] = totalKeys
                totalKeys += lists[i]?.size ?: 0
            }
            keyStart[lists.size] = totalKeys
            val flatKeys = ArrayList<DecoFloatKey>(totalKeys)
            for (l in lists) if (l != null) flatKeys.addAll(l)

            for (d in 0 until count) {
                val slot = d * CHANNEL_COUNT + DecorationChannel.Masking.ordinal
                for (k in keyStart[slot] until keyStart[slot + 1]) {
                    if (flatKeys[k].target.toInt() == DecorationMasking.Mask.ordinal) {
                        everMask[d] = true
                    }
                }
            }
            val maskList = ArrayList<Int>()
            for (d in 0 until count) if (everMask[d]) maskList.add(d)

            return DecorationTimeline(
                count = count,
                infos = infos,
                images = images,
                texts = texts,
                initial = initial,
                keyStart = keyStart,
                keys = flatKeys.toTypedArray(),
                hasMasks = maskList.isNotEmpty(),
                masks = maskList.toIntArray(),
                byTag = byTag,
                floorTracks = floorTracks
            )
        }

        private fun applyMove(
            infos: Array<DecorationInfo>,
            curPlacement: Array<DecorationPlacement>,
            initial: FloatArray,
            lists: Array<MutableList<DecoFloatKey>?>,
            chart: Chart,
            tileSize: Float,
            pxPerUnit: Float,
            start: Double,
            duration: Double,
            ease: (Double) -> Double,
            ev: Map<String, Any?>,
            targets: List<Int>,
            imgId: (String?) -> Int
        ) {
            val linear = resolveEaseFunction(null)
            val relativeUsed = isEventFieldSet(ev, "relativeTo")
            val movement = DecorationPlacement.fromRaw(ev["relativeTo"], DecorationPlacement.Global)
            val lastPos = movement == DecorationPlacement.LastPosition

            val positionUsed = isEventFieldSet(ev, "positionOffset")
            val pivotUsed = isEventFieldSet(ev, "pivotOffset")
            val rotUsed = isEventFieldSet(ev, "rotationOffset")
            val scaleUsed = isEventFieldSet(ev, "scale")
            val colorUsed = isEventFieldSet(ev, "color")
            val opacityUsed = isEventFieldSet(ev, "opacity")
            val parallaxUsed = isEventFieldSet(ev, "parallax")
            val parallaxOffUsed = isEventFieldSet(ev, "parallaxOffset")
            val visibleUsed = isEventFieldSet(ev, "visible")
            val depthUsed = isEventFieldSet(ev, "depth")
            val maskingUsed = isEventFieldSet(ev, "maskingType")
            val maskDepthUsed = isEventFieldSet(ev, "useMaskingDepth")
            val maskFrontUsed = isEventFieldSet(ev, "maskingFrontDepth")
            val maskBackUsed = isEventFieldSet(ev, "maskingBackDepth")
            val imageUsed = isEventFieldSet(ev, "decorationImage")
            val origSizeUsed = isEventFieldSet(ev, "originalSize")
            val cropUsed = isEventFieldSet(ev, "cropPivotOffset")

            val (offX, offY) = parseFloatPair(ev["positionOffset"], Float.NaN, Float.NaN)
            val (pivX, pivY) = parseFloatPair(ev["pivotOffset"], Float.NaN, Float.NaN)
            val (scX, scY) = parseFloatPair(ev["scale"], Float.NaN, Float.NaN)
            val (parX, parY) = parseFloatPair(ev["parallax"], Float.NaN, Float.NaN)
            val (parOffX, parOffY) = parseFloatPair(ev["parallaxOffset"], Float.NaN, Float.NaN)
            val (ow, oh) = parseFloatPair(ev["originalSize"], 0f, 0f)
            val (cropX, cropY) = parseFloatPair(ev["cropPivotOffset"], 0f, 0f)
            val argb = if (colorUsed) ColorUtil.parse(ev["color"] as? String ?: "ffffff") else 0
            val imgIdx = if (imageUsed) imgId(ev["decorationImage"] as? String).toFloat() else -1f

            for (d in targets) {
                val b = d * CHANNEL_COUNT
                val info = infos[d]
                if (relativeUsed && !lastPos) {
                    curPlacement[d] = movement
                    val (sx, sy) = startPosition(movement, info.positionX, info.positionY, info.floor, chart, tileSize)
                    addKey(lists, b + DecorationChannel.Placement.ordinal, DecoFloatKey(start, 0.0, linear, movement.ordinal.toFloat()))
                    addKey(lists, b + DecorationChannel.StartX.ordinal, DecoFloatKey(start, 0.0, linear, sx))
                    addKey(lists, b + DecorationChannel.StartY.ordinal, DecoFloatKey(start, 0.0, linear, sy))
                }
                val isCamNow = curPlacement[d] == DecorationPlacement.Camera || curPlacement[d] == DecorationPlacement.CameraAspect
                val posScale = if (isCamNow) pxPerUnit / 100f else tileSize
                if (positionUsed) {
                    if (!offX.isNaN()) {
                        val from = valueWhileBuilding(lists, initial, d, if (lastPos) DecorationChannel.X else DecorationChannel.StartX, start)
                        addKey(lists, b + DecorationChannel.X.ordinal, DecoFloatKey(start, duration, ease, from + offX * posScale))
                    }
                    if (!offY.isNaN()) {
                        val from = valueWhileBuilding(lists, initial, d, if (lastPos) DecorationChannel.Y else DecorationChannel.StartY, start)
                        addKey(lists, b + DecorationChannel.Y.ordinal, DecoFloatKey(start, duration, ease, from + offY * posScale))
                    }
                }
                if (parallaxOffUsed) {
                    if (!parOffX.isNaN()) {
                        addKey(lists, b + DecorationChannel.ParallaxOffsetX.ordinal, DecoFloatKey(start, duration, ease, parOffX * tileSize))
                    }
                    if (!parOffY.isNaN()) {
                        addKey(lists, b + DecorationChannel.ParallaxOffsetY.ordinal, DecoFloatKey(start, duration, ease, parOffY * tileSize))
                    }
                }
                if (pivotUsed) {
                    if (!pivX.isNaN()) addKey(lists, b + DecorationChannel.PivotX.ordinal, DecoFloatKey(start, duration, ease, pivX * tileSize))
                    if (!pivY.isNaN()) addKey(lists, b + DecorationChannel.PivotY.ordinal, DecoFloatKey(start, duration, ease, pivY * tileSize))
                }
                if (rotUsed) {
                    val rot = (ev["rotationOffset"] as? Number)?.toFloat() ?: 0f
                    addKey(lists, b + DecorationChannel.Rotation.ordinal, DecoFloatKey(start, duration, ease, rot))
                }
                if (scaleUsed) {
                    if (!scX.isNaN()) addKey(lists, b + DecorationChannel.ScaleX.ordinal, DecoFloatKey(start, duration, ease, scX / 100f))
                    if (!scY.isNaN()) addKey(lists, b + DecorationChannel.ScaleY.ordinal, DecoFloatKey(start, duration, ease, scY / 100f))
                }
                if (colorUsed && info.kind != DecorationKind.Floor && info.kind != DecorationKind.Planet) {
                    addKey(lists, b + DecorationChannel.ColorR.ordinal, DecoFloatKey(start, duration, ease, ColorUtil.red(argb)))
                    addKey(lists, b + DecorationChannel.ColorG.ordinal, DecoFloatKey(start, duration, ease, ColorUtil.green(argb)))
                    addKey(lists, b + DecorationChannel.ColorB.ordinal, DecoFloatKey(start, duration, ease, ColorUtil.blue(argb)))
                    addKey(lists, b + DecorationChannel.ColorA.ordinal, DecoFloatKey(start, duration, ease, ColorUtil.alpha(argb)))
                }
                if (opacityUsed) {
                    val op = ((ev["opacity"] as? Number)?.toFloat() ?: 100f) / 100f
                    addKey(lists, b + DecorationChannel.Opacity.ordinal, DecoFloatKey(start, duration, ease, op))
                }
                if (parallaxUsed) {
                    if (!parX.isNaN()) addKey(lists, b + DecorationChannel.ParallaxX.ordinal, DecoFloatKey(start, duration, ease, parX / 100f))
                    if (!parY.isNaN()) addKey(lists, b + DecorationChannel.ParallaxY.ordinal, DecoFloatKey(start, duration, ease, parY / 100f))
                }
                if (visibleUsed) {
                    val vis = if (isEnabled(ev["visible"], true)) 1f else 0f
                    addKey(lists, b + DecorationChannel.Visible.ordinal, DecoFloatKey(start, 0.0, linear, vis))
                }
                if (depthUsed) {
                    val dep = ((ev["depth"] as? Number)?.toInt() ?: -1).toFloat()
                    addKey(lists, b + DecorationChannel.Depth.ordinal, DecoFloatKey(start, 0.0, linear, dep))
                }
                if (maskingUsed) {
                    val m = DecorationMasking.fromRaw(ev["maskingType"]).ordinal.toFloat()
                    addKey(lists, b + DecorationChannel.Masking.ordinal, DecoFloatKey(start, 0.0, linear, m))
                }
                if (maskDepthUsed) {
                    val r = if (isEnabled(ev["useMaskingDepth"], false)) 1f else 0f
                    addKey(lists, b + DecorationChannel.MaskRange.ordinal, DecoFloatKey(start, 0.0, linear, r))
                }
                if (maskFrontUsed) {
                    val f = ((ev["maskingFrontDepth"] as? Number)?.toInt() ?: -1).toFloat()
                    addKey(lists, b + DecorationChannel.MaskFront.ordinal, DecoFloatKey(start, 0.0, linear, f))
                }
                if (maskBackUsed) {
                    val bk = ((ev["maskingBackDepth"] as? Number)?.toInt() ?: -1).toFloat()
                    addKey(lists, b + DecorationChannel.MaskBack.ordinal, DecoFloatKey(start, 0.0, linear, bk))
                }
                if (info.kind == DecorationKind.Image) {
                    if (origSizeUsed && ow != 0f && oh != 0f) {
                        val curImg = if (imageUsed) imgIdx
                        else valueWhileBuilding(lists, initial, d, DecorationChannel.Image, start)
                        if (curImg >= 0f) {
                            addKey(lists, b + DecorationChannel.OriginalWidth.ordinal, DecoFloatKey(start, 0.0, linear, ow))
                            addKey(lists, b + DecorationChannel.OriginalHeight.ordinal, DecoFloatKey(start, 0.0, linear, oh))
                            addKey(lists, b + DecorationChannel.OriginalImage.ordinal, DecoFloatKey(start, 0.0, linear, curImg))
                        }
                    }
                    if (cropUsed) {
                        addKey(lists, b + DecorationChannel.CropPivotX.ordinal, DecoFloatKey(start, 0.0, linear, cropX / pxPerUnit))
                        addKey(lists, b + DecorationChannel.CropPivotY.ordinal, DecoFloatKey(start, 0.0, linear, cropY / pxPerUnit))
                    }
                }
                if (imageUsed && info.kind == DecorationKind.Image) {
                    addKey(lists, b + DecorationChannel.Image.ordinal, DecoFloatKey(start, 0.0, linear, imgIdx))
                }
            }
        }

        private fun addKey(lists: Array<MutableList<DecoFloatKey>?>, slot: Int, key: DecoFloatKey) {
            val l = lists[slot] ?: ArrayList<DecoFloatKey>(4).also { lists[slot] = it }
            l.add(key)
        }

        private fun valueWhileBuilding(
            lists: Array<MutableList<DecoFloatKey>?>,
            initial: FloatArray,
            d: Int,
            channel: DecorationChannel,
            t: Double
        ): Float {
            val slot = d * CHANNEL_COUNT + channel.ordinal
            val list = lists[slot]
            val initVal = initial[slot]
            if (list.isNullOrEmpty()) return initVal
            var k = list.size - 1
            while (k >= 0 && list[k].start > t) k--
            if (k < 0) return initVal
            val from = if (k > 0) list[k - 1].target else initVal
            return valueOf(list[k], from, t)
        }

        private fun valueOf(key: DecoFloatKey, from: Float, t: Double): Float {
            val elapsed = t - key.start
            if (key.duration <= 0.0 || elapsed >= key.duration) return key.target
            val p = key.ease((elapsed / key.duration).coerceIn(0.0, 1.0)).toFloat()
            return from + (key.target - from) * p
        }

        private fun startPosition(
            placement: DecorationPlacement,
            posX: Float,
            posY: Float,
            floor: Int,
            chart: Chart,
            tileSize: Float
        ): Pair<Float, Float> {
            return when (placement) {
                DecorationPlacement.Tile -> {
                    val tx = chart.tileX.getOrElse(floor) { 0.0 }.toFloat()
                    val ty = chart.tileY.getOrElse(floor) { 0.0 }.toFloat()
                    (tx + posX * tileSize) to (ty + posY * tileSize)
                }
                DecorationPlacement.Camera, DecorationPlacement.CameraAspect -> posX to posY
                else -> (posX * tileSize) to (posY * tileSize)
            }
        }

        private fun planetColorOf(look: DecorationPlanetLook, raw: Map<String, Any?>): Int = when (look) {
            DecorationPlanetLook.Custom -> ColorUtil.parse(raw["planetColor"] as? String ?: "ff0000")
            DecorationPlanetLook.Overseer -> (0xFF shl 24) or (27 shl 16) or (165 shl 8) or 200
            else -> 0xFFFFFFFF.toInt()
        }

        private fun parseTags(text: String?): List<String> {
            if (text.isNullOrBlank()) return listOf("NO TAG")
            val parts = text.split(' ').filter { it.isNotEmpty() }
            return if (parts.isEmpty()) listOf("NO TAG") else parts
        }
    }
}
